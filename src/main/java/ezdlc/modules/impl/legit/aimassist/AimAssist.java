package ezdlc.modules.impl.legit.aimassist;

import ezdlc.Initialization;
import ezdlc.countermine.combat.PenetrationUtil;
import ezdlc.countermine.combat.ReactionTracker;
import ezdlc.countermine.core.CMData;
import ezdlc.countermine.core.CMPlayer;
import ezdlc.countermine.trackers.gun.GunDetector;
import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.events.api.EventHandler;
import ezdlc.events.impl.DrawEvent;
import ezdlc.events.impl.TickEvent;
import ezdlc.modules.impl.misc.Settings;
import ezdlc.modules.impl.rage.BackTrack;
import ezdlc.modules.impl.rage.autoshoot.AutoShoot;
import ezdlc.countermine.trackers.EffectTracker;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleCategory;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.ColorSetting;
import ezdlc.modules.module.setting.implement.MultiSelectSetting;
import ezdlc.modules.module.setting.implement.RangeSetting;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.modules.module.setting.implement.SeparatorSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.util.Instance;
import ezdlc.util.render.FovHelper;
import lombok.Getter;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

@Getter
public final class AimAssist extends ModuleStructure {
    public static AimAssist getInstance() {
        return Instance.get(AimAssist.class);
    }

    private final CMData cmData;
    private final FovHelper fovHelper = new FovHelper();
    private final ReactionTracker reactionTracker = new ReactionTracker();
    private final AimAssistRotator rotator;

    private CMPlayer currentTarget = null;
    private long lastTargetSeenTime = 0;

    SelectSetting rotationMode = new SelectSetting("Rotation Mode", "Algorithmic smooth or ML neural/dataset rotation")
            .value("Smooth", "Neural")
            .selected("Smooth");

    SelectSetting mlSource = new SelectSetting("ML Source", "Neural model or recorded dataset playback")
            .value("Auto", "Model", "Dataset")
            .selected("Auto")
            .visible(() -> rotationMode.isSelected("Neural"));

    SliderSettings mlSpeed = new SliderSettings("ML Speed", "Urgency bias (1.00 = pure recorded model)")
            .setValue(1.0F).range(0.5F, 1.5F)
            .visible(() -> rotationMode.isSelected("Neural"));

    SliderSettings mlVariance = new SliderSettings("ML Variance", "Sampling temperature (1.00 = pure recorded spread)")
            .setValue(1.0F).range(0.35F, 1.4F)
            .visible(() -> rotationMode.isSelected("Neural"));

    BooleanSetting mlReaction = new BooleanSetting("ML Reaction", "Use reaction distribution from trained neural profile")
            .setValue(true)
            .visible(() -> rotationMode.isSelected("Neural"));

    BooleanSetting humanize = new BooleanSetting("Humanization", "Natural hand movements and curves")
            .setValue(true);

    RangeSetting reactionDelayRange = new RangeSetting("Reaction Delay", "Reaction delay range (ms)")
            .range(0, 500)
            .rangeValues(80, 150);

    SliderSettings aimSpeed = new SliderSettings("Aim Speed", "Smooth camera rotation speed")
            .setValue(0.24F).range(0.05F, 1.0F);

    BooleanSetting silentAim = new BooleanSetting("Silent Aim", "Don't change camera rotation")
            .setValue(false);

    SliderSettings centerStrength = new SliderSettings("Center Strength", "How strongly crosshair is pulled to the center of the multipoint")
            .setValue(0.75F).range(0.0F, 1.0F);

    SliderSettings curveArc = new SliderSettings("Curve Arc", "Trajectory curvature intensity")
            .setValue(0.15F).range(0.0F, 0.5F)
            .visible(humanize::isValue);

    BooleanSetting curveEasing = new BooleanSetting("Curve Easing", "Smooth acceleration and deceleration")
            .setValue(true)
            .visible(humanize::isValue);

    SliderSettings speedVariance = new SliderSettings("Speed Variance", "Random speed fluctuations")
            .setValue(0.09F).range(0.0F, 0.20F)
            .visible(humanize::isValue);

