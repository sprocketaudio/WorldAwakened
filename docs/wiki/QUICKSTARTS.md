# Quickstarts

Shortest-path guides for the most common first-time workflows.

- Document status: Active friendly quickstart guide
- Last updated: 2026-12-15
- Scope: Setup, first datapack, first tests, and first recovery loop

---

## 1. Start With The Built-In Standard Experience

This is the cleanest first sanity check.

Goal:
- confirm the mod loads
- confirm the bundled Standard profile validates and affects new natural hostile spawns conservatively

Steps:
1. Use Java 25 and install the same World Awakened JAR on the client and server with NeoForge 26.1.2.126 or later for Minecraft 26.1.2.
2. Start a new test world. Keep older worlds backed up separately. This version has no automatic migration for World Awakened saves from older versions of Minecraft.
3. Do not install any custom World Awakened datapack yet.
4. Run:

```text
/wa reload validate
```

What you should expect:
- no validation errors
- bundled `worldawakened:defaults/...` stages, triggers, mutators, pools, Ascension choices, loot profiles, and invasion profiles are loaded
- after world day 3, eligible natural Overworld hostile spawns have a small mutation chance
- reaching later milestones raises the final per-spawn rates; S4+ can very rarely choose a curated two-mutator pool
- Hindering on-hit effects begin at S2, rare Vampiric enemies at S3, Volatile death explosions at S4, and curated ability combinations at S5
- mutated mobs have visible composed names and existing glow/particle tells; existing custom names are preserved
- the Ignition, Fracture, and World Awakened phases each grant one personal one-of-three Ascension offer
- mutated kills can add small stage-bounded bonus materials
- S4+ can schedule infrequent warning-backed pressure events while players are present in the affected dimension

Spawner and trial-spawner mobs are excluded. Ordinary pools apply one mutator and only explicitly weighted curated pools may apply two.

## 2. Install The Optional Example Pack

Goal:
- load authored content deliberately
- verify the pack install path is correct

Steps:
1. Copy [example_datapacks/worldawakened_example_pack](../../example_datapacks/worldawakened_example_pack) into your world's `datapacks/` folder. Check that `pack.mcmeta` sits beside `data/` and uses `[101, 1]` for both `min_format` and `max_format`.
2. Run:

```text
/reload
/wa reload validate
```

What you should expect:
- datapack validation succeeds
- the loaded counts now include authored objects from the example pack

If it does not load, go to [TROUBLESHOOTING.md](TROUBLESHOOTING.md).

## 3. Install A Local Test Pack

Goal:
- load a pack you control so your test IDs and outcomes are predictable

Steps:
1. Copy your chosen World Awakened datapack into your world's `datapacks/` folder. Check that `pack.mcmeta` sits beside `data/` and uses `[101, 1]` for both `min_format` and `max_format`.
2. Run:

```text
/reload
/wa reload validate
```

What you should expect:
- `errors=0`
- loaded counts include your authored objects (for example stages, trigger rules, rules, rewards, and offers)

## 4. First Per-Player Stage Test

New native configurations default to `progression.mode = "per_player"`.

Goal:
- prove one player owns their own stage state
- prove the authored trigger matches the event source you expect

Steps:
1. Reset cleanly:

```text
/wa debug reset player Dev all
```

2. Inspect the starting state:

```text
/wa stage list player Dev
/wa dump active_rules player Dev
```

3. Fire a player-scoped manual trigger from a real player context:

```text
/wa trigger fire <trigger_id> player Dev
```

4. Recheck state:

```text
/wa stage list player Dev
/wa ascension pending Dev
```

What you should expect:
- the trigger matches because it is authored as `source_scope: "player"`
- the stage unlocks in Dev's personal progression bucket
- Dev receives the pending ascension offer because ascension is player-scoped

If that feels surprising, read [CONCEPTS.md](CONCEPTS.md).

## 5. Optional Per-Server Stage Test

Use this only when your config has `progression.mode = "global"`.

Goal:
- prove stage state is shared globally

Suggested flow:
1. Switch progression mode to `global` in config before progression history exists.
2. Restart the game/server.
3. Use explicit player-targeted commands:

```text
/wa stage list global
/wa trigger fire <trigger_id> player Dev
/wa stage list global
```

What you should expect:
- the shared stage state changes
- other players share that unlock

## 5A. First Apotheosis Derived-Stage Test

Use this when:
- Apotheosis compat is installed and active
- `compat.apotheosis.mode` is `derived_stage` or `hybrid`
- your integration profile uses `stage_hooks` with `worldawakened:tier_threshold_unlock`

