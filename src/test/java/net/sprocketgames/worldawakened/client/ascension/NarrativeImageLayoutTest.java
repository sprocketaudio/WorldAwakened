package net.sprocketgames.worldawakened.client.ascension;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class NarrativeImageLayoutTest {
    @Test void fitsArtworkToTheViewportAndPreservesItsProportions() {
        assertEquals(new NarrativeScreen.ImageSize(40,40),
                NarrativeScreen.ImageSize.fit(256,256,40,380,200));
        assertEquals(new NarrativeScreen.ImageSize(384,216),
                NarrativeScreen.ImageSize.fit(1920,1080,384,460,250));
        assertEquals(new NarrativeScreen.ImageSize(160,90),
                NarrativeScreen.ImageSize.fit(1920,1080,384,280,90));
        assertEquals(new NarrativeScreen.ImageSize(80,160),
                NarrativeScreen.ImageSize.fit(300,600,384,280,160));
    }
}
