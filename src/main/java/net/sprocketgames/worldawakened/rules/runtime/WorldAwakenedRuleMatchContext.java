package net.sprocketgames.worldawakened.rules.runtime;

import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalLong;
import java.util.Set;

import net.minecraft.resources.Identifier;

public record WorldAwakenedRuleMatchContext(
        String eventType,
        Optional<Identifier> targetedRuleId,
        Identifier dimensionId,
        Optional<Identifier> biomeId,
        Optional<Identifier> entityTypeId,
        Set<Identifier> entityTags,
        Optional<String> playerUuid,
        Optional<String> entityUuid,
        boolean hasPlayerContext,
        boolean hasEntityContext,
        boolean entityIsBoss,
        boolean entityIsMutated,
        OptionalLong worldDay,
        OptionalDouble playerDistanceFromSpawn,
        int playerCountOnline,
        OptionalDouble localDifficulty,
        long nowMillis,
        long tick,
        Set<Identifier> worldStageSnapshot,
        Set<Identifier> playerStageSnapshot,
        WorldAwakenedRuleStateSnapshot worldRuleStateSnapshot,
        WorldAwakenedRuleStateSnapshot playerRuleStateSnapshot,
        Set<Identifier> ownedAscensionRewards,
        Set<Identifier> pendingAscensionOffers,
        Set<String> loadedMods,
        Map<String, Boolean> configToggles,
        boolean invasionActive,
        Optional<Identifier> invasionProfileId,
        Set<String> invasionTags,
        Optional<String> structureContext,
        OptionalDouble apotheosisWorldTier,
        Optional<String> apotheosisTierDetail) {
}
