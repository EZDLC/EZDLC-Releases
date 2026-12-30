package ezdlc.util.render;

import ezdlc.IMinecraft;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.util.ColorUtil;
import ezdlc.util.render.clientpipeline.ClientPipelines;
import lombok.Setter;
import lombok.experimental.UtilityClass;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Pair;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@UtilityClass
public class Render3D implements IMinecraft {
    private final Map<VoxelShape, Pair<List<Box>, List<Line>>> SHAPE_OUTLINES = new HashMap<>();
    private final Map<VoxelShape, List<Box>> SHAPE_BOXES = new HashMap<>();
    private final Vector3f SCRATCH_NORMAL = new Vector3f();

    public final List<Line> LINE_DEPTH = new ArrayList<>();
    public final List<Line> LINE = new ArrayList<>();
    public final List<Quad> QUAD_DEPTH = new ArrayList<>();
    public final List<Quad> QUAD = new ArrayList<>();
    public final List<Line> LINE_NO_DEPTH = new ArrayList<>();
    public final List<Quad> QUAD_NO_DEPTH = new ArrayList<>();
    public final List<GradientQuad> GRADIENT_QUAD = new ArrayList<>();
    public final List<GradientQuad> GRADIENT_QUAD_DEPTH = new ArrayList<>();

    public final Matrix4f lastProjMat = new Matrix4f();
    public final Matrix4f lastModMat = new Matrix4f();
    public final Matrix4f lastWorldSpaceMatrix = new Matrix4f();

    @Setter
    public MatrixStack.Entry lastWorldSpaceEntry = new MatrixStack().peek();
    @Setter
    public float lastTickDelta = 1.0f;
    @Setter
    public Vec3d lastCameraPos = Vec3d.ZERO;
    @Setter
    public Quaternionf lastCameraRotation = new Quaternionf();

    private double smoothY = 0;
    private double smoothY2 = 0;

    private double easeInOutSine(double t) {
        return -(Math.cos(Math.PI * t) - 1) / 2;
    }

    private double smoothSinAnimation(double input) {
        double sin = (Math.sin(input) + 1) / 2;
        return easeInOutSine(sin);
    }

    public void onWorldRender(WorldRenderEvent e) {
        if (mc.world == null || mc.player == null) return;

        MatrixStack matrices = e.getStack();
        VertexConsumerProvider.Immediate immediate = mc.getBufferBuilders().getEntityVertexConsumers();

        Vec3d cameraPos = lastCameraPos;

        renderGradientQuads(matrices, immediate, cameraPos);
        renderQuads(matrices, immediate, cameraPos);
        renderLines(matrices, immediate, cameraPos);
        renderNoDepthQuads(matrices, immediate, cameraPos);
        renderNoDepthLines(matrices, immediate, cameraPos);

        immediate.draw();
    }

    private void renderNoDepthLines(MatrixStack matrices, VertexConsumerProvider.Immediate immediate, Vec3d cameraPos) {
        if (LINE_NO_DEPTH.isEmpty()) return;
        VertexConsumer buffer = immediate.getBuffer(ClientPipelines.ESP_NO_DEPTH_LINES);
        for (Line line : LINE_NO_DEPTH) {
            drawSimpleLineVertex(matrices, buffer, line, cameraPos);
        }
        LINE_NO_DEPTH.clear();
    }

    private void renderNoDepthQuads(MatrixStack matrices, VertexConsumerProvider.Immediate immediate, Vec3d cameraPos) {
        if (QUAD_NO_DEPTH.isEmpty()) return;
        VertexConsumer buffer = immediate.getBuffer(ClientPipelines.ESP_NO_DEPTH_QUADS);
        for (Quad quad : QUAD_NO_DEPTH) {
            drawQuadVertex(matrices, buffer, quad, cameraPos);
        }
        QUAD_NO_DEPTH.clear();
    }

    private void renderLines(MatrixStack matrices, VertexConsumerProvider.Immediate immediate, Vec3d cameraPos) {
        if (LINE.isEmpty() && LINE_DEPTH.isEmpty()) return;

        VertexConsumer buffer = immediate.getBuffer(RenderLayers.lines());

        for (Line line : LINE) {
            drawLineVertex(matrices, buffer, line, cameraPos);
        }
        for (Line line : LINE_DEPTH) {
            drawLineVertex(matrices, buffer, line, cameraPos);
        }

        LINE.clear();
        LINE_DEPTH.clear();
    }

