package com.meteorite.meteosuikit.api.render;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.jetbrains.annotations.Nullable;

/** 结构化提示内容。文案、图像与省略提示由宿主提供。 */
public record UiRichTooltipSpec(List<Entry> entries, @Nullable TooltipComponent image,
                                @Nullable IntFunction<Component> overflowHint,
                                @Nullable ClientTooltipComponent clientImage) {
    /** 无条目及图像的提示。 */
    public static final UiRichTooltipSpec EMPTY = new UiRichTooltipSpec(List.of(), null, null);

    /** 保存条目顺序。省略回调可在同次排版中按不同数量调用，应返回对应的本地化文案。 */
    public UiRichTooltipSpec {
        entries = List.copyOf(entries);
    }

    /** 创建带有待解析图像的提示。 */
    public UiRichTooltipSpec(List<Entry> entries, @Nullable TooltipComponent image,
                             @Nullable IntFunction<Component> overflowHint) {
        this(entries, image, overflowHint, null);
    }

    /** 富提示条目。 */
    public sealed interface Entry permits TextLine, BlankLine, Divider, IconLine, StatStrip, SectionHeader { }

    /** 可折行文本，支持像素缩进与左侧强调条。 */
    public record TextLine(Component text, int indent, boolean accentBar) implements Entry { }

    /** 段间留白。 */
    public record BlankLine() implements Entry { }

    /** 段间水平分隔线。 */
    public record Divider() implements Entry { }

    /** 带行首图标的文本，续行与首行文字对齐。 */
    public record IconLine(UiIcon icon, Component text, int indent, boolean accentBar) implements Entry { }

    /** 流式标签。可带图标和切角底。 */
    public record Chip(@Nullable UiIcon icon, Component text, boolean pill) { }

    /** 带像素缩进的标签流，剩余宽度不足时换行。 */
    public record StatStrip(List<Chip> chips, int indent) implements Entry {
        /** 保存标签顺序。 */
        public StatStrip {
            chips = List.copyOf(chips);
        }
    }

    /** 带徽标和可选副标题的分区头。 */
    public record SectionHeader(Component badge, @Nullable Component subtitle) implements Entry {
        /** 使用十进制编号作为徽标。 */
        public static SectionHeader numbered(int number, @Nullable Component subtitle) {
            return new SectionHeader(Component.literal(Integer.toString(number)), subtitle);
        }
    }

    /** 由普通文本行构建提示。 */
    public static UiRichTooltipSpec of(List<Component> lines) {
        Builder builder = builder();
        for (Component line : lines) builder.line(line);
        return builder.build();
    }

    /** 导出文本回退，标签合并为一行，分隔线导出为空行。 */
    public List<Component> lines() {
        List<Component> lines = new ArrayList<>();
        for (Entry entry : entries) {
            switch (entry) {
                case TextLine line -> lines.add(line.text());
                case IconLine line -> lines.add(line.text());
                case BlankLine ignored -> lines.add(Component.empty());
                case Divider ignored -> lines.add(Component.empty());
                case StatStrip strip -> {
                    MutableComponent joined = Component.empty();
                    for (Chip chip : strip.chips()) {
                        if (!joined.getSiblings().isEmpty()) joined.append(" · ");
                        joined.append(chip.text());
                    }
                    if (!strip.chips().isEmpty()) lines.add(joined);
                }
                case SectionHeader header -> {
                    MutableComponent joined = Component.empty().append(header.badge());
                    if (header.subtitle() != null) joined.append(" ").append(header.subtitle());
                    lines.add(joined);
                }
            }
        }
        return List.copyOf(lines);
    }

    /** 判断是否拥有条目或图像。 */
    public boolean isEmpty() {
        return entries.isEmpty() && image == null && clientImage == null;
    }

    /** 创建富提示构建器。 */
    public static Builder builder() {
        return new Builder();
    }

    /** 合并连续空行和分隔线，仅在相邻内容之间保存分隔。 */
    public static final class Builder {
        private final List<Entry> entries = new ArrayList<>();
        private @Nullable Entry separator;
        private @Nullable TooltipComponent image;
        private @Nullable ClientTooltipComponent clientImage;
        private @Nullable IntFunction<Component> overflowHint;

        private Builder() { }

        /** 追加条目。空文本折为空行，空标签组跳过。 */
        public Builder add(Entry entry) {
            switch (entry) {
                case TextLine line -> {
                    if (line.text().getString().isEmpty()) return blank();
                }
                case StatStrip strip -> {
                    if (strip.chips().isEmpty()) return this;
                }
                case BlankLine ignored -> {
                    if (!entries.isEmpty() && separator == null) separator = entry;
                    return this;
                }
                case Divider ignored -> {
                    if (!entries.isEmpty()) separator = entry;
                    return this;
                }
                case IconLine ignored -> { }
                case SectionHeader ignored -> { }
            }
            if (separator != null) {
                entries.add(separator);
                separator = null;
            }
            entries.add(entry);
            return this;
        }

        /** 追加无缩进的文本行。 */
        public Builder line(Component text) {
            return line(text, 0, false);
        }

        /** 追加带缩进和可选强调条的文本行。 */
        public Builder line(Component text, int indent, boolean accentBar) {
            return add(new TextLine(text, indent, accentBar));
        }

        /** 追加带图标、缩进和可选强调条的文本行。 */
        public Builder iconLine(UiIcon icon, Component text, int indent, boolean accentBar) {
            return add(new IconLine(icon, text, indent, accentBar));
        }

        /** 追加带缩进的标签流。 */
        public Builder statStrip(List<Chip> chips, int indent) {
            return add(new StatStrip(chips, indent));
        }

        /** 追加带徽标和可选副标题的分区头。 */
        public Builder sectionHeader(Component badge, @Nullable Component subtitle) {
            return add(new SectionHeader(badge, subtitle));
        }

        /** 标记段间空行。 */
        public Builder blank() {
            return add(new BlankLine());
        }

        /** 标记段间分隔线。 */
        public Builder divider() {
            return add(new Divider());
        }

        /** 设置可选的待解析图像。 */
        public Builder image(@Nullable TooltipComponent image) {
            this.image = image;
            return this;
        }

        /** 设置可直接绘制的客户端图像。存在时优先于待解析图像。 */
        public Builder clientImage(@Nullable ClientTooltipComponent clientImage) {
            this.clientImage = clientImage;
            return this;
        }

        /** 设置按省略条目数生成的文案。 */
        public Builder overflowHint(@Nullable IntFunction<Component> overflowHint) {
            this.overflowHint = overflowHint;
            return this;
        }

        /** 构建提示，未跟随内容的分隔标记会被舍弃。 */
        public UiRichTooltipSpec build() {
            return entries.isEmpty() && image == null && clientImage == null
                    ? EMPTY
                    : new UiRichTooltipSpec(entries, image, overflowHint, clientImage);
        }
    }
}
