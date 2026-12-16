package com.meteorite.meteosuikit.contract;

import com.meteorite.meteosuikit.api.control.UiActions;
import com.meteorite.meteosuikit.api.control.UiControl;
import com.meteorite.meteosuikit.api.control.UiControls;
import com.meteorite.meteosuikit.api.control.UiPageIndicator;
import com.meteorite.meteosuikit.api.control.UiPaginationState;
import com.meteorite.meteosuikit.api.control.UiProgressBar;
import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.meteosuikit.api.geometry.UiViewport;
import com.meteorite.meteosuikit.api.layout.UiLayoutNode;
import com.meteorite.meteosuikit.api.text.UiLabelPresentation;
import net.minecraft.client.gui.Font;
import net.minecraft.util.FormattedCharSequence;
import com.meteorite.meteosuikit.api.input.UiInputRouter;
import com.meteorite.meteosuikit.api.input.UiInputScope;
import com.meteorite.meteosuikit.api.input.UiPointer;
import com.meteorite.meteosuikit.api.input.UiPointerHit;
import com.meteorite.meteosuikit.api.render.UiIcon;
import com.meteorite.meteosuikit.api.style.UiControlRole;
import com.meteorite.meteosuikit.api.style.UiSurfaceSkin;
import com.meteorite.meteosuikit.api.style.UiThemes;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

final class ControlContract extends ContractSupport {
    static void run() {
        controlFactories();
        textBands();
        progress();
        pageIndicator();
        clientActions();
    }

    private static void textBands() {
        var font = new MetricFont();
        var button = new UiControl();
        button.setStyle(button.style());
        var unmeasured = button.layoutNodes().getFirst();
        check(unmeasured.textBudget() == -1 && !unmeasured.clipped(), "unconfigured controls have no measurement");
        var label = Component.literal("a").append(Component.literal("bcdef")
                .withStyle(style -> style.withBold(true).withItalic(true).withColor(0x123456)));
        button.configure(font, label, null, List.of(), null);
        button.setBounds(0, 0, 40, 18);
        var exact = button.layoutNodes().getFirst();
        check(exact.textBudget() == 36 && !exact.clipped(), "plain text fits inside both insets");
        button.setBounds(0, 0, 39, 18);
        var over = button.layoutNodes().getFirst();
        for (double scale : List.of(0.35, 1.0, 1.5)) {
            var viewport = new UiViewport(scale, 200, 200, new UiRect(0, 0, 400, 400));
            var projected = exact.projected(viewport);
            check(!projected.clipped() && projected.textBudget() == projected.textWidth(), "rounding preserves a fit");
            check(over.projected(viewport).clipped(), "rounding preserves a logical overflow");
            check(unmeasured.projected(viewport).textBudget() == UiLayoutNode.UNMEASURED, "sentinel survives projection");
        }

        var icon = new UiIcon.Rendered(8, 8, (graphics, rect) -> { });
        button.configure(font, label, icon, List.of(label), null);
        var node = button.layoutNodes().getFirst();
        check(node.textBudget() == 24 && node.clipped(), "icon and gap reduce text capacity");
        var graphics = new RecordingGraphics() {
            @Override public int drawString(Font current, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
                text.accept((index, style, code) -> {
                    if (code == 'b') {
                        check(style.isBold() && style.isItalic() && style.getColor().getValue() == 0x123456,
                                "shortened label keeps nested style");
                    }
                    return true;
                });
                return super.drawString(current, text, x, y, color, shadow);
            }
        };
        var outside = UiPointer.at(-1, -1);
        var inside = UiPointer.at(2, 2);
        button.render(graphics, font, outside);
        check(graphics.texts.getLast().text().equals("abcdef") && graphics.scissorCalls == 1, "default uses clipping");
        button.setTextOverflow(UiLabelPresentation.Overflow.ELLIPSIS);
        button.render(graphics, font, inside);
        check(graphics.texts.getLast().text().equals("abc…") && graphics.texts.getLast().x() == 13, "static styled ellipsis");
        button.setTextOverflow(UiLabelPresentation.Overflow.ELLIPSIS_SCROLL);
        button.setBounds(0, 0, 33, 18);
        button.render(graphics, font, outside);
        check(graphics.texts.getLast().text().equals("ab…"), "new budget invalidates cached prefix");
        button.render(graphics, font, inside);
        check(graphics.texts.getLast().text().equals("abcdef"), "hover scrolls full content");
        check(button.label().equals(label) && button.accessibleName().equals(label)
                && button.layoutNodes().getFirst().text().equals(label), "semantic text stays complete");
        for (int width : List.of(0, 3, 15)) {
            button.setBounds(0, 0, width, 18);
            var narrow = button.layoutNodes().getFirst();
            check(narrow.textBudget() == 0 && narrow.clipped(), "zero capacity is measured");
        }
    }