    private void drawLineVertex(MatrixStack matrices, VertexConsumer buffer, Line line, Vec3d cameraPos) {
        MatrixStack.Entry entry = matrices.peek();
        float nx = (float) (line.start.x - line.end.x);
        float ny = (float) (line.start.y - line.end.y);
        float nz = (float) (line.start.z - line.end.z);
        float lenSq = nx * nx + ny * ny + nz * nz;
        if (lenSq < 1e-8f) {
            SCRATCH_NORMAL.set(0, 1, 0);
        } else {
            float invLen = 1.0f / MathHelper.sqrt(lenSq);
            SCRATCH_NORMAL.set(nx * invLen, ny * invLen, nz * invLen);
        }

        float x1 = (float) (line.start.x - cameraPos.x);
        float y1 = (float) (line.start.y - cameraPos.y);
        float z1 = (float) (line.start.z - cameraPos.z);

        float x2 = (float) (line.end.x - cameraPos.x);
        float y2 = (float) (line.end.y - cameraPos.y);
        float z2 = (float) (line.end.z - cameraPos.z);

        buffer.vertex(entry, x1, y1, z1)
                .color(line.colorStart)
                .normal(entry, SCRATCH_NORMAL)
                .lineWidth(line.width);
        buffer.vertex(entry, x2, y2, z2)
                .color(line.colorEnd)
                .normal(entry, SCRATCH_NORMAL)
                .lineWidth(line.width);
    }

    private void drawSimpleLineVertex(MatrixStack matrices, VertexConsumer buffer, Line line, Vec3d cameraPos) {
        MatrixStack.Entry entry = matrices.peek();
        float x1 = (float) (line.start.x - cameraPos.x);
        float y1 = (float) (line.start.y - cameraPos.y);
        float z1 = (float) (line.start.z - cameraPos.z);
        float x2 = (float) (line.end.x - cameraPos.x);
        float y2 = (float) (line.end.y - cameraPos.y);
        float z2 = (float) (line.end.z - cameraPos.z);
        buffer.vertex(entry, x1, y1, z1).color(line.colorStart);
        buffer.vertex(entry, x2, y2, z2).color(line.colorEnd);
    }

    private void renderQuads(MatrixStack matrices, VertexConsumerProvider.Immediate immediate, Vec3d cameraPos) {
        if (QUAD.isEmpty() && QUAD_DEPTH.isEmpty()) return;

        VertexConsumer buffer = immediate.getBuffer(RenderLayers.debugFilledBox());

        for (Quad quad : QUAD) {
            drawQuadVertex(matrices, buffer, quad, cameraPos);
        }
        for (Quad quad : QUAD_DEPTH) {
            drawQuadVertex(matrices, buffer, quad, cameraPos);
        }

        QUAD.clear();
        QUAD_DEPTH.clear();
    }

    private void drawQuadVertex(MatrixStack matrices, VertexConsumer buffer, Quad quad, Vec3d cameraPos) {
        MatrixStack.Entry entry = matrices.peek();

        float x1 = (float) (quad.x.x - cameraPos.x);
        float y1 = (float) (quad.x.y - cameraPos.y);
        float z1 = (float) (quad.x.z - cameraPos.z);

        float x2 = (float) (quad.y.x - cameraPos.x);
        float y2 = (float) (quad.y.y - cameraPos.y);
        float z2 = (float) (quad.y.z - cameraPos.z);

        float x3 = (float) (quad.w.x - cameraPos.x);
        float y3 = (float) (quad.w.y - cameraPos.y);
        float z3 = (float) (quad.w.z - cameraPos.z);

        float x4 = (float) (quad.z.x - cameraPos.x);
        float y4 = (float) (quad.z.y - cameraPos.y);
        float z4 = (float) (quad.z.z - cameraPos.z);

        buffer.vertex(entry, x1, y1, z1).color(quad.color);
        buffer.vertex(entry, x2, y2, z2).color(quad.color);
        buffer.vertex(entry, x3, y3, z3).color(quad.color);
        buffer.vertex(entry, x4, y4, z4).color(quad.color);
    }

