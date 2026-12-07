package com.meteorite.meteosuikit.api.render;

import com.meteorite.meteosuikit.api.geometry.UiRect;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 通用像素图形与数量徽标。纯色参数使用 ARGB。 */
public final class UiPixelShapes {
    private UiPixelShapes() { }

    /** 绘制一像素描边并留空四个角；任一边短于三像素时填满矩形。 */
    public static void drawRoundedOutline(GuiGraphics graphics, UiRect rect, int color) {
        if (rect.width() == 0 || rect.height() == 0) return;
        int left = rect.x();
        int top = rect.y();
        int right = rect.right();
        int bottom = rect.bottom();
        if (rect.width() < 3 || rect.height() < 3) {
            graphics.fill(left, top, right, bottom, color);
            return;
        }
        graphics.fill(left + 1, top, right - 1, top + 1, color);
        graphics.fill(left + 1, bottom - 1, right - 1, bottom, color);
        graphics.fill(left, top + 1, left + 1, bottom - 1, color);
        graphics.fill(right - 1, top + 1, right, bottom - 1, color);
    }

    /** 填充四角各切去一像素的标签底；任一边短于三像素时填满矩形。 */
    public static void drawTagChip(GuiGraphics graphics, UiRect rect, int color) {
        if (rect.width() == 0 || rect.height() == 0) return;
        int left = rect.x();
        int top = rect.y();
        int right = rect.right();
        int bottom = rect.bottom();
        if (rect.width() < 3 || rect.height() < 3) {
            graphics.fill(left, top, right, bottom, color);
            return;
        }
        graphics.fill(left + 1, top, right - 1, top + 1, color);
        graphics.fill(left + 1, bottom - 1, right - 1, bottom, color);
        graphics.fill(left, top + 1, right, bottom - 1, color);
    }

    /** 绘制四角各切去一像素的标签底与一像素描边。 */
    public static void drawTagChip(GuiGraphics graphics, UiRect rect, int fillColor, int borderColor) {
        drawTagChip(graphics, rect, fillColor);
        drawRoundedOutline(graphics, rect, borderColor);
    }

    /** 在矩形内侧左边缘绘制指定宽度的强调条。 */
    public static void drawAccentStripe(GuiGraphics graphics, UiRect rect, int width, int color) {
        int stripeWidth = Math.min(width, rect.width());
        if (stripeWidth <= 0 || rect.height() == 0) return;
        graphics.fill(rect.x(), rect.y(), rect.x() + stripeWidth, rect.bottom(), color);
    }

    /** 在纯色切角底上居中绘制数量文本；调用方按字体和文本提供足够的绘制空间。 */
    public static void drawCountBadge(GuiGraphics graphics, Font font, UiRect rect, Component text,
                                      int textColor, int backgroundColor) {
        if (rect.width() == 0 || rect.height() == 0) return;
        drawTagChip(graphics, rect, backgroundColor);
        drawBadgeText(graphics, font, rect, text, textColor);
    }

    /** 在调用方提供的九宫格底上居中绘制数量文本；绘制空间由调用方提供。 */
    public static void drawCountBadge(GuiGraphics graphics, Font font, UiRect rect, Component text,
                                      int textColor, UiNineSlice background) {
        if (rect.width() == 0 || rect.height() == 0) return;
        background.renderBlended(graphics, rect);
        drawBadgeText(graphics, font, rect, text, textColor);
    }

    private static void drawBadgeText(GuiGraphics graphics, Font font, UiRect rect, Component text, int color) {
        UiFlatText.drawCentered(graphics, font, text, rect.x() + rect.width() / 2,
                rect.y() + (rect.height() - font.lineHeight) / 2, color);
    }
}
