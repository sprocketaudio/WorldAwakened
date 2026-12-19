package net.sprocketgames.worldawakened.mutator;
import java.util.function.Consumer;
import net.neoforged.fml.common.Mod;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
@Mod("worldawakened")
public class ReactiveGameChecks {
 public ReactiveGameChecks(IEventBus bus) {
  var tests=DeferredRegister.<Consumer<GameTestHelper>>create(Registries.TEST_FUNCTION,"worldawakened");
  tests.register("reactive",()->ReactiveGameChecks::verify); tests.register(bus);
  net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck e)-> { if(ReactiveMoves.replica(e.getEntity())) e.setResult(net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck.Result.SUCCEED); });
 }
 static void verify(GameTestHelper h) {
  var level=h.getLevel(); level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL,true); var center=h.absolutePos(new BlockPos(0,48,0)); level.getWorldBorder().setCenter(center.getX(),center.getZ()); level.getWorldBorder().setSize(1000);
  level.getGameRules().set(GameRules.SPAWN_MOBS,true,level.getServer());
  for(var p:BlockPos.betweenClosed(center.offset(-8,-1,-8),center.offset(8,-1,8)))
   { level.setBlock(p,Blocks.STONE.defaultBlockState(),2); level.setBlock(p.above(4),Blocks.STONE.defaultBlockState(),2); }
  h.runAfterDelay(20,()-> { for(var type:java.util.List.of(EntityType.VINDICATOR,EntityType.EVOKER,EntityType.ZOMBIE)) {
   var parent=type.create(level,EntitySpawnReason.COMMAND); parent.snapTo(center,0,0);
   parent.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_AXE));
   parent.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.IRON_HELMET)); level.addFreshEntity(parent);
   h.assertTrue(MobSummoning.replica(level,parent,.55,.35,1),"direct replica failed for "+type);
   var copies=level.getEntitiesOfClass(Mob.class,parent.getBoundingBox().inflate(8),ReactiveMoves::replica);
   h.assertTrue(copies.size()==1,"Expected 1 copy for "+type+" got "+copies.size());
   for(var copy:copies) {
    h.assertTrue(copy.getType()==type,"species");
    h.assertTrue(copy.getAttributeValue(Attributes.SCALE)<1,"size");
    h.assertTrue(copy.getMaxHealth()<parent.getMaxHealth(),"health");
    h.assertTrue(copy.getMainHandItem().is(Items.IRON_AXE),"axe");
    h.assertTrue(copy.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET),"helmet");
    ReactiveMoves.death(level,copy); copy.discard();
   }
   parent.discard();
  }
  var defender=EntityType.ZOMBIE.create(level,EntitySpawnReason.COMMAND);
defender.snapTo(center,0,0); level.addFreshEntity(defender);
var a=new net.neoforged.neoforge.common.util.FakePlayer(level,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"WA_A")) { @Override public boolean isInvulnerableTo(net.minecraft.server.level.ServerLevel l,net.minecraft.world.damagesource.DamageSource s){return false;} };
var b=new net.neoforged.neoforge.common.util.FakePlayer(level,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"WA_B")) { @Override public boolean isInvulnerableTo(net.minecraft.server.level.ServerLevel l,net.minecraft.world.damagesource.DamageSource s){return false;} };
a.setGameMode(net.minecraft.world.level.GameType.SURVIVAL); b.setGameMode(net.minecraft.world.level.GameType.SURVIVAL); a.getAbilities().invulnerable=false; b.getAbilities().invulnerable=false; a.setHealth(20); b.setHealth(20); a.invulnerableTime=0; b.invulnerableTime=0;
ReactiveMoves.apply(defender,"barbed_guard",new com.google.gson.JsonObject());
ReactiveMoves.melee(level,defender,level.damageSources().playerAttack(a));
h.assertTrue(a.getHealth()==20,"opening hit retaliated");
System.out.println("WA-GUARD "+defender.getPersistentData()+" direct="+level.damageSources().playerAttack(b).isDirect()+" b="+b.isInvulnerableTo(level,level.damageSources().thorns(defender)));
ReactiveMoves.melee(level,defender,level.damageSources().playerAttack(b));
h.assertTrue(b.getHealth()<20,"second player's hit did not retaliate");
var origin=defender.position();
h.assertTrue(ReactiveMoves.ground(level,defender,origin,2,0)!=null,"flat ground rejected");
for(int y=0;y<3;y++)level.setBlock(center.offset(1,y,0),Blocks.STONE.defaultBlockState(),2);
h.assertTrue(ReactiveMoves.ground(level,defender,origin,2,0)==null,"wall failed to block ring");
h.assertTrue(ReactiveMoves.ground(level,defender,origin,0,2)!=null,"overhead deck blocked ground");
for(int y=0;y<3;y++)level.setBlock(center.offset(1,y,0),Blocks.AIR.defaultBlockState(),2);
a.snapTo(center.offset(0,1,2),0,0); b.snapTo(center.offset(0,0,-2),0,0);
a.setHealth(20);b.setHealth(20);a.invulnerableTime=0;b.invulnerableTime=0;
level.addNewPlayer(a);level.addNewPlayer(b);
var caster=new net.minecraft.world.entity.monster.zombie.Zombie(EntityType.ZOMBIE,level) {
 @Override public net.minecraft.world.entity.LivingEntity getTarget(){return b;}
};
caster.snapTo(center,0,0);level.addFreshEntity(caster);
ReactiveMoves.apply(caster,"flaring_ring",com.google.gson.JsonParser.parseString(
 """
 {"warning_ticks":10,"radius":3,"expansion_speed":0.25}
 """).getAsJsonObject());
System.out.println("WA-RING target="+caster.getTarget()+" sight="+caster.hasLineOfSight(b)+" positions="+caster.position()+" "+b.position()+" players="+level.players().size()+" ground="+ReactiveMoves.ground(level,caster,caster.position(),0,-2));
for(int t=0;t<25;t++) ReactiveMoves.tick(level,caster);
System.out.println("WA-RING state="+caster.getPersistentData()+" health="+b.getHealth());
h.assertTrue(a.getHealth()==20,"jumping attacker hit by ground edge");
h.assertTrue(b.getHealth()<20,"grounded attacker not hit by edge");
float after=b.getHealth();
for(int t=0;t<5;t++) ReactiveMoves.tick(level,caster);
h.assertTrue(b.getHealth()==after,"pulse hit player twice");
caster.discard(); defender.discard(); a.discard(); b.discard();
System.out.println("WA-REACTIVE equipped species, two melee attackers and ground blocking PASS"); h.succeed(); });
 }
}