    SliderSettings humanJitter = new SliderSettings("Micro-Jitter", "Natural hand tremor intensity")
            .setValue(0.10F).range(0.0F, 0.3F)
            .visible(humanize::isValue);

    BooleanSetting boneVariance = new BooleanSetting("Bone Variance", "Randomize target point inside hitbox")
            .setValue(true)
            .visible(() -> humanize.isValue() && centerStrength.getValue() < 0.01f);

    BooleanSetting overshoot = new BooleanSetting("Overshoot", "Simulate natural aim overshoot on fast flicks")
            .setValue(true)
            .visible(humanize::isValue);

    SliderSettings overshootAmount = new SliderSettings("Overshoot Amount", "Overshoot strength on fast movements")
            .setValue(0.10F).range(0.02F, 0.40F)
            .visible(() -> humanize.isValue() && overshoot.isValue());

    SliderSettings overshootPause = new SliderSettings("Overshoot Pause", "Hold duration at overshoot peak (ms)")
            .setValue(40.0F).range(0.0F, 150.0F)
            .visible(() -> humanize.isValue() && overshoot.isValue());

    BooleanSetting switchDelay = new BooleanSetting("Switch Delay", "Pause briefly before switching to a new target")
            .setValue(true)
            .visible(humanize::isValue);

    SliderSettings switchDelayMs = new SliderSettings("Switch Delay Time", "Target switch hesitation delay (ms)")
            .setValue(65.0F).range(0.0F, 250.0F)
            .visible(() -> humanize.isValue() && switchDelay.isValue());

    BooleanSetting checkSmoke = new BooleanSetting("Check Smoke", "Don't target players in smoke")
            .setValue(true);

    BooleanSetting checkFlash = new BooleanSetting("Check Flash", "Don't aim while flashed")
            .setValue(true);

    BooleanSetting avoidEdgePeek = new BooleanSetting("Avoid Edge Peek", "Ignore tiny edge pixels barely peeking from cover")
            .setValue(true);

    BooleanSetting bodyAim = new BooleanSetting("Body Aim", "Aim only at body");

    MultiSelectSetting bodyAimPoints = new MultiSelectSetting("Body Aim Points", "Points to target when Body Aim is enabled")
            .value("Body", "Arms", "Legs")
            .selected("Body")
            .visible(bodyAim::isValue);

    SliderSettings fov = new SliderSettings("FOV", "Field of view for target search")
            .setValue(20.0F).range(1.0F, 180.0F);

    BooleanSetting renderFov = new BooleanSetting("Render FOV", "Display FOV circle")
            .setValue(true);

    ColorSetting fovColor = new ColorSetting("FOV Color", "FOV outline color")
            .value(0xFFFFFFFF)
            .visible(() -> renderFov.isValue());

    BooleanSetting penetrationEnabled = new BooleanSetting("Aim Through Blocks", "Aim at target behind blocks")
            .setValue(false);

    BooleanSetting dynamicPenetration = new BooleanSetting("Dynamic Blocks", "Blocks depending on weapon type")
            .setValue(true)
            .visible(penetrationEnabled::isValue);

    BooleanSetting onlyScope = new BooleanSetting("Respect OnlyScope", "Respect OnlyScope setting from Settings")
            .setValue(true);

    public AimAssist() {
        super("AimAssist", "Smoothly assists your aim toward targets", ModuleCategory.LEGIT);
        setUnregisterEvents(false);
        settings(
                new SeparatorSetting("Humanization"),
                rotationMode, mlSource, mlSpeed, mlVariance, mlReaction,
                humanize, curveArc, curveEasing, speedVariance, humanJitter, boneVariance, overshoot, overshootAmount, overshootPause, switchDelay, switchDelayMs,
                new SeparatorSetting("Reaction Time"),
                reactionDelayRange,
                new SeparatorSetting("General"),
                aimSpeed, silentAim, centerStrength, checkSmoke, checkFlash, avoidEdgePeek, bodyAim, bodyAimPoints,
                new SeparatorSetting("FOV"),
                fov, renderFov, fovColor,
                new SeparatorSetting("Other"),
                penetrationEnabled, dynamicPenetration, onlyScope
        );

        this.cmData = Initialization.getInstance().getManager().getCmData();
        this.rotator = new AimAssistRotator(this);
    }

