package ezdlc.util.media;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.atomic.AtomicReference;

public final class MediaBridge {

    public static final Identifier ART_ID = Identifier.of("ezdlc", "music_art_dynamic");
    private static final long REBASE_THRESHOLD_MS = 1_500L;

    private static final MediaBridge INSTANCE = new MediaBridge();
    public static MediaBridge getInstance() { return INSTANCE; }

    private final AtomicReference<MediaInfo> current = new AtomicReference<>(MediaInfo.EMPTY);

    private volatile boolean started = false;
    private volatile boolean available = false;
    private Process process;
    private Path workDir;
    private Path cmdFile;

    private long lastRawPos = -1L;

    private volatile int loadedArtSeq = -1;
    private volatile int loadingArtSeq = -1;
    private volatile boolean artReady = false;
    private volatile int accentColor = 0;
    private NativeImageBackedTexture artTexture;

    private MediaBridge() {}

    public MediaInfo getInfo() { return current.get(); }
    public boolean isAvailable() { return available; }
    public boolean isArtReady() { return artReady; }
    public int getAccentColor() { return accentColor; }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    public synchronized void start() {
        if (started) return;
        started = true;
        if (!isWindows()) return;

        try {
            workDir = Paths.get(System.getProperty("java.io.tmpdir"), "ezdlc_media");
            Files.createDirectories(workDir);
            cmdFile = workDir.resolve("cmd.txt");
            Files.deleteIfExists(cmdFile);

            Path script = workDir.resolve("smtc_bridge.ps1");
            Files.write(script, SCRIPT.getBytes(StandardCharsets.UTF_8));

            reapStaleBridges();
            ProcessBuilder pb = new ProcessBuilder(
                    "powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass",
                    "-WindowStyle", "Hidden", "-File", script.toString());
            pb.environment().put("EZDLC_MEDIA_DIR", workDir.toString());
            pb.environment().put("EZDLC_PARENT_PID", String.valueOf(ProcessHandle.current().pid()));
            pb.redirectErrorStream(false);
            process = pb.start();

            Thread reader = new Thread(this::readLoop, "ezdlc-media-bridge");
            reader.setDaemon(true);
            reader.start();

            Runtime.getRuntime().addShutdownHook(new Thread(this::stop, "ezdlc-media-shutdown"));
            available = true;
        } catch (Throwable t) {
            available = false;
        }
    }