    private static void controlFactories() {
        MetricFont font = new MetricFont();
        UiRect bounds = new UiRect(11, 7, 40, 22);
        var theme = UiThemes.builder()
                .control(UiControlRole.PRIMARY, skin -> skin.withTextColors(0xFF00CCCC, 0xFF555555)).build();
        Component label = Component.literal("Apply");
        AtomicInteger activations = new AtomicInteger();
        var button = UiControls.button(() -> theme, UiControlRole.PRIMARY, bounds, font, label, activations::incrementAndGet);
        check(button.bounds().equals(bounds) && button.canFocus() && button.accessibleName().equals(label)
                && button.style() == theme.controlStyle(UiControlRole.PRIMARY), "button uses its bounds, role, and label");
        UiInputScope scope = new UiInputScope(button);
        UiInputRouter router = new UiInputRouter();
        router.select(scope);
        router.mousePressed(at(scope, 12, 8));
        router.mouseReleased(at(scope, 12, 8));
        check(activations.get() == 1, "button action runs through routed pointer activation");

        Component hint = Component.literal("Icon action");
        UiIcon icon = new UiIcon.Rendered(8, 8, (graphics, rect) -> { });
        UiPointerHit.Tooltip rich = (graphics, currentFont, x, y) -> { };
        var iconButton = UiControls.iconButton(() -> theme, UiControlRole.SECONDARY, bounds, font, icon,
                List.of(hint), rich, null);
        check(iconButton.label().getString().isEmpty() && iconButton.accessibleName().equals(hint)
                && iconButton.hitTest(12, 8).presentation() == rich, "icon button uses tooltip as its accessible name");
        Component explicit = Component.literal("Explicit name");
        iconButton.setAccessibleName(explicit);
        UiControls.configureIcon(iconButton, font, icon, List.of(Component.literal("New tooltip")), activations::incrementAndGet);
        var hit = iconButton.hitTest(12, 8);
        check(iconButton.accessibleName().equals(explicit) && hit.presentation() == null
                && hit.tooltip().tooltip().getFirst().getString().equals("New tooltip"),
                "reconfiguring icon retains accessible name and replaces tooltip and presentation");
        check(iconButton.activate() && activations.get() == 2, "reconfigured icon uses its new action");

        var hotspot = UiControls.hotspot(() -> theme, UiControlRole.PRIMARY, bounds, font, explicit, List.of(hint),
                rich, activations::incrementAndGet);
        scope = new UiInputScope(hotspot);
        router.select(scope);
        scope.refreshFocus();
        RecordingGraphics graphics = new RecordingGraphics();
        hotspot.render(graphics, font, UiPointer.at(12, 8));
        check(graphics.fills.isEmpty() && graphics.texts.stream().noneMatch(text -> !text.text().isEmpty())
                && hotspot.hitTest(12, 8).presentation() == rich,
                "hovered hotspot attaches its tooltip and leaves the content visible beneath it");
        router.keyPressed(GLFW.GLFW_KEY_TAB, 0, 0);
        hotspot.render(graphics, font, scope.pointer(12, 8));
        check(scope.focus().focused() == hotspot && hotspot.accessibleName().equals(explicit)
                && !graphics.fills.isEmpty(), "keyboard focus exposes the hotspot name and draws its outline");
        router.close();
    }

