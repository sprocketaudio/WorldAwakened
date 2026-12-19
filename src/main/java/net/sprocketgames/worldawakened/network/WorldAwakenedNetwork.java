package net.sprocketgames.worldawakened.network;

import net.sprocketgames.worldawakened.progression.JournalDefinition;
import net.sprocketgames.worldawakened.narrative.NarrativeDefinition;
import java.util.Map;

import org.slf4j.Logger;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.sprocketgames.worldawakened.WorldAwakenedMod;
import net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionService;
import net.sprocketgames.worldawakened.config.WorldAwakenedCommonConfig;
import net.sprocketgames.worldawakened.config.WorldAwakenedConfigService;
import net.sprocketgames.worldawakened.config.WorldAwakenedEditorSettings;
import net.sprocketgames.worldawakened.config.WorldAwakenedProfileOverrideService;
import net.sprocketgames.worldawakened.data.definition.MobMutatorDefinition;
import net.sprocketgames.worldawakened.data.definition.MutationPoolDefinition;
import net.sprocketgames.worldawakened.data.definition.StageDefinition;
import net.sprocketgames.worldawakened.data.definition.TriggerRuleDefinition;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackSnapshot;
import net.sprocketgames.worldawakened.debug.WorldAwakenedLog;
import net.sprocketgames.worldawakened.debug.WorldAwakenedLogCategory;
import net.sprocketgames.worldawakened.debug.WorldAwakenedDiagnosticCodes;
import net.sprocketgames.worldawakened.mutator.WorldAwakenedGlowStyleState;
import net.sprocketgames.worldawakened.progression.WorldAwakenedProgressionMode;
import net.sprocketgames.worldawakened.generation.ConfiguredEffectDefinition;
import net.sprocketgames.worldawakened.generation.EffectGenerationPoolDefinition;
import net.sprocketgames.worldawakened.rarity.RarityDefinition;

public final class WorldAwakenedNetwork {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String NETWORK_VERSION = "9";

    private WorldAwakenedNetwork() {
    }

