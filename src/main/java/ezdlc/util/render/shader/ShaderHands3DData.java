package ezdlc.util.render.shader;

import ezdlc.modules.impl.render.ShaderHands;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public final class ShaderHands3DData {

    public static final Identifier DATA_TEXTURE_ID = Identifier.of("ezdlc", "shader_hands_3d_data");

    private static NativeImage image;
    private static NativeImageBackedTexture texture;
    private static boolean registered = false;

    private ShaderHands3DData() {
    }

    public static void update(ShaderHands module) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getTextureManager() == null) return;

        if (!registered) {
            image = new NativeImage(8, 1, false);
            texture = new NativeImageBackedTexture(() -> "shader_hands_3d_data", image);
            mc.getTextureManager().registerTexture(DATA_TEXTURE_ID, texture);
            registered = true;
        }

        int mode = module.getShaderModeIndex();
        float time = (float) (GLFW.glfwGetTime() % 16000.0);
        int timeMs = (int) (time * 1000.0f);
        int tR = (timeMs >> 16) & 0xFF;
        int tG = (timeMs >> 8) & 0xFF;
        int tB = timeMs & 0xFF;
        int pixel0 = ((mode & 0xFF) << 24) | (tR << 16) | (tG << 8) | tB;

        float[] c1 = module.getColor1(mode);
        float[] c2 = module.getColor2(mode);
        float[] c3 = module.getColor3(mode);
        float[] p1 = module.getParams1(mode);
        float[] p2 = module.getParams2(mode);

        image.setColorArgb(0, 0, pixel0);
        image.setColorArgb(1, 0, packFloat4(c1[0], c1[1], c1[2], c1[3]));
        image.setColorArgb(2, 0, packFloat4(c2[0], c2[1], c2[2], c2[3]));
        image.setColorArgb(3, 0, packFloat4(c3[0], c3[1], c3[2], c3[3]));

        float p1xScale = (mode == 3) ? 100.0f : 6.0f;
        image.setColorArgb(4, 0, packFloat4(p1[0] / p1xScale, p1[1] / 6.0f, p1[2] / 6.0f, p1[3] / 6.0f));
        image.setColorArgb(5, 0, packFloat4(p2[0], p2[1], p2[2], p2[3]));

        texture.upload();
    }

    private static int packFloat4(float r, float g, float b, float a) {
        int ir = clampByte(r);
        int ig = clampByte(g);
        int ib = clampByte(b);
        int ia = clampByte(a);
        return (ia << 24) | (ir << 16) | (ig << 8) | ib;
    }

    private static int clampByte(float v) {
        int iv = Math.round(v * 255.0f);
        if (iv < 0) return 0;
        if (iv > 255) return 255;
        return iv;
    }
}