    private static void progress() {
        int track = 0xFF102030;
        int fill = 0xFF405060;
        int highlight = 0xFF708090;
        int complete = 0xFF00CC88;
        int text = 0xFFFFFFFF;
        UiProgressBar bar = UiProgressBar.inset(UiSurfaceSkin.fill(track), fill, highlight, complete);
        UiRect bounds = new UiRect(12, 16, 29, 13);
        RecordingGraphics graphics = new RecordingGraphics();
        bar.render(graphics, bounds, .5, false, 0);
        check(graphics.fills.equals(List.of(new RecordingGraphics.Fill(bounds, track),
                new RecordingGraphics.Fill(new UiRect(13, 17, 14, 11), fill))),
                "determinate inset skin draws the track and static fill without a moving highlight");
        graphics.reset();
        bar.render(graphics, bounds, .5, false, 350);
        check(graphics.fills.equals(List.of(new RecordingGraphics.Fill(bounds, track),
                new RecordingGraphics.Fill(new UiRect(13, 17, 14, 11), fill))),
                "advancing time keeps determinate progress static without adding a moving segment");
        graphics.reset();
        bar.render(graphics, bounds, .5, true, 350);
        check(graphics.fills.size() == 2
                        && graphics.fills.getFirst().equals(new RecordingGraphics.Fill(bounds, track))
                        && graphics.fills.getLast().color() == highlight,
                "indeterminate progress draws the moving highlight segment inside the track");
        graphics.reset();
        bar.render(graphics, bounds, .5, true, 800, new MetricFont(), Component.literal("Ready to proceed"), text, true);
        check(graphics.fills.equals(List.of(new RecordingGraphics.Fill(bounds, track),
                new RecordingGraphics.Fill(new UiRect(13, 17, 27, 11), complete))),
                "completion fills the entire inset and stops the indeterminate highlight");
        check(graphics.texts.equals(List.of(new RecordingGraphics.Text("Rea…", 14, 18, text, false))),
                "progress label is truncated to the interior and centered on the track");
        graphics.reset();
        bar.setStyle(new UiProgressBar.Style(track, fill, 0xFF000000, highlight));
        bar.render(graphics, bounds, 0, false, 900, true);
        check(graphics.fills.getFirst().color() == 0xFF000000 && graphics.fills.getLast().color() == complete,
                "switching to a plain track preserves the explicit completion color");
    }

    private static void pageIndicator() {
        RecordingGraphics graphics = new RecordingGraphics();
        MetricFont font = new MetricFont();
        AtomicInteger total = new AtomicInteger(5);
        UiPaginationState pagination = new UiPaginationState(total::get);
        pagination.setPage(2);
        int color = 0xFF112233;
        UiPageIndicator.render(graphics, new UiRect(10, 20, 40, 15), font, color, pagination);
        check(graphics.texts.equals(List.of(new RecordingGraphics.Text("3 / 5", 15, 23, color, false)))
                && graphics.scissorCalls == 0, "default page indicator is one-based, centered, and unclipped when it fits");
        graphics.reset();
        total.set(1);
        UiPageIndicator.render(graphics, new UiRect(10, 20, 20, 7), font, color, pagination,
                (page, pages) -> Component.literal("Page " + page + " of " + pages));
        check(graphics.texts.getFirst().text().equals("Page 1 of 1")
                && graphics.scissorCalls == 1 && graphics.clips == 0, "formatter sees normalized page and overflow is clipped");
    }

    private static void clientActions() {
        check(Minecraft.getInstance() == null, "contract runs without a Minecraft client");
        UiActions.copyToClipboard("text");
        UiActions.playClickSound();
        UiActions.showActionBar(Component.literal("message"));
    }
}
