package com.meteorite.meteosuikit.contract;

import com.meteorite.meteosuikit.api.control.UiControls;
import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.meteosuikit.api.input.UiInputRouter;
import com.meteorite.meteosuikit.api.input.UiInputScope;
import com.meteorite.meteosuikit.api.input.UiInputTarget;
import com.meteorite.meteosuikit.api.input.UiPointer;
import com.meteorite.meteosuikit.api.input.UiPointerHit;
import com.meteorite.meteosuikit.api.render.UiIcon;
import com.meteorite.meteosuikit.api.render.UiRenderLayers;
import com.meteorite.meteosuikit.api.render.UiRichTooltip;
import com.meteorite.meteosuikit.api.render.UiRichTooltip.ChipSnapshot;
import com.meteorite.meteosuikit.api.render.UiRichTooltip.RowKind;
import com.meteorite.meteosuikit.api.render.UiRichTooltip.RowSnapshot;
import com.meteorite.meteosuikit.api.render.UiRichTooltipSpec;
import com.meteorite.meteosuikit.api.render.UiTooltipPresenter;
import com.meteorite.meteosuikit.api.style.UiControlRole;
import com.meteorite.meteosuikit.api.style.UiMinecraftTheme;
import com.meteorite.meteosuikit.api.style.UiSurfaceStyle;
import com.meteorite.meteosuikit.api.style.UiTextScheme;
import com.meteorite.meteosuikit.api.style.UiThemes;
import com.meteorite.meteosuikit.api.style.UiTooltipSkin;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.joml.Matrix4f;

final class TooltipContract extends ContractSupport {
    static void run() {
        RecordingGraphics graphics = new RecordingGraphics();
        MetricFont font = new MetricFont();
        UiPointerHit hit = UiPointerHit.leaf(new UiInputTarget() {}, 10, 20)
                .withTextTooltip(List.of(Component.literal("slot tooltip")), new UiRect(0, 0, 20, 20));
        for (int base : new int[]{0, UiRenderLayers.modalContent(0), UiRenderLayers.modalContent(1)}) {
            graphics.reset();
            graphics.pose().pushPose();
            graphics.pose().translate(13, 17, base);
            graphics.pose().scale(2, 2, 1);
            Matrix4f before = new Matrix4f(graphics.pose().last().pose());
            UiTooltipPresenter.render(graphics, font, hit, UiTooltipSkin.flat(UiSurfaceStyle.MINECRAFT), 10, 20);
            check(!graphics.fillDepths.isEmpty() && !graphics.textDepths.isEmpty(), "tooltip paints background and text");
            check(graphics.fillDepths.stream().allMatch(z -> z == base + 400)
                    && graphics.textDepths.stream().allMatch(z -> z == base + 400), "default tooltip encloses all paints above vanilla slots");
            check(base + 400 < (base == 0 ? 600 : base + 599), "next modal mask encloses previous tooltip");
            check(before.equals(graphics.pose().last().pose()) && graphics.clips == 0, "tooltip restores pose and clip");
            UiPointerHit rich = hit.withPresentation((g, f, x, y) -> {
                check(x == 33 && y == 57, "rich tooltip receives GUI coordinates");
                check(g.pose().last().pose().m00() == 1 && g.pose().last().pose().m30() == 0, "rich tooltip uses GUI pose");
                check(g.pose().last().pose().m32() == base, "rich tooltip retains scope baseline without double layering");
                throw new IllegalStateException("expected painter failure");
            });
            try {
                UiTooltipPresenter.render(graphics, font, rich, UiSurfaceStyle.MINECRAFT, 10, 20);
                throw new AssertionError("rich painter should throw");
            } catch (IllegalStateException expected) {
                check(expected.getMessage().equals("expected painter failure"), "painter failure propagated");
            }
            check(before.equals(graphics.pose().last().pose()), "failed painter restores pose");
            graphics.pose().popPose();
        }
        UiPointer empty = UiPointer.at(10, 20).resolve(new UiInputTarget() {});
        check(empty.hit() == UiPointerHit.EMPTY && empty.hit().owners().isEmpty(), "resolved empty is distinct from unresolved hit");
        activeScope();
        specFallback(hit);
        richLayout();
        snapshotRows();
        tooltipSurfaceContrast();
        imageResolution();
    }

