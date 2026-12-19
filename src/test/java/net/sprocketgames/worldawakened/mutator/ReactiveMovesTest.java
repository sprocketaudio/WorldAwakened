package net.sprocketgames.worldawakened.mutator;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ReactiveMovesTest {
 @Test void rejectsUnreadableRingParameters() {
  for(String raw:new String[]{"{\"expansion_speed\":0}","{\"expansion_speed\":0.5}",
    "{\"thickness\":2}","{\"warning_ticks\":1}","{\"radius\":-1}","{\"speed\":0.1}"})
   assertTrue(ReactiveMoves.validate("flaring_ring",JsonParser.parseString(raw).getAsJsonObject()).isPresent(),raw);
  assertTrue(ReactiveMoves.validate("flaring_ring",JsonParser.parseString("""
   {"warning_ticks":30,"expansion_speed":0.15,"radius":5,"thickness":0.3,"damage":6,"cooldown_ticks":100,"shared_pause_ticks":60}
   """).getAsJsonObject()).isEmpty());
 }
 @Test void replicaChanceAndCountAreBounded() {
  for(String raw:new String[]{"{\"mutation_chance\":-1}","{\"mutation_chance\":2}","{\"copy_count\":2.5}","{\"size\":0}"})
   assertTrue(ReactiveMoves.validate("replication",JsonParser.parseString(raw).getAsJsonObject()).isPresent());
 }
}
