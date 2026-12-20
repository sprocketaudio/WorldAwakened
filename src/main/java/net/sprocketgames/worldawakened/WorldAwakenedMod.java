package net.sprocketgames.worldawakened;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionEventHandlers;
import net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionService;
import net.sprocketgames.worldawakened.carrier.WorldAwakenedOwnedCarrierAttachments;
import net.sprocketgames.worldawakened.carrier.WorldAwakenedOwnedCarrierEventHandlers;
import net.sprocketgames.worldawakened.command.WorldAwakenedCommands;
import net.sprocketgames.worldawakened.compat.WorldAwakenedCompatibilityEventHandlers;
import net.sprocketgames.worldawakened.compat.WorldAwakenedCompatibilityService;
import net.sprocketgames.worldawakened.config.WorldAwakenedClientConfig;
import net.sprocketgames.worldawakened.config.WorldAwakenedCommonConfig;
import net.sprocketgames.worldawakened.config.WorldAwakenedConfigService;
import net.sprocketgames.worldawakened.config.WorldAwakenedProfileOverrideService;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDataReloadListener;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackService;
import net.sprocketgames.worldawakened.difficulty.WorldAwakenedEffectiveDifficultyScalarService;
import net.sprocketgames.worldawakened.debug.WorldAwakenedLog;
import net.sprocketgames.worldawakened.debug.WorldAwakenedLogCategory;
import net.sprocketgames.worldawakened.invasion.WorldAwakenedInvasionEventHandlers;
import net.sprocketgames.worldawakened.invasion.WorldAwakenedInvasionService;
import net.sprocketgames.worldawakened.loot.WorldAwakenedLootEventHandlers;
import net.sprocketgames.worldawakened.loot.WorldAwakenedLootService;
import net.sprocketgames.worldawakened.loot.WorldAwakenedLootModifiers;
import net.sprocketgames.worldawakened.mutator.WorldAwakenedMutatorEventHandlers;
import net.sprocketgames.worldawakened.mutator.WorldAwakenedMutatorService;
import net.sprocketgames.worldawakened.network.WorldAwakenedNetwork;
import net.sprocketgames.worldawakened.progression.WorldAwakenedStageService;
import net.sprocketgames.worldawakened.progression.trigger.WorldAwakenedTriggerEventHandlers;
import net.sprocketgames.worldawakened.progression.trigger.WorldAwakenedTriggerService;
import net.sprocketgames.worldawakened.rules.WorldAwakenedRuleService;

@Mod(WorldAwakenedConstants.MOD_ID)
public final class WorldAwakenedMod {
    public static final Logger LOGGER = LogUtils.getLogger();
    public static final WorldAwakenedDatapackService DATAPACK_SERVICE = new WorldAwakenedDatapackService();
    public static final WorldAwakenedStageService STAGE_SERVICE = new WorldAwakenedStageService(DATAPACK_SERVICE);
    public static final WorldAwakenedInvasionService INVASION_SERVICE = new WorldAwakenedInvasionService(DATAPACK_SERVICE, STAGE_SERVICE);
    public static final WorldAwakenedCompatibilityService COMPAT_SERVICE = new WorldAwakenedCompatibilityService(DATAPACK_SERVICE);
    public static final WorldAwakenedAscensionService ASCENSION_SERVICE =
            new WorldAwakenedAscensionService(DATAPACK_SERVICE, STAGE_SERVICE, COMPAT_SERVICE);
    public static final WorldAwakenedRuleService RULE_SERVICE =
            new WorldAwakenedRuleService(DATAPACK_SERVICE, STAGE_SERVICE, ASCENSION_SERVICE, INVASION_SERVICE, COMPAT_SERVICE);
    public static final WorldAwakenedTriggerService TRIGGER_SERVICE = new WorldAwakenedTriggerService(DATAPACK_SERVICE, STAGE_SERVICE, RULE_SERVICE, ASCENSION_SERVICE);
    public static final WorldAwakenedEffectiveDifficultyScalarService EFFECTIVE_DIFFICULTY_SCALAR_SERVICE =
            new WorldAwakenedEffectiveDifficultyScalarService();
    public static final WorldAwakenedMutatorService MUTATOR_SERVICE =
            new WorldAwakenedMutatorService(
                    DATAPACK_SERVICE,
                    STAGE_SERVICE,
                    EFFECTIVE_DIFFICULTY_SCALAR_SERVICE,
                    INVASION_SERVICE,
                    COMPAT_SERVICE);
    public static final WorldAwakenedLootService LOOT_SERVICE =
            new WorldAwakenedLootService(DATAPACK_SERVICE, STAGE_SERVICE, INVASION_SERVICE, COMPAT_SERVICE);

