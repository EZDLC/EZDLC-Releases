package ezdlc.modules.impl.render;

import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.KillEvent;
import ezdlc.events.impl.WorldRenderEvent;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.util.ColorUtil;
import ezdlc.util.Instance;
import ezdlc.util.render.Render3D;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

import java.awt.*;
import java.util.List;
import java.util.Queue;
import java.util.*;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

@FieldDefaults(level = AccessLevel.PRIVATE)
public class KillWave extends ModuleStructure {
    public static KillWave getInstance() {
        return Instance.get(KillWave.class);
    }

    private final List<WaveEffect> waveEffects = Collections.synchronizedList(new ArrayList<>());

    public ColorSetting colorSetting = new ColorSetting("Color", "Select color for the effect")
            .setColor(new Color(137, 97, 72, 255).getRGB());

    public KillWave() {
        super("KillWave", "Spawns an expanding visual wave when killing a target", ModuleCategory.RENDER);
        settings(colorSetting);
    }

    @Override
    public void deactivate() {
        waveEffects.clear();
    }

    @EventHandler
    public void onShoot(KillEvent e) {
        if (!isState() || mc.player == null) return;

        BlockPos targetPos = e.target().getItemDisplay().getBlockPos();
        if (targetPos == null) targetPos = mc.player.getBlockPos();

        addWave(targetPos);
    }

    @EventHandler
    public void onWorldRender(WorldRenderEvent e) {
        if (!isState() || waveEffects.isEmpty() || mc.world == null) return;

        synchronized (waveEffects) {
            Iterator<WaveEffect> iterator = waveEffects.iterator();
            while (iterator.hasNext()) {
                WaveEffect wave = iterator.next();
                if (wave.isExpired()) {
                    iterator.remove();
                    continue;
                }
                wave.render();
            }
        }
    }

    public void addWave(BlockPos pos) {
        if (mc.world != null && pos != null) {
            BlockPos groundPos = findGround(pos);
            if (groundPos != null) {
                waveEffects.add(new WaveEffect(groundPos, System.currentTimeMillis()));
            }
        }
    }

    private BlockPos findGround(BlockPos pos) {
        for (int y = 0; y <= 10; y++) {
            BlockPos down = pos.down(y);
            if (mc.world.isInBuildLimit(down) && !mc.world.getBlockState(down).isAir()) {
                return down;
            }
        }
        return pos;
    }

    private static class WaveBlock {
        final BlockPos pos;
        final VoxelShape shape;

        WaveBlock(BlockPos pos, VoxelShape shape) {
            this.pos = pos;
            this.shape = shape;
        }
    }

    private class WaveEffect {
        private final BlockPos centerPos;
        private final long startTime;
        private final long duration = 475;
        private final int maxRadius = 8;
        @SuppressWarnings("unchecked")
        private final List<WaveBlock>[] blocksByDistance = new List[maxRadius + 1];
        private boolean calculated = false;

        public WaveEffect(BlockPos centerPos, long startTime) {
            this.centerPos = centerPos;
            this.startTime = startTime;
        }

        public boolean isExpired() {
            return System.currentTimeMillis() - startTime > duration;
        }

