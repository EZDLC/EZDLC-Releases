package ezdlc.modules.impl.misc;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.DeathEvent;
import ezdlc.events.impl.KillEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.ButtonSetting;
import ezdlc.util.Instance;
import ezdlc.util.config.impl.ConfigPath;
import ezdlc.util.string.chat.ChatMessage;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

public class DeathExcuse extends ModuleStructure {
    public static DeathExcuse getInstance() {
        return Instance.get(DeathExcuse.class);
    }

    private List<String> phrases = new ArrayList<>();
    private final Random random = ThreadLocalRandom.current();
    public boolean waiting = false;
    private long toMessage = -1;
    private long lastKill = -1;

    ButtonSetting buttonOpen = new ButtonSetting("Open folder", "Open folder with death excuses")
            .setButtonName("Open")
            .setRunnable(() -> {
                Path configDir = ConfigPath.getMiscDirectory();
                String os = System.getProperty("os.name").toLowerCase();

                ProcessBuilder pb;
                if (os.contains("win")) {
                    pb = new ProcessBuilder("explorer", configDir.toAbsolutePath().toString());
                } else if (os.contains("mac")) {
                    pb = new ProcessBuilder("open", configDir.toAbsolutePath().toString());
                } else {
                    pb = new ProcessBuilder("xdg-open", configDir.toAbsolutePath().toString());
                }
                try {
                    pb.start();
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            });

    public DeathExcuse() {
        super("DeathExcuse", "Justifies himself in the chat after death", ModuleCategory.MISC);
        settings(buttonOpen);
    }

    @EventHandler
    public void on(DeathEvent e) {
        if (!isState() || toMessage != -1) return;

        long now = System.currentTimeMillis();
        if (now - lastKill < 1000) return;

        toMessage = now + random.nextLong(500, 1000);
        lastKill = now;
        waiting = true;
    }

    @EventHandler
    public void on(TickEvent e) {
        if (!isState() || toMessage == -1) return;

        long now = System.currentTimeMillis();
        if (now >= toMessage) {
            if (phrases.isEmpty()) {
                activate();
            } else {
                String message = phrases.get(random.nextInt(phrases.size()));
                mc.player.networkHandler.sendChatMessage(message);
            }

            toMessage = -1;
            waiting = false;
        }
    }

    @Override
    public void activate() {
        try {
            File miscDir = ConfigPath.getRootDirectory().resolve("misc").toFile();
            if (!miscDir.exists()) {
                miscDir.mkdirs();
            }

            File file = new File(miscDir, "deathexcuse.txt");
            if (!file.exists()) {
                file.createNewFile();
            }

            FileInputStream fis = new FileInputStream(file);
            InputStreamReader isr = new InputStreamReader(fis, StandardCharsets.UTF_8);
            BufferedReader reader = new BufferedReader(isr);
            ArrayList<String> lines = reader.lines().collect(Collectors.toCollection(ArrayList::new));

            boolean newline = false;
            for (String l : lines) {
                if (l.isEmpty()) {
                    newline = true;
                    break;
                }
            }

            phrases.clear();

            ArrayList<String> newPhrases = new ArrayList<>();
            if (newline) {
                StringBuilder spamChunk = new StringBuilder();
                for (String l : lines) {
                    if (l.isEmpty()) {
                        if (!spamChunk.isEmpty()) {
                            newPhrases.add(spamChunk.toString());
                            spamChunk = new StringBuilder();
                        }
                    } else spamChunk.append(l).append(" ");
                }
                newPhrases.add(spamChunk.toString());
            } else newPhrases.addAll(lines);

            phrases = newPhrases;
        } catch (Exception ignored) {
        }

        if (phrases.isEmpty()) {
            ChatMessage.brandmessage("[DeathExcuse] Файл с DeathExcuse пустой! Впишите текст по пути ~/EZDLC/misc/deathexcuse.txt");
            setState(false);
        } else {
            ChatMessage.brandmessage("[DeathExcuse] Загружено " + phrases.size() + " фраз");
        }
    }

    @Override
    public void deactivate() {
        phrases.clear();
    }
}