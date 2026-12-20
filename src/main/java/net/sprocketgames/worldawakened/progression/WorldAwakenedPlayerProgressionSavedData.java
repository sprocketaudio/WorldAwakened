package net.sprocketgames.worldawakened.progression;

import java.util.Collections;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.sprocketgames.worldawakened.ascension.ClaimSnapshot;
import net.sprocketgames.worldawakened.data.WorldAwakenedNbt;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;
import net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionOfferRuntime;

public final class WorldAwakenedPlayerProgressionSavedData extends SavedData {
    static final SavedDataType<WorldAwakenedPlayerProgressionSavedData> TYPE = new SavedDataType<>(
            WorldAwakenedConstants.id("player_progression"),
            WorldAwakenedPlayerProgressionSavedData::new,
            CompoundTag.CODEC.xmap(WorldAwakenedPlayerProgressionSavedData::fromTag, WorldAwakenedPlayerProgressionSavedData::toTag));
    private static final Map<ServerLevel, WorldAwakenedPlayerProgressionSavedData> TRANSIENT_FALLBACK =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static final String KEY_PLAYERS = "players";
    private static final String KEY_PLAYER_UUID = "player_uuid";

    private final Map<UUID, PlayerStageState> playerStates = new LinkedHashMap<>();

    public static WorldAwakenedPlayerProgressionSavedData get(ServerLevel level) {
        ServerLevel storageLevel = canonicalStorageLevel(level);
        if (storageLevel.getDataStorage() == null) {
            return TRANSIENT_FALLBACK.computeIfAbsent(
                    storageLevel,
                    ignored -> new WorldAwakenedPlayerProgressionSavedData());
        }
        return storageLevel.getDataStorage().computeIfAbsent(TYPE);
    }

    private static ServerLevel canonicalStorageLevel(ServerLevel level) {
        if (level.getServer() != null && level.getServer().overworld() != null) {
            return level.getServer().overworld();
        }
        return level;
    }

