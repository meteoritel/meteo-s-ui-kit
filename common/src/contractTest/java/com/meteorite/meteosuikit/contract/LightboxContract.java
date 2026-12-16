package com.meteorite.meteosuikit.contract;

import com.meteorite.meteosuikit.api.control.UiDocumentLightboxContent;
import com.meteorite.meteosuikit.api.control.UiIconLightboxContent;
import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.meteosuikit.api.input.UiInputContext;
import com.meteorite.meteosuikit.api.input.UiInteractionSession;
import com.meteorite.meteosuikit.api.layout.UiLayoutSource;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import com.meteorite.meteosuikit.api.control.UiLightbox;
import com.meteorite.meteosuikit.api.input.UiFocusTarget;
import com.meteorite.meteosuikit.api.input.UiInputRouter;
import com.meteorite.meteosuikit.api.input.UiPointer;
import com.meteorite.meteosuikit.api.layout.UiLayoutNode;
import com.meteorite.meteosuikit.api.render.UiIcon;
import com.meteorite.meteosuikit.api.render.UiNineSlice;
import com.meteorite.meteosuikit.api.style.UiControlRole;
import com.meteorite.meteosuikit.api.style.UiMinecraftTheme;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** 从真实布局与焦点出口验证灯箱，不依赖 GPU。 */
final class LightboxContract extends ContractSupport {
    static void run() {
        UiLightbox.Labels labels = new UiLightbox.Labels() {
            public Component close() { return Component.literal("close"); }
            public Component zoomIn() { return Component.literal("in"); }
            public Component zoomOut() { return Component.literal("out"); }
            public Component fit() { return Component.literal("fit"); }
            public Component previous() { return Component.literal("previous"); }
            public Component next() { return Component.literal("next"); }
            public Component position(int index, int total) { return Component.literal(index + "/" + total); }
            public Component panLock() { return Component.literal("lock"); }
            public Component panUnlock() { return Component.literal("unlock"); }
        };
        UiLightbox box = new UiLightbox(labels, new UiIconLightboxContent(
                new UiIcon.Rendered(64, 64, (graphics, rect) -> {}), () -> UiMinecraftTheme.INSTANCE), () -> {});
        MetricFont font = new MetricFont();
        for (boolean surface : List.of(false, true)) {
            box.setSurface(surface ? new UiNineSlice(ResourceLocation.withDefaultNamespace("test"), 16, 4) : null);
            for (boolean lock : List.of(false, true)) {
                box.setPanLockControlVisible(lock);
                for (boolean gallery : List.of(false, true)) {
                    box.setGallery(gallery ? new UiLightbox.Gallery() {
                        public int index() { return 0; }
                        public int total() { return 3; }
                        public void navigate(int delta) { }
                    } : null);
                    for (int width : List.of(320, 160, 100)) {
                        box.prepare(font, width, 180);
                        List<UiLayoutNode> controls = box.layoutNodes().getFirst().children().stream()
                                .filter(node -> node.kind() == UiLayoutNode.Kind.CONTROL && node.visible()).toList();
                        check(controls.stream().anyMatch(node -> node.text().getString().equals("close")), "close reachable");
                        check(controls.stream().anyMatch(node -> node.text().getString().equals("fit")), "fit reachable");
                        for (int i = 0; i < controls.size(); i++) {
                            UiLayoutNode node = controls.get(i);
                            check(node.rect().x() >= 0 && node.rect().right() <= width, "control within viewport");
                            check(box.hitTest(node.rect().x() + 1, node.rect().y() + 1).owns(node.target()), "layout and hit share target");
                            for (int j = i + 1; j < controls.size(); j++) {
                                var intersection = node.rect().intersect(controls.get(j).rect());
                                check(intersection.width() == 0 || intersection.height() == 0, "controls do not overlap");
                            }
                        }
                        List<UiFocusTarget> focus = new ArrayList<>();
                        box.addFocusTargets(focus::add);
                        List<String> names = focus.stream().map(target -> target.accessibleName().getString()).toList();
                        List<String> expected = new ArrayList<>(List.of("close"));
                        if (gallery) expected.addAll(List.of("previous", "next"));
                        expected.addAll(List.of("out", "in"));
                        if (lock) expected.add("lock");
                        expected.add("fit");
                        check(names.equals(expected), "semantic Tab order survives narrow layout");
                    }
                }
            }
        }
        box.setPanLocked(true);
        box.invalidateResources();
        box.prepare(font, 320, 180);
        check(box.layoutNodes().getFirst().children().stream().anyMatch(node -> node.text().getString().equals("unlock")),
                "lock label follows current state after invalidation");
        check(box.layoutNodes().getFirst().children().getFirst().children().isEmpty(), "icon has no layout source");
        contentSnapshots(box, font);
        box.onClosed();
        options(labels, font);
    }

