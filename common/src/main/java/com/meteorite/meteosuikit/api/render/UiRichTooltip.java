package com.meteorite.meteosuikit.api.render;

import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.meteosuikit.api.input.UiPointerHit;
import com.meteorite.meteosuikit.api.style.UiMinecraftTheme;
import com.meteorite.meteosuikit.api.style.UiStyleSource;
import com.meteorite.meteosuikit.api.style.UiSurfaceStyle;
import com.meteorite.meteosuikit.api.style.UiTextScheme;
import com.meteorite.meteosuikit.api.style.UiTooltipSkin;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.IntFunction;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.jetbrains.annotations.Nullable;

/** 在宿主可用区域内排版、检查和绘制富提示。 */
public final class UiRichTooltip {
    private static final int WIDE_MAX_WIDTH = 360;
    private static final int ROW_GAP = 1;
    private static final int ICON_GAP = 3;
    private static final int ACCENT_WIDTH = 2;
    private static final int ACCENT_INSET = ACCENT_WIDTH + 3;
    private static final int CHIP_GAP = 4;
    private static final int CHIP_PAD_X = 3;
    private static final int CHIP_PAD_Y = 1;

    private UiRichTooltip() { }

    /** 快照中的可见行类型。 */
    public enum RowKind { TEXT, ICON, CHIP_FLOW, SECTION_HEADER, DIVIDER, BLANK, IMAGE }

    /** 流式标签的文案、底板样式和排版尺寸。 */
    public record ChipSnapshot(String text, boolean pill, int width, int height) { }

    /**
     * 可见行的内容和尺寸，宽度包含缩进与行首装饰，高度以 GUI 像素计。
     * 文本和图标行按折行后的视觉顺序展开，只有实际绘制行首图标的行标记 {@code hasIcon}。
     */
    public record RowSnapshot(RowKind kind, @Nullable FormattedCharSequence sequence, boolean hasIcon,
                              String badge, @Nullable Component subtitle, List<ChipSnapshot> chips,
                              int width, int height) {
        /** 保存标签列表与当前解析后的副标题。 */
        public RowSnapshot {
            subtitle = copySubtitle(subtitle);
            chips = List.copyOf(chips);
        }

        /** 返回可独立修改的副标题副本。 */
        @Override
        public @Nullable Component subtitle() {
            return copySubtitle(subtitle);
        }

        private static @Nullable Component copySubtitle(@Nullable Component subtitle) {
            if (subtitle == null) return null;
            MutableComponent copy = Component.empty();
            subtitle.visit((style, text) -> {
                copy.append(Component.literal(text).setStyle(style));
                return Optional.empty();
            }, Style.EMPTY);
            return copy.getSiblings().size() == 1 ? copy.getSiblings().getFirst() : copy;
        }
    }

    /**
     * 宿主尺寸、正文宽高预算与最终可见行。{@code budget} 是选用的宽度预算，
     * {@code widened} 表示宽版重排，{@code clipped} 表示按高度省略内容。
     */
    public record LayoutSnapshot(int guiWidth, int guiHeight, int budget, int defaultBudget, int wideBudget,
                                 boolean widened, boolean clipped, int contentWidth, int contentHeight,
                                 int maxContentHeight, List<RowSnapshot> rows) {
        /** 保存最终可见行的顺序。 */
        public LayoutSnapshot {
            rows = List.copyOf(rows);
        }
    }

    /** 将提示绑定到 GUI 坐标内的宿主区域，可直接交给 {@link UiPointerHit#withPresentation}。 */
    public static UiPointerHit.Tooltip presentation(UiRichTooltipSpec spec, UiRect host, UiStyleSource style) {
        return presentation(spec, host, style, null);
    }

    /** 将提示绑定到宿主区域，绘制时使用可选的宿主图像解析器。 */
    public static UiPointerHit.Tooltip presentation(UiRichTooltipSpec spec, UiRect host, UiStyleSource style,
            @Nullable Function<TooltipComponent, @Nullable ClientTooltipComponent> imageResolver) {
        return new Presentation(spec, host, style, imageResolver);
    }

    /** 将提示绑定到当前完整 GUI，绘制时读取尺寸及主题。 */
    public static UiPointerHit.Tooltip presentation(UiRichTooltipSpec spec, UiStyleSource style) {
        return presentation(spec, style, null);
    }

