package ezdlc.util.window;

import com.sun.jna.Platform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class StreamproofNative {

    private static final Logger LOGGER = LoggerFactory.getLogger(StreamproofNative.class);
    private static final String RESOURCE_PATH = "/natives/windows/ezdlc_streamproof.dll";

    private static boolean loadAttempted = false;
    private static boolean loaded = false;
    private static boolean hookInstalled = false;

    private StreamproofNative() {
    }

    private static native boolean nativeInstall();

    private static native void nativeUninstall();

    private static native void nativeUpdateFrame(boolean enabled, int texId, int width, int height);

    public static synchronized boolean ensureLoadedAndHooked() {
        if (!Platform.isWindows()) {
            return false;
        }
        if (hookInstalled) {
            return true;
        }
        if (!loadAttempted) {
            loadAttempted = true;
            try (InputStream in = StreamproofNative.class.getResourceAsStream(RESOURCE_PATH)) {
                if (in == null) {
                    LOGGER.warn("Native streamproof DLL not found in resources: {}", RESOURCE_PATH);
                    return false;
                }
                Path tempDll = Files.createTempFile("ezdlc_streamproof_", ".dll");
                tempDll.toFile().deleteOnExit();
                Files.copy(in, tempDll, StandardCopyOption.REPLACE_EXISTING);
                System.load(tempDll.toAbsolutePath().toString());
                loaded = true;
            } catch (Throwable t) {
                LOGGER.warn("Failed to load native streamproof DLL", t);
                return false;
            }
        }
        if (!loaded) {
            return false;
        }
        try {
            hookInstalled = nativeInstall();
            if (!hookInstalled) {
                LOGGER.warn("Failed to install wglSwapBuffers hook");
            }
            return hookInstalled;
        } catch (Throwable t) {
            LOGGER.warn("Error installing wglSwapBuffers hook", t);
            return false;
        }
    }

    public static void updateFrame(boolean enabled, int texId, int width, int height) {
        if (!loaded) {
            return;
        }
        nativeUpdateFrame(enabled, texId, width, height);
    }

    public static synchronized void uninstall() {
        if (loaded && hookInstalled) {
            try {
                nativeUninstall();
            } catch (Throwable ignored) {
            }
            hookInstalled = false;
        }
    }
}