    private void resetTarget() {
        currentTarget = null;
        lastTargetSeenTime = 0;
        rotator.onTargetLost(silentAim.isValue());
    }

    private void clearAim() {
        currentTarget = null;
        rotator.onClearAim(silentAim.isValue());
    }

    private boolean isInvalidGun(@Nullable GunType gun) {
        if (gun == null) return false;
        if (gun.isOther() || gun.isKnife() || gun.isGrenade()) return true;
        if (onlyScope.isValue() && gun.hasScope() && Settings.getInstance().isOnlyInScope(gun)) {
            return !Initialization.getInstance().getManager().getGunDetector().getScopeType().inScope();
        }
        return false;
    }

    @Override
    public void deactivate() {
        resetTarget();
        reactionTracker.clear();
        rotator.onDeactivate();
        fovHelper.reset();
    }

    @EventHandler
    public void onTick(TickEvent e) {
        if (!isState()) return;

        if (AutoShoot.getInstance().isState()
                || mc.player == null
                || mc.world == null
                || mc.player.getGameMode() == GameMode.SPECTATOR
                || (checkFlash.isValue() && EffectTracker.getInstance() != null && EffectTracker.getInstance().isFlashed())) {
            resetTarget();
            reactionTracker.clear();
            return;
        }

        long now = System.currentTimeMillis();
        GunDetector gunDetector = Initialization.getInstance().getManager().getGunDetector();
        GunType currentGun = gunDetector.getCurrentGun();
        double reactionMaxThickness = penetrationEnabled.isValue() ? getCurrentMaxBlocks(currentGun) : 0.0;
        boolean useMlReaction = rotationMode.isSelected("Neural") && mlReaction.isValue();
        reactionTracker.update(
                cmData, now, checkSmoke.isValue(), 150L,
                true, 0L,
                reactionDelayRange.getMinInt(), reactionDelayRange.getMaxInt(),
                reactionMaxThickness,
                useMlReaction
        );

        if (isInvalidGun(currentGun)) {
            resetTarget();
            return;
        }

        CMPlayer target = getTargetInFov(currentGun);
        if (target == null || target.isTeammate() || !target.isAlive()) {
            if (now - lastTargetSeenTime > 150L) {
                resetTarget();
            } else {
                clearAim();
            }
            return;
        }
        lastTargetSeenTime = now;

        if (!reactionTracker.isReady(
                target, now, true,
                0L, reactionDelayRange.getMinInt(), reactionDelayRange.getMaxInt(),
                0L, useMlReaction
        )) {
            clearAim();
            return;
        }

        currentTarget = target;
    }

    @EventHandler
    public void onDraw(DrawEvent e) {
        if (mc.player == null || mc.world == null) {
            rotator.resetAimState();
            return;
        }

        if (!isState()) {
            if (rotator.isReturning() && silentAim.isValue() && rotator.isInitialized()) {
                rotator.updateSilentReturn();
            } else {
                rotator.resetAimState();
                rotator.trackIdleHand();
            }
            return;
        }

        if (currentTarget == null
                || !currentTarget.isAlive()
                || currentTarget.isTeammate()
                || !isPlayerInFov(currentTarget)
                || (checkFlash.isValue() && EffectTracker.getInstance() != null && EffectTracker.getInstance().isFlashed())) {
            rotator.handleNoTarget(silentAim.isValue());
            return;
        }

        GunType currentGun = Initialization.getInstance().getManager().getGunDetector().getCurrentGun();
        if (isInvalidGun(currentGun)) {
            rotator.handleNoTarget(silentAim.isValue());
            return;
        }

        Vec3d aimPos = resolveAimPos(currentGun);
        if (aimPos == null) {
            rotator.handleNoTarget(silentAim.isValue());
            return;
        }

        rotator.updateAim(currentTarget, aimPos);
    }