    private void renderGradientQuads(MatrixStack matrices, VertexConsumerProvider.Immediate immediate, Vec3d cameraPos) {
        if (GRADIENT_QUAD.isEmpty() && GRADIENT_QUAD_DEPTH.isEmpty()) return;

        VertexConsumer buffer = immediate.getBuffer(RenderLayers.debugFilledBox());

        for (GradientQuad quad : GRADIENT_QUAD) {
            drawGradientQuadVertex(matrices, buffer, quad, cameraPos);
        }
        for (GradientQuad quad : GRADIENT_QUAD_DEPTH) {
            drawGradientQuadVertex(matrices, buffer, quad, cameraPos);
        }

        GRADIENT_QUAD.clear();
        GRADIENT_QUAD_DEPTH.clear();
    }

    private void drawGradientQuadVertex(MatrixStack matrices, VertexConsumer buffer, GradientQuad quad, Vec3d cameraPos) {
        MatrixStack.Entry entry = matrices.peek();

        float x1 = (float) (quad.p1.x - cameraPos.x);
        float y1 = (float) (quad.p1.y - cameraPos.y);
        float z1 = (float) (quad.p1.z - cameraPos.z);

        float x2 = (float) (quad.p2.x - cameraPos.x);
        float y2 = (float) (quad.p2.y - cameraPos.y);
        float z2 = (float) (quad.p2.z - cameraPos.z);

        float x3 = (float) (quad.p3.x - cameraPos.x);
        float y3 = (float) (quad.p3.y - cameraPos.y);
        float z3 = (float) (quad.p3.z - cameraPos.z);

        float x4 = (float) (quad.p4.x - cameraPos.x);
        float y4 = (float) (quad.p4.y - cameraPos.y);
        float z4 = (float) (quad.p4.z - cameraPos.z);

        buffer.vertex(entry, x1, y1, z1).color(quad.c1);
        buffer.vertex(entry, x2, y2, z2).color(quad.c2);
        buffer.vertex(entry, x3, y3, z3).color(quad.c3);
        buffer.vertex(entry, x4, y4, z4).color(quad.c4);
    }

    public void drawRadiusCircle(Vec3d center, float radius, int color) {
        if (mc.player == null) return;

        double baseY = center.y;
        int fillColor = ColorUtil.multAlpha(color, 0.25f);

        int radiusInt = (int) Math.ceil(radius) + 1;

        for (int dx = -radiusInt; dx <= radiusInt; dx++) {
            for (int dz = -radiusInt; dz <= radiusInt; dz++) {
                boolean hasCornerInside = false;
                boolean hasCornerOutside = false;

                for (double ox = -0.5; ox <= 0.5; ox += 1.0) {
                    for (double oz = -0.5; oz <= 0.5; oz += 1.0) {
                        double cornerDist = Math.sqrt((dx + ox) * (dx + ox) + (dz + oz) * (dz + oz));
                        if (cornerDist <= radius) {
                            hasCornerInside = true;
                        } else {
                            hasCornerOutside = true;
                        }
                    }
                }

                if (hasCornerInside && hasCornerOutside) {
                    double x = center.x + dx;
                    double z = center.z + dz;

                    Box box = new Box(
                            x - 0.5, baseY, z - 0.5,
                            x + 0.5, baseY + 1, z + 0.5
                    );

                    drawBoxWithCross(box, color, fillColor, 2f);
                }
            }
        }
    }

