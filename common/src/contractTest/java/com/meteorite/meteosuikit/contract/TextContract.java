package com.meteorite.meteosuikit.contract;

import com.meteorite.meteosuikit.api.control.UiTextInput;
import com.meteorite.meteosuikit.api.input.UiInputRouter;
import com.meteorite.meteosuikit.api.input.UiInputScope;
import com.meteorite.meteosuikit.api.input.UiPointer;
import com.meteorite.meteosuikit.api.style.UiMinecraftTheme;
import com.meteorite.meteosuikit.api.style.UiStyleSource;
import com.meteorite.meteosuikit.api.style.UiThemeContext;
import com.meteorite.meteosuikit.api.style.UiThemes;
import com.meteorite.meteosuikit.api.text.TextScroll;
import com.meteorite.meteosuikit.api.text.UiTextEditSession;
import com.meteorite.meteosuikit.api.text.UiTextMetrics;
import java.util.List;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

final class TextContract extends ContractSupport {
    static void flatSingleLine() {
        MetricFont font=new MetricFont();RecordingGraphics graphics=new RecordingGraphics();
        UiThemeContext<UiStyleSource> context=new UiThemeContext<>(UiMinecraftTheme.INSTANCE);
        UiTextInput input=new UiTextInput(context::current,font,Component.literal("hint"));input.setBounds(10,10,48,20);
        input.render(graphics,font,UiPointer.at(0,0));check(graphics.texts.size()==1&&!graphics.texts.getFirst().shadow(),"placeholder is flat");
        check(graphics.texts.getFirst().color()==context.current().surfaces().disabledText(),"placeholder uses theme");graphics.reset();
        input.setValue("abcdefghijklmnop");input.moveCursorToStart();input.render(graphics,font,UiPointer.at(0,0));
        check(graphics.texts.getFirst().x()==13&&graphics.texts.stream().noneMatch(RecordingGraphics.Text::shadow),"flat text starts at shared viewport");graphics.reset();
        UiInputScope scope=new UiInputScope(input);UiInputRouter router=new UiInputRouter();router.select(scope);scope.refreshFocus();
        router.mousePressed(at(scope,25,18));router.mouseReleased(at(scope,25,18));input.charTyped('X',0);check(input.value().equals("abXcdefghijklmnop"),"pointer position edits visible character");
        input.keyPressed(GLFW.GLFW_KEY_Z,0,GLFW.GLFW_MOD_CONTROL);check(input.value().equals("abcdefghijklmnop"),"local undo survives renderer");
        input.keyPressed(GLFW.GLFW_KEY_Y,0,GLFW.GLFW_MOD_CONTROL);check(input.value().equals("abXcdefghijklmnop"),"local redo survives renderer");
        input.selectAll();input.charTyped('Q',0);check(input.value().equals("Q"),"selection replacement uses original model");
        input.setValue("a\uD83D\uDE00b").moveCursorToStart();router.mousePressed(at(scope,25,18));router.mouseReleased(at(scope,25,18));input.charTyped('X',0);
        check(input.value().equals("a\uD83D\uDE00Xb"),"pointer preserves surrogate boundary");
        input.setValue("\u05D0\u05D1\u05D2").moveCursorToStart();graphics.reset();input.render(graphics,font,UiPointer.at(0,0));
        check(graphics.texts.getFirst().text().equals("\u05D2\u05D1\u05D0"),"RTL visual order");
        router.mousePressed(at(scope,13,18));router.mouseReleased(at(scope,13,18));input.charTyped('X',0);check(input.value().equals("\u05D0\u05D1\u05D2X"),"RTL left edge seeks logical end");
        input.setValue("abcdefghijklmnop");input.selectAll();graphics.reset();input.render(graphics,font,UiPointer.at(0,0));check(graphics.texts.getFirst().x()<13,"long text scrolls to visible caret");
        input.setBounds(10,10,200,20);graphics.reset();input.render(graphics,font,UiPointer.at(0,0));check(graphics.texts.getFirst().x()==13,"resize reveals full text");
        UiStyleSource recolored=UiThemes.builder(UiMinecraftTheme.INSTANCE).colors(colors->colors.withInput(colors.inputFill(),colors.inputBorder(),0xFF123456)).build();
        context.setTheme(recolored);graphics.reset();input.render(graphics,font,UiPointer.at(0,0));check(graphics.texts.getFirst().color()==0xFF123456&&input.value().equals("abcdefghijklmnop"),"theme updates color without losing draft");
        input.setEnabled(false);graphics.reset();input.render(graphics,font,UiPointer.at(0,0));check(graphics.texts.getFirst().color()==recolored.surfaces().disabledText(),"disabled text follows theme");graphics.reset();router.close();
    }
    static void run() {
        flatSingleLine();
        var mixed = new UiTextEditSession.Snapshot("a\uD83D\uDE00\u05D0", 2, 4);
        check(mixed.cursor() == 1 && mixed.anchor() == 4, "saved UTF-16 selection snaps inside a surrogate pair");
        ellipsis();
        metrics();
    }

