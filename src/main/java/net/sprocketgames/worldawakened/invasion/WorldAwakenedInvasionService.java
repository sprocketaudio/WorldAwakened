
package net.sprocketgames.worldawakened.invasion;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalLong;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import org.slf4j.Logger;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import net.sprocketgames.worldawakened.util.LoadedMods;
import net.sprocketgames.worldawakened.debug.RuntimeMetrics;
import net.sprocketgames.worldawakened.config.WorldAwakenedCommonConfig;
import net.sprocketgames.worldawakened.config.WorldAwakenedConfigService;
import net.sprocketgames.worldawakened.config.WorldAwakenedFeatureGates;
import net.sprocketgames.worldawakened.data.definition.InvasionProfileDefinition;
import net.sprocketgames.worldawakened.data.definition.InvasionTriggerMode;
import net.sprocketgames.worldawakened.data.definition.MutationPoolDefinition;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackService;
import net.sprocketgames.worldawakened.data.load.WorldAwakenedDatapackSnapshot;
import net.sprocketgames.worldawakened.debug.WorldAwakenedDiagnosticCodes;
import net.sprocketgames.worldawakened.debug.WorldAwakenedLog;
import net.sprocketgames.worldawakened.debug.WorldAwakenedLogCategory;
import net.sprocketgames.worldawakened.progression.WorldAwakenedStageRegistry;
import net.sprocketgames.worldawakened.progression.WorldAwakenedStageService;
import net.sprocketgames.worldawakened.progression.WorldAwakenedWorldProgressionSavedData;

public final class WorldAwakenedInvasionService {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long SCHEDULER_INTERVAL_TICKS = 20L;

    private final WorldAwakenedDatapackService datapackService;
    private final WorldAwakenedStageService stageService;
    private final AtomicReference<CachedProfiles> cache =
            new AtomicReference<>(new CachedProfiles(0L, Map.of(), List.of(), List.of(), List.of()));
    private final AtomicLong traceCounter = new AtomicLong(0L);

    public WorldAwakenedInvasionService(
            WorldAwakenedDatapackService datapackService,
            WorldAwakenedStageService stageService) {
        this.datapackService = datapackService;
        this.stageService = stageService;
    }

    private final List<RunningEncounter> encounters = new ArrayList<>();
    private String lastEncounter = "No encounter has run yet";
    private int rotation;
    public boolean usesEncounterHud(ServerPlayer player) {
        return encounters.stream().anyMatch(e -> e.members.contains(player.getUUID()));
    }

    private record CandidateRun(CompiledProfile profile, EncounterPlan.Settings settings,
            List<ServerPlayer> players, String owner) {}

    private CandidateRun candidate(ServerPlayer anchor, CompiledProfile profile, boolean command, long now) {
        ServerLevel level = anchor.level();
        var data = WorldAwakenedWorldProgressionSavedData.get(level);
        if (!RunningEncounter.eligible(anchor) || data.invasionActive()
                || encounters.size() >= WorldAwakenedCommonConfig.MAX_CONCURRENT_INVASIONS.get()) return null;
        var unlocked = stageService.getUnlockedStages(level,anchor);
        var settings = profile.plan().resolve(unlocked);
        if (settings.trigger()!=null && !unlocked.contains(settings.trigger())) return null;
        String owner = switch(settings.audience()) {
            case "player" -> anchor.getUUID().toString();
            case "party" -> net.sprocketgames.worldawakened.progression.WorldAwakenedFtbTeamsIntegration
                    .teamId(anchor).orElse(anchor.getUUID().toString());
            default -> "server";
        };
        String key = profile.id()+"/"+owner;
        if (settings.once() && data.invasionCooldownTrackers().containsKey(key)
                || !command && data.invasionCooldownTrackers().getOrDefault(key,0L)>now) return null;
        var active = stageService.getActiveStages(level,anchor);
        var match = buildMatchContext(level,level.dimension().identifier(),anchor.blockPosition(),INACTIVE,now,active);
        var decision = evaluateProfileEligibility(profile,match,data,command,false);
        if (!decision.eligible()) {
            lastEncounter = String.join(", ",decision.rejectionReasons());
            return null;
        }
        var party = settings.audience().equals("party")
                ? net.sprocketgames.worldawakened.progression.WorldAwakenedFtbTeamsIntegration.members(anchor) : Set.of();
        var players = new ArrayList<ServerPlayer>();
        players.add(anchor);
        if (!settings.audience().equals("player")) for (var p : level.players()) {
            if (p == anchor || !RunningEncounter.eligible(p) || !anchor.blockPosition().closerThan(p.blockPosition(),settings.radius())) continue;
            if (settings.audience().equals("party") && !party.contains(p.getUUID())) continue;
            if (!matchesProgress(profile,stageService.getActiveStages(level,p))) continue;
            if (settings.trigger()!=null && !stageService.getUnlockedStages(level,p).contains(settings.trigger())) continue;
            players.add(p);
        }
        if (players.size()<profile.minPlayers() || players.size()>settings.maxPlayers()) return null;
        for (var run : encounters) {
            if (!settings.overlap() || !run.settings.overlap() || run.id.equals(profile.id()) && run.owner.equals(owner)
                    || players.stream().anyMatch(p -> run.members.contains(p.getUUID()))
                    || run.level==level && run.origin.closerThan(anchor.blockPosition(),run.settings.radius()+settings.radius())) return null;
        }
        if (settings.protection()!=null && !net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getKey(level.getBlockState(anchor.blockPosition().below()).getBlock()).equals(settings.protection())) return null;
        return new CandidateRun(profile,settings,players,owner);
    }

    private RunningEncounter begin(CandidateRun choice,long now) {
        var profile = choice.profile();
        var level = choice.players().getFirst().level();
        var data = WorldAwakenedWorldProgressionSavedData.get(level);
        var run = new RunningEncounter(level,profile.id(),profile.displayNamePlain(),choice.settings(),choice.players(),
                data.nextInvasionInstanceId(),profile.warningSeconds().orElse(WorldAwakenedCommonConfig.WARNING_SECONDS.get()),choice.owner());
        encounters.add(run);
        data.invasionCooldownTrackers().put(run.id+"/"+run.owner,run.settings.once() ? Long.MAX_VALUE :
                now + scaleCooldownMillis(profile.cooldownSeconds().orElse(0)*1000L));
        data.markDirty();
        return run;
    }

    private void scheduleEncounters(ServerLevel level,long now) {
        var profiles = compiledProfiles().scheduledEncounters();
        if (profiles.isEmpty() || encounters.size()>=WorldAwakenedCommonConfig.MAX_CONCURRENT_INVASIONS.get()) return;
        var players = level.getServer().getPlayerList().getPlayers();
        if (players.isEmpty()) return;
        CandidateRun winner = null;
        long weight = 0;
        for (var profile : profiles) {
            int first = level.getRandom().nextInt(players.size());
            for (int i=0;i<players.size();i++) {
                var player = players.get((first+i)%players.size());
                if (!RunningEncounter.eligible(player)) continue;
                var settings = profile.plan().resolve(stageService.getUnlockedStages(player.level(),player));
                if (level.getGameTime()/20 % settings.frequency()!=0) continue;
                var choice = candidate(player,profile,false,now);
                if (choice==null) continue;
                if (level.getRandom().nextDouble()<settings.chance()) {
                    weight += settings.weight();
                    if (level.getRandom().nextDouble()*weight<settings.weight()) winner = choice;
                }
                break;
            }
        }
        if (winner!=null) begin(winner,now);
    }

    private InvasionContextSnapshot snapshot(RunningEncounter run) {
        var profile = compiledProfiles().profilesById().get(run.id);
        return new InvasionContextSnapshot(true,Optional.of(run.id),run.title,profile==null?Set.of():profile.tags(),
                run.instance,run.started,run.warning>0,(run.remaining+run.warning+19)/20,
                run.warning>0 || run.settings.mode().equals("invasion") || profile==null ? 1 : profile.pressureModifier(),
                profile==null?Optional.empty():profile.rewardProfile(),0,0);
    }

