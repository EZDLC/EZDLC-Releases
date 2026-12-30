package ezdlc.screens.hud;

import ezdlc.Initialization;
import ezdlc.client.draggables.AbstractHudElement;
import ezdlc.modules.impl.render.HUD;
import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.setting.Setting;
import ezdlc.modules.module.setting.implement.BooleanSetting;
import ezdlc.modules.module.setting.implement.GroupSetting;
import ezdlc.modules.module.setting.implement.MultiSelectSetting;
import ezdlc.modules.module.setting.implement.RangeSetting;
import ezdlc.modules.module.setting.implement.SelectSetting;
import ezdlc.modules.module.setting.implement.SliderSettings;
import ezdlc.screens.clickgui.ColorMath;
import ezdlc.screens.clickgui.EasingFunctions;
import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.screens.clickgui.newgui.ThemeManager;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.string.KeyHelper;
import net.minecraft.client.gui.DrawContext;
import org.joml.Matrix3x2fStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class HotKeys extends AbstractHudElement {

    private static final float MIN_WIDTH = 60.0f;
    private static final long CACHE_TTL_MS = 50L;
    private final List<KeyRow> rows = new ArrayList<>();
    private List<BoundEntry> cachedBound = List.of();
    private long lastBoundCollectTime = 0L;
    private boolean lastOnlyActive = false;
    private long lastFrameTime = 0L;
    private float animatedWidth = MIN_WIDTH;
    private float animatedHeight = HudStyle.HEADER_HEIGHT;
    private float containerFade = 0.0f;

    public HotKeys() {
        super("HotKeys", 10, 30, (int) MIN_WIDTH, (int) HudStyle.HEADER_HEIGHT, true);
        startAnimation();
    }

    @Override
    public boolean visible() {
        return true;
    }

    @Override
    public void tick() {
    }

    @Override
    public void drawDraggable(DrawContext context, int alphaInt) {
        if (alphaInt <= 0) return;
        float baseAlpha = alphaInt / 255.0f;
        long now = System.currentTimeMillis();

        float dt = lastFrameTime <= 0L ? 0.016f : Math.min(0.1f, (now - lastFrameTime) / 1000.0f);
        lastFrameTime = now;
        float k = (float) (1.0 - Math.pow(0.001, dt * 6.0f));

        boolean onlyActive = HUD.getInstance() != null && HUD.getInstance().bindsOnlyActive.isValue();
        List<BoundEntry> bound = collectBound(onlyActive);
        boolean isChat = isChat(mc.currentScreen);
        boolean placeholder = bound.isEmpty() && isChat;

        syncRows(bound, placeholder);

        float rate = dt / 0.18f;
        for (KeyRow r : rows) {
            if (r.fade < r.fadeTarget) {
                r.fade = Math.min(r.fadeTarget, r.fade + rate);
            } else if (r.fade > r.fadeTarget) {
                r.fade = Math.max(r.fadeTarget, r.fade - rate);
            }
        }

        float targetFade = (bound.isEmpty() && !isChat) ? 0.0f : 1.0f;
        containerFade += (targetFade - containerFade) * k;
        if (containerFade <= 0.01f && targetFade == 0.0f) {
            rows.removeIf(r -> r.fadeTarget == 0.0f && r.fade < 0.005f);
            return;
        }

        float alpha = baseAlpha * Math.min(1.0f, Math.max(0.0f, containerFade));
        float x = getX();
        float y = getY();

        float headerW = HudStyle.drawHeaderPill(context, x, y, "Hotkeys", ezdlc.screens.clickgui.GuiTextures.IC_HOTKEYS, alpha, HudStyle.ROW_BG_ALPHA);

        float maxRowW = headerW;
        float listHeight = 0.0f;

        for (KeyRow r : rows) {
            if (r.fade <= 0.005f && r.fadeTarget <= 0.0f) continue;
            float kw = Fonts.INTER_MEDIUM.getWidth(r.keyText, 6.0f);
            float nw = Fonts.INTER_REGULAR.getWidth(r.moduleName, 6.0f);
            float pillLeftW = 4.0f + kw + 4.0f;
            float pillRightW = 4.0f + nw + 4.0f;
            float rowW = pillLeftW + HudStyle.ROW_GAP + pillRightW;
            maxRowW = Math.max(maxRowW, rowW);
            listHeight += HudStyle.ROW_STEP * r.fade;
        }

        float targetW = Math.max(MIN_WIDTH, maxRowW);
        float targetH = HudStyle.HEADER_HEIGHT + (listHeight > 0.5f ? 2.0f + listHeight : 0.0f);

        animatedWidth += (targetW - animatedWidth) * k;
        animatedHeight += (targetH - animatedHeight) * k;

        setWidth((int) Math.ceil(animatedWidth));
        setHeight((int) Math.ceil(animatedHeight));

        if (listHeight > 0.5f) {
            float curY = y + 15.0f;
            Matrix3x2fStack matrices = context.getMatrices();
            int rowIndex = 0;

            for (KeyRow r : rows) {
                if (r.fade <= 0.005f && r.fadeTarget <= 0.0f) continue;
                float eased = (float) EasingFunctions.expoOut.ease(r.fade);
                if (eased <= 0.001f) continue;

                float kw = Fonts.INTER_MEDIUM.getWidth(r.keyText, 6.0f);
                float nw = Fonts.INTER_REGULAR.getWidth(r.moduleName, 6.0f);
                float pillLeftW = 4.0f + kw + 4.0f;
                float pillRightW = 4.0f + nw + 4.0f;
                float totalRowW = pillLeftW + HudStyle.ROW_GAP + pillRightW;

                float slideX = 5.0f * (1.0f - eased);
                float rowX = x - slideX;
                float rowY = curY;
                float rowAlpha = alpha * r.fade;

                matrices.pushMatrix();
                matrices.translate(rowX + totalRowW / 2.0f, rowY + HudStyle.ROW_HEIGHT / 2.0f);
                matrices.scale(eased, eased);
                matrices.translate(-(rowX + totalRowW / 2.0f), -(rowY + HudStyle.ROW_HEIGHT / 2.0f));

                HudStyle.drawPill(context, rowX, rowY, pillLeftW, HudStyle.ROW_HEIGHT, rowAlpha, HudStyle.PILL_RADIUS, HudStyle.HEADER_BG_ALPHA);
                float ratio = Math.min(1.0f, rowIndex * 0.15f);
                int accent = ThemeManager.get().accentAt(ratio);
                int keyColor = r.active ? ColorMath.withAlpha(accent, (int) (255 * rowAlpha))
                        : UiColorUtils.withAlpha(UiColorUtils.getTextMuted(), rowAlpha);
                Fonts.INTER_MEDIUM.draw(r.keyText, rowX + 4.0f, rowY + 2.5f, 6.0f, keyColor);

                float rightX = rowX + pillLeftW + HudStyle.ROW_GAP;
                HudStyle.drawPill(context, rightX, rowY, pillRightW, HudStyle.ROW_HEIGHT, rowAlpha, HudStyle.PILL_RADIUS, HudStyle.HEADER_BG_ALPHA);
                Fonts.INTER_REGULAR.draw(r.moduleName, rightX + 4.0f, rowY + 2.5f, 6.0f,
                        UiColorUtils.withAlpha(UiColorUtils.getText(), rowAlpha));

                matrices.popMatrix();

                rowIndex++;
                curY += HudStyle.ROW_STEP * r.fade;
            }
        }

        rows.removeIf(r -> r.fadeTarget == 0.0f && r.fade < 0.005f);
    }

    private record BoundEntry(String label, String keyText, boolean active) {}

    private List<BoundEntry> collectBound(boolean onlyActive) {
        long now = System.currentTimeMillis();
        if (now - lastBoundCollectTime < CACHE_TTL_MS && onlyActive == lastOnlyActive) {
            return cachedBound;
        }
        lastBoundCollectTime = now;
        lastOnlyActive = onlyActive;
        List<BoundEntry> list = new ArrayList<>();
        if (Initialization.getInstance() == null || Initialization.getInstance().getManager() == null) {
            return list;
        }
        boolean safeMode = ezdlc.modules.impl.misc.Settings.getInstance() != null
                && ezdlc.modules.impl.misc.Settings.getInstance().getSafeMod().isValue();
        for (ModuleStructure m : Initialization.getInstance().getManager().getModuleProvider().getModuleStructures()) {
            if (safeMode && !m.isWorkOnSafeMod()) {
                continue;
            }
            if (KeyHelper.hasBind(m.getKey(), m.getType()) && m.isBindVisible()) {
                if (!onlyActive || m.isState()) {
                    list.add(new BoundEntry(m.getName(), KeyHelper.getBindName(m.getKey(), m.getType()), m.isState()));
                }
            }
            collectSettingBinds(m.getName(), m.settings(), onlyActive, list);
        }
        list.sort(Comparator.comparing(BoundEntry::label));
        cachedBound = list;
        return list;
    }

    private void collectSettingBinds(String moduleName, List<Setting> settings, boolean onlyActive, List<BoundEntry> list) {
        if (settings == null) return;
        for (Setting s : settings) {
            if (s instanceof BooleanSetting bool && KeyHelper.hasBind(bool.getKey(), bool.getType()) && bool.isBindVisible()) {
                if (!onlyActive || bool.isValue()) {
                    list.add(new BoundEntry(bool.getName().replace('_', ' '),
                            KeyHelper.getBindName(bool.getKey(), bool.getType()), bool.isValue()));
                }
            } else if (s instanceof SliderSettings slider && KeyHelper.hasBind(slider.getKey(), slider.getType()) && slider.isBindVisible()) {
                if (!onlyActive || slider.isBindActive()) {
                    float val = slider.getBindValue();
                    String valStr = slider.isInteger() ? String.valueOf(Math.round(val)) : String.format(Locale.US, "%.2f", val);
                    list.add(new BoundEntry(slider.getName().replace('_', ' '), valStr, slider.isBindActive()));
                }
            } else if (s instanceof RangeSetting range && KeyHelper.hasBind(range.getKey(), range.getType()) && range.isBindVisible()) {
                if (!onlyActive || range.isBindActive()) {
                    String valStr = range.isInteger()
                            ? String.format(Locale.US, "%d-%d", Math.round(range.getBindMin()), Math.round(range.getBindMax()))
                            : String.format(Locale.US, "%.1f-%.1f", range.getBindMin(), range.getBindMax());
                    list.add(new BoundEntry(range.getName().replace('_', ' '), valStr, range.isBindActive()));
                }
            } else if (s instanceof SelectSetting select && KeyHelper.hasBind(select.getKey(), select.getType()) && select.isBindVisible()) {
                if (!onlyActive || select.isBindActive()) {
                    String val = select.getBindSelected() != null ? select.getBindSelected() : select.getSelected();
                    list.add(new BoundEntry(select.getName().replace('_', ' '), val, select.isBindActive()));
                }
            } else if (s instanceof MultiSelectSetting multi && KeyHelper.hasBind(multi.getKey(), multi.getType()) && multi.isBindVisible()) {
                if (!onlyActive || multi.isBindActive()) {
                    List<String> sel = multi.getBindSelected();
                    String val = sel.isEmpty() ? "None" : (sel.size() <= 2 ? String.join(", ", sel) : sel.size() + " sel");
                    list.add(new BoundEntry(multi.getName().replace('_', ' '), val, multi.isBindActive()));
                }
            } else if (s instanceof GroupSetting group) {
                collectSettingBinds(moduleName, group.getSubSettings(), onlyActive, list);
            }
        }
    }

    private void syncRows(List<BoundEntry> bound, boolean placeholder) {
        if (placeholder) {
            KeyRow r = findRow("ExampleModule");
            if (r == null) {
                rows.add(new KeyRow("ExampleModule", "E", true));
            } else {
                r.fadeTarget = 1.0f;
                r.keyText = "E";
                r.active = true;
            }
            for (KeyRow existing : rows) {
                if (!"ExampleModule".equals(existing.moduleName)) {
                    existing.fadeTarget = 0.0f;
                }
            }
            return;
        }

        for (KeyRow r : rows) {
            r.fadeTarget = 0.0f;
        }

        for (BoundEntry entry : bound) {
            KeyRow r = findRow(entry.label());
            if (r == null) {
                rows.add(new KeyRow(entry.label(), entry.keyText(), entry.active()));
            } else {
                r.fadeTarget = 1.0f;
                r.keyText = entry.keyText();
                r.active = entry.active();
            }
        }
    }

    private KeyRow findRow(String name) {
        for (KeyRow r : rows) {
            if (r.moduleName.equals(name)) return r;
        }
        return null;
    }

    private static final class KeyRow {
        final String moduleName;
        String keyText;
        boolean active;
        float fade = 0.0f;
        float fadeTarget = 1.0f;

        KeyRow(String moduleName, String keyText, boolean active) {
            this.moduleName = moduleName;
            this.keyText = keyText;
            this.active = active;
        }
    }
}