    public void drawBoxWithCross(Box box, int lineColor, int fillColor, float lineWidth) {
        double x1 = box.minX;
        double y1 = box.minY;
        double z1 = box.minZ;
        double x2 = box.maxX;
        double y2 = box.maxY;
        double z2 = box.maxZ;

        drawQuad(new Vec3d(x1, y1, z1), new Vec3d(x2, y1, z1), new Vec3d(x2, y1, z2), new Vec3d(x1, y1, z2), fillColor, false);
        drawQuad(new Vec3d(x1, y1, z1), new Vec3d(x1, y2, z1), new Vec3d(x2, y2, z1), new Vec3d(x2, y1, z1), fillColor, false);
        drawQuad(new Vec3d(x2, y1, z1), new Vec3d(x2, y2, z1), new Vec3d(x2, y2, z2), new Vec3d(x2, y1, z2), fillColor, false);
        drawQuad(new Vec3d(x1, y1, z2), new Vec3d(x2, y1, z2), new Vec3d(x2, y2, z2), new Vec3d(x1, y2, z2), fillColor, false);
        drawQuad(new Vec3d(x1, y1, z1), new Vec3d(x1, y1, z2), new Vec3d(x1, y2, z2), new Vec3d(x1, y2, z1), fillColor, false);
        drawQuad(new Vec3d(x1, y2, z1), new Vec3d(x1, y2, z2), new Vec3d(x2, y2, z2), new Vec3d(x2, y2, z1), fillColor, false);

        drawLine(new Vec3d(x1, y1, z1), new Vec3d(x2, y1, z1), lineColor, lineWidth, false);
        drawLine(new Vec3d(x2, y1, z1), new Vec3d(x2, y1, z2), lineColor, lineWidth, false);
        drawLine(new Vec3d(x2, y1, z2), new Vec3d(x1, y1, z2), lineColor, lineWidth, false);
        drawLine(new Vec3d(x1, y1, z2), new Vec3d(x1, y1, z1), lineColor, lineWidth, false);
        drawLine(new Vec3d(x1, y1, z2), new Vec3d(x1, y2, z2), lineColor, lineWidth, false);
        drawLine(new Vec3d(x1, y1, z1), new Vec3d(x1, y2, z1), lineColor, lineWidth, false);
        drawLine(new Vec3d(x2, y1, z2), new Vec3d(x2, y2, z2), lineColor, lineWidth, false);
        drawLine(new Vec3d(x2, y1, z1), new Vec3d(x2, y2, z1), lineColor, lineWidth, false);
        drawLine(new Vec3d(x1, y2, z1), new Vec3d(x2, y2, z1), lineColor, lineWidth, false);
        drawLine(new Vec3d(x2, y2, z1), new Vec3d(x2, y2, z2), lineColor, lineWidth, false);
        drawLine(new Vec3d(x2, y2, z2), new Vec3d(x1, y2, z2), lineColor, lineWidth, false);
        drawLine(new Vec3d(x1, y2, z2), new Vec3d(x1, y2, z1), lineColor, lineWidth, false);

        int crossColor = ColorUtil.multAlpha(lineColor, 0.6f);
        float crossWidth = lineWidth * 0.8f;

        drawLine(new Vec3d(x1, y1, z1), new Vec3d(x2, y1, z2), crossColor, crossWidth, false);
        drawLine(new Vec3d(x2, y1, z1), new Vec3d(x1, y1, z2), crossColor, crossWidth, false);

        drawLine(new Vec3d(x1, y2, z1), new Vec3d(x2, y2, z2), crossColor, crossWidth, false);
        drawLine(new Vec3d(x2, y2, z1), new Vec3d(x1, y2, z2), crossColor, crossWidth, false);

        drawLine(new Vec3d(x1, y1, z1), new Vec3d(x2, y2, z1), crossColor, crossWidth, false);
        drawLine(new Vec3d(x2, y1, z1), new Vec3d(x1, y2, z1), crossColor, crossWidth, false);

        drawLine(new Vec3d(x1, y1, z2), new Vec3d(x2, y2, z2), crossColor, crossWidth, false);
        drawLine(new Vec3d(x2, y1, z2), new Vec3d(x1, y2, z2), crossColor, crossWidth, false);

        drawLine(new Vec3d(x1, y1, z1), new Vec3d(x1, y2, z2), crossColor, crossWidth, false);
        drawLine(new Vec3d(x1, y1, z2), new Vec3d(x1, y2, z1), crossColor, crossWidth, false);

        drawLine(new Vec3d(x2, y1, z1), new Vec3d(x2, y2, z2), crossColor, crossWidth, false);
        drawLine(new Vec3d(x2, y1, z2), new Vec3d(x2, y2, z1), crossColor, crossWidth, false);
    }

