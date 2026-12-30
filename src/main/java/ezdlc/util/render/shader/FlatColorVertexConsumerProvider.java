package ezdlc.util.render.shader;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;

import java.util.IdentityHashMap;
import java.util.Map;

public class FlatColorVertexConsumerProvider implements VertexConsumerProvider {
    private VertexConsumerProvider delegate;
    private int r, g, b, a;
    private final Map<VertexConsumer, FlatColorVertexConsumer> consumerCache = new IdentityHashMap<>(4);

    public FlatColorVertexConsumerProvider() {
    }

    public FlatColorVertexConsumerProvider(VertexConsumerProvider delegate, int color, float alpha) {
        update(delegate, color, alpha);
    }

    public void update(VertexConsumerProvider delegate, int color, float alpha) {
        this.delegate = delegate;
        this.r = (color >> 16) & 0xFF;
        this.g = (color >> 8) & 0xFF;
        this.b = color & 0xFF;
        this.a = (int) (alpha * 255);
    }

    @Override
    public VertexConsumer getBuffer(RenderLayer layer) {
        VertexConsumer buffer = delegate.getBuffer(layer);
        FlatColorVertexConsumer wrapper = consumerCache.get(buffer);
        if (wrapper == null) {
            if (consumerCache.size() > 64) {
                consumerCache.clear();
            }
            wrapper = new FlatColorVertexConsumer(buffer);
            consumerCache.put(buffer, wrapper);
        }
        wrapper.setColor(r, g, b, a);
        return wrapper;
    }

    private static class FlatColorVertexConsumer implements VertexConsumer {
        private final VertexConsumer delegate;
        private int r, g, b, a;

        FlatColorVertexConsumer(VertexConsumer delegate) {
            this.delegate = delegate;
        }

        void setColor(int r, int g, int b, int a) {
            this.r = r;
            this.g = g;
            this.b = b;
            this.a = a;
        }

        @Override
        public VertexConsumer vertex(float x, float y, float z) {
            delegate.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            delegate.color(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer color(int argb) {
            delegate.color(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer texture(float u, float v) {
            delegate.texture(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlay(int u, int v) {
            delegate.overlay(u, v);
            return this;
        }

        @Override
        public VertexConsumer light(int u, int v) {
            delegate.light(u, v);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            delegate.normal(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer lineWidth(float width) {
            delegate.lineWidth(width);
            return this;
        }
    }
}