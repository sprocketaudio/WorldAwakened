package net.sprocketgames.worldawakened.client.ascension;

/** Geometry is in logical GUI pixels, independent of window scale. */
record AscensionLayout(int width, int height, int count, int columns, int cardWidth, int cardHeight, int gap,
        int top, int footer, int buttonHeight, int buttonWidth, int headingY, int titleY, int descriptionY) {
    static final int CONFIRM = -1, LATER = -2, DETAILS = -3, PREVIOUS = -4, NEXT = -5, REPLAY = -6, NONE = -7;

    // Keep whole pixels even with a very low Minecraft GUI scale on a large monitor.
    static int magnification(int width, int height) {
        return Math.max(1, Math.min(width / 600, height / 360));
    }

    static AscensionLayout fit(int width, int height, int count, AscensionTheme.Layout theme) {
        int gap = Math.min(theme.gap(), Math.max(6, width / 32));
        int columns = Math.min(count, Math.min(theme.columns(), Math.max(1, (width - 20 + gap) / (116 + gap))));
        int cardWidth = Math.min(theme.width(), (width - 20 - gap * (columns - 1)) / columns);
        boolean small = height < 300;
        int buttonHeight = Math.min(small ? 21 : 32, theme.buttonHeight());
        int footer = height - buttonHeight - (small ? 5 : 10);
        int minTop = small ? 53 : 73;
        int bottom = footer - (small ? 19 : 26) - Math.min(small ? 4 : 16, theme.footerGap());
        int h = Math.min(theme.height(), bottom - minTop);
        int top = minTop + Math.max(0, bottom - minTop - h) / 2;
        footer -= bottom - top - h;
        int heading = Math.max(small ? 5 : 10, top - (small ? 51 : 70));
        return new AscensionLayout(width, height, count, columns, cardWidth, h, gap, top, footer, buttonHeight,
                Math.min(122, (width - 150) / 2), heading, top - (small ? 31 : 39), top - (small ? 19 : 25));
    }

    int pages() { return (count + columns - 1) / columns; }
    int end(int page) { return Math.min(count, (page + 1) * columns); }
    int center() { return width / 2; }

    Box card(int index, int page) {
        int first = page * columns;
        int slots = end(page) - first;
        int x = (width - slots * (cardWidth + gap) + gap) / 2 + (index - first) * (cardWidth + gap);
        return new Box(x,top,cardWidth,cardHeight);
    }

    Box button(int id) {
        int middle = Math.min(154, width - 2 * buttonWidth - 26);
        return switch (id) {
            case PREVIOUS -> new Box(6, titleY - 2, 32, 15);
            case NEXT -> new Box(width - 38, titleY - 2, 32, 15);
            case REPLAY -> new Box(width - 78, 2, 74, 16);
            case LATER -> new Box(center() - middle / 2 - 5 - buttonWidth, footer, buttonWidth, buttonHeight);
            case DETAILS -> new Box(center() + (middle + 1) / 2 + 5, footer, buttonWidth, buttonHeight);
            default -> new Box(center() - middle / 2, footer, middle, buttonHeight);
        };
    }

    record Box(int x, int y, int w, int h) {
        int cx() { return x + w / 2; }
        int cy() { return y + h / 2; }
        boolean contains(double mx, double my) { return mx >= x && my >= y && mx < x + w && my < y + h; }
        boolean contains(double mx, double my, float scale, float lift) {
            return Math.abs(mx - cx()) <= scale * w / 2 && Math.abs(my + lift - cy()) <= scale * h / 2;
        }
    }
}
