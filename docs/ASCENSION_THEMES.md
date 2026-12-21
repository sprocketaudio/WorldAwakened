# Ascension themes

Build a client resource pack for the reward screen and the clickable offer notification.

- Document status: implemented
- Last updated: 2026-12-17
- Scope: Minecraft 26.1.2, resource pack format 84.0

## Try Tideglass first

1. Copy the entire [tideglass folder](../example_resourcepacks/tideglass/) into the test instance's `resourcepacks` directory. Keep `pack.mcmeta` directly inside that folder. Enable it in Minecraft's Resource Packs menu.
2. As the world owner or an operator, open `/wa config`, choose **Ascension**, select an offer, then open **Theme & Preview**. Pick `tideglass:tideglass` and press **Preview**. Try **Configured offer** or click that button to cycle through one to five sample cards.
3. Press **R** to replay the entrance. Pick a card and confirm to preview completion. Escape returns to the picker. Nothing is granted or saved by preview. Weighted and generated offers use a repeatable sample without a real player's eligibility or pending roll.
4. Edit the [example JSON](../example_resourcepacks/tideglass/assets/tideglass/ascension/themes/tideglass.json), press **F3+T** to reload client resources, then replay. The theme list refreshes on resource reload. Check the client log for loaded IDs and skipped definitions.
5. For a real assignment, **Done** updates the draft and **Apply** publishes it. **Use Global** clears an offer override. Set the world default under **Global Settings → Ascension Theme**. You may type a valid namespaced ID even when the pack is only installed by other players. Use **Default** for the bundled theme.

Distribute the resource pack alongside the modpack or through Minecraft's server resource pack mechanism. All players need matching World Awakened builds. The server sends the intended IDs, the actual candidates and their presentation data. Texture and audio files stay in client resources.

## Try the MainFrame terminal

The [MainFrame resource pack](../example_resourcepacks/mainframe/) is a standalone example for Minecraft 26.1.2. It uses a dark teal circuit board, processor sockets, a scanning reveal and seven electronic cues with subtitles. World Awakened is the only required mod. The pack leaves other screens and the fantasy theme intact.

1. Copy the folder into `resourcepacks` and enable it. For a ZIP, put `pack.mcmeta`, `pack.png` and `assets/` at the archive root.
2. In **/wa config → Ascension → Theme & Preview**, select `digital_ascension:mainframe` and press **Preview**. Try **Inspect** for full details and **Install Augment** to simulate completion. Press **R** to replay.
3. To use the terminal for a later offer only, keep the fantasy theme as the world default and apply the override on that offer. Choosing **Install Augment** on a real offer permanently grants the selected reward after server approval.

The [theme definition](../example_resourcepacks/mainframe/assets/digital_ascension/ascension/themes/mainframe.json) supplies its own textures, sounds and wording. Each reward keeps its configured artwork. Rewards without a usable icon show a processor. See [sounds.json](../example_resourcepacks/mainframe/assets/digital_ascension/sounds.json) for the event names and subtitle keys.

## Create a theme

A pack with the following structure supplies `my_pack:starlight`. Use lowercase namespaced IDs of up to 256 characters. Empty, dot and double-dot path segments are invalid.

```text
starlight/
  pack.mcmeta
  assets/my_pack/
    ascension/themes/starlight.json
    textures/gui/ascension/starlight/
    lang/en_us.json
    font/
    sounds.json
    sounds/
```

Use this metadata in `pack.mcmeta`.

```json
{"pack":{"min_format":[84,0],"max_format":[84,0],"description":"Starlight"}}
```

A first working `ascension/themes/starlight.json` can reuse all the supplied artwork.

```json
{
  "parent": "worldawakened:default",
  "colors": {"heading":"#C9C0FF","positive":"#90FFFF","background":"#080925"},
  "animations": {
    "reveal":{"styles":["fade","stagger","wipe","scanline"],"direction":"right","duration":360}
  },
  "sounds":{"select":{"id":"minecraft:block.note_block.bell","volume":0.32,"pitch":1.4}}
}
```

The [bundled theme](../src/main/resources/assets/worldawakened/ascension/themes/default.json) uses the public format. Every root property is optional. An independent theme with no parent starts with the plain, texture-free controls. Set `parent` to inherit an existing ID. Object members merge recursively, arrays replace the full parent array and JSON `null` removes an inherited member. A new texture ID in an inherited slot retains the parent dimensions and slice unless you replace them. Include only the assets you change. The highest-priority pack wins for each resource path. Give a child its own ID to avoid inheriting itself.

