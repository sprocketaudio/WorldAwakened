package net.sprocketgames.worldawakened.client.ascension;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

import com.google.gson.JsonArray;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.sprocketgames.worldawakened.ascension.AscensionPreview;
import net.sprocketgames.worldawakened.ascension.AscensionThemeId;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload;

/** Works on a local copy. Only the parent editor can publish a revision to the server. */
public final class AscensionThemePicker extends Screen {
    private static final String KEY = "worldawakened.ascension.picker.";
    private final Screen parent;
    private final String global;
    private final JsonArray rarities;
    private final Consumer<String> done;
    private final Function<String, Optional<WorldAwakenedOpenAscensionOfferPayload>> configured;
    private List<String> themes = List.of();
    private int generation, page, rows, sampleCount, left, top, panelWidth;
    private EditBox field;
    private Button save, preview;
    private String value;
    private Component status = Component.empty();
    private int statusColour;

    public AscensionThemePicker(Screen parent, String value, String global, JsonArray rarities,
            Consumer<String> done, Function<String, Optional<WorldAwakenedOpenAscensionOfferPayload>> configured) {
        super(message("title"));
        this.parent = parent;
        this.value = value;
        this.global = global;
        this.rarities = rarities;
        this.done = done;
        this.configured = configured;
        this.sampleCount = configured == null ? 3 : 0;
    }

    private static Component message(String key, Object... args) {
        return Component.translatable(KEY + key, args);
    }

    public static String label(String key, Object... args) {
        return message(key, args).getString();
    }

    @Override
    protected void init() {
        generation = AscensionThemes.generation();
        themes = AscensionThemes.available();
        panelWidth = Math.min(460, width - 34);
        left = (width - panelWidth) / 2;
        rows = Math.min(Math.clamp((height - 185) / 23, 1, 6), Math.max(1, themes.size()));
        int pages = Math.max(1, Math.ceilDiv(themes.size(), rows));
        page = Math.clamp(page, 0, pages - 1);
        top = (height - 162 - 23 * rows) / 2;
        int resetWidth = Math.min(112, panelWidth / 3);
        field = addRenderableWidget(new EditBox(font, left, top + 31, panelWidth - resetWidth - 6, 20, message("field")));
        field.setMaxLength(AscensionThemeId.MAX_LENGTH);
        field.setValue(value);
        field.setHint(Component.literal(configured == null ? AscensionThemeId.DEFAULT : global));
        field.setTooltip(Tooltip.create(message("field_hint")));
        field.setResponder(input -> {
            value = input;
            validate();
        });
        control(left + panelWidth - resetWidth, top + 31, resetWidth,
                message(configured == null ? "default" : "inherit"),
                button -> field.setValue(configured == null ? AscensionThemeId.DEFAULT : ""));
        if (pages > 1) {
            control(left + panelWidth - 82, top + 67, 38, Component.literal("<"), b -> {
                page--;
                rebuildWidgets();
            }).active = page > 0;
            control(left + panelWidth - 38, top + 67, 38, Component.literal(">"), b -> {
                page++;
                rebuildWidgets();
            }).active = page < pages - 1;
        }
        int y = top + 90;
        for (int i = page * rows; i < Math.min(themes.size(), (page + 1) * rows); i++, y += 23) {
            String id = themes.get(i);
            control(left, y, panelWidth, Component.literal(id), b -> field.setValue(id))
                    .setTooltip(Tooltip.create(Component.literal(id)));
        }
        y = top + 97 + 23 * rows;
        int half = (panelWidth - 6) / 2;
        control(left, y, half, countLabel(), button -> {
            sampleCount = (sampleCount + 1) % (AscensionPreview.sampleCount() + 1);
            if (sampleCount == 0 && configured == null) sampleCount = 1;
            button.setMessage(countLabel());
            validate();
        }).setTooltip(Tooltip.create(message("samples_hint")));
        preview = control(left + half + 6, y, half, message("preview"), button -> preview());
        preview.setTooltip(Tooltip.create(message("preview_hint")));
        save = control(left, y + 40, half, CommonComponents.GUI_DONE, button -> {
            done.accept(value.trim());
            onClose();
        });
        control(left + half + 6, y + 40, half, CommonComponents.GUI_CANCEL, button -> onClose());
        validate();
    }

    private Button control(int x, int y, int width, Component text, Button.OnPress action) {
        return addRenderableWidget(Button.builder(text, action).bounds(x, y, width, 20).build());
    }

    private Component countLabel() {
        return sampleCount == 0 ? message("configured") : message("samples", sampleCount);
    }

    private void validate() {
        String id = value.trim();
        boolean inherit = configured != null && id.isEmpty();
        boolean valid = inherit || AscensionThemeId.valid(id);
        preview.active = valid;
        save.active = valid;
        if (!valid) {
            status = message("invalid");
            statusColour = 0xFFFF9090;
        } else if (!themes.contains(inherit ? global : id)) {
            status = message("unavailable");
            statusColour = 0xFFFFCF75;
        } else {
            status = inherit ? message("inherited", global) : message("loaded");
            statusColour = 0xFFAAE7AA;
        }
    }

    private void preview() {
        String id = value.trim();
        Optional<WorldAwakenedOpenAscensionOfferPayload> offer = sampleCount == 0
                ? configured.apply(id)
                : Optional.of(AscensionPreview.samples(sampleCount, rarities, id, global));
        if (offer.isPresent()) {
            AscensionScreen.preview(this, offer.get());
        } else {
            status = message("no_choices");
            statusColour = 0xFFFFCF75;
        }
    }

    @Override
    public void tick() {
        if (generation != AscensionThemes.generation()) rebuildWidgets();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tick) {
        int bottom = top + 162 + 23 * rows;
        graphics.fill(left - 8, top - 6, left + panelWidth + 8, bottom + 4, 0xDF101010);
        graphics.centeredText(font, title, width / 2, top + 1, 0xFFFFFFFF);
        line(graphics, message("field"), top + 17, 0xFFFFCF75, panelWidth);
        line(graphics, status, top + 55, statusColour, panelWidth);
        int pages = Math.max(1, Math.ceilDiv(themes.size(), rows));
        line(graphics, message("available", page + 1, pages), top + 73, 0xFFFFCF75, panelWidth - 86);
        line(graphics, message("draft"), bottom - 40, 0xFFDDDDDD, panelWidth);
        super.extractRenderState(graphics, mouseX, mouseY, tick);
    }

    private void line(GuiGraphicsExtractor graphics, Component text, int y, int colour, int space) {
        graphics.text(font, font.plainSubstrByWidth(text.getString(), space), left, y, colour);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
