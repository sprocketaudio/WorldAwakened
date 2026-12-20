package net.sprocketgames.worldawakened.client.ascension;

import java.util.ArrayDeque;

/** A banner spends its budget only on ticks when the HUD is visible. */
final class StageBanners<T> {
    private final ArrayDeque<T> queue = new ArrayDeque<>();
    private int age;
    private boolean rendered;
    void drawn() { rendered = true; }
    void add(T banner) { queue.addLast(banner); }
    T current() { return queue.peekFirst(); }
    int millis() { return age*50; }
    void clear() { queue.clear(); age=0; rendered=false; }
    boolean tick(boolean visible, int seconds) {
        // A client tick alone does not prove that the HUD layer was rendered.
        boolean shown = visible && rendered;
        rendered = false;
        if (!shown || queue.isEmpty()) return false;
        if (age >= seconds*20) {
            queue.removeFirst();
            age=0;
            return false;
        }
        return !queue.isEmpty() && ++age == 1;
    }
}