## Theme reference

All measurements are logical GUI pixels before Minecraft's GUI scale. On very large viewports, the screen uses an additional whole-number scale to keep cards readable and pixel art crisp. Unknown property names invalidate the affected theme. Integer settings require whole numbers. Colours use `#RRGGBB`. Opacities and intensities from 0 to 1 are fractions.

### Textures

Each `textures` entry has a required `id` pointing to a namespaced PNG including `textures/` and `.png`. A stretched image needs only its ID. For nine-slice rendering supply the source `width` and `height` (1–4096, default 1) and integer `slice` (default 0, strictly less than half the smaller dimension). All four corners retain their dimensions where space permits. Edge strips and the centre stretch independently. Transparent pixels reveal the layer underneath.

```json
{"textures":{"trim":{"id":"my_pack:textures/gui/ascension/starlight/trim.png","width":64,"height":64,"slice":24}}}
```

| Slot | Use |
| --- | --- |
| `background`, `overlay`, `vignette` | Full-screen layers drawn over the dimmed world, in that order. Use transparent edges or centres to reveal the world. |
| `card`, `trim`, `border` | Stone or other surface, ornamental corners, then a tintable energy border. Put static engraving into the card or trim. |
| `frame`, `halo`, `fallback` | Tintable icon surround, light behind the icon, and a substitute icon when an item or texture is unavailable. |
| `heading`, `divider` | Ornament on either side of the heading and separator below the reward name. |
| `focus`, `marker`, `button` | Focus perimeter, selected emblem at the lower edge, and scalable control surface. |
| `spark` | White transparent particle and moving edge highlight. |

Reward definitions can provide `"icon":{"item":"minecraft:diamond"}` or `"icon":{"texture":"my_pack:textures/gui/gifts/moon.png"}`. See [Datapack Authoring](DATAPACK_AUTHORING.md). Missing icons never change the benefits.

### Layout, typography and background

| Group | Keys and limits |
| --- | --- |
| `layout` | Preferred `width` 112–260, `height` 160–340, `gap` 4–40, `padding` 6–24, `columns` 1–8, `footer_gap` 4–24, `button_height` 19–32. Set one column for a paged layout. |
| `layout` | Square `icon` 16–64, `frame` 36–96, vertical `icon_offset` −8 to 12, heading `ornament` width 0–128. |
| `colors` | `background`, `heading`, `title`, `name`, `description`, `positive`, `negative`, `neutral`, `accent`, `button`, `focus`, `particle`, `narrative`, `flavour`, `journal_pending`, `journal_unread`, `journal_bonus`. |
| `text` | `font` defaults to `minecraft:default`. For `my_pack:runes` supply `assets/my_pack/font/runes.json` with coverage for all supported languages. `shadow` is boolean. Card `alignment` is `left`, `center` or `right`. |
| `text` | `heading_scale` 1–2.5, `name_scale` 1–1.6, `body_scale` 1–1.3. |
| `ambient` | `darkness` for world tint strength, `opacity` for background texture, `vignette` and `overlay` for corresponding layer opacity, each 0–1. |
| `ambient` | Integer `particles` and `burst` counts 0–64, horizontal `drift` 0–32, icon `bob` 0–3, `pulse` and `highlight` 0–1, integer `period` 1200–30000 ms. |

Cards with three or more effects reserve extra room for mechanics by shrinking the icon frame. If effects overflow, focus the card for a summary or use Inspect to scroll through every effect.

Latest Entry, The Story So Far, Chapters, Field Notes and unread entries use `colors.journal_unread` for the `[!]` prefix. Override `labels.current` with a translation key to rename Latest Entry, or supply `worldawakened.journal.current` in your language file. Its default is gold (`#FFCE45`).

The renderer clamps dimensions to the viewport, centres the last page and keeps action buttons visible. **Details** (called **Inspect** in MainFrame) keeps the framed reward icon at the top. Card artwork surrounds the icon and the outer rim. The reading area uses the opaque `colors.background` behind the full text, so check its contrast against all text colours. Use a contrasting palette and verify small windows, translations, focused cards and disabled controls.

### Appearance states and rarity

