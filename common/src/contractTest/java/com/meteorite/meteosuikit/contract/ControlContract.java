package com.meteorite.meteosuikit.contract;

import com.meteorite.meteosuikit.api.control.UiActions;
import com.meteorite.meteosuikit.api.control.UiControls;
import com.meteorite.meteosuikit.api.control.UiPageIndicator;
import com.meteorite.meteosuikit.api.control.UiPaginationState;
import com.meteorite.meteosuikit.api.control.UiProgressBar;
import com.meteorite.meteosuikit.api.geometry.UiRect;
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
        progress();
        pageIndicator();
        clientActions();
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
