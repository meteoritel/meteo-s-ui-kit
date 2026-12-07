package com.meteorite.meteosuikit.api.control;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** 在客户端线程调用的原版界面动作。 */
public final class UiActions {
    private UiActions() { }

    /** 将文本写入剪贴板。客户端键盘处理器未就绪时跳过。 */
    public static void copyToClipboard(String text) {
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.keyboardHandler != null) client.keyboardHandler.setClipboard(text);
    }

    /** 播放原版按钮点击音效。客户端声音管理器未就绪时跳过。 */
    public static void playClickSound() {
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;
        SoundManager sounds = client.getSoundManager();
        if (sounds != null) sounds.play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    /** 向本地玩家显示动作栏消息。玩家未就绪时跳过。 */
    public static void showActionBar(Component message) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;
        LocalPlayer player = client.player;
        if (player != null) player.displayClientMessage(message, true);
    }
}