Goal:
- prove an external Apotheosis tier threshold can unlock a normal WA stage

Steps:
1. Verify compat is active:

```text
/wa compat list
/wa apotheosis tier inspect Dev
```

2. Change the Apotheosis tier for your test player by whatever operator method your pack/mod setup exposes.
3. Inspect the compat state again:

```text
/wa apotheosis tier inspect Dev
/wa debug compat evaluate <integration_id> player Dev
```

4. Recheck the affected WA stage bucket:

```text
/wa stage list global
```

or:

```text
/wa stage list player Dev
```

What you should expect:
- the tier inspect output shows the new Apotheosis tier
- the compat debug output shows the compiled stage-hook threshold mapping
- the matching WA stage unlocks automatically without needing a separate WA trigger command

## 6. First Ascension Choice Test

Click **Open** on the chat notice or run `/wa ascension open`. Hover a reward or use the arrow keys. Click a card or press Enter to select it. **Details** (called **Inspect** in MainFrame) or **D** opens the full text. The reward icon stays in view while you read. A bar on the right shows how much text is left. Use the mouse wheel or arrow keys to scroll and Escape to go back. Page Up and Page Down switch card pages. Tab and Shift+Tab move between controls.

Check the selected name and permanent-choice warning. **Confirm Ascension** spends the offer. A pending reply means the server is still checking it. **Decide Later** or Escape before confirming keeps the same choices for your next visit. Closing after sending a request cannot cancel a choice the server accepts. Dismiss the completion animation at any time.

For a harmless practice run as an operator, use **/wa config > Ascension > Theme & Preview > Preview**. Pick any card and confirm in preview to see the celebration. Press **R** to replay. For different styles, reduced motion or muted sounds see [Ascension themes](../ASCENSION_THEMES.md).

Goal:
- prove one player can receive and resolve one personal ascension offer

Steps:
1. Make sure Dev has a pending offer:

```text
/wa ascension pending Dev
/wa ascension inspect Dev
```

2. Either note the runtime `instance_id`, or use the simpler `active` command.
3. Runtime `instance_id` values are opaque command-safe IDs, so you can paste or type them directly if you need the exact instance.
4. Choose one reward ID from your loaded offer:

```text
/wa ascension choose Dev <instance_id> <reward_id>
```

or:

```text
/wa ascension active Dev <reward_id>
```

5. Inspect again:

```text
/wa ascension inspect Dev
```

What you should expect:
- exactly one chosen reward
- the offer moves to resolved
- the other rewards are recorded as forfeited for that offer instance

## 7. First Safe Recovery Loop

Goal:
- recover from a bad test without deleting the whole world immediately

### Reopen a bad ascension resolution

```text
/wa ascension reopen Dev <instance_id>
```

Use this when:
- the wrong reward was chosen
- you want the same offer instance pending again

### Clear a bad ascension instance entirely

```text
/wa ascension clear Dev <instance_id>
```

Use this when:
- the instance itself is bad or stale
- you do not want to reopen it

### Reset a whole section for clean testing

```text
/wa debug reset global all
/wa debug reset player Dev all
```

Use this when:
- you want a broad clean rerun
- you are in active development, not live operations

## 8. Configuration Editing Status

Run `/wa config` as an operator (or as the owner of a singleplayer world). It opens the WorldAwakened profile dashboard. Use Global Settings for intensity and system controls, World Phases for the milestone timeline and mutation dimensions, Mob Mutations for a phase's dimension-specific named mob configurations, or Ascension for permanent player choices and their availability.

In Ascension, select or create an offer. The detail order is **General**, **Ascension Choices**, then **When to Offer**. Use **Add / Remove** to open the reward selector. There you can choose loaded rewards, create a choice with up to twelve live effects including registered attribute modifiers, edit a compact choice, or delete/restore world-authored reward data with confirmation. Reward rows summarize their effects. Changes remain part of the local offer draft until Apply, then the offer and reward definitions save together. For the simplest availability, choose **When World Phase unlocks** and select a phase. Choose custom conditions only when the offer should be independent; the AND/OR control stays visible, gold separators show how rows combine, and **Copy from World Phase** copies the current conditions without keeping them linked. Keep **Once per player** unless distinct authored sources should intentionally grant the same offer again.

