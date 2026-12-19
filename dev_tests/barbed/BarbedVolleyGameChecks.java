package net.sprocketgames.worldawakened.mutator;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Actual server geometry and combat, separate from human readability verification. */
@Mod("worldawakened")
public class BarbedVolleyGameChecks {
    public BarbedVolleyGameChecks(IEventBus bus) {
        var tests = DeferredRegister.<Consumer<GameTestHelper>>create(Registries.TEST_FUNCTION, "worldawakened");
        tests.register("barbed_volley", () -> BarbedVolleyGameChecks::verify);
        tests.register(bus);
    }

    static void verify(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        BlockPos centre = helper.absolutePos(new BlockPos(0,48,0));
        level.getWorldBorder().setCenter(centre.getX(), centre.getZ());
        level.getWorldBorder().setSize(2000);
        List<EnderMan> mobs = new ArrayList<>();
        List<FakePlayer> players = new ArrayList<>();
        for (int scenario = 0; scenario < 7; scenario++) {
            BlockPos base = centre.offset(scenario * 48,0,0);
            for (BlockPos pos : BlockPos.betweenClosed(base.offset(-4,-1,-2),base.offset(12,-1,12)))
                level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
            FakePlayer target = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "WA_Volley" + scenario)) {
                @Override public boolean isInvulnerableTo(ServerLevel world, net.minecraft.world.damagesource.DamageSource source) { return false; }
            };
            target.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            target.getAbilities().invulnerable = false;
            target.setHealth(20);
            target.snapTo(base.getX()+.5,base.getY(),base.getZ()+(scenario==0 ? 1 : 5),0,0);
            level.addNewPlayer(target);
            EnderMan mob = new EnderMan(EntityType.ENDERMAN, level) {
                @Override public LivingEntity getTarget() { return target; }
            };
            mob.setNoAi(true);
            mob.setPersistenceRequired();
            mob.snapTo(base.getX()+.5,base.getY(),base.getZ()+.5,0,0);
            WorldAwakenedMutationProvenance.markPipelineProcessed(mob.getPersistentData());
            level.addFreshEntity(mob);
            ReactiveMoves.apply(mob, "barbed_volley", JsonParser.parseString("""
                    {"warning_ticks":40,"spread_degrees":0,"damage":6,"range":12,
                     "projectile_speed":0.5,"cooldown_ticks":100,"shared_pause_ticks":40}
                    """).getAsJsonObject());
            mobs.add(mob); players.add(target);
        }
        // A second nearby source must wait even though its individual cooldown is ready.
        EnderMan neighbour = new EnderMan(EntityType.ENDERMAN, level) {
            @Override public LivingEntity getTarget() { return players.getFirst(); }
        };
        neighbour.setNoAi(true);
        neighbour.snapTo(mobs.getFirst().getX()+2,mobs.getFirst().getY(),mobs.getFirst().getZ(),0,0);
        WorldAwakenedMutationProvenance.markPipelineProcessed(neighbour.getPersistentData());
        level.addFreshEntity(neighbour);
        ReactiveMoves.apply(neighbour, "barbed_volley", new com.google.gson.JsonObject());
        helper.runAfterDelay(25, () -> {
            for (int i=0;i<mobs.size();i++) helper.assertTrue(mobs.get(i).getPersistentData()
                    .getCompoundOrEmpty("worldawakened:reactive_moves").getCompoundOrEmpty("barbed_volley")
                    .getLongOr("ready",0)>0,"scenario " + i + " never began its warning");
            // Moving after the lock cannot move the firing paths.
            FakePlayer dodge = players.get(1);
            dodge.snapTo(dodge.getX()+8,dodge.getY(),dodge.getZ(),0,0);
            // A solid wall inserted after aim lock must still stop all three spikes.
            BlockPos wall = centre.offset(2*48,0,2);
            for (BlockPos pos : BlockPos.betweenClosed(wall.offset(-2,0,0),wall.offset(2,3,0)))
                level.setBlock(pos,Blocks.STONE.defaultBlockState(),2);
            EnderMan teleport = mobs.get(3);
            NeoForge.EVENT_BUS.post(new EntityTeleportEvent(teleport,level,teleport.getX()+8,teleport.getY(),teleport.getZ()));
            teleport.snapTo(teleport.getX()+8,teleport.getY(),teleport.getZ(),0,0);
            mobs.get(4).discard();
            mobs.get(5).kill(level);
        });
        helper.runAfterDelay(75, () -> {
            helper.assertTrue(players.getFirst().getHealth()==14,"point-blank volley must deal exactly six damage once");
            helper.assertTrue(players.get(6).getHealth()==14,"ranged target was not hit by the locked volley");
            for (int i=1;i<6;i++) helper.assertTrue(players.get(i).getHealth()==20,
                    "damage after dodge/cover/teleport/unload/death in scenario " + i + ": " + players.get(i).getHealth());
            helper.assertTrue(neighbour.getPersistentData().getCompoundOrEmpty("worldawakened:reactive_moves")
                    .getCompoundOrEmpty("barbed_volley").getLongOr("ready",0)==0,"nearby source bypassed shared pause");
            for (EnderMan mob : mobs) mob.discard();
            neighbour.discard();
            for (FakePlayer player : players) player.discard();
            System.out.println("WA-VOLLEY PASS point-blank cap, aim lock, sidestep, cover, teleport, unload, death and shared pause");
            helper.succeed();
        });
    }
}