    private void readLoop() {
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null) {
                handleLine(line.trim());
            }
        } catch (Throwable ignored) {
        }
    }

    private void handleLine(String line) {
        if (line.isEmpty() || line.charAt(0) != '{') return;
        try {
            JsonObject o = JsonParser.parseString(line).getAsJsonObject();
            boolean ok = o.has("ok") && o.get("ok").getAsBoolean();
            if (!ok) {
                current.set(MediaInfo.EMPTY);
                return;
            }
            String title = str(o, "title");
            String artist = str(o, "artist");
            String album = str(o, "album");
            String status = str(o, "status");
            long pos = (long) num(o, "pos");
            long dur = (long) num(o, "dur");
            String app = str(o, "app");
            int art = (int) num(o, "art");

            current.set(smooth(title, artist, album, status, pos, dur, app, art));

            if (art > 0 && art != loadedArtSeq && art != loadingArtSeq) {
                loadingArtSeq = art;
                loadArtAsync(art);
            }
        } catch (Throwable ignored) {
        }
    }

    private MediaInfo smooth(String title, String artist, String album, String status,
                             long pos, long dur, String app, int art) {
        long nowNano = System.nanoTime();
        MediaInfo prev = current.get();
        boolean playing = "PLAYING".equalsIgnoreCase(status);
        boolean sameTrack = prev.ok && prev.title.equals(title) && prev.artist.equals(artist)
                && prev.durMs == dur;

        boolean frozen = sameTrack && pos == lastRawPos;
        lastRawPos = pos;

        long basePos = pos;
        if (playing && prev.playing() && sameTrack) {
            long predicted = prev.livePosMs();
            long drift = pos - predicted;
            if (frozen) {
                basePos = predicted;
            } else if (Math.abs(drift) <= REBASE_THRESHOLD_MS) {
                basePos = predicted + drift / 4L;
            }
        }
        if (dur > 0L) {
            basePos = Math.max(0L, Math.min(basePos, dur));
        } else {
            basePos = Math.max(0L, basePos);
        }
        return new MediaInfo(true, title, artist, album, status, basePos, dur, app, art, nowNano);
    }

    private static String str(JsonObject o, String k) {
        if (!o.has(k) || o.get(k).isJsonNull()) return "";
        try { return o.get(k).getAsString(); } catch (Throwable t) { return ""; }
    }

    private static double num(JsonObject o, String k) {
        if (!o.has(k) || o.get(k).isJsonNull()) return 0;
        try { return o.get(k).getAsDouble(); } catch (Throwable t) { return 0; }
    }

    private void loadArtAsync(int seq) {
        Thread t = new Thread(() -> {
            boolean scheduled = false;
            try {
                Path file = workDir.resolve("art_" + seq + ".png");
                if (Files.exists(file) && Files.size(file) > 0) {
                    int accent = computeAccent(file);
                    byte[] bytes = Files.readAllBytes(file);
                    NativeImage image;
                    try {
                        image = NativeImage.read(new java.io.ByteArrayInputStream(bytes));
                    } catch (Throwable readErr) {
                        dbg("NativeImage.read failed seq=" + seq + ": " + readErr);
                        return;
                    }

                    MinecraftClient mc = MinecraftClient.getInstance();
                    mc.execute(() -> {
                        try {
                            NativeImageBackedTexture tex =
                                    new NativeImageBackedTexture(() -> "music_art_" + seq, image);
                            mc.getTextureManager().registerTexture(ART_ID, tex);
                            if (artTexture != null) {
                                try { artTexture.close(); } catch (Throwable ignored) {}
                            }
                            artTexture = tex;
                            accentColor = accent;
                            artReady = true;
                            loadedArtSeq = seq;
                        } catch (Throwable ignored) {
                            try { image.close(); } catch (Throwable ignored2) {}
                        } finally {
                            loadingArtSeq = -1;
                        }
                    });
                    scheduled = true;
                }
            } catch (Throwable ignored) {
            } finally {
                if (!scheduled) loadingArtSeq = -1;
            }
        }, "ezdlc-media-art");
        t.setDaemon(true);
        t.start();
    }

    private static int computeAccent(Path file) {
        try {
            BufferedImage img = ImageIO.read(file.toFile());
            if (img == null) return 0;
            int w = img.getWidth(), h = img.getHeight();
            int step = Math.max(1, Math.min(w, h) / 24);

            double r = 0, g = 0, b = 0, totalWeight = 0;
            for (int y = 0; y < h; y += step) {
                for (int x = 0; x < w; x += step) {
                    int argb = img.getRGB(x, y);
                    if (((argb >>> 24) & 0xFF) < 128) continue;
                    int rr = (argb >> 16) & 0xFF, gg = (argb >> 8) & 0xFF, bb = argb & 0xFF;
                    int mx = Math.max(rr, Math.max(gg, bb));
                    int mn = Math.min(rr, Math.min(gg, bb));

                    double wgt = 0.25 + (mx == 0 ? 0 : (mx - mn) / (double) mx);
                    r += rr * wgt; g += gg * wgt; b += bb * wgt; totalWeight += wgt;
                }
            }
            if (totalWeight <= 0) return 0;

            int rr = clamp((int) (r / totalWeight));
            int gg = clamp((int) (g / totalWeight));
            int bb = clamp((int) (b / totalWeight));

            float[] hsb = java.awt.Color.RGBtoHSB(rr, gg, bb, null);
            float sat = Math.min(1f, Math.max(0.55f, hsb[1] * 1.25f));
            float bri = Math.min(1f, Math.max(0.75f, hsb[2] * 1.2f));
            int rgb = java.awt.Color.HSBtoRGB(hsb[0], sat, bri);
            return 0xFF000000 | (rgb & 0x00FFFFFF);
        } catch (Throwable t) {
            return 0;
        }
    }

    private static int clamp(int v) { return v < 0 ? 0 : (Math.min(v, 255)); }

    private void dbg(String msg) {
        try {
            if (workDir == null) return;
            Files.write(workDir.resolve("bridge_java.log"),
                    (msg + System.lineSeparator()).getBytes(StandardCharsets.UTF_8),
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (Throwable ignored) {
        }
    }

    public void sendCommand(String cmd) {
        if (!available || workDir == null) return;
        try {
            Path tmp = workDir.resolve("cmd.tmp");
            Files.write(tmp, cmd.getBytes(StandardCharsets.UTF_8));
            Files.move(tmp, cmdFile, StandardCopyOption.REPLACE_EXISTING);
        } catch (Throwable ignored) {
        }
    }

    public void playPause() { sendCommand("playpause"); }
    public void next()      { sendCommand("next"); }
    public void previous()  { sendCommand("prev"); }

    public void stop() {
        try {
            sendCommand("quit");
            if (process != null) {
                process.destroy();
            }
        } catch (Throwable ignored) {
        }
    }

    private void reapStaleBridges() {
        String ps = "Get-CimInstance Win32_Process | "
                + "Where-Object { $_.CommandLine -like '*smtc_bridge.ps1*' -and "
                + "($null -eq (Get-Process -Id $_.ParentProcessId -ErrorAction SilentlyContinue)) } | "
                + "ForEach-Object { Stop-Process -Id $_.ProcessId -Force };";
        try {
            new ProcessBuilder("powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-Command", ps)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
        } catch (Throwable ignored) {
        }
    }

    private static final String SCRIPT = """
            $ErrorActionPreference = 'SilentlyContinue'
            [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
            $dir = $env:EZDLC_MEDIA_DIR
            if (-not $dir) { $dir = $env:TEMP }
            $cmdFile = Join-Path $dir 'cmd.txt'
            $logFile = Join-Path $dir 'bridge.log'
            Add-Content -Path $logFile -Value ('--- start ' + (Get-Date) + ' ---') -ErrorAction SilentlyContinue
            $parentPid = 0
            try { $parentPid = [int]$env:EZDLC_PARENT_PID } catch {}

            Add-Type -AssemblyName System.Runtime.WindowsRuntime
            $asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
            function Await($op, $type) {
              $m = $asTaskGeneric.MakeGenericMethod($type)
              $t = $m.Invoke($null, @($op))
              $t.Wait(-1) | Out-Null
              $t.Result
            }
            $asTaskProg = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperationWithProgress`2' })[0]
            $asStreamForRead = [System.IO.WindowsRuntimeStreamExtensions].GetMethod('AsStreamForRead', [type[]]@([Windows.Storage.Streams.IInputStream]))
            function AwaitProg($op, $tr, $tp) {
              $m = $asTaskProg.MakeGenericMethod($tr, $tp)
              $t = $m.Invoke($null, @($op))
              $t.Wait(-1) | Out-Null
              $t.Result
            }

            [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType=WindowsRuntime] | Out-Null
            [Windows.Storage.StorageFolder, Windows.Storage, ContentType=WindowsRuntime] | Out-Null
            [Windows.Storage.StorageFile, Windows.Storage, ContentType=WindowsRuntime] | Out-Null
            [Windows.Storage.Streams.RandomAccessStream, Windows.Storage.Streams, ContentType=WindowsRuntime] | Out-Null
            [Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType=WindowsRuntime] | Out-Null
            [Windows.Storage.Streams.DataReader, Windows.Storage.Streams, ContentType=WindowsRuntime] | Out-Null
            $mgrType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]
            $mgr = Await ($mgrType::RequestAsync()) ($mgrType)

            $lastKey = ''
            $artSeq = 0
            $pendingArt = $false

            while ($true) {
              if ($parentPid -gt 0) {
                try {
                  if ($null -eq (Get-Process -Id $parentPid -ErrorAction SilentlyContinue)) { break }
                } catch {}
              }
              try {
                if (Test-Path $cmdFile) {
                  $c = (Get-Content $cmdFile -Raw -ErrorAction SilentlyContinue)
                  Remove-Item $cmdFile -Force -ErrorAction SilentlyContinue
                  $cs = $mgr.GetCurrentSession()
                  if ($cs -eq $null) {
                    try {
                      $allSess = $mgr.GetSessions()
                      if ($allSess -ne $null -and $allSess.Count -gt 0) {
                        $cs = $allSess[0]
                        foreach ($sess in $allSess) {
                          try {
                            $pbi = $sess.GetPlaybackInfo()
                            if ($pbi -ne $null -and $pbi.PlaybackStatus -eq [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionPlaybackStatus]::Playing) {
                              $cs = $sess
                              break
                            }
                          } catch {}
                        }
                      }
                    } catch {}
                  }
                  if ($cs -ne $null -and $c -ne $null) {
                    $c = $c.Trim()
                    if ($c -eq 'playpause') { Await ($cs.TryTogglePlayPauseAsync()) ([bool]) | Out-Null }
                    elseif ($c -eq 'next')  { Await ($cs.TrySkipNextAsync()) ([bool]) | Out-Null }
                    elseif ($c -eq 'prev')  { Await ($cs.TrySkipPreviousAsync()) ([bool]) | Out-Null }
                    elseif ($c -eq 'quit')  { break }
                  }
                }

                $s = $mgr.GetCurrentSession()
                if ($s -eq $null) {
                  try {
                    $allSessions = $mgr.GetSessions()
                    if ($allSessions -ne $null -and $allSessions.Count -gt 0) {
                      $s = $allSessions[0]
                      foreach ($sess in $allSessions) {
                        try {
                          $pbi = $sess.GetPlaybackInfo()
                          if ($pbi -ne $null -and $pbi.PlaybackStatus -eq [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionPlaybackStatus]::Playing) {
                            $s = $sess
                            break
                          }
                        } catch {}
                      }
                    }
                  } catch {}
                }
                if ($s -eq $null) {
                  [Console]::Out.WriteLine('{"ok":false}')
                  [Console]::Out.Flush()
                  Start-Sleep -Milliseconds 500
                  continue
                }

                $title = ''; $artist = ''; $album = ''
                $props = Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
                if ($props -ne $null) {
                  $title = [string]$props.Title
                  $artist = [string]$props.Artist
                  $album = [string]$props.AlbumTitle
                }

                $status = 'STOPPED'
                $pb = $s.GetPlaybackInfo()
                if ($pb -ne $null) {
                  $st = $pb.PlaybackStatus
                  if ($st -eq [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionPlaybackStatus]::Playing) { $status = 'PLAYING' }
                  elseif ($st -eq [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionPlaybackStatus]::Paused) { $status = 'PAUSED' }
                }

                $posRaw = 0.0; $dur = 0.0; $lastUpd = $null
                $tl = $s.GetTimelineProperties()
                if ($tl -ne $null) {
                  $start = $tl.StartTime.TotalMilliseconds
                  $posRaw = $tl.Position.TotalMilliseconds - $start
                  $dur = $tl.EndTime.TotalMilliseconds - $start
                  try { $lastUpd = $tl.LastUpdatedTime } catch {}
                }

                $app = [string]$s.SourceAppUserModelId

                $key = "$title|$artist|$album"
                if ($key -ne $lastKey) {
                  $lastKey = $key
                  $pendingArt = $true
                  $artAttempts = 0
                }
                if ($pendingArt) {
                  $artAttempts++
                  if ($artAttempts -ge 3) {
                    $pendingArt = $false
                  }
                  try {
                    if ($props -ne $null -and $props.Thumbnail -ne $null) {
                      $newSeq = $artSeq + 1
                      $path = Join-Path $dir ('art_' + $newSeq + '.png')
                      $src = Await ($props.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
                      if ($src -ne $null) {
                        $netStream = $asStreamForRead.Invoke($null, @($src))
                        $ms = New-Object System.IO.MemoryStream
                        try {
                          $netStream.CopyTo($ms)
                          $bytes = $ms.ToArray()
                          if ($bytes.Length -gt 0 -and $bytes.Length -lt 536870912) {
                            [System.IO.File]::WriteAllBytes($path, $bytes)
                            $old = Join-Path $dir ('art_' + $artSeq + '.png')
                            if (Test-Path $old) { Remove-Item $old -Force -ErrorAction SilentlyContinue }
                            $artSeq = $newSeq
                            $pendingArt = $false
                          }
                        } finally {
                          try { $ms.Dispose() } catch {}
                          try { $netStream.Dispose() } catch {}
                        }
                      }
                    }
                  } catch {
                  }
                }

                $pos = $posRaw
                if ($status -eq 'PLAYING' -and $lastUpd -ne $null) {
                  try {
                    $delta = ([DateTimeOffset]::Now - $lastUpd).TotalMilliseconds
                    if ($delta -gt 0 -and $delta -lt 86400000) { $pos = $posRaw + $delta }
                  } catch {}
                }
                if ($dur -gt 0 -and $pos -gt $dur) { $pos = $dur }
                if ($pos -lt 0) { $pos = 0 }

                $obj = [ordered]@{ ok=$true; title=$title; artist=$artist; album=$album; status=$status; pos=[math]::Round($pos); dur=[math]::Round($dur); app=$app; art=$artSeq }
                [Console]::Out.WriteLine(($obj | ConvertTo-Json -Compress))
                [Console]::Out.Flush()
              } catch {
                [Console]::Out.WriteLine('{"ok":false}')
                [Console]::Out.Flush()
              }
              Start-Sleep -Milliseconds 500
            }
            """;
}
