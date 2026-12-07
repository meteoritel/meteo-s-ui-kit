package com.meteorite.meteosuikit.contract;

import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.meteosuikit.api.render.UiIcon;
import com.meteorite.meteosuikit.api.render.UiIconSheet;
import com.meteorite.meteosuikit.api.render.UiNineSlice;
import com.meteorite.meteosuikit.api.render.UiPixelShapes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

final class RenderContract extends ContractSupport {
    private static final ResourceLocation ATLAS = ResourceLocation.withDefaultNamespace("textures/block/stone.png");

    private enum Cell { END, START }

    static void run() {
        iconSheet();
        nineSlice();
        pixelShapes();
    }

    private static void iconSheet() {
        UiIconSheet sheet = new UiIconSheet(ATLAS, 6, 8, 3, 2);
        UiIcon.Sprite fromEnd = new UiIcon.Sprite(ATLAS, 21, 19, 6, 8, 64, 32);
        check(sheet.cell(1, 2, 9, 11, 64, 32).equals(fromEnd),
                "sub-atlas applies the grid origin and normalizes against the full texture");
        var registry = sheet.registry(Cell.class, cell -> cell == Cell.END ? 1 : 0,
                cell -> cell == Cell.END ? 2 : 0, 9, 11, 64, 32);
        check(List.copyOf(registry.keySet()).equals(List.of(Cell.END, Cell.START))
                && registry.get(Cell.END).equals(fromEnd)
                && registry.get(Cell.START).equals(new UiIcon.Sprite(ATLAS, 9, 11, 6, 8, 64, 32)),
                "registry applies the sub-atlas to each enum cell in declaration order");
        check(sheet.registry(Cell.class, cell -> 1, cell -> 2).get(Cell.START)
                .equals(new UiIcon.Sprite(ATLAS, 12, 8, 6, 8, 18, 16)), "whole atlas still derives texture size from the grid");
        try {
            registry.remove(Cell.END);
            throw new AssertionError("registry should be immutable");
        } catch (UnsupportedOperationException expected) {
            check(registry.get(Cell.END).equals(fromEnd), "failed mutation preserves the mapping");
        }
        try {
            sheet.cell(0, 0, 50, 11, 64, 32);
            throw new AssertionError("sub-atlas extending outside the texture should be rejected");
        } catch (IllegalArgumentException expected) {
            // 即使请求的单元格本身放得下，也要校验完整网格所在区域。
        }
    }

    private static void nineSlice() {
        UiNineSlice slice = new UiNineSlice(ATLAS, 4, 6, 12, 2, 64, 32);
        UiRect bounds = new UiRect(10, 20, 17, 11);
        record Quad(UiRect destination, UiRect source) { }
        List<Quad> quads = new ArrayList<>();
        RecordingGraphics graphics = new RecordingGraphics() {
            @Override public void blit(ResourceLocation texture, int x, int y, int width, int height,
                                       float u, float v, int sourceWidth, int sourceHeight, int sheetWidth, int sheetHeight) {
                check(texture.equals(ATLAS) && sheetWidth == 64 && sheetHeight == 32, "quads keep the atlas texture and dimensions");
                quads.add(new Quad(new UiRect(x, y, width, height), new UiRect((int) u, (int) v, sourceWidth, sourceHeight)));
            }
        };
        slice.render(graphics, bounds);
        check(quads.size() == 9
                && quads.getFirst().equals(new Quad(new UiRect(10, 20, 2, 2), new UiRect(4, 6, 2, 2)))
                && quads.get(4).equals(new Quad(new UiRect(12, 22, 13, 7), new UiRect(6, 8, 8, 8)))
                && quads.getLast().equals(new Quad(new UiRect(25, 29, 2, 2), new UiRect(14, 16, 2, 2))),
                "nine-slice geometry preserves corners and stretches the center");

        // 混合使用原生 GL。先验证已有批次在触及 GL 状态前提交。
        RuntimeException flushFailure = new IllegalStateException("pending batch");
        RecordingGraphics beforeBlend = new RecordingGraphics() {
            @Override public void flush() { throw flushFailure; }
        };
        try {
            slice.renderBlended(beforeBlend, bounds);
            throw new AssertionError("pre-blend flush should run");
        } catch (IllegalStateException actual) {
            check(actual == flushFailure, "blended rendering submits the pending batch before changing GL state");
        }
    }

    private static void pixelShapes() {
        RecordingGraphics graphics = new RecordingGraphics();
        UiRect chip = new UiRect(10, 20, 24, 15);
        int border = 0xFF445566;
        int fill = 0xFF112233;
        UiPixelShapes.drawRoundedOutline(graphics, chip, border);
        check(graphics.fills.size() == 4 && colorAt(graphics, 11, 20) == border
                && colorAt(graphics, 10, 21) == border && colorAt(graphics, 10, 20) == 0
                && colorAt(graphics, 11, 21) == 0, "rounded outline leaves corner and interior pixels empty");
        graphics.reset();
        UiPixelShapes.drawTagChip(graphics, chip, fill, border);
        check(colorAt(graphics, 10, 20) == 0 && colorAt(graphics, 10, 21) == border
                && colorAt(graphics, 11, 21) == fill, "tag chip fills the interior and paints a cut-corner border over it");
        graphics.reset();
        UiRect tiny = new UiRect(2, 3, 2, 4);
        UiPixelShapes.drawRoundedOutline(graphics, tiny, border);
        check(graphics.fills.equals(List.of(new RecordingGraphics.Fill(tiny, border))), "small outline fills its box");
        graphics.reset();
        UiPixelShapes.drawAccentStripe(graphics, chip, 2, border);
        UiPixelShapes.drawAccentStripe(graphics, tiny, 9, fill);
        check(graphics.fills.equals(List.of(new RecordingGraphics.Fill(new UiRect(10, 20, 2, 15), border),
                new RecordingGraphics.Fill(tiny, fill))), "accent stripe starts at the left edge and clamps to its box");
        graphics.reset();
        UiPixelShapes.drawCountBadge(graphics, new MetricFont(), chip, Component.literal("12"), border, fill);
        check(graphics.texts.equals(List.of(new RecordingGraphics.Text("12", 16, 23, border, false)))
                && colorAt(graphics, 10, 20) == 0 && colorAt(graphics, 11, 21) == fill,
                "count badge centers flat text on its filled chip");
    }

    private static int colorAt(RecordingGraphics graphics, int x, int y) {
        for (var fill : graphics.fills.reversed()) {
            if (fill.rect().contains(x, y)) return fill.color();
        }
        return 0;
    }
}