    public void drawBoxWithCrossFull(Box box, int lineColor, int fillColor, float lineWidth) {
        double x1 = box.minX;
        double y1 = box.minY;
        double z1 = box.minZ;
        double x2 = box.maxX;
        double y2 = box.maxY;
        double z2 = box.maxZ;

        drawQuad(new Vec3d(x1, y1, z1), new Vec3d(x2, y1, z1), new Vec3d(x2, y1, z2), new Vec3d(x1, y1, z2), fillColor, false);
        drawQuad(new Vec3d(x1, y1, z1), new Vec3d(x1, y2, z1), new Vec3d(x2, y2, z1), new Vec3d(x2, y1, z1), fillColor, false);
        drawQuad(new Vec3d(x2, y1, z1), new Vec3d(x2, y2, z1), new Vec3d(x2, y2, z2), new Vec3d(x2, y1, z2), fillColor, false);
        drawQuad(new Vec3d(x1, y1, z2), new Vec3d(x2, y1, z2), new Vec3d(x2, y2, z2), new Vec3d(x1, y2, z2), fillColor, false);
        drawQuad(new Vec3d(x1, y1, z1), new Vec3d(x1, y1, z2), new Vec3d(x1, y2, z2), new Vec3d(x1, y2, z1), fillColor, false);
        drawQuad(new Vec3d(x1, y2, z1), new Vec3d(x1, y2, z2), new Vec3d(x2, y2, z2), new Vec3d(x2, y2, z1), fillColor, false);

        drawQuad(new Vec3d(x1, y1, z2), new Vec3d(x2, y1, z2), new Vec3d(x2, y1, z1), new Vec3d(x1, y1, z1), fillColor, false);
        drawQuad(new Vec3d(x2, y1, z1), new Vec3d(x2, y2, z1), new Vec3d(x1, y2, z1), new Vec3d(x1, y1, z1), fillColor, false);
        drawQuad(new Vec3d(x2, y1, z2), new Vec3d(x2, y2, z2), new Vec3d(x2, y2, z1), new Vec3d(x2, y1, z1), fillColor, false);
        drawQuad(new Vec3d(x1, y2, z2), new Vec3d(x2, y2, z2), new Vec3d(x2, y1, z2), new Vec3d(x1, y1, z2), fillColor, false);
        drawQuad(new Vec3d(x1, y2, z1), new Vec3d(x1, y2, z2), new Vec3d(x1, y1, z2), new Vec3d(x1, y1, z1), fillColor, false);
        drawQuad(new Vec3d(x2, y2, z1), new Vec3d(x2, y2, z2), new Vec3d(x1, y2, z2), new Vec3d(x1, y2, z1), fillColor, false);

        drawLine(new Vec3d(x1, y1, z1), new Vec3d(x2, y1, z1), lineColor, lineWidth, false);
        drawLine(new Vec3d(x2, y1, z1), new Vec3d(x2, y1, z2), lineColor, lineWidth, false);
        drawLine(new Vec3d(x2, y1, z2), new Vec3d(x1, y1, z2), lineColor, lineWidth, false);
        drawLine(new Vec3d(x1, y1, z2), new Vec3d(x1, y1, z1), lineColor, lineWidth, false);
        drawLine(new Vec3d(x1, y1, z2), new Vec3d(x1, y2, z2), lineColor, lineWidth, false);
        drawLine(new Vec3d(x1, y1, z1), new Vec3d(x1, y2, z1), lineColor, lineWidth, false);
        drawLine(new Vec3d(x2, y1, z2), new Vec3d(x2, y2, z2), lineColor, lineWidth, false);
        drawLine(new Vec3d(x2, y1, z1), new Vec3d(x2, y2, z1), lineColor, lineWidth, false);
        drawLine(new Vec3d(x1, y2, z1), new Vec3d(x2, y2, z1), lineColor, lineWidth, false);
        drawLine(new Vec3d(x2, y2, z1), new Vec3d(x2, y2, z2), lineColor, lineWidth, false);
        drawLine(new Vec3d(x2, y2, z2), new Vec3d(x1, y2, z2), lineColor, lineWidth, false);
        drawLine(new Vec3d(x1, y2, z2), new Vec3d(x1, y2, z1), lineColor, lineWidth, false);

        int crossColor = ColorUtil.multAlpha(lineColor, 0.6f);
        float crossWidth = lineWidth * 0.8f;

        drawLine(new Vec3d(x1, y1, z1), new Vec3d(x2, y1, z2), crossColor, crossWidth, false);
        drawLine(new Vec3d(x2, y1, z1), new Vec3d(x1, y1, z2), crossColor, crossWidth, false);

        drawLine(new Vec3d(x1, y2, z1), new Vec3d(x2, y2, z2), crossColor, crossWidth, false);
        drawLine(new Vec3d(x2, y2, z1), new Vec3d(x1, y2, z2), crossColor, crossWidth, false);

        drawLine(new Vec3d(x1, y1, z1), new Vec3d(x2, y2, z1), crossColor, crossWidth, false);
        drawLine(new Vec3d(x2, y1, z1), new Vec3d(x1, y2, z1), crossColor, crossWidth, false);

        drawLine(new Vec3d(x1, y1, z2), new Vec3d(x2, y2, z2), crossColor, crossWidth, false);
        drawLine(new Vec3d(x2, y1, z2), new Vec3d(x1, y2, z2), crossColor, crossWidth, false);

        drawLine(new Vec3d(x1, y1, z1), new Vec3d(x1, y2, z2), crossColor, crossWidth, false);
        drawLine(new Vec3d(x1, y1, z2), new Vec3d(x1, y2, z1), crossColor, crossWidth, false);

        drawLine(new Vec3d(x2, y1, z1), new Vec3d(x2, y2, z2), crossColor, crossWidth, false);
        drawLine(new Vec3d(x2, y1, z2), new Vec3d(x2, y2, z1), crossColor, crossWidth, false);
    }

