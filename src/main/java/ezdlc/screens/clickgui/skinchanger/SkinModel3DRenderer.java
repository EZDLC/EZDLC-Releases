package ezdlc.screens.clickgui.skinchanger;

import ezdlc.countermine.trackers.gun.GunType;
import ezdlc.countermine.skinchanger.GunSkinData;
import ezdlc.countermine.skinchanger.SkinChanger;
import ezdlc.countermine.skinchanger.SkinDatabase;
import ezdlc.screens.clickgui.AnimationTimeline;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.EasingFunctions;
import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.entity.state.ItemEntityRenderState;
import net.minecraft.entity.EntityType;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Locale;

public final class SkinModel3DRenderer {

    private ItemStack stack = ItemStack.EMPTY;
    private final ItemEntityRenderState entityRenderState = new ItemEntityRenderState();
    private float yaw = -35.0F;
    private float targetYaw = -35.0F;
    private float yawVelocity = 0.0F;
    private float offsetY = 0.28F;

    private boolean dragging = false;
    private float lastDragX = 0.0F;

    private boolean autoRotate = true;
    private final AnimationTimeline switchAnim = new AnimationTimeline();
    private float hoverProgress = 0.0F;
    private float glowPulseTime = 0.0F;

    private long lastTime = System.currentTimeMillis();

    private float x;
    private float y;
    private float width;
    private float height;

    private String currentSkinModelId = null;
    private GunSkinData currentGun = null;

    public SkinModel3DRenderer() {
        switchAnim.setValue(1.0);
        entityRenderState.entityType = EntityType.ITEM;
        entityRenderState.light = 15728880;
        entityRenderState.renderedAmount = 1;
        entityRenderState.seed = 0;
        entityRenderState.age = 0.0F;
        entityRenderState.uniqueOffset = 0.0F;
        entityRenderState.outlineColor = 0;
    }

    public void setSkin(String skinModelId) {
        setSkin(skinModelId, null);
    }

    public void setSkin(String skinModelId, GunSkinData gun) {
        this.currentSkinModelId = skinModelId;
        this.currentGun = gun;
        if (skinModelId != null && !skinModelId.isEmpty()) {
            this.stack = SkinChanger.createSkinStack(skinModelId);
        } else {
            this.stack = ItemStack.EMPTY;
        }
        updateEntityRenderState();
        triggerSwitchAnimation();
    }

    public void setStack(ItemStack stack) {
        this.stack = (stack != null) ? stack : ItemStack.EMPTY;
        this.currentSkinModelId = null;
        this.currentGun = null;
        updateEntityRenderState();
        triggerSwitchAnimation();
    }

