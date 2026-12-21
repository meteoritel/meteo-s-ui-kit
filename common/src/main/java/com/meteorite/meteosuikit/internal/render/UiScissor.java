package com.meteorite.meteosuikit.internal.render;

import com.meteorite.meteosuikit.api.geometry.UiRect;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix4f;

/** 按当前 pose 换算裁剪边界。滚动方向严格截断，文字和行的边缘保留完整像素。 */
public enum UiScissor {
    VIEWPORT,
    VERTICAL_SCROLL,
    TEXT;

    /** 视口切换前提交批次，避免待绘制的 blit 使用下一层裁剪。 */
    public void enable(GuiGraphics graphics, UiRect clip) {
        graphics.flush();
        enable(graphics, clip.x(), clip.y(), clip.right(), clip.bottom());
    }

    /**
     * 原版即时提交的文本可直接使用坐标入口，省去额外的批次切换。
     */
    public void enable(GuiGraphics graphics, double left, double top, double right, double bottom) {
        Matrix4f matrix = graphics.pose().last().pose();
        double x1 = matrix.m00() * left + matrix.m10() * top + matrix.m30();
        double y1 = matrix.m01() * left + matrix.m11() * top + matrix.m31();
        double x2 = matrix.m00() * right + matrix.m10() * bottom + matrix.m30();
        double y2 = matrix.m01() * right + matrix.m11() * bottom + matrix.m31();
        double minX = Math.min(x1, x2);
        double minY = Math.min(y1, y2);
        double maxX = Math.max(x1, x2);
        double maxY = Math.max(y1, y2);
        boolean coverX = this != VIEWPORT && minX < maxX;
        boolean coverY = this == TEXT && minY < maxY;
        int x = (int) (coverX ? Math.floor(minX) : Math.ceil(minX));
        int y = (int) (coverY ? Math.floor(minY) : Math.ceil(minY));
        int rightPx = (int) (coverX ? Math.ceil(maxX) : Math.floor(maxX));
        int bottomPx = (int) (coverY ? Math.ceil(maxY) : Math.floor(maxY));
        graphics.enableScissor(x, y, Math.max(x, rightPx), Math.max(y, bottomPx));
    }

}
