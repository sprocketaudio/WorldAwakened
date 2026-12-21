# Stories, recaps and the bestiary

Latest Entry shows the latest eligible active unlock with its full description in the scrollable left column. Set `journal_current` to false on a side objective to keep the main campaign in view. This does not change story gates. Use recaps for previous chapters. For one decision’s story, put the prose in the Ascension offer’s `description` and see [card text and inspection](DATAPACK_AUTHORING.md#card-text-and-inspection).

Everything here is optional. Install the [river crossing example](../example_datapacks/journal) as a datapack in a test world and run `/reload`. The mod ships without a campaign. Use the same mod build on client and server.

## First story

Save `data/fieldguide/narratives/arrival.json`.

```json
{"id":"fieldguide:arrival","display_name":"The crossing","pages":[{"title":"The crossing","lines":["The last ferry left at dusk."]}]}
```

Use `/wa narrative preview fieldguide:arrival` as an operator or singleplayer owner. Preview and R restart the presentation without granting a delivery. For a real delivery use `/wa narrative grant @s fieldguide:arrival` with operator permissions. This targets exactly the selected online players.

Press J or use `/wa journal` and choose Stories. Space, Enter or a click reveals the current text. Use the button, Space, Enter or Right to continue. Left goes back one page. Use the wheel, arrow keys, Page Up, Page Down, Home or End to read long text. Escape leaves the story accessible and unfinished. Finish the last page to acknowledge completion. Replaying only shows the presentation. A completed entry with `replay:false` remains listed without a replay button. Set `archive:false` to hide it after completion.

## A sequence

See the [two-page lantern story](../example_datapacks/journal/data/fieldguide/narratives/lantern.json) and its [Nether trigger](../example_datapacks/journal/data/fieldguide/trigger_rules/lantern.json). Each page needs a title or lines. Text can be a string or a Minecraft display component with `text` or `translate`, optional `fallback`, `with`, `extra`, and top-level `color`, `bold` or `italic`. Supply translations in a client language file. Interactive click events are ignored.

```json
{
  "id":"fieldguide:bell",
  "display_name":{"translate":"fieldguide.bell","fallback":"The bell"},
  "pages":[
    {"speaker":"Watchkeeper","title":"Listen","fade_ms":600,"sound":"open",
     "lines":[{"content":"The bell rang twice.","reveal":"typewriter","speed_ms":42}],
     "pulses_ms":[650,1250],"advance_ms":1400},
    {"subtitle":"At dawn","lines":[{"content":"The rope was gone.","delay_ms":750,"emphasis":true}]}
  ]
}
```

* Definitions use `schema_version` 1 and `enabled` true by default. IDs match the resource path. Each narrative has up to 16 pages, 64 lines per page and 48,000 characters of encoded JSON.
* The optional `theme` overrides the world default. Existing Ascension artwork, fonts, panel, colours, particles and buttons are reused. Missing themes fall back through the theme resolver. A page may set `image` to a resource-pack PNG such as `fieldguide:textures/gui/bell.png`. Use `image_size` to set the longest edge in GUI pixels, from 16 to 512. It defaults to 40. The reader preserves the image’s proportions and fits it above the navigation controls at smaller GUI sizes. A page may contain an image on its own. In the narrative editor, open **Artwork** to set the PNG and size. Other options include `artwork`, `panel`, `particles` or `dim` (0 to 100, default 80).
* Times are milliseconds. Page `fade_ms` defaults to 450 (0 to 3,000). `advance_ms` waits after the reveal, up to 60,000. Zero, a scrollable page, skipped reveal, motion off or the final page waits for input. Up to 32 `pulses_ms` markers run from page start within 30 seconds, at least 250 ms apart.
* Lines default to a fade after a 200 ms delay. Use `content` to add `reveal` (instant, fade or typewriter), `delay_ms` (0 to 10,000), `speed_ms` (5 to 200 per glyph, default 36) or `emphasis`. Page and line `sound` take a theme cue such as `open` or a namespaced sound event. Omit for silence. Client sound, particle and motion preferences apply. Motion off reveals everything immediately. Set `dismiss` on the story for custom button text.

## Delivery and knowledge

Add `on_stage` with a stage ID for new unlocks or use this action in a player-scoped trigger or rule.

```json
{"type":"worldawakened:grant_narrative","parameters":{"narrative":"fieldguide:arrival"}}
```

Delivery uses `audience`. The default `player` means the actor. `progression_group` resolves the WA owner at grant time, including known offline FTB team members where applicable. `server` includes players online or already recorded by WA. A server-owned group follows that same rule. Actorless unlocks can only target the server or a server-owned group. Future members need a fresh grant or a script checking personal eligibility on join. FTB quest teams, research parties and progression ownership can differ.

Server scripts can load `net.sprocketgames.worldawakened.narrative.Narratives`. Call `grant(player, id)`, `grantGroup(level, javaCollectionOfUUIDs, id)` or `received(player, id)` on the server thread with Minecraft Identifier values. Explicit recipients bypass audience expansion. A saved UUID inbox handles offline recipients. Default `repeat_policy` is `once_per_player`. `repeatable` accepts a new grant only after completion. Unfinished stories sort first, then descending `priority` (−10000 to 10000), then ascending ID. Up to 512 entries are listed at once.

`presentation` defaults to `automatic`. The client waits for a free screen, stable footing and three quiet seconds plus `delay_ms` (default 1000, maximum 600000). Pending choices take priority by default. To let a particular automatic story play while choices are waiting, add this top-level setting to its narrative JSON.

```json
{
  "allow_while_ascension_pending": true
}
```

In the editor, open **Narratives → Delivery** and turn **With pending choices** on. The setting defaults to false. Even with it on, playback waits until the choice screen and other screens are closed and the player is safe. Deferred offers keep their original cards and reminders. Combat, movement and unsafe conditions can delay or interrupt playback. Players remain vulnerable. An interrupted viewed story stays in Stories for manual reopening. `manual` uses only the journal and existing unread indicator. For private reveals, use a neutral archive name and require personal completion before mentioning the contents elsewhere.

## The Story So Far

Save `data/fieldguide/journal_entries/river.json`.

```json
{"id":"fieldguide:river","kind":"recap","body":"I came down to the river just as the ferry pulled away. I thought I was alone until a light came on in the house across the water."}
```

Write one complete memory, usually 35 to 60 words. Use a single string or component for a short recap. For longer text, make `body` an array of paragraphs. Each can have its own translation and formatting. The reader expands and turns overflow into pages at wrapped line boundaries.

### Adding a full story

Add `chapters` to give readers **Full story** and **Chapters** buttons. The index lets players jump to any available chapter. Its gold `[!]` marks unread chapters. **Full story** starts at the first unread chapter, or chapter one when caught up. Quick recap never marks a chapter read. Displaying the final page of a chapter clears its marker for that player. Back or Escape from the index returns to the previous reading position.

Opening the journal also counts as reading the chapter shown under **Latest Entry**. To link chapters, list one `stage_unlocked` condition per chapter in chapter order. Other conditions do not take a position. If the counts differ or the displayed phase is missing or repeated, the reader must open the chapter separately. Earlier unread chapters keep their markers.

Keep the same chapter title and paragraphs in later recaps to carry read status forward within a namespace. Chapter order and artwork can change. Editing the authored title or paragraphs creates a fresh marker. Include each earlier chapter you want readers to revisit in the selected recap. Existing players start with their available chapters unread.

The first view still shows the recap. Each chapter starts on a fresh page with an optional heading and square PNG. Use the arrows, mouse wheel or Page Up and Page Down to turn pages and move between chapters. **Quick recap** and **Full story** remember separate positions while the reader is open. Done or Escape returns to the journal.

```json
{
  "id": "fieldguide:river",
  "kind": "recap",
  "body": "I reached the ferry landing at dusk. The boat was on the wrong side.",
  "chapters": [
    {
      "title": "The landing",
      "image": "minecraft:textures/item/compass_16.png",
      "body": [
        "Someone had carved a message into the post.",
        {"text":"The ferry runs until dusk.","color":"gold","italic":true}
      ]
    },
    {"title":"The far bank","body":"I sat down on the landing and waited."}
  ]
}
```

In `/wa config` choose Journal, edit a recap and open Story. The upper arrows move between the recap and chapters. The lower arrows select paragraphs. Add chapters or paragraphs, paste text or a styled component into each field, then Preview and Apply. Gates covers the entire entry. Include only what the player can already know in every chapter. For a later reveal, author a separate eligible recap. The journal never appends private archive entries automatically.

The recap and each chapter accept 1 to 64 paragraphs. Omit `chapters` or provide 1 to 15 chapters. The compiled presentation must fit 48,000 JSON characters including formatting. Extremely long campaigns can use separate milestone entries.

### Choosing a recap

The server sends only the winning page when requested. The button disappears if nothing qualifies. A later entry might use these fields alongside its own ID, kind and body.

```json
{"order":10,"conditions":[{"type":"worldawakened:narrative_completed","parameters":{"narrative":"fieldguide:lantern"}}]}
```

All conditions must pass. Up to 32 are allowed. Use the `worldawakened` namespace and one namespaced value per node.

| Condition | Parameter | Meaning |
| --- | --- | --- |
| `stage_unlocked` | `stage` | Visible, enabled and currently active for the effective progression owner |
| `ascension_reward_owned` | `reward` | Personally chosen reward |
| `narrative_viewed` | `narrative` | Personally opened or finished, possibly dismissed before a reveal |
| `narrative_completed` | `narrative` | Personally finished |
| `player_flag` | `flag` | Explicit personal fact recorded by a trusted script or operator |

Use `/wa knowledge @s flag fieldguide:read_letter` or `net.sprocketgames.worldawakened.progression.FieldNotes.flag(player, id)` once the player has learned that fact. Repeats are harmless. A shared quest completion alone cannot establish that someone read a letter.

The highest eligible main `order` wins (0 to 1000000). A `branch:true` variation can replace only a qualified main at that same order. Ties within each kind use ascending ID. Require conditions for branches and nonzero orders. Include all necessary gates for skippable milestones. Avoid putting unrelated arcs at the same order. Removing a definition hides it. Keep IDs stable when changing prose.

## Bestiary

The Journal's Field Notes button shows `[!]` while any discovered note is unread. Each unread note has the same prefix in the list. Both markers use the Ascension theme colour `colors.journal_unread`, which defaults to gold. Opening a note clears its marker, and the button clears after the last unread note is opened.

Save `data/worldawakened/journal_entries/defaults/bulwark.json` with the matching enabled mutator.

```json
{"id":"worldawakened:defaults/bulwark","kind":"bestiary","display_name":"Bulwark","tell":"The first blow barely makes a dent.","observation":"I heard the shield crack before I saw it give way.","response":"Keep your distance between strikes and wait for the shield to break."}
```

Both kinds accept `display_name`, `image`, `theme` and `enabled`. Only catalogue mutations you want players to identify. Discovery requires actual personal damage in either direction, including fatal hits and projectiles with a matching owner. Sight alone, pets, nearby spawns, spectator observations and invisible attackers do not grant entries. Stacked mutations each need an applied component. Unread pages appear first. Opening one clears only its own marker. The list shows up to 512 entries. IDs persist across deaths, team changes and restarts. A renamed ID is a new discovery. Restoring the original ID restores its history.

## Editing and troubleshooting

In `/wa config` choose Narratives or Journal. Edit the draft, preview, then Apply to save the world override. For translated or styled text paste the component object into the text field. Use the Delivery tab to link an advancement or stage. Use datapack JSON for advanced timing. Inspect `/wa knowledge @s inspect` before using `reset_flags` or `reset_bestiary` in place of `inspect`. Those resets are independent and leave choices and stories alone.

If a page is missing, check the server log for the definition ID, namespace, path, enabled references and schema. Reopen the journal after reload or a change of team. Verify the active phase and the individual player's receipt. Check client theme resources with a resource reload. Packs with neither entry type keep the ordinary journal.
