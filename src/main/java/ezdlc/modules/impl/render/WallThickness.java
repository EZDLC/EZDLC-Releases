package ezdlc.modules.impl.render;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.DrawEvent;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.category.ModuleSubcategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.SeparatorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.ColorUtil;
import ezdlc.util.Instance;
import ezdlc.util.animations.Easings;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.Render3D;
import ezdlc.util.render.font.Fonts;
import lombok.Getter;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.GameMode;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.Locale;

@Getter
public class WallThickness extends ModuleStructure {

    public static WallThickness getInstance() {
        return Instance.get(WallThickness.class);
    }

    ColorSetting lowColor = new ColorSetting("Low Color (0-1.0)", "Color when thickness <= 1.0")
            .value(0xFF66FF33);

    ColorSetting midColor = new ColorSetting("Medium Color (1.0-1.5)", "Color when thickness 1.0 - 1.5")
            .value(0xFFFF9900);

    ColorSetting highColor = new ColorSetting("High Color (1.5+)", "Color when thickness > 1.5")
            .value(0xFFFF3333);

    SliderSettings quadSize = new SliderSettings("Quad Size", "Size of the highlight quad")
            .setValue(0.15F)
            .range(0.05F, 0.50F);

    SliderSettings fillAlpha = new SliderSettings("Fill Alpha", "Quad fill opacity")
            .setValue(0.35F)
            .range(0.0F, 1.0F);

    BooleanSetting outline = new BooleanSetting("Outline", "Render quad outline")
            .setValue(true);

    SliderSettings outlineAlpha = new SliderSettings("Outline Alpha", "Quad outline opacity")
            .setValue(0.9F)
            .range(0.0F, 1.0F)
            .visible(outline::isValue);

    SliderSettings lineWidth = new SliderSettings("Line Width", "Quad outline thickness")
            .setValue(1.5F)
            .range(0.5F, 4.0F)
            .visible(outline::isValue);

    BooleanSetting showText = new BooleanSetting("Show Text", "Display thickness text below crosshair")
            .setValue(true);

    SliderSettings textSize = new SliderSettings("Text Size", "Font size of thickness text")
            .setValue(6.5F)
            .range(4.0F, 12.0F)
            .visible(showText::isValue);

    SliderSettings textOffset = new SliderSettings("Text Offset", "Y offset below crosshair")
            .setValue(12.0F)
            .range(5.0F, 40.0F)
            .visible(showText::isValue);

    BooleanSetting textBackground = new BooleanSetting("Background", "Subtle text background")
            .setValue(false)
            .visible(showText::isValue);

    SliderSettings maxDistance = new SliderSettings("Max Distance", "Maximum raycast distance")
            .setValue(50.0F)
            .range(5.0F, 100.0F);

    SliderSettings maxWallSearch = new SliderSettings("Max Search", "Maximum wall depth search")
            .setValue(10.0F)
            .range(0.5F, 30.0F);

    private final BlockPos.Mutable mutablePos = new BlockPos.Mutable();

    private boolean hasTarget = false;
    private double targetThickness = 0.0;
    private double lastFormattedThickness = -1.0;
    private double lastFormattedMaxSearch = -1.0;
    private String cachedText = "0.00";
    private String prevCachedText = "0.00";

    private Vec3d quadV1;
    private Vec3d quadV2;
    private Vec3d quadV3;
    private Vec3d quadV4;
    private int targetColor;
    private int prevTargetColor;
    private int animFromColor;
    private long colorAnimStartTime;
    private long textAnimStartTime;
    private Vec3d cachedEyePos;
    private float cachedYaw = Float.NaN;
    private float cachedPitch = Float.NaN;
    private double cachedMaxDist = -1.0;
    private double cachedMaxSearch = -1.0;

    public WallThickness() {
        super("WallThickness", "Shows wall thickness of targeted blocks", ModuleCategory.RENDER);
        setSubcategory(ModuleSubcategory.RENDER_OVERLAY);
        settings(
                new SeparatorSetting("Colors"),
                lowColor, midColor, highColor,
                new SeparatorSetting("Quad"),
                quadSize, fillAlpha, outline, outlineAlpha, lineWidth,
                new SeparatorSetting("Crosshair Text"),
                showText, textSize, textOffset, textBackground,
                new SeparatorSetting("Detection"),
                maxDistance, maxWallSearch
        );
    }