    private static void contentSnapshots(UiLightbox box, MetricFont font) {
        var document = new UiDocumentLightboxContent(new CountingMeasurer(), () -> UiMinecraftTheme.INSTANCE,
                Component.literal("document"));
        document.setContent(List.of(row("read", () -> { })));
        box.setContent(document);
        check(box.layoutNodes().isEmpty(), "queries do not prepare replaced content");
        box.prepare(font, 320, 180);
        var viewport = box.layoutNodes().getFirst().children().getFirst();
        var frame = viewport.children().getFirst();
        var row = frame.children().getFirst();
        check(frame.target() == document && row.target() == null && row.key().isEmpty(),
                "only the document frame owns input");
        check(row.visibleRect().intersect(viewport.rect()).equals(row.visibleRect()), "document row is clipped");

        var canvas = new Canvas();
        box.setContent(canvas);
        box.prepare(font, 320, 180);
        canvas.ready = true;
        var snapshot = box.layoutNodes().getFirst().children().getFirst().children().getFirst();
        check(snapshot.target() == canvas && snapshot.visibleRect().equals(box.viewport())
                && !snapshot.rect().equals(snapshot.visibleRect()), "viewport clips the custom source and keeps identity");
        check(canvas.fits == 0, "reading a snapshot cannot trigger deferred fit");
    }

    private static final class Canvas implements UiLightbox.Content, UiLayoutSource {
        private boolean ready;
        private int fits;

        @Override public List<UiLayoutNode> layoutNodes() {
            var bounds = new UiRect(0, 0, 640, 360);
            return List.of(new UiLayoutNode(UiLayoutNode.Kind.CONTROL, bounds, Component.empty(),
                    0, UiLayoutNode.UNMEASURED, true, true, List.of()).identified("canvas", this));
        }
        @Override public int contentWidth() { return ready ? 640 : 0; }
        @Override public int contentHeight() { return ready ? 360 : 0; }
        @Override public void setViewport(UiRect viewport) { }
        @Override public void render(GuiGraphics graphics, Font font, UiPointer pointer) { }
        @Override public boolean zoom(double amount, double x, double y) { return false; }
        @Override public boolean zoomBy(int direction) { return false; }
        @Override public void fit() { fits++; }
        @Override public boolean panBy(double dx, double dy) { return false; }
        @Override public boolean mousePressed(UiInputContext context) { return false; }
        @Override public boolean mouseReleased(UiInputContext context) { return false; }
        @Override public int zoomPercent() { return 100; }
        @Override public Component placeholder() { return null; }
        @Override public void interactionEnded(UiInteractionSession.EndReason reason) { }
    }

    private static void options(UiLightbox.Labels labels, MetricFont font) {
        AtomicInteger closeRequests = new AtomicInteger();
        AtomicInteger iconPaints = new AtomicInteger();
        var icons = new HashMap<String, UiIcon>();
        UiIcon closeIcon = new UiIcon.Rendered(8, 8, (graphics, bounds) -> iconPaints.incrementAndGet());
        icons.put("close", closeIcon);
        int textColor = 0xFFBB8844;
        int maskColor = 0x99112233;
        var style = UiMinecraftTheme.INSTANCE.controlStyle(UiControlRole.SECONDARY);
        var builder = UiLightbox.Options.builder().theme(() -> UiMinecraftTheme.INSTANCE)
                .style(style).textColor(textColor).maskColor(maskColor).icons(icons)
                .barHint(Component.literal("Caption")).panLocked(true).panLockControlVisible(true)
                .maskClickCloses(false);
        UiLightbox.Options options = builder.build();
        icons.clear();
        builder.panLocked(false);
        check(options.icons().get("close") == closeIcon && options.panLocked(),
                "options snapshot icon mappings and builder values");

        UiLightbox box = new UiLightbox(labels, new UiIconLightboxContent(
                new UiIcon.Rendered(32, 32, (graphics, bounds) -> { }), () -> UiMinecraftTheme.INSTANCE),
                closeRequests::incrementAndGet, options);
        box.setText(Component.literal("Title"), Component.empty());
        box.prepare(font, 480, 240);
        check(box.isPanLocked() && box.layoutNodes().getFirst().children().stream()
                .anyMatch(node -> node.text().getString().equals("unlock")), "constructor applies pan lock and control visibility");
        RecordingGraphics graphics = new RecordingGraphics();
        box.render(graphics, font, UiPointer.at(0, 0), 0);
        check(iconPaints.get() == 1 && graphics.fills.stream().anyMatch(fill -> fill.color() == maskColor)
                && graphics.texts.stream().anyMatch(text -> text.text().equals("Title") && text.color() == textColor)
                && graphics.texts.stream().anyMatch(text -> text.text().equals("Caption") && text.color() == textColor),
                "options apply copied icons, mask, bar hint, and explicit text color");

        UiInputRouter router = new UiInputRouter();
        var scope = box.inputScope();
        router.select(scope);
        router.mousePressed(at(scope, 0, 0));
        router.mouseReleased(at(scope, 0, 0));
        check(closeRequests.get() == 0, "disabled mask close consumes the outside click");
        box.apply(UiLightbox.Options.builder().maskClickCloses(true).build());
        router.mousePressed(at(scope, 0, 0));
        router.mouseReleased(at(scope, 0, 0));
        check(closeRequests.get() == 1 && box.isPanLocked(),
                "partial options enable mask close and retain pan lock");
        router.close();
        box.onClosed();
    }
}