        private void calculateReachableBlocks() {
            if (calculated) return;
            calculated = true;

            for (int i = 0; i <= maxRadius; i++) {
                blocksByDistance[i] = new ArrayList<>();
            }

            Queue<BlockPos> queue = new ArrayDeque<>();
            Long2IntOpenHashMap visited = new Long2IntOpenHashMap();
            visited.defaultReturnValue(-1);
            BlockPos.Mutable probe = new BlockPos.Mutable();

            BlockPos startPos = centerPos;
            if (mc.world.getBlockState(startPos).isAir()) {
                for (int y = 1; y <= 5; y++) {
                    probe.set(startPos.getX(), startPos.getY() - y, startPos.getZ());
                    if (!mc.world.getBlockState(probe).isAir()) {
                        startPos = probe.toImmutable();
                        break;
                    }
                }
            }

            queue.add(startPos);
            visited.put(startPos.asLong(), 0);

            Direction[] dirs = Direction.values();
            while (!queue.isEmpty()) {
                BlockPos current = queue.poll();
                int currentDistance = visited.get(current.asLong());

                if (currentDistance > maxRadius) continue;

                BlockState state = mc.world.getBlockState(current);
                if (!state.isAir() && state.getBlock() != Blocks.GLOW_LICHEN) {
                    VoxelShape shape = state.getOutlineShape(mc.world, current);
                    if (!shape.isEmpty()) {
                        blocksByDistance[currentDistance].add(new WaveBlock(current, shape));
                    }
                }

                int newDistance = currentDistance + 1;
                if (newDistance > maxRadius) continue;

                for (Direction dir : dirs) {
                    probe.set(current, dir);
                    if (!mc.world.isInBuildLimit(probe)) continue;

                    long neighborLong = probe.asLong();
                    int prevDist = visited.get(neighborLong);
                    if (prevDist != -1 && prevDist <= newDistance) continue;

                    BlockState neighborState = mc.world.getBlockState(probe);

                    if (!neighborState.isAir()) {
                        visited.put(neighborLong, newDistance);
                        queue.add(probe.toImmutable());
                    } else {
                        int nx = probe.getX();
                        int ny = probe.getY();
                        int nz = probe.getZ();

                        probe.set(nx, ny - 1, nz);
                        if (mc.world.isInBuildLimit(probe) && !mc.world.getBlockState(probe).isAir()) {
                            long belowLong = probe.asLong();
                            int belowDist = visited.get(belowLong);
                            if (belowDist == -1 || belowDist > newDistance) {
                                visited.put(belowLong, newDistance);
                                queue.add(probe.toImmutable());
                            }
                        }

                        probe.set(nx, ny + 1, nz);
                        if (mc.world.isInBuildLimit(probe) && !mc.world.getBlockState(probe).isAir()) {
                            long aboveLong = probe.asLong();
                            int aboveDist = visited.get(aboveLong);
                            if (aboveDist == -1 || aboveDist > newDistance) {
                                visited.put(aboveLong, newDistance);
                                queue.add(probe.toImmutable());
                            }
                        }
                    }
                }
            }
        }

        public void render() {
            if (mc.world == null) return;

            calculateReachableBlocks();

            long elapsed = System.currentTimeMillis() - startTime;
            float progress = (float) elapsed / duration;
            float currentRadius = progress * maxRadius;
            float waveWidth = 2.5f;

            float globalAlpha = 1.0f - progress;
            globalAlpha = (float) Math.pow(globalAlpha, 0.5);

            int minDist = Math.max(0, (int) Math.floor(currentRadius - waveWidth));
            int maxDist = Math.min(maxRadius, (int) Math.ceil(currentRadius + 0.5f));

            int rendered = 0;
            int maxPerFrame = 150;
            int baseColor = colorSetting.getColor();

            for (int dist = minDist; dist <= maxDist && rendered < maxPerFrame; dist++) {
                List<WaveBlock> blocks = blocksByDistance[dist];
                if (blocks.isEmpty()) continue;

                float localAlpha = 1.0f - Math.abs(dist - currentRadius) / waveWidth;
                localAlpha = Math.max(0, Math.min(1, localAlpha)) * globalAlpha;
                if (localAlpha <= 0.02f) continue;

                int color = ColorUtil.setAlpha(baseColor, (int) (localAlpha * 75));

                for (int i = 0; i < blocks.size() && rendered < maxPerFrame; i++) {
                    WaveBlock block = blocks.get(i);
                    rendered++;
                    try {
                        Render3D.drawShapeAlternative(
                                block.pos,
                                block.shape,
                                color,
                                1f,
                                true,
                                true
                        );
                    } catch (Exception ignored) {
                    }
                }
            }
        }
    }
}