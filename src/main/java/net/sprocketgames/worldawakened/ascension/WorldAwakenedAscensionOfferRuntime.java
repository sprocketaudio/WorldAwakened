package net.sprocketgames.worldawakened.ascension;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.sprocketgames.worldawakened.data.WorldAwakenedNbt;
import net.sprocketgames.worldawakened.data.definition.AscensionRewardDefinition;

public record WorldAwakenedAscensionOfferRuntime(
        String instanceId,
        Identifier offerId,
        String sourceKey,
        long grantedAtMillis,
        List<Identifier> candidateRewards,
        List<ResolvedChoice> resolvedChoices,
        Optional<Identifier> chosenRewardId,
        OptionalLong resolvedAtMillis) {
    private static final String INSTANCE_PREFIX = "wao_";
    private static final int TOKEN_LENGTH = 8;
    private static final String KEY_INSTANCE_ID = "instance_id";
    private static final String KEY_OFFER_ID = "offer_id";
    private static final String KEY_SOURCE_KEY = "source_key";
    private static final String KEY_GRANTED_AT = "granted_at";
    private static final String KEY_CANDIDATE_REWARDS = "candidate_rewards";
    private static final String KEY_CHOSEN_REWARD = "chosen_reward";
    private static final String KEY_RESOLVED_AT = "resolved_at";

    public WorldAwakenedAscensionOfferRuntime {
        candidateRewards = List.copyOf(candidateRewards);
        resolvedChoices = List.copyOf(resolvedChoices);
    }

    public WorldAwakenedAscensionOfferRuntime(
            String instanceId, Identifier offerId, String sourceKey, long grantedAtMillis,
            List<Identifier> candidateRewards, Optional<Identifier> chosenRewardId,
            OptionalLong resolvedAtMillis) {
        this(instanceId, offerId, sourceKey, grantedAtMillis, candidateRewards, List.of(), chosenRewardId, resolvedAtMillis);
    }

    public WorldAwakenedAscensionOfferRuntime withInstanceId(String newInstanceId) {
        return new WorldAwakenedAscensionOfferRuntime(
                newInstanceId,
                offerId,
                sourceKey,
                grantedAtMillis,
                candidateRewards,
                resolvedChoices,
                chosenRewardId,
                resolvedAtMillis);
    }

    public static WorldAwakenedAscensionOfferRuntime pending(
            String instanceId,
            Identifier offerId,
            String sourceKey,
            long grantedAtMillis,
            List<Identifier> candidateRewards,
            List<ResolvedChoice> resolvedChoices) {
        return new WorldAwakenedAscensionOfferRuntime(
                instanceId,
                offerId,
                sourceKey,
                grantedAtMillis,
                candidateRewards,
                resolvedChoices,
                Optional.empty(),
                OptionalLong.empty());
    }

    public static WorldAwakenedAscensionOfferRuntime pending(
            String instanceId, Identifier offerId, String sourceKey, long grantedAtMillis,
            List<Identifier> candidateRewards) {
        return pending(instanceId, offerId, sourceKey, grantedAtMillis, candidateRewards, List.of());
    }

    public WorldAwakenedAscensionOfferRuntime resolve(Identifier chosenRewardId, long resolvedAtMillis) {
        return new WorldAwakenedAscensionOfferRuntime(
                instanceId,
                offerId,
                sourceKey,
                grantedAtMillis,
                candidateRewards,
                resolvedChoices,
                Optional.of(chosenRewardId),
                OptionalLong.of(resolvedAtMillis));
    }

    public WorldAwakenedAscensionOfferRuntime reopen() {
        return pending(instanceId, offerId, sourceKey, grantedAtMillis, candidateRewards, resolvedChoices);
    }

    public boolean resolved() {
        return chosenRewardId.isPresent();
    }

    public static boolean isOpaqueInstanceId(String instanceId) {
        if (instanceId == null || !instanceId.startsWith(INSTANCE_PREFIX) || instanceId.length() != INSTANCE_PREFIX.length() + TOKEN_LENGTH) {
            return false;
        }
        for (int index = INSTANCE_PREFIX.length(); index < instanceId.length(); index++) {
            char character = instanceId.charAt(index);
            if ((character < '0' || character > '9') && (character < 'a' || character > 'z')) {
                return false;
            }
        }
        return true;
    }

    public static String randomOpaqueInstanceId() {
        UUID uuid = UUID.randomUUID();
        long value = uuid.getMostSignificantBits() ^ uuid.getLeastSignificantBits();
        return INSTANCE_PREFIX + compactToken(value);
    }

    public static String stableOpaqueInstanceId(String seed) {
        return stableOpaqueInstanceId(seed, 0);
    }

    public static String stableOpaqueInstanceId(String seed, int salt) {
        String saltedSeed = salt <= 0 ? seed : seed + "#" + salt;
        return INSTANCE_PREFIX + compactToken(fnv1a64(saltedSeed));
    }

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString(KEY_INSTANCE_ID, instanceId);
        tag.putString(KEY_OFFER_ID, offerId.toString());
        tag.putString(KEY_SOURCE_KEY, sourceKey);
        tag.putLong(KEY_GRANTED_AT, grantedAtMillis);
        ListTag candidates = new ListTag();
        // This is a display sequence, not a set. Preserve the order chosen when the offer was granted.
        candidateRewards.forEach(id -> candidates.add(StringTag.valueOf(id.toString())));
        tag.put(KEY_CANDIDATE_REWARDS, candidates);
        ListTag resolved = new ListTag();
        for (ResolvedChoice choice : resolvedChoices) {
            CompoundTag entry = new CompoundTag();
            entry.putString("reward_id", choice.rewardId().toString());
            AscensionRewardDefinition.CODEC.encodeStart(JsonOps.INSTANCE, choice.definition()).result()
                    .ifPresent(json -> entry.putString("definition", json.toString()));
            resolved.add(entry);
        }
        tag.put("resolved_choices", resolved);
        chosenRewardId.ifPresent(rewardId -> tag.putString(KEY_CHOSEN_REWARD, rewardId.toString()));
        resolvedAtMillis.ifPresent(value -> tag.putLong(KEY_RESOLVED_AT, value));
        return tag;
    }

    public static Optional<WorldAwakenedAscensionOfferRuntime> fromTag(CompoundTag tag) {
        String instanceId = tag.getStringOr(KEY_INSTANCE_ID, "");
        if (instanceId.isBlank()) {
            return Optional.empty();
        }

        Identifier offerId = WorldAwakenedNbt.readIdentifier(tag.get(KEY_OFFER_ID)).orElse(null);
        if (offerId == null) {
            return Optional.empty();
        }

        String sourceKey = tag.getStringOr(KEY_SOURCE_KEY, "");
        if (sourceKey.isBlank()) {
            sourceKey = offerId.toString();
        }

        long grantedAt = tag.getLongOr(KEY_GRANTED_AT, 0L);
        List<Identifier> candidateRewards = new ArrayList<>();
        ListTag candidates = tag.getListOrEmpty(KEY_CANDIDATE_REWARDS);
        for (Tag candidate : candidates) {
            WorldAwakenedNbt.readIdentifier(candidate).ifPresent(candidateRewards::add);
        }

        Optional<Identifier> chosenRewardId = WorldAwakenedNbt.readIdentifier(tag.get(KEY_CHOSEN_REWARD));

        OptionalLong resolvedAt = OptionalLong.empty();
        if (tag.get(KEY_RESOLVED_AT) instanceof LongTag) {
            resolvedAt = OptionalLong.of(tag.getLongOr(KEY_RESOLVED_AT, 0L));
        }

        List<ResolvedChoice> resolvedChoices = new ArrayList<>();
        ListTag resolved = tag.getListOrEmpty("resolved_choices");
        for (int index = 0; index < resolved.size(); index++) {
            if (!(resolved.get(index) instanceof CompoundTag entry)) continue;
            Identifier rewardId = WorldAwakenedNbt.readIdentifier(entry.get("reward_id")).orElse(null);
            if (rewardId == null || !(entry.get("definition") instanceof StringTag)) continue;
            try {
                AscensionRewardDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(entry.getStringOr("definition", "")))
                        .result().filter(definition -> definition.id().equals(rewardId))
                        .ifPresent(definition -> resolvedChoices.add(new ResolvedChoice(rewardId, definition)));
            } catch (RuntimeException ignored) {
                // Broken saved generated data must not prevent player progression data from loading.
            }
        }

        return Optional.of(new WorldAwakenedAscensionOfferRuntime(
                instanceId,
                offerId,
                sourceKey,
                grantedAt,
                candidateRewards,
                resolvedChoices,
                chosenRewardId,
                resolvedAt));
    }

    public Optional<AscensionRewardDefinition> resolvedChoice(Identifier rewardId) {
        return resolvedChoices.stream().filter(choice -> choice.rewardId().equals(rewardId))
                .map(ResolvedChoice::definition).findFirst();
    }

    public record ResolvedChoice(Identifier rewardId, AscensionRewardDefinition definition) {
    }

    private static long fnv1a64(String value) {
        long hash = 0xcbf29ce484222325L;
        for (int index = 0; index < value.length(); index++) {
            hash ^= value.charAt(index);
            hash *= 0x100000001b3L;
        }
        return hash;
    }

    private static String compactToken(long value) {
        String token = Long.toUnsignedString(value, 36).toLowerCase(Locale.ROOT);
        if (token.length() > TOKEN_LENGTH) {
            token = token.substring(token.length() - TOKEN_LENGTH);
        }
        return "0".repeat(Math.max(0, TOKEN_LENGTH - token.length())) + token;
    }
}
