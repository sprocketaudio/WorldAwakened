package net.sprocketgames.worldawakened.client.ascension;

import java.util.Map;
import java.util.Set;

import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Immutable presentation resources compiled once per client resource reload. */
record AscensionTheme(String id, Map<String, Sprite> textures, Map<String, Integer> colors,
        Layout layout, Typography text, Ambient ambient, Map<String, Treatment> states,
        Map<String, Treatment> rarities, Map<String, Motion> animations, Map<String, Cue> sounds,
        Map<String, String> labels, Reader reader, Map<String, Hud> pressureHud) {
    record Hud(String anchor, int x, int y, int width, float scale, int iconSize, int barHeight,
            Map<String, Sprite> sprites, int accent, int title, int body, int timer, int background,
            FontDescription font, boolean shadow, float titleScale, float bodyScale, int hold, String label, int cornerCut) {}
    record Reader(int width, float scale, int fade, int hold, int period, float intensity) {}
    record Sprite(Identifier id, int width, int height, int slice) {}
    record Layout(int width, int height, int gap, int padding, int columns, int footerGap, int icon,
            int frame, int iconOffset, int ornament, int buttonHeight) {}
    record Typography(FontDescription font, boolean shadow, Alignment alignment, float headingScale,
            float nameScale, float bodyScale) {}
    enum Alignment { LEFT, CENTER, RIGHT }
    record Ambient(float darkness, float opacity, float vignette, float overlay, int particles,
            float drift, float pulse, float bob, float highlight, int burst, int period) {}
    record Treatment(Map<String, Sprite> textures, int color, int buttonText, float glow, float light,
            float highlight, float particles, Cue reveal) {
        static final Treatment PLAIN = new Treatment(Map.of(), -1, -1, 0, 1, 1, 1, null);
    }
    record Cue(SoundEvent sound, float volume, float pitch, float variation) {}
    enum Style { FADE, SLIDE, LIFT, SCALE, PULSE, STAGGER, HIGHLIGHT, ILLUMINATE, DISSOLVE, WIPE, SCANLINE }
    enum Direction { UP, DOWN, LEFT, RIGHT }
    enum Easing {
        LINEAR, IN, OUT, IN_OUT, CUBIC, OVERSHOOT;

        float apply(float t) {
            float x = Math.clamp(t, 0, 1);
            float y = 1 - x;
            return switch (this) {
                case LINEAR -> x;
                case IN -> x * x;
                case OUT -> 1 - y * y;
                case IN_OUT -> x * x * (3 - 2 * x);
                case CUBIC -> 1 - y * y * y;
                case OVERSHOOT -> 1 + y * y * (0.9f - 1.9f * y);
            };
        }
    }

    record Motion(Set<Style> styles, int duration, int delay, int stagger, float distance,
            float scale, float opacity, Easing easing, Direction direction) {
        boolean has(Style style) { return styles.contains(style); }
        float horizontal(float t) {
            if (!has(Style.SLIDE)) return 0;
            return distance * t * (direction == Direction.RIGHT ? 1 : direction == Direction.LEFT ? -1 : 0);
        }
        float vertical(float t) {
            if (has(Style.LIFT)) return -distance * t;
            if (!has(Style.SLIDE)) return 0;
            return distance * t * (direction == Direction.DOWN ? 1 : direction == Direction.UP ? -1 : 0);
        }
        float zoom(float t) { return has(Style.SCALE) ? 1 + (scale - 1) * t : 1; }
        int start(int index) { return delay + (has(Style.STAGGER) ? index * stagger : 0); }
        float at(long elapsed, int index) {
            long time = elapsed - start(index);
            return time < 0 ? 0 : duration == 0 ? 1 : easing.apply((float) time / duration);
        }
        float alpha(float t) {
            return has(Style.FADE) || has(Style.DISSOLVE) ? opacity + (1 - opacity) * Math.clamp(t, 0, 1) : 1;
        }
    }

    int color(String name) { return colors.get(name); }
    Motion motion(String name) { return animations.get(name); }
    Treatment state(String name) { return states.getOrDefault(name, Treatment.PLAIN); }
    Treatment rarity(String id) { return rarities.getOrDefault(id, Treatment.PLAIN); }
    String label(String key) { return labels.getOrDefault(key, "worldawakened.ascension." + key); }
}