    @Override
    public void deactivate() {
        hasTarget = false;
        targetThickness = 0.0;
        lastFormattedThickness = -1.0;
        lastFormattedMaxSearch = -1.0;
        cachedText = "0.00";
        prevCachedText = "0.00";
        quadV1 = null;
        quadV2 = null;
        quadV3 = null;
        quadV4 = null;
        prevTargetColor = 0;
        animFromColor = 0;
        colorAnimStartTime = 0L;
        textAnimStartTime = 0L;
        cachedEyePos = null;
        cachedYaw = Float.NaN;
        cachedPitch = Float.NaN;
        cachedMaxDist = -1.0;
        cachedMaxSearch = -1.0;
    }

    private boolean isSolidBlock(World world, BlockPos pos, BlockState state) {
        if (state == null || state.isAir()) return false;
        if (!state.getFluidState().isEmpty()) return false;
        Block block = state.getBlock();
        if (block == Blocks.GLOW_LICHEN
                || block == Blocks.SHORT_GRASS
                || block == Blocks.TALL_GRASS
                || block == Blocks.IRON_CHAIN
                || block == Blocks.GLASS_PANE
                || block == Blocks.GLASS
                || block == Blocks.BARRIER
                || block == Blocks.LIGHT) {
            return false;
        }
        return !state.getCollisionShape(world, pos).isEmpty();
    }

    private boolean isPointSolid(World world, double x, double y, double z) {
        int bx = MathHelper.floor(x);
        int by = MathHelper.floor(y);
        int bz = MathHelper.floor(z);
        mutablePos.set(bx, by, bz);

        BlockState state = world.getBlockState(mutablePos);
        if (!isSolidBlock(world, mutablePos, state)) return false;

        if (state.isFullCube(world, mutablePos)) {
            return true;
        }

        VoxelShape shape = state.getCollisionShape(world, mutablePos);
        if (shape.isEmpty()) return false;

        double localX = x - bx;
        double localY = y - by;
        double localZ = z - bz;

        for (Box box : shape.getBoundingBoxes()) {
            if (localX >= box.minX - 1e-4 && localX <= box.maxX + 1e-4
                    && localY >= box.minY - 1e-4 && localY <= box.maxY + 1e-4
                    && localZ >= box.minZ - 1e-4 && localZ <= box.maxZ + 1e-4) {
                return true;
            }
        }
        return false;
    }

    private BlockHitResult raycastSolidBlock(World world, Vec3d start, Vec3d dir, double distance) {
        Vec3d currentStart = start;
        Vec3d end = start.add(dir.multiply(distance));
        for (int i = 0; i < 4; i++) {
            BlockHitResult hit = world.raycast(new RaycastContext(
                    currentStart, end, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player
            ));
            if (hit == null || hit.getType() != HitResult.Type.BLOCK) {
                return null;
            }
            BlockPos pos = hit.getBlockPos();
            BlockState state = world.getBlockState(pos);
            if (isSolidBlock(world, pos, state)) {
                return hit;
            }
            currentStart = hit.getPos().add(dir.multiply(0.02));
            if (currentStart.squaredDistanceTo(start) >= distance * distance) {
                break;
            }
        }
        return null;
    }