    /** 将提示绑定到当前完整 GUI，绘制时使用可选的宿主图像解析器。 */
    public static UiPointerHit.Tooltip presentation(UiRichTooltipSpec spec, UiStyleSource style,
            @Nullable Function<TooltipComponent, @Nullable ClientTooltipComponent> imageResolver) {
        return new Presentation(spec, null, style, imageResolver);
    }

    private record Presentation(UiRichTooltipSpec spec, @Nullable UiRect host, UiStyleSource style,
            @Nullable Function<TooltipComponent, @Nullable ClientTooltipComponent> imageResolver)
            implements UiPointerHit.Tooltip {
        @Override
        public void render(GuiGraphics graphics, Font font, int x, int y) {
            UiRect bounds = host != null ? host : new UiRect(0, 0, graphics.guiWidth(), graphics.guiHeight());
            UiRichTooltip.render(graphics, font, bounds, spec, x, y, style, imageResolver);
        }
    }

    /** 优先读取命中携带的非空富提示，再尝试普通文本。两者均为空时返回 {@code null}。 */
    public static @Nullable UiRichTooltipSpec extractSpec(@Nullable UiPointerHit hit) {
        if (hit == null) return null;
        if (hit.presentation() instanceof Presentation presentation && !presentation.spec().isEmpty()) {
            return presentation.spec();
        }
        UiPointerHit.TextTooltip tooltip = hit.tooltip();
        if (tooltip == null || tooltip.tooltip().isEmpty()) return null;
        UiRichTooltipSpec spec = UiRichTooltipSpec.of(tooltip.tooltip());
        return spec.isEmpty() ? null : spec;
    }

    /** 检查指定宿主内的布局。提示为空或宿主无正文空间时返回 {@code null}。 */
    public static @Nullable LayoutSnapshot inspect(Font font, UiRect host, UiRichTooltipSpec spec, UiStyleSource style) {
        return inspect(font, host, spec, style, null);
    }

    /** 使用与绘制相同的图像解析顺序检查布局。 */
    public static @Nullable LayoutSnapshot inspect(Font font, UiRect host, UiRichTooltipSpec spec, UiStyleSource style,
            @Nullable Function<TooltipComponent, @Nullable ClientTooltipComponent> imageResolver) {
        PreparedLayout layout = prepare(font, host, spec, style.tooltipSkin(), style.textScheme(), style, imageResolver);
        return layout == null ? null : layout.snapshot(host);
    }

    /** 使用显式皮肤及文本配色检查布局。 */
    public static @Nullable LayoutSnapshot inspect(Font font, UiRect host, UiRichTooltipSpec spec,
                                                   UiTooltipSkin skin, UiTextScheme colors) {
        PreparedLayout layout = prepare(font, host, spec, skin, colors, UiMinecraftTheme.INSTANCE, null);
        return layout == null ? null : layout.snapshot(host);
    }

    /** 在指定宿主内绘制，外框、色彩及主题图标使用传入主题。 */
    public static void render(GuiGraphics graphics, Font font, UiRect host, UiRichTooltipSpec spec,
                              int mouseX, int mouseY, UiStyleSource style) {
        render(graphics, font, host, spec, mouseX, mouseY, style, null);
    }

    /** 优先使用可直接绘制的图像，其次调用宿主解析器。解析器缺省或返回空值时由原版创建图像。 */
    public static void render(GuiGraphics graphics, Font font, UiRect host, UiRichTooltipSpec spec,
                              int mouseX, int mouseY, UiStyleSource style,
            @Nullable Function<TooltipComponent, @Nullable ClientTooltipComponent> imageResolver) {
        render(graphics, font, host, spec, mouseX, mouseY, style.tooltipSkin(), style.textScheme(), style, imageResolver);
    }

    /** 在指定宿主内使用显式皮肤及文本配色，主题图标使用 kit 默认主题。 */
    public static void render(GuiGraphics graphics, Font font, UiRect host, UiRichTooltipSpec spec,
                              int mouseX, int mouseY, UiTooltipSkin skin, UiTextScheme colors) {
        render(graphics, font, host, spec, mouseX, mouseY, skin, colors, null);
    }