    private void tickEncounters(ServerLevel level,long now,boolean enabled) {
        if (encounters.isEmpty()) return;
        int budget = WorldAwakenedCommonConfig.ENCOUNTER_ATTEMPTS.get();
        int capacity = WorldAwakenedCommonConfig.ENCOUNTER_MOBS.get()-encounters.stream().mapToInt(r->r.enemies.size()).sum();
        var ordered = new ArrayList<>(encounters);
        java.util.Collections.rotate(ordered,rotation++ % ordered.size());
        for (var run : ordered) {
            if (run.level.getServer()!=level.getServer()) { encounters.remove(run); continue; }
            int old = run.enemies.size();
            RunningEncounter.Result result;
            try {
                result = enabled && compiledProfiles().profilesById().containsKey(run.id)
                        ? run.tick(Math.min(budget,capacity)) : RunningEncounter.Result.CANCEL;
            } catch (RuntimeException error) {
                LOGGER.warn("Stopping encounter {} after runtime failure",run.id,error);
                result = RunningEncounter.Result.CANCEL;
            }
            budget -= run.attempts;
            capacity += old-run.enemies.size();
            if (result==RunningEncounter.Result.ACTIVE) continue;
            end(run,result,now);
        }
    }

    private void end(RunningEncounter run, RunningEncounter.Result result,long now) {
        if (!encounters.remove(run)) return;
        lastEncounter = result+" "+run.status();
        var data = WorldAwakenedWorldProgressionSavedData.get(run.level);
        var profile = compiledProfiles().profilesById().get(run.id);
        if (!run.settings.once() && profile!=null) data.invasionCooldownTrackers().put(run.id+"/"+run.owner,
                now+scaleCooldownMillis(profile.cooldownSeconds().orElse(0)*1000L));
        data.setInvasionGlobalCooldownUntilMillis(now+scaleCooldownMillis(WorldAwakenedCommonConfig.GLOBAL_COOLDOWN_MINUTES.get()*60000L));
        data.markDirty();
        try {
            if (run.finish(result) && run.settings.hooks().containsKey("success_event")) {
                var follow = compiledProfiles().profilesById().get(run.settings.hooks().get("success_event"));
                if (follow!=null && follow.plan()!=null && !run.nearby().isEmpty()) {
                    var choice = candidate(run.nearby().getFirst(),follow,true,now);
                    if (choice!=null && !follow.id().equals(run.id)) begin(choice,now);
                }
            }
        } catch (RuntimeException error) { LOGGER.warn("Could not finish encounter {}",run.id,error); }
    }