    private double calculateWallThickness(World world, Vec3d entryPoint, Vec3d dir, double maxSearch) {
        double curX = entryPoint.x + dir.x * 0.005;
        double curY = entryPoint.y + dir.y * 0.005;
        double curZ = entryPoint.z + dir.z * 0.005;

        if (!isPointSolid(world, curX, curY, curZ)) {
            return 0.0;
        }

        double traveled = 0.005;

        while (traveled < maxSearch) {
            int bx = MathHelper.floor(curX);
            int by = MathHelper.floor(curY);
            int bz = MathHelper.floor(curZ);
            mutablePos.set(bx, by, bz);

            BlockState state = world.getBlockState(mutablePos);
            if (!isSolidBlock(world, mutablePos, state)) {
                break;
            }

            VoxelShape shape = state.getCollisionShape(world, mutablePos);
            if (shape.isEmpty()) {
                break;
            }

            if (state.isFullCube(world, mutablePos)) {
                double tx = dir.x > 1e-9 ? (bx + 1.0 - curX) / dir.x : (dir.x < -1e-9 ? (bx - curX) / dir.x : Double.MAX_VALUE);
                double ty = dir.y > 1e-9 ? (by + 1.0 - curY) / dir.y : (dir.y < -1e-9 ? (by - curY) / dir.y : Double.MAX_VALUE);
                double tz = dir.z > 1e-9 ? (bz + 1.0 - curZ) / dir.z : (dir.z < -1e-9 ? (bz - curZ) / dir.z : Double.MAX_VALUE);

                double distToExit = Math.min(tx, Math.min(ty, tz));
                if (distToExit > 0 && distToExit < maxSearch - traveled) {
                    traveled += distToExit + 1e-4;
                    curX = entryPoint.x + dir.x * traveled;
                    curY = entryPoint.y + dir.y * traveled;
                    curZ = entryPoint.z + dir.z * traveled;
                    continue;
                }
            }

            double step = 0.04;
            traveled += step;
            curX = entryPoint.x + dir.x * traveled;
            curY = entryPoint.y + dir.y * traveled;
            curZ = entryPoint.z + dir.z * traveled;

            if (!isPointSolid(world, curX, curY, curZ)) {
                double low = traveled - step;
                double high = traveled;
                for (int i = 0; i < 6; i++) {
                    double mid = (low + high) * 0.5;
                    if (isPointSolid(world, entryPoint.x + dir.x * mid, entryPoint.y + dir.y * mid, entryPoint.z + dir.z * mid)) {
                        low = mid;
                    } else {
                        high = mid;
                    }
                }
                return (low + high) * 0.5;
            }
        }

        if (traveled >= maxSearch) {
            return maxSearch;
        }

        double low = Math.max(0.0, traveled - 0.05);
        double high = traveled;
        for (int i = 0; i < 6; i++) {
            double mid = (low + high) * 0.5;
            if (isPointSolid(world, entryPoint.x + dir.x * mid, entryPoint.y + dir.y * mid, entryPoint.z + dir.z * mid)) {
                low = mid;
            } else {
                high = mid;
            }
        }
        return (low + high) * 0.5;
    }

    public int getColor(double thickness) {
        if (thickness <= 1.0) {
            return lowColor.getColor();
        } else if (thickness <= 1.5) {
            return midColor.getColor();
        } else {
            return highColor.getColor();
        }
    }

    private String formatThickness(double thickness, double maxSearch) {
        if (thickness <= maxSearch) {
            return String.format(Locale.US, "%.2f", thickness);
        }
        double rounded = roundToHalf(thickness);
        if (rounded == (long) rounded) {
            return ((long) rounded) + "+";
        }
        return String.format(Locale.US, "%.1f+", rounded);
    }

    private double roundToHalf(double val) {
        double base = Math.floor(val);
        double frac = val - base;
        if (frac < 0.25) {
            return base;
        } else if (frac <= 0.65) {
            return base + 0.5;
        } else {
            return base + 1.0;
        }
    }

    private void computeQuadVertices(Vec3d pos, Direction side) {
        double s = quadSize.getValue() / 2.0;
        double nx = side.getOffsetX() * 0.002;
        double ny = side.getOffsetY() * 0.002;
        double nz = side.getOffsetZ() * 0.002;

        double px = pos.x + nx;
        double py = pos.y + ny;
        double pz = pos.z + nz;

        switch (side) {
            case UP -> {
                quadV1 = new Vec3d(px - s, py, pz - s);
                quadV2 = new Vec3d(px + s, py, pz - s);
                quadV3 = new Vec3d(px + s, py, pz + s);
                quadV4 = new Vec3d(px - s, py, pz + s);
            }
            case DOWN -> {
                quadV1 = new Vec3d(px - s, py, pz + s);
                quadV2 = new Vec3d(px + s, py, pz + s);
                quadV3 = new Vec3d(px + s, py, pz - s);
                quadV4 = new Vec3d(px - s, py, pz - s);
            }
            case NORTH -> {
                quadV1 = new Vec3d(px + s, py - s, pz);
                quadV2 = new Vec3d(px - s, py - s, pz);
                quadV3 = new Vec3d(px - s, py + s, pz);
                quadV4 = new Vec3d(px + s, py + s, pz);
            }
            case SOUTH -> {
                quadV1 = new Vec3d(px - s, py - s, pz);
                quadV2 = new Vec3d(px + s, py - s, pz);
                quadV3 = new Vec3d(px + s, py + s, pz);
                quadV4 = new Vec3d(px - s, py + s, pz);
            }
            case WEST -> {
                quadV1 = new Vec3d(px, py - s, pz - s);
                quadV2 = new Vec3d(px, py - s, pz + s);
                quadV3 = new Vec3d(px, py + s, pz + s);
                quadV4 = new Vec3d(px, py + s, pz - s);
            }
            case EAST -> {
                quadV1 = new Vec3d(px, py - s, pz + s);
                quadV2 = new Vec3d(px, py - s, pz - s);
                quadV3 = new Vec3d(px, py + s, pz - s);
                quadV4 = new Vec3d(px, py + s, pz + s);
            }
        }
    }

