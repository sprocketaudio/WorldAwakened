package net.sprocketgames.worldawakened.invasion;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Inclusive Minecraft clock interval. An interval crossing tick zero wraps at dawn. */
public final class TimeWindow {
    private TimeWindow() {}

    public static boolean valid(JsonObject parameters) {
        return (parameters.has("min") || parameters.has("max"))
                && (!parameters.has("min") || validTick(parameters.get("min")))
                && (!parameters.has("max") || validTick(parameters.get("max")));
    }

    private static boolean validTick(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return false;
        double n = value.getAsDouble();
        return n >= 0 && n < 24000 && n == Math.rint(n);
    }

    static boolean contains(int tick, int min, int max) {
        if (tick < 0 || tick >= 24000 || min < 0 || max < 0 || min >= 24000 || max >= 24000) return false;
        return min <= max ? tick >= min && tick <= max : tick >= min || tick <= max;
    }
}
