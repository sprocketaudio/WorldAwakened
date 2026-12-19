package net.sprocketgames.worldawakened.client.render;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class GlowPrecedenceTest {
    @Test void mutationWinsThroughoutDetectionAndPulse() {
        for (int pulse : new int[]{0xff0088aa, 0xff00bbdd}) {
            assertEquals(pulse, WorldAwakenedClientGlowStyleService.preferredOutline(pulse, 0xffff6262));
            assertEquals(pulse, WorldAwakenedClientGlowStyleService.preferredOutline(pulse, 0));
        }
    }

    @Test void missingOrOccludedStyleFallsBackToAuthorizedDetection() {
        assertEquals(0xffff6262, WorldAwakenedClientGlowStyleService.preferredOutline(0, 0xffff6262));
        assertEquals(0, WorldAwakenedClientGlowStyleService.preferredOutline(0, 0));
    }
}
