package net.sprocketgames.worldawakened.mutator;
import java.util.*;
import net.sprocketgames.worldawakened.mutator.WorldAwakenedGlowStyleState.*;
/** Stable sources are retained in storage. Only visible distinct colours participate in a draw. */
public final class GlowColorCycle {
 private GlowColorCycle(){}
 public record Frame(GlowStyleDefinition from,GlowStyleDefinition to,float blend){}
 public static List<GlowStyleDefinition> visible(List<OwnedStyle> entries,boolean occluded) {
  var colors=new LinkedHashMap<Integer,GlowStyleDefinition>();
  entries.stream().sorted(Comparator.comparing(OwnedStyle::source)).forEach(entry->{
   if(!occluded || entry.style().seeThroughWalls()) colors.putIfAbsent(entry.style().colorRgb(),entry.style());
  });
  return List.copyOf(colors.values());
 }
 public static Optional<Frame> sample(List<OwnedStyle> entries,boolean occluded,double ticks,int hold,int transition) {
  var styles=visible(entries,occluded);
  if(styles.isEmpty())return Optional.empty();
  if(styles.size()==1)return Optional.of(new Frame(styles.getFirst(),styles.getFirst(),0));
  int step=Math.max(10,hold)+Math.max(2,transition);
  double phase=((ticks%(step*styles.size()))+step*styles.size())%(step*styles.size());
  int index=(int)(phase/step);
  float t=(float)Math.clamp((phase%step-Math.max(10,hold))/Math.max(2,transition),0,1);
  return Optional.of(new Frame(styles.get(index),styles.get((index+1)%styles.size()),t*t*(3-2*t)));
 }
}