    public void cleanup(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof net.minecraft.world.entity.Mob mob)) return;
        String token = mob.getPersistentData().getStringOr(EncounterSpawner.OWNER,"");
        if (!token.isEmpty() && encounters.stream().noneMatch(run -> run.level==level && run.token.equals(token)
                )) event.setCanceled(true);
    }

    public String encounterCommand(ServerLevel level,String action,long instance) {
        if (action.equals("status")) return encounters.isEmpty()?lastEncounter:
                String.join(" | ",encounters.stream().map(RunningEncounter::status).toList());
        for (var run : List.copyOf(encounters)) if (run.instance==instance && run.level==level) {
            if (action.equals("advance")) run.advance=true;
            else end(run,switch(action) {
                case "success" -> RunningEncounter.Result.SUCCESS;
                case "fail" -> RunningEncounter.Result.FAILURE;
                default -> RunningEncounter.Result.CANCEL;
            },System.currentTimeMillis());
            return run.status();
        }
        return "No matching encounter in this dimension";
    }

    public List<Identifier> loadedProfileIds() {
        return compiledProfiles().orderedIds();
    }

    public void onLevelTick(ServerLevel level) {
        if (!isSchedulerLevel(level)) {
            return;
        }
        long nowMillis = System.currentTimeMillis();
        expireActiveInvasionIfNeeded(level, nowMillis);
        tickEncounters(level,nowMillis,WorldAwakenedFeatureGates.modEnabled()
                && WorldAwakenedFeatureGates.pressureEventsEnabled() && WorldAwakenedCommonConfig.MAX_CONCURRENT_INVASIONS.get()>0);

        if (!WorldAwakenedFeatureGates.modEnabled()
                || !WorldAwakenedFeatureGates.pressureEventsEnabled()
                || WorldAwakenedCommonConfig.MAX_CONCURRENT_INVASIONS.get() < 1) {
            return;
        }
        if (level.getGameTime() % SCHEDULER_INTERVAL_TICKS != 0L) {
            return;
        }

        WorldAwakenedWorldProgressionSavedData data = WorldAwakenedWorldProgressionSavedData.get(level);
        if (data.invasionActive()) {
            return;
        }
        if (data.invasionGlobalCooldownUntilMillis() > nowMillis) {
            return;
        }

        long start = System.nanoTime();
        try {
            scheduleEncounters(level,nowMillis);
            if (encounters.isEmpty()) schedule(level, data, nowMillis);
        } finally {
            RuntimeMetrics.SCHEDULER.record(start);
        }
    }

    private void schedule(ServerLevel level, WorldAwakenedWorldProgressionSavedData data, long nowMillis) {
        CachedProfiles compiled = compiledProfiles();
        if (compiled.randomPeriodicProfiles().isEmpty()) {
            return;
        }

        InvasionContextSnapshot activeContext = contextSnapshot(level, nowMillis, false);
        record Candidate(ServerLevel dimension, CompiledProfile profile) {}
        List<Candidate> eligible = new ArrayList<>();
        List<ServerLevel> occupied = new ArrayList<>();
        for (ServerLevel candidate : level.getServer().getAllLevels()) {
            if (!candidate.players().isEmpty()) occupied.add(candidate);
        }
        occupied.sort(Comparator.comparing(candidate -> candidate.dimension().identifier()));
        if (occupied.isEmpty()) return;
        Map<ServerPlayer, Set<Identifier>> stageSnapshots = new java.util.HashMap<>();
        for (CompiledProfile profile : compiled.randomPeriodicProfiles()) {
            for (ServerLevel candidate : occupied) {
                Identifier dimension = candidate.dimension().identifier();
                if (!profile.dimensions().isEmpty() && !profile.dimensions().contains(dimension)) continue;
                Optional<Set<Identifier>> stages = eligibleStages(candidate, profile, stageSnapshots);
                if (stages.isEmpty()) continue;
                // One roll per profile, independent of party size or number of occupied dimensions.
                InvasionMatchContext context = buildMatchContext(candidate, dimension,
                        candidate.getRespawnData().pos(), activeContext, nowMillis, stages.get());
                ProfileEligibility decision = evaluateProfileEligibility(profile, context, data, false, true);
                if (decision.eligible()) {
                    eligible.add(new Candidate(candidate, profile));
                    break;
                }
                // A different dimension can satisfy a biome or dimension gate. Never reroll a failed chance.
                if (decision.rejectionReasons().stream().anyMatch(reason -> reason.startsWith("random_chance_failed"))) break;
            }
        }
        if (eligible.isEmpty()) {
            return;
        }

        InvasionMatchContext matchContext = buildMatchContext(
                level,
                level.dimension().identifier(),
                level.getRespawnData().pos(),
                activeContext,
                nowMillis);
        long seed = deterministicSeed(matchContext, "scheduler_select", -1, null);
        int selectedIndex = Math.floorMod((int) new SplittableRandom(seed).nextLong(), eligible.size());
        Candidate selected = eligible.get(selectedIndex);
        activateProfile(selected.dimension(), selected.profile(), nowMillis, "scheduler_random_periodic");
    }

    public InvasionContextSnapshot contextSnapshot(ServerLevel level) {
        return contextSnapshot(level, System.currentTimeMillis(), true);
    }

    public InvasionStartResult startInvasionFromCommand(ServerLevel level, Identifier profileId) {
        long nowMillis = System.currentTimeMillis();
        String traceId = nextTraceId();
        if (!WorldAwakenedFeatureGates.modEnabled() || !WorldAwakenedFeatureGates.pressureEventsEnabled()) {
            return InvasionStartResult.rejected(
                    traceId,
                    WorldAwakenedDiagnosticCodes.INTEGRATION_INACTIVE,
                    "invasion_system_disabled");
        }
        if (WorldAwakenedCommonConfig.MAX_CONCURRENT_INVASIONS.get() < 1) {
            return InvasionStartResult.rejected(
                    traceId,
                    WorldAwakenedDiagnosticCodes.DEBUG_INVASION_STATE_INVALID,
                    "max_concurrent_invasions=0");
        }

        InvasionContextSnapshot activeContext = contextSnapshot(level, nowMillis, true);
        if (activeContext.invasionActive()) {
            return InvasionStartResult.rejected(
                    traceId,
                    WorldAwakenedDiagnosticCodes.DEBUG_INVASION_STATE_INVALID,
                    "already_active:" + activeContext.profileId().map(Identifier::toString).orElse("<unknown>"));
        }

        CompiledProfile profile = compiledProfiles().profilesById().get(profileId);
        if (profile == null) {
            return InvasionStartResult.rejected(
                    traceId,
                    WorldAwakenedDiagnosticCodes.DEBUG_INVASION_PROFILE_NOT_FOUND,
                    "profile_not_found:" + profileId);
        }

        WorldAwakenedWorldProgressionSavedData data = WorldAwakenedWorldProgressionSavedData.get(level);
        if (profile.plan()!=null) {
            lastEncounter = "No eligible audience, protected objective missing or encounter already active";
            for (var player : level.players()) {
                var choice = candidate(player,profile,true,nowMillis);
                if (choice!=null) return InvasionStartResult.started(traceId,snapshot(begin(choice,nowMillis)));
            }
            return InvasionStartResult.rejected(traceId,WorldAwakenedDiagnosticCodes.DEBUG_INVASION_STATE_INVALID,lastEncounter);
        }
        if (!encounters.isEmpty()) return InvasionStartResult.rejected(traceId,
                WorldAwakenedDiagnosticCodes.DEBUG_INVASION_STATE_INVALID,"already_active");
        InvasionMatchContext matchContext = buildMatchContext(
                level,
                level.dimension().identifier(),
                level.getRespawnData().pos(),
                activeContext,
                nowMillis, eligibleStages(level, profile, new java.util.HashMap<>()).orElseGet(() -> stageService.getActiveStages(level)));
        ProfileEligibility eligibility = evaluateProfileEligibility(
                profile,
                matchContext,
                data,
                true,
                false);
        if (!eligibility.eligible()) {
            return InvasionStartResult.rejected(
                    traceId,
                    WorldAwakenedDiagnosticCodes.DEBUG_INVASION_STATE_INVALID,
                    "ineligible:" + String.join("|", eligibility.rejectionReasons()));
        }

        activateProfile(level, profile, nowMillis, "command_forced");
        InvasionContextSnapshot updatedContext = contextSnapshot(level, nowMillis, false);
        return InvasionStartResult.started(traceId, updatedContext);
    }

    public InvasionStopResult stopActiveInvasionFromCommand(ServerLevel level) {
        long nowMillis = System.currentTimeMillis();
        String traceId = nextTraceId();
        for (var run : List.copyOf(encounters)) if (run.level==level) {
            var before=snapshot(run);
            end(run,RunningEncounter.Result.CANCEL,nowMillis);
            return InvasionStopResult.stopped(traceId,before);
        }
        InvasionContextSnapshot context = contextSnapshot(level, nowMillis, true);
        if (!context.invasionActive()) {
            return InvasionStopResult.rejected(
                    traceId,
                    WorldAwakenedDiagnosticCodes.DEBUG_INVASION_STATE_INVALID,
                    "no_active_invasion");
        }
        stopActiveInvasion(level, nowMillis, "command_stop");
        return InvasionStopResult.stopped(traceId, context);
    }

    public InvasionEvaluateResult debugEvaluateProfile(
            ServerLevel level,
            Identifier profileId,
            Identifier dimensionId,
            BlockPos position) {
        long nowMillis = System.currentTimeMillis();
        String traceId = nextTraceId();
        InvasionContextSnapshot activeContext = contextSnapshot(level, nowMillis, true);
        CachedProfiles compiled = compiledProfiles();
        CompiledProfile profile = compiled.profilesById().get(profileId);
        if (profile == null) {
            return InvasionEvaluateResult.missingProfile(
                    traceId,
                    profileId,
                    activeContext,
                    WorldAwakenedDiagnosticCodes.DEBUG_INVASION_PROFILE_NOT_FOUND,
                    "profile_not_found:" + profileId);
        }

        InvasionMatchContext matchContext = buildMatchContext(level, dimensionId, position, activeContext, nowMillis,
                eligibleStages(level, profile, new java.util.HashMap<>()).orElseGet(() -> stageService.getActiveStages(level)));
        WorldAwakenedWorldProgressionSavedData data = WorldAwakenedWorldProgressionSavedData.get(level);
        ProfileEligibility eligibility = evaluateProfileEligibility(
                profile,
                matchContext,
                data,
                false,
                true);
        InvasionPoolSummary poolSummary = evaluateInvasionPoolSummary(level, matchContext, profile);
        return InvasionEvaluateResult.evaluated(
                traceId,
                profile.id(),
                activeContext,
                eligibility,
                poolSummary);
    }

    private void activateProfile(
            ServerLevel level,
            CompiledProfile profile,
            long nowMillis,
            String source) {
        WorldAwakenedWorldProgressionSavedData data = WorldAwakenedWorldProgressionSavedData.get(level);
        int warningSeconds = profile.warningSeconds().orElse(WorldAwakenedCommonConfig.WARNING_SECONDS.get());
        int durationSeconds = profile.durationSeconds();
        long warningUntil = nowMillis + (Math.max(0L, warningSeconds) * 1000L);
        long endsAt = warningUntil + (Math.max(0L, durationSeconds) * 1000L);
        long instanceId = data.nextInvasionInstanceId();

        data.setActiveInvasionDimension(level.dimension().identifier().toString());
        data.setActiveInvasionProfileId(profile.id().toString());
        data.setActiveInvasionDisplayName(profile.displayNamePlain());
        data.activeInvasionTags().clear();
        data.activeInvasionTags().addAll(profile.tags());
        data.setActiveInvasionInstanceId(instanceId);
        data.setActiveInvasionStartedAtMillis(nowMillis);
        data.setActiveInvasionWarningUntilMillis(warningUntil);
        data.setActiveInvasionEndsAtMillis(endsAt);
        data.setActiveInvasionDurationSeconds(durationSeconds);
        data.setActiveInvasionWarningSeconds(warningSeconds);
        data.setActiveInvasionPressureModifier(profile.pressureModifier());
        data.setActiveInvasionRewardProfileId(profile.rewardProfile().map(Identifier::toString).orElse(""));
        data.markDirty();

        WorldAwakenedLog.info(
                LOGGER,
                WorldAwakenedLogCategory.PIPELINE,
                "Invasion activated: trace={} profile={} source={} warning_seconds={} duration_seconds={} pressure_modifier={}",
                nextTraceId(),
                profile.id(),
                source,
                warningSeconds,
                durationSeconds,
                profile.pressureModifier());
    }

    private void expireActiveInvasionIfNeeded(ServerLevel level, long nowMillis) {
        WorldAwakenedWorldProgressionSavedData data = WorldAwakenedWorldProgressionSavedData.get(level);
        if (!data.invasionActive()) {
            return;
        }
        if (data.activeInvasionEndsAtMillis() > nowMillis) {
            return;
        }
        stopActiveInvasion(level, nowMillis, "duration_elapsed");
    }

    private void stopActiveInvasion(
            ServerLevel level,
            long nowMillis,
            String reason) {
        WorldAwakenedWorldProgressionSavedData data = WorldAwakenedWorldProgressionSavedData.get(level);
        Identifier activeProfileId = parseIdentifierOptional(data.activeInvasionProfileId()).orElse(null);
        int profileCooldownSeconds = 0;
        if (activeProfileId != null) {
            CompiledProfile profile = compiledProfiles().profilesById().get(activeProfileId);
            if (profile != null) {
                profileCooldownSeconds = Math.max(0, profile.cooldownSeconds().orElse(0));
            }
        }

        if (activeProfileId != null && profileCooldownSeconds > 0) {
            data.invasionCooldownTrackers().put(
                    activeProfileId.toString(),
                    nowMillis + scaleCooldownMillis(profileCooldownSeconds * 1000L));
        }

        long globalCooldownMillis = scaleCooldownMillis(
                Math.max(0L, WorldAwakenedCommonConfig.GLOBAL_COOLDOWN_MINUTES.get()) * 60_000L);
        data.setInvasionGlobalCooldownUntilMillis(nowMillis + globalCooldownMillis);
        data.clearActiveInvasionState();
        data.markDirty();
        WorldAwakenedLog.info(
                LOGGER,
                WorldAwakenedLogCategory.PIPELINE,
                "Invasion stopped: profile={} reason={} profile_cooldown_seconds={} global_cooldown_minutes={}",
                activeProfileId == null ? "<unknown>" : activeProfileId,
                reason,
                profileCooldownSeconds,
                WorldAwakenedCommonConfig.GLOBAL_COOLDOWN_MINUTES.get());
    }

    private InvasionContextSnapshot contextSnapshot(
            ServerLevel level,
            long nowMillis,
            boolean expireIfNeeded) {
        if (expireIfNeeded) {
            expireActiveInvasionIfNeeded(level, nowMillis);
        }
        WorldAwakenedWorldProgressionSavedData data = WorldAwakenedWorldProgressionSavedData.get(level);
        if (!data.invasionActive()) {
            return InvasionContextSnapshot.inactive(
                    Math.max(0L, data.invasionGlobalCooldownUntilMillis() - nowMillis));
        }

        Optional<Identifier> profileId = parseIdentifierOptional(data.activeInvasionProfileId());
        boolean warningActive = nowMillis < data.activeInvasionWarningUntilMillis();
        long remainingSeconds = Math.max(0L, (data.activeInvasionEndsAtMillis() - nowMillis) / 1000L);
        double pressureModifier = warningActive ? 1.0D : data.activeInvasionPressureModifier();
        Optional<Identifier> rewardProfile = parseIdentifierOptional(data.activeInvasionRewardProfileId());
        long profileCooldownRemainingMillis = profileId
                .map(id -> Math.max(0L, data.invasionCooldownTrackers().getOrDefault(id.toString(), 0L) - nowMillis))
                .orElse(0L);

        return new InvasionContextSnapshot(
                true,
                profileId,
                data.activeInvasionDisplayName().isBlank()
                        ? profileId.map(Identifier::toString).orElse("<unknown>")
                        : data.activeInvasionDisplayName(),
                Set.copyOf(data.activeInvasionTags()),
                data.activeInvasionInstanceId(),
                data.activeInvasionStartedAtMillis(),
                warningActive,
                remainingSeconds,
                pressureModifier,
                rewardProfile,
                Math.max(0L, data.invasionGlobalCooldownUntilMillis() - nowMillis),
                profileCooldownRemainingMillis);
    }

    private InvasionPoolSummary evaluateInvasionPoolSummary(
            ServerLevel level,
            InvasionMatchContext baseContext,
            CompiledProfile profile) {
        List<Identifier> newlyEligible = new ArrayList<>();
        List<Identifier> alreadyEligible = new ArrayList<>();
        List<PoolDecision> rejected = new ArrayList<>();

        InvasionMatchContext activeContext = baseContext.withInvasion(
                true,
                Optional.of(profile.id()),
                profile.tags());
        InvasionMatchContext inactiveContext = baseContext.withInvasion(
                false,
                Optional.empty(),
                Set.of());

        List<MutationPoolDefinition> pools = new ArrayList<>(datapackService.currentSnapshot().data().mutationPools().values());
        pools.sort(Comparator.comparing(pool -> pool.id().toString()));
        for (MutationPoolDefinition pool : pools) {
            if (!pool.enabled()) {
                continue;
            }
            StageFilter stageFilter = StageFilter.compile(pool.stageFilters());
            List<CompiledCondition> conditions = compileConditions(pool.conditions());
            boolean invasionGated = conditions.stream().anyMatch(condition ->
                    condition.kind() == ConditionKind.INVASION_ACTIVE
                            || condition.kind() == ConditionKind.INVASION_TAG);
            if (!invasionGated) {
                continue;
            }

            Optional<String> activeFailure = firstPoolFailure(pool, stageFilter, conditions, activeContext);
            Optional<String> inactiveFailure = firstPoolFailure(pool, stageFilter, conditions, inactiveContext);
            if (activeFailure.isPresent()) {
                rejected.add(new PoolDecision(
                        pool.id(),
                        false,
                        activeFailure.get()));
                continue;
            }

            if (inactiveFailure.isPresent()) {
                newlyEligible.add(pool.id());
            } else {
                alreadyEligible.add(pool.id());
            }
        }

        newlyEligible.sort(Comparator.comparing(Identifier::toString));
        alreadyEligible.sort(Comparator.comparing(Identifier::toString));
        rejected.sort(Comparator.comparing(decision -> decision.poolId().toString()));
        return new InvasionPoolSummary(
                List.copyOf(newlyEligible),
                List.copyOf(alreadyEligible),
                List.copyOf(rejected));
    }

    private Optional<String> firstPoolFailure(
            MutationPoolDefinition pool,
            StageFilter stageFilter,
            List<CompiledCondition> conditions,
            InvasionMatchContext context) {
        if (!pool.eligibleDimensions().isEmpty()
                && !pool.eligibleDimensions().contains(context.dimensionId())) {
            return Optional.of("dimension_rejected");
        }
        if (!pool.eligibleBiomes().isEmpty()) {
            if (context.biomeId().isEmpty() || !pool.eligibleBiomes().contains(context.biomeId().get())) {
                return Optional.of("biome_rejected");
            }
        }
        if (!stageFilter.matches(context.stageSnapshot(), context.stageRegistry())) {
            return Optional.of("stage_filters_rejected");
        }
        for (CompiledCondition condition : conditions) {
            Optional<String> conditionFailure = conditionFailure(condition, context, pool.id(), "pool_condition");
            if (conditionFailure.isPresent()) {
                return conditionFailure;
            }
        }
        return Optional.empty();
    }

    private ProfileEligibility evaluateProfileEligibility(
            CompiledProfile profile,
            InvasionMatchContext context,
            WorldAwakenedWorldProgressionSavedData data,
            boolean forcedStart,
            boolean requireSchedulerMode) {
        List<String> rejections = new ArrayList<>();
        long nowMillis = context.nowMillis();

        if (requireSchedulerMode && profile.triggerMode() != InvasionTriggerMode.RANDOM_PERIODIC) {
            rejections.add("trigger_mode_not_random_periodic:" + profile.triggerMode().name().toLowerCase(Locale.ROOT));
        }
        if (profile.minPlayers() > context.playerCountOnline()) {
            rejections.add("player_count_below_min:" + context.playerCountOnline() + "<" + profile.minPlayers());
        }
        if (!profile.dimensions().isEmpty() && !profile.dimensions().contains(context.dimensionId())) {
            rejections.add("dimension_not_allowed:" + context.dimensionId());
        }
        if (!profile.biomeFilters().isEmpty()) {
            if (context.biomeId().isEmpty()) {
                rejections.add("biome_unavailable");
            } else if (!profile.biomeFilters().contains(context.biomeId().get())) {
                rejections.add("biome_not_allowed:" + context.biomeId().get());
            }
        }
        if (!profile.stageFilter().matches(context.stageSnapshot(), context.stageRegistry())) {
            rejections.add("stage_filters_rejected");
        }

        if (!forcedStart) {
            long globalCooldownRemaining = Math.max(0L, data.invasionGlobalCooldownUntilMillis() - nowMillis);
            if (globalCooldownRemaining > 0L) {
                rejections.add("global_cooldown_active_millis:" + globalCooldownRemaining);
            }
            long profileCooldownUntil = data.invasionCooldownTrackers().getOrDefault(profile.id().toString(), 0L);
            long profileCooldownRemaining = Math.max(0L, profileCooldownUntil - nowMillis);
            if (profileCooldownRemaining > 0L) {
                rejections.add("profile_cooldown_active_millis:" + profileCooldownRemaining);
            }
        }

        for (CompiledCondition condition : profile.conditions()) {
            if (condition.kind() == ConditionKind.RANDOM_CHANCE) continue;
            Optional<String> conditionFailure = conditionFailure(condition, context, profile.id(), "profile_condition");
            if (conditionFailure.isPresent()) {
                rejections.add(conditionFailure.get());
                break;
            }
        }

        if (!forcedStart && rejections.isEmpty()) {
            for (CompiledCondition condition : profile.conditions()) {
                if (condition.kind() != ConditionKind.RANDOM_CHANCE) continue;
                var reason = conditionFailure(condition, context, profile.id(), "profile_condition");
                if (reason.isPresent()) {
                    rejections.add(reason.get());
                    break;
                }
            }
        }

        long globalCooldownRemaining = Math.max(0L, data.invasionGlobalCooldownUntilMillis() - nowMillis);
        long profileCooldownRemaining = Math.max(
                0L,
                data.invasionCooldownTrackers().getOrDefault(profile.id().toString(), 0L) - nowMillis);
        return new ProfileEligibility(
                rejections.isEmpty(),
                profile.id(),
                profile.triggerMode(),
                profile.minPlayers(),
                context.playerCountOnline(),
                globalCooldownRemaining,
                profileCooldownRemaining,
                List.copyOf(rejections));
    }

    private Optional<String> conditionFailure(
            CompiledCondition condition,
            InvasionMatchContext context,
            Identifier ownerId,
            String channel) {
        return switch (condition.kind()) {
            case STAGE_UNLOCKED -> condition.resourceRef()
                    .map(stageId -> containsStage(context.stageSnapshot(), context.stageRegistry(), stageId)
                            ? Optional.<String>empty()
                            : Optional.of("stage_unlocked_failed:" + stageId))
                    .orElseGet(() -> Optional.of("stage_unlocked_missing_ref"));
            case STAGE_LOCKED -> condition.resourceRef()
                    .map(stageId -> !containsStage(context.stageSnapshot(), context.stageRegistry(), stageId)
                            ? Optional.<String>empty()
                            : Optional.of("stage_locked_failed:" + stageId))
                    .orElseGet(() -> Optional.of("stage_locked_missing_ref"));
            case CURRENT_DIMENSION -> condition.resourceRef()
                    .map(dimension -> context.dimensionId().equals(dimension)
                            ? Optional.<String>empty()
                            : Optional.of("dimension_mismatch:" + context.dimensionId()))
                    .orElseGet(() -> Optional.of("current_dimension_missing_ref"));
            case CURRENT_BIOME -> condition.resourceRef()
                    .map(biome -> context.biomeId().map(biome::equals).orElse(false)
                            ? Optional.<String>empty()
                            : Optional.of("biome_mismatch"))
                    .orElseGet(() -> Optional.of("current_biome_missing_ref"));
            case TIME_OF_DAY_RANGE -> TimeWindow.contains(context.timeOfDay(),
                    (int) condition.min().orElse(0), (int) condition.max().orElse(23999))
                    ? Optional.empty() : Optional.of("time_of_day_outside_range");
            case WORLD_DAY_GTE -> {
                if (context.worldDay().isEmpty()) {
                    yield Optional.of("world_day_unavailable");
                }
                if (condition.value().isEmpty()) {
                    yield Optional.of("world_day_threshold_missing");
                }
                long threshold = Math.max(0L, (long) condition.value().getAsDouble());
                yield context.worldDay().getAsLong() >= threshold
                        ? Optional.empty()
                        : Optional.of("world_day_below_threshold");
            }
            case PLAYER_DISTANCE_FROM_SPAWN -> {
                if (context.playerDistanceFromSpawn().isEmpty()) {
                    yield Optional.of("player_distance_unavailable");
                }
                double distance = context.playerDistanceFromSpawn().getAsDouble();
                if (condition.min().isPresent() && distance < condition.min().getAsDouble()) {
                    yield Optional.of("player_distance_below_min");
                }
                if (condition.max().isPresent() && distance > condition.max().getAsDouble()) {
                    yield Optional.of("player_distance_above_max");
                }
                yield Optional.empty();
            }
            case PLAYER_COUNT_ONLINE -> {
                int online = context.playerCountOnline();
                if (condition.min().isPresent() && online < condition.min().getAsDouble()) {
                    yield Optional.of("player_count_below_min");
                }
                if (condition.max().isPresent() && online > condition.max().getAsDouble()) {
                    yield Optional.of("player_count_above_max");
                }
                yield Optional.empty();
            }
            case LOADED_MOD -> condition.text()
                    .map(modId -> context.loadedMods().contains(modId)
                            ? Optional.<String>empty()
                            : Optional.of("loaded_mod_missing:" + modId))
                    .orElseGet(() -> Optional.of("loaded_mod_missing_key"));
            case CONFIG_TOGGLE_ENABLED -> condition.text()
                    .map(toggle -> context.configToggles().getOrDefault(toggle, false)
                            ? Optional.<String>empty()
                            : Optional.of("config_toggle_disabled:" + toggle))
                    .orElseGet(() -> Optional.of("config_toggle_missing_key"));
            case RANDOM_CHANCE -> {
                double chance = condition.value().orElse(1.0D);
                double roll = deterministicRoll(context, channel, condition.conditionIndex(), ownerId);
                yield roll < chance
                        ? Optional.empty()
                        : Optional.of("random_chance_failed:roll=" + roll + " threshold=" + chance);
            }
            case MOON_PHASE -> {
                if (context.worldDay().isEmpty()) {
                    yield Optional.of("moon_phase_unavailable");
                }
                long phase = Math.floorMod(context.worldDay().getAsLong(), 8L);
                yield condition.intValues().contains((int) phase)
                        ? Optional.empty()
                        : Optional.of("moon_phase_mismatch:" + phase);
            }
            case INVASION_ACTIVE -> {
                if (!context.invasionActive()) {
                    yield Optional.of("invasion_not_active");
                }
                if (condition.resourceRef().isPresent()) {
                    if (context.invasionProfileId().isEmpty()
                            || !context.invasionProfileId().get().equals(condition.resourceRef().get())) {
                        yield Optional.of("invasion_profile_mismatch");
                    }
                }
                yield Optional.empty();
            }
            case INVASION_TAG -> {
                if (!context.invasionActive()) {
                    yield Optional.of("invasion_not_active");
                }
                if (condition.text().isEmpty()) {
                    yield Optional.of("invasion_tag_missing");
                }
                yield context.invasionTags().contains(condition.text().get())
                        ? Optional.empty()
                        : Optional.of("invasion_tag_missing:" + condition.text().get());
            }
            case UNSUPPORTED -> Optional.of("unsupported_condition:" + condition.typeId());
        };
    }
    private InvasionMatchContext buildMatchContext(
            ServerLevel level,
            Identifier dimensionId,
            BlockPos position,
            InvasionContextSnapshot activeContext,
            long nowMillis) {
        return buildMatchContext(level, dimensionId, position, activeContext, nowMillis, stageService.getActiveStages(level));
    }

    private InvasionMatchContext buildMatchContext(ServerLevel level, Identifier dimensionId, BlockPos position,
            InvasionContextSnapshot activeContext, long nowMillis, Set<Identifier> stages) {
        Optional<Identifier> biomeId = resolveBiome(level, position);
        OptionalDouble distanceFromSpawn = nearestPlayerDistanceFromSpawn(level);
        return new InvasionMatchContext(
                dimensionId,
                biomeId,
                Set.copyOf(stages),
                stageService.stageRegistry(),
                OptionalLong.of(Math.max(0L, level.getOverworldClockTime() / 24000L)),
                distanceFromSpawn,
                level.getServer() == null ? 0 : level.getServer().getPlayerCount(),
                activeContext.invasionActive(),
                activeContext.profileId(),
                activeContext.tags(),
                LoadedMods.IDS,
                configToggles(),
                nowMillis,
                level.getGameTime(), Math.floorMod(level.getOverworldClockTime(), 24000));
    }

    private static OptionalDouble nearestPlayerDistanceFromSpawn(ServerLevel level) {
        if (level.getServer() == null || level.getServer().getPlayerList() == null) {
            return OptionalDouble.empty();
        }
        BlockPos spawn = level.getRespawnData().pos();
        double nearest = Double.MAX_VALUE;
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            double distance = player.position().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(spawn));
            if (distance < nearest) {
                nearest = distance;
            }
        }
        if (nearest == Double.MAX_VALUE) {
            return OptionalDouble.empty();
        }
        return OptionalDouble.of(nearest);
    }

    private CachedProfiles compiledProfiles() {
        WorldAwakenedDatapackSnapshot snapshot = datapackService.currentSnapshot();
        CachedProfiles cached = cache.get();
        if (cached.generation() == snapshot.generation()) {
            return cached;
        }

        Map<Identifier, CompiledProfile> byId = new LinkedHashMap<>();
        List<CompiledProfile> randomPeriodic = new ArrayList<>();
        List<Identifier> orderedIds = new ArrayList<>();
        for (InvasionProfileDefinition definition : snapshot.data().invasionProfiles().values()) {
            if (!definition.enabled()) {
                continue;
            }
            CompiledProfile compiled = compileProfile(definition);
            byId.put(compiled.id(), compiled);
            orderedIds.add(compiled.id());
            if (compiled.plan()==null && compiled.triggerMode() == InvasionTriggerMode.RANDOM_PERIODIC) {
                randomPeriodic.add(compiled);
            }
        }

        orderedIds.sort(Comparator.comparing(Identifier::toString));
        randomPeriodic.sort(Comparator.comparing(profile -> profile.id().toString()));
        CachedProfiles refreshed = new CachedProfiles(
                snapshot.generation(),
                Map.copyOf(byId),
                List.copyOf(randomPeriodic),
                List.copyOf(orderedIds),
                orderedIds.stream().map(byId::get).filter(p -> p.plan()!=null &&
                        (p.triggerMode()==InvasionTriggerMode.RANDOM_PERIODIC || p.triggerMode()==InvasionTriggerMode.STAGE_UNLOCK_REACTION))
                        .toList());
        cache.set(refreshed);
        return refreshed;
    }

    private static CompiledProfile compileProfile(InvasionProfileDefinition definition) {
        List<CompiledCondition> conditions = compileConditions(definition.conditions());
        LinkedHashSet<String> tags = new LinkedHashSet<>();
        for (String rawTag : definition.tags()) {
            if (rawTag == null) {
                continue;
            }
            String normalized = rawTag.trim().toLowerCase(Locale.ROOT);
            if (!normalized.isBlank()) {
                tags.add(normalized);
            }
        }
        String displayName = displayNamePlain(definition.displayName(), definition.id());
        return new CompiledProfile(
                definition.id(),
                displayName,
                definition.triggerMode(),
                List.copyOf(conditions),
                StageFilter.compile(definition.stageFilters()),
                Set.copyOf(definition.dimensions()),
                Set.copyOf(definition.biomeFilters()),
                Math.max(1, definition.minPlayers()),
                definition.cooldownSeconds().map(value -> Math.max(0, value)),
                definition.warningSeconds().map(value -> Math.max(0, value)),
                Math.max(1, definition.durationSeconds()),
                Double.isFinite(definition.pressureModifier()) && definition.pressureModifier() > 0.0D
                        ? definition.pressureModifier()
                        : 1.0D,
                definition.rewardProfile(),
                Set.copyOf(tags),definition.options().encounter().map(raw -> EncounterPlan.compile(raw,definition.durationSeconds())).orElse(null));
    }

    private static List<CompiledCondition> compileConditions(List<JsonElement> conditions) {
        List<CompiledCondition> compiled = new ArrayList<>();
        for (int index = 0; index < conditions.size(); index++) {
            JsonElement condition = conditions.get(index);
            compileCondition(condition, index).ifPresent(compiled::add);
        }
        return List.copyOf(compiled);
    }

    private static Optional<CompiledCondition> compileCondition(JsonElement node, int conditionIndex) {
        if (!node.isJsonObject()) {
            return Optional.empty();
        }
        JsonObject object = node.getAsJsonObject();
        if (!isNodeEnabled(object)) {
            return Optional.empty();
        }
        Optional<Identifier> typeOpt = readIdentifier(object, "type");
        if (typeOpt.isEmpty()) {
            return Optional.empty();
        }
        JsonObject parameters = readParametersObject(object);
        String path = typeOpt.get().getPath().toLowerCase(Locale.ROOT);
        ConditionKind kind = switch (path) {
            case "stage_unlocked" -> ConditionKind.STAGE_UNLOCKED;
            case "stage_locked" -> ConditionKind.STAGE_LOCKED;
            case "current_dimension" -> ConditionKind.CURRENT_DIMENSION;
            case "current_biome" -> ConditionKind.CURRENT_BIOME;
            case "time_of_day_range" -> ConditionKind.TIME_OF_DAY_RANGE;
            case "world_day_gte" -> ConditionKind.WORLD_DAY_GTE;
            case "player_distance_from_spawn" -> ConditionKind.PLAYER_DISTANCE_FROM_SPAWN;
            case "player_count_online" -> ConditionKind.PLAYER_COUNT_ONLINE;
            case "loaded_mod" -> ConditionKind.LOADED_MOD;
            case "config_toggle_enabled" -> ConditionKind.CONFIG_TOGGLE_ENABLED;
            case "random_chance" -> ConditionKind.RANDOM_CHANCE;
            case "moon_phase" -> ConditionKind.MOON_PHASE;
            case "invasion_active" -> ConditionKind.INVASION_ACTIVE;
            case "invasion_tag" -> ConditionKind.INVASION_TAG;
            default -> ConditionKind.UNSUPPORTED;
        };
        Optional<Identifier> resourceRef = switch (kind) {
            case STAGE_UNLOCKED, STAGE_LOCKED -> readIdentifier(parameters, "stage");
            case CURRENT_DIMENSION -> readIdentifier(parameters, "dimension");
            case CURRENT_BIOME -> readIdentifier(parameters, "biome");
            case INVASION_ACTIVE -> readIdentifier(parameters, "profile_id", "profile");
            default -> Optional.empty();
        };
        Optional<String> text = switch (kind) {
            case LOADED_MOD -> readString(parameters, "mod").map(value -> value.toLowerCase(Locale.ROOT));
            case CONFIG_TOGGLE_ENABLED -> readString(parameters, "config_gate").map(value -> value.toLowerCase(Locale.ROOT));
            case INVASION_TAG -> readString(parameters, "tag").map(value -> value.toLowerCase(Locale.ROOT));
            default -> Optional.empty();
        };
        OptionalDouble value = switch (kind) {
            case WORLD_DAY_GTE -> readDouble(parameters, "value");
            case RANDOM_CHANCE -> readDouble(parameters, "chance");
            default -> OptionalDouble.empty();
        };
        OptionalDouble min = switch (kind) {
            case TIME_OF_DAY_RANGE, PLAYER_DISTANCE_FROM_SPAWN, PLAYER_COUNT_ONLINE -> readDouble(parameters, "min");
            default -> OptionalDouble.empty();
        };
        OptionalDouble max = switch (kind) {
            case TIME_OF_DAY_RANGE, PLAYER_DISTANCE_FROM_SPAWN, PLAYER_COUNT_ONLINE -> readDouble(parameters, "max");
            default -> OptionalDouble.empty();
        };
        Set<Integer> intValues = kind == ConditionKind.MOON_PHASE ? parseMoonPhases(parameters) : Set.of();
        return Optional.of(new CompiledCondition(
                typeOpt.get(),
                kind,
                resourceRef,
                text,
                value,
                min,
                max,
                intValues,
                conditionIndex));
    }

    private static boolean containsStage(
            Set<Identifier> activeStages,
            WorldAwakenedStageRegistry stageRegistry,
            Identifier requestedId) {
        Optional<Identifier> canonical = stageRegistry.resolveCanonicalId(requestedId);
        return activeStages.contains(canonical.orElse(requestedId));
    }

    private static Optional<Identifier> resolveBiome(ServerLevel level, BlockPos position) {
        Optional<ResourceKey<Biome>> key = level.getBiome(position).unwrapKey();
        return key.map(ResourceKey::identifier);
    }

    private static String displayNamePlain(JsonElement displayName, Identifier fallbackId) {
        if (displayName == null || displayName.isJsonNull()) {
            return fallbackId.toString();
        }
        if (displayName.isJsonPrimitive()) {
            String value = displayName.getAsString();
            if (!value.isBlank()) {
                return value;
            }
            return fallbackId.toString();
        }
        if (displayName.isJsonObject()) {
            return readString(displayName.getAsJsonObject(), "translate", "text").orElse(fallbackId.toString());
        }
        return fallbackId.toString();
    }

    private static Map<String, Boolean> configToggles() {
        Map<String, Boolean> toggles = new LinkedHashMap<>();
        toggles.put("general.enable_mod", WorldAwakenedCommonConfig.ENABLE_MOD.get());
        toggles.put("general.debug_logging", WorldAwakenedCommonConfig.DEBUG_LOGGING.get());
        toggles.put("general.enable_debug_commands", WorldAwakenedCommonConfig.ENABLE_DEBUG_COMMANDS.get());
        toggles.put("invasions.enable_invasions", WorldAwakenedFeatureGates.pressureEventsEnabled());
        toggles.put("compat.apotheosis.enabled", WorldAwakenedCommonConfig.APOTHEOSIS_ENABLED.get());
        return Map.copyOf(toggles);
    }

    static long scaleCooldownMillis(long baseCooldownMillis) {
        double frequency = WorldAwakenedConfigService.settings().eventFrequencyMultiplier();
        if (!Double.isFinite(frequency) || frequency <= 0.0D) {
            return Math.max(0L, baseCooldownMillis);
        }
        return Math.max(0L, Math.round(Math.max(0L, baseCooldownMillis) / frequency));
    }

    private static long deterministicSeed(
            InvasionMatchContext context,
            String channel,
            int extraIndex,
            Identifier ownerId) {
        long seed = 0x9E3779B97F4A7C15L;
        seed = mix(seed, context.dimensionId().toString());
        seed = mix(seed, context.gameTime());
        seed = mix(seed, context.nowMillis());
        seed = mix(seed, channel);
        seed = mix(seed, extraIndex);
        if (ownerId != null) {
            seed = mix(seed, ownerId.toString());
        }
        return seed;
    }

    private static double deterministicRoll(
            InvasionMatchContext context,
            String channel,
            int extraIndex,
            Identifier ownerId) {
        return new SplittableRandom(deterministicSeed(context, channel, extraIndex, ownerId)).nextDouble();
    }

    private String nextTraceId() {
        long value = traceCounter.incrementAndGet();
        return "WA-I" + Long.toHexString(value).toUpperCase(Locale.ROOT);
    }

    private static long mix(long seed, long value) {
        long result = seed ^ value;
        result *= 0x100000001B3L;
        result ^= (result >>> 33);
        return result;
    }

    private static long mix(long seed, String value) {
        long result = seed;
        for (int index = 0; index < value.length(); index++) {
            result ^= value.charAt(index);
            result *= 0x100000001B3L;
            result ^= (result >>> 31);
        }
        return result;
    }

    private static Optional<Identifier> readIdentifier(JsonObject object, String... keys) {
        for (String key : keys) {
            if (!object.has(key) || !object.get(key).isJsonPrimitive()) {
                continue;
            }
            Identifier parsed = parseIdentifierRaw(object.get(key).getAsString());
            if (parsed != null) {
                return Optional.of(parsed);
            }
        }
        return Optional.empty();
    }

    private static Optional<String> readString(JsonObject object, String... keys) {
        for (String key : keys) {
            if (!object.has(key) || !object.get(key).isJsonPrimitive()) {
                continue;
            }
            String value = object.get(key).getAsString();
            if (!value.isBlank()) {
                return Optional.of(value);
            }
        }
        return Optional.empty();
    }

    private static OptionalDouble readDouble(JsonObject object, String... keys) {
        for (String key : keys) {
            if (!object.has(key) || !object.get(key).isJsonPrimitive() || !object.getAsJsonPrimitive(key).isNumber()) {
                continue;
            }
            return OptionalDouble.of(object.get(key).getAsDouble());
        }
        return OptionalDouble.empty();
    }

    private static Set<Integer> parseMoonPhases(JsonObject object) {
        Set<Integer> phases = new LinkedHashSet<>();
        if (object.has("phase") && object.get("phase").isJsonPrimitive()) {
            parseMoonPhaseValue(object.get("phase"), phases);
        }
        if (object.has("phases") && object.get("phases").isJsonArray()) {
            for (JsonElement element : object.getAsJsonArray("phases")) {
                parseMoonPhaseValue(element, phases);
            }
        }
        if (phases.isEmpty()) {
            phases.add(0);
        }
        return Set.copyOf(phases);
    }

    private static void parseMoonPhaseValue(JsonElement raw, Set<Integer> phases) {
        if (raw == null || raw.isJsonNull()) {
            return;
        }
        if (raw.isJsonPrimitive() && raw.getAsJsonPrimitive().isNumber()) {
            phases.add(Math.floorMod(raw.getAsInt(), 8));
            return;
        }
        if (!raw.isJsonPrimitive()) {
            return;
        }
        String value = raw.getAsString().toLowerCase(Locale.ROOT);
        Integer mapped = switch (value) {
            case "full_moon", "full" -> 0;
            case "waning_gibbous" -> 1;
            case "last_quarter" -> 2;
            case "waning_crescent" -> 3;
            case "new_moon", "new" -> 4;
            case "waxing_crescent" -> 5;
            case "first_quarter" -> 6;
            case "waxing_gibbous" -> 7;
            default -> null;
        };
        if (mapped != null) {
            phases.add(mapped);
        }
    }

    private static JsonObject readParametersObject(JsonObject node) {
        if (!node.has("parameters") || !node.get("parameters").isJsonObject()) {
            return new JsonObject();
        }
        return node.getAsJsonObject("parameters");
    }

    private static boolean isNodeEnabled(JsonObject node) {
        if (!node.has("enabled")) {
            return true;
        }
        JsonElement enabled = node.get("enabled");
        return !enabled.isJsonPrimitive() || !enabled.getAsJsonPrimitive().isBoolean() || enabled.getAsBoolean();
    }

    private static Identifier parseIdentifierRaw(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        Identifier parsed = Identifier.tryParse(raw);
        if (parsed != null) {
            return parsed;
        }
        if (!raw.contains(":")) {
            return Identifier.tryParse("worldawakened:" + raw);
        }
        return null;
    }

    private static Optional<Identifier> parseIdentifierOptional(String raw) {
        return Optional.ofNullable(parseIdentifierRaw(raw));
    }

    private static boolean isSchedulerLevel(ServerLevel level) {
        return level.getServer() != null && level.getServer().overworld() == level;
    }

    private Optional<Set<Identifier>> eligibleStages(ServerLevel level, CompiledProfile profile,
            Map<ServerPlayer, Set<Identifier>> snapshots) {
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            Set<Identifier> stages = snapshots.computeIfAbsent(player, key -> stageService.getActiveStages(level, key));
            if (matchesProgress(profile, stages)) return Optional.of(stages);
        }
        return Optional.empty();
    }

    private boolean matchesProgress(CompiledProfile profile, Set<Identifier> stages) {
        WorldAwakenedStageRegistry registry = stageService.stageRegistry();
        if (!profile.stageFilter().matches(stages, registry)) return false;
        for (CompiledCondition condition : profile.conditions()) {
            if (condition.kind() != ConditionKind.STAGE_UNLOCKED && condition.kind() != ConditionKind.STAGE_LOCKED) continue;
            if (condition.resourceRef().isEmpty() || containsStage(stages, registry, condition.resourceRef().get())
                    != (condition.kind() == ConditionKind.STAGE_UNLOCKED)) return false;
        }
        return true;
    }

    /** Public lifecycle for an individual participant. Warning is visible here, never in gameplayContext. */
    public InvasionContextSnapshot playerContext(ServerLevel level, ServerPlayer player) {
        return participantContext(level, player, true);
    }

    public InvasionContextSnapshot gameplayContext(ServerLevel level, ServerPlayer player) {
        return participantContext(level, player, false);
    }

    private InvasionContextSnapshot participantContext(ServerLevel level, ServerPlayer player, boolean includeWarning) {
        for (var run : encounters) {
            if (run.level!=level || !includeWarning && (run.warning>0 || run.settings.mode().equals("invasion"))) continue;
            if (player==null ? !run.settings.audience().equals("shared") :
                    !run.members.contains(player.getUUID()) || !RunningEncounter.eligible(player)
                    || !run.origin.closerThan(player.blockPosition(),run.settings.radius())) continue;
            return snapshot(run);
        }
        WorldAwakenedWorldProgressionSavedData data = WorldAwakenedWorldProgressionSavedData.get(level);
        long now = System.currentTimeMillis();
        if (!data.invasionActive() || now >= data.activeInvasionEndsAtMillis()
                || (!includeWarning && now < data.activeInvasionWarningUntilMillis())
                || !level.dimension().identifier().toString().equals(data.activeInvasionDimension())
                || !WorldAwakenedFeatureGates.modEnabled() || !WorldAwakenedFeatureGates.pressureEventsEnabled()
                || (player == null && WorldAwakenedConfigService.settings().progressionMode()
                        == net.sprocketgames.worldawakened.progression.WorldAwakenedProgressionMode.PER_PLAYER)
                || (player != null && (player.level() != level || player.isSpectator()))) {
            return INACTIVE;
        }
        Identifier id = Identifier.tryParse(data.activeInvasionProfileId());
        CompiledProfile profile = id == null ? null : compiledProfiles().profilesById().get(id);
        if (profile == null || (!profile.dimensions().isEmpty() && !profile.dimensions().contains(level.dimension().identifier()))
                || !matchesProgress(profile, stageService.getActiveStages(level, player))) return INACTIVE;
        return contextSnapshot(level, now, false);
    }

    private static final InvasionContextSnapshot INACTIVE = InvasionContextSnapshot.inactive(0);

    public record InvasionContextSnapshot(
            boolean invasionActive,
            Optional<Identifier> profileId,
            String displayName,
            Set<String> tags,
            long instanceId,
            long startedAtMillis,
            boolean warningActive,
            long remainingDurationSeconds,
            double pressureModifier,
            Optional<Identifier> rewardProfile,
            long globalCooldownRemainingMillis,
            long profileCooldownRemainingMillis) {
        static InvasionContextSnapshot inactive(long globalCooldownRemainingMillis) {
            return new InvasionContextSnapshot(
                    false,
                    Optional.empty(),
                    "",
                    Set.of(),
                    0L,
                    0L,
                    false,
                    0L,
                    1.0D,
                    Optional.empty(),
                    Math.max(0L, globalCooldownRemainingMillis),
                    0L);
        }
    }

    public record InvasionStartResult(
            boolean success,
            String code,
            String detail,
            String traceId,
            Optional<InvasionContextSnapshot> context) {
        static InvasionStartResult rejected(String traceId, String code, String detail) {
            return new InvasionStartResult(false, code, detail, traceId, Optional.empty());
        }

        static InvasionStartResult started(String traceId, InvasionContextSnapshot context) {
            return new InvasionStartResult(true, "", "", traceId, Optional.of(context));
        }
    }

    public record InvasionStopResult(
            boolean success,
            String code,
            String detail,
            String traceId,
            Optional<InvasionContextSnapshot> stoppedContext) {
        static InvasionStopResult rejected(String traceId, String code, String detail) {
            return new InvasionStopResult(false, code, detail, traceId, Optional.empty());
        }

        static InvasionStopResult stopped(String traceId, InvasionContextSnapshot context) {
            return new InvasionStopResult(true, "", "", traceId, Optional.of(context));
        }
    }

    public record InvasionEvaluateResult(
            String traceId,
            Identifier profileId,
            boolean profileFound,
            InvasionContextSnapshot activeContext,
            Optional<ProfileEligibility> eligibility,
            Optional<InvasionPoolSummary> poolSummary,
            String code,
            String detail) {
        static InvasionEvaluateResult missingProfile(
                String traceId,
                Identifier profileId,
                InvasionContextSnapshot activeContext,
                String code,
                String detail) {
            return new InvasionEvaluateResult(
                    traceId,
                    profileId,
                    false,
                    activeContext,
                    Optional.empty(),
                    Optional.empty(),
                    code,
                    detail);
        }

        static InvasionEvaluateResult evaluated(
                String traceId,
                Identifier profileId,
                InvasionContextSnapshot activeContext,
                ProfileEligibility eligibility,
                InvasionPoolSummary poolSummary) {
            return new InvasionEvaluateResult(
                    traceId,
                    profileId,
                    true,
                    activeContext,
                    Optional.of(eligibility),
                    Optional.of(poolSummary),
                    "",
                    "");
        }
    }

    public record ProfileEligibility(
            boolean eligible,
            Identifier profileId,
            InvasionTriggerMode triggerMode,
            int minPlayers,
            int onlinePlayers,
            long globalCooldownRemainingMillis,
            long profileCooldownRemainingMillis,
            List<String> rejectionReasons) {
    }

    public record InvasionPoolSummary(
            List<Identifier> newlyEligiblePools,
            List<Identifier> alreadyEligiblePools,
            List<PoolDecision> rejectedPools) {
    }

    public record PoolDecision(
            Identifier poolId,
            boolean eligible,
            String detail) {
    }

    private record CachedProfiles(
            long generation,
            Map<Identifier, CompiledProfile> profilesById,
            List<CompiledProfile> randomPeriodicProfiles,
            List<Identifier> orderedIds, List<CompiledProfile> scheduledEncounters) {
    }

    private record CompiledProfile(
            Identifier id,
            String displayNamePlain,
            InvasionTriggerMode triggerMode,
            List<CompiledCondition> conditions,
            StageFilter stageFilter,
            Set<Identifier> dimensions,
            Set<Identifier> biomeFilters,
            int minPlayers,
            Optional<Integer> cooldownSeconds,
            Optional<Integer> warningSeconds,
            int durationSeconds,
            double pressureModifier,
            Optional<Identifier> rewardProfile,
            Set<String> tags, EncounterPlan plan) {
    }

    private record CompiledCondition(
            Identifier typeId,
            ConditionKind kind,
            Optional<Identifier> resourceRef,
            Optional<String> text,
            OptionalDouble value,
            OptionalDouble min,
            OptionalDouble max,
            Set<Integer> intValues,
            int conditionIndex) {
    }

    private enum ConditionKind {
        STAGE_UNLOCKED,
        STAGE_LOCKED,
        CURRENT_DIMENSION,
        CURRENT_BIOME,
        TIME_OF_DAY_RANGE,
        WORLD_DAY_GTE,
        PLAYER_DISTANCE_FROM_SPAWN,
        PLAYER_COUNT_ONLINE,
        LOADED_MOD,
        CONFIG_TOGGLE_ENABLED,
        RANDOM_CHANCE,
        MOON_PHASE,
        INVASION_ACTIVE,
        INVASION_TAG,
        UNSUPPORTED
    }

    private record InvasionMatchContext(
            Identifier dimensionId,
            Optional<Identifier> biomeId,
            Set<Identifier> stageSnapshot,
            WorldAwakenedStageRegistry stageRegistry,
            OptionalLong worldDay,
            OptionalDouble playerDistanceFromSpawn,
            int playerCountOnline,
            boolean invasionActive,
            Optional<Identifier> invasionProfileId,
            Set<String> invasionTags,
            Set<String> loadedMods,
            Map<String, Boolean> configToggles,
            long nowMillis,
            long gameTime, int timeOfDay) {
        InvasionMatchContext withInvasion(
                boolean invasionActive,
                Optional<Identifier> invasionProfileId,
                Set<String> invasionTags) {
            return new InvasionMatchContext(
                    dimensionId,
                    biomeId,
                    stageSnapshot,
                    stageRegistry,
                    worldDay,
                    playerDistanceFromSpawn,
                    playerCountOnline,
                    invasionActive,
                    invasionProfileId,
                    Set.copyOf(invasionTags),
                    loadedMods,
                    configToggles,
                    nowMillis,
                    gameTime, timeOfDay);
        }
    }

    private static final class StageFilter {
        private final Set<Identifier> requiredAll;
        private final Set<Identifier> requiredAny;
        private final Set<Identifier> excluded;

        private StageFilter(
                Set<Identifier> requiredAll,
                Set<Identifier> requiredAny,
                Set<Identifier> excluded) {
            this.requiredAll = requiredAll;
            this.requiredAny = requiredAny;
            this.excluded = excluded;
        }

        static StageFilter compile(Optional<JsonElement> raw) {
            if (raw.isEmpty()) {
                return empty();
            }
            JsonElement element = raw.get();
            LinkedHashSet<Identifier> requiredAll = new LinkedHashSet<>();
            LinkedHashSet<Identifier> requiredAny = new LinkedHashSet<>();
            LinkedHashSet<Identifier> excluded = new LinkedHashSet<>();
            if (element.isJsonPrimitive()) {
                Identifier stageId = Identifier.tryParse(element.getAsString());
                if (stageId != null) {
                    requiredAll.add(stageId);
                }
            } else if (element.isJsonArray()) {
                for (JsonElement child : element.getAsJsonArray()) {
                    if (!child.isJsonPrimitive()) {
                        continue;
                    }
                    Identifier stageId = Identifier.tryParse(child.getAsString());
                    if (stageId != null) {
                        requiredAll.add(stageId);
                    }
                }
            } else if (element.isJsonObject()) {
                JsonObject object = element.getAsJsonObject();
                readStageSet(object, requiredAll, "stage", "required_stage", "required_stages", "stages", "all_of");
                readStageSet(object, requiredAny, "required_any", "any_of", "one_of");
                readStageSet(object, excluded, "excluded", "excluded_stages", "none_of");
            }
            return new StageFilter(Set.copyOf(requiredAll), Set.copyOf(requiredAny), Set.copyOf(excluded));
        }

        static StageFilter empty() {
            return new StageFilter(Set.of(), Set.of(), Set.of());
        }

        boolean matches(Set<Identifier> activeStages, WorldAwakenedStageRegistry stageRegistry) {
            for (Identifier requiredStage : requiredAll) {
                if (!containsStage(activeStages, stageRegistry, requiredStage)) {
                    return false;
                }
            }
            if (!requiredAny.isEmpty()) {
                boolean anyMatched = false;
                for (Identifier stageId : requiredAny) {
                    if (containsStage(activeStages, stageRegistry, stageId)) {
                        anyMatched = true;
                        break;
                    }
                }
                if (!anyMatched) {
                    return false;
                }
            }
            for (Identifier excludedStage : excluded) {
                if (containsStage(activeStages, stageRegistry, excludedStage)) {
                    return false;
                }
            }
            return true;
        }

        private static void readStageSet(JsonObject object, Set<Identifier> collector, String... keys) {
            for (String key : keys) {
                if (!object.has(key)) {
                    continue;
                }
                JsonElement raw = object.get(key);
                if (raw.isJsonPrimitive()) {
                    Identifier parsed = Identifier.tryParse(raw.getAsString());
                    if (parsed != null) {
                        collector.add(parsed);
                    }
                    continue;
                }
                if (!raw.isJsonArray()) {
                    continue;
                }
                for (JsonElement entry : raw.getAsJsonArray()) {
                    if (!entry.isJsonPrimitive()) {
                        continue;
                    }
                    Identifier parsed = Identifier.tryParse(entry.getAsString());
                    if (parsed != null) {
                        collector.add(parsed);
                    }
                }
            }
        }
    }
}