    /** 使用显式皮肤、文本配色及可选的宿主图像解析器。 */
    public static void render(GuiGraphics graphics, Font font, UiRect host, UiRichTooltipSpec spec,
                              int mouseX, int mouseY, UiTooltipSkin skin, UiTextScheme colors,
            @Nullable Function<TooltipComponent, @Nullable ClientTooltipComponent> imageResolver) {
        render(graphics, font, host, spec, mouseX, mouseY, skin, colors, UiMinecraftTheme.INSTANCE, imageResolver);
    }

    private static void render(GuiGraphics graphics, Font font, UiRect host, UiRichTooltipSpec spec,
                               int mouseX, int mouseY, UiTooltipSkin skin, UiTextScheme colors, UiStyleSource style,
            @Nullable Function<TooltipComponent, @Nullable ClientTooltipComponent> imageResolver) {
        PreparedLayout layout = prepare(font, host, spec, skin, colors, style, imageResolver);
        if (layout == null) return;
        UiTooltipPanel panel = UiTooltipPanel.layout(host, layout.contentWidth(), layout.contentHeight(),
                skin.padding(), mouseX, mouseY);
        panel.render(graphics, bounds -> skin.paint(graphics, bounds), bounds -> {
            for (PlacedRow row : layout.rows()) row.paint(graphics, bounds);
        });
    }

    private static @Nullable PreparedLayout prepare(Font font, UiRect host, UiRichTooltipSpec spec,
            UiTooltipSkin skin, UiTextScheme colors, UiStyleSource style,
            @Nullable Function<TooltipComponent, @Nullable ClientTooltipComponent> imageResolver) {
        if (spec.isEmpty()) return null;
        int margin = UiTooltipPanel.SCREEN_MARGIN;
        int defaultBudget = UiTooltipPanel.contentWidth(host, UiTooltipPanel.DEFAULT_MAX_WIDTH, skin.padding(), margin);
        long availableHeight = host.height() - 2L * (skin.padding() + (long) margin);
        if (defaultBudget == 0 || availableHeight <= 0) return null;
        int maxContentHeight = (int) availableHeight;

        ClientTooltipComponent image = resolveImage(spec, imageResolver);
        LayoutContext layout = new LayoutContext(font, defaultBudget, skin.style(), colors, style);
        List<PlacedRow> rows = layout.measure(spec.entries(), image);
        int wideBudget = UiTooltipPanel.contentWidth(host, WIDE_MAX_WIDTH, skin.padding(), margin);
        if (heightOf(rows) > maxContentHeight && wideBudget > defaultBudget) {
            LayoutContext wide = new LayoutContext(font, wideBudget, skin.style(), colors, style);
            List<PlacedRow> reflowed = wide.measure(spec.entries(), image);
            if (heightOf(reflowed) < heightOf(rows)) {
                layout = wide;
                rows = reflowed;
            }
        }
        boolean clipped = heightOf(rows) > maxContentHeight;
        if (clipped) rows = layout.truncate(rows, maxContentHeight, spec.overflowHint());
        int contentWidth = 0;
        for (PlacedRow row : rows) contentWidth = Math.max(contentWidth, row.row().block().width());
        return new PreparedLayout(layout.budget(), defaultBudget, wideBudget, clipped,
                contentWidth, (int) heightOf(rows), maxContentHeight, rows);
    }

    private static @Nullable ClientTooltipComponent resolveImage(UiRichTooltipSpec spec,
            @Nullable Function<TooltipComponent, @Nullable ClientTooltipComponent> imageResolver) {
        ClientTooltipComponent clientImage = spec.clientImage();
        if (clientImage != null) return clientImage;
        TooltipComponent image = spec.image();
        if (image == null) return null;
        if (image instanceof ClientTooltipComponent client) return client;
        ClientTooltipComponent resolved = imageResolver == null ? null : imageResolver.apply(image);
        return resolved != null ? resolved : ClientTooltipComponent.create(image);
    }

