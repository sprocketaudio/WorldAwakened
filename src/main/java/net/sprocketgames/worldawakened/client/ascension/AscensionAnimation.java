package net.sprocketgames.worldawakened.client.ascension;

import net.sprocketgames.worldawakened.client.ascension.AscensionTheme.Motion;
import net.sprocketgames.worldawakened.config.WorldAwakenedClientConfig;

/** Absolute times use the monotonic render clock. Simulation ticks only handle screen lifetime. */
final class AscensionAnimation {
    private final AscensionTheme theme;
    private long start;
    private boolean introduced;
    private final float speed;
    final boolean full;
    final boolean off;
    private long completion = -1;
    private boolean skipped;

    AscensionAnimation(AscensionTheme theme, long now, boolean reopened, WorldAwakenedClientConfig.Motion mode) {
        this.theme = theme;
        start = now;
        off = mode == WorldAwakenedClientConfig.Motion.OFF;
        full = mode == WorldAwakenedClientConfig.Motion.FULL;
        speed = full ? (reopened ? 2.4f : 1f) : 3;
    }

    void beginCards(long now) {
        introduced = true;
        start = now;
    }

    void skip() { skipped = true; }
    void success(long now) { completion = now; skipped = true; }
    boolean celebrating() { return completion >= 0; }
    long elapsed(long now) { return completion < 0 ? (long)((now - start) * speed) : (now - completion) * (full ? 1 : 2); }

    float phase(String stage, long now, int index) {
        if (introduced && ("background".equals(stage) || "heading".equals(stage))) return 1;
        if (off) return "exit".equals(stage) ? 0 : 1;
        if ("exit".equals(stage) && theme.motion(stage).delay() + theme.motion(stage).duration() == 0) return 0;
        if (skipped && completion < 0) return 1;
        return theme.motion(stage).at(elapsed(now),index);
    }

    boolean opening(long now, int slots) {
        if (skipped || off || celebrating()) return false;
        Motion cards = theme.motion("reveal"), controls = theme.motion("controls");
        long time = elapsed(now);
        return time < Math.max(cards.start(slots - 1) + cards.duration(),controls.delay() + controls.duration());
    }

    boolean done(long now) {
        Motion exit = theme.motion("exit");
        return celebrating() && elapsed(now) >= (off ? 1000 : Math.max(650,exit.delay() + exit.duration()));
    }

    /** Reversals interpolate from the currently displayed value, including mid-transition. */
    static final class Channel {
        private float from, target;
        private long changed;
        float value(long now, boolean active, Motion motion, boolean instant) {
            float next = active ? 1 : 0;
            if (instant) return from = target = next;
            float value = from + (target - from) * motion.at(now - changed,0);
            if (next != target) {
                changed = now;
                from = value;
                target = next;
            }
            return value;
        }
    }
}