    private static void activeScope() {
        MetricFont font = new MetricFont();
        RecordingGraphics graphics = new RecordingGraphics();
        UiTooltipSkin skin = UiTooltipSkin.flat(UiSurfaceStyle.MINECRAFT);
        var theme = UiThemes.builder().tooltip(skin).build();
        var control = UiControls.button(() -> theme, UiControlRole.SECONDARY, new UiRect(0, 0, 50, 20),
                font, Component.literal("Button"), null, List.of(Component.literal("Plain")), () -> { });
        UiInputScope scope = new UiInputScope(control);
        UiInputRouter router = new UiInputRouter();
        UiTooltipPresenter.renderActive(graphics, font, scope, 3, 4, skin);
        check(graphics.texts.isEmpty() && graphics.fills.isEmpty(), "inactive scope emits no tooltip");
        router.select(scope);
        router.mousePressed(at(scope, 3, 4));
        check(scope.interaction().owns(control), "pressed control owns pointer capture");
        UiTooltipPresenter.renderActive(graphics, font, scope, 3, 4, skin);
        UiTooltipPresenter.renderResolved(graphics, font, scope.pointer(3, 4).resolve(control), skin);
        check(graphics.texts.isEmpty() && graphics.fills.isEmpty(), "pointer capture suppresses both tooltip paths");
        router.mouseReleased(at(scope, 3, 4));

        var spec = UiRichTooltipSpec.builder().line(Component.literal("Rich")).build();
        control.setTooltipPresentation(UiRichTooltip.presentation(spec, theme));
        UiTooltipPresenter.renderActive(graphics, font, scope, 3, 4, theme);
        check(graphics.texts.stream().map(RecordingGraphics.Text::text).toList().equals(List.of("Rich")),
                "control presentation overrides fallback via the active scope");
        var activeTexts = List.copyOf(graphics.texts);
        graphics.reset();
        var pointer = scope.pointer(3, 4).resolve(control);
        UiTooltipPresenter.renderResolved(graphics, font, pointer.restrict(false), theme);
        UiTooltipPresenter.renderResolved(graphics, font, UiPointer.at(3, 4), theme);
        check(graphics.texts.isEmpty(), "blocked and unresolved pointers stay silent");
        UiTooltipPresenter.renderResolved(graphics, font, pointer, theme);
        check(graphics.texts.equals(activeTexts), "same-frame pointer preserves the active presentation");

        graphics.reset();
        graphics.pose().pushPose();
        graphics.pose().scale(2, 2, 1);
        control.setTooltipPresentation((g, f, x, y) -> g.drawString(f, "point", x, y, -1, false));
        UiTooltipPresenter.renderResolved(graphics, font, scope.pointer(3.5, 4.5).resolve(control), skin);
        check(graphics.texts.getFirst().x() == 7 && graphics.texts.getFirst().y() == 9,
                "round only after applying the GUI transform");
        graphics.pose().popPose();
        graphics.reset();
        control.setTooltipPresentation(null);
        UiTooltipPresenter.renderActive(graphics, font, scope, 3, 4, skin);
        check(graphics.texts.stream().map(RecordingGraphics.Text::text).toList().equals(List.of("Plain")),
                "clearing presentation restores plain tooltip");
        graphics.reset();
        UiTooltipPresenter.renderActive(graphics, font, scope, 80, 4, skin);
        check(graphics.texts.isEmpty() && graphics.fills.isEmpty(), "active scope resolves hits at the supplied pointer");
        router.close();
    }