    private record PreparedLayout(int budget, int defaultBudget, int wideBudget, boolean clipped,
                                  int contentWidth, int contentHeight, int maxContentHeight, List<PlacedRow> rows) {
        LayoutSnapshot snapshot(UiRect host) {
            List<RowSnapshot> snapshots = new ArrayList<>();
            for (PlacedRow row : rows) row.row().inspector().append(snapshots, contentWidth);
            return new LayoutSnapshot(host.width(), host.height(), budget, defaultBudget, wideBudget,
                    budget > defaultBudget, clipped, contentWidth, contentHeight, maxContentHeight, snapshots);
        }
    }

    @FunctionalInterface
    private interface Painter {
        void paint(GuiGraphics graphics, UiRect bounds);
    }

    private record Block(int width, int height, Painter painter) {
        void paint(GuiGraphics graphics, int x, int y) {
            painter.paint(graphics, new UiRect(x, y, width, height));
        }
    }

    @FunctionalInterface
    private interface RowInspector {
        void append(List<RowSnapshot> snapshots, int contentWidth);
    }

    private record Row(RowKind kind, Block block, RowInspector inspector) {
        private Row(RowKind kind, Block block) {
            this(kind, block, (snapshots, contentWidth) -> snapshots.add(new RowSnapshot(kind, null, false,
                    "", null, List.of(), kind == RowKind.DIVIDER ? contentWidth : block.width(), block.height())));
        }

        boolean isSeparator() { return kind == RowKind.BLANK || kind == RowKind.DIVIDER; }
        boolean countsAsOmitted() { return !isSeparator() && kind != RowKind.IMAGE; }
    }

    private record PlacedRow(Row row, long y) {
        long bottom() { return y + row.block().height(); }

        void paint(GuiGraphics graphics, UiRect parent) {
            Block block = row.block();
            int width = row.isSeparator() ? parent.width() : block.width();
            block.painter().paint(graphics, new UiRect(parent.x(), parent.y() + (int) y, width, block.height()));
        }
    }

    private record MeasuredLine(FormattedCharSequence sequence, int width) { }

    private record Label(Block block, List<MeasuredLine> lines, int textX, int firstHeight) { }

    private record PlacedChip(UiRichTooltipSpec.Chip chip, Block block, int x, int y) { }

    private static long heightOf(List<PlacedRow> rows) {
        return rows.isEmpty() ? 0 : rows.getLast().bottom();
    }

    private static long nextY(List<PlacedRow> rows, int gap) {
        return rows.isEmpty() ? 0 : heightOf(rows) + gap;
    }

    private record LayoutContext(Font font, int budget, UiSurfaceStyle surface, UiTextScheme colors, UiStyleSource style) {
        List<PlacedRow> measure(List<UiRichTooltipSpec.Entry> entries, @Nullable ClientTooltipComponent image) {
            List<PlacedRow> rows = new ArrayList<>();
            Row separator = null;
            for (UiRichTooltipSpec.Entry entry : entries) {
                Row row = switch (entry) {
                    case UiRichTooltipSpec.TextLine line ->
                            textLine(null, line.text(), line.indent(), line.accentBar(), surface.tooltipText());
                    case UiRichTooltipSpec.IconLine line ->
                            textLine(line.icon(), line.text(), line.indent(), line.accentBar(), surface.tooltipText());
                    case UiRichTooltipSpec.BlankLine ignored -> new Row(RowKind.BLANK, new Block(0, 4, (g, r) -> { }));
                    case UiRichTooltipSpec.Divider ignored -> new Row(RowKind.DIVIDER, new Block(0, 5, (g, r) -> {
                        int y = r.y() + r.height() / 2;
                        g.fill(r.x(), y, r.right(), y + 1, surface.tooltipBorderTop());
                    }));
                    case UiRichTooltipSpec.StatStrip strip -> statStrip(strip);
                    case UiRichTooltipSpec.SectionHeader header -> sectionHeader(header);
                };
                if (row.block().height() == 0) continue;
                if (row.isSeparator()) {
                    if (!rows.isEmpty() && (separator == null || row.kind() == RowKind.DIVIDER)) {
                        separator = row;
                    }
                    continue;
                }
                if (separator != null) {
                    rows.add(new PlacedRow(separator, nextY(rows, ROW_GAP)));
                    separator = null;
                }
                rows.add(new PlacedRow(row, nextY(rows, ROW_GAP)));
            }
            if (image != null) {
                Block preview = image(image);
                if (preview.height() > 0) rows.add(new PlacedRow(new Row(RowKind.IMAGE, preview), nextY(rows, 3)));
            }
            return rows;
        }