In World Phases, expand **Phases**, select a phase, and edit General, Mob Mutation Dimensions, then Unlock Conditions on the right. Rows show On/Off; the selected row also shows amber Unsaved and its ordering arrows. Configure one to three automatic conditions and choose **All conditions (AND)** or **Any condition (OR)**. AND remembers each completed condition, so day 20 and entering the Nether may happen in either order. Starting Phase and Manual are single modes. The list intentionally does not show runtime unlock ticks. Use **+ Phase** to create one, **Apply** or **Discard Changes** for the current draft, **Restore Source** for an override, and the separately confirmed **Reset All Defaults** only when the entire WorldAwakened editor state should return to bundled defaults.

In Mob Mutations, expand **World Phases** or **Pressure Events** in the left browser. Search and select either kind of entry; both open in the same right-hand editor, while their gameplay eligibility remains independent. For a World Phase, choose the configured Dimension first and the named Mob Config second. The On/Off text beside the selector is status only. Open the Mob Config selector to select, create, rename, enable, disable, remove, or restore a configuration; selecting it does not toggle it. Back in the editor, change mutation and additional chances, maximum mutations, eligible living mobs, mutator weights, or rare combinations. The **Mutators** area has **Curated** and **Generated** tabs. Curated contains the current selected-mutator and rare-combination controls; **Defined** combinations mean only the combinations listed there can occur. Generated selects reusable configured effects, their relative weights, and the minimum/maximum generated combination size. In **Add / Remove**, use **+ Effect** to choose an effect type, then configure its gameplay values, power contribution, selection weight, and optional name descriptor. **Edit** changes that same reusable effect; **X** removes a world-authored effect, while a bundled effect is removed from this pool by clearing its checkbox. The effect picker shows every registered component; rows without a safe live handler remain muted and unavailable. Choosing Curated or Generated changes the local source mode only when you apply; an existing advanced Mixed pool is left alone until you explicitly choose a source. A disabled configuration stays visible and editable; its preview remains the configured theoretical result even though its live gameplay chance is zero. **Apply** validates and publishes the draft, **Discard Changes** reloads the current server value without leaving, and **Restore Built-in** removes the selected source-backed override or restores a removed source-backed Mob Config. Hidden datapack conditions are preserved.

To build from scratch, choose the active profile and select Start Empty. Create or select a World Phase, choose **Mob mutation dimensions**, and select the installed dimensions that phase should affect. Apply the phase, open Mob Mutations, choose the phase and dimension, then edit Default Mobs or add a named specialised configuration. If a phase has no settings, **Add Mob Settings** opens the dimension picker directly. New specialised configurations are clean rather than copies: they start disabled with no eligible mobs or mutators, so configure both before enabling them. Pressure-event configurations remain independent.

### Manual profile-editor test checklist

These checks require a live client/server and are not replaced by unit tests:

1. In singleplayer, Start Empty, create `The Awakening`, choose Enter Dimension and The Nether, create `Nether Difficulty`, add a tier using that stage, select Nether mobs/mutators, and Apply.
2. Leave and reopen the world, then confirm the stage, trigger, track, tier, weights, and profile choice remain. Run `/reload` and confirm they remain again.
3. Enter the Nether and confirm the phase unlocks. With later phases unlocked—including unlocking a milestone out of order—use mutation debug evaluation to confirm only the current phase's ordinary configurations qualify.
4. Reuse the same stage in a second track, remove either tier, and confirm the other track and shared stage are unchanged.
5. Try deleting a referenced stage and confirm the dependency message blocks it. Rename its display name and confirm both tracks still reference it.
6. On a dedicated server, confirm a non-operator cannot open/apply the editor, two operators receive a stale-revision rejection instead of overwriting each other, and restart persistence matches singleplayer.
7. Test both GLOBAL and PER_PLAYER progression. In PER_PLAYER, verify two players advance independently and unattributed spawn context remains fail-closed. Complete an advancement before joining/rejoining and verify supported advancement reconciliation.
8. Repeat the screens at small GUI scales/resolutions. Verify search focus, row scrolling, visible scrollbars, fixed footer controls, confirmation screens, Cancel, Revert, and validation errors remain usable.

Global Settings covers intensity, bundled gameplay, mutation enablement/frequency/caps, pressure events, Ascension, and Per Player / Per Server progression mode. Standard remains the only bundled profile; advanced generic rule authoring and unsupported component handlers remain datapack-only. External datapacks keep normal priority semantics, and editor overrides never rewrite their files.

## 9. Where To Go Next

- For command usage: [OPERATOR_GUIDE.md](OPERATOR_GUIDE.md)
- For authored examples: [DATAPACK_COOKBOOK.md](DATAPACK_COOKBOOK.md)
- For failures and odd behavior: [TROUBLESHOOTING.md](TROUBLESHOOTING.md)
- For concise answers: [FAQ.md](FAQ.md)