Use `states.normal`, `hovered`, `selected`, `pressed`, `disabled` and `confirmed` for interaction states. Use `rarities` with exact namespaced rarity IDs. Both use the same object format.

```json
{
  "rarities": {
    "my_pack:starlit": {
      "color":"#A4CCFF","glow":0.6,"particles":1.5,"highlight":1,
      "textures":{"overlay":{"id":"my_pack:textures/gui/ascension/starlight/dust.png"}},
      "reveal":{"id":"minecraft:block.amethyst_block.chime","volume":0.4}
    }
  }
}
```

- Card `textures` can replace `card`, `trim`, `border`, `frame`, `halo`, `overlay`, `focus`, `divider` and `marker`. State wins over rarity, followed by the theme. Card overlays are independent of the full-screen overlay.
- `color` changes energy tint. A rarity without an override uses the authored appearance colour or the theme accent. Its label comes from the server. Labels are lightened for readability. `glow` and `highlight` accept 0–1. `particles` is a 0–2 multiplier. Optional rarity `reveal` is a sound object.
- Button states can set `textures.button`, `light` (0.45–1) and `button_text`. A disabled card's light also controls recession when another card is selected. Use `pressed` for a button held down.
- Adding a new rarity is a [datapack operation](RARITY_AND_GENERATION.md). Resource packs cannot change power thresholds, probabilities or effects.

### Motion

Each member of `animations` controls one transition. Use `background`, `heading`, `reveal` and `controls` for the entrance, `hover` and `select` for interaction, and `depart`, `ascend`, `completion` and `exit` for the unchosen cards, winner, completion heading and final fade. Success timing starts after server acceptance. The selected card always reaches the centre. Allow enough `exit.delay` to read it.

- `duration` and `delay` are 0–3000 ms. `stagger` is 0–250 ms per visible card when the style list contains `stagger`. Timings are elapsed milliseconds. Reopening a pending offer accelerates the entrance.
- `styles` is an array. Use `fade` for opacity, `slide` for directional movement, `lift` for vertical movement and `scale` for zoom. For card reveals or departures, `wipe` progressively clips the card, `scanline` adds a tracer, and `dissolve` fades into motes. `pulse` adds selected icon motion, `highlight` brightens the moving highlight, and `illuminate` intensifies the border. Use styles appropriate to each stage. The backdrop and final exit use the fade timeline.
- `distance` is 0–100, `scale` is 0.6–1.25, `opacity` is the faded endpoint from 0–1 and `direction` is `up`, `down`, `left` or `right`. Interactive lifts and zooms are constrained to preserve targeting.
- `easing` accepts `linear`, `in`, `out`, `in_out`, `cubic` and `overshoot`. Hover and selection transitions reverse from their current value. No scripting or external shaders are supported.

### Sound and wording

The `sounds` keys are `open`, `reveal`, `hover`, `select`, `change`, `confirm` and `success`. Each requires an event `id` and accepts `volume` 0–1, `pitch` 0.5–2 and `variation` 0–0.25. To supply `my_pack:chime`, put `{"chime":{"sounds":["my_pack:chime"]}}` in `assets/my_pack/sounds.json` and provide `assets/my_pack/sounds/chime.ogg`. UI playback respects Minecraft volume, rate-limits hover and reveal sounds, and can be disabled locally.

`labels` maps `available`, `queued`, `heading`, `confirm`, `later`, `complete`, `waiting`, `details`, `back` and `replay` to translation keys without placeholders in your pack's language files. For example, use `"labels":{"heading":"my_pack.gifts"}` and `"my_pack.gifts":"Gifts of the Night"` in `assets/my_pack/lang/en_us.json`. Offer and reward text, permanent-choice warnings, preview indicators and effect values are independent of theme wording.

## Recovery and accessibility

The client tries the offer theme, global theme, `worldawakened:default`, then basic controls that need no theme textures. Missing parents, loops, invalid settings, missing assets and malformed definitions are logged with their resource or theme ID. Fix the first bad definition and reload resources. If the pack is missing on one client, that player can still choose. Use the [operator guide](wiki/OPERATOR_GUIDE.md) for authoring and the [quickstart](wiki/QUICKSTARTS.md) for keyboard controls.

In `worldawakened-client.toml` under `[client]`, choose `ascension_motion` of `"FULL"`, `"REDUCED"` or `"OFF"`. Toggle `ascension_particles` and `ascension_sounds` with booleans. Reduced motion removes movement and ambient effects. Off jumps to the end of each transition. Minecraft's minimal particles, reduced screen effects and high contrast settings also affect the display.

