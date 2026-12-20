package net.sprocketgames.worldawakened.ascension;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.WeakHashMap;
import java.util.stream.Collectors;

import org.slf4j.Logger;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.logging.LogUtils;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.sprocketgames.worldawakened.progression.PlayerJourney;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import net.sprocketgames.worldawakened.util.LoadedMods;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;
import net.sprocketgames.worldawakened.ascension.component.WorldAwakenedAscensionComponentRegistry;
import net.sprocketgames.worldawakened.ascension.component.WorldAwakenedAscensionComponentType;
import net.sprocketgames.worldawakened.carrier.WorldAwakenedOwnedCarrierService;
import net.sprocketgames.worldawakened.compat.WorldAwakenedCompatibilityService;
import net.sprocketgames.worldawakened.compat.apotheosis.WorldAwakenedApotheosisTierFilter;
import net.sprocketgames.worldawakened.config.WorldAwakenedCommonConfig;
import net.sprocketgames.worldawakened.config.WorldAwakenedConfigService;
import net.sprocketgames.worldawakened.config.WorldAwakenedFeatureGates;
import net.sprocketgames.worldawakened.data.definition.AscensionComponentDefinition;
import net.sprocketgames.worldawakened.data.definition.AscensionComponentSuppressionPolicy;
import net.sprocketgames.worldawakened.data.definition.AscensionOfferDefinition;
import net.sprocketgames.worldawakened.data.definition.AscensionOfferRepeatPolicy;
import net.sprocketgames.worldawakened.data.definition.AscensionRewardRepeatPolicy;
import net.sprocketgames.worldawakened.data.definition.AscensionRewardDefinition;
import net.sprocketgames.worldawakened.data.definition.ExecutionScope;
import net.sprocketgames.worldawakened.data.definition.RuleDefinition;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackService;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackSnapshot;
import net.sprocketgames.worldawakened.debug.WorldAwakenedDiagnosticCodes;
import net.sprocketgames.worldawakened.debug.WorldAwakenedLog;
import net.sprocketgames.worldawakened.debug.WorldAwakenedLogCategory;
import net.sprocketgames.worldawakened.generation.ConfiguredEffectDefinition;
import net.sprocketgames.worldawakened.generation.EffectGenerationPoolDefinition;
import net.sprocketgames.worldawakened.generation.WorldAwakenedEffectCandidate;
import net.sprocketgames.worldawakened.generation.WorldAwakenedEffectGenerationService;
import net.sprocketgames.worldawakened.generation.WorldAwakenedEffectScope;
import net.sprocketgames.worldawakened.generation.WorldAwakenedGeneratedResult;
import net.sprocketgames.worldawakened.generation.WorldAwakenedGeneratedNameResolver;
import net.sprocketgames.worldawakened.generation.WorldAwakenedGenerationMode;
import net.sprocketgames.worldawakened.generation.WorldAwakenedGenerationSpec;
import net.sprocketgames.worldawakened.rarity.RarityDefinition;
import net.sprocketgames.worldawakened.network.WorldAwakenedAscensionNoticePayload;
import net.sprocketgames.worldawakened.network.WorldAwakenedNetwork;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload.Choice;
import net.sprocketgames.worldawakened.progression.WorldAwakenedPlayerProgressionSavedData;
import net.sprocketgames.worldawakened.progression.WorldAwakenedWorldProgressionSavedData;
import net.sprocketgames.worldawakened.data.definition.AscensionOfferMode;
import net.sprocketgames.worldawakened.progression.WorldAwakenedStageRegistry;
import net.sprocketgames.worldawakened.progression.WorldAwakenedStageService;
import net.sprocketgames.worldawakened.rules.runtime.WorldAwakenedRuleEngine;
import net.sprocketgames.worldawakened.rules.runtime.WorldAwakenedRuleEvaluation;
import net.sprocketgames.worldawakened.rules.runtime.WorldAwakenedRuleMatchContext;
import net.sprocketgames.worldawakened.rules.runtime.WorldAwakenedRuleStateSnapshot;

public final class WorldAwakenedAscensionService {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Comparator<AscensionOfferDefinition> OFFER_PRIORITY = Comparator
            .comparingInt(AscensionOfferDefinition::uiPriority)
            .reversed()
            .thenComparing(offer -> offer.id().toString());

    private final WorldAwakenedDatapackService datapackService;
    private final WorldAwakenedStageService stageService;
    private final WorldAwakenedCompatibilityService compatibilityService;
    private final WorldAwakenedAscensionRewardEffects rewardEffects;
    // One ephemeral view per player connection. Ownership and eligibility still come from the server.
    private final Map<ServerPlayer, ScreenSession> screens = new WeakHashMap<>();
    private long nextRevision;

    public WorldAwakenedAscensionService(
            WorldAwakenedDatapackService datapackService,
            WorldAwakenedStageService stageService) {
        this(datapackService, stageService, new WorldAwakenedCompatibilityService(datapackService));
    }

    public WorldAwakenedAscensionService(
            WorldAwakenedDatapackService datapackService,
            WorldAwakenedStageService stageService,
            WorldAwakenedCompatibilityService compatibilityService) {
        this.datapackService = datapackService;
        this.stageService = stageService;
        this.compatibilityService = compatibilityService;
        this.rewardEffects = new WorldAwakenedAscensionRewardEffects();
    }