    static WorldAwakenedPlayerProgressionSavedData fromTag(CompoundTag tag) {
        WorldAwakenedPlayerProgressionSavedData data = new WorldAwakenedPlayerProgressionSavedData();
        ListTag players = tag.getListOrEmpty(KEY_PLAYERS);
        for (Tag rawEntry : players) {
            if (!(rawEntry instanceof CompoundTag entry)) {
                continue;
            }
            String rawUuid = entry.getStringOr(KEY_PLAYER_UUID, "");
            UUID playerId;
            try {
                playerId = UUID.fromString(rawUuid);
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            PlayerStageState state = new PlayerStageState(data);
            state.readFromTag(entry);
            data.playerStates.put(playerId, state);
        }
        return data;
    }

    CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        ListTag players = new ListTag();
        playerStates.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> {
                    CompoundTag playerTag = new CompoundTag();
                    playerTag.putString(KEY_PLAYER_UUID, entry.getKey().toString());
                    entry.getValue().writeToTag(playerTag);
                    players.add(playerTag);
                });
        tag.put(KEY_PLAYERS, players);
        return tag;
    }

    public Optional<PlayerStageState> getIfPresent(UUID playerId) {
        return Optional.ofNullable(playerStates.get(playerId));
    }

    public PlayerStageState getOrCreate(UUID playerId) {
        return playerStates.computeIfAbsent(playerId, ignored -> {
            setDirty();
            return new PlayerStageState(this);
        });
    }

    public Map<UUID, PlayerStageState> playerStates() {
        return Collections.unmodifiableMap(playerStates);
    }

    public static final class PlayerStageState implements WorldAwakenedProgressionState {
        private static final String KEY_UNLOCKED_STAGES = "unlocked_stages";
        private static final String KEY_UNLOCK_TIMESTAMPS = "unlock_timestamps";
        private static final String KEY_UNLOCK_SOURCES = "unlock_sources";
        private static final String KEY_ACTIVE_GROUP_STAGES = "active_group_stages";
        private static final String KEY_VISITED_DIMENSIONS = "visited_dimensions";
        private static final String KEY_TRIGGER_COOLDOWNS = "trigger_cooldowns";
        private static final String KEY_CONSUMED_ONE_SHOT_TRIGGERS = "consumed_one_shot_triggers";
        private static final String KEY_TRIGGER_COUNTERS = "trigger_counters";
        private static final String KEY_RULE_COOLDOWNS = "rule_cooldowns";
        private static final String KEY_CONSUMED_RULES = "consumed_rules";
        private static final String KEY_DEBUG_FLAGS = "debug_flags";
        private static final String KEY_PENDING_ASCENSION_OFFERS = "pending_ascension_offers";
        private static final String KEY_RESOLVED_ASCENSION_OFFERS = "resolved_ascension_offers";
        private static final String KEY_CHOSEN_ASCENSION_REWARDS = "chosen_ascension_rewards";
        private static final String KEY_FORFEITED_ASCENSION_REWARDS = "forfeited_ascension_rewards";
        private static final String KEY_PENDING_ASCENSION_OFFER_INSTANCES = "pending_ascension_offer_instances";
        private static final String KEY_RESOLVED_ASCENSION_OFFER_INSTANCES = "resolved_ascension_offer_instances";
        private static final String KEY_FORFEITED_ASCENSION_REWARDS_BY_OFFER = "forfeited_ascension_rewards_by_offer";
        private static final String KEY_ASCENSION_REWARD_UNLOCK_TIMESTAMPS = "ascension_reward_unlock_timestamps";
        private static final String KEY_ASCENSION_REWARD_SOURCES = "ascension_reward_sources";
        private static final String KEY_SUPPRESSED_ASCENSION_REWARDS = "suppressed_ascension_rewards";
        private static final String KEY_SUPPRESSED_ASCENSION_COMPONENTS = "suppressed_ascension_components";
        private static final String KEY_ASCENSION_REWARD_SUPPRESSION_TIMESTAMPS = "ascension_reward_suppression_timestamps";
        private static final String KEY_ASCENSION_COMPONENT_SUPPRESSION_TIMESTAMPS = "ascension_component_suppression_timestamps";
        private static final String KEY_CHALLENGE_MODIFIER = "challenge_modifier";
        private static final String KEY_CHALLENGE_COOLDOWN_UNTIL_MILLIS = "challenge_cooldown_until_millis";
        private static final String KEY_CHALLENGE_CHANGE_COUNT = "challenge_change_count";
        private static final String KEY_CHALLENGE_UPDATED_AT_MILLIS = "challenge_updated_at_millis";
        private static final String KEY_CHALLENGE_UPDATED_BY = "challenge_updated_by";

        private final WorldAwakenedPlayerProgressionSavedData owner;

        public final net.sprocketgames.worldawakened.narrative.NarrativeInbox narratives =
                new net.sprocketgames.worldawakened.narrative.NarrativeInbox(this::markDirty);
        final Set<Identifier> readChapters = new LinkedHashSet<>();
        final Set<Identifier> discoveries=new LinkedHashSet<>(),readDiscoveries=new LinkedHashSet<>(),journalFlags=new LinkedHashSet<>();
        private final Set<String> viewedOffers = new LinkedHashSet<>();
        public Set<String> viewedOffers() { return viewedOffers; }
        private final Map<String,ClaimSnapshot> claimHistory = new LinkedHashMap<>();
        public Map<String,ClaimSnapshot> claimHistory() { return claimHistory; }
        final JournalReads journal = new JournalReads();
        private final Set<Identifier> unlockedStages = new LinkedHashSet<>();
        private final Map<Identifier, Long> unlockTimestamps = new LinkedHashMap<>();
        private final Map<Identifier, String> unlockSources = new LinkedHashMap<>();
        private final Map<String, Identifier> activeGroupStages = new LinkedHashMap<>();

        private final Set<Identifier> visitedDimensions = new LinkedHashSet<>();
        private final Map<String, Long> triggerCooldowns = new LinkedHashMap<>();
        private final Set<String> consumedOneShotTriggers = new LinkedHashSet<>();
        private final Map<String, Integer> triggerCounters = new LinkedHashMap<>();
        private final Map<String, Long> ruleCooldowns = new LinkedHashMap<>();
        private final Set<String> consumedRules = new LinkedHashSet<>();
        private final Set<String> debugInspectionFlags = new LinkedHashSet<>();
        private final Set<Identifier> pendingAscensionOffers = new LinkedHashSet<>();
        private final Set<Identifier> resolvedAscensionOffers = new LinkedHashSet<>();
        private final Set<Identifier> chosenAscensionRewards = new LinkedHashSet<>();
        private final Set<Identifier> forfeitedAscensionRewards = new LinkedHashSet<>();
        private final Map<String, WorldAwakenedAscensionOfferRuntime> pendingAscensionOfferInstances = new LinkedHashMap<>();
        private final Map<String, WorldAwakenedAscensionOfferRuntime> resolvedAscensionOfferInstances = new LinkedHashMap<>();
        private final Map<String, Set<Identifier>> forfeitedAscensionRewardsByOffer = new LinkedHashMap<>();
        private final Map<Identifier, Long> ascensionRewardUnlockTimestamps = new LinkedHashMap<>();
        private final Map<Identifier, String> ascensionRewardSources = new LinkedHashMap<>();
        private final Set<Identifier> suppressedAscensionRewards = new LinkedHashSet<>();
        private final Map<Identifier, Set<String>> suppressedAscensionComponentsByReward = new LinkedHashMap<>();
        private final Map<Identifier, Long> ascensionRewardSuppressionTimestamps = new LinkedHashMap<>();
        private final Map<String, Long> ascensionComponentSuppressionTimestamps = new LinkedHashMap<>();
        private double challengeModifier = 1.0D;
        private long challengeCooldownUntilMillis = 0L;
        private int challengeChangeCount = 0;
        private long challengeUpdatedAtMillis = 0L;
        private String challengeUpdatedBy = "";

        private PlayerStageState(WorldAwakenedPlayerProgressionSavedData owner) {
            this.owner = owner;
        }

        private void readFromTag(CompoundTag tag) {
            discoveries.clear();readDiscoveries.clear();journalFlags.clear();
            discoveries.addAll(WorldAwakenedProgressionNbt.readIdentifierSet(tag,"discovered_mutators"));
            readDiscoveries.addAll(WorldAwakenedProgressionNbt.readIdentifierSet(tag,"read_mutators"));
            readDiscoveries.retainAll(discoveries);
            journalFlags.addAll(WorldAwakenedProgressionNbt.readIdentifierSet(tag,"journal_flags"));
            readChapters.clear();
            readChapters.addAll(WorldAwakenedProgressionNbt.readIdentifierSet(tag,"read_chapters"));
            journal.load(tag);
            claimHistory.clear();
            var history = tag.getCompoundOrEmpty("claim_history");
            for (String instance : history.keySet()) {
                ClaimSnapshot.CODEC.parse(NbtOps.INSTANCE,history.get(instance))
                        .resultOrPartial(error -> com.mojang.logging.LogUtils.getLogger().warn(
                                "Cannot load Ascension display {}. Using current definitions. {}",instance,error))
                        .ifPresent(value -> claimHistory.put(instance,value));
            }
            narratives.load(tag);
            unlockedStages.clear();
            unlockTimestamps.clear();
            unlockSources.clear();
            activeGroupStages.clear();
            visitedDimensions.clear();
            triggerCooldowns.clear();
            consumedOneShotTriggers.clear();
            triggerCounters.clear();
            ruleCooldowns.clear();
            consumedRules.clear();
            debugInspectionFlags.clear();
            pendingAscensionOffers.clear();
            resolvedAscensionOffers.clear();
            chosenAscensionRewards.clear();
            forfeitedAscensionRewards.clear();
            pendingAscensionOfferInstances.clear();
            resolvedAscensionOfferInstances.clear();
            forfeitedAscensionRewardsByOffer.clear();
            ascensionRewardUnlockTimestamps.clear();
            ascensionRewardSources.clear();
            suppressedAscensionRewards.clear();
            suppressedAscensionComponentsByReward.clear();
            ascensionRewardSuppressionTimestamps.clear();
            ascensionComponentSuppressionTimestamps.clear();
            challengeModifier = 1.0D;
            challengeCooldownUntilMillis = 0L;
            challengeChangeCount = 0;
            challengeUpdatedAtMillis = 0L;
            challengeUpdatedBy = "";

            unlockedStages.addAll(WorldAwakenedProgressionNbt.readIdentifierSet(tag, KEY_UNLOCKED_STAGES));
            unlockTimestamps.putAll(WorldAwakenedProgressionNbt.readStageLongMap(tag, KEY_UNLOCK_TIMESTAMPS));
            unlockSources.putAll(WorldAwakenedProgressionNbt.readStageStringMap(tag, KEY_UNLOCK_SOURCES));
            activeGroupStages.putAll(WorldAwakenedProgressionNbt.readStringStageMap(tag, KEY_ACTIVE_GROUP_STAGES));
            visitedDimensions.addAll(WorldAwakenedProgressionNbt.readIdentifierSet(tag, KEY_VISITED_DIMENSIONS));
            triggerCooldowns.putAll(WorldAwakenedProgressionNbt.readStringLongMap(tag, KEY_TRIGGER_COOLDOWNS));
            consumedOneShotTriggers.addAll(WorldAwakenedProgressionNbt.readStringSet(tag, KEY_CONSUMED_ONE_SHOT_TRIGGERS));
            triggerCounters.putAll(WorldAwakenedProgressionNbt.readStringIntMap(tag, KEY_TRIGGER_COUNTERS));
            ruleCooldowns.putAll(WorldAwakenedProgressionNbt.readStringLongMap(tag, KEY_RULE_COOLDOWNS));
            consumedRules.addAll(WorldAwakenedProgressionNbt.readStringSet(tag, KEY_CONSUMED_RULES));
            debugInspectionFlags.addAll(WorldAwakenedProgressionNbt.readStringSet(tag, KEY_DEBUG_FLAGS));
            pendingAscensionOffers.addAll(WorldAwakenedProgressionNbt.readIdentifierSet(tag, KEY_PENDING_ASCENSION_OFFERS));
            resolvedAscensionOffers.addAll(WorldAwakenedProgressionNbt.readIdentifierSet(tag, KEY_RESOLVED_ASCENSION_OFFERS));
            chosenAscensionRewards.addAll(WorldAwakenedProgressionNbt.readIdentifierSet(tag, KEY_CHOSEN_ASCENSION_REWARDS));
            forfeitedAscensionRewards.addAll(WorldAwakenedProgressionNbt.readIdentifierSet(tag, KEY_FORFEITED_ASCENSION_REWARDS));

            ListTag pendingRuntime = tag.getListOrEmpty(KEY_PENDING_ASCENSION_OFFER_INSTANCES);
            for (Tag raw : pendingRuntime) {
                if (!(raw instanceof CompoundTag entry)) {
                    continue;
                }
                WorldAwakenedAscensionOfferRuntime.fromTag(entry)
                        .ifPresent(runtime -> pendingAscensionOfferInstances.put(runtime.instanceId(), runtime));
            }

            viewedOffers.clear();
            viewedOffers.addAll(WorldAwakenedProgressionNbt.readStringSet(tag,"viewed_offers"));
            viewedOffers.retainAll(pendingAscensionOfferInstances.keySet());

            ListTag resolvedRuntime = tag.getListOrEmpty(KEY_RESOLVED_ASCENSION_OFFER_INSTANCES);
            for (Tag raw : resolvedRuntime) {
                if (!(raw instanceof CompoundTag entry)) {
                    continue;
                }
                WorldAwakenedAscensionOfferRuntime.fromTag(entry)
                        .ifPresent(runtime -> resolvedAscensionOfferInstances.put(runtime.instanceId(), runtime));
            }

            ListTag forfeitedByOffer = tag.getListOrEmpty(KEY_FORFEITED_ASCENSION_REWARDS_BY_OFFER);
            for (Tag raw : forfeitedByOffer) {
                if (!(raw instanceof CompoundTag entry)) {
                    continue;
                }
                String instanceId = entry.getStringOr("instance_id", "");
                if (instanceId.isBlank()) {
                    continue;
                }
                Set<Identifier> rewards = WorldAwakenedProgressionNbt.readIdentifierSet(entry, "rewards");
                if (!rewards.isEmpty()) {
                    forfeitedAscensionRewardsByOffer.put(instanceId, rewards);
                }
            }

            ascensionRewardUnlockTimestamps.putAll(WorldAwakenedProgressionNbt.readStageLongMap(tag, KEY_ASCENSION_REWARD_UNLOCK_TIMESTAMPS));
            ascensionRewardSources.putAll(WorldAwakenedProgressionNbt.readStageStringMap(tag, KEY_ASCENSION_REWARD_SOURCES));
            suppressedAscensionRewards.addAll(WorldAwakenedProgressionNbt.readIdentifierSet(tag, KEY_SUPPRESSED_ASCENSION_REWARDS));
            suppressedAscensionComponentsByReward.putAll(readSuppressedComponents(tag, KEY_SUPPRESSED_ASCENSION_COMPONENTS));
            ascensionRewardSuppressionTimestamps.putAll(
                    WorldAwakenedProgressionNbt.readStageLongMap(tag, KEY_ASCENSION_REWARD_SUPPRESSION_TIMESTAMPS));
            ascensionComponentSuppressionTimestamps.putAll(
                    WorldAwakenedProgressionNbt.readStringLongMap(tag, KEY_ASCENSION_COMPONENT_SUPPRESSION_TIMESTAMPS));
            challengeModifier = tag.getDoubleOr(KEY_CHALLENGE_MODIFIER, 1.0D);
            challengeCooldownUntilMillis = tag.getLongOr(KEY_CHALLENGE_COOLDOWN_UNTIL_MILLIS, 0L);
            challengeChangeCount = tag.getIntOr(KEY_CHALLENGE_CHANGE_COUNT, 0);
            challengeUpdatedAtMillis = tag.getLongOr(KEY_CHALLENGE_UPDATED_AT_MILLIS, 0L);
            challengeUpdatedBy = tag.getStringOr(KEY_CHALLENGE_UPDATED_BY, "");

            if (pendingAscensionOfferInstances.isEmpty() && !pendingAscensionOffers.isEmpty()) {
                for (Identifier offerId : pendingAscensionOffers) {
                    String legacyInstanceId = syntheticLegacyInstanceId(offerId, "legacy_pending");
                    pendingAscensionOfferInstances.putIfAbsent(
                            legacyInstanceId,
                            WorldAwakenedAscensionOfferRuntime.pending(
                                    legacyInstanceId,
                                    offerId,
                                    offerId.toString(),
                                    0L,
                                    List.of()));
                }
            }
            if (resolvedAscensionOfferInstances.isEmpty() && !resolvedAscensionOffers.isEmpty()) {
                for (Identifier offerId : resolvedAscensionOffers) {
                    String legacyInstanceId = syntheticLegacyInstanceId(offerId, "legacy_resolved");
                    resolvedAscensionOfferInstances.putIfAbsent(
                            legacyInstanceId,
                            WorldAwakenedAscensionOfferRuntime.pending(
                                    legacyInstanceId,
                                    offerId,
                                    offerId.toString(),
                                    0L,
                                    List.of()));
                }
            }
            migrateAscensionInstanceIds();
            rebuildAscensionSummarySets();
        }

        private void migrateAscensionInstanceIds() {
            LinkedHashSet<String> usedIds = new LinkedHashSet<>();
            Map<String, String> remappedIds = new LinkedHashMap<>();

            Map<String, WorldAwakenedAscensionOfferRuntime> migratedPending = migrateInstanceMap(
                    pendingAscensionOfferInstances,
                    usedIds,
                    remappedIds);
            Map<String, WorldAwakenedAscensionOfferRuntime> migratedResolved = migrateInstanceMap(
                    resolvedAscensionOfferInstances,
                    usedIds,
                    remappedIds);

            pendingAscensionOfferInstances.clear();
            pendingAscensionOfferInstances.putAll(migratedPending);
            resolvedAscensionOfferInstances.clear();
            resolvedAscensionOfferInstances.putAll(migratedResolved);

            if (!remappedIds.isEmpty()) {
                LinkedHashMap<String, Set<Identifier>> migratedForfeits = new LinkedHashMap<>();
                for (Map.Entry<String, Set<Identifier>> entry : forfeitedAscensionRewardsByOffer.entrySet()) {
                    String mappedId = remappedIds.getOrDefault(entry.getKey(), entry.getKey());
                    migratedForfeits.computeIfAbsent(mappedId, ignored -> new LinkedHashSet<>()).addAll(entry.getValue());
                }
                forfeitedAscensionRewardsByOffer.clear();
                forfeitedAscensionRewardsByOffer.putAll(migratedForfeits);
                markDirty();
            }
        }

        private Map<String, WorldAwakenedAscensionOfferRuntime> migrateInstanceMap(
                Map<String, WorldAwakenedAscensionOfferRuntime> source,
                Set<String> usedIds,
                Map<String, String> remappedIds) {
            LinkedHashMap<String, WorldAwakenedAscensionOfferRuntime> migrated = new LinkedHashMap<>();
            for (WorldAwakenedAscensionOfferRuntime runtime : source.values()) {
                String currentId = runtime.instanceId();
                String nextId = currentId;
                if (!WorldAwakenedAscensionOfferRuntime.isOpaqueInstanceId(currentId) || usedIds.contains(currentId)) {
                    nextId = migratedInstanceId(runtime, usedIds);
                }
                usedIds.add(nextId);
                remappedIds.put(currentId, nextId);
                migrated.put(nextId, nextId.equals(currentId) ? runtime : runtime.withInstanceId(nextId));
            }
            return migrated;
        }

        private static String migratedInstanceId(
                WorldAwakenedAscensionOfferRuntime runtime,
                Set<String> usedIds) {
            String seed = runtime.offerId()
                    + "|"
                    + runtime.sourceKey()
                    + "|"
                    + runtime.grantedAtMillis()
                    + "|"
                    + runtime.candidateRewards()
                    + "|"
                    + runtime.chosenRewardId().map(Identifier::toString).orElse("")
                    + "|"
                    + runtime.resolvedAtMillis().orElse(0L);
            int salt = 0;
            String candidate = WorldAwakenedAscensionOfferRuntime.stableOpaqueInstanceId(seed, salt);
            while (usedIds.contains(candidate)) {
                salt++;
                candidate = WorldAwakenedAscensionOfferRuntime.stableOpaqueInstanceId(seed, salt);
            }
            return candidate;
        }

        private static String syntheticLegacyInstanceId(Identifier offerId, String suffix) {
            return WorldAwakenedAscensionOfferRuntime.stableOpaqueInstanceId(offerId + "|" + suffix);
        }

        private static Map<Identifier, Set<String>> readSuppressedComponents(CompoundTag tag, String key) {
            Map<Identifier, Set<String>> values = new LinkedHashMap<>();
            ListTag entries = tag.getListOrEmpty(key);
            for (Tag raw : entries) {
                if (!(raw instanceof CompoundTag entry)) {
                    continue;
                }
                Identifier rewardId = WorldAwakenedNbt.readIdentifier(entry.get("reward_id")).orElse(null);
                if (rewardId == null) {
                    continue;
                }
                Set<String> componentKeys = WorldAwakenedProgressionNbt.readStringSet(entry, "component_keys");
                if (!componentKeys.isEmpty()) {
                    values.put(rewardId, componentKeys);
                }
            }
            return values;
        }

        private static void writeSuppressedComponents(CompoundTag tag, String key, Map<Identifier, Set<String>> values) {
            ListTag entries = new ListTag();
            values.entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> {
                        if (entry.getValue().isEmpty()) {
                            return;
                        }
                        CompoundTag value = new CompoundTag();
                        value.putString("reward_id", entry.getKey().toString());
                        WorldAwakenedProgressionNbt.writeStringSet(value, "component_keys", entry.getValue());
                        entries.add(value);
                    });
            tag.put(key, entries);
        }

        private void writeToTag(CompoundTag tag) {
            WorldAwakenedProgressionNbt.writeIdentifierSet(tag,"discovered_mutators",discoveries);
            WorldAwakenedProgressionNbt.writeIdentifierSet(tag,"read_mutators",readDiscoveries);
            WorldAwakenedProgressionNbt.writeIdentifierSet(tag,"journal_flags",journalFlags);
            WorldAwakenedProgressionNbt.writeIdentifierSet(tag,"read_chapters",readChapters);
            journal.save(tag);
            WorldAwakenedProgressionNbt.writeStringSet(tag,"viewed_offers",viewedOffers);
            var history = new CompoundTag();
            claimHistory.forEach((instance,claim) -> {
                if (resolvedAscensionOfferInstances.containsKey(instance))
                    ClaimSnapshot.CODEC.encodeStart(NbtOps.INSTANCE,claim)
                            .resultOrPartial(error -> com.mojang.logging.LogUtils.getLogger().warn(
                                    "Cannot save Ascension display {}. Using current definitions. {}",instance,error))
                            .ifPresent(value -> history.put(instance,value));
            });
            tag.put("claim_history",history);
            narratives.save(tag);
            rebuildAscensionSummarySets();
            WorldAwakenedProgressionNbt.writeIdentifierSet(tag, KEY_UNLOCKED_STAGES, unlockedStages);
            WorldAwakenedProgressionNbt.writeStageLongMap(tag, KEY_UNLOCK_TIMESTAMPS, unlockTimestamps);
            WorldAwakenedProgressionNbt.writeStageStringMap(tag, KEY_UNLOCK_SOURCES, unlockSources);
            WorldAwakenedProgressionNbt.writeStringStageMap(tag, KEY_ACTIVE_GROUP_STAGES, activeGroupStages);
            WorldAwakenedProgressionNbt.writeIdentifierSet(tag, KEY_VISITED_DIMENSIONS, visitedDimensions);
            WorldAwakenedProgressionNbt.writeStringLongMap(tag, KEY_TRIGGER_COOLDOWNS, triggerCooldowns);
            WorldAwakenedProgressionNbt.writeStringSet(tag, KEY_CONSUMED_ONE_SHOT_TRIGGERS, consumedOneShotTriggers);
            WorldAwakenedProgressionNbt.writeStringIntMap(tag, KEY_TRIGGER_COUNTERS, triggerCounters);
            WorldAwakenedProgressionNbt.writeStringLongMap(tag, KEY_RULE_COOLDOWNS, ruleCooldowns);
            WorldAwakenedProgressionNbt.writeStringSet(tag, KEY_CONSUMED_RULES, consumedRules);
            WorldAwakenedProgressionNbt.writeStringSet(tag, KEY_DEBUG_FLAGS, debugInspectionFlags);
            WorldAwakenedProgressionNbt.writeIdentifierSet(tag, KEY_PENDING_ASCENSION_OFFERS, pendingAscensionOffers);
            WorldAwakenedProgressionNbt.writeIdentifierSet(tag, KEY_RESOLVED_ASCENSION_OFFERS, resolvedAscensionOffers);
            WorldAwakenedProgressionNbt.writeIdentifierSet(tag, KEY_CHOSEN_ASCENSION_REWARDS, chosenAscensionRewards);
            WorldAwakenedProgressionNbt.writeIdentifierSet(tag, KEY_FORFEITED_ASCENSION_REWARDS, forfeitedAscensionRewards);

            ListTag pendingRuntime = new ListTag();
            pendingAscensionOfferInstances.values().forEach(runtime -> pendingRuntime.add(runtime.toTag()));
            tag.put(KEY_PENDING_ASCENSION_OFFER_INSTANCES, pendingRuntime);

            ListTag resolvedRuntime = new ListTag();
            resolvedAscensionOfferInstances.values().forEach(runtime -> resolvedRuntime.add(runtime.toTag()));
            tag.put(KEY_RESOLVED_ASCENSION_OFFER_INSTANCES, resolvedRuntime);

            ListTag forfeitedByOffer = new ListTag();
            forfeitedAscensionRewardsByOffer.entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> {
                        CompoundTag value = new CompoundTag();
                        value.putString("instance_id", entry.getKey());
                        WorldAwakenedProgressionNbt.writeIdentifierSet(value, "rewards", entry.getValue());
                        forfeitedByOffer.add(value);
                    });
            tag.put(KEY_FORFEITED_ASCENSION_REWARDS_BY_OFFER, forfeitedByOffer);

            WorldAwakenedProgressionNbt.writeStageLongMap(tag, KEY_ASCENSION_REWARD_UNLOCK_TIMESTAMPS, ascensionRewardUnlockTimestamps);
            WorldAwakenedProgressionNbt.writeStageStringMap(tag, KEY_ASCENSION_REWARD_SOURCES, ascensionRewardSources);
            WorldAwakenedProgressionNbt.writeIdentifierSet(tag, KEY_SUPPRESSED_ASCENSION_REWARDS, suppressedAscensionRewards);
            writeSuppressedComponents(tag, KEY_SUPPRESSED_ASCENSION_COMPONENTS, suppressedAscensionComponentsByReward);
            WorldAwakenedProgressionNbt.writeStageLongMap(
                    tag,
                    KEY_ASCENSION_REWARD_SUPPRESSION_TIMESTAMPS,
                    ascensionRewardSuppressionTimestamps);
            WorldAwakenedProgressionNbt.writeStringLongMap(
                    tag,
                    KEY_ASCENSION_COMPONENT_SUPPRESSION_TIMESTAMPS,
                    ascensionComponentSuppressionTimestamps);
            tag.putDouble(KEY_CHALLENGE_MODIFIER, challengeModifier);
            tag.putLong(KEY_CHALLENGE_COOLDOWN_UNTIL_MILLIS, challengeCooldownUntilMillis);
            tag.putInt(KEY_CHALLENGE_CHANGE_COUNT, challengeChangeCount);
            tag.putLong(KEY_CHALLENGE_UPDATED_AT_MILLIS, challengeUpdatedAtMillis);
            if (!challengeUpdatedBy.isBlank()) {
                tag.putString(KEY_CHALLENGE_UPDATED_BY, challengeUpdatedBy);
            }
        }

        private void rebuildAscensionSummarySets() {
            pendingAscensionOffers.clear();
            for (WorldAwakenedAscensionOfferRuntime runtime : pendingAscensionOfferInstances.values()) {
                pendingAscensionOffers.add(runtime.offerId());
            }

            resolvedAscensionOffers.clear();
            chosenAscensionRewards.clear();
            for (WorldAwakenedAscensionOfferRuntime runtime : resolvedAscensionOfferInstances.values()) {
                resolvedAscensionOffers.add(runtime.offerId());
                runtime.chosenRewardId().ifPresent(chosenAscensionRewards::add);
            }

            LinkedHashSet<Identifier> mergedForfeited = new LinkedHashSet<>(forfeitedAscensionRewards);
            forfeitedAscensionRewardsByOffer.values().forEach(mergedForfeited::addAll);
            forfeitedAscensionRewards.clear();
            forfeitedAscensionRewards.addAll(mergedForfeited);

            ascensionRewardUnlockTimestamps.keySet().removeIf(rewardId -> !chosenAscensionRewards.contains(rewardId));
            ascensionRewardSources.keySet().removeIf(rewardId -> !chosenAscensionRewards.contains(rewardId));
            suppressedAscensionRewards.retainAll(chosenAscensionRewards);
            suppressedAscensionComponentsByReward.keySet().removeIf(rewardId -> !chosenAscensionRewards.contains(rewardId));
            suppressedAscensionComponentsByReward.values().forEach(keys -> keys.removeIf(key -> key == null || key.isBlank()));
            suppressedAscensionComponentsByReward.entrySet().removeIf(entry -> entry.getValue().isEmpty());
            ascensionRewardSuppressionTimestamps.keySet().removeIf(rewardId -> !chosenAscensionRewards.contains(rewardId));
            ascensionComponentSuppressionTimestamps.keySet().removeIf(this::suppressionTimestampTargetMissing);
        }

        private boolean suppressionTimestampTargetMissing(String target) {
            if (target == null || target.isBlank()) {
                return true;
            }
            if (target.startsWith("reward|")) {
                Identifier rewardId = Identifier.tryParse(target.substring("reward|".length()));
                return rewardId == null || !chosenAscensionRewards.contains(rewardId);
            }
            if (target.startsWith("component|")) {
                int divider = target.indexOf('|', "component|".length());
                if (divider <= "component|".length()) {
                    return true;
                }
                Identifier rewardId = Identifier.tryParse(target.substring("component|".length(), divider));
                String componentKey = target.substring(divider + 1);
                if (rewardId == null || componentKey.isBlank()) {
                    return true;
                }
                return !suppressedAscensionComponentsByReward.getOrDefault(rewardId, Set.of()).contains(componentKey);
            }
            return true;
        }

        @Override
        public Set<Identifier> unlockedStages() {
            return unlockedStages;
        }

        @Override
        public Map<Identifier, Long> unlockTimestamps() {
            return unlockTimestamps;
        }

        @Override
        public Map<Identifier, String> unlockSources() {
            return unlockSources;
        }

        @Override
        public Map<String, Identifier> activeGroupStages() {
            return activeGroupStages;
        }

        public Set<Identifier> visitedDimensions() {
            return visitedDimensions;
        }

        public Map<String, Long> triggerCooldowns() {
            return triggerCooldowns;
        }

        @Override
        public Set<String> consumedOneShotTriggers() {
            return consumedOneShotTriggers;
        }

        @Override
        public Map<String, Integer> triggerCounters() {
            return triggerCounters;
        }

        @Override
        public Map<String, Long> ruleCooldowns() {
            return ruleCooldowns;
        }

        @Override
        public Set<String> consumedRules() {
            return consumedRules;
        }

        public Set<String> debugInspectionFlags() {
            return debugInspectionFlags;
        }

        public Set<Identifier> pendingAscensionOffers() {
            return pendingAscensionOffers;
        }

        public Set<Identifier> resolvedAscensionOffers() {
            return resolvedAscensionOffers;
        }

        public Set<Identifier> chosenAscensionRewards() {
            return chosenAscensionRewards;
        }

        public Set<Identifier> forfeitedAscensionRewards() {
            return forfeitedAscensionRewards;
        }

        public Map<String, WorldAwakenedAscensionOfferRuntime> pendingAscensionOfferInstances() {
            return pendingAscensionOfferInstances;
        }

        public Map<String, WorldAwakenedAscensionOfferRuntime> resolvedAscensionOfferInstances() {
            return resolvedAscensionOfferInstances;
        }

        public Map<String, Set<Identifier>> forfeitedAscensionRewardsByOffer() {
            return forfeitedAscensionRewardsByOffer;
        }

        public Map<Identifier, Long> ascensionRewardUnlockTimestamps() {
            return ascensionRewardUnlockTimestamps;
        }

        public Map<Identifier, String> ascensionRewardSources() {
            return ascensionRewardSources;
        }

        public Set<Identifier> suppressedAscensionRewards() {
            return suppressedAscensionRewards;
        }

        public Map<Identifier, Set<String>> suppressedAscensionComponentsByReward() {
            return suppressedAscensionComponentsByReward;
        }

        public Map<Identifier, Long> ascensionRewardSuppressionTimestamps() {
            return ascensionRewardSuppressionTimestamps;
        }

        public Map<String, Long> ascensionComponentSuppressionTimestamps() {
            return ascensionComponentSuppressionTimestamps;
        }

        public double challengeModifier() {
            return challengeModifier;
        }

        public void setChallengeModifier(double challengeModifier) {
            this.challengeModifier = challengeModifier;
        }

        public long challengeCooldownUntilMillis() {
            return challengeCooldownUntilMillis;
        }

        public void setChallengeCooldownUntilMillis(long challengeCooldownUntilMillis) {
            this.challengeCooldownUntilMillis = challengeCooldownUntilMillis;
        }

        public int challengeChangeCount() {
            return challengeChangeCount;
        }

        public void setChallengeChangeCount(int challengeChangeCount) {
            this.challengeChangeCount = challengeChangeCount;
        }

        public long challengeUpdatedAtMillis() {
            return challengeUpdatedAtMillis;
        }

        public void setChallengeUpdatedAtMillis(long challengeUpdatedAtMillis) {
            this.challengeUpdatedAtMillis = challengeUpdatedAtMillis;
        }

        public String challengeUpdatedBy() {
            return challengeUpdatedBy;
        }

        public void setChallengeUpdatedBy(String challengeUpdatedBy) {
            this.challengeUpdatedBy = challengeUpdatedBy == null ? "" : challengeUpdatedBy;
        }

        @Override
        public void markDirty() {
            owner.setDirty();
        }
    }
}

