package ezdlc.screens.clickgui.impl.settingsrender;

import ezdlc.modules.module.setting.implement.SeparatorSetting;
import ezdlc.util.interfaces.AbstractSettingComponent;
import ezdlc.util.render.Render2D;
import ezdlc.screens.clickgui.newgui.Theme;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.gui.DrawContext;

public class SeparatorComponent extends AbstractSettingComponent {

    private final SeparatorSetting separator;

    public SeparatorComponent(SeparatorSetting setting) {
        super(setting);
        this.separator = setting;
        position(x, y);
        size(width, 22f);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        float midY = y + height / 2f;
        String text = separator.getText();

        if (text != null && !text.isEmpty()) {
            float textW = Fonts.BOLD.getWidth(text, 7.2f);
            float textX = x + (width - textW) / 2f;
            float textY = midY - 4.2f;

            Render2D.rect(textX - 6f, textY - 1.5f, textW + 12f, 11f,
                    applyAlpha(separator.getBgColor()), 4f);

            Fonts.BOLD.draw(text, textX, textY, 7.2f,
                    applyAlpha(separator.getTextColor()));
        }

        float leftLineEnd = (text != null && !text.isEmpty())
                ? x + (width - Fonts.BOLD.getWidth(text, 7.2f)) / 2f - 7f
                : x + width;

        if (leftLineEnd > x) {
            Render2D.rect(x + 8f, midY - 0.4f, leftLineEnd - x - 8f, 0.8f,
                    applyAlpha(separator.getLineColor()));
        }

        float rightLineStart = (text != null && !text.isEmpty())
                ? x + (width + Fonts.BOLD.getWidth(text, 7.2f)) / 2f + 7f
                : x;

        if (rightLineStart < x + width) {
            Render2D.rect(rightLineStart, midY - 0.4f, x + width - rightLineStart - 8f, 0.8f,
                    applyAlpha(separator.getLineColor()));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return false;
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        return false;
    }
}