    public static void registerPayloadHandlers(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(NETWORK_VERSION);
        registrar.playToClient(GuardOrbitPayload.TYPE,GuardOrbitPayload.CODEC,
                (payload,context)->dispatchAscension(payload,context,"handleGuardOrbit"));
        registrar.playToClient(DetectionPayload.TYPE, DetectionPayload.CODEC,
                (payload, context) -> dispatchAscension(payload, context, "handleDetection"));
        registrar.playToClient(NarrativePayload.TYPE, NarrativePayload.CODEC,
                (payload, context) -> dispatchAscension(payload, context, "handleNarrative"));
        registrar.playToServer(NarrativeRequest.TYPE, NarrativeRequest.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player)
                        net.sprocketgames.worldawakened.narrative.Narratives.request(player,payload);
                }));
        registrar.playToServer(JournalAck.TYPE, JournalAck.CODEC, (payload, context) -> {
            context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player)
                    net.sprocketgames.worldawakened.progression.PlayerJourney.acknowledge(player, payload.token());
            });
        });
        registrar.playToClient(JournalStatus.TYPE, JournalStatus.CODEC,
                (payload, context) -> dispatchAscension(payload, context, "handleJournalStatus"));
        registrar.playToServer(ClaimInspection.Request.TYPE,ClaimInspection.Request.CODEC,(request,context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player)
                        WorldAwakenedMod.ASCENSION_SERVICE.inspectClaim(player,request.key()).ifPresent(snapshot ->
                                PacketDistributor.sendToPlayer(player,new ClaimInspection(request.key(),
                                        snapshot.display(WorldAwakenedConfigService.settings().ascensionTheme()))));
                }));
        registrar.playToClient(ClaimInspection.TYPE,ClaimInspection.CODEC,
                (payload, context) -> dispatchAscension(payload,context,"handleClaim"));
        registrar.playToClient(JourneyPayload.TYPE, JourneyPayload.CODEC,
                (payload, context) -> dispatchAscension(payload, context, "handleJourney"));
        registrar.playToClient(ProgressHudPayload.TYPE, ProgressHudPayload.CODEC,
                (payload, context) -> dispatchAscension(payload, context, "handleProgress"));
        registrar.playToClient(
                WorldAwakenedOpenAscensionOfferPayload.TYPE,
                WorldAwakenedOpenAscensionOfferPayload.STREAM_CODEC,
                (payload, context) -> dispatchAscension(payload, context, "handleOpenOffer"));
        registrar.playToClient(
                WorldAwakenedAscensionNoticePayload.TYPE,
                WorldAwakenedAscensionNoticePayload.STREAM_CODEC,
                (payload, context) -> dispatchAscension(payload, context, "handleNotice"));
        registrar.playToClient(
                WorldAwakenedAscensionResultPayload.TYPE,
                WorldAwakenedAscensionResultPayload.STREAM_CODEC,
                (payload, context) -> dispatchAscension(payload, context, "handleResult"));
        registrar.playToServer(
                WorldAwakenedSelectAscensionRewardPayload.TYPE,
                WorldAwakenedSelectAscensionRewardPayload.STREAM_CODEC,
                WorldAwakenedNetwork::handleSelectAscensionReward);
        registrar.playToClient(
                WorldAwakenedGlowStylePayload.TYPE,
                WorldAwakenedGlowStylePayload.STREAM_CODEC,
                WorldAwakenedNetwork::handleGlowStyleState);
        registrar.playToClient(
                WorldAwakenedOpenConfigPayload.TYPE,
                WorldAwakenedOpenConfigPayload.STREAM_CODEC,
                WorldAwakenedNetwork::handleOpenConfig);
        registrar.playToServer(
                WorldAwakenedApplyConfigPayload.TYPE,
                WorldAwakenedApplyConfigPayload.STREAM_CODEC,
                WorldAwakenedNetwork::handleApplyConfig);
        registrar.playToServer(
                WorldAwakenedApplyMutationPoolPayload.TYPE,
                WorldAwakenedApplyMutationPoolPayload.STREAM_CODEC,
                WorldAwakenedNetwork::handleApplyMutationPool);
        registrar.playToServer(
                WorldAwakenedApplyAuthoringPayload.TYPE,
                WorldAwakenedApplyAuthoringPayload.STREAM_CODEC,
                WorldAwakenedNetwork::handleApplyAuthoring);
        registrar.playToServer(
                WorldAwakenedProfileOperationPayload.TYPE,
                WorldAwakenedProfileOperationPayload.STREAM_CODEC,
                WorldAwakenedNetwork::handleProfileOperation);
    }

    public static void sendOpenAscensionOffer(ServerPlayer player, WorldAwakenedAscensionService.OpenOfferView view) {
        PacketDistributor.sendToPlayer(player, view.payload());
    }

    public static void sendAscensionNotice(ServerPlayer player, WorldAwakenedAscensionNoticePayload notice) {
        // Synthetic server players can participate in progression without a negotiated client channel.
        if (player.connection != null && player.connection.hasChannel(notice)) {
            PacketDistributor.sendToPlayer(player, notice);
        } else {
            player.sendSystemMessage(notice.message("worldawakened.ascension.available", "worldawakened.ascension.queued"));
        }
    }

    public static void sendGlowStyleState(ServerPlayer player, Mob mob) {
        PacketDistributor.sendToPlayer(player, toGlowStylePayload(mob));
    }

    public static void sendGlowStyleStateToTracking(Mob mob) {
        PacketDistributor.sendToPlayersTrackingEntity(mob, toGlowStylePayload(mob));
    }

    public static void sendOpenConfig(ServerPlayer player) {
        sendConfigSnapshot(player, "ready", "");
    }

    private static void dispatchAscension(Object payload, IPayloadContext context, String method) {
        context.enqueueWork(() -> {
            try {
                Class<?> handler = Class.forName("net.sprocketgames.worldawakened.network.client.WorldAwakenedClientAscensionPayloadHandler");
                handler.getMethod(method, payload.getClass()).invoke(null, payload);
            } catch (ReflectiveOperationException exception) {
                WorldAwakenedLog.warn(
                        LOGGER,
                        WorldAwakenedLogCategory.PIPELINE,
                        "Failed to dispatch Ascension payload to {}: {}",
                        method, exception.getCause() == null ? exception : exception.getCause());
            }
        });
    }

    private static void handleGlowStyleState(WorldAwakenedGlowStylePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            try {
                Class<?> handlerClass = Class.forName("net.sprocketgames.worldawakened.network.client.WorldAwakenedClientGlowStylePayloadHandler");
                handlerClass.getMethod(
                        "handleGlowStyleState",
                        int.class,
                        boolean.class,
                        int.class,
                        float.class,
                        boolean.class,
                        boolean.class,
                        float.class,
                        float.class)
                        .invoke(
                                null,
                                payload.entityId(),
                                payload.active(),
                                payload.colorRgb(),
                                payload.brightness(),
                                payload.seeThroughWalls(),
                                payload.pulse(),
                                payload.pulseSpeed(),
                                payload.pulseStrength());
            } catch (ClassNotFoundException ignored) {
                // Dedicated server side: no client handler present.
            } catch (ReflectiveOperationException exception) {
                WorldAwakenedLog.warn(
                        LOGGER,
                        WorldAwakenedLogCategory.PIPELINE,
                        "Failed to dispatch glow style payload to client handler: {}",
                        exception.toString());
            }
        });
    }

    private static void handleOpenConfig(WorldAwakenedOpenConfigPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            try {
                Class<?> handlerClass = Class.forName(
                        "net.sprocketgames.worldawakened.network.client.WorldAwakenedClientConfigPayloadHandler");
                handlerClass.getMethod("handleSnapshot", String.class).invoke(null, payload.payloadJson());
            } catch (ClassNotFoundException ignored) {
                // Dedicated server side: no client handler present.
            } catch (ReflectiveOperationException exception) {
                WorldAwakenedLog.warn(
                        LOGGER,
                        WorldAwakenedLogCategory.CONFIG,
                        "Failed to dispatch native config payload to client handler: {}",
                        exception.toString());
            }
        });
    }

    private static void handleApplyConfig(WorldAwakenedApplyConfigPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!WorldAwakenedConfigService.isAuthorized(player)) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "World Awakened configuration update rejected: operator permission required."));
                WorldAwakenedLog.warn(
                        LOGGER,
                        WorldAwakenedLogCategory.CONFIG,
                        "Rejected unauthorized native configuration packet: code={} player={}",
                        WorldAwakenedDiagnosticCodes.NATIVE_CONFIG_PERMISSION_DENIED,
                        player.getGameProfile().name());
                return;
            }

            WorldAwakenedEditorSettings candidate;
            try {
                JsonObject root = JsonParser.parseString(payload.settingsJson()).getAsJsonObject();
                candidate = WorldAwakenedEditorSettings.fromJson(root);
            } catch (RuntimeException exception) {
                sendConfigSnapshot(player, "validation_failed", "The submitted settings payload is malformed.");
                return;
            }

            var errors = WorldAwakenedConfigService.validate(candidate);
            if (!errors.isEmpty()) {
                sendConfigSnapshot(player, "validation_failed", String.join(" ", errors));
                return;
            }

            WorldAwakenedConfigService.ConfigSnapshot before = WorldAwakenedConfigService.snapshot();
            if (payload.baseRevision() != before.revision()) {
                sendConfigSnapshot(
                        player,
                        "stale_revision",
                        "Settings changed on the server. Review the refreshed values and apply again.");
                return;
            }

            WorldAwakenedDatapackSnapshot candidateDatapack = null;
            if (before.settings().defaultGameplayEnabled() != candidate.defaultGameplayEnabled()) {
                candidateDatapack = WorldAwakenedConfigService.withPreviewSettings(
                        candidate,
                        () -> WorldAwakenedMod.DATAPACK_SERVICE.compile(player.level().getServer()));
                int currentErrors = WorldAwakenedMod.DATAPACK_SERVICE.currentSnapshot().validationSummary().errorCount();
                if (candidateDatapack.validationSummary().errorCount() > currentErrors) {
                    sendConfigSnapshot(
                            player,
                            "validation_failed",
                            "Enabling this profile introduced datapack validation errors; no settings were changed.");
                    return;
                }
            }

            WorldAwakenedConfigService.ApplyResult result = WorldAwakenedConfigService.apply(
                    player.level(),
                    payload.baseRevision(),
                    candidate,
                    player.getGameProfile().name());
            if (!result.accepted()) {
                sendConfigSnapshot(player, result.status().name().toLowerCase(java.util.Locale.ROOT), result.message());
                return;
            }
            if (candidateDatapack != null) {
                WorldAwakenedMod.DATAPACK_SERVICE.publish(candidateDatapack, "native_config_apply");
            }
            if (candidateDatapack != null
                    || result.previous().settings().ascensionEnabled() != result.current().settings().ascensionEnabled()) {
                WorldAwakenedMod.ASCENSION_SERVICE.reconcileAllOnlinePlayers(player.level().getServer(), "native_config_apply");
            } else if (before.settings().progressionMode() != candidate.progressionMode()
                    || !before.settings().ascensionTheme().equals(candidate.ascensionTheme())) {
                player.level().getServer().getPlayerList().getPlayers().forEach(
                        net.sprocketgames.worldawakened.progression.PlayerJourney::invalidate);
            }
            if (result.previous().settings().pressureEventsEnabled()
                    && !result.current().settings().pressureEventsEnabled()
                    && WorldAwakenedMod.INVASION_SERVICE.contextSnapshot(player.level()).invasionActive()) {
                WorldAwakenedMod.INVASION_SERVICE.stopActiveInvasionFromCommand(player.level());
            }
            sendConfigSnapshot(player, "applied", result.message());
        });
    }

    private static void handleApplyMutationPool(WorldAwakenedApplyMutationPoolPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (!WorldAwakenedConfigService.isAuthorized(player)) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "World Awakened profile update rejected: operator permission required."));
                return;
            }
            MutationPoolDefinition candidate;
            try {
                candidate = MutationPoolDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(payload.poolJson()))
                        .getOrThrow(message -> new IllegalArgumentException(message));
            } catch (RuntimeException exception) {
                sendConfigSnapshot(player, "validation_failed", "The submitted mutation pool is malformed.");
                return;
            }
            WorldAwakenedDatapackSnapshot source = WorldAwakenedMod.DATAPACK_SERVICE.sourceSnapshot();
            WorldAwakenedProfileOverrideService.ApplyResult result = payload.revert()
                    ? WorldAwakenedProfileOverrideService.revert(player.level(), payload.baseRevision(), candidate.id(), source)
                    : WorldAwakenedProfileOverrideService.apply(player.level(), payload.baseRevision(), candidate, source);
            if (result.accepted()) {
                WorldAwakenedMod.DATAPACK_SERVICE.publish(source, payload.revert()
                        ? "native_profile_revert" : "native_profile_apply");
                sendConfigSnapshot(player, "applied", result.message());
            } else {
                sendConfigSnapshot(player, "validation_failed", result.message());
            }
        });
    }

    private static void handleApplyAuthoring(WorldAwakenedApplyAuthoringPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (!WorldAwakenedConfigService.isAuthorized(player)) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "World Awakened profile update rejected: operator permission required."));
                return;
            }
            try {
                JsonObject root = JsonParser.parseString(payload.authoringJson()).getAsJsonObject();
                var stages = decodeDefinitions(root, "stages", StageDefinition.CODEC, StageDefinition::id);
                var triggers = decodeDefinitions(root, "trigger_rules", TriggerRuleDefinition.CODEC, TriggerRuleDefinition::id);
                var pools = decodeDefinitions(root, "mutation_pools", MutationPoolDefinition.CODEC, MutationPoolDefinition::id);
                var phaseMutationConfigurations = decodeDefinitions(root, "phase_mutation_configurations",
                        net.sprocketgames.worldawakened.config.WorldAwakenedPhaseMutationConfigurationDefinition.CODEC,
                        net.sprocketgames.worldawakened.config.WorldAwakenedPhaseMutationConfigurationDefinition::id);
                var offers = decodeDefinitions(root, "ascension_offers",
                        net.sprocketgames.worldawakened.data.definition.AscensionOfferDefinition.CODEC,
                        net.sprocketgames.worldawakened.data.definition.AscensionOfferDefinition::id);
                var rewards = decodeDefinitions(root, "ascension_rewards",
                        net.sprocketgames.worldawakened.data.definition.AscensionRewardDefinition.CODEC,
                        net.sprocketgames.worldawakened.data.definition.AscensionRewardDefinition::id);
                var mutators = decodeDefinitions(root, "mob_mutators",
                        net.sprocketgames.worldawakened.data.definition.MobMutatorDefinition.CODEC,
                        net.sprocketgames.worldawakened.data.definition.MobMutatorDefinition::id);
                var lootProfiles = decodeDefinitions(root, "loot_profiles",
                        net.sprocketgames.worldawakened.data.definition.LootProfileDefinition.CODEC,
                        net.sprocketgames.worldawakened.data.definition.LootProfileDefinition::id);
                var existingAuthoring = WorldAwakenedProfileOverrideService.state();
                var configuredEffects = root.has("configured_effects")
                        ? decodeDefinitions(root, "configured_effects", ConfiguredEffectDefinition.CODEC, ConfiguredEffectDefinition::id)
                        : existingAuthoring.configuredEffects();
                var effectGenerationPools = root.has("effect_generation_pools")
                        ? decodeDefinitions(root, "effect_generation_pools", EffectGenerationPoolDefinition.CODEC, EffectGenerationPoolDefinition::id)
                        : existingAuthoring.effectGenerationPools();
                var rarities = root.has("rarities")
                        ? decodeDefinitions(root, "rarities", RarityDefinition.CODEC, RarityDefinition::id)
                        : existingAuthoring.rarities();
                WorldAwakenedDatapackSnapshot source = WorldAwakenedMod.DATAPACK_SERVICE.sourceSnapshot();
                var entries = root.has("journal_entries")
                        ? decodeDefinitions(root, "journal_entries", JournalDefinition.CODEC, JournalDefinition::id)
                        : existingAuthoring.journalEntries();
                var narratives = root.has("narratives")
                        ? decodeDefinitions(root, "narratives", NarrativeDefinition.CODEC, NarrativeDefinition::id)
                        : existingAuthoring.narratives();
                var result = WorldAwakenedProfileOverrideService.applyAuthoring(player.level(),
                        payload.baseRevision(), stages, triggers, pools, phaseMutationConfigurations, rewards, offers, mutators,
                        lootProfiles, configuredEffects, effectGenerationPools, rarities, narratives, entries, source);
                if (result.accepted()) {
                    WorldAwakenedMod.DATAPACK_SERVICE.publish(source, "native_profile_authoring_apply");
                    WorldAwakenedMod.ASCENSION_SERVICE.reconcileAllOnlinePlayers(player.level().getServer(), "native_profile_authoring_apply");
                    sendConfigSnapshot(player, "applied", result.message());
                } else sendConfigSnapshot(player, "validation_failed", result.message());
            } catch (RuntimeException exception) {
                sendConfigSnapshot(player, "validation_failed", "The submitted profile changes are malformed: "
                        + exception.getMessage());
            }
        });
    }

    private static void handleProfileOperation(WorldAwakenedProfileOperationPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (!WorldAwakenedConfigService.isAuthorized(player)) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "World Awakened profile update rejected: operator permission required."));
                return;
            }
            var config = WorldAwakenedConfigService.snapshot();
            var authored = WorldAwakenedProfileOverrideService.state();
            if (payload.settingsRevision() != config.revision() || payload.profileRevision() != authored.revision()) {
                sendConfigSnapshot(player, "stale_revision", "The profile changed on the server. Review it and try again."); return;
            }
            boolean resetDefaults = "reset_defaults".equals(payload.operation());
            boolean bundled = "standard".equals(payload.operation()) || resetDefaults;
            if (!bundled && !"start_empty".equals(payload.operation()) && !"copy_standard".equals(payload.operation())) {
                sendConfigSnapshot(player, "validation_failed", "Unknown profile operation."); return;
            }
            WorldAwakenedEditorSettings old = config.settings();
            WorldAwakenedEditorSettings next = profileOperationSettings(payload.operation(), old);
            WorldAwakenedDatapackSnapshot copiedSource = null;
            if ("copy_standard".equals(payload.operation()) || "start_empty".equals(payload.operation())) copiedSource = WorldAwakenedConfigService.withPreviewSettings(
                    new WorldAwakenedEditorSettings(true, old.difficultyIntensity(), old.mutationsEnabled(), old.mutationFrequencyMultiplier(),
                            old.allowMultipleMutations(), old.maximumMutationsPerMob(), old.pressureEventsEnabled(),
                            old.eventFrequencyMultiplier(), old.ascensionEnabled(), old.progressionMode(), old.maximumGeneratedNameDescriptors(),
                            old.maximumGeneratedAscensionNameDescriptors(), old.ascensionTheme(), old.journalTitle()),
                    () -> WorldAwakenedMod.DATAPACK_SERVICE.compile(player.level().getServer()));
            WorldAwakenedDatapackSnapshot nextSource = WorldAwakenedConfigService.withPreviewSettings(next,
                    () -> WorldAwakenedMod.DATAPACK_SERVICE.compile(player.level().getServer()));
            var configResult = WorldAwakenedConfigService.apply(player.level(), payload.settingsRevision(), next,
                    player.getGameProfile().name());
            if (!configResult.accepted()) { sendConfigSnapshot(player, "validation_failed", configResult.message()); return; }
            WorldAwakenedProfileOverrideService.ApplyResult profileResult;
            if ("copy_standard".equals(payload.operation())) profileResult = WorldAwakenedProfileOverrideService.copyProfile(
                    player.level(), payload.profileRevision(), bundledDefaults(copiedSource.data()));
            else if ("start_empty".equals(payload.operation())) profileResult = WorldAwakenedProfileOverrideService.startEmptyProfile(
                    player.level(), payload.profileRevision(), bundledDefaults(copiedSource.data()).mobMutators());
            else profileResult = WorldAwakenedProfileOverrideService.replaceProfile(player.level(), payload.profileRevision(),
                    bundled ? "standard" : "empty", java.util.Map.of(), java.util.Map.of(), java.util.Map.of());
            if (!profileResult.accepted()) { sendConfigSnapshot(player, "stale_revision", profileResult.message()); return; }
            WorldAwakenedMod.DATAPACK_SERVICE.publish(nextSource, "native_profile_operation");
            WorldAwakenedMod.ASCENSION_SERVICE.reconcileAllOnlinePlayers(player.level().getServer(), "native_profile_operation");
            sendConfigSnapshot(player, "applied", resetDefaults
                    ? "All WorldAwakened editor settings were restored to built-in defaults."
                    : profileResult.message());
        });
    }

    static WorldAwakenedEditorSettings profileOperationSettings(String operation, WorldAwakenedEditorSettings current) {
        if ("reset_defaults".equals(operation)) return WorldAwakenedEditorSettings.builtInDefaults();
        boolean bundled = "standard".equals(operation);
        return new WorldAwakenedEditorSettings(bundled, current.difficultyIntensity(),
                current.mutationsEnabled(), current.mutationFrequencyMultiplier(), current.allowMultipleMutations(),
                current.maximumMutationsPerMob(), current.pressureEventsEnabled(), current.eventFrequencyMultiplier(),
                current.ascensionEnabled(), current.progressionMode(), current.maximumGeneratedNameDescriptors(),
                current.maximumGeneratedAscensionNameDescriptors(), current.ascensionTheme(), current.journalTitle());
    }

    private static net.sprocketgames.worldawakened.data.load.WorldAwakenedCompiledData bundledDefaults(
            net.sprocketgames.worldawakened.data.load.WorldAwakenedCompiledData data) {
        var bossFlags = defaults(data.entityBossFlags());
        return new net.sprocketgames.worldawakened.data.load.WorldAwakenedCompiledData(defaults(data.stages()),
                defaults(data.triggerRules()), defaults(data.rules()), defaults(data.ascensionRewards()),
                defaults(data.ascensionOffers()), defaults(data.mobMutators()), defaults(data.mutationPools()),
                defaults(data.lootProfiles()), defaults(data.invasionProfiles()), defaults(data.integrationProfiles()), bossFlags,
                net.sprocketgames.worldawakened.spawning.selector.WorldAwakenedDataDrivenBossClassifier.fromMaps(java.util.List.copyOf(bossFlags.values())));
    }

    private static <T> java.util.Map<Identifier, T> defaults(java.util.Map<Identifier, T> values) {
        java.util.LinkedHashMap<Identifier, T> result = new java.util.LinkedHashMap<>();
        values.forEach((id, value) -> { if (id.getNamespace().equals("worldawakened") && id.getPath().startsWith("defaults/")) result.put(id, value); });
        return java.util.Map.copyOf(result);
    }

    private static <T> java.util.Map<Identifier, T> decodeDefinitions(JsonObject root, String key,
            com.mojang.serialization.Codec<T> codec, java.util.function.Function<T, Identifier> idGetter) {
        java.util.LinkedHashMap<Identifier, T> values = new java.util.LinkedHashMap<>();
        JsonArray array = root.has(key) ? root.getAsJsonArray(key) : new JsonArray();
        for (var json : array) {
            T value = codec.parse(JsonOps.INSTANCE, json).getOrThrow(message -> new IllegalArgumentException(message));
            if (values.put(idGetter.apply(value), value) != null) throw new IllegalArgumentException("Duplicate " + key + " ID.");
        }
        return java.util.Map.copyOf(values);
    }

    private static void handleSelectAscensionReward(WorldAwakenedSelectAscensionRewardPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;

            Identifier rewardId = Identifier.tryParse(payload.rewardId());
            WorldAwakenedAscensionService.ChooseResult result = rewardId == null || payload.requestId().isBlank()
                    ? new WorldAwakenedAscensionService.ChooseResult(
                            WorldAwakenedAscensionService.ChooseStatus.REJECTED, "invalid_request")
                    : WorldAwakenedMod.ASCENSION_SERVICE.chooseFromScreen(
                            player, payload.offerInstanceId(), rewardId, payload.revision());
            PacketDistributor.sendToPlayer(player, WorldAwakenedAscensionResultPayload.reply(payload, result));
            if (result.status() != WorldAwakenedAscensionService.ChooseStatus.ACCEPTED) {
                WorldAwakenedLog.debug(
                        LOGGER,
                        WorldAwakenedLogCategory.PIPELINE,
                        "Rejected ascension selection packet from {} reason={}",
                        player.getGameProfile().name(),
                        result.detail());
            }
        });
    }

    private static void sendConfigSnapshot(ServerPlayer player, String status, String message) {
        if (!WorldAwakenedConfigService.isAuthorized(player)) return;
        WorldAwakenedConfigService.ConfigSnapshot snapshot = WorldAwakenedConfigService.snapshot();
        WorldAwakenedEditorSettings settings = snapshot.settings();
        JsonObject root = new JsonObject();
        root.addProperty("status", status);
        root.addProperty("diagnostic_code", configDiagnosticCode(status));
        root.addProperty("message", message);
        root.addProperty("editable", WorldAwakenedConfigService.isAuthorized(player));
        root.addProperty("revision", snapshot.revision());
        WorldAwakenedDatapackSnapshot datapack = WorldAwakenedMod.DATAPACK_SERVICE.currentSnapshot();
        WorldAwakenedProfileOverrideService.State overrides = WorldAwakenedProfileOverrideService.state();
        String profileName = switch (overrides.profileKind()) {
            case "empty" -> "Custom (Started Empty)";
            case "standard_copy" -> "Custom (Standard Copy)";
            default -> !settings.defaultGameplayEnabled() ? "Custom datapacks only"
                    : overrides.isEmpty() ? "Standard" : "Standard with World Changes";
        };
        root.addProperty("active_profile", profileName);
        root.addProperty("profile_kind", overrides.profileKind());
        root.addProperty("profile_revision", overrides.revision());
        root.addProperty("profile_summary", datapack.data().stages().size() + " stages • "
                + datapack.data().mutationPools().size() + " pools • " + datapack.data().mobMutators().size()
                + " mutators • " + datapack.data().ascensionRewards().size() + " Ascension rewards • "
                + datapack.data().invasionProfiles().size() + " pressure events");

        WorldAwakenedProgressionMode mode = settings.progressionMode();
        int unlocked = WorldAwakenedMod.STAGE_SERVICE.getUnlockedStages(player.level(), player).size();
        int total = WorldAwakenedMod.STAGE_SERVICE.stageRegistry().orderedStages().size();
        root.addProperty("progression_mode", mode.serializedName());
        root.addProperty("progression_summary", unlocked + " of " + total + " stages unlocked");
        root.addProperty("progression_editable", true);
        root.addProperty(
                "progression_note",
                mode == WorldAwakenedProgressionMode.PER_PLAYER
                        ? "Each player progresses independently. FTB Teams members share phases automatically when FTB Teams is installed."
                        : "Every player shares one server progression state. Changing mode is blocked after phase progress exists.");
        root.add("settings", settings.toJson());
        root.addProperty(
                "difficulty_intensity_available",
                WorldAwakenedCommonConfig.DIFFICULTY_GLOBAL_ENABLED.get());
        root.addProperty(
                "pressure_events_available",
                WorldAwakenedCommonConfig.MAX_CONCURRENT_INVASIONS.get() > 0);

        JsonObject bounds = new JsonObject();
        bounds.addProperty("difficulty_min", WorldAwakenedCommonConfig.DIFFICULTY_GLOBAL_MIN_VALUE.get());
        bounds.addProperty("difficulty_max", WorldAwakenedCommonConfig.DIFFICULTY_GLOBAL_MAX_VALUE.get());
        bounds.addProperty("mutation_frequency_min", WorldAwakenedEditorSettings.MIN_MUTATION_FREQUENCY);
        bounds.addProperty("mutation_frequency_max", WorldAwakenedEditorSettings.MAX_MUTATION_FREQUENCY);
        bounds.addProperty("maximum_mutations_min", WorldAwakenedEditorSettings.MIN_MUTATIONS_PER_MOB);
        bounds.addProperty("maximum_mutations_max", WorldAwakenedEditorSettings.MAX_MUTATIONS_PER_MOB);
        bounds.addProperty("event_frequency_min", WorldAwakenedEditorSettings.MIN_EVENT_FREQUENCY);
        bounds.addProperty("event_frequency_max", WorldAwakenedEditorSettings.MAX_EVENT_FREQUENCY);
        root.add("bounds", bounds);

        JsonArray pools = new JsonArray();
        Map<net.minecraft.resources.Identifier, MutationPoolDefinition> sourcePools =
                WorldAwakenedMod.DATAPACK_SERVICE.sourceSnapshot().data().mutationPools();
        datapack.data().mutationPools().values().stream()
                .sorted(java.util.Comparator.comparing(pool -> pool.id().toString()))
                .forEach(pool -> MutationPoolDefinition.CODEC.encodeStart(JsonOps.INSTANCE, pool).result().ifPresent(json -> {
                    JsonObject node = new JsonObject();
                    boolean overridden = overrides.mutationPools().containsKey(pool.id());
                    MutationPoolDefinition authoringDefinition = authoringPoolDefinition(pool,
                            overrides.mutationPools(), sourcePools);
                    node.add("definition", MutationPoolDefinition.CODEC.encodeStart(JsonOps.INSTANCE,
                            authoringDefinition).result().orElse(json));
                    node.addProperty("overridden", overridden);
                    node.addProperty("origin", poolOrigin(player, pool.id(), overridden));
                    pools.add(node);
                }));
        root.add("mutation_pools", pools);

        JsonArray stages = new JsonArray();
        datapack.data().stages().values().stream()
                .sorted(java.util.Comparator.comparingInt(StageDefinition::sortIndex).thenComparing(stage -> stage.id().toString()))
                .forEach(stage -> StageDefinition.CODEC.encodeStart(JsonOps.INSTANCE, stage).result().ifPresent(json -> {
                    JsonObject node = new JsonObject();
                    node.add("definition", json);
                    node.addProperty("world_authored", overrides.stages().containsKey(stage.id()));
                    node.addProperty("source_backed", WorldAwakenedMod.DATAPACK_SERVICE.sourceSnapshot().data().stages().containsKey(stage.id()));
                    node.addProperty("unlocked", WorldAwakenedMod.STAGE_SERVICE.getUnlockedStages(player.level(), player).contains(stage.id()));
                    JsonArray uses = new JsonArray(); stageUses(datapack, overrides, stage.id()).forEach(uses::add); node.add("used_by", uses);
                    stages.add(node);
                }));
        root.add("stages", stages);
        root.add("world_authored_stages", encodeDefinitions(overrides.stages().values(), StageDefinition.CODEC));
        root.add("world_authored_triggers", encodeDefinitions(overrides.triggerRules().values(), TriggerRuleDefinition.CODEC));
        root.add("trigger_rules", encodeDefinitions(datapack.data().triggerRules().values(), TriggerRuleDefinition.CODEC));
        root.add("world_authored_pools", encodeDefinitions(overrides.mutationPools().values(), MutationPoolDefinition.CODEC));
        root.add("phase_mutation_configurations", encodeDefinitions(overrides.phaseMutationConfigurations().values(),
                net.sprocketgames.worldawakened.config.WorldAwakenedPhaseMutationConfigurationDefinition.CODEC));
        root.add("ascension_offers", encodeDefinitions(datapack.data().ascensionOffers().values(),
                net.sprocketgames.worldawakened.data.definition.AscensionOfferDefinition.CODEC));
        root.add("world_authored_ascension_offers", encodeDefinitions(overrides.ascensionOffers().values(),
                net.sprocketgames.worldawakened.data.definition.AscensionOfferDefinition.CODEC));
        root.add("ascension_rewards", encodeDefinitions(datapack.data().ascensionRewards().values(),
                net.sprocketgames.worldawakened.data.definition.AscensionRewardDefinition.CODEC));
        root.add("world_authored_ascension_rewards", encodeDefinitions(overrides.ascensionRewards().values(),
                net.sprocketgames.worldawakened.data.definition.AscensionRewardDefinition.CODEC));
        root.add("world_authored_mutators", encodeDefinitions(overrides.mobMutators().values(),
                MobMutatorDefinition.CODEC));
        root.add("loot_profiles", encodeDefinitions(datapack.data().lootProfiles().values(),
                net.sprocketgames.worldawakened.data.definition.LootProfileDefinition.CODEC));
        root.add("world_authored_loot_profiles", encodeDefinitions(overrides.lootProfiles().values(),
                net.sprocketgames.worldawakened.data.definition.LootProfileDefinition.CODEC));
        root.add("configured_effects", encodeDefinitions(datapack.data().configuredEffects().values(), ConfiguredEffectDefinition.CODEC));
        root.add("world_authored_configured_effects", encodeDefinitions(overrides.configuredEffects().values(), ConfiguredEffectDefinition.CODEC));
        root.add("effect_generation_pools", encodeDefinitions(datapack.data().effectGenerationPools().values(), EffectGenerationPoolDefinition.CODEC));
        root.add("world_authored_effect_generation_pools", encodeDefinitions(overrides.effectGenerationPools().values(), EffectGenerationPoolDefinition.CODEC));
        root.add("journal_entries",encodeDefinitions(datapack.data().journalEntries().values(),JournalDefinition.CODEC));
        root.add("world_authored_journal_entries",encodeDefinitions(overrides.journalEntries().values(),JournalDefinition.CODEC));
        root.add("narratives", encodeDefinitions(datapack.data().narratives().values(), NarrativeDefinition.CODEC));
        root.add("world_authored_narratives", encodeDefinitions(overrides.narratives().values(), NarrativeDefinition.CODEC));
        root.add("rarities", encodeDefinitions(datapack.data().rarities().values(), RarityDefinition.CODEC));
        root.add("world_authored_rarities", encodeDefinitions(overrides.rarities().values(), RarityDefinition.CODEC));

        JsonArray mutators = new JsonArray();
        datapack.data().mobMutators().values().stream()
                .sorted(java.util.Comparator.comparing(mutator -> mutator.id().toString()))
                .forEach(mutator -> {
                    JsonObject node = mutatorSummary(mutator);
                    MobMutatorDefinition.CODEC.encodeStart(JsonOps.INSTANCE, mutator).result()
                            .ifPresent(json -> node.add("definition", json));
                    node.addProperty("world_authored", overrides.mobMutators().containsKey(mutator.id()));
                    mutators.add(node);
                });
        root.add("mutators", mutators);

        JsonArray entities = new JsonArray();
        BuiltInRegistries.ENTITY_TYPE.entrySet().stream()
                .sorted(java.util.Comparator.comparing(entry -> entry.getKey().identifier().toString()))
                .forEach(entry -> {
                    if (!WorldAwakenedProfileOverrideService.livingEntityIds().contains(entry.getKey().identifier())) return;
                    JsonObject node = new JsonObject();
                    node.addProperty("id", entry.getKey().identifier().toString());
                    node.addProperty("name", entry.getValue().getDescription().getString());
                    node.addProperty("namespace", entry.getKey().identifier().getNamespace());
                    entities.add(node);
                });
        root.add("living_entities", entities);
        JsonArray items = new JsonArray();
        BuiltInRegistries.ITEM.entrySet().stream()
                .sorted(java.util.Comparator.comparing(entry -> entry.getKey().identifier().toString()))
                .forEach(entry -> {
                    JsonObject node = new JsonObject();
                    node.addProperty("id", entry.getKey().identifier().toString());
                    node.addProperty("name", entry.getValue().getDefaultInstance().getHoverName().getString());
                    node.addProperty("namespace", entry.getKey().identifier().getNamespace());
                    items.add(node);
                });
        root.add("items", items);
        JsonArray lootTables = new JsonArray();
        player.level().getServer().reloadableRegistries().lookup().lookupOrThrow(Registries.LOOT_TABLE)
                .listElementIds().map(key -> key.identifier())
                .filter(id -> id.getPath().startsWith("chests/"))
                .sorted(java.util.Comparator.comparing(Identifier::toString))
                .forEach(id -> lootTables.add(id.toString()));
        root.add("chest_loot_tables", lootTables);
        JsonArray dimensions = new JsonArray();
        player.level().getServer().levelKeys().stream().map(key -> key.identifier().toString()).sorted().forEach(dimensions::add);
        root.add("dimensions", dimensions);
        JsonArray advancements = new JsonArray();
        player.level().getServer().getAdvancements().getAllAdvancements().stream()
                .sorted(java.util.Comparator.comparing(holder -> holder.id().toString()))
                .forEach(holder -> {
                    JsonObject node = new JsonObject();
                    String id = holder.id().toString();
                    node.addProperty("id", id);
                    node.addProperty("name", holder.value().display()
                            .map(display -> display.getTitle().getString())
                            .orElseGet(() -> readableDefinitionId(holder.id())));
                    node.addProperty("namespace", holder.id().getNamespace());
                    node.addProperty("technical", holder.value().display().isEmpty()
                            || holder.id().getPath().startsWith("recipes/"));
                    advancements.add(node);
                });
        root.add("advancements", advancements);
        PacketDistributor.sendToPlayer(player, new WorldAwakenedOpenConfigPayload(root.toString()));
    }

    static MutationPoolDefinition authoringPoolDefinition(MutationPoolDefinition runtime,
            Map<net.minecraft.resources.Identifier, MutationPoolDefinition> authored,
            Map<net.minecraft.resources.Identifier, MutationPoolDefinition> source) {
        MutationPoolDefinition worldDefinition = authored.get(runtime.id());
        if (worldDefinition != null) return worldDefinition;
        return source.getOrDefault(runtime.id(), runtime);
    }

    private static <T> JsonArray encodeDefinitions(java.util.Collection<T> values,
            com.mojang.serialization.Codec<T> codec) {
        JsonArray array = new JsonArray();
        values.forEach(value -> codec.encodeStart(JsonOps.INSTANCE, value).result().ifPresent(array::add));
        return array;
    }

    private static java.util.List<String> stageUses(WorldAwakenedDatapackSnapshot snapshot,
            WorldAwakenedProfileOverrideService.State authored, Identifier stageId) {
        java.util.LinkedHashSet<String> uses = new java.util.LinkedHashSet<>();
        String needle = "\"" + stageId + "\"";
        snapshot.data().mutationPools().forEach((id, value) -> addUse(uses, "Mutation pool", id,
                MutationPoolDefinition.CODEC, value, needle));
        snapshot.data().triggerRules().forEach((id, value) -> addUse(uses, "Unlock trigger", id,
                TriggerRuleDefinition.CODEC, value, needle));
        snapshot.data().rules().forEach((id, value) -> addUse(uses, "Rule", id,
                net.sprocketgames.worldawakened.data.definition.RuleDefinition.CODEC, value, needle));
        snapshot.data().ascensionRewards().forEach((id, value) -> addUse(uses, "Ascension reward", id,
                net.sprocketgames.worldawakened.data.definition.AscensionRewardDefinition.CODEC, value, needle));
        snapshot.data().ascensionOffers().forEach((id, value) -> addUse(uses, "Ascension offer", id,
                net.sprocketgames.worldawakened.data.definition.AscensionOfferDefinition.CODEC, value, needle));
        snapshot.data().lootProfiles().forEach((id, value) -> addUse(uses, "Loot profile", id,
                net.sprocketgames.worldawakened.data.definition.LootProfileDefinition.CODEC, value, needle));
        snapshot.data().invasionProfiles().forEach((id, value) -> addUse(uses, "World event", id,
                net.sprocketgames.worldawakened.data.definition.InvasionProfileDefinition.CODEC, value, needle));
        return java.util.List.copyOf(uses);
    }

    private static <T> void addUse(java.util.Set<String> uses, String kind, Identifier id,
            com.mojang.serialization.Codec<T> codec, T value, String needle) {
        if (codec.encodeStart(JsonOps.INSTANCE, value).result().map(json -> json.toString().contains(needle)).orElse(false))
            uses.add(kind + ": " + id);
    }

    private static JsonObject mutatorSummary(MobMutatorDefinition mutator) {
        JsonObject node = new JsonObject();
        node.addProperty("id", mutator.id().toString());
        node.addProperty("name", readableJsonText(mutator.displayName(), mutator.id()));
        node.addProperty("rarity", mutator.rarity().orElse("common"));
        node.addProperty("stacking_group", mutator.stackingGroup().orElse("none"));
        node.addProperty("max_stack_count", mutator.maxStackCount());
        JsonArray exclusive = new JsonArray();
        mutator.exclusiveWith().forEach(id -> exclusive.add(id.toString()));
        node.add("exclusive_with", exclusive);
        JsonArray components = new JsonArray();
        mutator.components().forEach(component -> components.add(component.type().toString()));
        node.add("components", components);
        return node;
    }

    private static String poolOrigin(ServerPlayer player, Identifier id, boolean overridden) {
        if (overridden) return WorldAwakenedMod.DATAPACK_SERVICE.sourceSnapshot().data().mutationPools().containsKey(id)
                ? "World override" : "World authored";
        Identifier resourceId = Identifier.fromNamespaceAndPath(
                id.getNamespace(), "mutation_pools/" + id.getPath() + ".json");
        var stack = player.level().getServer().getResourceManager().getResourceStack(resourceId);
        if (!stack.isEmpty()) {
            String pack = stack.getLast().sourcePackId();
            boolean bundled = id.getNamespace().equals("worldawakened") && id.getPath().startsWith("defaults/")
                    && pack.toLowerCase(java.util.Locale.ROOT).contains("worldawakened");
            return bundled ? "Bundled Standard" : "Datapack: " + pack;
        }
        return id.getNamespace().equals("worldawakened") && id.getPath().startsWith("defaults/")
                ? "Bundled Standard" : "External datapack";
    }

    private static String readableJsonText(com.google.gson.JsonElement value, Identifier fallback) {
        if (value != null && value.isJsonPrimitive()) return value.getAsString();
        if (value != null && value.isJsonObject()) {
            JsonObject object = value.getAsJsonObject();
            if (object.has("text")) return object.get("text").getAsString();
            // Server-side translation lookup returns the key itself. The client editor needs a
            // readable fallback even when a language entry is available only on the client.
            if (object.has("translate")) return readableDefinitionId(fallback);
        }
        return readableDefinitionId(fallback);
    }

    private static String readableDefinitionId(Identifier fallback) {
        String path = fallback.getPath();
        int slash = path.lastIndexOf('/');
        if (slash >= 0) path = path.substring(slash + 1);
        StringBuilder result = new StringBuilder();
        for (String word : path.split("_")) {
            if (!result.isEmpty()) result.append(' ');
            result.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return result.toString();
    }

    private static String configDiagnosticCode(String status) {
        return switch (status) {
            case "stale_revision" -> WorldAwakenedDiagnosticCodes.NATIVE_CONFIG_REVISION_STALE;
            case "validation_failed" -> WorldAwakenedDiagnosticCodes.NATIVE_CONFIG_VALIDATION_FAILED;
            case "apply_failed" -> WorldAwakenedDiagnosticCodes.NATIVE_CONFIG_APPLY_FAILED;
            default -> "";
        };
    }

    private static WorldAwakenedGlowStylePayload toGlowStylePayload(Mob mob) {
        return WorldAwakenedGlowStyleState.read(mob.getPersistentData())
                .map(style -> new WorldAwakenedGlowStylePayload(
                        mob.getId(),
                        true,
                        style.colorRgb(),
                        style.brightness(),
                        style.seeThroughWalls(),
                        style.pulse(),
                        style.pulseSpeed(),
                        style.pulseStrength()))
                .orElseGet(() -> new WorldAwakenedGlowStylePayload(
                        mob.getId(),
                        false,
                        0,
                        0.0F,
                        false,
                        false,
                        0.0F,
                        0.0F));
    }
}