    private static void ellipsis() {
        MetricFont font = new MetricFont();
        String text = "abcdef";
        check(TextScroll.trimToWidth(font, text, 24).equals("a..."), "three-argument trimming retains ASCII dots");
        check(TextScroll.trimToWidth(font, text, 18).equals("abc"), "legacy exact suffix width uses plain prefix");
        check(TextScroll.trimToWidth(font, text, 24, "~").equals("abc~"), "custom suffix gets its own width");
        check(TextScroll.trimToWidth(font, text, 6, ">>").equals("a"), "oversize suffix falls back to prefix");
        check(TextScroll.trimToWidth(font, text, 0, "~").isEmpty(), "zero width trims to empty");
        check(TextScroll.trimToWidth(font, text, 36, "~").equals(text), "text fitting the viewport keeps its suffix-free form");

        int color = 0xFF123456;
        RecordingGraphics graphics = new RecordingGraphics();
        TextScroll.drawWithEllipsis(graphics, font, text, 10, 20, 27, color, false, 0, true);
        check(graphics.texts.equals(List.of(new RecordingGraphics.Text("abc…", 11, 20, color, false)))
                && graphics.scissorCalls == 0, "stationary default ellipsis is centered using the fitted width");
        graphics.reset();
        TextScroll.drawWithEllipsis(graphics, font, text, 36, 10, 20, 27, color, false, 0, false, ">");
        check(graphics.texts.equals(List.of(new RecordingGraphics.Text("abc>", 10, 20, color, false))),
                "measured-width overload draws custom suffix");
        graphics.reset();
        TextScroll.drawWithEllipsis(graphics, font, text, 10, 20, 27, color, true, 80, true);
        check(graphics.texts.getFirst().text().equals(text) && graphics.scissorCalls == 1 && graphics.clips == 0,
                "hovering draws the full text through a balanced scroll clip");
    }

    private static void metrics() {
        UiTextMetrics metrics = new UiTextMetrics();
        MetricFont font = new MetricFont();
        String text = "abcdef";
        var measured = metrics.measure(font, text);
        var fitted = metrics.fit(text, 24, font, "~");
        check(measured.equals(new UiTextMetrics.Measured(text, 36))
                && fitted.equals(new UiTextMetrics.Measured("abc~", 24)), "cache returns text and pixel widths");
        check(metrics.measure(font, text) == measured && metrics.fit(text, 24, font, "~") == fitted
                && metrics.fit(text, 24, font).text().equals("abc…"), "cache reuses results and keys fitting by suffix");

        MetricFont replacement = new MetricFont();
        var newMeasure = metrics.measure(replacement, text);
        var newFit = metrics.fit(text, 24, replacement, "~");
        check(newMeasure != measured && newFit != fitted, "font identity invalidates both caches");

        Language previous = Language.getInstance();
        Language.inject(new Language() {
            @Override public String getOrDefault(String key, String fallback) { return previous.getOrDefault(key, fallback); }
            @Override public boolean has(String key) { return previous.has(key); }
            @Override public boolean isDefaultRightToLeft() { return previous.isDefaultRightToLeft(); }
            @Override public FormattedCharSequence getVisualOrder(FormattedText value) { return previous.getVisualOrder(value); }
        });
        try {
            metrics.beginFrame(replacement);
            var localizedMeasure = metrics.measure(replacement, text);
            var localizedFit = metrics.fit(text, 24, replacement, "~");
            check(localizedMeasure != newMeasure && localizedFit != newFit, "language identity invalidates both caches");
            metrics.clear();
            check(metrics.measure(replacement, text) != localizedMeasure
                    && metrics.fit(text, 24, replacement, "~") != localizedFit,
                    "explicit clear invalidates both caches with unchanged font and language");
        } finally {
            Language.inject(previous);
        }
    }
}