## Offer introductions and pending choices

All additions are optional. For example, put this child theme in `assets/my_pack/ascension/themes/reader.json` and select `my_pack:reader` globally for the journal. Offers can override the global theme for the cards and introduction.

```json
{
  "parent": "worldawakened:default",
  "reader": {
    "width": 340,
    "scale": 1.2,
    "fade": 450,
    "period": 3800,
    "intensity": 0.75
  },
  "colors": {
    "narrative": "#F5EEDB",
    "flavour": "#BBCFE3",
    "journal_pending": "#E5BC74"
  },
  "layout": { "columns": 2 },
  "labels": {
    "prev": "my_pack.previous",
    "next": "my_pack.next",
    "position": "my_pack.position",
    "range": "my_pack.range",
    "continue": "my_pack.continue"
  }
}
```

Navigation buttons and the choice count appear only when cards span multiple pages. Use short arrow labels for the small navigation buttons. Add these keys to `assets/my_pack/lang/en_us.json` and translate them for other locales.

```json
{
  "my_pack.previous": "\u25c0",
  "my_pack.next": "\u25b6",
  "my_pack.position": "%1$s of %2$s",
  "my_pack.range": "%1$s\u2013%2$s of %3$s",
  "my_pack.continue": "Click or press Space to continue"
}
```

| Reader setting | Default | Range and meaning |
| --- | --- | --- |
| `width` | 360 | 160 to 800 GUI pixels, constrained to the available reading area |
| `scale` | 1.2 | 1 to 1.6 for the narrative font |
| `fade` | 400 | 0 to 3000 ms per title or prose fade after `animations.background` |
| `hold` | — | Accepted for older themes. Players control page advance. |
| `period` | 3400 | 1600 to 30000 ms per pending button pulse |
| `intensity` | 0.8 | 0 to 1 for maximum pending border opacity |

