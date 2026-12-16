package net.sprocketgames.worldawakened.ascension;

import static net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionService.*;
import static net.sprocketgames.worldawakened.data.definition.AscensionOfferMode.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.sprocketgames.worldawakened.data.definition.*;
import net.sprocketgames.worldawakened.progression.WorldAwakenedWorldProgressionSavedData;
import org.junit.jupiter.api.Test;

class WeightedWorldDrawTest {
    @Test void independentInputsStableTagExpansionAndExplicitOrder() {
        var rewards = new LinkedHashMap<Identifier,AscensionRewardDefinition>();
        for (int i=9;i>=0;i--) {
            var reward=mock(AscensionRewardDefinition.class);
            when(reward.id()).thenReturn(Identifier.parse("test:r"+i));
            when(reward.tags()).thenReturn(List.of("cards"));
            when(reward.enabled()).thenReturn(true);
            when(reward.offerWeight()).thenReturn(Optional.of(1.0+i));
            rewards.put(reward.id(),reward);
        }
        var offer=mock(AscensionOfferDefinition.class);
        var level=mock(ServerLevel.class);
        var player=new UUID(1,2);
        var first=new UUID(3,4);
        var second=new UUID(5,6);
        var ids=List.copyOf(rewards.keySet());
        when(offer.candidateRewards()).thenReturn(ids);
        when(offer.offerMode()).thenReturn(EXPLICIT_LIST);
        try (var data=mockStatic(WorldAwakenedWorldProgressionSavedData.class)) {
            assertEquals(ids.subList(0,3),drawCandidates(level,player,offer,resolveOfferPool(offer,rewards),3));
            data.verifyNoInteractions();
            for (var mode : List.of(WEIGHTED_FROM_POOL,WEIGHTED_FROM_TAG_GROUP)) {
                when(offer.offerMode()).thenReturn(mode);
                if (mode==WEIGHTED_FROM_TAG_GROUP) {
                    when(offer.candidateRewards()).thenReturn(List.of());
                    when(offer.candidateRewardTags()).thenReturn(List.of("cards"));
                }
                var pool=resolveOfferPool(offer,rewards);
                assertEquals(pool,resolveOfferPool(offer,rewards.reversed()));
                Set<List<Identifier>> hands=new HashSet<>();
                int worlds=0, players=0;
                for (int i=0;i<16;i++) {
                    when(offer.id()).thenReturn(Identifier.parse("test:offer_"+i));
                    data.when(()->WorldAwakenedWorldProgressionSavedData.ascensionDrawId(level)).thenReturn(first);
                    var hand=drawCandidates(level,player,offer,pool,3);
                    assertEquals(3,new HashSet<>(hand).size());
                    hands.add(hand);
                    if (!hand.equals(drawCandidates(level,new UUID(7,8),offer,pool,3))) players++;
                    data.when(()->WorldAwakenedWorldProgressionSavedData.ascensionDrawId(level)).thenReturn(second);
                    if (!hand.equals(drawCandidates(level,player,offer,pool,3))) worlds++;
                    data.when(()->WorldAwakenedWorldProgressionSavedData.ascensionDrawId(level)).thenReturn(first);
                    assertEquals(hand,drawCandidates(level,player,offer,pool,3));
                }
                assertTrue(worlds>0 && players>0 && hands.size()>1);
            }
        }
    }
}