    private double lerp(double start, double end, double delta) {
        return start + (end - start) * delta;
    }

    public void drawGradientQuad(Vec3d p1, Vec3d p2, Vec3d p3, Vec3d p4, int c1, int c2, int c3, int c4, boolean depth) {
        GradientQuad quad = new GradientQuad(p1, p2, p3, p4, c1, c2, c3, c4);
        if (depth) GRADIENT_QUAD_DEPTH.add(quad);
        else GRADIENT_QUAD.add(quad);
    }

    public void drawLineGradient(Vec3d start, Vec3d end, int colorStart, int colorEnd, float width, boolean depth) {
        Line line = new Line(null, start, end, colorStart, colorEnd, width);
        if (depth) LINE_DEPTH.add(line);
        else LINE_NO_DEPTH.add(line);
    }

    public Vector3f getNormal(Vector3f start, Vector3f end) {
        Vector3f normal = new Vector3f(start).sub(end);
        float sqrt = MathHelper.sqrt(normal.lengthSquared());
        if (sqrt < 0.0001f) return new Vector3f(0, 1, 0);
        return normal.div(sqrt);
    }

    public void drawShape(BlockPos blockPos, VoxelShape voxelShape, int color, float width) {
        drawShape(blockPos, voxelShape, color, width, true, false);
    }

    public void drawShape(BlockPos blockPos, VoxelShape voxelShape, int color, float width, boolean fill, boolean depth) {
        List<Box> boxes = SHAPE_BOXES.get(voxelShape);
        if (boxes == null) {
            if (SHAPE_BOXES.size() > 512) {
                SHAPE_BOXES.clear();
            }
            boxes = voxelShape.getBoundingBoxes();
            SHAPE_BOXES.put(voxelShape, boxes);
        }
        for (int i = 0, size = boxes.size(); i < size; i++) {
            Box offsetBox = boxes.get(i).offset(blockPos);
            drawBox(offsetBox, color, width, true, fill, depth);
        }
    }