## Checking your progress

Press **J** or type `/wa journal`. You can rebind **Open progression journal** in Controls. The left column shows your latest eligible phase under **Latest Entry**, followed by your claimed rewards. Scroll the left column to read the full phase description. Check **The Story So Far** for campaign history when the pack provides it. Scroll over either column independently, or choose a column with Left or Right and use Page Up or Page Down.

Watch for a small book beside the hotbar. Its **gold !** points to new entries. Opening the journal acknowledges your phase updates together and marks the chapter linked to **Latest Entry** as read. Earlier unread chapters keep their markers. If **The Story So Far** still has a gold **[!]**, choose **Chapters** to find unread chapters or **Full story** to start with the first one. Reach the last page of each remaining chapter to clear its marker. Quick recap leaves those markers alone. Your teammates keep their own markers. A **purple diamond** means one or more rewards are waiting. Both symbols can appear together. Rejoining restores outstanding reminders. Existing progress starts quietly when you upgrade or first join a team.

Click an underlined reward or use Down and Enter to inspect it. Back returns to the journal. You cannot change the decision here. Older saves use the information still available. **Active bonuses** includes permanent abilities and combined bonuses such as extra experience. Hover over effects for details about when they apply.

On a new offer, the story waits until you click or press Space. Follow the prompt in the bottom right to turn each page and open the cards. Use the arrows or Page Up and Page Down to check every choice before confirming. Press D to inspect the full story and mechanics. Press D or Escape to return to the cards. The glowing **View Ascension** button opens the next waiting choice. Use **Decide Later** to leave it pending. Party members choose their own rewards.

**Moving or hiding reminders**

Open **Mods → World Awakened → Config → Client**. Choose either side of the hotbar, any corner or Disabled. Positive offsets move right and down in scaled GUI pixels. You can hide the key, either badge, the pulse or the reading prompt. The stage banner lasts eight seconds by default and waits while a screen is open or the HUD is hidden. Set the duration to 1–60 seconds or disable stage toasts entirely.

**For operators**  In `/wa config`, open **Global Settings**, enter a **Journal title** and click **Apply**. Everyone sees the new heading the next time they open the journal. Clear the field and apply again to restore the translated default.

The timer at the top left warns you before pressure increases. **Time remaining** means the event is active. Leaving the affected dimension hides the timer. Returning while still eligible restores it. With Jade installed, look at a mutated mob and use Jade's details key for more abilities.

### Mutation nameplates

In **Mods → World Awakened → Config → Client**, **Show WA mutation nameplates** controls overhead mutation names. **WA mutation nameplate distance (blocks)** defaults to 12 and accepts 1–64. Names require a clear view from the camera, so walls and floors hide them. Third-person camera distance counts too. Disabling overhead names does not rename mobs, hide their mutation outlines or change Field Notes. **Jade: Show mutation details** is a separate setting for the mob you are targeting. Ordinary named mobs retain their normal nameplates. These controls also apply to saved mutated mobs and replicas that gained a mutation.

## Checking weighted Ascension offers

Close an offer and reopen it after a restart. The same cards should appear in the same order. A copied world keeps the original draws. Create a fresh world for an independent draw, even if you reuse the terrain seed. Two draws can still match by chance. Existing worlds keep their pending cards and earlier choices after updating.

## Testing journal pages

To test a large ending image, open the narrative page’s **Artwork** tab. Enter a resource-pack PNG and set **Max image size** to 384. Preview at both a low and a high GUI scale to check the image, text and Done button.

To test a story that can play while Ascensions are deferred, enable **With pending choices** on its Narrative Delivery tab. Leave two offers pending, close the choice screen and wait in a safe spot. The story should play and both offers should remain in the Journal. With the setting off, the story waits for the offers to be resolved.

Install the [river example](../../example_datapacks/journal) in a test world and run `/reload`. Press J and choose The Story So Far. Choose Full story to read both chapters. Switch to Quick recap and back to check your place. Close the reader and preview `/wa narrative preview fieldguide:lantern` and check that your recap stays the same. Grant it with `/wa narrative grant @s fieldguide:lantern`, open Stories and finish both pages. Open J again to see the later recap.

With Standard enabled, fight a creature carrying Bulwark. Look for the small exclamation mark inside Bestiary. Open the page and return to the list. Walking past a creature alone leaves it undiscovered.