The first opening shows the offer description before the reveal. Long passages wrap onto pages that wait for a click or Space. The prompt sits at the bottom right. The final page opens the cards. Returning to a deferred choice skips the introduction, as do empty descriptions. Use **Details** to read the whole passage at your own pace. The card uses the reward’s `flavour_text` when supplied. Details keeps both flavour and description. [Reward example](DATAPACK_AUTHORING.md#card-text-and-inspection).

Set `ascension_motion = "REDUCED"` or `"OFF"` under `[client]` to show the prose immediately and keep the pending glow still. Setting `journal_animation = false` stops the pulse independently. The journal uses two independently scrolling columns. The left holds the full phase description and readable claims, while the right holds current bonuses. View Ascension glows along the button artwork while a decision is waiting. The glow uses `colors.journal_pending`, `reader.intensity` and `reader.period`. The artwork’s alpha channel supplies the edge by default. For custom artwork, supply `textures.journal_button_glow` as a colour-neutral edge mask with three pixels of padding on each side. Match the button silhouette and add three to its slice if it uses nine-slicing. Enabled controls in the Journal, story reader and Ascension screens use the button edge for hover and keyboard focus. Disabled controls ignore both highlight states. Set `colors.journal_bonus` to customise every Active Bonuses entry. By default it follows `colors.description`. Section headings, phase prose and card stats keep their own colours.

## Phase announcements and the journal

The journal and phase banner use the global theme. The banner draws `trim` and `spark` over a dark surface. The journal uses `border`, `divider`, `spark` and `button`. The phase name and description come from the stage display components. Use translation keys for localised text. A choice's own theme still applies when opening the offer.

In `/wa config`, open **Global Settings**, enter a **Journal title** and click **Apply**. Everyone sees the new heading the next time they open the journal. Clear the field and apply again to restore the translated default. For new worlds, set `ascension.journal_title` in the common config. Custom titles are plain text up to 64 characters.

Replace `worldawakened:phase_unlocked` in the resource pack's `assets/worldawakened/sounds.json` to change the chime. A sound entry can use `{"type":"event","name":"minecraft:block.amethyst_block.chime"}`. Motion and sound follow the Ascension client preferences. `show_stage_toasts` and `show_invasion_warning_overlay` independently control the banner and pressure HUD.

## Journal indicator resources

Try the [Tideglass journal variant](../example_resourcepacks/tideglass/assets/tideglass/ascension/themes/journal.json). Enable the Tideglass pack and select `tideglass:journal` under **Global Settings → Ascension Theme**. Trigger a visible phase and a pending choice. Opening the journal should leave only the pending symbol.

All five textures are optional. Without overrides the client draws a pixel book, gold exclamation and purple diamond. Sprites use the same PNG IDs, dimensions and optional nine-slice rules as card artwork. Use white silhouettes for tinted badges and keep their shapes distinct.

| Texture key | GUI pixels | Use |
|---|---|---|
| `journal_icon` | 16 × 16 | Full-colour icon |
| `journal_unread` | 9 × 9 | Upper badge and entry marker |
| `journal_pending` | 9 × 9 | Lower badge |
| `journal_panel` | Variable width × 22 | Backing behind the icon and key |
| `journal_banner` | Variable | Phase notification frame, defaults to `trim` |

For a minimal theme in `assets/my_pack/ascension/themes/field_notes.json`, use the following.

```json
{
  "parent": "worldawakened:default",
  "colors": { "journal_unread": "#FFD75B", "journal_pending": "#CB91FF" },
  "textures": { "journal_icon": { "id": "my_pack:textures/gui/notes.png" } }
}
```

Place the icon in `assets/my_pack/textures/gui/notes.png`. Select `my_pack:field_notes` globally. For custom wording, add these keys to `assets/my_pack/lang/en_us.json` and supply equivalent translations in other locales. Keep the `%s` placeholder for the player's current binding. A nonblank world title overrides the translated heading.

```json
{
  "worldawakened.journal.title": "Field Notes",
  "worldawakened.hud.read": "Read your notes with %s",
  "worldawakened.hud.command": "Open your notes with /wa journal",
  "worldawakened.hud.unbound": "/wa journal"
}
```

In `worldawakened-client.toml` under `[client]`, `journal_position` accepts `LEFT_OF_HOTBAR` (default), `RIGHT_OF_HOTBAR`, `TOP_LEFT`, `TOP_RIGHT`, `BOTTOM_LEFT`, `BOTTOM_RIGHT` and `DISABLED`. `journal_offset_x` and `journal_offset_y` default to zero and accept −4096 to 4096. `stage_notification_seconds` defaults to 8 (1–60). `journal_show_key`, `journal_show_unread`, `journal_show_ascension`, `journal_animation` and `journal_open_prompt` default to true. Reduced or disabled Ascension motion suppresses pulsing. The chime uses the existing Ascension sounds preference and plays when the banner becomes visible.

## Journal and story reader

Optional `labels.recap` and `labels.bestiary` point to translation keys. Defaults are `worldawakened.journal.recap` and `worldawakened.journal.bestiary`. The reader reuses the theme font, background, border, divider, spark, colours, cues and button. See [timing and controls](NARRATIVES_AND_JOURNAL.md). Recaps and bestiary pages show text immediately. Narrative artwork sizes are set per page in the narrative definition. Long recaps and illustrated chapters use the theme font for page breaks and the theme buttons for navigation.

## Encounter HUD

Set `"corner_cut": 3` inside `pressure_hud.defaults` to trim three GUI pixels from each corner of the backing, background texture and frame. Each row steps in by one pixel towards the edge. Use an integer from 0 (square, the default) to 6. Individual states can override the cut. The cut leaves text, icons, bar placement and nine-slice dimensions unchanged.

Each Ascension theme can include `pressure_hud` with a `defaults` object and optional `warning`, `active`, `success`, and `failure` overrides. Each state accepts `anchor`, `x`, `y`, `width`, `scale`, `icon_size`, `bar_height`, `font`, `shadow`, `title_scale`, `body_scale`, `accent`, `title`, `body`, `timer`, `background`, `corner_cut`, `hold_ms`, `label` and `textures`. Texture slots are `background`, `frame`, `track`, `fill` and `icon`. Each texture uses the existing `id`, `width`, `height` and `slice` format. Sliced backgrounds and frames stretch cleanly with the HUD. The anchor may be `top_left`, `top_center`, `top_right`, `bottom_left`, `bottom_center`, `bottom_right` or `center`. State settings inherit from `defaults`; the rest of the theme remains available as usual. Screen coordinates are clamped to the visible GUI and scale shrinks when necessary. The encounter's optional artwork ID can replace the theme icon.
