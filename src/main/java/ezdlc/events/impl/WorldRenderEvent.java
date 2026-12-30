package ezdlc.events.impl;

import lombok.*;
import lombok.experimental.FieldDefaults;
import net.minecraft.client.util.math.MatrixStack;
import ezdlc.events.api.events.Event;

import org.joml.Matrix4f;

@FieldDefaults(level = AccessLevel.PRIVATE)
@AllArgsConstructor
@Getter
public class WorldRenderEvent implements Event {
    MatrixStack stack;
    float partialTicks;
    Matrix4f modelViewMatrix;
    Matrix4f projectionMatrix;

    public WorldRenderEvent(MatrixStack stack, float partialTicks) {
        this(stack, partialTicks, null, null);
    }

    public Matrix4f modelViewMatrix() {
        return modelViewMatrix;
    }

    public Matrix4f projectionMatrix() {
        return projectionMatrix;
    }
}
