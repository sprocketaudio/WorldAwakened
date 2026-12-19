package net.sprocketgames.worldawakened.mutator;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import net.sprocketgames.worldawakened.mutator.WorldAwakenedGlowStyleState.*;
class GlowColorCycleTest {
 static GlowStyleDefinition style(int rgb,boolean walls) {return new GlowStyleDefinition(rgb,1,walls,true,1,.12f);}
 @Test void saveReloadRetainsSourcesAndRemoval() {
  var tag=new CompoundTag();
  WorldAwakenedGlowStyleState.write(tag,"test:red/0",style(0xff0000,false));
  WorldAwakenedGlowStyleState.write(tag,"test:blue/0",style(0x0000ff,true));
  var loaded=tag.copy();
  assertEquals(2,WorldAwakenedGlowStyleState.readAll(loaded).size());
  WorldAwakenedGlowStyleState.setSuppressed(loaded,"test:red/0",true);
  assertEquals(1,WorldAwakenedGlowStyleState.readAll(loaded).size());
  WorldAwakenedGlowStyleState.setSuppressed(loaded,"test:red/0",false);
  assertEquals(2,WorldAwakenedGlowStyleState.readAll(loaded).size());
  WorldAwakenedGlowStyleState.remove(loaded,"test:red/0");
  assertEquals(1,WorldAwakenedGlowStyleState.readAll(loaded).size());
  assertEquals(0x0000ff,WorldAwakenedGlowStyleState.read(loaded).orElseThrow().colorRgb());
  WorldAwakenedGlowStyleState.clear(loaded);
  assertTrue(WorldAwakenedGlowStyleState.readAll(loaded).isEmpty());
 }
 @Test void stableOrderingDedupAndWallFiltering() {
  var red=new OwnedStyle("a",style(0xff0000,false));
  var same=new OwnedStyle("b",style(0xff0000,true));
  var blue=new OwnedStyle("c",style(0x0000ff,true));
  var entries=List.of(blue,same,red);
  assertEquals(2,GlowColorCycle.visible(entries,false).size());
  assertEquals(2,GlowColorCycle.visible(entries,true).size());
  var behind=GlowColorCycle.sample(entries,true,23,20,5).orElseThrow();
  assertTrue(behind.from().seeThroughWalls());
  assertTrue(behind.to().seeThroughWalls());
  assertEquals(GlowColorCycle.sample(entries,false,23,20,5),GlowColorCycle.sample(List.of(red,blue,same),false,23,20,5));
 }
 @Test void oneColourIsSteadyAndTwoHoldThenBlend() {
  var red=new OwnedStyle("a",style(0xff0000,false));
  var blue=new OwnedStyle("b",style(0x0000ff,true));
  for(int tick=0;tick<100;tick++) {
   var single=GlowColorCycle.sample(List.of(red),false,tick,20,5).orElseThrow();
   assertEquals(single.from(),single.to()); assertEquals(0,single.blend());
  }
  assertTrue(GlowColorCycle.sample(List.of(red),true,0,20,5).isEmpty());
  assertEquals(0,GlowColorCycle.sample(List.of(red,blue),false,19,20,5).orElseThrow().blend());
  var transition=GlowColorCycle.sample(List.of(red,blue),false,22.5,20,5).orElseThrow();
  assertEquals(.5f,transition.blend(),.0001);
  assertEquals(blue.style(),GlowColorCycle.sample(List.of(red,blue),false,25,20,5).orElseThrow().from());
 }
 @Test void currentResolvedComponentsRestoreAllOwnedColours() {
  var tag=new CompoundTag();var list=new net.minecraft.nbt.ListTag();
  for(String source:List.of("test:a","test:b")) {
   var entry=new CompoundTag();
   entry.putString("source",source);entry.putString("type","worldawakened:glow_style");
   entry.putString("parameters",source.equals("test:a")?"{\"color\":\"#ff0000\"}":"{\"color\":\"#0000ff\"}");
   list.add(entry);
  }
  tag.put(WorldAwakenedMutationProvenance.WA_MUTATION_RESOLVED_COMPONENTS,list);
  assertEquals(2,WorldAwakenedGlowStyleState.readAll(tag.copy()).size());
 }
 @Test void retiredSingleValueCannotOverrideNewSources() {
  var tag=new CompoundTag();var obsolete=new CompoundTag();obsolete.putInt("color_rgb",0x123456);
  tag.put(WorldAwakenedGlowStyleState.WA_GLOW_STYLE,obsolete);
  assertTrue(WorldAwakenedGlowStyleState.readAll(tag).isEmpty());
 }
}
