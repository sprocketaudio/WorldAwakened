package net.sprocketgames.worldawakened.invasion;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.sprocketgames.worldawakened.progression.PlayerJourney;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.*;
import net.sprocketgames.worldawakened.WorldAwakenedMod;
import net.sprocketgames.worldawakened.narrative.Narratives;
import net.sprocketgames.worldawakened.progression.FieldNotes;
import static net.sprocketgames.worldawakened.invasion.EncounterPlan.*;

final class RunningEncounter {
    final ServerLevel level;
    final Identifier id;
    final String title;
    final Settings settings;
    final String token = UUID.randomUUID().toString();
    final Set<UUID> members = new LinkedHashSet<>();
    final Map<UUID,Integer> present = new HashMap<>();
    final Map<UUID, Mob> enemies = new LinkedHashMap<>();
    final Set<UUID> waveEnemies = new HashSet<>();
    final BlockPos origin;
    final long instance;
    final long started = System.currentTimeMillis();
    final Set<UUID> visible = new HashSet<>();
    final String owner;
    final long warningDurationMillis;
    int warning, remaining, elapsed, waveIndex = -1, waveTime, delay, goal, spawned, total, kills, absent, cooldown;
    int attempts, failures;
    boolean commanderKilled, closed, advance;
    String lastFailure = "";
    Mob commander;
    Identifier waiting;
    enum Result { ACTIVE, SUCCESS, FAILURE, CANCEL }

