package com.meteorite.meteosuikit.api.control;

import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.meteosuikit.api.input.UiAction;
import com.meteorite.meteosuikit.api.input.UiPointerHit;
import com.meteorite.meteosuikit.api.render.UiIcon;
import com.meteorite.meteosuikit.api.style.UiControlRole;
import com.meteorite.meteosuikit.api.style.UiStyleSource;
import com.meteorite.meteosuikit.api.text.UiLabelPresentation;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/** 一次配置主题、矩形和内容的可聚焦控件工厂。 */
public final class UiControls {
    private UiControls() { }

    /** 创建带文字和可选动作的按钮。 */
    public static UiControl button(Supplier<? extends UiStyleSource> theme, UiControlRole role, UiRect bounds,
                                   Font font, Component label, @Nullable UiAction action) {
        return button(theme, role, bounds, font, label, null, List.of(), action);
    }

    /** 创建带标签、可选图标及纯文本提示的按钮。 */
    public static UiControl button(Supplier<? extends UiStyleSource> theme, UiControlRole role, UiRect bounds,
                                   Font font, Component label, @Nullable UiIcon icon,
                                   List<Component> tooltip, @Nullable UiAction action) {
        return button(theme, role, bounds, font, label, icon, tooltip, null, action);
    }

    /** 创建按钮。富提示优先呈现，提示行可为空。 */
    public static UiControl button(Supplier<? extends UiStyleSource> theme, UiControlRole role, UiRect bounds,
                                   Font font, Component label, @Nullable UiIcon icon, List<Component> tooltip,
                                   @Nullable UiPointerHit.Tooltip presentation, @Nullable UiAction action) {
        UiControl control = new UiControl();
        initialize(control, theme, role, bounds);
        control.configure(font, label, icon, tooltip, action);
        control.setTooltipPresentation(presentation);
        return control;
    }

    /** 创建图标按钮，以非空的首行提示作为默认可读名称。 */
    public static UiControl iconButton(Supplier<? extends UiStyleSource> theme, UiControlRole role, UiRect bounds,
                                       Font font, @Nullable UiIcon icon, List<Component> tooltip,
                                       @Nullable UiAction action) {
        return iconButton(theme, role, bounds, font, icon, tooltip, null, action);
    }

    /** 创建带富提示的图标按钮，首行提示仍可提供默认可读名称。 */
    public static UiControl iconButton(Supplier<? extends UiStyleSource> theme, UiControlRole role, UiRect bounds,
                                       Font font, @Nullable UiIcon icon, List<Component> tooltip,
                                       @Nullable UiPointerHit.Tooltip presentation, @Nullable UiAction action) {
        return button(theme, role, bounds, font, Component.empty(), icon, tooltip, presentation, action);
    }

    /** 配置已有控件的图标与纯文本提示，沿用显式可读名称。 */
    public static void configureIcon(UiControl control, Font font, @Nullable UiIcon icon,
                                     List<Component> tooltip, @Nullable UiAction action) {
        configureIcon(control, font, icon, tooltip, null, action);
    }

    /** 配置已有控件的图标与提示。首行提示可提供默认可读名称。 */
    public static void configureIcon(UiControl control, Font font, @Nullable UiIcon icon,
                                     List<Component> tooltip, @Nullable UiPointerHit.Tooltip presentation,
                                     @Nullable UiAction action) {
        control.configure(font, Component.empty(), icon, tooltip, action);
        control.setTooltipPresentation(presentation);
    }

    /** 创建只绘制主题焦点轮廓的热点，可读名称默认取首行提示。 */
    public static UiControl hotspot(Supplier<? extends UiStyleSource> theme, UiControlRole role, UiRect bounds,
                                    Font font, @Nullable Component accessibleName, List<Component> tooltip,
                                    @Nullable UiAction action) {
        return hotspot(theme, role, bounds, font, accessibleName, tooltip, null, action);
    }

    /** 创建支持富提示的热点，可读名称用于焦点与旁白。 */
    public static UiControl hotspot(Supplier<? extends UiStyleSource> theme, UiControlRole role, UiRect bounds,
                                    Font font, @Nullable Component accessibleName, List<Component> tooltip,
                                    @Nullable UiPointerHit.Tooltip presentation, @Nullable UiAction action) {
        UiControl control = new UiControl(new UiLabelPresentation(), false);
        initialize(control, theme, role, bounds);
        configureIcon(control, font, null, tooltip, presentation, action);
        control.setAccessibleName(accessibleName);
        return control;
    }

    private static void initialize(UiControl control, Supplier<? extends UiStyleSource> theme, UiControlRole role,
                                   UiRect bounds) {
        control.setTheme(theme, role);
        control.setBounds(bounds.x(), bounds.y(), bounds.width(), bounds.height());
        control.setFocusable(true);
    }
}
