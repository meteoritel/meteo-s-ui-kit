package com.meteorite.meteosuikit.api.render;

import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.meteosuikit.api.input.UiInputScope;
import com.meteorite.meteosuikit.api.input.UiPointer;
import com.meteorite.meteosuikit.api.input.UiPointerHit;
import com.meteorite.meteosuikit.api.style.UiStyleSource;
import com.meteorite.meteosuikit.api.style.UiSurfaceStyle;
import com.meteorite.meteosuikit.api.style.UiTooltipSkin;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix4f;

import java.util.function.Supplier;

/** 将普通或富提示呈现在原版 GUI 空间；调用方应先退出内容裁剪。 */
public final class UiTooltipPresenter {
    private UiTooltipPresenter() { }

    /** 解析当前作用域的指针命中，只在允许悬停提示时使用指定皮肤绘制。 */
    public static void renderActive(GuiGraphics graphics, Font font, UiInputScope scope,
                                    double pointerX, double pointerY, UiTooltipSkin skin) {
        renderActive(graphics, font, scope, pointerX, pointerY, () -> skin);
    }

    /** 使用主题提供的完整提示皮肤绘制当前作用域的提示。 */
    public static void renderActive(GuiGraphics graphics, Font font, UiInputScope scope,
                                    double pointerX, double pointerY, UiStyleSource style) {
        renderActive(graphics, font, scope, pointerX, pointerY, style::tooltipSkin);
    }

    /** 使用原版提示外框和指定配色绘制当前作用域的提示。 */
    public static void renderActive(GuiGraphics graphics, Font font, UiInputScope scope,
                                    double pointerX, double pointerY, UiSurfaceStyle style) {
        renderActive(graphics, font, scope, pointerX, pointerY, () -> UiTooltipSkin.minecraft(style));
    }

    private static void renderActive(GuiGraphics graphics, Font font, UiInputScope scope,
                                     double pointerX, double pointerY, Supplier<UiTooltipSkin> skin) {
        UiPointer pointer = scope.pointer(pointerX, pointerY);
        if (!pointer.allowsTooltip()) return;
        renderResolved(graphics, font, pointer.resolve(scope.content()), skin.get());
    }

    /** 复用同帧同层已解析的指针。绘制期间布局、焦点或捕获改变时应使用 renderActive。 */
    public static void renderResolved(GuiGraphics graphics, Font font, UiPointer pointer, UiStyleSource style) {
        renderResolved(graphics, font, pointer, style.tooltipSkin());
    }

    /** 仅呈现已解析且允许提示的命中，保留小数坐标直至换算到原版 GUI 空间。 */
    public static void renderResolved(GuiGraphics graphics, Font font, UiPointer pointer, UiTooltipSkin skin) {
        if (pointer.allowsTooltip() && pointer.hit() != null) {
            renderAt(graphics, font, pointer.hit(), skin, pointer.x(), pointer.y());
        }
    }

    /** 使用原版提示外框和指定配色；指针位于当前轴对齐二维 pose 内。 */
    public static void render(GuiGraphics graphics, Font font, UiPointerHit hit,
                              UiSurfaceStyle style, int pointerX, int pointerY) {
        render(graphics, font, hit, UiTooltipSkin.minecraft(style), pointerX, pointerY);
    }

    /**
     * 普通提示由 panel 应用默认提示层；富提示保持作用域基线，供原版 tooltip 或 panel 自行加层。
     * GUI 坐标换算只撤销二维平移和缩放，保留模态深度；异常时恢复 pose 与已提交批次。
     */
    public static void render(GuiGraphics graphics, Font font, UiPointerHit hit,
                              UiTooltipSkin skin, int pointerX, int pointerY) {
        renderAt(graphics, font, hit, skin, pointerX, pointerY);
    }

    private static void renderAt(GuiGraphics graphics, Font font, UiPointerHit hit,
                                 UiTooltipSkin skin, double pointerX, double pointerY) {
        if (hit.presentation() == null && (hit.tooltip() == null || hit.tooltip().tooltip().isEmpty())) return;
        Matrix4f matrix = graphics.pose().last().pose();
        float scaleX = matrix.m00(), scaleY = matrix.m11();
        int guiX = (int) Math.round(scaleX * pointerX + matrix.m30());
        int guiY = (int) Math.round(scaleY * pointerY + matrix.m31());
        graphics.flush();
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(-matrix.m30() / scaleX, -matrix.m31() / scaleY, 0);
            graphics.pose().scale(1 / scaleX, 1 / scaleY, 1);
            if (hit.presentation() != null) hit.presentation().render(graphics, font, guiX, guiY);
            else UiFlatText.componentTooltip(graphics, font,
                    new UiRect(0, 0, graphics.guiWidth(), graphics.guiHeight()), hit.tooltip().tooltip(),
                    UiTooltipPanel.DEFAULT_MAX_WIDTH, guiX, guiY, skin);
        } finally {
            try { graphics.flush(); }
            finally { graphics.pose().popPose(); }
        }
    }
}