    public void drawShapeAlternative(BlockPos blockPos, VoxelShape voxelShape, int color, float width, boolean fill, boolean depth) {
        Vec3d vec3d = Vec3d.of(blockPos);

        Pair<List<Box>, List<Line>> pair = SHAPE_OUTLINES.get(voxelShape);
        if (pair == null) {
            if (SHAPE_OUTLINES.size() > 512) {
                SHAPE_OUTLINES.clear();
            }
            List<Line> lines = new ArrayList<>();
            voxelShape.forEachEdge((minX, minY, minZ, maxX, maxY, maxZ) ->
                    lines.add(new Line(null, new Vec3d(minX, minY, minZ), new Vec3d(maxX, maxY, maxZ), 0, 0, 0)));
            pair = new Pair<>(voxelShape.getBoundingBoxes(), lines);
            SHAPE_OUTLINES.put(voxelShape, pair);
        }
        if (fill) {
            List<Box> boxes = pair.getLeft();
            for (int i = 0, size = boxes.size(); i < size; i++) {
                drawBox(boxes.get(i).offset(vec3d), color, width, false, true, depth);
            }
        }
        List<Line> lines = pair.getRight();
        for (int i = 0, size = lines.size(); i < size; i++) {
            Line line = lines.get(i);
            drawLine(line.start.add(vec3d), line.end.add(vec3d), color, width, depth);
        }
    }

    public void drawBox(Box box, int fillColor, int outlineColor, float width, boolean depth) {
        double x1 = box.minX, y1 = box.minY, z1 = box.minZ;
        double x2 = box.maxX, y2 = box.maxY, z2 = box.maxZ;

        Vec3d c000 = new Vec3d(x1, y1, z1);
        Vec3d c100 = new Vec3d(x2, y1, z1);
        Vec3d c101 = new Vec3d(x2, y1, z2);
        Vec3d c001 = new Vec3d(x1, y1, z2);
        Vec3d c010 = new Vec3d(x1, y2, z1);
        Vec3d c110 = new Vec3d(x2, y2, z1);
        Vec3d c111 = new Vec3d(x2, y2, z2);
        Vec3d c011 = new Vec3d(x1, y2, z2);

        List<Quad> quadList = depth ? QUAD_DEPTH : QUAD_NO_DEPTH;
        List<Line> lineList = depth ? LINE_DEPTH : LINE_NO_DEPTH;

        quadList.add(new Quad(null, c000, c100, c101, c001, fillColor));
        quadList.add(new Quad(null, c000, c010, c110, c100, fillColor));
        quadList.add(new Quad(null, c100, c110, c111, c101, fillColor));
        quadList.add(new Quad(null, c001, c101, c111, c011, fillColor));
        quadList.add(new Quad(null, c000, c001, c011, c010, fillColor));
        quadList.add(new Quad(null, c010, c011, c111, c110, fillColor));

        lineList.add(new Line(null, c000, c100, outlineColor, outlineColor, width));
        lineList.add(new Line(null, c100, c101, outlineColor, outlineColor, width));
        lineList.add(new Line(null, c101, c001, outlineColor, outlineColor, width));
        lineList.add(new Line(null, c001, c000, outlineColor, outlineColor, width));
        lineList.add(new Line(null, c001, c011, outlineColor, outlineColor, width));
        lineList.add(new Line(null, c000, c010, outlineColor, outlineColor, width));
        lineList.add(new Line(null, c101, c111, outlineColor, outlineColor, width));
        lineList.add(new Line(null, c100, c110, outlineColor, outlineColor, width));
        lineList.add(new Line(null, c010, c110, outlineColor, outlineColor, width));
        lineList.add(new Line(null, c110, c111, outlineColor, outlineColor, width));
        lineList.add(new Line(null, c111, c011, outlineColor, outlineColor, width));
        lineList.add(new Line(null, c011, c010, outlineColor, outlineColor, width));
    }

    public void drawBox(Box box, int color, float width) {
        drawBox(box, color, width, true, true, false);
    }

    public void drawBox(Box box, int color, float width, boolean line, boolean fill, boolean depth) {
        drawBox(null, box, color, width, line, fill, depth);
    }

