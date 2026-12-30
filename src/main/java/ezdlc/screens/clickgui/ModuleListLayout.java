package ezdlc.screens.clickgui;

import ezdlc.modules.module.ModuleStructure;
import ezdlc.modules.module.category.ModuleSubcategory;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Fonts;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.List;

public final class ModuleListLayout {

    private final ModuleSubcategory subcategory;
    private final String title;
    private final List<ModuleListEntry> entries = new ArrayList<>();

    private float x;
    private float y;
    private float width;

    public ModuleListLayout(ModuleSubcategory subcategory) {
        this.subcategory = subcategory;
        this.title = subcategory != null ? subcategory.getReadableName() : null;
    }

    public ModuleListLayout(String title) {
        this.subcategory = null;
        this.title = title;
    }

    public ModuleSubcategory getSubcategory() {
        return subcategory;
    }

    public void addEntry(ModuleListEntry entry) {
        this.entries.add(entry);
    }

    public List<ModuleListEntry> getEntries() {
        return entries;
    }

    public String getTitle() {
        return title;
    }

    public boolean hasTitle() {
        return title != null && !title.isEmpty();
    }

    public float getHeaderHeight() {
        return hasTitle() ? 12.0F : 0.0F;
    }

    public float getHeight() {
        return getHeaderHeight() + entries.size() * ModuleListEntry.ROW_HEIGHT;
    }

    public void render(DrawContext context, float x, float y, float width, float mouseX, float mouseY,
                       float alpha, ModuleStructure selectedModule) {
        render(context, x, y, width, mouseX, mouseY, alpha, selectedModule, 0.0F, alpha, null, null);
    }

    public void render(DrawContext context, float x, float y, float width, float mouseX, float mouseY,
                       float alpha, ModuleStructure selectedModule,
                       float cardOffsetX, float cardAlpha,
                       float[] entryOffsetsX, float[] entryAlphas) {
        this.x = x;
        this.y = y;
        this.width = width;

        float headerH = getHeaderHeight();
        float cardX = x + cardOffsetX;
        float cardY = y + headerH;
        float cardH = entries.size() * ModuleListEntry.ROW_HEIGHT;

        if (hasTitle()) {
            int dotCol = ColorMath.withAlpha(UiColorUtils.getAccent(), cardAlpha);
            Render2D.rect(cardX + 3.0F, y + 4.5F, 2.5F, 2.5F, dotCol, 1.25F);
            int titleCol = ColorMath.withAlpha(UiColorUtils.getTextSoft(), cardAlpha);
            Fonts.INTER_SEMIBOLD.draw(title, cardX + 9.0F, y + 2.0F, 6.5F, titleCol);
        }

        GuiRenderUtils.drawCard(context, cardX, cardY, width, cardH, cardAlpha, CornerRadius.of(8.0F));

        int count = entries.size();
        int lastIdx = count - 1;

        for (int i = 0; i < count; i++) {
            float rowOffsetX = entryOffsetsX != null ? entryOffsetsX[i] : 0.0F;
            float rowAlpha = entryAlphas != null ? entryAlphas[i] : alpha;
            if (rowAlpha <= 0.001F) {
                continue;
            }
            float rowY = cardY + i * ModuleListEntry.ROW_HEIGHT;
            CornerRadius rowRadius = getRowRadius(i == 0, i == lastIdx);
            ModuleListEntry entry = entries.get(i);
            boolean isSelected = (selectedModule != null && entry.getModule() == selectedModule);
            entry.render(context, x + rowOffsetX, rowY, width, mouseX, mouseY, rowAlpha, rowRadius, isSelected);
        }

        for (int i = 1; i < count; i++) {
            float prevAlpha = entryAlphas != null ? entryAlphas[i - 1] : alpha;
            float currAlpha = entryAlphas != null ? entryAlphas[i] : alpha;
            float sepAlpha = Math.min(prevAlpha, currAlpha);
            if (sepAlpha <= 0.001F) {
                continue;
            }
            float prevOff = entryOffsetsX != null ? entryOffsetsX[i - 1] : 0.0F;
            float currOff = entryOffsetsX != null ? entryOffsetsX[i] : 0.0F;
            float sepX = x + (prevOff + currOff) * 0.5F;
            float sepY = cardY + i * ModuleListEntry.ROW_HEIGHT;
            int sepColor = ColorMath.withAlpha(UiColorUtils.getSeparator(), sepAlpha);
            Render2D.rect(sepX + 8.0F, sepY, width - 16.0F, 0.5F, sepColor);
        }
    }

    private CornerRadius getRowRadius(boolean isFirst, boolean isLast) {
        if (isFirst && isLast) {
            return CornerRadius.of(8.0F);
        } else if (isFirst) {
            return CornerRadius.of(8.0F, 8.0F, 0.0F, 0.0F);
        } else if (isLast) {
            return CornerRadius.of(0.0F, 0.0F, 8.0F, 8.0F);
        }
        return CornerRadius.zero();
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (ModuleListEntry entry : entries) {
            if (entry.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
        }
        return false;
    }
}
