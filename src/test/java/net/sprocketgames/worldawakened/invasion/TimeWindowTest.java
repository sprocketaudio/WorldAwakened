package net.sprocketgames.worldawakened.invasion;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class TimeWindowTest {
    @Test void inclusiveAndWrappedWindows() {
        assertFalse(TimeWindow.contains(12999,13000,23000));
        assertTrue(TimeWindow.contains(13000,13000,23000));
        assertTrue(TimeWindow.contains(23000,13000,23000));
        assertFalse(TimeWindow.contains(23001,13000,23000));
        assertTrue(TimeWindow.contains(23999,22000,2000));
        assertTrue(TimeWindow.contains(0,22000,2000));
        assertFalse(TimeWindow.contains(6000,22000,2000));
        assertFalse(TimeWindow.contains(-1,22000,2000));
    }

    @Test void requiresAtLeastOneValidClockBound() {
        assertTrue(valid("{'min':13000}"));
        assertTrue(valid("{'max':0}"));
        assertTrue(valid("{'min':23000,'max':120}"));
        assertFalse(valid("{}"));
        assertFalse(valid("{'min':0,'max':24000}"));
        assertFalse(valid("{'min':-1}"));
        assertFalse(valid("{'max':10.5}"));
        assertFalse(valid("{'min':'13000'}"));
    }

    private boolean valid(String json) {
        return TimeWindow.valid(JsonParser.parseString(json).getAsJsonObject());
    }
}
