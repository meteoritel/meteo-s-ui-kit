package com.meteorite.meteosuikit.api.style;

import com.meteorite.meteosuikit.api.geometry.UiRect;
import net.minecraft.client.gui.GuiGraphics;

import java.util.Objects;

/** 为宿主的枚举和包装类型提供主题转发。 */
public final class UiStyles {
    private UiStyles() { }

    /** 包装指定主题，将查询和绘制转发给该主题。 */
    public static Forwarding forwarding(UiStyleSource delegate) {
        Objects.requireNonNull(delegate, "delegate");
        return () -> delegate;
    }

    /** 实现方只需提供当前委托主题。 */
    @FunctionalInterface
    public interface Forwarding extends UiStyleSource {
        /** 获取本次查询或绘制使用的主题。 */
        UiStyleSource delegate();

        @Override default long revision() { return delegate().revision(); }
        @Override default UiControlStyle controlStyle(UiControlRole role) { return delegate().controlStyle(role); }
        @Override default UiSliderSkin sliderSkin(UiSliderRole role) { return delegate().sliderSkin(role); }
        @Override default UiSurfaceSkin surfaceSkin(UiSurfaceRole role) { return delegate().surfaceSkin(role); }
        @Override default UiSurfaceStyle surfaces() { return delegate().surfaces(); }
        @Override default UiTextScheme textScheme() { return delegate().textScheme(); }
        @Override default UiTooltipSkin tooltipSkin() { return delegate().tooltipSkin(); }
        @Override default UiThemeMetrics metrics() { return delegate().metrics(); }
        @Override default UiControlSkin controlSkin(UiControlRole role) { return delegate().controlSkin(role); }
        @Override default int textColor(boolean enabled) { return delegate().textColor(enabled); }
        @Override default int secondaryTextColor() { return delegate().secondaryTextColor(); }
        @Override default int controlTextColor(UiControlRole role) { return delegate().controlTextColor(role); }
        @Override default int padding() { return delegate().padding(); }
        @Override default int rowHeight() { return delegate().rowHeight(); }
        @Override default int textOffset() { return delegate().textOffset(); }
        @Override default int headerHeight() { return delegate().headerHeight(); }
        @Override default int border() { return delegate().border(); }
        @Override default int selectMarkerWidth() { return delegate().selectMarkerWidth(); }
        @Override default void drawSurface(GuiGraphics graphics, UiRect rect, UiSurfaceRole role) {
            delegate().drawSurface(graphics, rect, role);
        }
        @Override default void drawSurface(GuiGraphics graphics, UiRect rect, UiSurfaceRole role, UiControlStyle.State state) {
            delegate().drawSurface(graphics, rect, role, state);
        }
        @Override default void drawWindow(GuiGraphics graphics, UiRect rect) { delegate().drawWindow(graphics, rect); }
        @Override default void drawInset(GuiGraphics graphics, UiRect rect) { delegate().drawInset(graphics, rect); }
        @Override default void drawHeader(GuiGraphics graphics, UiRect rect) { delegate().drawHeader(graphics, rect); }
        @Override default void drawDivider(GuiGraphics graphics, int x, int y, int width) {
            delegate().drawDivider(graphics, x, y, width);
        }
        @Override default void drawFocusOutline(GuiGraphics graphics, UiRect rect) { delegate().drawFocusOutline(graphics, rect); }
        @Override default void drawSelection(GuiGraphics graphics, UiRect rect) { delegate().drawSelection(graphics, rect); }
        @Override default void drawSelectMarker(GuiGraphics graphics, UiRect rect) { delegate().drawSelectMarker(graphics, rect); }
        @Override default void drawScrollTrack(GuiGraphics graphics, UiRect rect) { delegate().drawScrollTrack(graphics, rect); }
        @Override default void drawScrollThumb(GuiGraphics graphics, UiRect rect) { delegate().drawScrollThumb(graphics, rect); }
        @Override default void drawChip(GuiGraphics graphics, UiRect rect, boolean selected, boolean hovered) {
            delegate().drawChip(graphics, rect, selected, hovered);
        }
    }
}
