package com.meteorite.meteosuikit.api.text;

import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.meteosuikit.internal.client.UiKitClientLifecycle;
import java.util.Objects;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

/**
 * 一段标签的测量与悬停呈现。实例归控件或稳定行持有，包装与核心可共享；
 * 字体及语言资源变化使测量失效，文本带、颜色与悬停门禁由调用方提供。
 */
public final class UiLabelPresentation {
    /** 超宽标签的静止与悬停呈现方式。 */
    public enum Overflow {
        /** 从起点裁剪，悬停时往返滚动。 */
        CLIP_SCROLL,
        /** 始终显示带样式的尾部省略。 */
        ELLIPSIS,
        /** 静止时省略，悬停时滚动完整内容。 */
        ELLIPSIS_SCROLL
    }

    private Overflow overflow = Overflow.CLIP_SCROLL;
    private FormattedCharSequence fitted = FormattedCharSequence.EMPTY;
    private int fittedBudget = -1;
    private long measuredGeneration;
    private Component text = Component.empty();
    private FormattedCharSequence visualText = FormattedCharSequence.EMPTY;
    private @Nullable Font measuredFont;
    private @Nullable Language measuredLanguage;
    private int width;
    private int hoverTicks;

    /** 切换呈现方式时从文本起点重新开始悬停。 */
    public void setOverflow(Overflow overflow) {
        if (this.overflow != overflow) {
            this.overflow = Objects.requireNonNull(overflow);
            hoverTicks = 0;
        }
    }

    /**
     * 当前语义文本，供名称、提示与布局快照共用。
     */
    public Component text() {
        return text;
    }

    /**
     * 内容改变后重新测量并重置滚动；相同内容保持当前呈现。
     */
    public void setText(Component next) {
        if (text.equals(next)) return;
        text = next.copy();
        measuredFont = null;
        hoverTicks = 0;
    }

    /**
     * 读取当前字体与语言下的测量宽度，稳定帧复用缓存。
     */
    public int width(Font font) {
        refreshMetrics(font);
        return width;
    }

    /**
     * 在给定文本带内左对齐绘制；hovered 已包含作用域与几何门禁，离开即重置滚动。
     * 文本超宽时复用 TextScroll 的滚动与裁剪。
     */
    public void render(GuiGraphics graphics, Font font, UiRect band, int color, boolean hovered) {
        refreshMetrics(font);
        boolean abbreviate = switch (overflow) {
            case CLIP_SCROLL -> false;
            case ELLIPSIS -> true;
            case ELLIPSIS_SCROLL -> !hovered;
        };
        hoverTicks = hovered && !abbreviate ? hoverTicks + 1 : 0;
        if (band.width() == 0) {
            return;
        }
        if (abbreviate && width > band.width()) {
            if (fittedBudget != band.width()) {
                fitted = ellipsize(font, band.width());
                fittedBudget = band.width();
            }
            graphics.drawString(font, fitted, band.x(), band.y(), color, false);
            return;
        }
        TextScroll.draw(graphics, font, visualText, width, band.x(), band.y(), band.width(),
                color, hovered, hoverTicks);
    }

    private FormattedCharSequence ellipsize(Font font, int budget) {
        var splitter = font.getSplitter();
        int suffixWidth = font.width(TextScroll.DEFAULT_ELLIPSIS);
        if (suffixWidth > budget) {
            return Language.getInstance().getVisualOrder(splitter.headByWidth(text, budget, Style.EMPTY));
        }
        var prefix = splitter.headByWidth(text, budget - suffixWidth, Style.EMPTY);
        var shortened = FormattedText.composite(prefix, FormattedText.of(TextScroll.DEFAULT_ELLIPSIS));
        return Language.getInstance().getVisualOrder(shortened);
    }

    private void refreshMetrics(Font font) {
        Language language = Language.getInstance();
        long generation = UiKitClientLifecycle.generation();
        if (measuredFont == font && measuredLanguage == language && measuredGeneration == generation) {
            return;
        }
        measuredGeneration = generation;
        fittedBudget = -1;
        measuredFont = font;
        measuredLanguage = language;
        hoverTicks = 0;
        visualText = text.getVisualOrderText();
        width = font.width(visualText);
    }
}
