package com.meteorite.meteosuikit.api.control;

import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.meteosuikit.api.render.UiRenderLayers;
import java.util.function.BiFunction;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 使用宿主的字体、颜色与格式居中绘制页码。 */
public final class UiPageIndicator {
    private UiPageIndicator() { }

    /** 以「当前页 / 总页数」格式绘制页码。 */
    public static void render(GuiGraphics graphics, UiRect bounds, Font font, int color, UiPaginationState pagination) {
        render(graphics, bounds, font, color, pagination, (page, total) -> Component.literal(page + " / " + total));
    }

    /** 格式器接收从一开始的当前页码与总页数，超出矩形的文字会被裁剪。 */
    public static void render(GuiGraphics graphics, UiRect bounds, Font font, int color, UiPaginationState pagination,
                              BiFunction<Integer, Integer, Component> formatter) {
        if (bounds.width() == 0 || bounds.height() == 0) return;
        int page = pagination.getPage() + 1;
        int total = pagination.pageCount();
        Component label = formatter.apply(Math.min(page, total), total);
        int width = font.width(label);
        int x = bounds.x() + (bounds.width() - width) / 2;
        int y = bounds.y() + (bounds.height() - font.lineHeight) / 2;
        boolean clip = width > bounds.width() || font.lineHeight > bounds.height();
        if (clip) UiRenderLayers.enableScissor(graphics, bounds);
        try {
            graphics.drawString(font, label, x, y, color, false);
        } finally {
            if (clip) UiRenderLayers.disableScissor(graphics);
        }
    }
}
