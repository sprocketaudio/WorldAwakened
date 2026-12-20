# World Awakened Documentation Map and Update Contract

Documentation index, read-order contract, and cross-update policy for all repository markdown docs.

- Document status: Active governance index
- Last updated: 2026-12-15
- Scope: Required documentation intake, cross-references, and currency rules

---

## 0. Purpose

This file defines:
- which docs must be read before implementation work
- how docs reference each other
- which docs must be updated together when contracts change
- the standard format expected for shared reference docs

Use this as the primary index for the `docs/` folder.

---

## 1. Documentation Intake and Routing

Use three levels of intake. Read the smallest set that can safely govern the requested change.

### Always read
1. [AGENTS.md](../AGENTS.md)
2. [README.md](../README.md) when public feature/status wording matters
3. The relevant current-contract section of [SPECIFICATION.md](SPECIFICATION.md)

### Task-specific references

| Change area | Read before implementation |
|---|---|
| Ascension presentation, theme packs and preview | [ASCENSION_THEMES.md](ASCENSION_THEMES.md), [SPECIFICATION.md](SPECIFICATION.md) section 5A, [DATAPACK_AUTHORING.md](DATAPACK_AUTHORING.md) and [Quickstarts](wiki/QUICKSTARTS.md) |
| Minecraft or NeoForge port | Target platform in [README.md](../README.md), [SPECIFICATION.md](SPECIFICATION.md), [DATAPACK_AUTHORING.md](DATAPACK_AUTHORING.md) and [Quickstarts](wiki/QUICKSTARTS.md) |
| Datapack schema, codecs, authored definitions | [DATAPACK_AUTHORING.md](DATAPACK_AUTHORING.md) plus the relevant definition/reference document |
| Mutation or Ascension component behavior, including [registered player attributes](DATAPACK_AUTHORING.md#registered-player-attributes) | [COMPONENT_REFERENCE.md](COMPONENT_REFERENCE.md), [COMPOSITION_AND_STACKING.md](COMPOSITION_AND_STACKING.md), and the relevant specification section |
| Conditions, actions, scopes | [CONDITION_REFERENCE.md](CONDITION_REFERENCE.md), [ACTION_REFERENCE.md](ACTION_REFERENCE.md), [SCOPE_MATRIX.md](SCOPE_MATRIX.md) |
| Runtime performance or validation | [PERFORMANCE_BUDGETS.md](PERFORMANCE_BUDGETS.md), [VALIDATION_AND_ERROR_CODES.md](VALIDATION_AND_ERROR_CODES.md) |
| Bundled Standard content or balance | [DEFAULT_GAMEPLAY_SPEC.md](DEFAULT_GAMEPLAY_SPEC.md), [PRESET_CATALOG.md](PRESET_CATALOG.md), [SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md](SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md) |
| Rarity, configured effects, generated combinations | [RARITY_AND_GENERATION.md](RARITY_AND_GENERATION.md) and the relevant authoring/component contract |
| Commands, debug output, or operator workflow | [DEBUG_AND_INSPECTION.md](DEBUG_AND_INSPECTION.md) and affected [wiki](wiki/README.md) pages |
| Native editor UI-only work | the editor section of [SPECIFICATION.md](SPECIFICATION.md), [SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md](SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md), and affected wiki workflow pages |

### Additional references only when affected

- [FUTURE_IDEAS.md](FUTURE_IDEAS.md) only for backlog promotion/reclassification.
- [FUTURE_ADMIN_UI.md](FUTURE_ADMIN_UI.md) only for its historical context.
- [WEB_AUTHORING_TOOL_SPEC.md](WEB_AUTHORING_TOOL_SPEC.md) only when retiring or preserving legacy web-authoring context.
- Relevant `docs/wiki/` pages whenever a user workflow, test recipe, troubleshooting path, or author mental model changes.

Task execution rule:
- Each implementation task must explicitly reference the governing docs it used.
- Do not implement against stale docs; align docs before or with code changes.

---

## 2. Documentation Set Map

For the player journal, claimed reward inspection, offer introductions, phase banner, event timer and optional Jade details, start with [the player guide](wiki/QUICKSTARTS.md#checking-your-progress), [presentation settings](ASCENSION_THEMES.md#phase-announcements-and-the-journal) and [progression modes](SPECIFICATION.md#5-progression-modes). [Exact trigger targets](DATAPACK_AUTHORING.md) and [timing counters](PERFORMANCE_BUDGETS.md#7-debug-performance-tools) cover author and operator checks.

Core contracts:
- [ASCENSION_THEMES.md](ASCENSION_THEMES.md) describes client presentation, pack assets, preview and fallback.
- [SPECIFICATION.md](SPECIFICATION.md): Primary design and runtime behavior contract.
- [DATAPACK_AUTHORING.md](DATAPACK_AUTHORING.md): Canonical datapack shape and authoring contract.
- [SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md](SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md): Active built-in gameplay and native-editor product plan.
- [DEFAULT_GAMEPLAY_SPEC.md](DEFAULT_GAMEPLAY_SPEC.md): Active bundled Standard gameplay content and provisional balance contract.
- [WEB_AUTHORING_TOOL_SPEC.md](WEB_AUTHORING_TOOL_SPEC.md): Retired hosted web-authoring pointer.
- [README.md](../README.md): Project summary and status.
- [AGENTS.md](../AGENTS.md): Contributor and coding-agent operating contract.

Shared reference docs:
- [COMPONENT_REFERENCE.md](COMPONENT_REFERENCE.md): Component IDs, schemas, status, and composition contracts.
- [COMPOSITION_AND_STACKING.md](COMPOSITION_AND_STACKING.md): Canonical duplicate/conflict/order/budget/no-op resolver contract.
- [CONDITION_REFERENCE.md](CONDITION_REFERENCE.md): Condition IDs, wrappers, and status contracts.
- [ACTION_REFERENCE.md](ACTION_REFERENCE.md): Action IDs, scope legality, and status contracts.
- [SCOPE_MATRIX.md](SCOPE_MATRIX.md): Canonical scope guarantees and legality matrix.
- [DEBUG_AND_INSPECTION.md](DEBUG_AND_INSPECTION.md): Command, trace, and provenance inspection contract.
- [PERFORMANCE_BUDGETS.md](PERFORMANCE_BUDGETS.md): Hot-path performance budgets, scope indexing rules, and runtime guardrails.
- [VALIDATION_AND_ERROR_CODES.md](VALIDATION_AND_ERROR_CODES.md): Stable diagnostics taxonomy.
- [PRESET_CATALOG.md](PRESET_CATALOG.md): Canonical preset/template catalog and status tags.
- [RARITY_AND_GENERATION.md](RARITY_AND_GENERATION.md): Rarity thresholds, configured effects, generation pools, persisted snapshots, and rarity-aware eligibility.

Friendly companion docs:
- [wiki/README.md](wiki/README.md): Human-readable wiki index and maintenance rules.
- [wiki/CONCEPTS.md](wiki/CONCEPTS.md): Plain-language mental model for progression, scopes, and ascension.
- [wiki/QUICKSTARTS.md](wiki/QUICKSTARTS.md): Shortest-path setup and testing flows.
- [wiki/OPERATOR_GUIDE.md](wiki/OPERATOR_GUIDE.md): Practical command and recovery handbook.
- [wiki/DATAPACK_COOKBOOK.md](wiki/DATAPACK_COOKBOOK.md): Copyable authoring recipes with explanations.
- [wiki/TROUBLESHOOTING.md](wiki/TROUBLESHOOTING.md): Problem-first debugging guidance.
- [wiki/FAQ.md](wiki/FAQ.md): Concise answers to common operator/author questions.

Historical and deferred scope docs:
- [HISTORICAL_DECISIONS.md](HISTORICAL_DECISIONS.md): Retired terminology, migration context, and pointers to retained implementation history.
- [CLEANUP_CAPABILITY_AUDIT.md](CLEANUP_CAPABILITY_AUDIT.md): Capability-preservation audit for the retired Difficulty Track schema cleanup.
- [TEST_SUITE_AUDIT.md](TEST_SUITE_AUDIT.md): Automated-test quality, coverage boundaries, and manual smoke-test record.
- [FUTURE_IDEAS.md](FUTURE_IDEAS.md): Non-normative backlog.
- [FUTURE_ADMIN_UI.md](FUTURE_ADMIN_UI.md): Superseded earlier in-game/admin UI proposal.

---

## 3. Cross-Update Matrix

When updating shared framework contracts (conditions/actions/scopes/status taxonomy):
- Update [SPECIFICATION.md](SPECIFICATION.md)
- Update [DATAPACK_AUTHORING.md](DATAPACK_AUTHORING.md)
- Update [CONDITION_REFERENCE.md](CONDITION_REFERENCE.md)
- Update [ACTION_REFERENCE.md](ACTION_REFERENCE.md)
- Update [SCOPE_MATRIX.md](SCOPE_MATRIX.md)
- Update [DEBUG_AND_INSPECTION.md](DEBUG_AND_INSPECTION.md)
- Update [PERFORMANCE_BUDGETS.md](PERFORMANCE_BUDGETS.md)
- Update [VALIDATION_AND_ERROR_CODES.md](VALIDATION_AND_ERROR_CODES.md)
- Update [SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md](SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md) when built-in gameplay or native-editor direction is affected
- Update [README.md](../README.md)
- Update [AGENTS.md](../AGENTS.md)

When updating component IDs/schemas/composition/runtime support:
- Update [COMPONENT_REFERENCE.md](COMPONENT_REFERENCE.md)
- Update [COMPOSITION_AND_STACKING.md](COMPOSITION_AND_STACKING.md)
- Update [DATAPACK_AUTHORING.md](DATAPACK_AUTHORING.md)
- Update [SPECIFICATION.md](SPECIFICATION.md)
- Update [PRESET_CATALOG.md](PRESET_CATALOG.md) if preset composition guidance changes
- Update [SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md](SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md) if native-editor behavior or labels change

When updating presets/templates:
- Update [PRESET_CATALOG.md](PRESET_CATALOG.md)
- Update [COMPONENT_REFERENCE.md](COMPONENT_REFERENCE.md), [CONDITION_REFERENCE.md](CONDITION_REFERENCE.md), and [ACTION_REFERENCE.md](ACTION_REFERENCE.md) if canonical mappings change
- Update [DATAPACK_AUTHORING.md](DATAPACK_AUTHORING.md) when examples or object-shape guidance changes
- Update [DEFAULT_GAMEPLAY_SPEC.md](DEFAULT_GAMEPLAY_SPEC.md) when bundled Standard definitions, rates, rewards, or event profiles change

Update [ASCENSION_THEMES.md](ASCENSION_THEMES.md) and the [Tideglass pack](../example_resourcepacks/tideglass/) when changing the Ascension presentation format.

When updating behavior that changes user understanding, testing flows, command usage, or troubleshooting:
- Update the affected docs under [wiki/README.md](wiki/README.md)
- Keep the wiki wording plain-language, example-driven, and practical
- Do not leave a concept explained only in the technical reference docs if it is likely to confuse operators or pack authors

When updating command surfaces, operator UX, or runtime output layering:
- Update [SPECIFICATION.md](SPECIFICATION.md)
- Update [DEBUG_AND_INSPECTION.md](DEBUG_AND_INSPECTION.md)
- Update affected human docs under [wiki/README.md](wiki/README.md), especially [wiki/OPERATOR_GUIDE.md](wiki/OPERATOR_GUIDE.md), [wiki/TROUBLESHOOTING.md](wiki/TROUBLESHOOTING.md), and [wiki/FAQ.md](wiki/FAQ.md)
- Update [AGENTS.md](../AGENTS.md) if the change alters contributor expectations for future command additions
- Keep the concise-vs-debug output split explicit rather than implied by examples

When updating ownership-safe reconciliation, carrier models, or mixed-mod fail-closed behavior:
- Update [SPECIFICATION.md](SPECIFICATION.md)
- Update [DEBUG_AND_INSPECTION.md](DEBUG_AND_INSPECTION.md)
- Update [VALIDATION_AND_ERROR_CODES.md](VALIDATION_AND_ERROR_CODES.md)
- Update [PERFORMANCE_BUDGETS.md](PERFORMANCE_BUDGETS.md)
- Update [DATAPACK_AUTHORING.md](DATAPACK_AUTHORING.md), [COMPONENT_REFERENCE.md](COMPONENT_REFERENCE.md), and [SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md](SIMPLIFICATION_AND_DEFAULT_GAMEPLAY.md) when authoring/runtime-surface guidance changes
- Update affected docs under [wiki/README.md](wiki/README.md), especially [wiki/TROUBLESHOOTING.md](wiki/TROUBLESHOOTING.md), [wiki/FAQ.md](wiki/FAQ.md), and [wiki/CONCEPTS.md](wiki/CONCEPTS.md)

When promoting deferred scope into active scope:
- Update [SPECIFICATION.md](SPECIFICATION.md)
- Update [README.md](../README.md)
- Update [AGENTS.md](../AGENTS.md)
- Update [FUTURE_IDEAS.md](FUTURE_IDEAS.md) and/or [FUTURE_ADMIN_UI.md](FUTURE_ADMIN_UI.md)
- Update any impacted reference docs in the same change

---

## 4. Shared Reference Doc Format Standard

These files must stay aligned to a common structure and detail level:
- [COMPONENT_REFERENCE.md](COMPONENT_REFERENCE.md)
- [COMPOSITION_AND_STACKING.md](COMPOSITION_AND_STACKING.md)
- [CONDITION_REFERENCE.md](CONDITION_REFERENCE.md)
- [ACTION_REFERENCE.md](ACTION_REFERENCE.md)
- [SCOPE_MATRIX.md](SCOPE_MATRIX.md)
- [DEBUG_AND_INSPECTION.md](DEBUG_AND_INSPECTION.md)
- [PERFORMANCE_BUDGETS.md](PERFORMANCE_BUDGETS.md)
- [VALIDATION_AND_ERROR_CODES.md](VALIDATION_AND_ERROR_CODES.md)
- [PRESET_CATALOG.md](PRESET_CATALOG.md)
- [RARITY_AND_GENERATION.md](RARITY_AND_GENERATION.md)

Required format elements:
- title and one-line purpose summary
- metadata block (`Document status`, `Last updated`, `Scope`)
- governance/maintenance section with related-doc links
- canonical rules section(s)
- contributor/update rules section

Required detail level:
- explicit status taxonomy usage (`implemented`, `planned`, `reserved`, `deprecated`) where applicable
- concrete schema/shape notes for typed nodes where applicable
- scope legality and fail-closed behavior notes where applicable
- examples for canonical usage patterns

---

## 5. Human-Friendly Wiki Doc Style Standard

These files exist to make the technical contracts understandable to real users:
- [wiki/README.md](wiki/README.md)
- [wiki/CONCEPTS.md](wiki/CONCEPTS.md)
- [wiki/QUICKSTARTS.md](wiki/QUICKSTARTS.md)
- [wiki/OPERATOR_GUIDE.md](wiki/OPERATOR_GUIDE.md)
- [wiki/DATAPACK_COOKBOOK.md](wiki/DATAPACK_COOKBOOK.md)
- [wiki/TROUBLESHOOTING.md](wiki/TROUBLESHOOTING.md)
- [wiki/FAQ.md](wiki/FAQ.md)

Required style:
- plain language before internal engine jargon
- explain why, not just what
- prefer examples, workflows, and decision rules over abstract taxonomy
- write for operators, pack authors, testers, and server owners
- explicitly call out common mistakes and recovery paths

Maintenance rule:
- if a behavior change required explanation in a conversation, testing session, or review, update the relevant wiki docs in the same task
- keep examples and commands current with the actual implemented command surface
- do not let the wiki drift into stale marketing copy or vague summaries

---

## 6. Linking and Path Rules

Inside `docs/`:
- Prefer sibling links (for example `[SPECIFICATION.md](SPECIFICATION.md)`).
- Link root docs with `../` (for example `[README.md](../README.md)` and `[AGENTS.md](../AGENTS.md)`).
- Avoid `docs/...` prefixes from inside `docs/` files.

At repository root:
- Link docs with `docs/...` paths.

---

## 7. Currency Checklist

Before merging:
1. Confirm all changed behavior/contracts are reflected in docs.
2. Confirm any affected human-facing workflows or explanations are reflected in `docs/wiki/`.
3. Confirm all cross-doc links resolve to existing files.
4. Confirm every touched doc updates its `Last updated` date when content changed.
5. Confirm reference docs remain format-aligned.
6. Confirm stale or orphan docs are removed or redirected.

The [component catalogue](COMPONENT_REFERENCE.md) covers runtime effects, their parameters and stacking. [Testing player and mob effects](wiki/DATAPACK_COOKBOOK.md#testing-player-and-mob-effects) provides short datapack examples.

## Narrative and journal work

Read [Narratives and journal](NARRATIVES_AND_JOURNAL.md) with the journal contract in SPECIFICATION, DATAPACK_AUTHORING and ASCENSION_THEMES. For recap pagination, personal chapter reads and chapter authoring, check the river example and wiki quickstart. For delivery and personal knowledge, also check ACTION_REFERENCE, CONDITION_REFERENCE, SCOPE_MATRIX, DEBUG_AND_INSPECTION and the wiki quickstart. Keep these in sync when changing the schema or receipts.

Reactive combat components are described in [the component reference](COMPONENT_REFERENCE.md#reactive-mutation-moves). Changes to their server timing, shared pauses, placement or damage geometry require corresponding authoring, validation, performance and cookbook updates.

On-hit success particles use the existing particle schema and registered effect IDs. Update the component reference, datapack guide, composition rules, performance budgets and cookbook when changing accepted-application or refresh semantics.

Barbed volley authoring and bounds are in [Component Reference](COMPONENT_REFERENCE.md#barbed-volley); the reproducible server combat check is in dev_tests/barbed.

Mutation overhead nameplates: [client settings and player guidance](wiki/QUICKSTARTS.md#mutation-nameplates) and [visibility budgets](PERFORMANCE_BUDGETS.md#mutation-nameplate-visibility).
