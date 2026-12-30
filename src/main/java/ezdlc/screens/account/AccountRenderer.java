package ezdlc.screens.account;

import ezdlc.screens.clickgui.UiColorUtils;
import ezdlc.util.ColorUtil;
import ezdlc.util.render.Render2D;
import ezdlc.util.render.font.Font;
import ezdlc.util.render.font.Fonts;
import ezdlc.util.render.shader.Scissor;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class AccountRenderer {

    private static final float BLUR_RADIUS = 15f;
    private static final float OUTLINE_THICKNESS = 1f;

    private long lastFrameNanos = 0L;
    private float frameDt = 0.016f;
    private long altOpenTimeMs = System.currentTimeMillis();

    private float fieldFocusAnim = 0f;
    private float fieldScrollX = 0f;
    private float addHoverAnim = 0f;
    private float addReadyAnim = 0f;
    private float randomHoverAnim = 0f;
    private float clearHoverAnim = 0f;

    private String lastActiveName = "";
    private float sessionSwitchAnim = 1f;

    private final Map<AccountEntry, CardAnimState> cardAnims = new HashMap<>();

    private static class CardAnimState {
        float hover = 0f;
        float pinHover = 0f;
        float delHover = 0f;
        float pinned = 0f;
        float active = 0f;
        float visualX = Float.NaN;
        float visualY = Float.NaN;
        long lastSeenMs = 0L;
    }

    public void onAltScreenOpened() {
        altOpenTimeMs = System.currentTimeMillis();
        for (CardAnimState s : cardAnims.values()) {
            s.visualX = Float.NaN;
            s.visualY = Float.NaN;
        }
    }

    private void updateDelta() {
        long now = System.nanoTime();
        if (lastFrameNanos == 0L) {
            frameDt = 0.016f;
        } else {
            frameDt = MathHelper.clamp((now - lastFrameNanos) / 1_000_000_000.0f, 0.001f, 0.05f);
        }
        lastFrameNanos = now;
    }

    private float approach(float current, float target, float speed) {
        float t = 1f - (float) Math.exp(-speed * frameDt);
        float next = current + (target - current) * t;
        return Math.abs(target - next) < 0.001f ? target : next;
    }

    public void renderLeftPanelTop(float x, float y, float width, float height, float contentAlpha,
                                   String nicknameText, boolean nicknameFieldFocused,
                                   float scaledMouseX, float scaledMouseY, long currentTime) {
        updateDelta();

        int bgAlpha = (int) (contentAlpha * 120);
        int headerAlpha = (int) (contentAlpha * 150);
        int outlineAlpha = (int) (contentAlpha * 100);
        int titleAlpha = (int) (contentAlpha * 255);
        int titleTextAlpha = (int) (contentAlpha * 155);

        int bgTopLeft = withAlpha(0x0d0f14, bgAlpha);
        int bgTopRight = withAlpha(0x101218, bgAlpha);
        int bgBottomLeft = withAlpha(0x08090c, bgAlpha);
        int bgBottomRight = withAlpha(0x0d0f14, bgAlpha);
        int headerTopLeft = withAlpha(0x14171f, headerAlpha);
        int headerTopRight = withAlpha(0x181b24, headerAlpha);
        int headerBottomLeft = withAlpha(0x10131a, headerAlpha);
        int headerBottomRight = withAlpha(0x14171f, headerAlpha);
        int outlineColor = withAlpha(0x252a36, outlineAlpha);

        int[] bgColors = {bgTopLeft, bgTopRight, bgBottomRight, bgBottomLeft};
        Render2D.gradientRect(x, y, width, height, bgColors, 6);
        int[] headerColors = {headerTopLeft, headerTopRight, headerBottomRight, headerBottomLeft};
        Render2D.gradientRect(x, y, width, 22, headerColors, 6, 6, 0, 0);
        Render2D.outline(x, y, width, height, OUTLINE_THICKNESS, outlineColor, 6);
        Fonts.BOLD.drawCentered("Account Panel", x + width / 2f - 15, y + 7, 8f, withAlpha(0xFFFFFF, titleAlpha));

        Fonts.REGULARNEW.draw("Nickname", x + 5, y + 28, 5.5f, withAlpha(0xFFFFFF, titleTextAlpha));

        float fieldX = x + 5;
        float fieldY = y + 38;
        float fieldHeight = 14;
        float addButtonSize = 14;
        float buttonGap = 3;
        float fieldWidth = width - 10 - addButtonSize - buttonGap;

        fieldFocusAnim = approach(fieldFocusAnim, nicknameFieldFocused ? 1f : 0f, 14f);
        renderNicknameField(fieldX, fieldY, fieldWidth, fieldHeight, contentAlpha, nicknameText, nicknameFieldFocused, currentTime);

        float addButtonX = fieldX + fieldWidth + buttonGap;
        boolean addButtonHovered = isMouseOver(scaledMouseX, scaledMouseY, addButtonX, fieldY, addButtonSize, addButtonSize);
        addHoverAnim = approach(addHoverAnim, addButtonHovered ? 1f : 0f, 14f);
        addReadyAnim = approach(addReadyAnim, !nicknameText.isEmpty() ? 1f : 0f, 12f);
        renderAddButton(addButtonX, fieldY, addButtonSize, contentAlpha, titleAlpha);

        float buttonWidth = width - 10;
        float buttonHeight = 16;

        float randomButtonX = x + 5;
        float randomButtonY = fieldY + fieldHeight + 6;
        boolean randomButtonHovered = isMouseOver(scaledMouseX, scaledMouseY, randomButtonX, randomButtonY, buttonWidth, buttonHeight);
        randomHoverAnim = approach(randomHoverAnim, randomButtonHovered ? 1f : 0f, 14f);
        renderRandomButton(randomButtonX, randomButtonY, buttonWidth, buttonHeight, contentAlpha, titleAlpha);

        float clearButtonX = x + 5;
        float clearButtonY = randomButtonY + buttonHeight + 5;
        boolean clearButtonHovered = isMouseOver(scaledMouseX, scaledMouseY, clearButtonX, clearButtonY, buttonWidth, buttonHeight);
        clearHoverAnim = approach(clearHoverAnim, clearButtonHovered ? 1f : 0f, 14f);
        renderClearAllButton(clearButtonX, clearButtonY, buttonWidth, buttonHeight, contentAlpha, titleAlpha);
    }

    private void renderNicknameField(float x, float y, float width, float height, float contentAlpha,
                                     String nicknameText, boolean focused, long currentTime) {
        int titleAlpha = (int) (contentAlpha * 255);
        int titleTextAlpha = (int) (contentAlpha * 155);
        int fieldBgAlpha = (int) (contentAlpha * MathHelper.lerp(fieldFocusAnim, 180f, 215f));
        int fieldOutlineAlpha = (int) (contentAlpha * MathHelper.lerp(fieldFocusAnim, 80f, 200f));

        int fieldBgTop = withAlpha(lerpColor(0x0a0c10, 0x0e121a, fieldFocusAnim), fieldBgAlpha);
        int fieldBgBottom = withAlpha(lerpColor(0x080a0e, 0x0b0e15, fieldFocusAnim), fieldBgAlpha);
        int[] fieldBgColors = {fieldBgTop, fieldBgTop, fieldBgBottom, fieldBgBottom};

        Render2D.gradientRect(x, y, width, height, fieldBgColors, 3);

        int accent = UiColorUtils.getAccent();
        int fieldOutlineColor = withAlpha(lerpColor(0x252a36, accent, fieldFocusAnim * 0.75f), fieldOutlineAlpha);
        Render2D.outline(x, y, width, height, 0.5f, fieldOutlineColor, 3);

        float padX = 4f;
        float usableWidth = width - padX * 2f;
        float textW = Fonts.TEST.getWidth(nicknameText, 5.5f);
        float targetScroll = focused ? Math.max(0f, textW - usableWidth + 2f) : 0f;
        fieldScrollX = approach(fieldScrollX, targetScroll, 18f);

        String displayText = nicknameText.isEmpty() && !focused ? "Enter nick..." : nicknameText;
        int textColor = nicknameText.isEmpty() && !focused ? withAlpha(0x606878, titleTextAlpha) : withAlpha(0xd8dde6, titleAlpha);

        Scissor.enable(x + 2f, y + 1f, width - 4f, height - 2f, Render2D.getFixedGuiScale());
        Fonts.TEST.draw(displayText, x + padX - fieldScrollX, y + 4.5f, 5.5f, textColor);

        if (fieldFocusAnim > 0.05f && focused) {
            float pulse = 0.45f + 0.55f * (float) (0.5 + 0.5 * Math.sin(currentTime / 180.0));
            float cursorX = x + padX - fieldScrollX + textW;
            int cursorAlpha = (int) (titleAlpha * fieldFocusAnim * pulse);
            Render2D.rect(cursorX, y + 3f, 0.7f, height - 6f, withAlpha(0xe6ecf5, cursorAlpha), 0.35f);
        }
        Scissor.disable();
    }

    private void renderAddButton(float x, float y, float size, float contentAlpha, int titleAlpha) {
        int accent = UiColorUtils.getAccent();
        int btnAlpha = (int) (contentAlpha * MathHelper.lerp(addHoverAnim, 140f, 200f));
        int baseTop = lerpColor(0x14171f, accent, addReadyAnim * 0.14f + addHoverAnim * 0.12f);
        int baseBot = lerpColor(0x10131a, accent, addReadyAnim * 0.08f + addHoverAnim * 0.08f);
        int[] btnColors = {withAlpha(baseTop, btnAlpha), withAlpha(baseTop, btnAlpha), withAlpha(baseBot, btnAlpha), withAlpha(baseBot, btnAlpha)};

        Render2D.gradientRect(x, y, size, size, btnColors, 3);
        int borderCol = lerpColor(0x252a36, accent, Math.max(addReadyAnim * 0.55f, addHoverAnim * 0.75f));
        int borderAlpha = (int) (contentAlpha * MathHelper.lerp(Math.max(addReadyAnim, addHoverAnim), 100f, 200f));
        Render2D.outline(x, y, size, size, 0.5f, withAlpha(borderCol, borderAlpha), 3);

        float plusCenterX = x + size / 2f;
        float plusCenterY = y + size / 2f;
        float plusSize = 5f * (1f + 0.14f * addHoverAnim);
        float plusThickness = 1.2f;
        int plusColor = withAlpha(lerpColor(0xc8d0dc, 0xFFFFFF, Math.max(addHoverAnim, addReadyAnim)), titleAlpha);

        Render2D.rect(plusCenterX - plusSize / 2f, plusCenterY - plusThickness / 2f, plusSize, plusThickness, plusColor, 0.5f);
        Render2D.rect(plusCenterX - plusThickness / 2f, plusCenterY - plusSize / 2f, plusThickness, plusSize, plusColor, 0.5f);
    }

    private void renderRandomButton(float x, float y, float width, float height, float contentAlpha, int titleAlpha) {
        int btnAlpha = (int) (contentAlpha * MathHelper.lerp(randomHoverAnim, 140f, 210f));
        int cTopL = withAlpha(lerpColor(0x14171f, 0x1b212c, randomHoverAnim), btnAlpha);
        int cTopR = withAlpha(lerpColor(0x181b24, 0x202735, randomHoverAnim), btnAlpha);
        int cBotL = withAlpha(lerpColor(0x10131a, 0x151a23, randomHoverAnim), btnAlpha);
        int cBotR = withAlpha(lerpColor(0x14171f, 0x1b212c, randomHoverAnim), btnAlpha);
        int[] btnColors = {cTopL, cTopR, cBotR, cBotL};

        Render2D.gradientRect(x, y, width, height, btnColors, 3);

        int outlineColor = withAlpha(lerpColor(0x252a36, 0x455670, randomHoverAnim), (int) (contentAlpha * MathHelper.lerp(randomHoverAnim, 100f, 170f)));
        Render2D.outline(x, y, width, height, 0.5f, outlineColor, 3);

        int textColor = withAlpha(lerpColor(0xd0d8e4, 0xFFFFFF, randomHoverAnim), titleAlpha);
        Fonts.DEFAULT.draw("Random", x + 6f + randomHoverAnim * 1.2f, y + 5f, 5.5f, textColor);
        Fonts.ICONS.draw("R", x + width - 15f, y + 3.5f - randomHoverAnim * 0.4f, 10f, textColor, randomHoverAnim * 18f);
    }

    private void renderClearAllButton(float x, float y, float width, float height, float contentAlpha, int titleAlpha) {
        int btnAlpha = (int) (contentAlpha * MathHelper.lerp(clearHoverAnim, 140f, 210f));
        int cTopL = withAlpha(lerpColor(0x1a1416, 0x2e1b1e, clearHoverAnim), btnAlpha);
        int cTopR = withAlpha(lerpColor(0x1e1618, 0x331f22, clearHoverAnim), btnAlpha);
        int cBotL = withAlpha(lerpColor(0x161012, 0x271518, clearHoverAnim), btnAlpha);
        int cBotR = withAlpha(lerpColor(0x1a1416, 0x2e1b1e, clearHoverAnim), btnAlpha);
        int[] btnColors = {cTopL, cTopR, cBotR, cBotL};

        Render2D.gradientRect(x, y, width, height, btnColors, 3);

        int outlineColor = withAlpha(lerpColor(0x352a2a, 0x704248, clearHoverAnim), (int) (contentAlpha * MathHelper.lerp(clearHoverAnim, 100f, 175f)));
        Render2D.outline(x, y, width, height, 0.5f, outlineColor, 3);

        int textColor = withAlpha(lerpColor(0xd0a0a0, 0xff8888, clearHoverAnim), titleAlpha);
        Fonts.DEFAULT.draw("Clear All", x + 6f + clearHoverAnim * 1.2f, y + 5f, 5.5f, textColor);
        Fonts.GUI_ICONS.draw("O", x + width - 13f, y + 2.5f - clearHoverAnim * 0.4f, 11f, textColor, -clearHoverAnim * 10f);
    }

    public void renderLeftPanelBottom(float x, float y, float width, float height, float contentAlpha,
                                      String activeAccountName, String activeAccountDate, Identifier activeAccountSkin) {
        String safeName = activeAccountName != null ? activeAccountName : "";
        String safeDate = activeAccountDate != null ? activeAccountDate : "";

        if (!safeName.equals(lastActiveName)) {
            lastActiveName = safeName;
            sessionSwitchAnim = 0f;
        }
        sessionSwitchAnim = approach(sessionSwitchAnim, 1f, 11f);
        float switchEase = easeOutCubic(sessionSwitchAnim);

        int bgAlpha = (int) (contentAlpha * 120);
        int headerAlpha = (int) (contentAlpha * 150);
        int outlineAlpha = (int) (contentAlpha * 100);
        int blurAlpha = (int) (contentAlpha * 80);
        int titleAlpha = (int) (contentAlpha * 255);
        int titleTextAlpha = (int) (contentAlpha * 155);

        int bgTopLeft = withAlpha(0x0d0f14, bgAlpha);
        int bgTopRight = withAlpha(0x101218, bgAlpha);
        int bgBottomLeft = withAlpha(0x08090c, bgAlpha);
        int bgBottomRight = withAlpha(0x0d0f14, bgAlpha);
        int headerTopLeft = withAlpha(0x14171f, headerAlpha);
        int headerTopRight = withAlpha(0x181b24, headerAlpha);
        int headerBottomLeft = withAlpha(0x10131a, headerAlpha);
        int headerBottomRight = withAlpha(0x14171f, headerAlpha);
        int outlineColor = withAlpha(0x252a36, outlineAlpha);
        int blurTint = withAlpha(0x060810, blurAlpha);

        Render2D.blur(x, y, width, height, BLUR_RADIUS, 6, blurTint);
        int[] bgColors = {bgTopLeft, bgTopRight, bgBottomRight, bgBottomLeft};
        Render2D.gradientRect(x, y, width, height, bgColors, 6);
        int[] headerColors = {headerTopLeft, headerTopRight, headerBottomRight, headerBottomLeft};
        Render2D.gradientRect(x, y, width, 22, headerColors, 6, 6, 0, 0);
        Render2D.outline(x, y, width, height, OUTLINE_THICKNESS, outlineColor, 6);
        Fonts.BOLD.drawCentered("Active Session", x + width / 2f - 15, y + 6, 8f, withAlpha(0xFFFFFF, titleAlpha));

        if (!safeName.isEmpty()) {
            float dotPulse = 0.65f + 0.35f * (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 420.0));
            Render2D.rect(x + width - 11f, y + 9.5f, 3.5f, 3.5f, withAlpha(0x4ADE80, (int) (titleAlpha * dotPulse)), 1.75f);

            float slideOffset = (1f - switchEase) * 4f;
            float itemAlpha = contentAlpha * switchEase;
            int itemTextAlpha = (int) (itemAlpha * 255);

            float faceX = x + 7f;
            float faceY = y + 28f + slideOffset;
            float faceSize = 24f;

            Identifier skinTexture = SkinManager.getSkin(safeName);
            drawPlayerFace(skinTexture, faceX, faceY, faceSize, withAlpha(0xFFFFFF, itemTextAlpha));

            float textX = faceX + faceSize + 6f;
            float maxTextWidth = Math.max(20f, width - (textX - x) - 6f);
            float nameY = faceY + 4f;
            float dateY = nameY + 10f;

            String fittedName = truncateText(Fonts.TEST, safeName, 6f, maxTextWidth);
            String fittedDate = truncateText(Fonts.TEST, safeDate, 4.5f, maxTextWidth);

            Scissor.enable(textX - 1f, y + 23f, maxTextWidth + 2f, height - 25f, Render2D.getFixedGuiScale());
            Fonts.TEST.draw(fittedName, textX, nameY, 6f, withAlpha(0xFFFFFF, itemTextAlpha));
            Fonts.TEST.draw(fittedDate, textX, dateY, 4.5f, withAlpha(0x808890, itemTextAlpha));
            Scissor.disable();
        } else {
            Fonts.REGULARNEW.drawCentered("No account selected", x + width / 2f, y + 36, 5f, withAlpha(0x606878, titleTextAlpha));
        }
    }

    public void renderRightPanel(float x, float y, float width, float height, float contentAlpha,
                                 List<AccountEntry> accounts, float scrollOffset,
                                 float scaledMouseX, float scaledMouseY, float scale, float guiScale,
                                 String activeAccountName) {

        int bgAlpha = (int) (contentAlpha * 120);
        int headerAlpha = (int) (contentAlpha * 150);
        int outlineAlpha = (int) (contentAlpha * 100);
        int blurAlpha = (int) (contentAlpha * 80);
        int titleAlpha = (int) (contentAlpha * 255);
        int titleTextAlpha = (int) (contentAlpha * 155);

        int bgTopLeft = withAlpha(0x0d0f14, bgAlpha);
        int bgTopRight = withAlpha(0x101218, bgAlpha);
        int bgBottomLeft = withAlpha(0x08090c, bgAlpha);
        int bgBottomRight = withAlpha(0x0d0f14, bgAlpha);
        int headerTopLeft = withAlpha(0x14171f, headerAlpha);
        int headerTopRight = withAlpha(0x181b24, headerAlpha);
        int headerBottomLeft = withAlpha(0x10131a, headerAlpha);
        int headerBottomRight = withAlpha(0x14171f, headerAlpha);
        int outlineColor = withAlpha(0x252a36, outlineAlpha);
        int blurTint = withAlpha(0x060810, blurAlpha);

        Render2D.blur(x, y, width, height, BLUR_RADIUS, 6, blurTint);
        int[] bgColors = {bgTopLeft, bgTopRight, bgBottomRight, bgBottomLeft};
        Render2D.gradientRect(x, y, width, height, bgColors, 6);
        int[] headerColors = {headerTopLeft, headerTopRight, headerBottomRight, headerBottomLeft};
        Render2D.gradientRect(x, y, width, 22, headerColors, 6, 6, 0, 0);
        Render2D.outline(x, y, width, height, OUTLINE_THICKNESS, outlineColor, 6);
        Fonts.BOLD.draw("Accounts List", x + 8, y + 7, 8f, withAlpha(0xFFFFFF, titleAlpha));
        Render2D.blur(x, y, width, height, 0f, 0, ColorUtil.rgba(0, 0, 0, 1));

        float accountListX = x + 5;
        float accountListY = y + 28;
        float accountListWidth = width - 10;
        float accountListHeight = height - 31;

        float cardWidth = (accountListWidth - 5) / 2f;
        float cardHeight = 40;
        float cardGap = 5;

        long nowMs = System.currentTimeMillis();
        float scissorScale = guiScale / scale;
        Scissor.enable((accountListX - 1f) * scale, (accountListY - 3f) * scale, (accountListWidth + 2f) * scale, (accountListHeight + 4f) * scale, scissorScale);

        for (int i = 0; i < accounts.size(); i++) {
            AccountEntry account = accounts.get(i);

            int col = i % 2;
            int row = i / 2;

            float targetX = accountListX + col * (cardWidth + cardGap);
            float targetY = accountListY + row * (cardHeight + cardGap) - scrollOffset;

            CardAnimState anim = cardAnims.computeIfAbsent(account, k -> new CardAnimState());
            anim.lastSeenMs = nowMs;
            if (Float.isNaN(anim.visualX) || Float.isNaN(anim.visualY)) {
                anim.visualX = targetX;
                anim.visualY = targetY;
            } else {
                anim.visualX = approach(anim.visualX, targetX, 16f);
                anim.visualY = approach(anim.visualY, targetY, 16f);
            }

            if (anim.visualY + cardHeight < accountListY - 12 || anim.visualY > accountListY + accountListHeight + 12) {
                continue;
            }

            renderAccountCard(anim.visualX, anim.visualY, cardWidth, cardHeight, account, i, anim,
                    contentAlpha, scaledMouseX, scaledMouseY, accountListY, accountListHeight, activeAccountName);
        }

        Scissor.disable();

        Iterator<Map.Entry<AccountEntry, CardAnimState>> it = cardAnims.entrySet().iterator();
        while (it.hasNext()) {
            if (nowMs - it.next().getValue().lastSeenMs > 5000L) {
                it.remove();
            }
        }

        if (accounts.isEmpty()) {
            Fonts.REGULARNEW.drawCentered("No accounts added", x + width / 2f, y + height / 2f + 2, 6f, withAlpha(0x606878, titleTextAlpha));
        }
    }

    private void renderAccountCard(float x, float y, float width, float height, AccountEntry account, int index,
                                   CardAnimState anim, float contentAlpha, float mouseX, float mouseY,
                                   float listY, float listHeight, String activeAccountName) {

        long staggerStart = Math.max(account.getCreationTime(), altOpenTimeMs + Math.min(index, 12) * 30L);
        float entrance = getAnimationProgress(staggerStart, 280);
        float entranceOffset = (1f - entrance) * 8f;

        boolean isActive = activeAccountName != null && !account.isLoading() && account.getName().equals(activeAccountName);

        float rawY = y + entranceOffset;
        boolean inList = mouseY >= listY && mouseY <= listY + listHeight;
        boolean cardHovered = inList && isMouseOver(mouseX, mouseY, x, rawY, width, height);

        float buttonSize = 12f;
        float buttonYPosBase = rawY + height - buttonSize - 5f;
        float pinButtonX = x + width - buttonSize * 2 - 8f;
        float deleteButtonX = x + width - buttonSize - 5f;

        boolean pinHovered = !account.isLoading() && inList && isMouseOver(mouseX, mouseY, pinButtonX, buttonYPosBase, buttonSize, buttonSize);
        boolean deleteHovered = !account.isLoading() && inList && isMouseOver(mouseX, mouseY, deleteButtonX, buttonYPosBase, buttonSize, buttonSize);

        anim.hover = approach(anim.hover, (cardHovered && !pinHovered && !deleteHovered) ? 1f : (cardHovered ? 0.65f : 0f), 14f);
        anim.pinHover = approach(anim.pinHover, pinHovered ? 1f : 0f, 15f);
        anim.delHover = approach(anim.delHover, deleteHovered ? 1f : 0f, 15f);
        anim.pinned = approach(anim.pinned, account.isPinned() ? 1f : 0f, 12f);
        anim.active = approach(anim.active, isActive ? 1f : 0f, 11f);

        float animAlpha = contentAlpha * entrance;
        int titleAlpha = (int) (animAlpha * 255);
        float animY = rawY - anim.hover * 1.1f;

        int accent = UiColorUtils.getAccent();
        int baseBgTop = lerpColor(0x12151c, 0x1a202c, anim.hover);
        baseBgTop = lerpColor(baseBgTop, accent, anim.active * 0.10f);
        int baseBgBot = lerpColor(0x0e1016, 0x141923, anim.hover);
        baseBgBot = lerpColor(baseBgBot, accent, anim.active * 0.06f);
        int cardAlpha = (int) (animAlpha * MathHelper.lerp(Math.max(anim.hover, anim.active * 0.7f), 120f, 165f));
        int[] cardColors = {withAlpha(baseBgTop, cardAlpha), withAlpha(baseBgTop, cardAlpha), withAlpha(baseBgBot, cardAlpha), withAlpha(baseBgBot, cardAlpha)};

        Render2D.gradientRect(x, animY, width, height, cardColors, 4);
        Render2D.blur(x, animY, 1, 1, 0f, 0, ColorUtil.rgba(0, 0, 0, 0));

        int borderCol = lerpColor(0x252a36, 0x455670, anim.hover);
        borderCol = lerpColor(borderCol, accent, anim.active * 0.85f);
        int borderAlpha = (int) (animAlpha * MathHelper.lerp(Math.max(anim.hover, anim.active), 80f, 185f));
        Render2D.outline(x, animY, width, height, 0.5f, withAlpha(borderCol, borderAlpha), 4);

        float faceX = x + 7f;
        float faceY = animY + 7f;
        float faceSize = 25f;

        if (account.isLoading()) {
            renderLoadingSpinner(faceX, faceY, faceSize, titleAlpha);
        } else {
            Identifier skinTexture = SkinManager.getSkin(account.getName());
            float faceZoom = anim.hover * 0.6f;
            drawPlayerFace(skinTexture, faceX - faceZoom * 0.5f, faceY - faceZoom * 0.5f, faceSize + faceZoom, withAlpha(0xFFFFFF, titleAlpha));
        }

        float textX = faceX + faceSize + 5f;
        float nameY = faceY + 2f;
        float dateY = nameY + 9f;

        String displayName = account.isLoading() ? "Loading..." : account.getName();
        float maxNameWidth = Math.max(24f, width - (textX - x) - 7f);
        String fittedName = truncateText(Fonts.TEST, displayName, 7f, maxNameWidth);

        float maxDateWidth = Math.max(24f, width - (textX - x) - buttonSize * 2 - 14f);
        String fittedDate = truncateText(Fonts.TEST, account.getDate(), 6f, maxDateWidth);

        int nameColor = lerpColor(0xF0F4F8, 0xFFFFFF, Math.max(anim.hover, anim.active));
        Fonts.TEST.draw(fittedName, textX, nameY, 7f, withAlpha(nameColor, titleAlpha));
        Fonts.TEST.draw(fittedDate, textX, dateY, 6f, withAlpha(0x707888, titleAlpha));

        if (account.isLoading()) {
            return;
        }

        float buttonYPos = animY + height - buttonSize - 5f;

        int pinBtnAlpha = (int) (animAlpha * MathHelper.lerp(Math.max(anim.pinHover, anim.pinned), 160f, 225f));
        int pinBgColor = lerpColor(lerpColor(0x1a1d24, 0x242934, anim.pinHover), 0x4a3a10, anim.pinned);
        int pinBorderCol = lerpColor(lerpColor(0x353a46, 0x566178, anim.pinHover), 0xd4a017, anim.pinned);
        int pinBorderAlpha = (int) (animAlpha * MathHelper.lerp(Math.max(anim.pinHover, anim.pinned), 100f, 195f));
        int[] pinBtnColors = {withAlpha(pinBgColor, pinBtnAlpha), withAlpha(pinBgColor, pinBtnAlpha), withAlpha(pinBgColor, pinBtnAlpha), withAlpha(pinBgColor, pinBtnAlpha)};

        Render2D.gradientRect(pinButtonX, buttonYPos, buttonSize, buttonSize, pinBtnColors, 3);
        Render2D.outline(pinButtonX, buttonYPos, buttonSize, buttonSize, 0.5f, withAlpha(pinBorderCol, pinBorderAlpha), 3);

        int pinIconCol = lerpColor(lerpColor(0xc0c8d4, 0xFFFFFF, anim.pinHover), 0xffd700, anim.pinned);
        Fonts.MAINMENUSCREEN.draw("c", pinButtonX + (buttonSize - Fonts.MAINMENUSCREEN.getWidth("c", 9f)) / 2f, buttonYPos + 1.5f, 9f, withAlpha(pinIconCol, titleAlpha), anim.pinHover * 12f - anim.pinned * 12f);

        int delBtnAlpha = (int) (animAlpha * MathHelper.lerp(anim.delHover, 140f, 210f));
        int delBgColor = lerpColor(0x1a1d24, 0x5a2a2a, anim.delHover);
        int delBorderCol = lerpColor(0x353a46, 0x994545, anim.delHover);
        int[] delBtnColors = {withAlpha(delBgColor, delBtnAlpha), withAlpha(delBgColor, delBtnAlpha), withAlpha(delBgColor, delBtnAlpha), withAlpha(delBgColor, delBtnAlpha)};

        Render2D.gradientRect(deleteButtonX, buttonYPos, buttonSize, buttonSize, delBtnColors, 3);
        Render2D.outline(deleteButtonX, buttonYPos, buttonSize, buttonSize, 0.5f, withAlpha(delBorderCol, (int) (animAlpha * MathHelper.lerp(anim.delHover, 100f, 185f))), 3);

        int delIconCol = lerpColor(0xc0c8d4, 0xff8080, anim.delHover);
        Fonts.GUI_ICONS.draw("O", deleteButtonX + (buttonSize - Fonts.GUI_ICONS.getWidth("O", 11f)) / 2f, buttonYPos + 0.5f, 11f, withAlpha(delIconCol, titleAlpha), anim.delHover * 10f);
    }

    private String truncateText(Font font, String text, float size, float maxWidth) {
        if (text == null || text.isEmpty()) return "";
        if (font.getWidth(text, size) <= maxWidth) return text;
        String ellipsis = "...";
        if (font.getWidth(ellipsis, size) >= maxWidth) return "";
        int end = text.length();
        while (end > 1 && font.getWidth(text.substring(0, end) + ellipsis, size) > maxWidth) {
            end--;
        }
        return text.substring(0, end) + ellipsis;
    }

    private void renderLoadingSpinner(float x, float y, float size, int alpha) {
        float centerX = x + size / 2f;
        float centerY = y + size / 2f;
        float radius = size / 2f - 4;
        int step = (int) ((System.currentTimeMillis() / 80) % 8);

        for (int i = 0; i < 8; i++) {
            double angle = Math.toRadians(i * 45);
            float dotSize = i == step ? 3f : 2f;
            int dotAlpha = alpha * ((i + 1) * 32) / 255;
            float dotX = centerX + (float) Math.cos(angle) * radius - dotSize / 2f;
            float dotY = centerY + (float) Math.sin(angle) * radius - dotSize / 2f;

            Render2D.rect(dotX, dotY, dotSize, dotSize, withAlpha(0xFFFFFF, dotAlpha), dotSize / 2f);
        }
    }

    private float getAnimationProgress(long creationTime, long duration) {
        long elapsed = System.currentTimeMillis() - creationTime;
        if (elapsed <= 0L) return 0f;
        float progress = Math.min(1f, (float) elapsed / duration);
        return easeOutCubic(progress);
    }

    private float easeOutCubic(float x) {
        return 1f - (float) Math.pow(1f - x, 3);
    }

    public void drawPlayerFace(Identifier skin, float x, float y, float size, int color) {
        float u0 = 8f / 64f;
        float v0 = 8f / 64f;
        float u1 = 16f / 64f;
        float v1 = 16f / 64f;

        Render2D.texture(skin, x, y, size, size, u0, v0, u1, v1, color, 0, 3f);

        float hatScale = 1.12f;
        float hatSize = size * hatScale;
        float hatOffset = (hatSize - size) / 2f;

        float hatU0 = 40f / 64f;
        float hatV0 = 8f / 64f;
        float hatU1 = 48f / 64f;
        float hatV1 = 16f / 64f;

        Render2D.texture(skin, x - hatOffset, y - hatOffset, hatSize, hatSize, hatU0, hatV0, hatU1, hatV1, color, 0f, 3f);
    }

    public boolean isMouseOver(float mouseX, float mouseY, float x, float y, float width, float height) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }

    private int lerpColor(int a, int b, float t) {
        t = MathHelper.clamp(t, 0f, 1f);
        int ar = (a >>> 16) & 0xFF, ag = (a >>> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >>> 16) & 0xFF, bg = (b >>> 8) & 0xFF, bb = b & 0xFF;
        int r = Math.round(ar + (br - ar) * t);
        int g = Math.round(ag + (bg - ag) * t);
        int bl = Math.round(ab + (bb - ab) * t);
        return (r << 16) | (g << 8) | bl;
    }

    public int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (MathHelper.clamp(alpha, 0, 255) << 24);
    }
}