    private void updateColorAnimation(int targetCol) {
        long now = System.currentTimeMillis();
        if (colorAnimStartTime == 0L || prevTargetColor == 0) {
            animFromColor = targetCol;
            prevTargetColor = targetCol;
            colorAnimStartTime = now;
            return;
        }
        if (targetCol != prevTargetColor) {
            animFromColor = getCurrentAnimatedColor(now);
            prevTargetColor = targetCol;
            colorAnimStartTime = now;
        }
    }

    private int getCurrentAnimatedColor(long now) {
        if (colorAnimStartTime == 0L || prevTargetColor == 0) {
            return targetColor;
        }
        long elapsed = now - colorAnimStartTime;
        if (elapsed >= 180L) {
            return prevTargetColor;
        }
        float progress = (float) elapsed / 180.0F;
        float eased = (float) Easings.CUBIC_OUT.ease(progress);
        return ColorUtil.interpolateColor(animFromColor, prevTargetColor, eased);
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent event) {
        if (mc.player == null
                || mc.player.isSpectator()
                || !mc.options.getPerspective().isFirstPerson()
                || mc.world == null
                || mc.gameRenderer == null
                || mc.gameRenderer.getCamera() == null) {
            hasTarget = false;
            cachedEyePos = null;
            return;
        }

        Vec3d eyePos = mc.gameRenderer.getCamera().getCameraPos();
        float yaw = mc.gameRenderer.getCamera().getYaw();
        float pitch = mc.gameRenderer.getCamera().getPitch();
        double maxDistVal = maxDistance.getValue();
        double maxSearchVal = maxWallSearch.getValue();

        boolean cameraUnchanged = cachedEyePos != null
                && eyePos.squaredDistanceTo(cachedEyePos) < 0.0001
                && Math.abs(yaw - cachedYaw) < 0.02f
                && Math.abs(pitch - cachedPitch) < 0.02f
                && Math.abs(maxDistVal - cachedMaxDist) < 0.01
                && Math.abs(maxSearchVal - cachedMaxSearch) < 0.01;

        if (!cameraUnchanged) {
            cachedEyePos = eyePos;
            cachedYaw = yaw;
            cachedPitch = pitch;
            cachedMaxDist = maxDistVal;
            cachedMaxSearch = maxSearchVal;

            float f = pitch * ((float) Math.PI / 180.0F);
            float g = -yaw * ((float) Math.PI / 180.0F);
            float h = MathHelper.cos(g);
            float i = MathHelper.sin(g);
            float j = MathHelper.cos(f);
            float k = MathHelper.sin(f);
            Vec3d dir = new Vec3d(i * j, -k, h * j);

            BlockHitResult hit = raycastSolidBlock(mc.world, eyePos, dir, maxDistVal);
            if (hit == null || hit.getType() != HitResult.Type.BLOCK) {
                hasTarget = false;
                return;
            }

            Vec3d hitPos = hit.getPos();
            Direction side = hit.getSide();
            targetThickness = Math.round(calculateWallThickness(mc.world, hitPos, dir, Math.max(maxSearchVal, 30.0)) * 100.0) / 100.0;
            targetColor = getColor(targetThickness);
            updateColorAnimation(targetColor);

            if (Math.abs(targetThickness - lastFormattedThickness) > 0.001 || Math.abs(maxSearchVal - lastFormattedMaxSearch) > 0.001) {
                String newText = formatThickness(targetThickness, maxSearchVal);
                if (!newText.equals(cachedText)) {
                    prevCachedText = cachedText;
                    cachedText = newText;
                    textAnimStartTime = System.currentTimeMillis();
                }
                lastFormattedThickness = targetThickness;
                lastFormattedMaxSearch = maxSearchVal;
            }

            computeQuadVertices(hitPos, side);
            hasTarget = true;
        }

        if (!hasTarget) {
            return;
        }

        if (quadV1 != null && quadV2 != null && quadV3 != null && quadV4 != null) {
            int animatedColor = getCurrentAnimatedColor(System.currentTimeMillis());
            int fillAlphaVal = (int) (fillAlpha.getValue() * 255.0F);
            if (fillAlphaVal > 0) {
                int fillColor = (animatedColor & 0x00FFFFFF) | (fillAlphaVal << 24);
                Render3D.drawQuad(quadV1, quadV2, quadV3, quadV4, fillColor, true);
                Render3D.drawQuad(quadV4, quadV3, quadV2, quadV1, fillColor, true);
            }

            if (outline.isValue()) {
                int outlineAlphaVal = (int) (outlineAlpha.getValue() * 255.0F);
                if (outlineAlphaVal > 0) {
                    int outlineCol = (animatedColor & 0x00FFFFFF) | (outlineAlphaVal << 24);
                    float lw = lineWidth.getValue();
                    Render3D.drawLine(quadV1, quadV2, outlineCol, lw, true);
                    Render3D.drawLine(quadV2, quadV3, outlineCol, lw, true);
                    Render3D.drawLine(quadV3, quadV4, outlineCol, lw, true);
                    Render3D.drawLine(quadV4, quadV1, outlineCol, lw, true);
                }
            }
        }
    }

