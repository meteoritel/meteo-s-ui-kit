package com.meteorite.meteosuikit.contract;

import com.meteorite.meteosuikit.api.control.UiModal;
import com.meteorite.meteosuikit.api.control.UiModalStack;
import com.meteorite.meteosuikit.api.control.UiScreen;
import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.meteosuikit.api.input.UiInputScope;
import com.meteorite.meteosuikit.api.input.UiInputTarget;
import com.meteorite.meteosuikit.api.input.UiPointer;
import com.meteorite.meteosuikit.api.render.UiRenderLayers;
import com.meteorite.meteosuikit.api.style.UiStyleSource;
import com.meteorite.meteosuikit.api.style.UiSurfaceRole;
import com.meteorite.meteosuikit.api.style.UiSurfaceSkin;
import com.meteorite.meteosuikit.api.style.UiThemes;
import com.mojang.blaze3d.platform.Window;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

final class ScreenModalContract extends ContractSupport {
    static void run() {
        ModalScreen screen = new ModalScreen();
        RecordingGraphics graphics = new RecordingGraphics();
        screen.render(graphics, 0, 0, 0);
        check(screen.active() == screen.page && !screen.hasModal(), "empty installed stack leaves the page active");

        List<String> closed = new ArrayList<>();
        UiModal under = screen.open("under", closed);
        UiModal over = screen.open("over", closed);
        check(screen.hasModal() && screen.active() == over.inputScope()
                && !under.inputScope().isActive() && !screen.page.isActive(), "push immediately selects only the top modal");
        check(screen.maskAlpha(new RecordingGraphics()) == 0, "new stack starts with a transparent mask");
        screen.phases.clear();
        screen.keyPressed(GLFW.GLFW_KEY_A, 0, 0);
        check(screen.phases.contains("under") && screen.phases.contains("over")
                && !screen.phases.contains("advance") && screen.maskAlpha(new RecordingGraphics()) == 0,
                "input prepares both modals and leaves frame animation untouched");

        screen.phases.clear();
        graphics.reset();
        screen.render(graphics, 0, 0, 0);
        check(screen.phases.equals(List.of("advance", "page", "under", "over", "layout", "render")),
                "screen frame drives modal preparation after the page and before layout");
        check(screen.viewport().scale() == .5 && screen.stack.bounds().equals(new UiRect(0, 0, 160, 120)),
                "installed stack uses the logical viewport under GUI scaling");
        int fullAlpha = screen.stackTheme.surfaces().modalDim() >>> 24;
        check(maskAlpha(graphics) == fullAlpha / UiModalStack.FADE_TICKS, "render advances fade by one tick");
        screen.window.setWidth(120);
        screen.render(new RecordingGraphics(), 0, 0, 0);
        check(screen.stack.bounds().equals(new UiRect(0, 0, 120, 120))
                && over.bounds().intersect(screen.stack.bounds()).equals(over.bounds()),
                "resize relayout keeps the upper modal within the new logical viewport");

        screen.stack.remove(over);
        check(screen.active() == under.inputScope(), "removing top modal restores the previous modal");
        screen.stack.remove(under);
        check(screen.active() == screen.page && !screen.hasModal(), "removing last modal restores the page");
        screen.open("one", closed);
        screen.open("two", closed);
        screen.removed();
        check(screen.stack.isEmpty() && screen.active() == null
                && closed.equals(List.of("over", "under", "two", "one")),
                "screen removal clears the installed stack top-down and leaves input detached");
    }

    private static int maskAlpha(RecordingGraphics graphics) {
        int index = graphics.fillDepths.indexOf((float) UiRenderLayers.MODAL_MASK);
        return index < 0 ? 0 : graphics.fills.get(index).color() >>> 24;
    }

    private static final class ModalScreen extends UiScreen {
        private final MetricFont metricFont = new MetricFont();
        private final List<String> phases = new ArrayList<>();
        private final UiInputScope page = new UiInputScope(new UiInputTarget() { });
        private final Window window = allocateWithoutConstructor(Window.class);
        private final UiStyleSource stackTheme = UiThemes.builder()
                .surface(UiSurfaceRole.WINDOW, UiSurfaceSkin.fill(0xFF102030)).build();
        private final UiModalStack stack = new UiModalStack(() -> stackTheme);

        ModalScreen() {
            super(Component.empty());
            minecraft = headlessMinecraft();
            window.setWidth(160);
            window.setHeight(120);
            window.setGuiScale(2);
            try {
                Field field = Minecraft.class.getDeclaredField("window");
                field.setAccessible(true);
                field.set(minecraft, window);
            } catch (ReflectiveOperationException failure) {
                throw new AssertionError(failure);
            }
            installModalStack(stack);
        }

        UiModal open(String name, List<String> closed) {
            UiModal modal = UiModal.create(() -> stackTheme, metricFont).preferredWidth(140)
                    .content((graphics, font, bounds, pointer) -> { }, 30).onClosed(() -> closed.add(name));
            modal.onPrepare(() -> phases.add(name));
            return stack.push(modal);
        }

        UiInputScope active() { return inputRouter().active(); }
        boolean hasModal() { return hasActiveModal(); }
        int maskAlpha(RecordingGraphics graphics) {
            stack.render(graphics, metricFont, UiPointer.at(0, 0));
            return ScreenModalContract.maskAlpha(graphics);
        }

        @Override protected int minimumUiWidth() { return 120; }
        @Override protected int minimumUiHeight() { return 90; }
        @Override protected UiInputScope inputScope() { return page; }
        @Override protected void prepareUi() { phases.add("page"); }
        @Override protected void layoutUi() { phases.add("layout"); }
        @Override protected void advanceUiFrame() { phases.add("advance"); }
        @Override protected void renderUi(GuiGraphics graphics, int x, int y, float delta) {
            phases.add("render");
            stack.render(graphics, metricFont, UiPointer.at(x, y));
        }
    }
}