    private static void specFallback(UiPointerHit hit) {
        UiIcon icon = new UiIcon.Rendered(8, 8, (graphics, bounds) -> { });
        var builder = UiRichTooltipSpec.builder().blank().divider().line(Component.literal("Heading"))
                .line(Component.empty()).blank().divider().blank().divider()
                .iconLine(icon, Component.literal("Icon"), 2, true).blank().blank()
                .statStrip(List.of(), 0)
                .statStrip(List.of(new UiRichTooltipSpec.Chip(icon, Component.literal("A"), true),
                        new UiRichTooltipSpec.Chip(null, Component.literal("B"), false)), 0)
                .add(UiRichTooltipSpec.SectionHeader.numbered(3, Component.literal("Details")))
                .divider();
        var spec = builder.build();
        builder.line(Component.literal("Later"));
        check(spec.entries().stream().map(Object::getClass).toList().equals(List.of(
                UiRichTooltipSpec.TextLine.class, UiRichTooltipSpec.Divider.class, UiRichTooltipSpec.IconLine.class,
                UiRichTooltipSpec.BlankLine.class, UiRichTooltipSpec.StatStrip.class, UiRichTooltipSpec.SectionHeader.class)),
                "builder snapshots entries and collapses separators with divider priority");
        check(spec.lines().stream().map(Component::getString).toList()
                .equals(List.of("Heading", "", "Icon", "", "A · B", "3 Details")),
                "plain fallback preserves text and exports visual separators as blank lines");
        check(UiRichTooltipSpec.of(List.of(Component.empty())).isEmpty(), "blank-only fallback creates an empty spec");
        var plain = UiRichTooltip.extractSpec(hit);
        check(plain != null && plain.lines().equals(hit.tooltip().tooltip()), "plain hit supplies the extracted spec");
        var rich = hit.withPresentation(UiRichTooltip.presentation(spec, UiMinecraftTheme.INSTANCE));
        check(UiRichTooltip.extractSpec(rich) == spec, "rich presentation carries the original spec before fallback");
        var empty = UiRichTooltip.presentation(UiRichTooltipSpec.EMPTY, hit.tooltip().rect(), UiMinecraftTheme.INSTANCE);
        check(plain.equals(UiRichTooltip.extractSpec(hit.withPresentation(empty))), "empty rich presentation uses plain fallback");
        check(UiRichTooltip.extractSpec(hit.withTooltip(new UiPointerHit.TextTooltip(hit.tooltip().rect(),
                        List.of(Component.empty())))) == null, "blank-only fallback yields no extracted spec");
        check(UiRichTooltip.extractSpec(null) == null && UiRichTooltip.extractSpec(UiPointerHit.EMPTY) == null,
                "absent hit or tooltip yields no extracted spec");
    }

    private static void richLayout() {
        MetricFont font = new MetricFont();
        RecordingGraphics graphics = new RecordingGraphics();
        var theme = UiThemes.builder().tooltip(UiTooltipSkin.flat(UiSurfaceStyle.MINECRAFT)).build();
        String longLine = "word ".repeat(8) + "tail";
        var wide = UiRichTooltipSpec.builder().line(Component.literal(longLine)).build();
        UiRect wideHost = new UiRect(8, 12, 320, 32);
        var widened = UiRichTooltip.inspect(font, wideHost, wide, theme);
        check(widened != null && widened.widened() && !widened.clipped()
                && widened.budget() == widened.wideBudget() && widened.budget() > widened.defaultBudget()
                && widened.contentWidth() == font.width(longLine) && widened.contentHeight() == font.lineHeight
                && widened.guiWidth() == wideHost.width() && widened.guiHeight() == wideHost.height(),
                "snapshot reports the wider reflow and final content dimensions");
        UiRichTooltip.render(graphics, font, wideHost, wide, 310, 40, theme);
        check(graphics.texts.stream().map(RecordingGraphics.Text::text).toList().equals(List.of(longLine)),
                "height pressure reflows to the wider content budget");
        check(graphics.fills.stream().allMatch(fill -> fill.rect().intersect(wideHost).equals(fill.rect())),
                "wide tooltip stays inside its host");
        graphics.reset();
        var limited = UiRichTooltipSpec.builder().line(Component.literal("First")).line(Component.literal("Second"))
                .divider().line(Component.literal("Third")).line(Component.literal("Fourth"))
                .line(Component.literal("Fifth")).overflowHint(omitted -> Component.literal("+" + omitted)).build();
        UiRect shortHost = new UiRect(10, 16, 160, 46);
        var clipped = UiRichTooltip.inspect(font, shortHost, limited, theme.tooltipSkin(), theme.textScheme());
        check(clipped != null && clipped.clipped() && !clipped.widened()
                && clipped.contentHeight() <= clipped.maxContentHeight()
                && clipped.rows().stream().allMatch(row -> row.kind() == RowKind.TEXT),
                "clipped snapshot contains the retained lines and hint within the height budget");
        List<String> visible = List.of("First", "Second", "+3");
        check(clipped.rows().stream().map(row -> textOf(row.sequence())).toList().equals(visible),
                "snapshot includes the overflow hint with the omitted entry count");
        UiRichTooltip.render(graphics, font, shortHost, limited, 162, 54, theme);
        check(graphics.texts.stream().map(RecordingGraphics.Text::text).toList().equals(visible),
                "height budget drops trailing content and separator to fit the omitted-entry hint");
        check(graphics.texts.getLast().color() == theme.textScheme().hint()
                && graphics.texts.stream().allMatch(text -> text.y() >= shortHost.y()
                        && text.y() + font.lineHeight <= shortHost.bottom()), "overflow hint uses theme and fits the host");
    }