    @EventHandler
    public void onDraw(DrawEvent event) {
        if (!hasTarget || !showText.isValue() || mc.player == null || mc.world == null) {
            return;
        }

        float screenWidth = Render2D.getFixedScaledWidth();
        float screenHeight = Render2D.getFixedScaledHeight();
        float cx = screenWidth / 2.0F;
        float cy = screenHeight / 2.0F;

        long now = System.currentTimeMillis();
        float size = textSize.getValue();
        float y = cy + textOffset.getValue();

        int animatedColor = getCurrentAnimatedColor(now);
        int textCol = animatedColor | 0xFF000000;

        float anim = 1.0F;
        if (textAnimStartTime > 0L) {
            long elapsed = now - textAnimStartTime;
            if (elapsed < 110L) {
                float progress = (float) elapsed / 110.0F;
                anim = (float) Easings.CUBIC_OUT.ease(progress);
            }
        }

        float textWidth = Fonts.INTER_SEMIBOLD.getWidth(cachedText, size);
        if (anim < 1.0F && prevCachedText != null && !prevCachedText.equals(cachedText)) {
            float prevWidth = Fonts.INTER_SEMIBOLD.getWidth(prevCachedText, size);
            textWidth = prevWidth + (textWidth - prevWidth) * anim;
        }

        if (textBackground.isValue()) {
            float textHeight = Fonts.INTER_SEMIBOLD.getHeight(size);
            Render2D.rect(cx - textWidth / 2.0F - 3.0F, y - 1.0F, textWidth + 6.0F, textHeight + 2.0F, 0x66000000);
        }

        if (anim < 1.0F && prevCachedText != null && !prevCachedText.equals(cachedText)) {
            float oldAlpha = 1.0F - anim;
            float newAlpha = anim;
            float oldOffsetY = -3.0F * anim;
            float newOffsetY = 3.0F * (1.0F - anim);

            if (oldAlpha > 0.02F) {
                int oldColor = (textCol & 0x00FFFFFF) | (((int) (255.0F * oldAlpha)) << 24);
                int oldShadow = ((int) (150.0F * oldAlpha)) << 24;
                Fonts.INTER_SEMIBOLD.drawCentered(prevCachedText, cx + 0.5F, y + oldOffsetY + 0.5F, size, oldShadow);
                Fonts.INTER_SEMIBOLD.drawCentered(prevCachedText, cx, y + oldOffsetY, size, oldColor);
            }

            int newColor = (textCol & 0x00FFFFFF) | (((int) (255.0F * newAlpha)) << 24);
            int newShadow = ((int) (150.0F * newAlpha)) << 24;
            Fonts.INTER_SEMIBOLD.drawCentered(cachedText, cx + 0.5F, y + newOffsetY + 0.5F, size, newShadow);
            Fonts.INTER_SEMIBOLD.drawCentered(cachedText, cx, y + newOffsetY, size, newColor);
        } else {
            Fonts.INTER_SEMIBOLD.drawCentered(cachedText, cx + 0.5F, y + 0.5F, size, 0x99000000);
            Fonts.INTER_SEMIBOLD.drawCentered(cachedText, cx, y, size, textCol);
        }
    }
}