    private @Nullable Vec3d resolveAimPos(@Nullable GunType currentGun) {
        Set<String> rayPoints = getRayPoints(currentTarget, currentGun);
        double maxThickness = getCurrentMaxBlocks(currentGun);

        BackTrack bt = BackTrack.getInstance();
        Vec3d aimPos = (bt != null && bt.isState())
                ? bt.getBestBacktrackPoint(currentTarget, rayPoints, maxThickness)
                : null;
        if (aimPos == null) {
            aimPos = PenetrationUtil.getBestTargetPointWithinMaxThickness(currentTarget, rayPoints, maxThickness, avoidEdgePeek.isValue()) != null
                    ? PenetrationUtil.getBestTargetPointWithinMaxThickness(currentTarget, rayPoints, maxThickness, avoidEdgePeek.isValue()).pos()
                    : null;
            if (aimPos == null) return null;
        }
        return aimPos;
    }

    private Set<String> getRayPoints(@Nullable CMPlayer target, @Nullable GunType gun) {
        if (bodyAim.isValue()) {
            return getBodyAimPointsSet();
        }
        Set<String> defaultPoints = Settings.getInstance().getRayPoints(gun);
        if (gun == GunType.AWP
                && target != null
                && defaultPoints.contains("Body")
                && PenetrationUtil.canSee(target, Set.of("Body"), PenetrationUtil.DEFAULT_STEP)) {
            return Set.of("Body");
        }
        return defaultPoints;
    }

    private Set<String> getBodyAimPointsSet() {
        Set<String> points = bodyAimPoints.getSelectedAsSet();
        return points.isEmpty() ? Set.of("Body") : points;
    }

    @EventHandler
    public void drawFov(DrawEvent e) {
        if (!isState()) return;

        boolean targetVisible = renderFov.isValue() && mc.player != null && mc.player.getGameMode() != GameMode.SPECTATOR;
        GunType currentGun = Initialization.getInstance().getManager().getGunDetector().getCurrentGun();
        if (targetVisible && isInvalidGun(currentGun)) {
            targetVisible = false;
        }
        fovHelper.render(targetVisible, fov.getValue(), fovColor.getColor());
    }

    private double getCurrentMaxBlocks(@Nullable GunType gun) {
        Settings s = Settings.getInstance();
        return penetrationEnabled.isValue() ? (dynamicPenetration.isValue() ? s.getPenetrationThickness(gun) : Double.MAX_VALUE) : 0;
    }

    private CMPlayer getTargetInFov(@Nullable GunType currentGun) {
        if (mc.player == null || cmData.getPlayers().isEmpty()) return null;

        Set<String> rayPoints = bodyAim.isValue() ? getBodyAimPointsSet() : Settings.getInstance().getRayPoints(currentGun);
        double maxThickness = getCurrentMaxBlocks(currentGun);

        BackTrack bt = BackTrack.getInstance();
        boolean btActive = bt != null && bt.isState();

        EffectTracker effectTracker = EffectTracker.getInstance();
        if (currentTarget != null && currentTarget.isAlive() && !currentTarget.isTeammate() && isPlayerInFov(currentTarget)) {
            if (!checkSmoke.isValue() || effectTracker == null || !effectTracker.isEntityInSmoke(currentTarget)) {
                boolean canHit = (btActive && bt.canHitBacktrack(currentTarget, rayPoints, maxThickness))
                        || PenetrationUtil.getBestTargetPointWithinMaxThickness(currentTarget, rayPoints, maxThickness, avoidEdgePeek.isValue()) != null;
                if (canHit) {
                    return currentTarget;
                }
            }
        }

        List<CMPlayer> validTargets = cmData.getPlayers().stream()
                .filter(CMPlayer::isAlive)
                .filter(player -> !player.isTeammate())
                .filter(player -> !checkSmoke.isValue() || effectTracker == null || !effectTracker.isEntityInSmoke(player))
                .filter(this::isPlayerInFov)
                .filter(player -> PenetrationUtil.getBestTargetPointWithinMaxThickness(player, rayPoints, maxThickness, avoidEdgePeek.isValue()) != null)
                .toList();

        if (validTargets.isEmpty()) return null;

        return validTargets.stream()
                .min(Comparator.comparingDouble(p -> FovHelper.getAngleToPlayer(p, FovHelper.getRecoilLookVec())))
                .orElse(null);
    }

    public boolean isPlayerInFov(CMPlayer player) {
        return FovHelper.isPlayerInFov(player, fov.getValue());
    }
}
