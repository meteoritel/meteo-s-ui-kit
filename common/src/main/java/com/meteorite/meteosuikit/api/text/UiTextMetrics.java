package com.meteorite.meteosuikit.api.text;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.locale.Language;
import org.jetbrains.annotations.Nullable;

/** 由宿主持有的有界字符串度量缓存，在客户端线程使用。 */
public final class UiTextMetrics {
    private static final int CACHE_LIMIT = 512;

    /** 文本及其像素宽度，可直接传给 {@link TextScroll} 的已测宽度重载。 */
    public record Measured(String text, int width) { }

    private record FitKey(String text, int maxWidth, String ellipsis) { }

    private final Map<String, Measured> widths = new HashMap<>();
    private final Map<FitKey, Measured> fits = new HashMap<>();
    private @Nullable Font font;
    private @Nullable Language language;

    /** 创建由一个宿主独立管理的度量缓存。 */
    public UiTextMetrics() { }

    /** 当前字体或语言实例变化时丢弃度量。测量和截断入口也会执行此检查。 */
    public void beginFrame(Font font) {
        Language language = Language.getInstance();
        if (this.font == font && this.language == language) return;
        clear();
        this.font = font;
        this.language = language;
    }

    /** 显式清空度量。资源重载后可调用，以覆盖字体和语言实例均被复用的情况。 */
    public void clear() {
        widths.clear();
        fits.clear();
        font = null;
        language = null;
    }

    /** 返回当前字体和语言下的原文及宽度。 */
    public Measured measure(Font font, String text) {
        beginFrame(font);
        return measureCurrent(font, text);
    }

    /** 使用默认尾缀返回可见文本及宽度。 */
    public Measured fit(String text, int maxWidth, Font font) {
        return fit(text, maxWidth, font, TextScroll.DEFAULT_ELLIPSIS);
    }

    /** 使用指定尾缀返回可见文本及宽度。 */
    public Measured fit(String text, int maxWidth, Font font, String ellipsis) {
        beginFrame(font);
        if (maxWidth <= 0) return measureCurrent(font, "");
        Measured original = measureCurrent(font, text);
        if (original.width() <= maxWidth) return original;

        FitKey key = new FitKey(text, maxWidth, ellipsis);
        Measured cached = fits.get(key);
        if (cached != null) return cached;
        Measured fitted = measureCurrent(font, TextScroll.trimOverflowing(font, text, maxWidth, ellipsis));
        if (fits.size() >= CACHE_LIMIT) fits.clear();
        fits.put(key, fitted);
        return fitted;
    }

    private Measured measureCurrent(Font font, String text) {
        Measured cached = widths.get(text);
        if (cached != null) return cached;
        Measured measured = new Measured(text, font.width(text));
        if (widths.size() >= CACHE_LIMIT) widths.clear();
        widths.put(text, measured);
        return measured;
    }
}
