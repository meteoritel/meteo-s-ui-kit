package com.meteorite.meteosuikit.api.control;

import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.meteosuikit.api.style.UiControlStyle;
import com.meteorite.meteosuikit.api.style.UiSurfaceSkin;
import com.meteorite.meteosuikit.api.text.TextScroll;

import java.util.Objects;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * 由宿主时间与样式驱动的进度条，支持平滑计数进度与未知总量的往返动画。
 * 不读取全局时钟，不拥有任务、取消或网络语义。
 */
public final class UiProgressBar {
    private static final double SMOOTHING_MILLIS = 160.0;
    private static final long MAX_FRAME_MILLIS = 250;
    private static final long ANIMATION_MILLIS = 1400;
    private static final double MOVING_SEGMENT_RATIO = 0.25;
    private static final int BORDER_WIDTH = 1;

    /**
     * 外部注入的进度条配色。
     * @param track 轨道颜色
     * @param fill 已完成区域颜色
     * @param border 边框颜色
     * @param highlight 未知总量动画区段颜色（未指定独立完成色时亦作为完成态默认填充色）
     */
    public record Style(int track, int fill, int border, int highlight) { }

    private Style style;
    private final @Nullable Integer completedFill;
    private @Nullable UiSurfaceSkin trackSkin;
    private double displayed;
    private long lastMillis;
    private boolean initialized;

    /**
     * 创建独立动画实例；同一实例只供同一 UI 线程与进度条使用。
     * @param style 外部配色
     * @throws NullPointerException style 为 null 时
     */
    public UiProgressBar(Style style) { this(style, null); }

    /** 创建有独立完成色的进度条。 */
    public UiProgressBar(Style style, int completedFill) {
        this(style, Integer.valueOf(completedFill));
    }

    private UiProgressBar(Style style, @Nullable Integer completedFill) {
        this.style = Objects.requireNonNull(style);
        this.completedFill = completedFill;
    }

    /** 用主题内凹皮肤绘制轨道，填充、高光与完成色由宿主提供。 */
    public static UiProgressBar inset(UiSurfaceSkin track, int fill, int highlight, int completedFill) {
        Style style = new Style(track.style().background(), fill, track.colors().border(), highlight);
        UiProgressBar bar = new UiProgressBar(style, completedFill);
        bar.trackSkin = track;
        return bar;
    }

    /** 使用纯色轨道样式，保留完成色、平滑计数与动画状态。 */
    public void setStyle(Style style) {
        this.style = Objects.requireNonNull(style);
        trackSkin = null;
    }

    /**
     * 新任务或阶段切换时重置平滑状态，不从上一阶段的计数反向插值。
     * @param value 零到一的进度，非有限数按零处理
     * @param milliseconds 宿主单调时间，单位毫秒
     */
    public void reset(double value, long milliseconds) {
        displayed = normalize(value);
        lastMillis = milliseconds;
        initialized = true;
    }

    /**
     * 绘制进度与动画；未知总量时不把动画位置解释为完成比例。
     * @param graphics 当前绘制上下文
     * @param bounds 进度条矩形
     * @param value 零到一的真实完成比例
     * @param indeterminate 是否未知总量
     * @param milliseconds 宿主单调时间，单位毫秒
     */
    public void render(GuiGraphics graphics, UiRect bounds, double value, boolean indeterminate, long milliseconds) {
        render(graphics, bounds, value, indeterminate, milliseconds, false);
    }

    /** 完成时填满轨道并使用完成色，默认取样式高光色；确定性进度仅绘制平滑静态填充，未知总量绘制往返动画区段。 */
    public void render(GuiGraphics graphics, UiRect bounds, double value, boolean indeterminate,
                       long milliseconds, boolean completed) {
        double target = completed ? 1.0 : normalize(value);
        if (completed || !initialized) { reset(target, milliseconds); }
        long elapsed = Math.clamp(milliseconds - lastMillis, 0L, MAX_FRAME_MILLIS);
        lastMillis = milliseconds;
        displayed += (target - displayed) * (1.0 - Math.exp(-elapsed / SMOOTHING_MILLIS));
        if (bounds.width() <= BORDER_WIDTH * 2 || bounds.height() <= BORDER_WIDTH * 2) { return; }
        int left = bounds.x() + BORDER_WIDTH;
        int top = bounds.y() + BORDER_WIDTH;
        int width = bounds.width() - BORDER_WIDTH * 2;
        int bottom = bounds.bottom() - BORDER_WIDTH;
        if (trackSkin == null) {
            graphics.fill(bounds.x(), bounds.y(), bounds.right(), bounds.bottom(), style.border());
            graphics.fill(left, top, left + width, bottom, style.track());
        } else {
            trackSkin.paint(graphics, bounds, UiControlStyle.State.NORMAL);
        }
        if (completed) {
            graphics.fill(left, top, left + width, bottom, completedFill == null ? style.highlight() : completedFill);
            return;
        }
        if (indeterminate) {
            double cycle = Math.floorMod(milliseconds, ANIMATION_MILLIS) / (double) ANIMATION_MILLIS;
            int segment = Math.max(1, (int) Math.round(width * MOVING_SEGMENT_RATIO));
            // 三角波在轨道内往返，仅用于未知总量的进度指示。
            double travel = 1.0 - Math.abs(cycle * 2.0 - 1.0);
            int start = (int) Math.round((width - segment) * travel);
            graphics.fill(left + start, top, left + start + segment, bottom, style.highlight());
            return;
        }
        int filled = Math.clamp((int) Math.round(displayed * width), 0, width);
        if (filled > 0) {
            graphics.fill(left, top, left + filled, bottom, style.fill());
        }
    }

    /** 绘制进度与可选标签，标签在轨道内居中并按可用宽度截断。 */
    public void render(GuiGraphics graphics, UiRect bounds, double value, boolean indeterminate, long milliseconds,
                       Font font, @Nullable Component label, int textColor) {
        render(graphics, bounds, value, indeterminate, milliseconds, font, label, textColor, false);
    }

    /** 绘制进度或完成状态，并在轨道内居中绘制可选标签。 */
    public void render(GuiGraphics graphics, UiRect bounds, double value, boolean indeterminate, long milliseconds,
                       Font font, @Nullable Component label, int textColor, boolean completed) {
        render(graphics, bounds, value, indeterminate, milliseconds, completed);
        if (label == null || bounds.height() < font.lineHeight) return;
        String text = TextScroll.trimToWidth(font, label.getString(), bounds.width() - BORDER_WIDTH * 2,
                TextScroll.DEFAULT_ELLIPSIS);
        if (text.isEmpty()) return;
        graphics.drawString(font, text, bounds.x() + (bounds.width() - font.width(text)) / 2,
                bounds.y() + (bounds.height() - font.lineHeight) / 2, textColor, false);
    }

    private static double normalize(double value) { return Double.isFinite(value) ? Math.clamp(value, 0.0, 1.0) : 0.0; }
}