        List<PlacedRow> truncate(List<PlacedRow> rows, int height, @Nullable IntFunction<Component> overflowHint) {
            int end = rows.size();
            int omitted = 0;
            while (end > 0 && rows.get(end - 1).bottom() > height) {
                if (rows.get(--end).row().countsAsOmitted()) omitted++;
            }
            end = withoutTrailingSeparators(rows, end);
            List<PlacedRow> fallback = rows.subList(0, end);
            if (overflowHint == null) return fallback;

            while (true) {
                List<PlacedRow> prefix = rows.subList(0, end);
                Row hint = textLine(null, overflowHint.apply(omitted), 0, false, colors.hint());
                int hintHeight = hint.block().height();
                long y = nextY(prefix, ROW_GAP);
                if (hintHeight > 0 && y + hintHeight <= height) {
                    List<PlacedRow> visible = new ArrayList<>(prefix);
                    visible.add(new PlacedRow(hint, y));
                    return visible;
                }
                if (hintHeight == 0 || end == 0) return fallback;
                // 这里的前缀末尾是可见内容。每退回一项，重新按省略数测量尾注。
                if (rows.get(--end).row().countsAsOmitted()) omitted++;
                end = withoutTrailingSeparators(rows, end);
            }
        }

        private static int withoutTrailingSeparators(List<PlacedRow> rows, int end) {
            while (end > 0 && rows.get(end - 1).row().isSeparator()) end--;
            return end;
        }

        private int indent(int requested) {
            return Math.clamp(requested, 0, Math.max(0, budget - font.lineHeight));
        }

        private Row textLine(@Nullable UiIcon icon, Component text, int indent, boolean accent, int color) {
            int inset = indent(indent);
            int stripe = accent && budget - inset > ACCENT_INSET ? ACCENT_INSET : 0;
            int labelX = inset + stripe;
            Label label = label(icon, text, budget - labelX, color);
            Block block = new Block(labelX + label.block().width(), label.block().height(), (graphics, bounds) -> {
                if (stripe > 0) {
                    UiPixelShapes.drawAccentStripe(graphics,
                            new UiRect(bounds.x() + inset, bounds.y(), stripe, bounds.height()),
                            ACCENT_WIDTH, colors.accent());
                }
                label.block().paint(graphics, bounds.x() + labelX, bounds.y());
            });
            RowKind kind = icon == null ? RowKind.TEXT : RowKind.ICON;
            return new Row(kind, block, (snapshots, contentWidth) -> {
                boolean hasIcon = label.textX() > 0;
                if (label.lines().isEmpty()) {
                    snapshots.add(new RowSnapshot(kind, null, hasIcon, "", null, List.of(), block.width(), block.height()));
                    return;
                }
                int lineHeight = label.firstHeight();
                for (MeasuredLine line : label.lines()) {
                    snapshots.add(new RowSnapshot(kind, line.sequence(), hasIcon, "", null, List.of(),
                            labelX + line.width(), lineHeight));
                    lineHeight = font.lineHeight;
                    hasIcon = false;
                }
            });
        }

