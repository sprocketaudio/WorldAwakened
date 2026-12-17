package net.sprocketgames.worldawakened.ascension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionService.ChooseStatus;
import net.sprocketgames.worldawakened.carrier.WorldAwakenedOwnedCarrierAttachments;
import net.sprocketgames.worldawakened.carrier.WorldAwakenedOwnedCarrierState;
import net.sprocketgames.worldawakened.config.WorldAwakenedFeatureGates;
import net.sprocketgames.worldawakened.data.definition.AscensionOfferDefinition;
import net.sprocketgames.worldawakened.data.definition.AscensionRewardDefinition;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedCompiledData;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackService;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackSnapshot;
import net.sprocketgames.worldawakened.debug.WorldAwakenedValidationSummary;
import net.sprocketgames.worldawakened.progression.WorldAwakenedPlayerProgressionSavedData;
import net.sprocketgames.worldawakened.progression.WorldAwakenedStageService;

class AscensionScreenAuthorityTest {
    private static final String INSTANCE = "wao_abcdefgh";
    private static final Identifier OFFER = Identifier.parse("demo:offer");
    private static final Identifier FROZEN = Identifier.parse("worldawakened:generated/wao_abcdefgh/0");
    private static final Identifier OTHER = Identifier.parse("demo:other");

    private final ServerLevel level = mock(ServerLevel.class);
    private final WorldAwakenedDatapackService data = new WorldAwakenedDatapackService();
    private final WorldAwakenedAscensionService service = new WorldAwakenedAscensionService(
            data, mock(WorldAwakenedStageService.class));

    @Test
    void reloadReopenAndReconnectCannotChangeGeneratedValuesOrAcceptOldAttempts() {
        publish();
        var player = player(UUID.randomUUID());
        var state = state(player);
        var frozen = restoredOffer();
        state.pendingAscensionOfferInstances().put(INSTANCE, frozen);
        var first = service.activeOfferView(level, player).orElseThrow().payload();
        var reopened = service.activeOfferView(level, player).orElseThrow().payload();
        assertFalse(first.reopened());
        assertTrue(reopened.reopened());
        assertEquals(first.choices(), reopened.choices());
        assertNotEquals(first.revision(), reopened.revision());
        assertEquals("demo:eclipse", first.theme());
        assertEquals("+2.375", first.choices().getFirst().effects().getFirst().value());
        assertEquals("Wind", first.choices().getFirst().name());
        assertEquals(ChooseStatus.REJECTED, service.chooseFromScreen(player, INSTANCE, FROZEN, first.revision()).status());

        publish();
        assertEquals(ChooseStatus.REJECTED, service.chooseFromScreen(player, INSTANCE, FROZEN, reopened.revision()).status());
        var refreshed = service.activeOfferView(level, player).orElseThrow().payload();
        assertEquals(first.choices(), refreshed.choices());
        var reconnected = player(player.getUUID());
        assertEquals(ChooseStatus.REJECTED, service.chooseFromScreen(reconnected, INSTANCE, FROZEN, refreshed.revision()).status());
        var afterReconnect = service.activeOfferView(level, reconnected).orElseThrow().payload();
        assertEquals(first.choices(), afterReconnect.choices());
        assertTrue(state.chosenAscensionRewards().isEmpty());
        assertEquals(frozen, state.pendingAscensionOfferInstances().get(INSTANCE));

        // Reopening a resolved offer can retain its ID and definition while replacing its runtime.
        state.pendingAscensionOfferInstances().put(INSTANCE, frozen.resolve(FROZEN, 5L).reopen());
        assertEquals("pending_instance_missing_or_stale", service.chooseFromScreen(reconnected, INSTANCE, FROZEN,
                afterReconnect.revision()).detail());
    }

