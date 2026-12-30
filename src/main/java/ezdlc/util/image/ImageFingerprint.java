package ezdlc.util.image;

import net.minecraft.client.texture.NativeImage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

public class ImageFingerprint {

    // ==================== PATH ВЕРСИИ ====================

    public static String getFingerprint(Path path) {
        try (InputStream stream = Files.newInputStream(path)) {
            NativeImage image = NativeImage.read(stream);
            return getFingerprint(image);
        } catch (IOException e) {
            return "null";
        }
    }

    public static String getShapeFingerprint(Path path) {
        try (InputStream stream = Files.newInputStream(path)) {
            NativeImage image = NativeImage.read(stream);
            return getShapeFingerprint(image);
        } catch (IOException e) {
            return "null";
        }
    }

    public static String getVisualHash(Path path) {
        try (InputStream stream = Files.newInputStream(path)) {
            NativeImage image = NativeImage.read(stream);
            return getVisualHash(image);
        } catch (IOException e) {
            return "null";
        }
    }

    public static long getQuickId(Path path) {
        try (InputStream stream = Files.newInputStream(path)) {
            NativeImage image = NativeImage.read(stream);
            return getQuickId(image);
        } catch (IOException e) {
            return 0;
        }
    }

    // ==================== NATIVE IMAGE ВЕРСИИ ====================

    public static String getFingerprint(NativeImage image) {
        if (image == null) return "null";

        int w = image.getWidth();
        int h = image.getHeight();
        var format = image.getFormat();

        String header = w + "x" + h + "_" + format.name();
        long pixelHash = sampleHash(image);
        long alphaHash = alphaShapeHash(image);

        return header + ":" + Long.toHexString(pixelHash) + ":" + Long.toHexString(alphaHash);
    }

    public static String getShapeFingerprint(NativeImage image) {
        if (image == null) return "null";

        int w = image.getWidth();
        int h = image.getHeight();
        boolean hasAlpha = image.getFormat().hasAlpha();

        long hash = 0;
        int step = Math.max(1, Math.max(w, h) / 8);

        for (int y = 0; y < h; y += step) {
            for (int x = 0; x < w; x += step) {
                int bit = hasAlpha ? ((image.getColorArgb(x, y) >>> 24) > 10 ? 1 : 0) : 1;
                hash = (hash << 1) | bit;
            }
        }

        return w + "x" + h + ":" + String.format("%016x", hash);
    }

    public static String getVisualHash(NativeImage image) {
        if (image == null) return "null";
        return Long.toHexString(perceptualColorHash(image)) + ":" + Long.toHexString(alphaShapeHash(image));
    }

    public static long getQuickId(NativeImage image) {
        if (image == null) return 0;

        int w = image.getWidth();
        int h = image.getHeight();
        long id = ((long) w << 48) | ((long) h << 32);

        id ^= samplePixel(image, 0, 0);
        id ^= samplePixel(image, w - 1, h - 1) << 8;
        id ^= samplePixel(image, w / 2, h / 2) << 16;
        id ^= samplePixel(image, 0, h - 1) << 24;

        return id;
    }

    // ==================== PRIVATE ====================

    private static long sampleHash(NativeImage image) {
        int w = image.getWidth();
        int h = image.getHeight();
        int step = Math.max(1, Math.max(w, h) / 16);

        long hash = 0x811c9dc5;

        for (int y = 0; y < h; y += step) {
            for (int x = 0; x < w; x += step) {
                hash ^= image.getColorArgb(x, y);
                hash *= 0x01000193;
                hash = Long.rotateLeft(hash, 13);
            }
        }

        return hash;
    }

    private static long alphaShapeHash(NativeImage image) {
        int w = image.getWidth();
        int h = image.getHeight();

        if (!image.getFormat().hasAlpha()) return 0xFFFFFFFFFFFFFFFFL;

        long hash = 0;
        int step = Math.max(1, Math.max(w, h) / 8);

        for (int y = 0; y < h; y += step) {
            for (int x = 0; x < w; x += step) {
                int bit = ((image.getColorArgb(x, y) >>> 24) > 10) ? 1 : 0;
                hash = (hash << 1) | bit;
            }
        }

        return hash;
    }

    private static long perceptualColorHash(NativeImage image) {
        int w = image.getWidth();
        int h = image.getHeight();

        long[] r = new long[4], g = new long[4], b = new long[4], a = new long[4];
        int[] count = new int[4];

        int halfW = w / 2;
        int halfH = h / 2;

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = image.getColorArgb(x, y);
                int idx = (x >= halfW ? 1 : 0) + (y >= halfH ? 2 : 0);

                r[idx] += (argb >> 16) & 0xFF;
                g[idx] += (argb >> 8) & 0xFF;
                b[idx] += argb & 0xFF;
                a[idx] += (argb >>> 24);
                count[idx]++;
            }
        }

        long hash = 0;
        for (int i = 0; i < 4; i++) {
            hash |= quantize(count[i] > 0 ? r[i] / count[i] : 0) << (56 - i * 4);
            hash |= quantize(count[i] > 0 ? g[i] / count[i] : 0) << (52 - i * 4);
            hash |= quantize(count[i] > 0 ? b[i] / count[i] : 0) << (48 - i * 4);
        }
        hash |= quantize(count[0] > 0 ? a[0] / count[0] : 0) << 8;
        hash |= quantize(count[1] > 0 ? a[1] / count[1] : 0) << 4;
        hash |= quantize(count[2] > 0 ? a[2] / count[2] : 0);

        return hash;
    }

    private static int quantize(long value) {
        return (int) (value / 16);
    }

    private static int samplePixel(NativeImage image, int x, int y) {
        x = Math.max(0, Math.min(x, image.getWidth() - 1));
        y = Math.max(0, Math.min(y, image.getHeight() - 1));
        return image.getColorArgb(x, y);
    }

    // ==================== УТИЛИТЫ ====================

    public static double similarity(NativeImage a, NativeImage b) {
        String fa = getFingerprint(a);
        String fb = getFingerprint(b);

        if (fa.equals(fb)) return 0.0;

        String va = getVisualHash(a);
        String vb = getVisualHash(b);

        if (va.equals(vb)) return 0.05;

        int diff = Long.bitCount(getQuickId(a) ^ getQuickId(b));
        return Math.min(1.0, diff / 64.0);
    }

    public static double similarity(Path a, Path b) {
        try (InputStream sa = Files.newInputStream(a);
             InputStream sb = Files.newInputStream(b)) {
            NativeImage imgA = NativeImage.read(sa);
            NativeImage imgB = NativeImage.read(sb);
            return similarity(imgA, imgB);
        } catch (IOException e) {
            return 1.0;
        }
    }

    public static String describe(NativeImage image) {
        if (image == null) return "null";
        return image.getWidth() + "x" + image.getHeight() +
                " " + image.getFormat() +
                " [" + Long.toHexString(getQuickId(image)).substring(0, 8) + "]";
    }

    public static String describe(Path path) {
        try (InputStream stream = Files.newInputStream(path)) {
            NativeImage image = NativeImage.read(stream);
            return describe(image);
        } catch (IOException e) {
            return "null";
        }
    }
}