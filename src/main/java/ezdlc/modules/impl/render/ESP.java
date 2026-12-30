package ezdlc.modules.impl.render;

import ezdlc.Initialization;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.*;
import ezdlc.mixin.DisplayEntityAccessor;
import ezdlc.modules.impl.legit.aimassist.AimAssist;
import ezdlc.modules.impl.rage.autoshoot.AutoShoot;

import java.util.concurrent.CopyOnWriteArrayList;

import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.*;
import ezdlc.util.Instance;
import ezdlc.util.math.Projection;
import ezdlc.countermine.model.ModelHitbox;
import ezdlc.countermine.combat.PenetrationUtil;
import ezdlc.util.render.ChamsData;
import ezdlc.util.render.CMModelCopyUtil;
import ezdlc.util.render.CMModelCopyUtil.SavedPart;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.Render3D;
import ezdlc.util.render.clientpipeline.ClientPipelines;
import ezdlc.util.render.fakeplayer.FakePlayerRenderer;
import ezdlc.util.render.shader.FlatColorVertexConsumerProvider;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.util.Pair;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.joml.Vector4d;

import java.util.*;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

@Getter
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public final class ESP extends ModuleStructure {

    public static ESP getInstance() {
        return Instance.get(ESP.class);
    }

    private final CMData cmData;

    private final Map<UUID, Long> deathTimes = new ConcurrentHashMap<>();
    private final Map<UUID, Vec3d> lastAlivePositions = new ConcurrentHashMap<>();
    private final Map<UUID, Long> highlightStartTimes = new ConcurrentHashMap<>();

    private final List<SavedShootData> savedShootPositions = new CopyOnWriteArrayList<>();
    private final Map<SavedShootData, Long> killFadeStartTimes = Collections.synchronizedMap(new IdentityHashMap<>());
    @NonFinal
    long lastCaptureTime = 0;

    private final Map<UUID, Integer> chamsEntityColors = new ConcurrentHashMap<>();
    private final Map<UUID, ChamsData> chamsDataMap = new ConcurrentHashMap<>();
    private final Set<UUID> activeChamsThisFrame = new HashSet<>();

    private final Map<UUID, Box> lastRealHeadBox = new ConcurrentHashMap<>();
    private final Map<UUID, Box> lastRealBodyBox = new ConcurrentHashMap<>();

    private final Map<UUID, Float> corpseAlphaMap = new ConcurrentHashMap<>();
    private final Map<UUID, CanSeeCacheEntry> canSeeCache = new ConcurrentHashMap<>();

    private final Vector3f scratchRightVec = new Vector3f();
    private final List<ModelHitbox> validLimbsScratch = new ArrayList<>(8);
    private final List<ModelHitbox> leftLimbsScratch = new ArrayList<>(4);
    private final List<ModelHitbox> rightLimbsScratch = new ArrayList<>(4);
    @NonFinal
    double[] dotsScratch = new double[8];
    private final FlatColorVertexConsumerProvider savedChamsProvider = new FlatColorVertexConsumerProvider();
    private static final int[] EMPTY_TINTS = new int[0];

    private static final class CanSeeCacheEntry {
        boolean canSee;
        long time;
    }

    MultiSelectSetting render = new MultiSelectSetting("Render", "What to render")
            .value("Corner", "Chams", "Skeleton")
            .selected("Chams");

    /*
    SliderSettings fillAlpha = new SliderSettings("Fill Opacity", "Fill opacity")
            .setValue(1.0F).range(0.1F, 1.0F)
            .visible(() -> render.isSelected("Box"));
    SliderSettings outlineAlpha = new SliderSettings("Outline Opacity", "Outline opacity")
            .setValue(1.0F).range(0.1F, 1.0F)
            .visible(() -> render.isSelected("Box"));

    BooleanSetting showPredictedPosition = new BooleanSetting("Predict Position", "Show AutoShoot predicted position")
            .setValue(false)
            .visible(() -> render.isSelected("Box"));
    ColorSetting predictedPositionColor = new ColorSetting("Predict Color", "AutoShoot predicted position box color")
            .value(0xFFFF00FF)
            .visible(() -> render.isSelected("Box") && showPredictedPosition.isValue());
    */

    SelectSetting chamsMode = new SelectSetting("Chams Mode", "How to render chams")
            .value("Default")
            .selected("Default")
            .visible(() -> render.isSelected("Chams"));

    SelectSetting chamsLayer = new SelectSetting("Chams Layer", "Type of layer")
            .value("Flat", "Textured", "Additive", "Metallic", "Material")
            .selected("Flat")
            .visible(() -> render.isSelected("Chams"));

    SliderSettings chamsAlpha = new SliderSettings("Chams Alpha", "Alpha for chams")
            .setValue(0.5F).range(0.05F, 1.0F)
            .visible(() -> render.isSelected("Chams"));

    SelectSetting chamsColorMode = new SelectSetting("Chams Color Mode", "Color for chams")
            .value("Dynamic", "Static")
            .selected("Dynamic")
            .visible(() -> render.isSelected("Chams"));

    ColorSetting chamsColor = new ColorSetting("Chams Color", "Color for chams")
            .value(0xFFFFFFFF)
            .visible(() -> render.isSelected("Chams") && chamsColorMode.isSelected("Static"));

    ColorSetting chamsVisibleColor = new ColorSetting("Chams visible color", "Body color when visible")
            .value(0xFFAACC88)
            .visible(() -> render.isSelected("Chams") && chamsColorMode.isSelected("Dynamic"));
    ColorSetting chamsNotVisibleColor = new ColorSetting("Chams not visible color", "Body color when not visible")
            .value(0xFFCC6666)
            .visible(() -> render.isSelected("Chams") && chamsColorMode.isSelected("Dynamic"));
    ColorSetting chamsVisibleTargetColor = new ColorSetting("Chams visible target color", "Color when marked as AutoShoot target and visible")
            .value(0xFF88AACC)
            .visible(() -> render.isSelected("Chams") && chamsColorMode.isSelected("Dynamic"));
    ColorSetting chamsNotVisibleTargetColor = new ColorSetting("Chams not visible target color", "Color when marked as AutoShoot target but not visible")
            .value(0xFF88AACC)
            .visible(() -> render.isSelected("Chams") && chamsColorMode.isSelected("Dynamic"));

    BooleanSetting chamsGlow = new BooleanSetting("Glow", "Additive glowing chams with outer bloom")
            .setValue(true)
            .visible(() -> render.isSelected("Chams"));

    SelectSetting glowStyle = new SelectSetting("Glow Style", "Visual style of the glow")
            .value("Default", "Neon", "Pulse", "Chroma")
            .selected("Default")
            .visible(() -> render.isSelected("Chams") && chamsGlow.isValue());

    SliderSettings glowRadius = new SliderSettings("Glow Radius", "Radius of glowing outline")
            .setValue(5.0F).range(1.0F, 16.0F)
            .visible(() -> render.isSelected("Chams") && chamsGlow.isValue());

    SliderSettings glowIntensity = new SliderSettings("Glow Intensity", "Brightness and bloom strength")
            .setValue(1.2F).range(0.2F, 3.0F)
            .visible(() -> render.isSelected("Chams") && chamsGlow.isValue());

    SliderSettings glowFalloff = new SliderSettings("Glow Softness", "Bloom falloff smoothness")
            .setValue(1.15F).range(0.4F, 2.5F)
            .visible(() -> render.isSelected("Chams") && chamsGlow.isValue());

    SliderSettings glowRim = new SliderSettings("Glow Rim", "Edge outline sharpness")
            .setValue(1.0F).range(0.0F, 2.5F)
            .visible(() -> render.isSelected("Chams") && chamsGlow.isValue());

    SliderSettings glowInner = new SliderSettings("Glow Inner", "Inner silhouette glow")
            .setValue(0.25F).range(0.0F, 1.5F)
            .visible(() -> render.isSelected("Chams") && chamsGlow.isValue());

    SliderSettings glowPulseSpeed = new SliderSettings("Glow Speed", "Animation speed for Pulse and Chroma")
            .setValue(1.5F).range(0.2F, 4.0F)
            .visible(() -> render.isSelected("Chams") && chamsGlow.isValue() && (glowStyle.isSelected("Pulse") || glowStyle.isSelected("Chroma")));

    SelectSetting glowColorMode = new SelectSetting("Glow Color Mode", "Where glow color comes from")
            .value("Chams", "Custom")
            .selected("Chams")
            .visible(() -> render.isSelected("Chams") && chamsGlow.isValue());

    ColorSetting glowCustomColor = new ColorSetting("Glow Custom Color", "Custom glow outline color")
            .value(0xFF00FFFF)
            .visible(() -> render.isSelected("Chams") && chamsGlow.isValue() && glowColorMode.isSelected("Custom"));
    ColorSetting glowCustomNotVisibleColor = new ColorSetting("Glow Custom Not Visible Color", "Custom glow outline color when behind wall")
            .value(0xFFFF00FF)
            .visible(() -> render.isSelected("Chams") && chamsGlow.isValue() && glowColorMode.isSelected("Custom") && chamsColorMode.isSelected("Dynamic"));

    BooleanSetting flatBoxOutline = new BooleanSetting("Outline", "Outline for flat boxes")
            .visible(() -> render.isSelected("Corner"));

    /*
    BooleanSetting resolverRender = new BooleanSetting("Render Resolver", "Show resolver predicted position")
            .setValue(true)
            .visible(() -> render.isSelected("Box"));
    ColorSetting resolverColor = new ColorSetting("Resolver Color", "Color for resolver predicted position")
            .value(0xFFFFFFFF)
            .visible(resolverRender::isValue);
    */

    ColorSetting headColor = new ColorSetting("Head Color", "Head display color")
            .value(0xFFFFFFFF);
    ColorSetting bodyVisibleColor = new ColorSetting("Body Color (Visible)", "Body color when visible")
            .value(0xFFAACC88)
            .visible(() -> render.isSelected("Corner"));
    ColorSetting bodyNotVisibleColor = new ColorSetting("Body Color (Not Visible)", "Body color when not visible")
            .value(0xFFCC6666)
            .visible(() -> render.isSelected("Corner"));
    ColorSetting bodySmokeColor = new ColorSetting("Body Color (In Smoke)", "Body color when in smoke")
            .value(0xFF5C5C5C);
    ColorSetting bodyDeadColor = new ColorSetting("Body Color (Dead)", "Body color when dead")
            .value(0xFFFFFFFF);
    ColorSetting potentialVisibleTargetColor = new ColorSetting("Potential Target Color (Visible)", "Color when marked as AutoShoot target and visible")
            .value(0xFF88AACC)
            .visible(() -> render.isSelected("Corner"));
    ColorSetting potentialNotVisibleTargetColor = new ColorSetting("Potential Target Color (Not Visible)", "Color when marked as AutoShoot target but not visible")
            .value(0xFF88AACC)
            .visible(() -> render.isSelected("Corner"));

    BooleanSetting teammateRender = new BooleanSetting("Render Teammates", "Render teammates")
            .setValue(false)
            .visible(() -> render.isSelected("Chams") || render.isSelected("Corner") || render.isSelected("Skeleton"));
    ColorSetting teammateAliveHeadColor = new ColorSetting("Teammate Head Color (Alive)", "Head color for alive teammate")
            .value(0x0088FF)
            .visible(teammateRender::isValue);
    ColorSetting teammateAliveBodyColor = new ColorSetting("Teammate Body Color (Alive)", "Body color for alive teammate")
            .value(0x00AAFF)
            .visible(teammateRender::isValue);

    @Getter
    BooleanSetting onlyVisible = new BooleanSetting("Only Visible", "Show wallhack only for visible players")
            .setValue(false)
            .visible(() -> render.isSelected("Chams") || render.isSelected("Corner") || render.isSelected("Skeleton"));

    SliderSettings skeletonWidth = new SliderSettings("Skeleton Width", "Line thickness for skeleton")
            .setValue(1.5F).range(0.5F, 4.0F)
            .visible(() -> render.isSelected("Skeleton"));
    SelectSetting skeletonColorMode = new SelectSetting("Skeleton Color Mode", "Color mode for skeleton")
            .value("Dynamic", "Static")
            .selected("Dynamic")
            .visible(() -> render.isSelected("Skeleton"));
    ColorSetting skeletonColor = new ColorSetting("Skeleton Color", "Static skeleton color")
            .value(0xFFFFFFFF)
            .visible(() -> render.isSelected("Skeleton") && skeletonColorMode.isSelected("Static"));
    ColorSetting skeletonVisibleColor = new ColorSetting("Skeleton Visible Color", "Skeleton color when visible")
            .value(0xFFAACC88)
            .visible(() -> render.isSelected("Skeleton") && skeletonColorMode.isSelected("Dynamic"));
    ColorSetting skeletonNotVisibleColor = new ColorSetting("Skeleton Not Visible Color", "Skeleton color when behind wall")
            .value(0xFFCC6666)
            .visible(() -> render.isSelected("Skeleton") && skeletonColorMode.isSelected("Dynamic"));

    BooleanSetting saveShootPosition = new BooleanSetting("Save Shoot Position", "Show model or boxes at shoot position")
            .setValue(false)
            .visible(() -> render.isSelected("Chams"));
    /*
    SelectSetting savedShootRenderMode = new SelectSetting("Saved Position Mode", "Render mode for saved shoot position")
            .value("Chams", "Box", "Both")
            .selected("Chams")
            .visible(() -> (render.isSelected("Box") || render.isSelected("Chams")) && saveShootPosition.isValue());
    */
    SelectSetting savedShootLayer = new SelectSetting("Saved Position Layer", "Type of layer")
            .value("Flat", "Textured", "Additive", "Metallic", "Material")
            .selected("Flat")
            .visible(() -> render.isSelected("Chams") && saveShootPosition.isValue());
    SliderSettings savedShootAlpha = new SliderSettings("Saved Position Alpha", "Alpha for saved shoot chams")
            .setValue(0.6F).range(0.0F, 1.0F)
            .visible(() -> render.isSelected("Chams") && saveShootPosition.isValue());
    ColorSetting savedShootColor = new ColorSetting("Saved Position Color", "Saved position color")
            .value(0xFFFF5500)
            .visible(() -> render.isSelected("Chams") && saveShootPosition.isValue());
    SliderSettings savedShootDuration = new SliderSettings("Save Duration", "Display duration in seconds")
            .setValue(2.0F).range(0.5F, 5.0F)
            .visible(() -> render.isSelected("Chams") && saveShootPosition.isValue());

    ColorSetting shootHighlightColor = new ColorSetting("Shoot Highlight Color", "Color when AutoShoot fires")
            .value(0xFFFFAA00);
    SliderSettings shootHighlightDuration = new SliderSettings("Highlight Duration", "Duration in seconds")
            .setValue(0.5F).range(0.1F, 2.0F);

    SliderSettings corpseFadeTime = new SliderSettings("Corpse Fade Time", "How many seconds for corpse to fade out")
            .setValue(3.0F).range(0.0F, 10.0F)
            .visible(() -> render.isSelected("Chams") || render.isSelected("Skeleton"));

    BooleanSetting drawLookDirection = new BooleanSetting("Draw Look Direction", "Shows player look direction line")
            .setValue(false);
    ColorSetting lookDirectionColor = new ColorSetting("Look Direction Color", "Look direction line color")
            .value(0xFFFFAA00)
            .visible(drawLookDirection::isValue);
    SliderSettings lookLineLength = new SliderSettings("Line Length", "Look direction line length in blocks")
            .setValue(0.5F)
            .range(0.1F, 3.0F)
            .visible(drawLookDirection::isValue);

    private static final Box CORNER_BOX = new Box(-0.33, -1.4, -0.33, 0.33, 0.5, 0.33);

    public record SavedShootData(
            UUID targetUuid,
            Box headBox,
            Box bodyBox,
            Vec3d playerPos,
            List<SavedPart> parts,
            long timestamp,
            long duration,
            int color
    ) {
    }

    public boolean isSaveShootEnabled() {
        return isState() && saveShootPosition.isValue();
    }

    public SavedShootData consumeRecentShootForKill(UUID targetUuid, long maxAgeMs) {
        if (targetUuid == null || savedShootPositions.isEmpty()) return null;
        long now = System.currentTimeMillis();
        SavedShootData latest = null;
        for (SavedShootData data : savedShootPositions) {
            if (!targetUuid.equals(data.targetUuid())) continue;
            killFadeStartTimes.putIfAbsent(data, now);
            if (now - data.timestamp() <= maxAgeMs && (latest == null || data.timestamp() > latest.timestamp())) {
                latest = data;
            }
        }
        return latest;
    }

    public ESP() {
        super("ESP", "Player rendering through walls", ModuleCategory.RENDER);

        settings(
                new SeparatorSetting("General"),
                render,
                onlyVisible,
                corpseFadeTime,
                teammateRender,
                teammateAliveBodyColor,

                new SeparatorSetting("Chams").setVisible(() -> render.isSelected("Chams")),
                chamsMode, chamsLayer, chamsAlpha,
                chamsColorMode, chamsColor,
                chamsVisibleColor, chamsNotVisibleColor,
                chamsVisibleTargetColor, chamsNotVisibleTargetColor,

                new SeparatorSetting("Chams Glow").setVisible(() -> render.isSelected("Chams")),
                chamsGlow, glowStyle, glowRadius, glowIntensity, glowFalloff, glowRim, glowInner, glowPulseSpeed,
                glowColorMode, glowCustomColor, glowCustomNotVisibleColor,

                new SeparatorSetting("Saved Position").setVisible(() -> render.isSelected("Chams")),
                saveShootPosition, savedShootLayer, savedShootAlpha, savedShootColor, savedShootDuration,

                new SeparatorSetting("Corners").setVisible(() -> render.isSelected("Corner")),
                flatBoxOutline,
                bodyVisibleColor, bodyNotVisibleColor,
                potentialVisibleTargetColor, potentialNotVisibleTargetColor,

                new SeparatorSetting("Skeleton").setVisible(() -> render.isSelected("Skeleton")),
                skeletonWidth, skeletonColorMode, skeletonColor, skeletonVisibleColor, skeletonNotVisibleColor,

                new SeparatorSetting("Direction"),
                drawLookDirection, lookDirectionColor, lookLineLength
        );

        cmData = Initialization.getInstance().getManager().getCmData();
    }

    @EventHandler
    public void on(WorldChangeEvent e) {
        clear();
    }

    @Override
    public void deactivate() {
        clear();
        canSeeCache.clear();
    }

    private boolean getCachedCanSee(CMPlayer player) {
        long now = System.currentTimeMillis();
        CanSeeCacheEntry entry = canSeeCache.computeIfAbsent(player.getUuid(), k -> new CanSeeCacheEntry());
        if (now - entry.time >= 50L) {
            entry.canSee = PenetrationUtil.canSeeFast(player, 0.15);
            entry.time = now;
        }
        return entry.canSee;
    }

    @EventHandler
    public void on(AutoShootEvent event) {
        CMPlayer target = event.getTarget();
        if (target != null) {
            highlightStartTimes.put(target.getUuid(), System.currentTimeMillis());

            if (saveShootPosition.isValue()) {
                captureSavedShoot(target, event.getHeadBox(), event.getBodyBox());
            }
        }
    }

    @EventHandler
    public void on(ShootEvent event) {
        if (!saveShootPosition.isValue()) return;
        if (System.currentTimeMillis() - lastCaptureTime < 80) return;
        var pair = getPotentialTarget();
        CMPlayer target = pair.getRight();
        if (target != null) {
            captureSavedShoot(target, target.getRealHeadBox(), target.getLerpedBodyBox());
        }
    }

    private void captureSavedShoot(CMPlayer target, Box headBox, Box bodyBox) {
        if (mc.world == null || mc.player == null || target == null) return;
        lastCaptureTime = System.currentTimeMillis();

        List<SavedPart> savedParts = CMModelCopyUtil.captureParts(target);

        Vec3d playerPos = target.getLerpedPos() != null ? target.getLerpedPos() : target.getPos();
        long now = System.currentTimeMillis();
        long duration = (long) (savedShootDuration.getValue() * 1000);
        int color = savedShootColor.getColorNoAlpha();

        savedShootPositions.add(new SavedShootData(
                target.getUuid(),
                headBox,
                bodyBox,
                playerPos,
                savedParts,
                now,
                duration,
                color
        ));
    }

    @EventHandler
    public void on(WorldRenderEvent e) {
        if (mc.player == null || cmData.getPlayers().isEmpty()) return;

        AutoShoot autoShoot = AutoShoot.getInstance();
        AimAssist aimAssist = AimAssist.getInstance();
        var potentialTarget = getPotentialTarget();

        long currentTime = System.currentTimeMillis();
        long fadeDuration = Math.max(1L, (long) (corpseFadeTime.getValue() * 1000));

        Iterator<Map.Entry<UUID, Long>> iterator = deathTimes.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Long> entry = iterator.next();
            UUID uuid = entry.getKey();
            long deathTime = entry.getValue();

            float timeSinceDeath = currentTime - deathTime;

            if (timeSinceDeath >= fadeDuration * 2) {
                boolean playerExists = false;
                for (CMPlayer p : cmData.getPlayers()) {
                    if (p.getUuid().equals(uuid)) {
                        playerExists = true;
                        break;
                    }
                }
                if (!playerExists) {
                    iterator.remove();
                    lastAlivePositions.remove(uuid);
                    lastRealHeadBox.remove(uuid);
                    lastRealBodyBox.remove(uuid);
                    corpseAlphaMap.remove(uuid);
                }
            } else if (timeSinceDeath >= fadeDuration) {
                corpseAlphaMap.put(uuid, 0.0f);
            } else {
                float alpha = 1.0f - (timeSinceDeath / fadeDuration);
                corpseAlphaMap.put(uuid, Math.max(0.0f, alpha));
            }
        }

        boolean chamsSelected = render.isSelected("Chams");
        boolean skeletonSelected = render.isSelected("Skeleton");

        if (!chamsSelected) {
            if (!chamsEntityColors.isEmpty()) chamsEntityColors.clear();
            if (!chamsDataMap.isEmpty()) chamsDataMap.clear();
            if (!activeChamsThisFrame.isEmpty()) activeChamsThisFrame.clear();
        } else {
            activeChamsThisFrame.clear();
        }

        for (CMPlayer cmPlayer : cmData.getPlayers()) {
            if (cmPlayer == null) continue;

            UUID uuid = cmPlayer.getUuid();
            boolean isAlive = cmPlayer.isAlive();

            if (!isAlive && !deathTimes.containsKey(uuid)) {
                deathTimes.put(uuid, currentTime);
                highlightStartTimes.remove(uuid);
                Vec3d posToSave = cmPlayer.getLerpedPos();
                lastAlivePositions.put(uuid, posToSave);
            }

            if (isAlive) {
                deathTimes.remove(uuid);
                lastAlivePositions.remove(uuid);
                lastRealHeadBox.remove(uuid);
                lastRealBodyBox.remove(uuid);
                corpseAlphaMap.put(uuid, 1.0f);
            }

            float corpseAlpha = corpseAlphaMap.getOrDefault(uuid, 1.0f);
            if (corpseAlpha < 0.01f) continue;

            float highlightFactor = 0f;
            Long highlightStart = highlightStartTimes.get(uuid);
            if (highlightStart != null) {
                long elapsed = currentTime - highlightStart;
                long duration = (long) (shootHighlightDuration.getValue() * 1000);
                if (elapsed < duration) {
                    highlightFactor = 1f - (float) elapsed / duration;
                } else {
                    highlightStartTimes.remove(uuid);
                }
            }

            Vec3d finalPos = isAlive
                    ? cmPlayer.getLerpedPos()
                    : lastAlivePositions.get(uuid);
            if (finalPos == null) continue;

            boolean isTeammate = cmPlayer.isTeammate();
            if (isTeammate && !teammateRender.isValue()) {
                deathTimes.remove(uuid);
                lastAlivePositions.remove(uuid);
                corpseAlphaMap.remove(uuid);
                continue;
            }

            boolean isTarget = (
                    autoShoot != null
                    && autoShoot.isState()
                    && potentialTarget.getRight() != null
                    && potentialTarget.getRight().isAlive()
                    && potentialTarget.getRight().getUuid().equals(uuid)
            )
                    || (aimAssist != null
                    && aimAssist.isState()
                    && aimAssist.getCurrentTarget() != null
                    && aimAssist.getCurrentTarget().getUuid().equals(uuid)
            );

            if (chamsSelected) {
                updateChamsEntities(cmPlayer, corpseAlpha, isTarget);
            }

            if (skeletonSelected) {
                drawSkeleton(cmPlayer, corpseAlpha, isTarget);
            }

            /*
            float totalAlphaMult = fillAlpha.getValue() * corpseAlpha;
            int fillAlphaVal = (int) (255 * totalAlphaMult);
            int headBaseBlended = blendColor(headBaseColor, shootHighlightColor.getColorNoAlpha(), highlightFactor);
            int headFillColor = (headBaseBlended & 0x00FFFFFF) | (fillAlphaVal << 24);
            int bodyFillColor = (bodyBaseBlended & 0x00FFFFFF) | (fillAlphaVal << 24);

            float totalOutlineAlphaMult = outlineAlpha.getValue() * corpseAlpha;
            int outlineAlphaVal = (int) (255 * totalOutlineAlphaMult);
            int headOutlineColor = (headBaseBlended & 0x00FFFFFF) | (outlineAlphaVal << 24);
            int bodyOutlineColor = (bodyBaseBlended & 0x00FFFFFF) | (outlineAlphaVal << 24);

            Box headBox;
            Box bodyBox;

            if (isAlive) {
                headBox = cmPlayer.getRealHeadBox(true);
                bodyBox = cmPlayer.getLerpedBodyBox();

                lastRealHeadBox.put(uuid, headBox);
                lastRealBodyBox.put(uuid, bodyBox);
            } else {
                headBox = lastRealHeadBox.get(uuid);
                bodyBox = lastRealBodyBox.get(uuid);

                if (headBox == null) {
                    headBox = createDefaultHeadBox(finalPos);
                }
                if (bodyBox == null) {
                    bodyBox = createDefaultBodyBox(headBox, finalPos);
                }
            }

            if (render.isSelected("Box")) {
                if (resolverRender.isValue() && Resolver.getInstance().isState() && isAlive) {
                    Box resolverBox = Resolver.getInstance().getEngine().getPredictedHeadBox(cmPlayer);
                    if (resolverBox != null) {
                        int resolverBaseColor = resolverColor.getColorNoAlpha();
                        int resolverFillColor = (resolverBaseColor & 0x00FFFFFF) | (fillAlphaVal << 24);
                        int resolverOutlineColor = (resolverBaseColor & 0x00FFFFFF) | (outlineAlphaVal << 24);
                        Render3D.drawBox(resolverBox, resolverFillColor, resolverOutlineColor, 1.2f, onlyVisible.isValue());
                    }
                }

                Render3D.drawBox(headBox, headFillColor, headOutlineColor, 1.2f, onlyVisible.isValue());
                Render3D.drawBox(bodyBox, bodyFillColor, bodyOutlineColor, 1.2f, onlyVisible.isValue());
            }

            if (showPredictedPosition.isValue() && isAlive && render.isSelected("Box")
                    && autoShoot != null && !autoShoot.getPredictMode().isSelected("Off") && autoShoot.isState()
                    && potentialTarget.getRight() != null
                    && potentialTarget.getLeft()
                    && potentialTarget.getRight().equals(cmPlayer)) {
                Vec3d predictedPos = ShootExecutor.predictBasePos(cmPlayer, autoShoot.getPredictTicks()).add(0, -0.15, 0);

                if (predictedPos != null && predictedPos.squaredDistanceTo(finalPos) > 0.0001) {
                    Box[] predictedBoxes = createPredictedBoxes(predictedPos, cmPlayer);
                    Box predictedHeadBox = predictedBoxes[0];
                    Box predictedBodyBox = predictedBoxes[1];

                    int predBaseColor = predictedPositionColor.getColorNoAlpha();
                    int predFillAlpha = (int) (0.3f * 255 * corpseAlpha);
                    int predOutlineAlpha = (int) (0.8f * 255 * corpseAlpha);

                    int predFillColor = (predBaseColor & 0x00FFFFFF) | (predFillAlpha << 24);
                    int predOutlineColor = (predBaseColor & 0x00FFFFFF) | (predOutlineAlpha << 24);

                    Render3D.drawBox(predictedHeadBox, predFillColor, predOutlineColor, 1.0f, onlyVisible.isValue());
                    Render3D.drawBox(predictedBodyBox, predFillColor, predOutlineColor, 1.0f, onlyVisible.isValue());
                }
            }
            */

            Entity entity = cmPlayer.getItemDisplay();

            if (drawLookDirection.isValue() && isAlive && entity != null) {
                Vec3d entityPos = finalPos.add(0, 0.15, 0);
                Quaternionfc quat = cmPlayer.getLerpedRotation() != null ? cmPlayer.getLerpedRotation() : ((DisplayEntityAccessor) entity).invokeGetTransformation(entity.getDataTracker()).getLeftRotation();

                Vector3f forward = new Vector3f(0, 0, 1);
                forward.rotate(quat);
                Vec3d endPos = entityPos.add(new Vec3d(forward).multiply(lookLineLength.getValue()));

                int alpha = (int) ((lookDirectionColor.getColorNoAlpha() >>> 24) * corpseAlpha);
                int color = (lookDirectionColor.getColorNoAlpha() & 0x00FFFFFF) | (alpha << 24);

                if (onlyVisible.isValue()) {
                    Render3D.LINE_DEPTH.add(new Render3D.Line(
                            null,
                            entityPos,
                            endPos,
                            color,
                            color,
                            1.5f
                    ));
                } else {
                    Render3D.LINE_NO_DEPTH.add(new Render3D.Line(
                            null,
                            entityPos,
                            endPos,
                            color,
                            color,
                            1.5f
                    ));
                }
            }
        }

        if (chamsSelected && activeChamsThisFrame != null) {
            chamsEntityColors.keySet().retainAll(activeChamsThisFrame);
            chamsDataMap.keySet().retainAll(activeChamsThisFrame);
        }

        long now = System.currentTimeMillis();
        savedShootPositions.removeIf(data -> {
            Long killFadeStart = killFadeStartTimes.get(data);
            boolean expired = now - data.timestamp() > data.duration()
                    || (killFadeStart != null && now - killFadeStart > 150L);
            if (expired) {
                killFadeStartTimes.remove(data);
            }
            return expired;
        });

        if (!savedShootPositions.isEmpty() && saveShootPosition.isValue()) {
            /*
            boolean renderBox = savedShootRenderMode.isSelected("Box") || savedShootRenderMode.isSelected("Both");
            boolean renderChams = savedShootRenderMode.isSelected("Chams") || savedShootRenderMode.isSelected("Both");
            */

            MatrixStack matrices = e.getStack();
            Vec3d camPos = Render3D.lastCameraPos;
            VertexConsumerProvider.Immediate immediate = mc.getBufferBuilders().getEntityVertexConsumers();

            for (SavedShootData data : savedShootPositions) {
                long elapsed = now - data.timestamp();
                float progress = (float) elapsed / (float) data.duration();
                if (progress >= 1.0f) continue;

                float fade = (float) Math.sin((1.0f - progress) * Math.PI / 2.0);
                Long killFadeStart = killFadeStartTimes.get(data);
                if (killFadeStart != null) {
                    float killFadeProgress = Math.min(1.0f, (float) (now - killFadeStart) / 150.0f);
                    fade *= (1.0f - killFadeProgress) * (1.0f - killFadeProgress);
                }
                if (fade <= 0.001f) continue;

                int baseColor = data.color();
                int alpha = (int) (((baseColor >> 24) & 0xFF) * fade);
                if (alpha <= 0) alpha = (int) (255 * fade);
                int color = (baseColor & 0x00FFFFFF) | (alpha << 24);

                /*
                if (renderBox) {
                    if (data.headBox() != null) {
                        Render3D.drawBox(data.headBox(), color, color, 1.2f, onlyVisible.isValue());
                    }
                    if (data.bodyBox() != null) {
                        Render3D.drawBox(data.bodyBox(), color, color, 1.2f, onlyVisible.isValue());
                    }
                }
                */

                if (/*renderChams*/ true) {
                    if (data.parts() != null && !data.parts().isEmpty()) {
                        renderSavedChamsModel(matrices, immediate, data, fade, camPos);
                    } else if (data.playerPos() != null) {
                        FakePlayerRenderer.render(data.playerPos(), fade * savedShootAlpha.getValue(), color);
                    }
                }
            }
        }
    }

    private void renderSavedChamsModel(MatrixStack matrices, VertexConsumerProvider.Immediate immediate, SavedShootData data, float fade, Vec3d camPos) {
        boolean onlyVis = onlyVisible.isValue();
        String layerMode = savedShootLayer.getSelected();

        float alphaFloat = Math.max(0.0f, Math.min(1.0f, fade * savedShootAlpha.getValue()));

        if (alphaFloat > 0.001f) {
            savedChamsProvider.update(immediate, data.color(), alphaFloat);
            for (SavedPart part : data.parts()) {
                Identifier tex = part.textureId() != null ? part.textureId() : SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
                RenderLayer layer = ClientPipelines.getChamsLayer(
                        layerMode,
                        onlyVis ? ClientPipelines.ChamsDepthMode.DEPTH : ClientPipelines.ChamsDepthMode.NO_DEPTH,
                        tex
                );

                matrices.push();
                matrices.translate(part.pos().x - camPos.x, part.pos().y - camPos.y, part.pos().z - camPos.z);
                matrices.multiplyPositionMatrix(part.localMatrix());
                ItemRenderer.renderItem(
                        part.displayContext(),
                        matrices,
                        savedChamsProvider,
                        15728880,
                        OverlayTexture.DEFAULT_UV,
                        EMPTY_TINTS,
                        part.quads(),
                        layer,
                        ItemRenderState.Glint.NONE
                );
                matrices.pop();
            }
            immediate.draw();
        }
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (mc.player == null) return;

        if (render.isSelected("Corner")) {
            AutoShoot autoShoot = AutoShoot.getInstance();
            AimAssist aimAssist = AimAssist.getInstance();

            for (CMPlayer cmPlayer : cmData.getPlayers()) {
                if (cmPlayer == null || (cmPlayer.isTeammate() && !teammateRender.isValue()) || !cmPlayer.isAlive())
                    continue;

                float corpseAlpha = corpseAlphaMap.getOrDefault(cmPlayer.getUuid(), 1.0f);
                if (corpseAlpha < 0.01f) continue;

                Vec3d interpolatedPos = cmPlayer.getLerpedPos();
                if (interpolatedPos == null) continue;

                boolean isTarget = (autoShoot != null && autoShoot.isState()
                        && autoShoot.getCurrentTarget() != null
                        && autoShoot.getCurrentTarget().getUuid().equals(cmPlayer.getUuid()))
                        || (aimAssist != null && aimAssist.isState()
                        && aimAssist.getCurrentTarget() != null
                        && aimAssist.getCurrentTarget().getUuid().equals(cmPlayer.getUuid()));
                boolean canSee = getCachedCanSee(cmPlayer);
                if (onlyVisible.isValue() && !canSee) continue;

                boolean isTeammate = cmPlayer.isTeammate();

                int bodyColor;
                if (isTarget) {
                    bodyColor = canSee ? potentialVisibleTargetColor.getColorNoAlpha() : potentialNotVisibleTargetColor.getColorNoAlpha();
                } else if (isTeammate) {
                    bodyColor = teammateAliveBodyColor.getColorNoAlpha();
                } else {
                    bodyColor = canSee ? bodyVisibleColor.getColorNoAlpha() : bodyNotVisibleColor.getColorNoAlpha();
                }

                int alpha = (int) (255 * corpseAlpha);
                bodyColor = (bodyColor & 0x00FFFFFF) | (alpha << 24);

                Vector4d corner4d = Projection.getVector4D(interpolatedPos, CORNER_BOX);
                if (corner4d != null) {
                    float posX = (float) corner4d.x;
                    float posY = (float) corner4d.y;
                    float endPosX = (float) corner4d.z;
                    float endPosY = (float) corner4d.w;
                    float size = (endPosX - posX) / 3;

                    Render2D.rect(posX - 0.5F, posY - 0.5F, size, 0.5F, bodyColor);
                    Render2D.rect(posX - 0.5F, posY, 0.5F, size + 0.5F, bodyColor);
                    Render2D.rect(posX - 0.5F, endPosY - size - 0.5F, 0.5F, size, bodyColor);
                    Render2D.rect(posX - 0.5F, endPosY - 0.5F, size, 0.5F, bodyColor);
                    Render2D.rect(endPosX - size + 1, posY - 0.5F, size, 0.5F, bodyColor);
                    Render2D.rect(endPosX + 0.5F, posY, 0.5F, size + 0.5F, bodyColor);
                    Render2D.rect(endPosX + 0.5F, endPosY - size - 0.5F, 0.5F, size, bodyColor);
                    Render2D.rect(endPosX - size + 1, endPosY - 0.5F, size, 0.5F, bodyColor);

                    if (flatBoxOutline.isValue()) {
                        int black = 0x80000000;

                        Render2D.rect(posX - 1F, posY - 1, size + 1, 1.5F, black);
                        Render2D.rect(posX - 1F, posY + 0.5F, 1.5F, size + 0.5F, black);
                        Render2D.rect(posX - 1F, endPosY - size - 1, 1.5F, size, black);
                        Render2D.rect(posX - 1F, endPosY - 1, size + 1, 1.5F, black);
                        Render2D.rect(endPosX - size + 0.5F, posY - 1, size + 1, 1.5F, black);
                        Render2D.rect(endPosX, posY + 0.5F, 1.5F, size + 0.5F, black);
                        Render2D.rect(endPosX, endPosY - size - 1, 1.5F, size, black);
                        Render2D.rect(endPosX - size + 0.5F, endPosY - 1, size + 1, 1.5F, black);
                    }
                }
            }
        }
    }

    public @Nullable Integer getChamsColor(UUID entityUuid) {
        return chamsEntityColors.get(entityUuid);
    }

    public boolean shouldForceRenderChamsEntity(UUID entityUuid) {
        return isState() && render.isSelected("Chams") && chamsEntityColors.containsKey(entityUuid);
    }

    private void drawSkeleton(CMPlayer cmPlayer, float corpseAlpha, boolean isTarget) {
        if (cmPlayer.getLerpedHitboxes().isEmpty()) {
            cmPlayer.updateLerpedBoxes();
        }

        int baseColor;
        if (!cmPlayer.isAlive()) {
            baseColor = bodyDeadColor.getColorNoAlpha();
        } else if (cmPlayer.isTeammate()) {
            baseColor = teammateAliveBodyColor.getColorNoAlpha();
        } else if (skeletonColorMode.isSelected("Static")) {
            baseColor = skeletonColor.getColorNoAlpha();
        } else {
            boolean canSee = getCachedCanSee(cmPlayer);
            if (onlyVisible.isValue() && !canSee) {
                return;
            }
            baseColor = canSee ? skeletonVisibleColor.getColorNoAlpha() : skeletonNotVisibleColor.getColorNoAlpha();
        }

        int alpha = (int) (255 * corpseAlpha);
        int color = (baseColor & 0x00FFFFFF) | (alpha << 24);
        List<Render3D.Line> lines = onlyVisible.isValue() ? Render3D.LINE_DEPTH : Render3D.LINE_NO_DEPTH;
        float width = skeletonWidth.getValue();

        Vector3f rightVec = scratchRightVec.set(1, 0, 0);
        DisplayEntity.ItemDisplayEntity rootDisplay = cmPlayer.getItemDisplay();
        if (rootDisplay != null) {
            float tickDelta = mc.getRenderTickCounter() != null ? mc.getRenderTickCounter().getTickProgress(false) : 1.0f;
            float yaw = (rootDisplay.lastYaw != 0.0f && Math.abs(rootDisplay.getYaw() - rootDisplay.lastYaw) < 180.0f)
                    ? MathHelper.lerp(tickDelta, rootDisplay.lastYaw, rootDisplay.getYaw())
                    : rootDisplay.getYaw();
            rightVec.rotateY((float) Math.toRadians(-yaw));
        } else {
            Quaternionfc quat = cmPlayer.getLerpedRotation();
            if (quat != null) {
                rightVec.rotate(quat);
            }
        }

        List<ModelHitbox> headList = cmPlayer.getHeadHitboxes();
        List<ModelHitbox> bodyList = cmPlayer.getBodyHitboxes();
        List<ModelHitbox> armsList = cmPlayer.getArmsHitboxes();
        List<ModelHitbox> legsList = cmPlayer.getLegsHitboxes();

        Vec3d headCenter = null;
        if (!headList.isEmpty()) {
            headCenter = headList.getFirst().getCenter();
        } else {
            Box hb = cmPlayer.getLerpedHeadBox();
            if (hb != null) {
                headCenter = hb.getCenter();
            }
        }

        Vec3d neck = null;
        Vec3d pelvis = null;
        if (!bodyList.isEmpty()) {
            double bestTopY = -Double.MAX_VALUE;
            double bestBotY = Double.MAX_VALUE;
            for (ModelHitbox b : bodyList) {
                Vec3d top = getHitboxTopCenter(b);
                Vec3d bot = getHitboxBottomCenter(b);
                if (top.y > bestTopY) {
                    bestTopY = top.y;
                    neck = top;
                }
                if (bot.y < bestBotY) {
                    bestBotY = bot.y;
                    pelvis = bot;
                }
            }
        } else {
            Box bb = cmPlayer.getLerpedBodyBox();
            if (bb != null) {
                Vec3d bc = bb.getCenter();
                neck = new Vec3d(bc.x, bb.maxY, bc.z);
                pelvis = new Vec3d(bc.x, bb.minY, bc.z);
            }
        }

        if (headCenter != null && neck != null) {
            addSkeletonBone(lines, headCenter, neck, color, width);
        }
        if (neck != null && pelvis != null) {
            addSkeletonBone(lines, neck, pelvis, color, width);
        }
        if (neck != null && !armsList.isEmpty()) {
            drawLimbChain(armsList, neck, rightVec, lines, color, width);
        }
        if (pelvis != null && !legsList.isEmpty()) {
            drawLimbChain(legsList, pelvis, rightVec, lines, color, width);
        }
    }

    private void drawLimbChain(List<ModelHitbox> hitboxes, Vec3d anchor, Vector3f rightVec,
                               List<Render3D.Line> lines, int color, float width) {
        validLimbsScratch.clear();
        for (int i = 0; i < hitboxes.size(); i++) {
            ModelHitbox h = hitboxes.get(i);
            if (h != null && h.getCenter() != null) {
                validLimbsScratch.add(h);
            }
        }
        int validCount = validLimbsScratch.size();
        if (validCount == 0) return;

        if (validCount == 1) {
            drawSingleSideLimb(validLimbsScratch, anchor, lines, color, width);
            return;
        }

        if (dotsScratch.length < validCount) {
            dotsScratch = new double[validCount];
        }
        double minDot = Double.MAX_VALUE;
        double maxDot = -Double.MAX_VALUE;
        for (int i = 0; i < validCount; i++) {
            Vec3d c = validLimbsScratch.get(i).getCenter();
            double dot = (c.x - anchor.x) * rightVec.x + (c.z - anchor.z) * rightVec.z;
            dotsScratch[i] = dot;
            if (dot < minDot) minDot = dot;
            if (dot > maxDot) maxDot = dot;
        }

        leftLimbsScratch.clear();
        rightLimbsScratch.clear();

        if (validCount == 2) {
            if (dotsScratch[0] <= dotsScratch[1]) {
                leftLimbsScratch.add(validLimbsScratch.get(0));
                rightLimbsScratch.add(validLimbsScratch.get(1));
            } else {
                leftLimbsScratch.add(validLimbsScratch.get(1));
                rightLimbsScratch.add(validLimbsScratch.get(0));
            }
        } else {
            double midDot = (minDot + maxDot) * 0.5;
            for (int i = 0; i < validCount; i++) {
                if (dotsScratch[i] < midDot) {
                    leftLimbsScratch.add(validLimbsScratch.get(i));
                } else {
                    rightLimbsScratch.add(validLimbsScratch.get(i));
                }
            }
        }

        drawSingleSideLimb(leftLimbsScratch, anchor, lines, color, width);
        drawSingleSideLimb(rightLimbsScratch, anchor, lines, color, width);
    }

    private void drawSingleSideLimb(List<ModelHitbox> side, Vec3d anchor,
                                    List<Render3D.Line> lines, int color, float width) {
        if (side.isEmpty()) return;
        side.sort((a, b) -> Double.compare(b.getCenter().y, a.getCenter().y));

        Vec3d prevEnd = anchor;
        for (ModelHitbox h : side) {
            Vec3d p1 = getHitboxTopCenter(h);
            Vec3d p2 = getHitboxBottomCenter(h);
            if (prevEnd != anchor && p1.squaredDistanceTo(anchor) < p1.squaredDistanceTo(prevEnd)) {
                prevEnd = anchor;
            }
            boolean p1Closer = p1.squaredDistanceTo(prevEnd) <= p2.squaredDistanceTo(prevEnd);
            Vec3d start = p1Closer ? p1 : p2;
            Vec3d end = p1Closer ? p2 : p1;

            addSkeletonBone(lines, prevEnd, start, color, width);
            addSkeletonBone(lines, start, end, color, width);
            prevEnd = end;
        }
    }

    private static Vec3d getHitboxTopCenter(ModelHitbox h) {
        Box lb = h.getLocalBox();
        Vec3d c = lb.getCenter();
        return h.transformLocal(c.x, lb.maxY, c.z);
    }

    private static Vec3d getHitboxBottomCenter(ModelHitbox h) {
        Box lb = h.getLocalBox();
        Vec3d c = lb.getCenter();
        return h.transformLocal(c.x, lb.minY, c.z);
    }

    private static void addSkeletonBone(List<Render3D.Line> lines, Vec3d a, Vec3d b, int color, float width) {
        if (a != null && b != null && a.squaredDistanceTo(b) > 1e-6) {
            lines.add(new Render3D.Line(null, a, b, color, color, width));
        }
    }

    public boolean isChamsActive() {
        return isState() && render.isSelected("Chams");
    }

    public boolean shouldGlow(Entity entity) {
        if (!isState() || !render.isSelected("Chams") || !chamsGlow.isValue() || entity == null) {
            return false;
        }
        ChamsData data = chamsDataMap.get(entity.getUuid());
        if (data != null) {
            return data.glowColor() != 0 || data.glowNotVisibleColor() != 0;
        }
        return false;
    }

    public int getGlowColorFor(UUID uuid, int defaultColor) {
        if (!isState() || !render.isSelected("Chams") || !chamsGlow.isValue()) {
            return 0;
        }
        ChamsData data = chamsDataMap.get(uuid);
        if (data != null) {
            return data.glowColor() != 0 ? data.glowColor() : data.glowNotVisibleColor();
        }
        return 0;
    }

    public int getGlowColorFor(Entity entity) {
        if (entity == null) return 0;
        return getGlowColorFor(entity.getUuid(), 0);
    }

    public ChamsData getChamsData(UUID uuid) {
        return chamsDataMap.get(uuid);
    }

    private void updateChamsEntities(CMPlayer player, float corpseAlpha, boolean isTarget) {
        if (mc.world == null || mc.player == null) return;
        if (!render.isSelected("Chams")) return;
        if (corpseAlpha < 0.01f) return;

        List<DisplayEntity.ItemDisplayEntity> parts = cmData.getPlayerParts().get(player.getUuid());
        if (parts == null || parts.isEmpty()) return;

        boolean isAlive = player.isAlive();
        float alphaFloat = corpseAlpha * chamsAlpha.getValue();
        int alphaInt = (int) (alphaFloat * 255);

        boolean isDynamic = chamsColorMode.isSelected("Dynamic");
        boolean isTeammate = player.isTeammate();
        int visibleColor;
        int notVisibleColor;

        if (isDynamic) {
            if (isAlive) {
                if (isTeammate) {
                    visibleColor = teammateAliveBodyColor.getColorNoAlpha();
                    notVisibleColor = teammateAliveBodyColor.getColorNoAlpha();
                } else {
                    visibleColor = isTarget
                            ? chamsVisibleTargetColor.getColorNoAlpha()
                            : chamsVisibleColor.getColorNoAlpha();
                    notVisibleColor = isTarget
                            ? chamsNotVisibleTargetColor.getColorNoAlpha()
                            : chamsNotVisibleColor.getColorNoAlpha();
                }
            } else {
                visibleColor = bodyDeadColor.getColorNoAlpha();
                notVisibleColor = bodyDeadColor.getColorNoAlpha();
            }
        } else {
            int staticCol = chamsColor.getColorNoAlpha();
            visibleColor = staticCol;
            notVisibleColor = staticCol;
        }

        int legacyColor = (visibleColor & 0x00FFFFFF) | (alphaInt << 24);

        int glowVisibleColor = 0;
        int glowNotVisibleColor = 0;
        if (isAlive && chamsGlow.isValue()) {
            if (glowColorMode.isSelected("Custom")) {
                glowVisibleColor = glowCustomColor.getColorNoAlpha() & 0xFFFFFF;
                glowNotVisibleColor = isDynamic
                        ? (glowCustomNotVisibleColor.getColorNoAlpha() & 0xFFFFFF)
                        : glowVisibleColor;
            } else {
                glowVisibleColor = visibleColor & 0xFFFFFF;
                glowNotVisibleColor = notVisibleColor & 0xFFFFFF;
            }
        }

        ChamsData data = new ChamsData(visibleColor, notVisibleColor, alphaFloat, isTarget, glowVisibleColor, glowNotVisibleColor);

        for (DisplayEntity.ItemDisplayEntity part : parts) {
            UUID partUuid = part.getUuid();
            chamsEntityColors.put(partUuid, legacyColor);
            chamsDataMap.put(partUuid, data);
            activeChamsThisFrame.add(partUuid);
        }
    }

    private void clear() {
        deathTimes.clear();
        lastAlivePositions.clear();
        highlightStartTimes.clear();
        savedShootPositions.clear();
        killFadeStartTimes.clear();
        chamsEntityColors.clear();
        chamsDataMap.clear();
        activeChamsThisFrame.clear();
        lastRealHeadBox.clear();
        lastRealBodyBox.clear();
        corpseAlphaMap.clear();
    }

    public Pair<Boolean, @Nullable CMPlayer> getPotentialTarget() {
        AutoShoot autoShoot = AutoShoot.getInstance();
        AimAssist aimBot = AimAssist.getInstance();

        boolean autoShootTarget = false;

        CMPlayer potentialTarget = null;
        if (autoShoot != null && autoShoot.isState()) {
            if (autoShoot.getCurrentTarget() != null)
                potentialTarget = autoShoot.getCurrentTarget();
            else
                potentialTarget = autoShoot.getPotentialTarget();
            autoShootTarget = true;
        }
        if (potentialTarget == null && aimBot != null && aimBot.isState()) {
            potentialTarget = aimBot.getCurrentTarget();
            autoShootTarget = false;
        }

        return new Pair<>(autoShootTarget, potentialTarget);
    }

    private int blendColor(int baseColor, int highlightColor, float factor) {
        if (factor <= 0f) return baseColor;
        if (factor >= 1f) return highlightColor;

        int a1 = (baseColor >> 24) & 0xFF;
        int r1 = (baseColor >> 16) & 0xFF;
        int g1 = (baseColor >> 8) & 0xFF;
        int b1 = baseColor & 0xFF;

        int a2 = (highlightColor >> 24) & 0xFF;
        int r2 = (highlightColor >> 16) & 0xFF;
        int g2 = (highlightColor >> 8) & 0xFF;
        int b2 = highlightColor & 0xFF;

        int a = (int) (a1 + (a2 - a1) * factor);
        int r = (int) (r1 + (r2 - r1) * factor);
        int g = (int) (g1 + (g2 - g1) * factor);
        int b = (int) (b1 + (b2 - b1) * factor);

        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    // ==================== HELPER METHODS ====================

    private Box createDefaultHeadBox(Vec3d pos) {
        float headSize = 0.31f;
        return new Box(
                pos.x - headSize, pos.y,
                pos.z - headSize, pos.x + headSize,
                pos.y + 0.5, pos.z + headSize
        );
    }

    private Box createDefaultBodyBox(Box headBox, Vec3d pos) {
        float bodySize = 0.31f;
        return new Box(
                pos.x - bodySize, headBox.minY - 1.4,
                pos.z - bodySize, pos.x + bodySize,
                headBox.minY, pos.z + bodySize
        );
    }

    private Box[] createPredictedBoxes(Vec3d predictedPos, CMPlayer player) {
        Box predictedHeadBox;
        Box predictedBodyBox;

        if (player != null) {
            Vec3d offset = predictedPos.subtract(player.getLerpedPos());
            Box originalHead = player.getRealHeadBox();
            Box originalBody = player.getLerpedBodyBox();

            return new Box[]{
                    originalHead != null ? originalHead.offset(offset) : null,
                    originalBody != null ? originalBody.offset(offset) : null
            };
        }

        predictedHeadBox = createDefaultHeadBox(predictedPos);
        predictedBodyBox = createDefaultBodyBox(predictedHeadBox, predictedPos);

        return new Box[]{predictedHeadBox, predictedBodyBox};
    }
}
