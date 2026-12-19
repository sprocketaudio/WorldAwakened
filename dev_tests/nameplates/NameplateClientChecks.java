package net.sprocketgames.worldawakened.mutator;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.sprocketgames.worldawakened.client.render.MutationNameplates;
import net.sprocketgames.worldawakened.config.WorldAwakenedClientConfig;

/** Controlled real-client verification, kept out of the production JAR. */
@Mod(value="worldawakened",dist=Dist.CLIENT)
public class NameplateClientChecks {
    private static final String WORLD = "WA-Port-1797361855846";
    private static final String MARKER = "wa_nameplate_test";
    private int step, wait, ticks;
    private boolean jade;
    private final Map<String,UUID> identities = new HashMap<>();

    public NameplateClientChecks() { NeoForge.EVENT_BUS.addListener(this::tick); }
    private void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isGameLoadFinished()) return;
        if (++ticks>3000) throw new IllegalStateException("Nameplate fixture timeout at " + step);
        if (wait-- >0 || mc.getOverlay()!=null) return;
        if ((step==0 || step==17) && mc.screen instanceof TitleScreen) {
            mc.createWorldOpenFlows().openWorld(WORLD, mc::stop); step++; return;
        }
        if (mc.screen instanceof net.minecraft.client.gui.screens.BackupConfirmScreen screen) {
            for (var child : screen.children()) if (child instanceof AbstractWidget button && button.getMessage().getString().equals(
                    Component.translatable("selectWorld.backupJoinSkipButton").getString())) {
                var click=new MouseButtonEvent(button.getX()+4,button.getY()+4,new MouseButtonInfo(0,0));
                screen.mouseClicked(click,false); screen.mouseReleased(click); return;
            }
        }
        if (mc.player==null || mc.screen!=null || mc.player.tickCount<25) return;
        if (step==1) {
            jade=WorldAwakenedClientConfig.SHOW_AFFIX_NAMES.get();
            WorldAwakenedClientConfig.MUTATION_NAMEPLATES.set(true);
            WorldAwakenedClientConfig.MUTATION_NAMEPLATE_DISTANCE.set(12D);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.getSingleplayerServer().execute(()->setup(mc)); step=2; wait=25; return;
        }
        if (step==18) {
            for (String name : List.of("Authored","Generated","Replica")) {
                Entity entity=find(mc,name);
                check(entity.getUUID().equals(identities.get(name)),"identity changed after reload: "+name);
                check(MutationNameplates.owns(entity),"missing ownership after reload: "+name);
                check(!entity.isCustomNameVisible(),"saved always-visible flag survived load: "+name);
                check(shown(mc,entity),"nearby reloaded name hidden: "+name);
            }
            check(WorldAwakenedClientConfig.SHOW_AFFIX_NAMES.get()==jade,"Jade setting changed");
            System.out.println("WA-NAMEPLATE PASS nearby authored/generated/replica, walls, floors, camera, boundaries, disabled, foreign, crowd and save reload");
            shot(mc,"reloaded"); mc.disconnectWithSavingScreen(); mc.stop(); step=100; return;
        }
        if (step==2) {
            for (String name:List.of("Authored","Generated","Replica","Ordinary")) {
                Entity entity=find(mc,name); identities.put(name,entity.getUUID());
                check(shown(mc,entity),"nearby visible name missing: "+name);
            }
            shot(mc,"nearby"); server(mc,level->wall(level,true)); step++; return;
        }
        if (step==3) {
            hidden(mc,"wall"); check(shown(mc,find(mc,"Ordinary")),"ordinary name was filtered");
            shot(mc,"wall"); server(mc,level->{ wall(level,false); floor(level,true); player(mc).teleportTo(.5,-54,.5); }); step++; return;
        }
        if (step==4) {
            mc.player.setXRot(60); hidden(mc,"floor"); shot(mc,"floor");
            server(mc,level->{ floor(level,false); player(mc).teleportTo(.5,-60,-3.5); });
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); step++; return;
        }
        if (step==5) {
            Entity mob=find(mc,"Generated");
            check(mc.player.distanceToSqr(mob)<144,"player was not inside range");
            check(mc.gameRenderer.getMainCamera().position().distanceToSqr(mob.position())>144,"camera was not outside range");
            check(!shown(mc,mob),"distance used player instead of camera");
            mc.options.setCameraType(CameraType.FIRST_PERSON); mc.player.setXRot(0);
            distance(mc,11.95); step++; return;
        }
        if (step==6) { check(shown(mc,find(mc,"Generated")),"inside boundary hidden"); distance(mc,12.05); step++; return; }
        if (step==7) { check(!shown(mc,find(mc,"Generated")),"outside boundary visible");
            WorldAwakenedClientConfig.MUTATION_NAMEPLATES.set(false); server(mc,level->player(mc).teleportTo(.5,-60,.5)); step++; return; }
        if (step==8) { hidden(mc,"disabled"); check(shown(mc,find(mc,"Ordinary")),"ordinary name toggle changed");
            WorldAwakenedClientConfig.MUTATION_NAMEPLATES.set(true);
            server(mc,level->{for(int i=0;i<96;i++) spawn(level,"Crowd"+i,(i%12-5.5)*.5,-60,4+(i/12)*.5,true);}); step++; wait=25; return; }
        if (step==9) {
            List<Entity> crowd=new ArrayList<>();
            for(Entity entity:mc.level.entitiesForRendering()) if(entity.getName().getString().startsWith("Crowd")) crowd.add(entity);
            check(crowd.size()==96,"crowd count "+crowd.size());
            MutationNameplates.frame(null); long start=System.nanoTime();
            for(int repeat=0;repeat<20;repeat++) for(Entity entity:crowd) {
                EntityRenderState state=new EntityRenderState(); state.partialTick=1; MutationNameplates.apply(entity,state);
            }
            long elapsed=System.nanoTime()-start;
            System.out.println("WA-NAMEPLATE PERF mobs="+crowd.size()+" checks=1920 elapsed_ms="+elapsed/1_000_000D+" rays="+MutationNameplates.raysThisFrame());
            check(MutationNameplates.raysThisFrame()<=128,"ray budget exceeded"); shot(mc,"crowd");
            server(mc,level->{
                for(Mob mob:level.getEntitiesOfClass(Mob.class,new net.minecraft.world.phys.AABB(-20,-64,-20,20,-40,24)))
                    if(mob.getPersistentData().getBooleanOr(MARKER,false)) {
                        if(mob.getName().getString().startsWith("Crowd")) mob.discard();
                        else if(WorldAwakenedMutationProvenance.hasMutations(mob.getPersistentData())) mob.setCustomNameVisible(true);
                    }
            }); step=16; return;
        }
        if (step==16) { mc.disconnectWithSavingScreen(); mc.setScreen(new TitleScreen()); step=17; wait=20; }
    }

    private void setup(Minecraft mc) {
        ServerLevel level=player(mc).level();
        for(Mob mob:level.getEntitiesOfClass(Mob.class,new net.minecraft.world.phys.AABB(-30,-65,-20,30,-40,30))) mob.discard();
        for(BlockPos pos:BlockPos.betweenClosed(new BlockPos(-20,-61,-12),new BlockPos(20,-52,22)))
            level.setBlock(pos,pos.getY()==-61?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),2);
        player(mc).teleportTo(.5,-60,.5); player(mc).setYRot(0); player(mc).setXRot(0);
        spawn(level,"Authored",-3,-60,6,true);
        Mob generated=spawn(level,"Generated",.5,-60,6,true);
        generated.getPersistentData().putString(WorldAwakenedMutationProvenance.WA_MUTATION_GENERATION_SOURCE,"generated");
        Mob replica=spawn(level,"Replica",3,-60,6,true);
        replica.getPersistentData().putBoolean("worldawakened:replica",true);
        replica.getAttribute(Attributes.SCALE).setBaseValue(.55);
        spawn(level,"Ordinary",-5,-60,6,false);
    }
    private static Mob spawn(ServerLevel level,String name,double x,double y,double z,boolean mutated) {
        Mob mob=EntityType.ZOMBIE.create(level,EntitySpawnReason.COMMAND);
        mob.setNoAi(true); mob.setPersistenceRequired(); mob.snapTo(x,y,z,180,0);
        mob.setCustomName(Component.literal(name)); mob.setCustomNameVisible(true);
        mob.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.IRON_HELMET));
        var tag=mob.getPersistentData(); tag.putBoolean(MARKER,true);
        WorldAwakenedMutationProvenance.markPipelineProcessed(tag);
        if(mutated) {
            ListTag ids=new ListTag(); ids.add(StringTag.valueOf("test:nameplate"));
            tag.put(WorldAwakenedMutationProvenance.WA_MUTATION_IDS,ids);
            WorldAwakenedGlowStyleState.write(tag,new WorldAwakenedGlowStyleState.GlowStyleDefinition(0x66ffff,1,true,false,1,.1F));
        }
        level.addFreshEntity(mob); return mob;
    }
    private static net.minecraft.server.level.ServerPlayer player(Minecraft mc) { return mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst(); }
    private void server(Minecraft mc,java.util.function.Consumer<ServerLevel> action) { mc.getSingleplayerServer().execute(()->action.accept(player(mc).level())); wait=10; }
    private void distance(Minecraft mc,double distance) { server(mc,level->{ double eye=player(mc).getEyeHeight(); player(mc).teleportTo(.5,-60,6-Math.sqrt(distance*distance-eye*eye)); }); }
    private static void wall(ServerLevel level,boolean on) { for(BlockPos pos:BlockPos.betweenClosed(new BlockPos(-7,-60,3),new BlockPos(7,-55,3))) level.setBlock(pos,on?Blocks.STONE_BRICKS.defaultBlockState():Blocks.AIR.defaultBlockState(),2); }
    private static void floor(ServerLevel level,boolean on) { for(BlockPos pos:BlockPos.betweenClosed(new BlockPos(-7,-57,-2),new BlockPos(7,-57,10))) level.setBlock(pos,on?Blocks.STONE_BRICKS.defaultBlockState():Blocks.AIR.defaultBlockState(),2); }
    private static Entity find(Minecraft mc,String name) { for(Entity entity:mc.level.entitiesForRendering()) if(entity.getName().getString().equals(name)) return entity; throw new IllegalStateException("missing "+name); }
    @SuppressWarnings({"rawtypes","unchecked"}) private static boolean shown(Minecraft mc,Entity entity) {
        EntityRenderer renderer=mc.getEntityRenderDispatcher().getRenderer(entity);
        EntityRenderState state=renderer.createRenderState(entity,1F);
        return state.nameTag!=null;
    }
    private static void hidden(Minecraft mc,String why) { for(String name:List.of("Authored","Generated","Replica")) check(!shown(mc,find(mc,name)),why+" did not hide "+name); }
    private static void check(boolean value,String message) { if(!value) throw new IllegalStateException("WA-NAMEPLATE FAIL "+message); }
    private static void shot(Minecraft mc,String name) { Screenshot.grab(mc.gameDirectory,"nameplates-"+name+".png",mc.getMainRenderTarget(),1,c->{}); }
}
