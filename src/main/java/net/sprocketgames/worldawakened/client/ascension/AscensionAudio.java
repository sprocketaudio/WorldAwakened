package net.sprocketgames.worldawakened.client.ascension;

import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.sprocketgames.worldawakened.config.WorldAwakenedClientConfig;

final class AscensionAudio {
    private final AscensionTheme theme;
    private long hoverTime, revealTime;

    AscensionAudio(AscensionTheme theme) { this.theme = theme; }

    void play(String event, long now) {
        if (event.equals("hover")) {
            if (now - hoverTime < 160) return;
            hoverTime = now;
        }
        play(theme.sounds().get(event));
    }

    void reveal(String rarity, long now) {
        if (now - revealTime < 65) return;
        revealTime = now;
        var cue = theme.rarity(rarity).reveal();
        play(cue == null ? theme.sounds().get("reveal") : cue);
    }

    private void play(AscensionTheme.Cue cue) {
        if (cue == null || cue.volume() <= 0 || !WorldAwakenedClientConfig.ASCENSION_SOUNDS.get()) return;
        float pitch = cue.pitch() + cue.variation() * (ThreadLocalRandom.current().nextFloat() * 2 - 1);
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(cue.sound(),
                Math.clamp(pitch,0.5f,2),cue.volume()));
    }
}