    public int reconcileAllOnlinePlayers(MinecraftServer server, String reason) {
        if (server == null) return 0;
        boolean enabled = WorldAwakenedFeatureGates.modEnabled() && WorldAwakenedFeatureGates.ascensionEnabled();
        int reconciled = 0;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (enabled) grantEligibleOffersForPlayer(player.level(), player, "automatic_reconcile", reason);
            reconcilePlayerRewards(player.level(), player, reason);
            if (WorldAwakenedFeatureGates.modEnabled()) PlayerJourney.refresh(player);
            else PlayerJourney.invalidate(player);
            reconciled++;
        }
        return reconciled;
    }

    public void compileOffers() {
        automaticOffers(datapackService.currentSnapshot());
    }

    private WorldAwakenedDatapackSnapshot offerSnapshot;
    private List<AscensionOfferDefinition> automaticOffers = List.of();

    private synchronized List<AscensionOfferDefinition> automaticOffers(WorldAwakenedDatapackSnapshot snapshot) {
        if (offerSnapshot != snapshot) {
            automaticOffers = snapshot.data().ascensionOffers().values().stream()
                        .filter(AscensionOfferDefinition::enabled)
                        .filter(WorldAwakenedAscensionService::hasExplicitAutomaticAvailability)
                        .sorted(OFFER_PRIORITY)
                        .toList();
            offerSnapshot = snapshot;
        }
        return automaticOffers;
    }

    /** Only labels travel with the journal. An inspect request must still match this player's claim. */
    public Map<String,Component> claimedLabels(ServerPlayer player) {
        var state = playerState(player.level(),player);
        var snapshot = datapackService.currentSnapshot();
        var labels = new LinkedHashMap<String,Component>();
        var remaining = new LinkedHashSet<>(state.chosenAscensionRewards());
        for (var runtime : state.resolvedAscensionOfferInstances().values()) {
            var id = runtime.chosenRewardId().orElse(null);
            if (id==null || !state.chosenAscensionRewards().contains(id)) continue;
            remaining.remove(id);
            var saved = state.claimHistory().get(runtime.instanceId());
            var reward = runtime.resolvedChoice(id).orElse(snapshot.data().ascensionRewards().get(id));
            Component name = saved != null ? saved.choice().nameText() : reward==null ?
                    Component.translatable("worldawakened.journal.missing") :
                    AscensionPresentation.component(reward.displayName(),"");
            var live = resolveRewardSuppression(snapshot,state,id).liveState();
            if (live == RewardLiveState.SUPPRESSED || live == RewardLiveState.PARTIALLY_SUPPRESSED)
                name = Component.translatable(live == RewardLiveState.SUPPRESSED
                        ? "worldawakened.journal.suppressed" : "worldawakened.journal.partial",name);
            labels.put(runtime.instanceId(),name);
            if (labels.size()==512) return labels;
        }
        for (var id : remaining) {
            var reward = resolveRewardDefinition(snapshot,state,id);
            labels.put("reward/"+id,reward==null ? Component.translatable("worldawakened.journal.missing")
                    : AscensionPresentation.component(reward.displayName(),""));
            if (labels.size()==512) break;
        }
        return labels;
    }

    public Optional<ClaimSnapshot> inspectClaim(ServerPlayer player,String key) {
        if (!WorldAwakenedFeatureGates.ascensionEnabled()) return Optional.empty();
        var state = playerState(player.level(),player);
        var runtime = state.resolvedAscensionOfferInstances().get(key);
        var id = runtime!=null ? runtime.chosenRewardId().orElse(null)
                : key.startsWith("reward/") ? Identifier.tryParse(key.substring(7)) : null;
        if (id==null || !state.chosenAscensionRewards().contains(id)) return Optional.empty();
        var frozen = state.claimHistory().get(key);
        if (runtime!=null && frozen!=null && frozen.choice().id().equals(id.toString())) return Optional.of(frozen);
        var data = datapackService.currentSnapshot().data();
        var reward = runtime==null ? data.ascensionRewards().get(id)
                : runtime.resolvedChoice(id).orElse(data.ascensionRewards().get(id));
        var choice = reward==null ? new Choice(id.toString(),Component.translatable("worldawakened.journal.missing"),
                Component.translatable("worldawakened.journal.history_missing"),"","",Component.empty(),-1,List.of(),Component.empty())
                : AscensionPresentation.choice(reward,data.rarities());
        return Optional.of(ClaimSnapshot.capture(runtime==null ? null : data.ascensionOffers().get(runtime.offerId()),choice));
    }

    public int grantEligibleOffersForStageUnlock(ServerLevel level, ServerPlayer player, Identifier stageId) {
        if (!WorldAwakenedFeatureGates.ascensionEnabled()) {
            return 0;
        }

        LinkedHashSet<ServerPlayer> targets = new LinkedHashSet<>(level.getServer().getPlayerList().getPlayers());
        if (player != null) targets.add(player);
        int granted = 0;
        var owner = stageService.progressionOwner(player);
        for (ServerPlayer online : targets) {
            if (!owner.equals(stageService.progressionOwner(online))) continue;
            granted += grantEligibleOffersForPlayer(online.level(), online, stageId.toString(), "stage_unlock:" + stageId);
        }
        return granted;
    }

    public int grantEligibleOffersForPlayer(ServerLevel level, ServerPlayer player, String sourceProgressionKey, String grantSource) {
        if (!WorldAwakenedFeatureGates.ascensionEnabled() || player == null) {
            return 0;
        }

        WorldAwakenedDatapackSnapshot snapshot = datapackService.currentSnapshot();
        List<AscensionOfferDefinition> offers = automaticOffers(snapshot);
        int granted = 0;
        for (AscensionOfferDefinition offer : offers) {
            // Automatic phase availability has one stable source per offer. This keeps login/reload
            // reconciliation identical to the original phase-unlock path, including once-per-source mode.
            String stableAutomaticSource = automaticOfferSourceKey(offer);
            GrantResult result = grantOfferInternal(level, player, offer.id(), stableAutomaticSource, grantSource, false);
            if (result.status() == GrantStatus.GRANTED) {
                granted++;
            }
        }
        return granted;
    }

    public GrantResult grantOfferFromRule(ServerLevel level, ServerPlayer player, Identifier offerId, String ruleId) {
        String sourceKey = ruleId == null || ruleId.isBlank() ? offerId.toString() : "rule:" + ruleId;
        String grantSource = ruleId == null || ruleId.isBlank() ? "rule" : "rule:" + ruleId;
        return grantOfferInternal(level, player, offerId, sourceKey, grantSource, false);
    }

    public GrantResult grantOfferFromCommand(ServerLevel level, ServerPlayer player, Identifier offerId) {
        return grantOfferInternal(level, player, offerId, "command:" + offerId, "command:/wa ascension grant_offer", true);
    }

    public Optional<OpenOfferView> activeOfferView(ServerLevel level, ServerPlayer player) {
        if (player == null) {
            return Optional.empty();
        }
        Optional<WorldAwakenedAscensionOfferRuntime> active = activePendingOffer(level, player);
        if (active.isEmpty()) {
            return Optional.empty();
        }

        WorldAwakenedDatapackSnapshot snapshot = datapackService.currentSnapshot();
        WorldAwakenedAscensionOfferRuntime runtime = active.get();
        AscensionOfferDefinition offer = snapshot.data().ascensionOffers().get(runtime.offerId());
        if (offer == null || !offer.enabled()) {
            return Optional.empty();
        }

        Map<Identifier, AscensionRewardDefinition> frozen = new LinkedHashMap<>();
        for (var resolved : runtime.resolvedChoices()) {
            frozen.putIfAbsent(resolved.rewardId(), resolved.definition());
        }
        List<Choice> choices = new ArrayList<>();
        for (Identifier rewardId : runtime.candidateRewards()) {
            AscensionRewardDefinition reward = frozen.getOrDefault(rewardId, snapshot.data().ascensionRewards().get(rewardId));
            if (reward != null && reward.enabled()) {
                choices.add(AscensionPresentation.choice(reward, snapshot.data().rarities()));
            }
        }
        if (choices.isEmpty()) return Optional.empty();

        var state = playerState(level,player);
        boolean reopened = !state.viewedOffers().add(runtime.instanceId());
        if (!reopened) state.markDirty();
        long revision = ++nextRevision;
        screens.put(player, new ScreenSession(revision, snapshot.generation(), runtime));
        return Optional.of(new OpenOfferView(runtime.offerId(), new WorldAwakenedOpenAscensionOfferPayload(
                runtime.instanceId(),
                AscensionPresentation.component(offer.displayName(), AscensionPresentation.readable(offer.id().getPath())),
                offer.description().map(value -> AscensionPresentation.component(value, "")).orElse(Component.empty()),
                offer.theme().map(Identifier::toString).orElse(""),
                WorldAwakenedConfigService.settings().ascensionTheme(),
                choices, revision, reopened)));
    }

    /** A delayed click must never apply a different definition or a subsequently reopened instance. */
    public ChooseResult chooseFromScreen(ServerPlayer player, String instanceId, Identifier rewardId, long revision) {
        ScreenSession screen = screens.get(player);
        if (screen == null || revision != screen.revision() || !screen.runtime().instanceId().equals(instanceId)) {
            return new ChooseResult(ChooseStatus.REJECTED, "view_expired");
        }
        if (screen.generation() != datapackService.currentSnapshot().generation()) {
            return new ChooseResult(ChooseStatus.REJECTED, "view_expired");
        }
        if (activePendingOffer(player.level(), player).orElse(null) != screen.runtime()) {
            return new ChooseResult(ChooseStatus.REJECTED, "pending_instance_missing_or_stale");
        }
        return chooseReward(player.level(), player, instanceId, rewardId, "packet");
    }

    public Optional<WorldAwakenedAscensionOfferRuntime> activePendingOffer(ServerLevel level, ServerPlayer player) {
        if (player == null) {
            return Optional.empty();
        }
        WorldAwakenedPlayerProgressionSavedData.PlayerStageState state = playerState(level, player);
        return activePendingRuntime(state);
    }

    public List<WorldAwakenedAscensionOfferRuntime> pendingOffers(ServerLevel level, ServerPlayer player) {
        if (player == null) {
            return List.of();
        }
        WorldAwakenedPlayerProgressionSavedData.PlayerStageState state = playerState(level, player);
        return List.copyOf(state.pendingAscensionOfferInstances().values());
    }

    public List<WorldAwakenedAscensionOfferRuntime> resolvedOffers(ServerLevel level, ServerPlayer player) {
        if (player == null) {
            return List.of();
        }
        WorldAwakenedPlayerProgressionSavedData.PlayerStageState state = playerState(level, player);
        return List.copyOf(state.resolvedAscensionOfferInstances().values());
    }

    public Optional<WorldAwakenedAscensionOfferRuntime> findPendingByOfferId(
            ServerLevel level,
            ServerPlayer player,
            Identifier offerId) {
        if (player == null) {
            return Optional.empty();
        }
        WorldAwakenedPlayerProgressionSavedData.PlayerStageState state = playerState(level, player);
        return state.pendingAscensionOfferInstances().values().stream()
                .filter(runtime -> runtime.offerId().equals(offerId))
                .findFirst();
    }

    public RevokeSummary revokeReward(ServerLevel level, ServerPlayer player, Identifier rewardId) {
        if (player == null || rewardId == null) {
            return new RevokeSummary(0, false);
        }
        WorldAwakenedPlayerProgressionSavedData.PlayerStageState state = playerState(level, player);
        WorldAwakenedAscensionStateEditor.RewardRevokeSummary summary = WorldAwakenedAscensionStateEditor.revokeReward(state, rewardId);
        if (!summary.changed()) {
            return new RevokeSummary(0, false);
        }
        PlayerJourney.changed(player);
        reconcilePlayerRewards(level, player, "ascension_revoke");
        return new RevokeSummary(summary.reopenedOffers(), summary.removedLooseRewardOnly());
    }

    public boolean reopenOffer(ServerLevel level, ServerPlayer player, String instanceId) {
        if (player == null || instanceId == null || instanceId.isBlank()) {
            return false;
        }
        WorldAwakenedPlayerProgressionSavedData.PlayerStageState state = playerState(level, player);
        WorldAwakenedAscensionStateEditor.OfferMutationSummary result = WorldAwakenedAscensionStateEditor.reopenInstance(state, instanceId);
        if (!result.changed()) {
            return false;
        }
        PlayerJourney.changed(player);
        reconcilePlayerRewards(level, player, "ascension_reopen");
        return true;
    }

    public boolean clearOfferInstance(ServerLevel level, ServerPlayer player, String instanceId) {
        if (player == null || instanceId == null || instanceId.isBlank()) {
            return false;
        }
        WorldAwakenedPlayerProgressionSavedData.PlayerStageState state = playerState(level, player);
        WorldAwakenedAscensionStateEditor.OfferMutationSummary result = WorldAwakenedAscensionStateEditor.clearInstance(state, instanceId);
        if (!result.changed()) {
            return false;
        }
        PlayerJourney.changed(player);
        reconcilePlayerRewards(level, player, "ascension_clear_instance");
        return true;
    }

    public ResetSummary resetAll(ServerLevel level, ServerPlayer player) {
        if (player == null) {
            return new ResetSummary(0, 0, 0, 0);
        }
        WorldAwakenedPlayerProgressionSavedData.PlayerStageState state = playerState(level, player);
        WorldAwakenedAscensionStateEditor.ResetSummary summary = WorldAwakenedAscensionStateEditor.resetAll(state);
        if (summary.totalCleared() > 0) {
            PlayerJourney.changed(player);
            reconcilePlayerRewards(level, player, "ascension_reset_all");
        }
        return new ResetSummary(
                summary.pendingOffers(),
                summary.resolvedOffers(),
                summary.chosenRewards(),
                summary.forfeitedRewards());
    }

    public SuppressionMutationResult suppressReward(ServerLevel level, ServerPlayer player, Identifier rewardId) {
        if (player == null || rewardId == null) {
            return new SuppressionMutationResult(false, "invalid_request", WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_TARGET_UNKNOWN, rewardId, Set.of());
        }
        WorldAwakenedPlayerProgressionSavedData.PlayerStageState state = playerState(level, player);
        if (!state.chosenAscensionRewards().contains(rewardId)) {
            return new SuppressionMutationResult(
                    false,
                    "reward_not_owned",
                    WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_TARGET_UNKNOWN,
                    rewardId,
                    Set.of());
        }
        if (!state.suppressedAscensionRewards().add(rewardId)) {
            return new SuppressionMutationResult(
                    false,
                    "reward_already_suppressed",
                    WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_APPLIED,
                    rewardId,
                    Set.of());
        }
        long now = System.currentTimeMillis();
        state.ascensionRewardSuppressionTimestamps().put(rewardId, now);
        state.markDirty();
        reconcilePlayerRewards(level, player, "ascension_suppress_reward");
        return new SuppressionMutationResult(
                true,
                "suppression_applied",
                WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_APPLIED,
                rewardId,
                Set.of());
    }

    public SuppressionMutationResult unsuppressReward(ServerLevel level, ServerPlayer player, Identifier rewardId) {
        if (player == null || rewardId == null) {
            return new SuppressionMutationResult(false, "invalid_request", WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_TARGET_UNKNOWN, rewardId, Set.of());
        }
        WorldAwakenedPlayerProgressionSavedData.PlayerStageState state = playerState(level, player);
        if (!state.chosenAscensionRewards().contains(rewardId)) {
            return new SuppressionMutationResult(
                    false,
                    "reward_not_owned",
                    WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_TARGET_UNKNOWN,
                    rewardId,
                    Set.of());
        }
        if (!state.suppressedAscensionRewards().remove(rewardId)) {
            return new SuppressionMutationResult(
                    false,
                    "reward_not_suppressed",
                    WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_REMOVED,
                    rewardId,
                    Set.of());
        }
        state.ascensionRewardSuppressionTimestamps().remove(rewardId);
        state.markDirty();
        reconcilePlayerRewards(level, player, "ascension_unsuppress_reward");
        return new SuppressionMutationResult(
                true,
                "suppression_removed",
                WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_REMOVED,
                rewardId,
                Set.of());
    }

    public SuppressionMutationResult suppressComponent(
            ServerLevel level,
            ServerPlayer player,
            Identifier rewardId,
            String requestedComponentKey) {
        return mutateComponentSuppression(level, player, rewardId, requestedComponentKey, true);
    }

    public SuppressionMutationResult unsuppressComponent(
            ServerLevel level,
            ServerPlayer player,
            Identifier rewardId,
            String requestedComponentKey) {
        return mutateComponentSuppression(level, player, rewardId, requestedComponentKey, false);
    }

    public RewardSuppressionView inspectRewardSuppression(
            ServerLevel level,
            ServerPlayer player,
            Identifier rewardId) {
        if (player == null || rewardId == null) {
            return RewardSuppressionView.unknown(rewardId);
        }
        WorldAwakenedPlayerProgressionSavedData.PlayerStageState state = playerState(level, player);
        WorldAwakenedDatapackSnapshot snapshot = datapackService.currentSnapshot();
        return resolveRewardSuppression(snapshot, state, rewardId);
    }

    public List<String> suppressibleComponentKeys(ServerLevel level, ServerPlayer player, Identifier rewardId) {
        if (player == null || rewardId == null) {
            return List.of();
        }
        WorldAwakenedPlayerProgressionSavedData.PlayerStageState state = playerState(level, player);
        if (!state.chosenAscensionRewards().contains(rewardId)) {
            return List.of();
        }
        WorldAwakenedDatapackSnapshot snapshot = datapackService.currentSnapshot();
        AscensionRewardDefinition rewardDefinition = resolveRewardDefinition(snapshot, state, rewardId);
        if (rewardDefinition == null) {
            return List.of();
        }
        return buildComponentSuppressionEntries(rewardDefinition).stream()
                .filter(entry -> entry.component().enabled())
                .filter(entry -> entry.componentLevelSupported())
                .map(ComponentSuppressionEntry::componentKey)
                .toList();
    }

    public List<String> suppressedComponentKeys(ServerLevel level, ServerPlayer player, Identifier rewardId) {
        if (player == null || rewardId == null) {
            return List.of();
        }
        WorldAwakenedPlayerProgressionSavedData.PlayerStageState state = playerState(level, player);
        return state.suppressedAscensionComponentsByReward().getOrDefault(rewardId, Set.of()).stream()
                .sorted()
                .toList();
    }

    public void reconcilePlayerRewards(ServerLevel level, ServerPlayer player, String reason) {
        if (player == null) return;
        if (!WorldAwakenedFeatureGates.ascensionEnabled() || !WorldAwakenedFeatureGates.modEnabled()) {
            rewardEffects.clear(player);
            player.setHealth(Math.min(player.getHealth(), player.getMaxHealth()));
            WorldAwakenedOwnedCarrierService.syncOwnedCarriers(player);
            return;
        }
        WorldAwakenedDatapackSnapshot snapshot = datapackService.currentSnapshot();
        WorldAwakenedPlayerProgressionSavedData.PlayerStageState state = playerState(level, player);
        rewardEffects.clear(player);
        for (Identifier rewardId : state.chosenAscensionRewards()) {
            AscensionRewardDefinition reward = resolveRewardDefinition(snapshot, state, rewardId);
            if (reward == null) {
                if (state.suppressedAscensionRewards().contains(rewardId)
                        || state.suppressedAscensionComponentsByReward().containsKey(rewardId)) {
                    WorldAwakenedLog.warn(
                            LOGGER,
                            WorldAwakenedLogCategory.PIPELINE,
                            "Suppressed ascension reference missing definition: code={} player={} reward={}",
                            WorldAwakenedDiagnosticCodes.ASC_SUPPRESSED_DEFINITION_MISSING,
                            player.getGameProfile().name(),
                            rewardId);
                }
                WorldAwakenedLog.warn(
                        LOGGER,
                        WorldAwakenedLogCategory.DATA_LOAD,
                        "Chosen ascension reward definition missing: player={} reward={}",
                        player.getGameProfile().name(),
                        rewardId);
                continue;
            }
            RewardSuppressionView suppressionView = resolveRewardSuppression(snapshot, state, rewardId);
            if (!suppressionView.missingSuppressedComponentKeys().isEmpty()) {
                WorldAwakenedLog.warn(
                        LOGGER,
                        WorldAwakenedLogCategory.PIPELINE,
                        "Suppressed ascension component key missing from definition: code={} player={} reward={} component_keys={}",
                        WorldAwakenedDiagnosticCodes.ASC_SUPPRESSED_DEFINITION_MISSING,
                        player.getGameProfile().name(),
                        rewardId,
                        suppressionView.missingSuppressedComponentKeys());
            }
            if (suppressionView.liveState() == RewardLiveState.SUPPRESSED) {
                continue;
            }
            Set<String> effectiveSuppressedComponentKeys = suppressionView.effectiveSuppressedComponentKeys();
            if (suppressionView.liveState() == RewardLiveState.SUPPRESSION_REJECTED_INVALID_GROUP_STATE
                    || suppressionView.liveState() == RewardLiveState.SUPPRESSION_REJECTED_NOT_INDEPENDENTLY_SUPPORTED) {
                WorldAwakenedLog.warn(
                        LOGGER,
                        WorldAwakenedLogCategory.PIPELINE,
                        "Skipped ascension reward due invalid suppression state: code={} player={} reward={} detail={}",
                        suppressionView.rejectionCode(),
                        player.getGameProfile().name(),
                        rewardId,
                        suppressionView.rejectionDetail());
                effectiveSuppressedComponentKeys = Set.of();
            }
            rewardEffects.apply(player, reward, effectiveSuppressedComponentKeys);
        }
        // Clamp once, after all max-health modifiers have been restored.
        player.setHealth(Math.min(player.getHealth(), player.getMaxHealth()));
        WorldAwakenedOwnedCarrierService.syncOwnedCarriers(player);
        WorldAwakenedLog.debug(
                LOGGER,
                WorldAwakenedLogCategory.PIPELINE,
                "Reconciled ascension rewards for {} reason={} chosen={} suppressed_rewards={}",
                player.getGameProfile().name(),
                reason,
                state.chosenAscensionRewards().size(),
                state.suppressedAscensionRewards().size());
    }

    public ChooseResult chooseReward(ServerLevel level, ServerPlayer player, String instanceId, Identifier rewardId, String source) {
        if (player == null || instanceId == null || instanceId.isBlank() || rewardId == null) {
            return new ChooseResult(ChooseStatus.REJECTED, "invalid_request");
        }
        if (!WorldAwakenedFeatureGates.ascensionEnabled()) {
            return new ChooseResult(ChooseStatus.REJECTED, "ascension_disabled");
        }

        WorldAwakenedPlayerProgressionSavedData.PlayerStageState state = playerState(level, player);
        WorldAwakenedAscensionOfferRuntime runtime = state.pendingAscensionOfferInstances().get(instanceId);
        if (runtime == null || runtime.resolved() || state.resolvedAscensionOfferInstances().containsKey(instanceId)) {
            return new ChooseResult(ChooseStatus.REJECTED, "pending_instance_missing_or_stale");
        }
        if (!runtime.candidateRewards().contains(rewardId)) {
            return new ChooseResult(ChooseStatus.REJECTED, "reward_not_in_offer");
        }

        WorldAwakenedDatapackSnapshot snapshot = datapackService.currentSnapshot();
        AscensionOfferDefinition offer = snapshot.data().ascensionOffers().get(runtime.offerId());
        AscensionRewardDefinition reward = runtime.resolvedChoice(rewardId)
                .orElse(snapshot.data().ascensionRewards().get(rewardId));
        if (offer == null || !offer.enabled() || reward == null || !reward.enabled()) {
            return new ChooseResult(ChooseStatus.REJECTED, "offer_or_reward_missing");
        }
        if (!rewardStillEligible(level, player, offer, reward, state, snapshot.data().ascensionRewards())) {
            return new ChooseResult(ChooseStatus.REJECTED, "reward_ineligible");
        }
        snapshot = datapackService.pinSnapshot(snapshot, "ascension.choose_reward");

        Set<Identifier> forfeitedRewards = runtime.candidateRewards().stream()
                .filter(candidate -> !candidate.equals(rewardId))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        long now = System.currentTimeMillis();

        var presentation = ClaimSnapshot.capture(offer,AscensionPresentation.choice(reward,snapshot.data().rarities()));
        state.pendingAscensionOfferInstances().remove(instanceId);
        state.viewedOffers().remove(instanceId);
        PlayerJourney.changed(player);
        state.resolvedAscensionOfferInstances().put(instanceId, runtime.resolve(rewardId, now));
        state.claimHistory().put(instanceId,presentation);
        state.chosenAscensionRewards().add(rewardId);
        state.forfeitedAscensionRewards().addAll(forfeitedRewards);
        state.forfeitedAscensionRewardsByOffer().put(instanceId, forfeitedRewards);
        state.ascensionRewardUnlockTimestamps().putIfAbsent(rewardId, now);
        state.ascensionRewardSources().putIfAbsent(rewardId, runtime.sourceKey());
        refreshSummarySets(state);
        state.markDirty();

        reconcilePlayerRewards(level, player, "ascension_choose");
        screens.remove(player);
        player.sendSystemMessage(Component.translatable("worldawakened.ascension.chosen",
                AscensionPresentation.component(reward.displayName(), AscensionPresentation.readable(reward.id().getPath()))
                        .copy().withStyle(ChatFormatting.AQUA)));

        Optional<WorldAwakenedAscensionOfferRuntime> nextPending = activePendingRuntime(state);
        if (nextPending.isPresent() && WorldAwakenedCommonConfig.REMIND_PENDING_OFFERS.get()) {
            notifyOfferAvailable(player, nextPending.get().offerId(), false, snapshot);
        }

        WorldAwakenedLog.debug(
                LOGGER,
                WorldAwakenedLogCategory.PIPELINE,
                "Accepted ascension choice player={} instance={} reward={} source={}",
                player.getGameProfile().name(),
                instanceId,
                rewardId,
                source);
        return new ChooseResult(ChooseStatus.ACCEPTED, "selected");
    }

    private SuppressionMutationResult mutateComponentSuppression(
            ServerLevel level,
            ServerPlayer player,
            Identifier rewardId,
            String requestedComponentKey,
            boolean suppress) {
        if (player == null || rewardId == null || requestedComponentKey == null || requestedComponentKey.isBlank()) {
            return new SuppressionMutationResult(
                    false,
                    "invalid_request",
                    WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_TARGET_UNKNOWN,
                    rewardId,
                    Set.of());
        }

        WorldAwakenedPlayerProgressionSavedData.PlayerStageState state = playerState(level, player);
        if (!state.chosenAscensionRewards().contains(rewardId)) {
            return new SuppressionMutationResult(
                    false,
                    "reward_not_owned",
                    WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_TARGET_UNKNOWN,
                    rewardId,
                    Set.of());
        }

        WorldAwakenedDatapackSnapshot snapshot = datapackService.currentSnapshot();
        AscensionRewardDefinition rewardDefinition = resolveRewardDefinition(snapshot, state, rewardId);
        if (rewardDefinition == null) {
            return new SuppressionMutationResult(
                    false,
                    "suppressed_definition_missing",
                    WorldAwakenedDiagnosticCodes.ASC_SUPPRESSED_DEFINITION_MISSING,
                    rewardId,
                    Set.of());
        }

        ComponentSuppressionResolution resolution = resolveComponentSuppressionTargets(rewardDefinition, requestedComponentKey);
        if (!resolution.accepted()) {
            return new SuppressionMutationResult(
                    false,
                    resolution.detail(),
                    resolution.code(),
                    rewardId,
                    Set.of());
        }

        Set<String> requestedKeys = resolution.componentKeys();
        long now = System.currentTimeMillis();
        boolean changed;
        if (suppress) {
            Set<String> current = state.suppressedAscensionComponentsByReward()
                    .computeIfAbsent(rewardId, ignored -> new LinkedHashSet<>());
            changed = current.addAll(requestedKeys);
            if (!changed) {
                return new SuppressionMutationResult(
                        false,
                        "component_already_suppressed",
                        WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_APPLIED,
                        rewardId,
                        requestedKeys);
            }
            requestedKeys.forEach(componentKey -> state.ascensionComponentSuppressionTimestamps()
                    .put(componentTimestampTarget(rewardId, componentKey), now));
        } else {
            Set<String> current = state.suppressedAscensionComponentsByReward().get(rewardId);
            if (current == null || current.isEmpty()) {
                return new SuppressionMutationResult(
                        false,
                        "component_not_suppressed",
                        WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_REMOVED,
                        rewardId,
                        requestedKeys);
            }
            changed = current.removeAll(requestedKeys);
            if (!changed) {
                return new SuppressionMutationResult(
                        false,
                        "component_not_suppressed",
                        WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_REMOVED,
                        rewardId,
                        requestedKeys);
            }
            requestedKeys.forEach(componentKey -> state.ascensionComponentSuppressionTimestamps()
                    .remove(componentTimestampTarget(rewardId, componentKey)));
            if (current.isEmpty()) {
                state.suppressedAscensionComponentsByReward().remove(rewardId);
            }
        }

        state.markDirty();
        reconcilePlayerRewards(level, player, suppress ? "ascension_suppress_component" : "ascension_unsuppress_component");
        return new SuppressionMutationResult(
                true,
                suppress ? "suppression_applied" : "suppression_removed",
                suppress ? WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_APPLIED : WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_REMOVED,
                rewardId,
                requestedKeys);
    }

    private static ComponentSuppressionResolution resolveComponentSuppressionTargets(
            AscensionRewardDefinition rewardDefinition,
            String requestedComponentKey) {
        List<ComponentSuppressionEntry> entries = buildComponentSuppressionEntries(rewardDefinition);
        Optional<ComponentSuppressionEntry> exact = entries.stream()
                .filter(entry -> entry.componentKey().equals(requestedComponentKey))
                .findFirst();
        Optional<ComponentSuppressionEntry> byIndex = Optional.empty();
        if (exact.isEmpty()) {
            OptionalInt requestedIndex = WorldAwakenedAscensionComponentKeys.parseIndex(requestedComponentKey);
            if (requestedIndex.isPresent()) {
                byIndex = entries.stream()
                        .filter(entry -> entry.index() == requestedIndex.getAsInt())
                        .findFirst();
            }
        }
        Optional<ComponentSuppressionEntry> resolved = exact.isPresent() ? exact : byIndex;
        ComponentSuppressionEntry target = resolved.orElse(null);
        if (target == null || !target.component().enabled()) {
            return ComponentSuppressionResolution.rejected(
                    "component_target_unknown",
                    WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_TARGET_UNKNOWN);
        }
        if (!target.componentLevelSupported()) {
            return ComponentSuppressionResolution.rejected(
                    "component_not_suppressible",
                    WorldAwakenedDiagnosticCodes.ASC_COMPONENT_NOT_SUPPRESSIBLE);
        }
        if (target.effectivePolicy() == AscensionComponentSuppressionPolicy.GROUPED) {
            if (target.normalizedGroup().isEmpty()) {
                return ComponentSuppressionResolution.rejected(
                        "suppression_group_required",
                        WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_GROUP_REQUIRED);
            }
            String group = target.normalizedGroup().get();
            List<ComponentSuppressionEntry> groupedEntries = entries.stream()
                    .filter(entry -> entry.component().enabled())
                    .filter(entry -> entry.normalizedGroup().isPresent() && entry.normalizedGroup().get().equals(group))
                    .toList();
            if (groupedEntries.isEmpty()) {
                return ComponentSuppressionResolution.rejected(
                        "suppression_invalid_partial",
                        WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_INVALID_PARTIAL);
            }
            if (groupedEntries.stream().anyMatch(entry -> entry.effectivePolicy() != AscensionComponentSuppressionPolicy.GROUPED)) {
                return ComponentSuppressionResolution.rejected(
                        "suppression_invalid_partial",
                        WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_INVALID_PARTIAL);
            }
            if (groupedEntries.stream().anyMatch(entry -> !entry.componentLevelSupported())) {
                return ComponentSuppressionResolution.rejected(
                        "component_not_suppressible",
                        WorldAwakenedDiagnosticCodes.ASC_COMPONENT_NOT_SUPPRESSIBLE);
            }
            Set<String> componentKeys = groupedEntries.stream()
                    .map(ComponentSuppressionEntry::componentKey)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            return ComponentSuppressionResolution.accepted(componentKeys, true);
        }
        return ComponentSuppressionResolution.accepted(Set.of(target.componentKey()), false);
    }

    private RewardSuppressionView resolveRewardSuppression(
            WorldAwakenedDatapackSnapshot snapshot,
            WorldAwakenedPlayerProgressionSavedData.PlayerStageState state,
            Identifier rewardId) {
        boolean owned = state.chosenAscensionRewards().contains(rewardId);
        Set<String> configuredSuppressedComponentKeys = new LinkedHashSet<>(
                state.suppressedAscensionComponentsByReward().getOrDefault(rewardId, Set.of()));
        AscensionRewardDefinition rewardDefinition = resolveRewardDefinition(snapshot, state, rewardId);
        if (rewardDefinition == null) {
            return new RewardSuppressionView(
                    rewardId,
                    owned,
                    state.suppressedAscensionRewards().contains(rewardId),
                    RewardLiveState.MISSING_DEFINITION,
                    Set.copyOf(configuredSuppressedComponentKeys),
                    Set.of(),
                    Set.copyOf(configuredSuppressedComponentKeys),
                    WorldAwakenedDiagnosticCodes.ASC_SUPPRESSED_DEFINITION_MISSING,
                    "suppressed_definition_missing",
                    false);
        }

        if (state.suppressedAscensionRewards().contains(rewardId)) {
            return new RewardSuppressionView(
                    rewardId,
                    owned,
                    true,
                    RewardLiveState.SUPPRESSED,
                    Set.copyOf(configuredSuppressedComponentKeys),
                    Set.of(),
                    Set.of(),
                    "",
                    "",
                    false);
        }

        List<ComponentSuppressionEntry> entries = buildComponentSuppressionEntries(rewardDefinition).stream()
                .filter(entry -> entry.component().enabled())
                .toList();
        if (configuredSuppressedComponentKeys.isEmpty()) {
            return new RewardSuppressionView(
                    rewardId,
                    owned,
                    false,
                    RewardLiveState.ACTIVE,
                    Set.of(),
                    Set.of(),
                    Set.of(),
                    "",
                    "",
                    false);
        }

        Set<String> knownComponentKeys = entries.stream()
                .map(ComponentSuppressionEntry::componentKey)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<String> missingKeys = configuredSuppressedComponentKeys.stream()
                .filter(key -> !knownComponentKeys.contains(key))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<String> effectiveKeys = configuredSuppressedComponentKeys.stream()
                .filter(knownComponentKeys::contains)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        for (ComponentSuppressionEntry entry : entries) {
            if (!effectiveKeys.contains(entry.componentKey())) {
                continue;
            }
            if (!entry.componentLevelSupported()) {
                return new RewardSuppressionView(
                        rewardId,
                        owned,
                        false,
                        RewardLiveState.SUPPRESSION_REJECTED_NOT_INDEPENDENTLY_SUPPORTED,
                        Set.copyOf(configuredSuppressedComponentKeys),
                        Set.of(),
                        Set.copyOf(missingKeys),
                        WorldAwakenedDiagnosticCodes.ASC_COMPONENT_NOT_SUPPRESSIBLE,
                        "component_not_suppressible",
                        false);
            }
        }

        Map<String, List<ComponentSuppressionEntry>> groupedEntries = new LinkedHashMap<>();
        for (ComponentSuppressionEntry entry : entries) {
            if (entry.effectivePolicy() != AscensionComponentSuppressionPolicy.GROUPED) {
                continue;
            }
            if (entry.normalizedGroup().isEmpty()) {
                return new RewardSuppressionView(
                        rewardId,
                        owned,
                        false,
                        RewardLiveState.SUPPRESSION_REJECTED_INVALID_GROUP_STATE,
                        Set.copyOf(configuredSuppressedComponentKeys),
                        Set.of(),
                        Set.copyOf(missingKeys),
                        WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_GROUP_REQUIRED,
                        "suppression_group_required",
                        false);
            }
            groupedEntries.computeIfAbsent(entry.normalizedGroup().get(), ignored -> new ArrayList<>()).add(entry);
        }

        boolean groupedActive = false;
        Set<String> groupedSuppressedKeys = new LinkedHashSet<>();
        for (Map.Entry<String, List<ComponentSuppressionEntry>> entry : groupedEntries.entrySet()) {
            List<ComponentSuppressionEntry> group = entry.getValue();
            long suppressedCount = group.stream()
                    .filter(component -> effectiveKeys.contains(component.componentKey()))
                    .count();
            if (suppressedCount == 0) {
                continue;
            }
            if (suppressedCount != group.size()) {
                return new RewardSuppressionView(
                        rewardId,
                        owned,
                        false,
                        RewardLiveState.SUPPRESSION_REJECTED_INVALID_GROUP_STATE,
                        Set.copyOf(configuredSuppressedComponentKeys),
                        Set.of(),
                        Set.copyOf(missingKeys),
                        WorldAwakenedDiagnosticCodes.ASC_SUPPRESSION_INVALID_PARTIAL,
                        "suppression_invalid_partial",
                        false);
            }
            groupedActive = true;
            groupedSuppressedKeys.addAll(group.stream().map(ComponentSuppressionEntry::componentKey).toList());
        }

        RewardLiveState liveState;
        if (effectiveKeys.isEmpty()) {
            liveState = RewardLiveState.ACTIVE;
        } else if (groupedActive && groupedSuppressedKeys.containsAll(effectiveKeys)) {
            liveState = RewardLiveState.SUPPRESSED_GROUP;
        } else {
            liveState = RewardLiveState.PARTIALLY_SUPPRESSED;
        }
        return new RewardSuppressionView(
                rewardId,
                owned,
                false,
                liveState,
                Set.copyOf(configuredSuppressedComponentKeys),
                Set.copyOf(effectiveKeys),
                Set.copyOf(missingKeys),
                "",
                "",
                groupedActive);
    }

    private static List<ComponentSuppressionEntry> buildComponentSuppressionEntries(AscensionRewardDefinition rewardDefinition) {
        List<ComponentSuppressionEntry> entries = new ArrayList<>();
        for (int index = 0; index < rewardDefinition.components().size(); index++) {
            AscensionComponentDefinition component = rewardDefinition.components().get(index);
            Optional<WorldAwakenedAscensionComponentType> type = WorldAwakenedAscensionComponentRegistry.lookup(component.type());
            boolean typeAllowsComponentSuppression = type.map(WorldAwakenedAscensionComponentType::suppressibleIndividually).orElse(false);
            AscensionComponentSuppressionPolicy effectivePolicy = component.effectiveSuppressionPolicy();
            boolean componentMetadataAllowsComponentSuppression = component.suppressibleIndividually()
                    && effectivePolicy != AscensionComponentSuppressionPolicy.REWARD_ONLY;
            boolean componentLevelSupported = componentMetadataAllowsComponentSuppression
                    && typeAllowsComponentSuppression;
            entries.add(new ComponentSuppressionEntry(
                    index,
                    component,
                    WorldAwakenedAscensionComponentKeys.componentKey(index, component),
                    effectivePolicy,
                    component.normalizedSuppressionGroup(),
                    componentLevelSupported));
        }
        return List.copyOf(entries);
    }

    private static String componentTimestampTarget(Identifier rewardId, String componentKey) {
        return "component|" + rewardId + "|" + componentKey;
    }

    private GrantResult grantOfferInternal(
            ServerLevel level,
            ServerPlayer player,
            Identifier offerId,
            String sourceProgressionKey,
            String grantSource,
            boolean bypassEligibility) {
        if (player == null) {
            return new GrantResult(offerId, "", GrantStatus.REJECTED, "missing_player");
        }
        if (!WorldAwakenedFeatureGates.ascensionEnabled()) {
            return new GrantResult(offerId, "", GrantStatus.REJECTED, "ascension_disabled");
        }

        WorldAwakenedDatapackSnapshot snapshot = datapackService.currentSnapshot();
        AscensionOfferDefinition offer = snapshot.data().ascensionOffers().get(offerId);
        if (offer == null || !offer.enabled()) {
            return new GrantResult(offerId, "", GrantStatus.REJECTED, "unknown_or_disabled_offer");
        }

        WorldAwakenedPlayerProgressionSavedData.PlayerStageState state = playerState(level, player);
        String normalizedSource = normalizeSourceKey(offerId, sourceProgressionKey);
        if (offer.offerRepeatPolicy() == AscensionOfferRepeatPolicy.ONCE_PER_PLAYER
                && hasOfferInstance(state, offerId)) {
            return new GrantResult(offerId, existingOfferInstanceId(state, offerId),
                    GrantStatus.ALREADY_PRESENT, "once_per_player");
        }
        Optional<WorldAwakenedAscensionOfferRuntime> existingRuntime = findRuntimeByOfferAndSource(state, offerId, normalizedSource);
        if (existingRuntime.isPresent()) {
            return new GrantResult(offerId, existingRuntime.get().instanceId(), GrantStatus.ALREADY_PRESENT, "idempotent_instance");
        }

        if (!bypassEligibility && !offerEligibleForGrant(level, player, offer, state)) {
            return new GrantResult(offerId, "", GrantStatus.REJECTED, "offer_conditions_not_met");
        }

        String instanceId = nextRuntimeInstanceId(state);
        CandidateSelection selection = selectCandidates(
                level, player, offer, state, snapshot, instanceId);
        if (selection.candidates().isEmpty()) {
            return new GrantResult(offerId, "", GrantStatus.REJECTED, selection.detail());
        }
        snapshot = datapackService.pinSnapshot(snapshot, "ascension.grant_offer_internal");

        boolean alreadyPending = !state.pendingAscensionOfferInstances().isEmpty();
        WorldAwakenedAscensionOfferRuntime runtime = WorldAwakenedAscensionOfferRuntime.pending(
                instanceId,
                offerId,
                normalizedSource,
                System.currentTimeMillis(),
                selection.candidates(), selection.resolvedChoices());
        state.pendingAscensionOfferInstances().put(instanceId, runtime);
        PlayerJourney.changed(player);
        refreshSummarySets(state);
        state.markDirty();

        if (!alreadyPending || WorldAwakenedCommonConfig.REMIND_PENDING_OFFERS.get()) {
            notifyOfferAvailable(player, offerId, alreadyPending, snapshot);
        }

        WorldAwakenedLog.debug(
                LOGGER,
                WorldAwakenedLogCategory.PIPELINE,
                "Granted ascension offer {} instance={} to {} source={} reason={}",
                offerId,
                instanceId,
                player.getGameProfile().name(),
                grantSource,
                selection.detail());
        return new GrantResult(offerId, instanceId, GrantStatus.GRANTED, selection.detail());
    }

    static boolean hasExplicitAutomaticAvailability(AscensionOfferDefinition offer) {
        return offer != null && offer.stageFilters().isPresent();
    }

    static String automaticOfferSourceKey(AscensionOfferDefinition offer) {
        return "automatic:" + offer.id();
    }

    static boolean hasOfferInstance(
            WorldAwakenedPlayerProgressionSavedData.PlayerStageState state,
            Identifier offerId) {
        return state.pendingAscensionOfferInstances().values().stream().anyMatch(runtime -> runtime.offerId().equals(offerId))
                || state.resolvedAscensionOfferInstances().values().stream().anyMatch(runtime -> runtime.offerId().equals(offerId));
    }

    private static String existingOfferInstanceId(
            WorldAwakenedPlayerProgressionSavedData.PlayerStageState state,
            Identifier offerId) {
        return state.pendingAscensionOfferInstances().values().stream()
                .filter(runtime -> runtime.offerId().equals(offerId))
                .map(WorldAwakenedAscensionOfferRuntime::instanceId)
                .findFirst()
                .orElseGet(() -> state.resolvedAscensionOfferInstances().values().stream()
                        .filter(runtime -> runtime.offerId().equals(offerId))
                        .map(WorldAwakenedAscensionOfferRuntime::instanceId)
                        .findFirst()
                        .orElse(""));
    }

    void remindPendingOnLogin(ServerPlayer player) {
        if (!WorldAwakenedFeatureGates.ascensionEnabled() || !WorldAwakenedCommonConfig.REMIND_PENDING_OFFERS.get()) return;
        WorldAwakenedPlayerProgressionSavedData.get(player.level()).getIfPresent(player.getUUID())
                .flatMap(WorldAwakenedAscensionService::activePendingRuntime)
                .ifPresent(runtime -> notifyOfferAvailable(player, runtime.offerId(), false, datapackService.currentSnapshot()));
    }

    private void notifyOfferAvailable(
            ServerPlayer player,
            Identifier offerId,
            boolean queued,
            WorldAwakenedDatapackSnapshot pinnedSnapshot) {
        if (!WorldAwakenedCommonConfig.SHOW_ASCENSION_NOTIFICATIONS.get()) {
            return;
        }
        WorldAwakenedDatapackSnapshot snapshot = datapackService.pinSnapshot(pinnedSnapshot, "ascension.notify_offer");
        AscensionOfferDefinition offer = snapshot.data().ascensionOffers().get(offerId);
        if (offer == null || !offer.enabled()) return;
        WorldAwakenedNetwork.sendAscensionNotice(player, new WorldAwakenedAscensionNoticePayload(
                AscensionPresentation.component(offer.displayName(), AscensionPresentation.readable(offerId.getPath())),
                offer.theme().map(Identifier::toString).orElse(""),
                WorldAwakenedConfigService.settings().ascensionTheme(), queued));
    }

    private CandidateSelection selectCandidates(
            ServerLevel level,
            ServerPlayer player,
            AscensionOfferDefinition offer,
            WorldAwakenedPlayerProgressionSavedData.PlayerStageState state,
            WorldAwakenedDatapackSnapshot snapshot,
            String instanceId) {
        Optional<CandidateSelection> generated = selectGeneratedCandidates(level, player, offer, snapshot, instanceId);
        if (generated.isPresent()) {
            return generated.get();
        }
        Map<Identifier, AscensionRewardDefinition> rewardDefinitions = snapshot.data().ascensionRewards();
        List<AscensionRewardDefinition> pool = resolveOfferPool(offer, rewardDefinitions);
        if (pool.isEmpty()) {
            return new CandidateSelection(List.of(), List.of(), "no_reward_pool");
        }

        List<AscensionRewardDefinition> eligible = new ArrayList<>();
        for (AscensionRewardDefinition reward : pool) {
            if (rewardStillEligible(level, player, offer, reward, state, rewardDefinitions)) {
                eligible.add(reward);
            }
        }
        if (eligible.isEmpty()) {
            return new CandidateSelection(List.of(), List.of(), "no_eligible_rewards");
        }

        int choiceCount = Math.max(1, offer.choiceCount());
        List<Identifier> selected = drawCandidates(level, player.getUUID(), offer, eligible, choiceCount);
        return new CandidateSelection(selected, List.of(), "selected_count=" + selected.size());
    }

    static List<Identifier> drawCandidates(ServerLevel level, java.util.UUID playerId,
            AscensionOfferDefinition offer, List<AscensionRewardDefinition> eligible, int choiceCount) {
        return switch (offer.offerMode()) {
            case EXPLICIT_LIST -> eligible.stream()
                    .limit(choiceCount)
                    .map(AscensionRewardDefinition::id)
                    .toList();
            case WEIGHTED_FROM_POOL, WEIGHTED_FROM_TAG_GROUP -> weightedSample(
                    eligible,
                    choiceCount,
                    WorldAwakenedWorldProgressionSavedData.ascensionDrawId(level) + "|" + playerId + "|" + offer.id());
        };
    }

    private Optional<CandidateSelection> selectGeneratedCandidates(
            ServerLevel level,
            ServerPlayer player,
            AscensionOfferDefinition offer,
            WorldAwakenedDatapackSnapshot snapshot,
            String instanceId) {
        if (offer.effectGenerationPool().isEmpty()) {
            return Optional.empty();
        }
        EffectGenerationPoolDefinition pool = snapshot.data().effectGenerationPools().get(offer.effectGenerationPool().get());
        if (pool == null || !pool.enabled() || pool.scope() != WorldAwakenedEffectScope.ASCENSION) {
            return Optional.of(new CandidateSelection(List.of(), List.of(), "missing_generated_effect_pool"));
        }
        if (pool.mode() == WorldAwakenedGenerationMode.CURATED) {
            return Optional.empty();
        }
        if (!evaluateStageFilters(level, player, pool.stageFilters())) {
            return Optional.of(new CandidateSelection(List.of(), List.of(), "generated_pool_stage_filter_failed"));
        }
        if (pool.mode() == WorldAwakenedGenerationMode.MIXED
                && !chooseGeneratedSource(pool, instanceId)) {
            return Optional.empty();
        }

        return Optional.of(generateChoices(pool, snapshot.data().configuredEffects(), snapshot.data().rarities(),
                instanceId, offer.choiceCount(), WorldAwakenedConfigService.settings().maximumGeneratedAscensionNameDescriptors()));
    }

    // Shared by grants and isolated editor previews. This step has no player or save access.
    static CandidateSelection generateChoices(EffectGenerationPoolDefinition pool,
            Map<Identifier, ConfiguredEffectDefinition> definitions, Map<Identifier, RarityDefinition> rarities,
            String instanceId, int choiceCount, int maximumNameDescriptors) {
        List<WorldAwakenedEffectCandidate> candidates = new ArrayList<>();
        for (Identifier effectId : pool.configuredEffects()) {
            ConfiguredEffectDefinition effect = definitions.get(effectId);
            if (effect == null || !effect.enabled() || effect.scope() != WorldAwakenedEffectScope.ASCENSION) continue;
            candidates.add(new WorldAwakenedEffectCandidate(
                    effect.id(), effect.effectType(), effect.parameters(), effect.power(), effect.nameDescriptor(), effect.selectionWeight(),
                    effect.allowRepeat(), Set.copyOf(effect.excludes())));
        }
        if (candidates.isEmpty()) {
            return new CandidateSelection(List.of(), List.of(), "no_generated_effect_candidates");
        }

        Map<Integer, Integer> sizes = new LinkedHashMap<>();
        for (EffectGenerationPoolDefinition.SizeWeight size : pool.combinationSizes()) {
            sizes.put(size.size(), size.weight());
        }
        List<WorldAwakenedAscensionOfferRuntime.ResolvedChoice> resolvedChoices = new ArrayList<>();
        List<Identifier> candidateIds = new ArrayList<>();
        for (int index = 0; index < Math.max(1, choiceCount); index++) {
            String choiceSeed = instanceId + ":" + index;
            Optional<WorldAwakenedGeneratedResult> result = WorldAwakenedEffectGenerationService.generate(
                    choiceSeed, candidates, WorldAwakenedGenerationSpec.generated(sizes), rarities, seed(choiceSeed));
            if (result.isEmpty()) continue;
            Identifier rewardId = Identifier.fromNamespaceAndPath(
                    WorldAwakenedConstants.MOD_ID, "generated/" + instanceId + "/" + index);
            AscensionRewardDefinition reward = generatedRewardDefinition(rewardId, result.get(), maximumNameDescriptors);
            candidateIds.add(rewardId);
            resolvedChoices.add(new WorldAwakenedAscensionOfferRuntime.ResolvedChoice(rewardId, reward));
        }
        return new CandidateSelection(
                List.copyOf(candidateIds), List.copyOf(resolvedChoices), "generated_count=" + candidateIds.size());
    }

    static boolean chooseGeneratedSource(EffectGenerationPoolDefinition pool, String instanceId) {
        int curated = Math.max(0, pool.curatedSourceWeight());
        int generated = Math.max(0, pool.generatedSourceWeight());
        if (generated <= 0) return false;
        if (curated <= 0) return true;
        return new SplittableRandom(seed(instanceId + ":source")).nextInt(curated + generated) >= curated;
    }

    static AscensionRewardDefinition generatedRewardDefinition(
            Identifier rewardId, WorldAwakenedGeneratedResult result, int maximumNameDescriptors) {
        List<AscensionComponentDefinition> components = result.effects().stream()
                .map(effect -> new AscensionComponentDefinition(
                        effect.effectType(), true, 0, effect.parameters(), List.of(), List.of(), List.of(),
                        false, Optional.empty(), AscensionComponentSuppressionPolicy.REWARD_ONLY))
                .toList();
        Optional<String> rarity = result.rarityId().map(Identifier::toString);
        List<String> descriptors = WorldAwakenedGeneratedNameResolver.resolve(result.effects().stream()
                .map(effect -> new WorldAwakenedGeneratedNameResolver.DescriptorCandidate(
                        effect.configuredEffectId(), effect.power(), effect.nameDescriptor()))
                .toList(), maximumNameDescriptors);
        String generatedName = WorldAwakenedGeneratedNameResolver.joinAscensionDescriptors(descriptors);
        return new AscensionRewardDefinition(
                1,
                rewardId,
                true,
                components,
                new AscensionRewardDefinition.RewardPresentation(
                        generatedName.isBlank()
                                ? generatedText("worldawakened.ascension.generated", "Generated Ascension")
                                : new JsonPrimitive(generatedName),
                        Optional.of(generatedText("worldawakened.ascension.generated.desc", "A generated permanent adaptation.")),
                        Optional.empty(), rarity, List.of("generated"), Optional.empty()),
                new AscensionRewardDefinition.RewardWeights(Optional.empty(), Optional.empty()),
                new AscensionRewardDefinition.RewardConstraints(Optional.empty(), List.of(), List.of(), List.of(), 1));
    }

    private static JsonObject generatedText(String key, String fallback) {
        JsonObject text = new JsonObject();
        text.addProperty("translate", key);
        text.addProperty("fallback", fallback);
        return text;
    }

    private boolean offerEligibleForGrant(
            ServerLevel level,
            ServerPlayer player,
            AscensionOfferDefinition offer,
            WorldAwakenedPlayerProgressionSavedData.PlayerStageState state) {
        if (!offer.triggerConditions().isEmpty()
                && !evaluateConditions(level, player, offer.id(), "offer_trigger", offer.triggerConditions(), state, true)) {
            return false;
        }
        if (!evaluateApotheosisTierFilters(level, player, offer.id(), offer.apotheosisTierFilters())) {
            return false;
        }
        return evaluateStageFilters(level, player, offer.stageFilters());
    }

    private boolean rewardStillEligible(
            ServerLevel level,
            ServerPlayer player,
            AscensionOfferDefinition offer,
            AscensionRewardDefinition reward,
            WorldAwakenedPlayerProgressionSavedData.PlayerStageState state,
            Map<Identifier, AscensionRewardDefinition> rewardDefinitions) {
        if (!reward.enabled()) {
            return false;
        }
        if (rewardBlockedByOfferReusePolicy(offer, reward.id(), state)) {
            return false;
        }

        if (reward.uniqueGroup().isPresent()) {
            String uniqueGroup = reward.uniqueGroup().get();
            for (Identifier chosenRewardId : state.chosenAscensionRewards()) {
                AscensionRewardDefinition chosen = resolveStoredRewardDefinition(state, rewardDefinitions, chosenRewardId);
                if (chosen != null && chosen.uniqueGroup().isPresent() && uniqueGroup.equals(chosen.uniqueGroup().get())) {
                    return false;
                }
            }
        }

        if (!reward.exclusionTags().isEmpty()) {
            Set<String> chosenTags = state.chosenAscensionRewards().stream()
                    .map(chosenRewardId -> resolveStoredRewardDefinition(state, rewardDefinitions, chosenRewardId))
                    .filter(java.util.Objects::nonNull)
                    .flatMap(definition -> definition.tags().stream())
                    .map(tag -> tag.toLowerCase(Locale.ROOT))
                    .collect(Collectors.toSet());
            for (String exclusion : reward.exclusionTags()) {
                if (chosenTags.contains(exclusion.toLowerCase(Locale.ROOT))) {
                    return false;
                }
            }
        }

        if (!reward.requiresConditions().isEmpty()
                && !evaluateConditions(level, player, reward.id(), "reward_requires", reward.requiresConditions(), state, false)) {
            return false;
        }
        if (!reward.forbiddenConditions().isEmpty()
                && evaluateConditions(level, player, reward.id(), "reward_forbidden", reward.forbiddenConditions(), state, false)) {
            return false;
        }
        return true;
    }

    private static AscensionRewardDefinition resolveStoredRewardDefinition(
            WorldAwakenedPlayerProgressionSavedData.PlayerStageState state,
            Map<Identifier, AscensionRewardDefinition> rewardDefinitions,
            Identifier rewardId) {
        for (WorldAwakenedAscensionOfferRuntime runtime : state.pendingAscensionOfferInstances().values()) {
            Optional<AscensionRewardDefinition> resolved = runtime.resolvedChoice(rewardId);
            if (resolved.isPresent()) return resolved.get();
        }
        for (WorldAwakenedAscensionOfferRuntime runtime : state.resolvedAscensionOfferInstances().values()) {
            Optional<AscensionRewardDefinition> resolved = runtime.resolvedChoice(rewardId);
            if (resolved.isPresent()) return resolved.get();
        }
        return rewardDefinitions.get(rewardId);
    }

    static boolean rewardBlockedByOfferReusePolicy(
            AscensionOfferDefinition offer,
            Identifier rewardId,
            WorldAwakenedPlayerProgressionSavedData.PlayerStageState state) {
        if (offer.rewardRepeatPolicy() != AscensionRewardRepeatPolicy.ALLOW_ALL
                && state.chosenAscensionRewards().contains(rewardId)) {
            return true;
        }
        if (offer.rewardRepeatPolicy() == AscensionRewardRepeatPolicy.BLOCK_ALL
                && state.forfeitedAscensionRewards().contains(rewardId)) {
            return true;
        }
        return false;
    }

    private boolean evaluateConditions(
            ServerLevel level,
            ServerPlayer player,
            Identifier objectId,
            String scope,
            List<JsonElement> conditions,
            WorldAwakenedPlayerProgressionSavedData.PlayerStageState state,
            boolean applyChance) {
        RuleDefinition synthetic = new RuleDefinition(
                1,
                Identifier.fromNamespaceAndPath(WorldAwakenedConstants.MOD_ID, "ascension/" + scope + "/" + objectId.getPath()),
                true,
                0,
                conditions,
                List.of(),
                1.0D,
                1.0D,
                Optional.empty(),
                ExecutionScope.PLAYER,
                List.of("ascension"));
        List<WorldAwakenedRuleEngine.CompiledRule> compiled = WorldAwakenedRuleEngine.compile(List.of(synthetic));
        if (compiled.isEmpty()) {
            return true;
        }

        WorldAwakenedRuleMatchContext context = buildRuleMatchContext(level, player, state);
        WorldAwakenedRuleEvaluation evaluation = WorldAwakenedRuleEngine.evaluate(
                compiled,
                stageService.stageRegistry(),
                context,
                applyChance);
        return evaluation.matchedCount() > 0;
    }

    private WorldAwakenedRuleMatchContext buildRuleMatchContext(
            ServerLevel level,
            ServerPlayer player,
            WorldAwakenedPlayerProgressionSavedData.PlayerStageState state) {
        Set<Identifier> pendingOfferDefinitions = state.pendingAscensionOfferInstances().values().stream()
                .map(WorldAwakenedAscensionOfferRuntime::offerId)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        Optional<Identifier> biomeId = Optional.empty();
        OptionalDouble localDifficulty = OptionalDouble.empty();
        OptionalDouble distance = OptionalDouble.empty();
        if (player != null) {
            BlockPos pos = player.blockPosition();
            Optional<ResourceKey<Biome>> key = level.getBiome(pos).unwrapKey();
            biomeId = key.map(ResourceKey::identifier);
            localDifficulty = OptionalDouble.of(level.getCurrentDifficultyAt(pos).getEffectiveDifficulty());
            distance = OptionalDouble.of(player.position().distanceTo(Vec3.atCenterOf(level.getRespawnData().pos())));
        }

        Set<String> loadedMods = LoadedMods.IDS;
        Map<String, Boolean> toggles = new LinkedHashMap<>();
        toggles.put("general.enable_mod", WorldAwakenedCommonConfig.ENABLE_MOD.get());
        toggles.put("general.debug_logging", WorldAwakenedCommonConfig.DEBUG_LOGGING.get());
        toggles.put("general.enable_debug_commands", WorldAwakenedCommonConfig.ENABLE_DEBUG_COMMANDS.get());
        toggles.put("general.validation_logging", WorldAwakenedCommonConfig.VALIDATION_LOGGING.get());
        toggles.put("compat.apotheosis.enabled", WorldAwakenedCommonConfig.APOTHEOSIS_ENABLED.get());
        toggles.put("compat.apotheosis.allow_world_tier_conditions", WorldAwakenedCommonConfig.ALLOW_WORLD_TIER_CONDITIONS.get());
        toggles.put("compat.apotheosis.allow_world_tier_stage_unlocks", WorldAwakenedCommonConfig.ALLOW_WORLD_TIER_STAGE_UNLOCKS.get());

        Set<Identifier> worldStages = stageService.getUnlockedStages(level);
        Set<Identifier> playerStages = stageService.getUnlockedStages(level, player);
        WorldAwakenedCompatibilityService.ApotheosisTierResolution apotheosisTier =
                compatibilityService.resolveApotheosisWorldTier(
                        level,
                        player,
                        WorldAwakenedCompatibilityService.ApotheosisTierUseCase.CONDITIONS);

        return new WorldAwakenedRuleMatchContext(
                "ascension",
                Optional.empty(),
                level.dimension().identifier(),
                biomeId,
                Optional.empty(),
                Set.of(),
                Optional.of(player.getStringUUID()),
                Optional.empty(),
                true,
                false,
                false,
                false,
                OptionalLong.of(Math.max(0L, level.getOverworldClockTime() / 24000L)),
                distance,
                level.getServer().getPlayerCount(),
                localDifficulty,
                System.currentTimeMillis(),
                level.getGameTime(),
                worldStages,
                playerStages,
                WorldAwakenedRuleStateSnapshot.empty(),
                WorldAwakenedRuleStateSnapshot.empty(),
                Set.copyOf(state.chosenAscensionRewards()),
                Set.copyOf(pendingOfferDefinitions),
                Set.copyOf(loadedMods),
                Map.copyOf(toggles),
                false,
                Optional.empty(),
                Set.of(),
                Optional.empty(),
                apotheosisTier.tierValue(),
                apotheosisTier.available()
                        ? Optional.empty()
                        : Optional.of(apotheosisTier.detail()));
    }

    private boolean evaluateApotheosisTierFilters(
            ServerLevel level,
            ServerPlayer player,
            Identifier offerId,
            Optional<JsonElement> rawFilter) {
        Optional<WorldAwakenedApotheosisTierFilter> filter = WorldAwakenedApotheosisTierFilter.compile(rawFilter);
        if (filter.isEmpty()) {
            return true;
        }
        WorldAwakenedCompatibilityService.ApotheosisTierResolution tier =
                compatibilityService.resolveApotheosisWorldTier(
                        level,
                        player,
                        WorldAwakenedCompatibilityService.ApotheosisTierUseCase.STAGE_UNLOCKS);
        if (!tier.available() || tier.tierValue().isEmpty()) {
            WorldAwakenedLog.debug(
                    LOGGER,
                    WorldAwakenedLogCategory.COMPAT,
                    "Ascension offer {} skipped due unavailable Apotheosis tier filter context: code={} detail={}",
                    offerId,
                    tier.diagnosticCode(),
                    tier.detail());
            return false;
        }
        return filter.get().matches(tier.tierValue().getAsDouble());
    }

    private boolean evaluateStageFilters(ServerLevel level, ServerPlayer player, Optional<JsonElement> stageFilters) {
        if (stageFilters.isEmpty() || !stageFilters.get().isJsonObject()) {
            return true;
        }
        JsonObject filter = stageFilters.get().getAsJsonObject();
        Set<Identifier> active = stageService.getActiveStages(level, player);
        WorldAwakenedStageRegistry registry = stageService.stageRegistry();

        if (filter.has("all_of") && filter.get("all_of").isJsonArray()) {
            for (JsonElement entry : filter.getAsJsonArray("all_of")) {
                Identifier stageId = parseIdentifier(entry);
                if (stageId == null || !hasStage(active, registry, stageId)) {
                    return false;
                }
            }
        }
        if (filter.has("any_of") && filter.get("any_of").isJsonArray()) {
            boolean any = false;
            for (JsonElement entry : filter.getAsJsonArray("any_of")) {
                Identifier stageId = parseIdentifier(entry);
                if (stageId != null && hasStage(active, registry, stageId)) {
                    any = true;
                    break;
                }
            }
            if (!any) {
                return false;
            }
        }
        if (filter.has("none_of") && filter.get("none_of").isJsonArray()) {
            for (JsonElement entry : filter.getAsJsonArray("none_of")) {
                Identifier stageId = parseIdentifier(entry);
                if (stageId != null && hasStage(active, registry, stageId)) {
                    return false;
                }
            }
        }
        return true;
    }

    static List<AscensionRewardDefinition> resolveOfferPool(
            AscensionOfferDefinition offer,
            Map<Identifier, AscensionRewardDefinition> rewardDefinitions) {
        LinkedHashMap<Identifier, AscensionRewardDefinition> pool = new LinkedHashMap<>();
        for (Identifier rewardId : offer.candidateRewards()) {
            AscensionRewardDefinition reward = rewardDefinitions.get(rewardId);
            if (reward != null && reward.enabled()) {
                pool.put(reward.id(), reward);
            }
        }
        if (!offer.candidateRewardTags().isEmpty()) {
            Set<String> tags = offer.candidateRewardTags().stream()
                    .map(tag -> tag.toLowerCase(Locale.ROOT))
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            // Only tag expansion comes from an unordered registry. Keep authored candidates first.
            var matches = rewardDefinitions.values().stream()
                    .filter(AscensionRewardDefinition::enabled)
                    .filter(reward -> reward.tags().stream()
                            .anyMatch(tag -> tags.contains(tag.toLowerCase(Locale.ROOT))));
            if (offer.offerMode() != AscensionOfferMode.EXPLICIT_LIST) {
                matches = matches.sorted(java.util.Comparator.comparing(reward -> reward.id().toString()));
            }
            matches.forEachOrdered(reward -> pool.put(reward.id(), reward));
        }
        return List.copyOf(pool.values());
    }

    static List<Identifier> weightedSample(List<AscensionRewardDefinition> rewards, int count, String seedKey) {
        if (rewards.isEmpty()) {
            return List.of();
        }
        List<AscensionRewardDefinition> pool = new ArrayList<>(rewards);
        List<Identifier> selected = new ArrayList<>();
        SplittableRandom random = new SplittableRandom(seed(seedKey));
        while (!pool.isEmpty() && selected.size() < count) {
            double total = 0.0D;
            for (AscensionRewardDefinition reward : pool) {
                total += Math.max(0.0001D, reward.offerWeight().orElse(1.0D));
            }
            double roll = random.nextDouble() * total;
            double cursor = 0.0D;
            int picked = 0;
            for (int index = 0; index < pool.size(); index++) {
                cursor += Math.max(0.0001D, pool.get(index).offerWeight().orElse(1.0D));
                if (roll <= cursor) {
                    picked = index;
                    break;
                }
            }
            AscensionRewardDefinition reward = pool.remove(picked);
            selected.add(reward.id());
        }
        return List.copyOf(selected);
    }

    private static long seed(String value) {
        long seed = 0x9E3779B97F4A7C15L;
        for (int index = 0; index < value.length(); index++) {
            seed ^= value.charAt(index);
            seed *= 0x100000001B3L;
            seed ^= (seed >>> 31);
        }
        return seed;
    }

    private static String normalizeSourceKey(Identifier offerId, String sourceProgressionKey) {
        if (sourceProgressionKey == null || sourceProgressionKey.isBlank()) {
            return offerId.toString();
        }
        return sourceProgressionKey.trim();
    }

    private static Optional<WorldAwakenedAscensionOfferRuntime> activePendingRuntime(
            WorldAwakenedPlayerProgressionSavedData.PlayerStageState state) {
        return state.pendingAscensionOfferInstances().values().stream().findFirst();
    }

    private static Optional<WorldAwakenedAscensionOfferRuntime> findRuntimeByOfferAndSource(
            WorldAwakenedPlayerProgressionSavedData.PlayerStageState state,
            Identifier offerId,
            String sourceKey) {
        return state.pendingAscensionOfferInstances().values().stream()
                .filter(runtime -> runtime.offerId().equals(offerId) && runtime.sourceKey().equals(sourceKey))
                .findFirst()
                .or(() -> state.resolvedAscensionOfferInstances().values().stream()
                        .filter(runtime -> runtime.offerId().equals(offerId) && runtime.sourceKey().equals(sourceKey))
                        .findFirst());
    }

    private static String nextRuntimeInstanceId(WorldAwakenedPlayerProgressionSavedData.PlayerStageState state) {
        LinkedHashSet<String> existingIds = new LinkedHashSet<>();
        existingIds.addAll(state.pendingAscensionOfferInstances().keySet());
        existingIds.addAll(state.resolvedAscensionOfferInstances().keySet());
        String candidate = WorldAwakenedAscensionOfferRuntime.randomOpaqueInstanceId();
        while (existingIds.contains(candidate)) {
            candidate = WorldAwakenedAscensionOfferRuntime.randomOpaqueInstanceId();
        }
        return candidate;
    }

    /**
     * Generated choices are frozen into their offer instance. They intentionally take precedence
     * over datapack definitions so a reload or an editor change cannot rewrite an already-offered
     * or already-selected permanent reward.
     */
    private static AscensionRewardDefinition resolveRewardDefinition(
            WorldAwakenedDatapackSnapshot snapshot,
            WorldAwakenedPlayerProgressionSavedData.PlayerStageState state,
            Identifier rewardId) {
        if (state != null) {
            for (WorldAwakenedAscensionOfferRuntime runtime : state.pendingAscensionOfferInstances().values()) {
                Optional<AscensionRewardDefinition> resolved = runtime.resolvedChoice(rewardId);
                if (resolved.isPresent()) return resolved.get();
            }
            for (WorldAwakenedAscensionOfferRuntime runtime : state.resolvedAscensionOfferInstances().values()) {
                Optional<AscensionRewardDefinition> resolved = runtime.resolvedChoice(rewardId);
                if (resolved.isPresent()) return resolved.get();
            }
        }
        return snapshot.data().ascensionRewards().get(rewardId);
    }

    private static WorldAwakenedPlayerProgressionSavedData.PlayerStageState playerState(ServerLevel level, ServerPlayer player) {
        return WorldAwakenedPlayerProgressionSavedData.get(level).getOrCreate(player.getUUID());
    }

    private static void refreshSummarySets(WorldAwakenedPlayerProgressionSavedData.PlayerStageState state) {
        WorldAwakenedAscensionStateEditor.rebuildSummarySets(state);
    }

    private static Identifier parseIdentifier(JsonElement element) {
        if (element == null || !element.isJsonPrimitive()) {
            return null;
        }
        String raw = element.getAsString();
        Identifier parsed = Identifier.tryParse(raw);
        if (parsed != null) {
            return parsed;
        }
        if (!raw.contains(":")) {
            return Identifier.tryParse(WorldAwakenedConstants.MOD_ID + ":" + raw);
        }
        return null;
    }

    public record ResetSummary(
            int pendingOffers,
            int resolvedOffers,
            int chosenRewards,
            int forfeitedRewards) {
        public int totalCleared() {
            return pendingOffers + resolvedOffers + chosenRewards + forfeitedRewards;
        }
    }

    public record RevokeSummary(int reopenedOffers, boolean removedLooseRewardOnly) {
        public boolean changed() {
            return reopenedOffers > 0 || removedLooseRewardOnly;
        }
    }

    private static boolean hasStage(Set<Identifier> activeStages, WorldAwakenedStageRegistry registry, Identifier requested) {
        Optional<Identifier> canonical = registry.resolveCanonicalId(requested);
        if (canonical.isPresent()) {
            return activeStages.contains(canonical.get());
        }
        return activeStages.contains(requested);
    }

    record CandidateSelection(
            List<Identifier> candidates,
            List<WorldAwakenedAscensionOfferRuntime.ResolvedChoice> resolvedChoices,
            String detail) {
    }

    private record ScreenSession(long revision, long generation, WorldAwakenedAscensionOfferRuntime runtime) {
    }

    public record OpenOfferView(Identifier offerId, WorldAwakenedOpenAscensionOfferPayload payload) {
        public String instanceId() { return payload.instanceId(); }
        public String title() { return payload.title(); }
    }

    public record GrantResult(
            Identifier offerId,
            String instanceId,
            GrantStatus status,
            String detail) {
    }

    public enum GrantStatus {
        GRANTED,
        ALREADY_PRESENT,
        REJECTED
    }

    public record ChooseResult(
            ChooseStatus status,
            String detail) {
    }

    public enum ChooseStatus {
        ACCEPTED,
        REJECTED
    }

    public record SuppressionMutationResult(
            boolean changed,
            String detail,
            String diagnosticCode,
            Identifier rewardId,
            Set<String> componentKeys) {
    }

    public enum RewardLiveState {
        ACTIVE,
        SUPPRESSED,
        PARTIALLY_SUPPRESSED,
        SUPPRESSED_GROUP,
        SUPPRESSION_REJECTED_INVALID_GROUP_STATE,
        SUPPRESSION_REJECTED_NOT_INDEPENDENTLY_SUPPORTED,
        MISSING_DEFINITION,
        UNKNOWN
    }

    public record RewardSuppressionView(
            Identifier rewardId,
            boolean owned,
            boolean rewardSuppressed,
            RewardLiveState liveState,
            Set<String> configuredSuppressedComponentKeys,
            Set<String> effectiveSuppressedComponentKeys,
            Set<String> missingSuppressedComponentKeys,
            String rejectionCode,
            String rejectionDetail,
            boolean groupedSuppressionActive) {
        static RewardSuppressionView unknown(Identifier rewardId) {
            return new RewardSuppressionView(
                    rewardId,
                    false,
                    false,
                    RewardLiveState.UNKNOWN,
                    Set.of(),
                    Set.of(),
                    Set.of(),
                    "",
                    "",
                    false);
        }
    }

    private record ComponentSuppressionEntry(
            int index,
            AscensionComponentDefinition component,
            String componentKey,
            AscensionComponentSuppressionPolicy effectivePolicy,
            Optional<String> normalizedGroup,
            boolean componentLevelSupported) {
    }

    private record ComponentSuppressionResolution(
            boolean accepted,
            String detail,
            String code,
            Set<String> componentKeys,
            boolean groupedSuppression) {
        static ComponentSuppressionResolution accepted(Set<String> componentKeys, boolean groupedSuppression) {
            return new ComponentSuppressionResolution(true, "", "", Set.copyOf(componentKeys), groupedSuppression);
        }

        static ComponentSuppressionResolution rejected(String detail, String code) {
            return new ComponentSuppressionResolution(false, detail, code, Set.of(), false);
        }
    }
}
