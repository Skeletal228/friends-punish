package net.favouritefriends.punish;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Общий безопасный проигрыватель сигнала модераторских уведомлений. */
public final class ModeratorAudio {
    private ModeratorAudio() {}

    public static void playBell() {
        playBell(1.0F);
    }

    public static void playBell(float volume) {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.getSoundManager() == null) return;
            SoundEvent bell = BuiltInRegistries.SOUND_EVENT.getValue(
                    Identifier.fromNamespaceAndPath("minecraft", "block.bell.use"));
            if (bell == null) return;
            // Требуемые громкость и высота тона: 1.0f / 1.0f.
            float safeVolume = Math.max(0.0F, Math.min(1.0F, volume));
            if (safeVolume <= 0.0F) return;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(bell, safeVolume, 1.0F));
        } catch (Throwable ignored) {
            // Отсутствие звука не должно мешать обработке чата.
        }
    }
}
