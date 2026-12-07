package com.meteorite.meteosuikit.contract;

import com.meteorite.meteosuikit.api.control.UiControl;
import com.meteorite.meteosuikit.api.control.UiControlGroup;
import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.meteosuikit.api.style.UiControlRole;
import com.meteorite.meteosuikit.api.style.UiControlStyle;
import com.meteorite.meteosuikit.api.style.UiMinecraftTheme;
import com.meteorite.meteosuikit.api.style.UiStyleSource;
import com.meteorite.meteosuikit.api.style.UiStyles;
import com.meteorite.meteosuikit.api.style.UiSurfaceRole;
import com.meteorite.meteosuikit.api.style.UiTextScheme;
import com.meteorite.meteosuikit.api.style.UiThemes;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

final class ThemeContract extends ContractSupport {
    static void theme() {
        UiControlGroup group = new UiControlGroup();
        UiControlStyle a = new UiControlStyle(1,2,3,4,5,6,7,8);
        UiControlStyle b = new UiControlStyle(11,12,13,14,15,16,17,18);
        UiStyleSource theme = UiThemes.builder(UiMinecraftTheme.INSTANCE).control(UiControlRole.SECONDARY, skin -> skin.withStyle(b)).build();
        group.beginUpdate(); UiControl old = group.obtain("old"); group.endUpdate();
        group.setStyle(a); group.setTheme(() -> theme);
        group.beginUpdate(); check(group.obtain("old")==old,"key reuse"); UiControl fresh = group.obtain("new"); group.endUpdate();
        check(group.style()==a && old.style()==a && fresh.style()==a,"theme preserves group override for old/new/reused");
        old.setSkin(theme.controlSkin(UiControlRole.SECONDARY));
        old.setStyle(a); old.clearStyleOverride(); check(old.style().equals(b),"clear style preserves explicit skin");
        group.setStyle(a); group.clearStyleOverride();
        check(group.style().equals(b) && old.style().equals(b) && fresh.style().equals(b),"group clear broadcasts and clears defaults");
        old.clearSkinOverride(); check(old.style().equals(b),"clear skin returns to root");
    }
    private static void forwarding() {
        UiStyleSource base = new UiStyles.Forwarding() {
            @Override public UiStyleSource delegate() { return UiMinecraftTheme.INSTANCE; }
            @Override public long revision() { return 7; }
            @Override public void drawHeader(GuiGraphics graphics, UiRect rect) {
                graphics.fill(rect.x(), rect.y(), rect.right(), rect.bottom(), 0xFFAABBCC);
            }
        };
        UiStyles.Forwarding forwarding = UiStyles.forwarding(base);
        check(forwarding.delegate() == base && forwarding.revision() == 7, "wrapper forwards identity and revision");
        check(forwarding.surfaceSkin(UiSurfaceRole.HEADER) == base.surfaceSkin(UiSurfaceRole.HEADER)
                && forwarding.metrics() == base.metrics() && forwarding.tooltipSkin() == base.tooltipSkin(),
                "wrapper forwards theme definitions");
        UiRect bounds = new UiRect(3, 4, 30, 10);
        RecordingGraphics graphics = new RecordingGraphics();
        forwarding.drawHeader(graphics, bounds);
        check(graphics.fills.equals(List.of(new RecordingGraphics.Fill(bounds, 0xFFAABBCC))),
                "wrapper keeps custom drawing overrides");

        check(base.textScheme().body() == base.surfaces().text()
                && base.textScheme().accent() == UiTextScheme.DARK.accent(),
                "Minecraft theme exposes vanilla body text and the dark palette accent");
        var builder = UiThemes.builder(forwarding).textScheme(UiTextScheme.PARCHMENT);
        UiStyleSource light = builder.build();
        check(builder.textScheme(UiTextScheme.DARK).build().textScheme() == UiTextScheme.DARK
                && UiStyles.forwarding(light).textScheme() == UiTextScheme.PARCHMENT
                && UiThemes.builder(light).build().textScheme() == UiTextScheme.PARCHMENT,
                "builder snapshots the explicit or inherited text scheme");
        check(light.surfaces() == base.surfaces(), "text scheme can be chosen independently of surface colors");
    }

    private static void memberRoles() {
        UiControlGroup group = new UiControlGroup();
        group.beginUpdate();
        UiControl primary = group.obtain("save", UiControlRole.PRIMARY);
        UiControl secondary = group.obtain("cancel");
        group.endUpdate();
        UiControlStyle replacement = new UiControlStyle(11, 12, 13, 14, 15, 16, 17, 18);
        UiStyleSource next = UiThemes.builder()
                .control(UiControlRole.PRIMARY, skin -> skin.withStyle(replacement)).build();
        group.setTheme(() -> next);
        check(primary.style() == replacement && secondary.style().equals(next.controlStyle(UiControlRole.SECONDARY)),
                "theme publication updates each member through its role");
        group.beginUpdate();
        check(group.obtain("save") == primary && primary.style() == replacement,
                "key-only reuse preserves an existing role");
        check(group.obtain("cancel", UiControlRole.PRIMARY) == secondary && secondary.style() == replacement,
                "explicit role change reuses the control");
        check(group.obtain("apply", UiControlRole.PRIMARY).style() == replacement,
                "new members resolve requested roles through the current group theme");
        group.endUpdate();
    }

    static void run() { theme(); forwarding(); memberRoles(); }
}