    private void updateEntityRenderState() {
        if (stack.isEmpty()) {
            entityRenderState.itemRenderState.clear();
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        SkinChanger.setBypass(true);
        try {
            mc.getItemModelManager().clearAndUpdate(
                    entityRenderState.itemRenderState,
                    stack,
                    ItemDisplayContext.GROUND,
                    mc.world,
                    null,
                    0
            );
        } finally {
            SkinChanger.setBypass(false);
        }
        entityRenderState.entityType = EntityType.ITEM;
        entityRenderState.light = 15728880;
        entityRenderState.renderedAmount = 1;
        entityRenderState.seed = 0;
        entityRenderState.age = 0.0F;
        entityRenderState.uniqueOffset = 0.0F;
        entityRenderState.outlineColor = 0;
    }

    private void triggerSwitchAnimation() {
        this.switchAnim.setValue(0.0);
        this.switchAnim.animate(1.0, 0.40, EasingFunctions.expoOut);
        this.targetYaw += 30.0F;
    }

    public void resetOrientation() {
        this.targetYaw = -35.0F;
        this.yawVelocity = 0.0F;
        this.autoRotate = true;
        triggerSwitchAnimation();
    }

    public void setBounds(float x, float y, float width, float height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public void render(DrawContext context, float mouseX, float mouseY, float delta, float alpha) {
        long now = System.currentTimeMillis();
        float dt = Math.min((now - lastTime) / 1000.0F, 0.1F);
        lastTime = now;

        switchAnim.update();
        float switchProg = (float) switchAnim.getValue();

        glowPulseTime += dt * 1.5F;
        if (glowPulseTime > 1000.0F) glowPulseTime = 0.0F;

        boolean hovered = isMouseOver(mouseX, mouseY);
        hoverProgress = MathHelper.lerp(10.0F * dt, hoverProgress, hovered ? 1.0F : 0.0F);

        if (dragging) {
            autoRotate = false;
        } else if (Math.abs(yawVelocity) > 0.1F) {
            targetYaw += yawVelocity * dt;
            yawVelocity = MathHelper.lerp(4.0F * dt, yawVelocity, 0.0F);
        } else if (autoRotate) {
            targetYaw += 22.0F * dt;
            if (targetYaw >= 360.0F) {
                targetYaw -= 360.0F;
                yaw -= 360.0F;
            }
        }

        yaw = MathHelper.lerp(12.0F * dt, yaw, targetYaw);

        int bgCol = ColorMath.withAlpha(ColorMath.rgba(14, 18, 25, 255), alpha);
        Render2D.rect(x, y, width, height, bgCol, 6.0F);

        int accent = UiColorUtils.getAccent();
        float borderAlpha = (0.20F + 0.50F * hoverProgress) * alpha;
        int borderCol = ColorMath.interpolate(UiColorUtils.getCardBorder(), accent, hoverProgress);
        Render2D.outline(x, y, width, height, 0.75F, ColorMath.withAlpha(borderCol, borderAlpha), 6.0F);

        float centerX = x + width / 2.0F;
        float centerY = y + height / 2.0F - 4.0F;

        float pulseGlow = 0.05F + 0.03F * (float) Math.sin(glowPulseTime * 2.5F) + 0.04F * hoverProgress;

        Render2D.rect(centerX - 30.0F, centerY - 30.0F, 60.0F, 60.0F, ColorMath.withAlpha(accent, pulseGlow * alpha), 30.0F);
        Render2D.rect(centerX - 16.0F, centerY - 16.0F, 32.0F, 32.0F, ColorMath.withAlpha(accent, (pulseGlow * 1.6F) * alpha), 16.0F);

        if (!stack.isEmpty() && !entityRenderState.itemRenderState.isEmpty() && alpha > 0.08F) {
            float comp = Render2D.getScaleMultiplier();
            float alphaScale = alpha;
            float gunScale = getGunScaleMultiplier();
            float renderScale = 3.6F * 16.0F * comp * (0.85F + 0.15F * switchProg) * alphaScale * gunScale;

            if (renderScale > 0.1F) {
                int x1 = (int) Math.floor(x * comp);
                int y1 = (int) Math.floor((centerY - height / 2.0F) * comp);
                int x2 = (int) Math.ceil((x + width) * comp);
                int y2 = (int) Math.ceil((centerY + height / 2.0F) * comp);

                Quaternionf rot1 = new Quaternionf()
                        .rotateZ((float) Math.PI)
                        .rotateY((float) Math.toRadians(yaw));

                float curOffsetY = getGunOffsetY();
                Vector3f translation = new Vector3f(0.0F, curOffsetY, 0.0F);

                context.addEntity(entityRenderState, renderScale, translation, rot1, null, x1, y1, x2, y2);
            }
        }

        String hint = hovered ? "LMB: Rotate  RMB: Reset" : "3D Model Preview";
        int hintCol = ColorMath.withAlpha(UiColorUtils.getTextMuted(), (0.6F + 0.3F * hoverProgress) * alpha);
        float hintW = Fonts.INTER_REGULAR.getWidth(hint, 5.0F);
        Fonts.INTER_REGULAR.draw(hint, centerX - hintW / 2.0F, y + height - 9.0F, 5.0F, hintCol);
    }

    private GunSkinData resolveCurrentGun() {
        if (currentGun != null) return currentGun;
        if (currentSkinModelId != null && !currentSkinModelId.isEmpty()) {
            return SkinDatabase.getInstance().getGunByModelId(currentSkinModelId);
        }
        if (!stack.isEmpty()) {
            return SkinDatabase.getInstance().getGunByItemStack(stack);
        }
        return null;
    }

    private float getGunScaleMultiplier() {
        GunSkinData gun = resolveCurrentGun();
        if (gun != null) {
            String key = gun.getKey() != null ? gun.getKey().toLowerCase(Locale.ROOT) : "";
            GunType type = gun.getMappedGunType();
            if (type == GunType.ZEUS_X27 || key.contains("zeus")) {
                return 21.5F;
            }
            if (type == GunType.P2000 || key.contains("p2000")) {
                return 20.0F;
            }
            if (type == GunType.P250 || key.contains("p250")) {
                return 1.25F;
            }
            if (type == GunType.GLOCK_18 || key.contains("glock")) {
                return 1.15F;
            }
            if (type == GunType.FIVE_SEVEN || key.contains("five_seven") || key.contains("fiveseven")) {
                return 1.15F;
            }
            if (type == GunType.CZ75_AUTO || key.contains("cz_75") || key.contains("cz75")) {
                return 1.15F;
            }
            if (type == GunType.TEC_9 || key.contains("tec_9") || key.contains("tec9")) {
                return 1.15F;
            }
            if (type == GunType.DUAL_BERETTAS || key.contains("beretta")) {
                return 1.15F;
            }
            if (type == GunType.REVOLVER_R8 || key.contains("revolver")) {
                return 1.10F;
            }
            if (type == GunType.DESERT_EAGLE || key.contains("desert") || key.contains("deagle")) {
                return 1.10F;
            }
            if (type == GunType.GLOVES || key.contains("glove")) {
                return 1.30F;
            }
            if ((type != null && type.isGrenade()) || key.contains("grenade") || key.equals("he") || key.contains("molotov") || key.equals("smoke")) {
                return 1.35F;
            }
        }
        return 1.0F;
    }

    private float getGunOffsetY() {
        GunSkinData gun = resolveCurrentGun();
        if (gun != null) {
            String key = gun.getKey() != null ? gun.getKey().toLowerCase(Locale.ROOT) : "";
            GunType type = gun.getMappedGunType();
            if (type == GunType.ZEUS_X27 || key.contains("zeus")) {
                return 0.014F;
            }
            if (type == GunType.P2000 || key.contains("p2000")) {
                return 0.015F;
            }
            if (type == GunType.P250 || key.contains("p250")) {
                return 0.34F;
            }
            if (type == GunType.GLOCK_18 || key.contains("glock")
                    || type == GunType.FIVE_SEVEN || key.contains("five_seven")
                    || type == GunType.CZ75_AUTO || key.contains("cz_75")
                    || type == GunType.TEC_9 || key.contains("tec_9")
                    || type == GunType.DUAL_BERETTAS || key.contains("beretta")
                    || type == GunType.REVOLVER_R8 || key.contains("revolver")) {
                return 0.30F;
            }
        }
        return 0.28F;
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!isMouseOver(mouseX, mouseY)) {
            return false;
        }

        if (button == 0) {
            dragging = true;
            autoRotate = false;
            yawVelocity = 0.0F;
            lastDragX = (float) mouseX;
            return true;
        } else if (button == 1) {
            resetOrientation();
            return true;
        }
        return false;
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button) {
        if (dragging && button == 0) {
            float dx = (float) mouseX - lastDragX;
            targetYaw += dx * 1.6F;
            yawVelocity = dx * 120.0F;
            lastDragX = (float) mouseX;
            return true;
        }
        return false;
    }

    public boolean mouseReleased(int button) {
        if (button == 0 && dragging) {
            dragging = false;
            return true;
        }
        return false;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return false;
    }

    public boolean isMouseOver(double mouseX, double mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }
}