    private static void snapshotRows() {
        MetricFont font = new MetricFont();
        RecordingGraphics graphics = new RecordingGraphics();
        var theme = UiThemes.builder().tooltip(UiTooltipSkin.flat(UiSurfaceStyle.MINECRAFT)).build();
        UiIcon icon = new UiIcon.Rendered(10, 14, (g, r) -> { });
        var suffix = Component.literal(" info");
        var subtitle = Component.literal("More").append(suffix);
        var spec = UiRichTooltipSpec.builder().line(Component.literal("alpha beta end")).divider()
                .iconLine(icon, Component.literal("alpha end"), 3, true).blank()
                .sectionHeader(Component.literal("2"), subtitle)
                .statStrip(List.of(new UiRichTooltipSpec.Chip(null, Component.literal("Warm"), true),
                        new UiRichTooltipSpec.Chip(null, Component.literal("Orange"), false)), 2)
                .build();
        UiRect host = new UiRect(8, 12, 76, 150);
        var snapshot = UiRichTooltip.inspect(font, host, spec, theme);
        check(snapshot != null && !snapshot.widened() && !snapshot.clipped(), "snapshot fits the default budget");
        List<RowSnapshot> rows = snapshot.rows();
        check(rows.stream().map(RowSnapshot::kind).toList().equals(List.of(
                RowKind.TEXT, RowKind.TEXT, RowKind.DIVIDER, RowKind.ICON, RowKind.ICON, RowKind.BLANK,
                RowKind.SECTION_HEADER, RowKind.CHIP_FLOW)), "snapshot preserves visible row order and kinds");
        UiRichTooltip.render(graphics, font, host, spec, 40, 95, theme);
        int contentX = graphics.texts.getFirst().x();
        var textRows = List.of(rows.get(0), rows.get(1), rows.get(3), rows.get(4));
        for (int i = 0; i < textRows.size(); i++) {
            RowSnapshot row = textRows.get(i);
            RecordingGraphics.Text painted = graphics.texts.get(i);
            check(textOf(row.sequence()).equals(painted.text())
                    && row.width() == painted.x() - contentX + font.width(painted.text()),
                    "wrapped snapshot sequence and extent match the rendered line");
        }
        check(rows.get(2).width() == snapshot.contentWidth() && rows.get(5).width() == 0,
                "divider spans the content and blank row only contributes height");
        check(rows.get(3).hasIcon() && rows.get(3).height() == 14
                && !rows.get(4).hasIcon() && rows.get(4).height() == font.lineHeight,
                "only the first visual line includes the icon and its height");
        RowSnapshot header = rows.get(6);
        RowSnapshot flow = rows.get(7);
        check(header.badge().equals("2") && header.subtitle().getString().equals("More info"),
                "section header exposes the badge and subtitle");
        suffix.append("!");
        header.subtitle().getSiblings().clear();
        check(header.subtitle().getString().equals("More info"), "snapshot subtitle is detached from mutable components");
        check(flow.chips().equals(List.of(new ChipSnapshot("Warm", true, 30, 11),
                        new ChipSnapshot("Orange", false, 36, 9))) && flow.width() == 38 && flow.height() == 21,
                "chip flow exposes ordered chips and their wrapped group dimensions");
        try {
            rows.clear();
            throw new AssertionError("snapshot rows must be read-only");
        } catch (UnsupportedOperationException expected) { }
        try {
            flow.chips().clear();
            throw new AssertionError("snapshot chips must be read-only");
        } catch (UnsupportedOperationException expected) { }
        check(UiRichTooltip.inspect(font, host, UiRichTooltipSpec.EMPTY, theme) == null
                && UiRichTooltip.inspect(font, new UiRect(0, 0, 4, 4), spec, theme) == null,
                "empty spec or host without content space has no layout");
    }

