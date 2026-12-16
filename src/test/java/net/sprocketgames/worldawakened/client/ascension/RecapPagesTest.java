package net.sprocketgames.worldawakened.client.ascension;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class RecapPagesTest {
    @Test void wrappedRowsAppearOnceWithoutClippingAtDifferentHeights() {
        for (int height : new int[]{134,168,246,420}) {
            var pages=new RecapPages(height);
            int[] rows=new int[120];
            int y=48;
            for(int i=0;i<rows.length;i++) {
                rows[i]=y;
                pages.row(y,i==0?18:12);
                y+=i%4==0?24:12;
            }
            assertTrue(pages.count()>1);
            for(int i=0;i<rows.length;i++) {
                int matches=0;
                for(int p=0;p<pages.count();p++) {
                    if(rows[i]>=pages.start(p) && rows[i]<pages.end(p)) {
                        assertTrue(rows[i]-pages.start(p)+(i==0?18:12)<=height);
                        matches++;
                    }
                }
                assertEquals(1,matches);
            }
        }
    }

    @Test void exactFitDoesNotAddAnEmptyPage() {
        var pages=new RecapPages(120);
        pages.row(108,12);
        assertEquals(1,pages.count());
        pages.row(126,12);
        assertEquals(126,pages.start(1));
    }
}
