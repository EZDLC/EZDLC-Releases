package ezdlc.util.window;

import org.lwjgl.glfw.GLFWNativeWin32;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWNativeX11;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.sun.jna.*;
import com.sun.jna.platform.unix.X11;
import com.sun.jna.platform.win32.WinDef.*;
import com.sun.jna.platform.win32.WinNT.HRESULT;
import com.sun.jna.win32.*;

public class WindowStyle {
    private static final Logger LOGGER = LoggerFactory.getLogger(WindowStyle.class);

    public interface DwmApi extends StdCallLibrary {
        DwmApi INSTANCE = Native.load("dwmapi", DwmApi.class);
        HRESULT DwmSetWindowAttribute(HWND hwnd, int dwAttribute, Pointer pvAttribute, int cbAttribute);
    }

    public static void setDarkMode(long windowHandle) {
        if (windowHandle == 0) {
            return;
        }

        try {
            if (Platform.isWindows()) {
                setWindowsDarkMode(windowHandle);
            } else if (Platform.isLinux()) {
                setLinuxDarkMode(windowHandle);
            }
        } catch (LinkageError | RuntimeException e) {
            LOGGER.warn("Could not apply dark window decorations", e);
        }
    }

    private static void setWindowsDarkMode(long windowHandle) {
        long hwnd = GLFWNativeWin32.glfwGetWin32Window(windowHandle);
        if (hwnd == 0) return;
        HWND hwndJna = new HWND(new Pointer(hwnd));
        int DWMWA_USE_IMMERSIVE_DARK_MODE = 20;
        try (Memory darkModeEnabled = new Memory(4)) {
            darkModeEnabled.setInt(0, 1);
            DwmApi.INSTANCE.DwmSetWindowAttribute(hwndJna, DWMWA_USE_IMMERSIVE_DARK_MODE, darkModeEnabled, 4);
        }
    }

    private static void setLinuxDarkMode(long windowHandle) {
        if (GLFW.glfwGetPlatform() != GLFW.GLFW_PLATFORM_X11) return;

        long displayHandle = GLFWNativeX11.glfwGetX11Display();
        long xWindow = GLFWNativeX11.glfwGetX11Window(windowHandle);
        if (displayHandle == 0 || xWindow == 0) return;

        X11 x11 = X11.INSTANCE;
        X11.Display display = new X11.Display();
        display.setPointer(new Pointer(displayHandle));
        X11.Atom themeVariant = x11.XInternAtom(display, "_GTK_THEME_VARIANT", false);
        X11.Atom utf8String = x11.XInternAtom(display, "UTF8_STRING", false);
        try (Memory dark = new Memory(4)) {
            dark.write(0, new byte[] {'d', 'a', 'r', 'k'}, 0, 4);
            x11.XChangeProperty(display, new X11.Window(xWindow), themeVariant,
                    utf8String, 8, X11.PropModeReplace, dark, 4);
            x11.XFlush(display);
        }
    }
}