    public void drawBox(MatrixStack.Entry entry, Box box, int color, float width, boolean line, boolean fill, boolean depth) {
        double x1 = box.minX;
        double y1 = box.minY;
        double z1 = box.minZ;
        double x2 = box.maxX;
        double y2 = box.maxY;
        double z2 = box.maxZ;

        Vec3d c000 = new Vec3d(x1, y1, z1);
        Vec3d c100 = new Vec3d(x2, y1, z1);
        Vec3d c101 = new Vec3d(x2, y1, z2);
        Vec3d c001 = new Vec3d(x1, y1, z2);
        Vec3d c010 = new Vec3d(x1, y2, z1);
        Vec3d c110 = new Vec3d(x2, y2, z1);
        Vec3d c111 = new Vec3d(x2, y2, z2);
        Vec3d c011 = new Vec3d(x1, y2, z2);

        if (fill) {
            int fillColor = ColorUtil.multAlpha(color, 0.3f);
            drawQuad(entry, c000, c100, c101, c001, fillColor, depth);
            drawQuad(entry, c000, c010, c110, c100, fillColor, depth);
            drawQuad(entry, c100, c110, c111, c101, fillColor, depth);
            drawQuad(entry, c001, c101, c111, c011, fillColor, depth);
            drawQuad(entry, c000, c001, c011, c010, fillColor, depth);
            drawQuad(entry, c010, c011, c111, c110, fillColor, depth);
        }

        if (line) {
            drawLine(entry, c000, c100, color, color, width, depth);
            drawLine(entry, c100, c101, color, color, width, depth);
            drawLine(entry, c101, c001, color, color, width, depth);
            drawLine(entry, c001, c000, color, color, width, depth);
            drawLine(entry, c001, c011, color, color, width, depth);
            drawLine(entry, c000, c010, color, color, width, depth);
            drawLine(entry, c101, c111, color, color, width, depth);
            drawLine(entry, c100, c110, color, color, width, depth);
            drawLine(entry, c010, c110, color, color, width, depth);
            drawLine(entry, c110, c111, color, color, width, depth);
            drawLine(entry, c111, c011, color, color, width, depth);
            drawLine(entry, c011, c010, color, color, width, depth);
        }
    }

    public void drawLine(MatrixStack.Entry entry, double minX, double minY, double minZ, double maxX, double maxY, double maxZ, int color, float width, boolean depth) {
        drawLine(entry, new Vec3d(minX, minY, minZ), new Vec3d(maxX, maxY, maxZ), color, color, width, depth);
    }

    public void drawLine(Vec3d start, Vec3d end, int color, float width, boolean depth) {
        drawLine(null, start, end, color, color, width, depth);
    }

    public void drawLine(MatrixStack.Entry entry, Vec3d start, Vec3d end, int colorStart, int colorEnd, float width, boolean depth) {
        Line line = new Line(entry, start, end, colorStart, colorEnd, width);
        if (depth) LINE_DEPTH.add(line);
        else LINE.add(line);
    }

    public void drawQuad(Vec3d x, Vec3d y, Vec3d w, Vec3d z, int color, boolean depth) {
        drawQuad(null, x, y, w, z, color, depth);
    }

    public void drawQuad(MatrixStack.Entry entry, Vec3d x, Vec3d y, Vec3d w, Vec3d z, int color, boolean depth) {
        Quad quad = new Quad(entry, x, y, w, z, color);
        if (depth) QUAD_DEPTH.add(quad);
        else QUAD.add(quad);
    }

    public void drawQuadNoDepth(Vec3d x, Vec3d y, Vec3d w, Vec3d z, int color) {
        QUAD_NO_DEPTH.add(new Quad(null, x, y, w, z, color));
    }

    public void drawLineNoDepth(Vec3d start, Vec3d end, int color, float width) {
        LINE_NO_DEPTH.add(new Line(null, start, end, color, color, width));
    }

    public void resetCircleSmoothing() {
        smoothY = 0;
        smoothY2 = 0;
    }

    public record Line(MatrixStack.Entry entry, Vec3d start, Vec3d end, int colorStart, int colorEnd, float width) {
    }

    public record Quad(MatrixStack.Entry entry, Vec3d x, Vec3d y, Vec3d w, Vec3d z, int color) {
    }

    public record GradientQuad(Vec3d p1, Vec3d p2, Vec3d p3, Vec3d p4, int c1, int c2, int c3, int c4) {
    }
}