    public WorldAwakenedMod(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.COMMON, WorldAwakenedCommonConfig.SPEC);
        modContainer.registerConfig(ModConfig.Type.CLIENT, WorldAwakenedClientConfig.SPEC);
        net.sprocketgames.worldawakened.mutator.MobParticles.register();
        net.sprocketgames.worldawakened.mutator.MobCombatTraits.register();
        net.sprocketgames.worldawakened.mutator.MobAbilities.register();
        WorldAwakenedOwnedCarrierAttachments.ATTACHMENT_TYPES.register(modEventBus);
        WorldAwakenedLootModifiers.SERIALIZERS.register(modEventBus);

        WorldAwakenedTriggerEventHandlers triggerHandlers = new WorldAwakenedTriggerEventHandlers(TRIGGER_SERVICE);
        WorldAwakenedAscensionEventHandlers ascensionHandlers = new WorldAwakenedAscensionEventHandlers(ASCENSION_SERVICE);
        WorldAwakenedOwnedCarrierEventHandlers carrierHandlers = new WorldAwakenedOwnedCarrierEventHandlers();
        WorldAwakenedMutatorEventHandlers mutatorHandlers = new WorldAwakenedMutatorEventHandlers(MUTATOR_SERVICE);
        WorldAwakenedLootEventHandlers lootHandlers = new WorldAwakenedLootEventHandlers(LOOT_SERVICE);
        WorldAwakenedInvasionEventHandlers invasionHandlers = new WorldAwakenedInvasionEventHandlers(INVASION_SERVICE);
        WorldAwakenedCompatibilityEventHandlers compatibilityHandlers =
                new WorldAwakenedCompatibilityEventHandlers(COMPAT_SERVICE, STAGE_SERVICE);
        DATAPACK_SERVICE.onPublish(net.sprocketgames.worldawakened.narrative.Narratives::compile);
        NeoForge.EVENT_BUS.addListener(net.sprocketgames.worldawakened.narrative.Narratives::stageUnlocked);
        DATAPACK_SERVICE.onPublish(net.sprocketgames.worldawakened.progression.FieldNotes::compile);
        DATAPACK_SERVICE.onPublish(TRIGGER_SERVICE::compileTriggers);
        DATAPACK_SERVICE.onPublish(RULE_SERVICE::ruleBucketSizes);
        DATAPACK_SERVICE.onPublish(ASCENSION_SERVICE::compileOffers);
        DATAPACK_SERVICE.onPublish(MUTATOR_SERVICE::debugSummary);
        DATAPACK_SERVICE.onPublish(LOOT_SERVICE::loadedLootProfileIds);
        DATAPACK_SERVICE.onPublish(INVASION_SERVICE::loadedProfileIds);
        modEventBus.addListener(WorldAwakenedNetwork::registerPayloadHandlers);
        NeoForge.EVENT_BUS.addListener(this::onAddReloadListener);
        NeoForge.EVENT_BUS.addListener(this::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(this::onServerStarted);
        NeoForge.EVENT_BUS.addListener(this::onDatapackSync);
        NeoForge.EVENT_BUS.addListener(this::onServerStopping);
        NeoForge.EVENT_BUS.addListener(triggerHandlers::onPlayerChangedDimension);
        NeoForge.EVENT_BUS.addListener(triggerHandlers::onAdvancementCompleted);
        // Announce restored offers before any login triggers can grant and announce new ones.
        NeoForge.EVENT_BUS.addListener(ascensionHandlers::remindPendingOnLogin);
        NeoForge.EVENT_BUS.addListener(triggerHandlers::onPlayerLoggedIn);
        NeoForge.EVENT_BUS.addListener(triggerHandlers::onLivingDeath);
        NeoForge.EVENT_BUS.addListener(triggerHandlers::onItemCrafted);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, triggerHandlers::onBlockPlaced);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, triggerHandlers::onBlockBroken);
        NeoForge.EVENT_BUS.addListener(triggerHandlers::onLevelTickPost);
        NeoForge.EVENT_BUS.addListener(lootHandlers::onLivingDrops);
        NeoForge.EVENT_BUS.addListener(lootHandlers::onLivingExperienceDrop);
        NeoForge.EVENT_BUS.addListener(new net.sprocketgames.worldawakened.progression.PlayerDetection()::tick);
        var journey = new net.sprocketgames.worldawakened.progression.PlayerJourney();
        net.sprocketgames.worldawakened.progression.WorldAwakenedFtbTeamsIntegration.watchMembership(TRIGGER_SERVICE::onMembershipChanged);
        NeoForge.EVENT_BUS.addListener(journey::unlocked);
        NeoForge.EVENT_BUS.addListener(journey::tick);
        NeoForge.EVENT_BUS.addListener(journey::loggedIn);
        NeoForge.EVENT_BUS.addListener(journey::respawned);
        NeoForge.EVENT_BUS.addListener(journey::changedDimension);
        NeoForge.EVENT_BUS.addListener(ascensionHandlers::onStageUnlocked);
        NeoForge.EVENT_BUS.addListener(ascensionHandlers::onPlayerLoggedIn);
        NeoForge.EVENT_BUS.addListener(ascensionHandlers::onPlayerRespawn);
        NeoForge.EVENT_BUS.addListener(compatibilityHandlers::onPlayerLoggedIn);
        NeoForge.EVENT_BUS.addListener(compatibilityHandlers::onPlayerRespawn);
        NeoForge.EVENT_BUS.addListener(WorldAwakenedMutatorEventHandlers::penetration);
        NeoForge.EVENT_BUS.addListener(carrierHandlers::onLivingIncomingDamage); // Fire resistance
        net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionPassives.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(mutatorHandlers::onFinalizeSpawn);
        NeoForge.EVENT_BUS.addListener(mutatorHandlers::onEntityJoinLevel);
        NeoForge.EVENT_BUS.addListener(mutatorHandlers::onEntityLeaveLevel);
        NeoForge.EVENT_BUS.addListener(mutatorHandlers::onEntityTeleport);
        NeoForge.EVENT_BUS.addListener(mutatorHandlers::onEntityTickPost);
        NeoForge.EVENT_BUS.addListener(mutatorHandlers::onEffectApplicable);
        NeoForge.EVENT_BUS.addListener(mutatorHandlers::onLivingDamagePre);
        NeoForge.EVENT_BUS.addListener(mutatorHandlers::onLivingDamagePost);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, mutatorHandlers::onLivingDeath);
        NeoForge.EVENT_BUS.addListener(mutatorHandlers::onPlayerStartTracking);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, INVASION_SERVICE::cleanup);
        NeoForge.EVENT_BUS.addListener(invasionHandlers::onLevelTickPost); // Scheduler and active waves
        NeoForge.EVENT_BUS.addListener(compatibilityHandlers::onLevelTickPost);

        WorldAwakenedLog.info(LOGGER, WorldAwakenedLogCategory.CORE, "Initialized {}", WorldAwakenedConstants.MOD_NAME);
    }

    private void onAddReloadListener(AddServerReloadListenersEvent event) {
        event.addListener(WorldAwakenedConstants.id("definitions"), new WorldAwakenedDataReloadListener(DATAPACK_SERVICE));
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        WorldAwakenedCommands.register(
                event.getDispatcher(),
                DATAPACK_SERVICE,
                STAGE_SERVICE,
                TRIGGER_SERVICE,
                RULE_SERVICE,
                ASCENSION_SERVICE,
                MUTATOR_SERVICE,
                LOOT_SERVICE,
                INVASION_SERVICE,
                EFFECTIVE_DIFFICULTY_SCALAR_SERVICE,
                COMPAT_SERVICE);
    }

    private void onDatapackSync(net.neoforged.neoforge.event.OnDatapackSyncEvent event) {
        // Per-player joins have their own reconciliation. A server reload also replaces tag contents.
        if (event.getPlayer() == null) {
            ASCENSION_SERVICE.reconcileAllOnlinePlayers(event.getPlayerList().getServer(), "datapack_reload");
        }
    }

    private void onServerStarted(ServerStartedEvent event) {
        net.sprocketgames.worldawakened.progression.WorldAwakenedWorldProgressionSavedData
                .ascensionDrawId(event.getServer().overworld());
        net.sprocketgames.worldawakened.debug.RuntimeMetrics.reset();
        WorldAwakenedConfigService.BindResult bindResult = WorldAwakenedConfigService.bind(event.getServer());
        boolean profileOverridesPresent = WorldAwakenedProfileOverrideService.bind(event.getServer());
        if (bindResult.requiresDatapackReload() || profileOverridesPresent) {
            DATAPACK_SERVICE.reloadFromServer(event.getServer(), "native_config_startup");
        }
    }

    private void onServerStopping(ServerStoppingEvent event) {
        WorldAwakenedConfigService.unbind(event.getServer());
        WorldAwakenedProfileOverrideService.unbind();
    }
}