        private Label label(@Nullable UiIcon icon, Component text, int width, int color) {
            int iconLimit = Math.max(0, width - Math.min(font.lineHeight, width) - ICON_GAP);
            int iconWidth = 0;
            int iconHeight = 0;
            if (icon != null && iconLimit > 0) {
                double scale = Math.min(1, Math.min((double) iconLimit / icon.width(),
                        2.0 * font.lineHeight / icon.height()));
                iconWidth = Math.max(1, (int) Math.round(icon.width() * scale));
                iconHeight = Math.max(1, (int) Math.round(icon.height() * scale));
            }
            UiRect iconBox = new UiRect(0, 0, iconWidth, iconHeight);
            int textX = iconWidth == 0 ? 0 : iconWidth + ICON_GAP;
            List<FormattedCharSequence> sequences = font.split(text, width - textX);
            List<MeasuredLine> lines = new ArrayList<>(sequences.size());
            int measuredWidth = iconWidth;
            for (FormattedCharSequence sequence : sequences) {
                int lineWidth = Math.min(width, textX + font.width(sequence));
                lines.add(new MeasuredLine(sequence, lineWidth));
                measuredWidth = Math.max(measuredWidth, lineWidth);
            }
            int firstHeight = Math.max(lines.isEmpty() ? 0 : font.lineHeight, iconHeight);
            int height = firstHeight + Math.max(0, lines.size() - 1) * font.lineHeight;
            Block block = new Block(measuredWidth, height, (graphics, bounds) -> {
                if (icon != null && iconBox.width() > 0) {
                    icon.renderScaled(graphics, new UiRect(bounds.x(), bounds.y() + (firstHeight - iconBox.height()) / 2,
                            iconBox.width(), iconBox.height()), () -> style);
                }
                int y = bounds.y() + (firstHeight - font.lineHeight) / 2;
                for (MeasuredLine line : lines) {
                    graphics.drawString(font, line.sequence(), bounds.x() + textX, y, color, false);
                    y = Math.max(y + font.lineHeight, bounds.y() + firstHeight);
                }
            });
            return new Label(block, lines, textX, firstHeight);
        }

        private Row statStrip(UiRichTooltipSpec.StatStrip strip) {
            int inset = indent(strip.indent());
            int available = budget - inset;
            List<PlacedChip> chips = new ArrayList<>();
            int x = 0;
            int y = 0;
            int rowHeight = 0;
            int widest = 0;
            int chipFill = tooltipChipFill(surface);
            int chipBorder = tooltipChipBorder(surface);
            for (UiRichTooltipSpec.Chip chip : strip.chips()) {
                Block box = chip(chip.icon(), chip.text(), chip.pill(), available,
                        colors.label(), chipFill, chipBorder);
                if (box.width() == 0 || box.height() == 0) continue;
                if (x > 0 && box.width() > available - x) {
                    x = 0;
                    y += rowHeight + ROW_GAP;
                    rowHeight = 0;
                }
                chips.add(new PlacedChip(chip, box, inset + x, y));
                widest = Math.max(widest, x + box.width());
                x += box.width() + CHIP_GAP;
                rowHeight = Math.max(rowHeight, box.height());
            }
            Block block = new Block(inset + widest, y + rowHeight, (graphics, bounds) -> {
                for (PlacedChip chip : chips) chip.block().paint(graphics, bounds.x() + chip.x(), bounds.y() + chip.y());
            });
            return new Row(RowKind.CHIP_FLOW, block, (snapshots, contentWidth) -> {
                List<ChipSnapshot> chipSnapshots = new ArrayList<>(chips.size());
                for (PlacedChip chip : chips) {
                    chipSnapshots.add(new ChipSnapshot(chip.chip().text().getString(), chip.chip().pill(),
                            chip.block().width(), chip.block().height()));
                }
                snapshots.add(new RowSnapshot(RowKind.CHIP_FLOW, null, false, "", null, chipSnapshots,
                        block.width(), block.height()));
            });
        }

        private Block chip(@Nullable UiIcon icon, Component text, boolean pill, int width,
                           int color, int fill, int border) {
            int padX = pill ? Math.min(CHIP_PAD_X, Math.max(0, (width - font.lineHeight) / 2)) : 0;
            int padY = pill ? CHIP_PAD_Y : 0;
            Block label = label(icon, text, width - 2 * padX, color).block();
            return new Block(label.width() + 2 * padX, label.height() + 2 * padY, (graphics, bounds) -> {
                if (pill) UiPixelShapes.drawTagChip(graphics, bounds, fill, border);
                label.paint(graphics, bounds.x() + padX, bounds.y() + padY);
            });
        }