    private static String textOf(FormattedCharSequence sequence) {
        StringBuilder text = new StringBuilder();
        sequence.accept((index, style, codePoint) -> { text.appendCodePoint(codePoint); return true; });
        return text.toString();
    }

    private static void tooltipSurfaceContrast() {
        MetricFont font = new MetricFont();
        RecordingGraphics graphics = new RecordingGraphics();
        int lightPanelFill = 0xFFF0E3C4;
        int lightPanelBorder = 0xFF8B6914;
        int lightHeaderFill = 0xFFE0CEAA;
        int darkTooltipFill = 0xFF1C1814;
        int darkBorderTop = 0xD0A67C38;
        int darkBorderBottom = 0xD05E4318;
        UiSurfaceStyle mixedSurface = UiSurfaceStyle.MINECRAFT
                .withPanel(lightPanelFill, lightPanelBorder)
                .withHeader(lightHeaderFill, 0xFF3A2818)
                .withTooltip(darkTooltipFill, darkBorderTop, darkBorderBottom, 0xFFFFFFFF);
        var theme = UiThemes.builder()
                .colors(mixedSurface)
                .tooltip(UiTooltipSkin.flat(mixedSurface))
                .textScheme(UiTextScheme.DARK)
                .build();
        var spec = UiRichTooltipSpec.builder()
                .sectionHeader(Component.literal("#1"), Component.literal("Path"))
                .statStrip(List.of(new UiRichTooltipSpec.Chip(null, Component.literal("5"), true)), 0)
                .build();
        UiRichTooltip.render(graphics, font, new UiRect(0, 0, 200, 120), spec, 20, 20, theme);
        check(graphics.fills.stream().noneMatch(fill -> fill.color() == lightPanelFill || fill.color() == lightHeaderFill),
                "rich tooltip chips and badges derive from tooltip surface rather than light page panels");
        check(graphics.fills.stream().allMatch(fill -> {
            int color = fill.color();
            if (color == darkTooltipFill || color == darkBorderTop || color == darkBorderBottom) return true;
            int r = (color >>> 16) & 0xFF;
            int g = (color >>> 8) & 0xFF;
            int b = color & 0xFF;
            int luma = (299 * r + 587 * g + 114 * b) / 1000;
            return luma < 128;
        }), "dark tooltip chip and badge fills stay dark for readable light text");
    }

    private static void imageResolution() {
        MetricFont font = new MetricFont();
        RecordingGraphics graphics = new RecordingGraphics();
        var theme = UiThemes.builder().tooltip(UiTooltipSkin.flat(UiSurfaceStyle.MINECRAFT)).build();
        UiRect host = new UiRect(0, 0, 140, 100);
        TooltipComponent data = new TooltipComponent() { };
        ImageProbe resolved = new ImageProbe();
        var spec = UiRichTooltipSpec.builder().image(data).build();
        var snapshot = UiRichTooltip.inspect(font, new UiRect(0, 0, 22, 100), spec, theme, input -> {
            check(input == data, "inspection resolver receives original image data");
            return resolved;
        });
        check(snapshot != null && snapshot.rows().equals(List.of(
                        new RowSnapshot(RowKind.IMAGE, null, false, "", null, List.of(), 6, 4)))
                && resolved.paints == 0, "inspection measures the scaled image without painting");
        UiRichTooltip.render(graphics, font, host, spec, 30, 30, theme, input -> {
            check(input == data, "resolver receives original image data");
            return resolved;
        });
        check(resolved.paints == 1, "custom resolver supplies the client image");

        ImageProbe direct = new ImageProbe();
        var directSpec = UiRichTooltipSpec.builder().image(data).clientImage(direct).build();
        check(!directSpec.isEmpty() && directSpec.clientImage() == direct && directSpec.lines().isEmpty(),
                "client image participates in spec emptiness and stays out of plain fallback");
        UiRichTooltip.render(graphics, font, host, directSpec, 30, 30, theme, input -> {
            throw new AssertionError("explicit client image takes precedence over the resolver");
        });
        check(direct.paints == 1, "explicit client image is rendered");
    }

    private static final class ImageProbe implements ClientTooltipComponent {
        private int paints;
        @Override public int getWidth(Font font) { return 12; }
        @Override public int getHeight() { return 8; }
        @Override public void renderImage(Font font, int x, int y, GuiGraphics graphics) { paints++; }
    }
}