    RunningEncounter(ServerLevel level, Identifier id, String title, Settings settings, List<ServerPlayer> players,
            long instance, int warningSeconds, String owner) {
        this.level = level;
        this.id = id;
        this.title = title;
        this.settings = settings;
        this.instance = instance;
        this.owner = owner;
        origin = players.getFirst().blockPosition();
        warning = warningSeconds * 20;
        warningDurationMillis = warningSeconds * 1000L;
        remaining = settings.duration()*20;
        for (var player : players) {
            members.add(player.getUUID());

            flag(player,"discovery_flag");
            var sound = settings.hooks().get("sound");
            if (sound != null) BuiltInRegistries.SOUND_EVENT.get(sound).ifPresent(value ->
                    player.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(value,
                            net.minecraft.sounds.SoundSource.HOSTILE,player.getX(),player.getY(),player.getZ(),1,1,instance)));
        }
        story(settings.hooks().get("warning_story"),true);
        updateBar(players);
    }

    static boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isCreative() && !player.getAbilities().flying;
    }

    List<ServerPlayer> nearby() {
        var players = new ArrayList<ServerPlayer>();
        for (UUID uuid : members) {
            var player = level.getServer().getPlayerList().getPlayer(uuid);
            if (player != null && player.level() == level && eligible(player)
                    && origin.closerThan(player.blockPosition(),settings.radius())) players.add(player);
        }
        return players;
    }

    void story(Identifier story, boolean wait) {
        if (story == null) return;
        for (var player : nearby()) Narratives.grant(player,story);
        if (wait && enemies.isEmpty()) waiting = story;
    }

    void flag(ServerPlayer player,String key) {
        var flag = settings.hooks().get(key);
        if (flag != null) FieldNotes.flag(player,flag);
    }

    void nextWave() {
        if (++waveIndex >= settings.waves().size()) return;
        Wave wave = settings.waves().get(waveIndex);
        waveEnemies.clear();
        int reserve = 0;
        for (int i=waveIndex+1; i<settings.waves().size(); i++) reserve += settings.waves().get(i).count();
        goal = scaled(wave.count(),members.size(),settings.perPlayer(),settings.total()-total-reserve);
        if (wave.pool().isEmpty()) goal = 1;
        spawned = waveTime = cooldown = 0;
        delay += wave.preparation()*20;
        story(wave.story(),true);
    }

    void updateBar(List<ServerPlayer> players) {
        if (!settings.show()) return;
        var previous = new HashSet<>(visible);
        visible.clear();
        String detail = settings.subtitle();
        if (warning==0 && waveIndex>=0 && waveIndex<settings.waves().size()) detail = "Wave " + (waveIndex+1) + "/"
                + settings.waves().size() + " • " + (goal-spawned+enemies.size()) + " left";
        boolean boss = commander != null && commander.isAlive() && !commander.isRemoved();
        float progress = boss ? commander.getHealth()/commander.getMaxHealth() : -1;
        if (boss) detail = commander.getName().getString()+" • "+detail;
        for (var player : players) {
            visible.add(player.getUUID());
            previous.remove(player.getUUID());
            PlayerJourney.encounterHud(player,"pressure",title,detail,warning*50L,(warning+remaining)*50L,
                    warning > 0 ? warningDurationMillis : settings.duration()*1000L,artwork(),progress);
        }
        for (UUID id : previous) clear(id);
    }

    private String artwork() {
        return Objects.toString(settings.hooks().get("artwork"),"");
    }

    private void clear(UUID uuid) {
        var player = level.getServer().getPlayerList().getPlayer(uuid);
        if (player!=null) PlayerJourney.encounterHud(player,"clear","","",0,0,0,"",-1);
    }

    Result tick(int budget) {
        attempts = 0;
        var players = nearby();
        if (level.getGameTime()%20==0) updateBar(players);
        if (players.isEmpty()) return ++absent >= settings.absence()*20 ? Result.CANCEL : Result.ACTIVE;
        absent = 0;
        if (settings.protection()!=null && (!level.hasChunkAt(origin.below()) ||
                !BuiltInRegistries.BLOCK.getKey(level.getBlockState(origin.below()).getBlock()).equals(settings.protection())))
            return Result.FAILURE;
        for (var it = enemies.entrySet().iterator();it.hasNext();) {
            var entry = it.next();
            Mob mob = entry.getValue();
            if (mob.isDeadOrDying() || !mob.isAlive()) {
                kills++;
                if (mob == commander) commanderKilled = true;
                waveEnemies.remove(entry.getKey());
                it.remove();
            } else if (mob.isRemoved() || mob.level()!=level) {
                lastFailure = "Enemy left the encounter";
                return Result.CANCEL;
            }
        }
        if (waiting != null) {
            if (players.stream().anyMatch(p -> !Narratives.finished(p,waiting))) {
                if (++waitTicks > 12000) return Result.CANCEL;
                return Result.ACTIVE;
            }
            waiting = null;
            waitTicks = 0;
        }
        if (warning > 0) { warning--; return Result.ACTIVE; }
        if (elapsed++ == 0) {
            story(settings.hooks().get("start_story"),true);
            if (waiting != null) return Result.ACTIVE;
        }
        for (var p : players) present.merge(p.getUUID(),1,Integer::sum);
        if (settings.objective().equals("commander") && commanderKilled
                || settings.objective().equals("kills") && kills >= settings.kills()) return Result.SUCCESS;
        if (--remaining <= 0) return switch(settings.objective()) {
            case "survive","protect" -> Result.SUCCESS;
            case "none" -> Result.CANCEL;
            default -> Result.FAILURE;
        };
        if (waveIndex == -1) nextWave();
        if (waveIndex >= settings.waves().size())
            return settings.objective().equals("clear") && enemies.isEmpty() ? Result.SUCCESS : Result.ACTIVE;
        if (waiting != null || delay-- > 0) return Result.ACTIVE;
        Wave wave = settings.waves().get(waveIndex);
        if (advance || (wave.seconds()>0 ? ++waveTime >= wave.seconds()*20 : spawned >= goal && waveEnemies.isEmpty())) {
            advance = false;
            delay = wave.delay()*20;
            nextWave();
            return Result.ACTIVE;
        }
        if (cooldown > 0) { cooldown--; return Result.ACTIVE; }
        if (budget <= 0 || spawned >= goal) return Result.ACTIVE;
        int group = Math.min(wave.group(), Math.min(goal-spawned,Math.min(settings.cap(),wave.cap())-enemies.size()));
        if (group <= 0) return Result.ACTIVE;
        var target = players.get(level.getRandom().nextInt(players.size()));
        if (Narratives.reading(target)) return Result.ACTIVE;
        cooldown = wave.interval()-1;
        for (int i=0;i<group && attempts<Math.min(settings.attempts(),budget);) {
            attempts++;
            boolean boss = spawned == 0 && wave.commander()!=null;
            var entry = EncounterSpawner.choose(wave,level,boss);
            var attempt = EncounterSpawner.place(target,settings,wave,entry,token);
            if (attempt.mob()==null) { failures++; lastFailure=attempt.reason(); continue; }
            Mob mob = attempt.mob();
            enemies.put(mob.getUUID(),mob);
            waveEnemies.add(mob.getUUID());
            if (boss) {
                commander = mob;
                story(settings.hooks().get("commander_story"),false);
            }
            spawned++;
            total++;
            i++;
        }
        return Result.ACTIVE;
    }

    int waitTicks;

    String status() {
        return id+" #"+instance+" • "+members.size()+" participants • wave "+Math.min(waveIndex+1,settings.waves().size())
                +"/"+settings.waves().size()+" • spawned "+total+" • alive "+enemies.size()+" • defeated "+kills
                +" • placement failures "+failures+" "+lastFailure+(waiting==null?"":" • awaiting "+waiting);
    }

    boolean finish(Result result) {
        if (closed) return false;
        closed = true;
        visible.forEach(this::clear);
        for (var mob : enemies.values()) if (!mob.isRemoved() && mob.isAlive()) mob.discard();
        enemies.clear();
        if (result==Result.CANCEL) return false;
        boolean success = result==Result.SUCCESS;
        for (var player : nearby()) {
            if (settings.show()) PlayerJourney.encounterHud(player,success?"success":"failure",title,"",0,0,0,artwork(),-1);
            if (present.getOrDefault(player.getUUID(),0) < Math.max(20,elapsed/4)) continue;
            flag(player,success?"success_flag":"failure_flag");
            var story = settings.hooks().get(success?"success_story":"failure_story");
            if (story != null) Narratives.grant(player,story);
            if (success) reward(player);
        }
        return success;
    }

    private void reward(ServerPlayer player) {
        var hooks = settings.hooks();
        if (settings.xp()>0) player.giveExperiencePoints(settings.xp());
        if (settings.item()!=null) give(player,new ItemStack(BuiltInRegistries.ITEM.getValue(settings.item()),settings.quantity()));
        if (hooks.containsKey("success_stage")) WorldAwakenedMod.STAGE_SERVICE.unlockStage(level,player,hooks.get("success_stage"),"encounter/"+id);
        if (hooks.containsKey("success_offer")) WorldAwakenedMod.ASCENSION_SERVICE.grantOfferFromRule(level,player,hooks.get("success_offer"),id.toString());
        if (hooks.containsKey("success_advancement")) {
            var advancement = level.getServer().getAdvancements().get(hooks.get("success_advancement"));
            if (advancement != null) for (String criterion : advancement.value().criteria().keySet())
                player.getAdvancements().award(advancement,criterion);
        }
        if (hooks.containsKey("success_loot")) {
            var table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE,hooks.get("success_loot")));
            var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN,player.position())
                    .withParameter(LootContextParams.THIS_ENTITY,player).create(LootContextParamSets.GIFT);
            table.getRandomItems(params, stack -> give(player,stack));
        }
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack,false);
    }
}