    @Test
    void onlyCurrentOwnerCanConfirmAndPointsAreAppliedOnceBeforeSuccess() {
        publish();
        var first = player(UUID.randomUUID());
        var second = player(UUID.randomUUID());
        var state = state(first);
        state.pendingAscensionOfferInstances().put(INSTANCE, restoredOffer());
        state(second).pendingAscensionOfferInstances().put(INSTANCE, restoredOffer());
        var screen = service.activeOfferView(level, first).orElseThrow().payload();
        var other = service.activeOfferView(level, second).orElseThrow().payload();
        var health = first.getAttribute(Attributes.MAX_HEALTH);
        double before = health.getValue();

        try (var gates = mockStatic(WorldAwakenedFeatureGates.class)) {
            gates.when(WorldAwakenedFeatureGates::modEnabled).thenReturn(true);
            gates.when(WorldAwakenedFeatureGates::ascensionEnabled).thenReturn(false);
            assertEquals("ascension_disabled", service.chooseFromScreen(first, INSTANCE, FROZEN, screen.revision()).detail());
            gates.when(WorldAwakenedFeatureGates::ascensionEnabled).thenReturn(true);
            assertEquals(ChooseStatus.REJECTED, service.chooseFromScreen(second, INSTANCE, FROZEN, screen.revision()).status());
            assertEquals("reward_not_in_offer", service.chooseFromScreen(first, INSTANCE, OFFER, screen.revision()).detail());
            assertEquals("view_expired", service.chooseFromScreen(first, "preview", FROZEN, 0L).detail());
            state.forfeitedAscensionRewards().add(FROZEN);
            assertEquals("reward_ineligible", service.chooseFromScreen(first, INSTANCE, FROZEN, screen.revision()).detail());
            state.forfeitedAscensionRewards().clear();
            assertEquals(before, health.getValue());
            assertEquals(ChooseStatus.ACCEPTED, service.chooseFromScreen(first, INSTANCE, FROZEN, screen.revision()).status());
            assertEquals(before + 2.375, health.getValue());
            assertEquals(ChooseStatus.REJECTED, service.chooseFromScreen(first, INSTANCE, OTHER, screen.revision()).status());
            assertEquals(before + 2.375, health.getValue());
            var inspected = service.inspectClaim(first,INSTANCE).orElseThrow();
            assertEquals("Wind",inspected.choice().name());
            assertEquals(screen.choices().getFirst(),inspected.choice());
            assertTrue(service.inspectClaim(second,INSTANCE).isEmpty());
            assertTrue(service.inspectClaim(first,"unrelated").isEmpty());
            assertEquals(0L,inspected.display("").revision());
            assertTrue(inspected.display("").instanceId().isEmpty());
            assertTrue(state.viewedOffers().isEmpty());
            state.claimHistory().clear();
            assertEquals(inspected,service.inspectClaim(first,INSTANCE).orElseThrow());
            assertEquals(Set.of(FROZEN), state.chosenAscensionRewards());
            assertTrue(state.forfeitedAscensionRewards().contains(OTHER));
            assertTrue(state.pendingAscensionOfferInstances().isEmpty());
            assertTrue(state(second).chosenAscensionRewards().isEmpty());
            assertEquals(ChooseStatus.ACCEPTED, service.chooseFromScreen(second, INSTANCE, OTHER, other.revision()).status());
            assertEquals(Set.of(OTHER), state(second).chosenAscensionRewards());
        }
    }

    @Test
    void administrationKeepsTheOriginalGeneratedDefinitionsAndOfferOrder() {
        var original = restoredOffer();
        assertEquals(List.of(FROZEN, OTHER), original.candidateRewards());
        for (boolean revoke : List.of(true, false)) {
            var state = state(player(UUID.randomUUID()));
            state.resolvedAscensionOfferInstances().put(INSTANCE, original.resolve(FROZEN, 5L));
            WorldAwakenedAscensionStateEditor.rebuildSummarySets(state);
            if (revoke) {
                WorldAwakenedAscensionStateEditor.revokeReward(state, FROZEN);
            } else {
                WorldAwakenedAscensionStateEditor.reopenInstance(state, INSTANCE);
            }
            assertFalse(state.chosenAscensionRewards().contains(FROZEN));
            assertEquals(original, state.pendingAscensionOfferInstances().get(INSTANCE));
        }
    }

    private WorldAwakenedPlayerProgressionSavedData.PlayerStageState state(ServerPlayer player) {
        return WorldAwakenedPlayerProgressionSavedData.get(level).getOrCreate(player.getUUID());
    }

    private ServerPlayer player(UUID playerId) {
        ServerPlayer player = mock(ServerPlayer.class);
        when(player.level()).thenReturn(level);
        when(player.getUUID()).thenReturn(playerId);
        when(player.getGameProfile()).thenReturn(new GameProfile(playerId, "Player"));
        when(player.getAttribute(Attributes.MAX_HEALTH)).thenReturn(new AttributeInstance(Attributes.MAX_HEALTH, value -> {}));
        when(player.getData(WorldAwakenedOwnedCarrierAttachments.ACTIVE_CARRIERS)).thenReturn(new WorldAwakenedOwnedCarrierState());
        return player;
    }

    private static WorldAwakenedAscensionOfferRuntime restoredOffer() {
        var frozen = reward(FROZEN, "Wind", 2.375);
        var offer = WorldAwakenedAscensionOfferRuntime.pending(INSTANCE, OFFER, "test", 1L, List.of(FROZEN, OTHER),
                List.of(new WorldAwakenedAscensionOfferRuntime.ResolvedChoice(FROZEN, frozen)));
        return WorldAwakenedAscensionOfferRuntime.fromTag(offer.toTag()).orElseThrow();
    }

    private static AscensionRewardDefinition reward(Identifier id, String name, double amount) {
        return AscensionRewardDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"id":"%s","display_name":"%s","components":[
                  {"type":"worldawakened:max_health_bonus","parameters":{"amount":%s}}]}
                """.formatted(id, name, amount))).getOrThrow();
    }

    private void publish() {
        var offer = AscensionOfferDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"id":"demo:offer","display_name":"Offer","theme":"demo:eclipse",
                 "candidate_rewards":["demo:other"],"choice_count":2,"selection_count":1}
                """)).getOrThrow();
        var compiled = new WorldAwakenedCompiledData(Map.of(), Map.of(), Map.of(),
                Map.of(OTHER, reward(OTHER, "Earth", 1), FROZEN, reward(FROZEN, "Different", 99)),
                Map.of(OFFER, offer), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(),
                WorldAwakenedCompiledData.empty().bossClassifier());
        data.publish(new WorldAwakenedDatapackSnapshot(0L, Instant.EPOCH, compiled,
                WorldAwakenedValidationSummary.empty()), "test");
    }
}
