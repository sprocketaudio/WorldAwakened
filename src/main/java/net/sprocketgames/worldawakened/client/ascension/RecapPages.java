package net.sprocketgames.worldawakened.client.ascension;

import java.util.ArrayList;
import java.util.List;

/** Break only at wrapped row boundaries. The illustration, if present, starts at zero. */
final class RecapPages {
    private final List<Integer> starts = new ArrayList<>(List.of(0));
    private final int height;

    RecapPages(int height) {
        this.height = height;
    }

    void row(int y, int lineHeight) {
        if (y + lineHeight > starts.getLast() + height) starts.add(y);
    }

    int count() { return starts.size(); }
    int start(int page) { return starts.get(page); }
    int end(int page) { return page + 1 < count() ? starts.get(page + 1) : Integer.MAX_VALUE; }
}