        private Row sectionHeader(UiRichTooltipSpec.SectionHeader header) {
            Block badge = chip(null, header.badge(), true, budget,
                    colors.title(), tooltipBadgeFill(surface), surface.tooltipBorderTop());
            Component text = header.subtitle();
            if (text == null) return sectionRow(header.badge(), null, badge);
            int besideBadge = budget - badge.width() - CHIP_GAP;
            boolean inline = besideBadge >= Math.min(font.lineHeight, budget);
            Block subtitle = label(null, text, inline ? besideBadge : budget, colors.label()).block();
            if (subtitle.height() == 0) return sectionRow(header.badge(), null, badge);
            int x = inline ? badge.width() + CHIP_GAP : 0;
            int y = inline ? Math.max(0, (badge.height() - font.lineHeight) / 2) : badge.height() + ROW_GAP;
            Block block = new Block(Math.max(badge.width(), x + subtitle.width()), Math.max(badge.height(), y + subtitle.height()),
                    (graphics, bounds) -> {
                        badge.paint(graphics, bounds.x(), bounds.y());
                        subtitle.paint(graphics, bounds.x() + x, bounds.y() + y);
                    });
            return sectionRow(header.badge(), text, block);
        }

        private Row sectionRow(Component badge, @Nullable Component subtitle, Block block) {
            return new Row(RowKind.SECTION_HEADER, block, (snapshots, contentWidth) -> snapshots.add(
                    new RowSnapshot(RowKind.SECTION_HEADER, null, false, badge.getString(), subtitle, List.of(),
                            block.width(), block.height())));
        }

        private Block image(ClientTooltipComponent image) {
            int width = image.getWidth(font);
            int height = image.getHeight();
            if (width <= 0 || height <= 0) return new Block(0, 0, (g, r) -> { });
            float scale = Math.min(1, (float) budget / width);
            return new Block(Math.min(width, budget), (int) Math.ceil(height * (double) scale),
                    (graphics, bounds) -> {
                graphics.pose().pushPose();
                try {
                    graphics.pose().translate(bounds.x(), bounds.y(), 0);
                    graphics.pose().scale(scale, scale, 1);
                    image.renderImage(font, 0, 0, graphics);
                } finally {
                    graphics.pose().popPose();
                }
            });
        }
        private static int tooltipChipFill(UiSurfaceStyle surface) {
            int background = surface.tooltipFill();
            if ((background >>> 24) == 0) return 0;
            int lifted = blendRgb(background, contrastTarget(background, surface.tooltipText()), 0.06);
            int border = surface.tooltipBorderTop();
            return (border >>> 24) == 0 ? lifted : blendRgb(lifted, border, 0.05);
        }

        private static int tooltipChipBorder(UiSurfaceStyle surface) {
            int background = surface.tooltipFill();
            int border = surface.tooltipBorderTop();
            if ((border >>> 24) == 0) return blendRgb(background, contrastTarget(background, surface.tooltipText()), 0.25);
            int alpha = Math.max(background >>> 24, border >>> 24);
            return withAlpha(blendRgb(background, border, 0.45), alpha);
        }

        private static int tooltipBadgeFill(UiSurfaceStyle surface) {
            int background = surface.tooltipFill();
            if ((background >>> 24) == 0) return 0;
            int border = surface.tooltipBorderTop();
            if ((border >>> 24) == 0) {
                return blendRgb(background, contrastTarget(background, surface.tooltipText()), 0.14);
            }
            return blendRgb(background, border, 0.22);
        }

        private static int contrastTarget(int background, int text) {
            boolean darkBackground = luminance(background) < 128;
            boolean lightText = luminance(text) >= 128;
            if (darkBackground) return lightText ? text : 0xFFFFFFFF;
            return lightText ? 0xFF000000 : text;
        }

        private static int luminance(int argb) {
            int r = (argb >>> 16) & 0xFF;
            int g = (argb >>> 8) & 0xFF;
            int b = argb & 0xFF;
            return (299 * r + 587 * g + 114 * b) / 1000;
        }

        private static int blendRgb(int base, int overlay, double ratio) {
            int r = mixChannel((base >>> 16) & 0xFF, (overlay >>> 16) & 0xFF, ratio);
            int g = mixChannel((base >>> 8) & 0xFF, (overlay >>> 8) & 0xFF, ratio);
            int b = mixChannel(base & 0xFF, overlay & 0xFF, ratio);
            return (base & 0xFF000000) | (r << 16) | (g << 8) | b;
        }

        private static int mixChannel(int from, int to, double ratio) {
            return Math.clamp((int) Math.round(from + (to - from) * ratio), 0, 255);
        }

        private static int withAlpha(int argb, int alpha) {
            return (Math.clamp(alpha, 0, 255) << 24) | (argb & 0x00FFFFFF);
        }
    }
}
