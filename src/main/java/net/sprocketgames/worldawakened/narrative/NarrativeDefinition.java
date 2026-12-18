package net.sprocketgames.worldawakened.narrative;

import com.google.gson.*;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.sprocketgames.worldawakened.ascension.AscensionPresentation;
import net.sprocketgames.worldawakened.ascension.AscensionThemeId;
import net.sprocketgames.worldawakened.data.codec.WorldAwakenedJsonCodecs;
import net.sprocketgames.worldawakened.data.definition.WorldAwakenedDataDefinition;

/** Only bounded, validated presentation data crosses the network. No executable text events. */
public record NarrativeDefinition(int schemaVersion, Identifier id, boolean enabled, Component name,
        String theme, int priority, boolean automatic, boolean allowWhileAscensionPending, int delay, boolean archive, boolean replay,
        boolean repeatable, String audience, Identifier stage, Component dismiss, List<Page> pages,
        String json) implements WorldAwakenedDataDefinition {
    public record Page(Component title, Component subtitle, Component speaker, List<Line> lines,
            String image, int imageSize, String sound, int dim, boolean artwork, boolean panel, boolean particles,
            int fade, int advance, List<Integer> pulses) {}
    public record Line(Component text, String reveal, int speed, int delay, boolean emphasis, String sound) {}
    public static final Codec<NarrativeDefinition> CODEC = WorldAwakenedJsonCodecs.JSON_OBJECT.comapFlatMap(
            obj -> {
                try { return DataResult.success(parse(obj)); }
                catch (RuntimeException e) { return DataResult.error(() -> "Narrative: " + e.getMessage()); }
            }, value -> JsonParser.parseString(value.json()).getAsJsonObject());

    public static NarrativeDefinition parse(JsonObject obj) {
        keys(obj,"schema_version id enabled display_name theme priority presentation allow_while_ascension_pending delay_ms archive replay repeat_policy audience on_stage dismiss pages");
        String json = obj.toString();
        require(json.length() <= 48000, "Definition exceeds 48000 characters");
        Identifier id = identifier(string(obj,"id",""));
        if (obj.has("display_name")) require(obj.get("display_name").toString().length()<=1024,"Archive name too long");
        String theme = string(obj,"theme","");
        require(theme.isEmpty() || AscensionThemeId.valid(theme),"Invalid theme");
        List<Page> pages = new ArrayList<>();
        for (var value : array(obj,"pages",16)) {
            var page = value.getAsJsonObject();
            keys(page,"title subtitle speaker lines image image_size sound dim artwork panel particles fade_ms advance_ms pulses_ms");
            var lines = new ArrayList<Line>();
            if (page.has("lines")) for (var entry : array(page,"lines",64)) {
                JsonObject line = entry.isJsonObject() && entry.getAsJsonObject().has("content") ? entry.getAsJsonObject() : new JsonObject();
                keys(line,"content reveal speed_ms delay_ms emphasis sound");
                Component body = text(line.has("content") ? line.get("content") : entry);
                lines.add(new Line(body,choice(line,"reveal","fade","instant","typewriter"),
                        number(line,"speed_ms",36,5,200),number(line,"delay_ms",200,0,10000),
                        bool(line,"emphasis",false),sound(line)));
            }
            String image = string(page,"image","");
            if (!image.isEmpty()) require(identifier(image).getPath().endsWith(".png"),"Image must be a PNG");
            require(page.has("title") || !lines.isEmpty() || !image.isEmpty(),"Page needs a title, lines or an image");
            int imageSize = number(page,"image_size",40,16,512);
            List<Integer> pulses = new ArrayList<>();
            if (page.has("pulses_ms")) for (var pulse : array(page,"pulses_ms",32)) {
                int time = integer(pulse,0,30000);
                require(pulses.isEmpty() || time >= pulses.getLast()+250,"Space pulses at least 250ms apart");
                pulses.add(time);
            }
            pages.add(new Page(optional(page,"title"),optional(page,"subtitle"),optional(page,"speaker"),List.copyOf(lines),
                    image,imageSize,sound(page),number(page,"dim",80,0,100),bool(page,"artwork",true),bool(page,"panel",true),
                    bool(page,"particles",true),number(page,"fade_ms",450,0,3000),
                    number(page,"advance_ms",0,0,60000),List.copyOf(pulses)));
        }
        return new NarrativeDefinition(number(obj,"schema_version",1,1,1),id,bool(obj,"enabled",true),
                obj.has("display_name") ? text(obj.get("display_name")) : Component.literal(id.getPath().replace('_',' ')),
                theme,number(obj,"priority",0,-10000,10000),choice(obj,"presentation","automatic","manual").equals("automatic"),
                bool(obj,"allow_while_ascension_pending",false),number(obj,"delay_ms",1000,0,600000),bool(obj,"archive",true),bool(obj,"replay",true),
                choice(obj,"repeat_policy","once_per_player","repeatable").equals("repeatable"),
                choice(obj,"audience","player","progression_group","server"),
                obj.has("on_stage") ? identifier(string(obj,"on_stage","")) : null,
                obj.has("dismiss") ? text(obj.get("dismiss")) : Component.translatable("gui.done"),List.copyOf(pages),json);
    }

    private static Component optional(JsonObject o,String key) {
        return o.has(key) ? text(o.get(key)) : Component.empty();
    }

    public static Component text(JsonElement value) {
        require(value != null && (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                || value.isJsonObject() && (value.getAsJsonObject().has("text") || value.getAsJsonObject().has("translate"))),
                "Expected text or a translation component");
        // A dedicated server may have none of the client language resources.
        String fallback = value.isJsonObject() ? string(value.getAsJsonObject(),"translate","") : "";
        var component = AscensionPresentation.component(value,fallback).copy();
        require(!component.getString().isBlank(),"Empty text");
        if (value.isJsonObject()) {
            var o = value.getAsJsonObject();
            var style = component.getStyle().withBold(bool(o,"bold",false)).withItalic(bool(o,"italic",false));
            if (o.has("color")) style = style.withColor(net.minecraft.network.chat.TextColor.parseColor(string(o,"color","")).getOrThrow());
            component.setStyle(style);
        }
        return component;
    }

    private static String sound(JsonObject obj) {
        String s = string(obj,"sound","");
        if (!s.isEmpty() && !Set.of("open","reveal","select","confirm","success","change","hover").contains(s)) identifier(s);
        return s;
    }

    public static Identifier identifier(String s) {
        require(s.contains(":") && s.length()<=256 && Identifier.tryParse(s)!=null && !s.contains(".."),"Invalid namespaced ID "+s);
        return Identifier.parse(s);
    }

    public static void keys(JsonObject o,String allowed) {
        var names = Arrays.asList(allowed.split(" "));
        for (var k:o.keySet()) require(names.contains(k),"Unknown field "+k);
    }

    private static JsonArray array(JsonObject o,String key,int limit) {
        require(o.has(key) && o.get(key).isJsonArray(), "Expected array "+key);
        var a = o.getAsJsonArray(key);
        require(!a.isEmpty() && a.size()<=limit,key+" needs 1 to "+limit+" entries");
        return a;
    }

    private static String choice(JsonObject o,String key,String initial,String... more) {
        String v=string(o,key,initial);
        require(initial.equals(v)||Arrays.asList(more).contains(v),"Invalid "+key);
        return v;
    }

    public static String string(JsonObject o,String key,String fallback) {
        if (!o.has(key)) return fallback;
        require(o.getAsJsonPrimitive(key).isString(),"Expected string "+key);
        return o.get(key).getAsString();
    }

    public static boolean bool(JsonObject o,String key,boolean fallback) {
        if (!o.has(key)) return fallback;
        require(o.getAsJsonPrimitive(key).isBoolean(),"Expected boolean "+key);
        return o.get(key).getAsBoolean();
    }

    public static int number(JsonObject o,String key,int fallback,int min,int max) {
        return o.has(key) ? integer(o.get(key),min,max) : fallback;
    }

    private static int integer(JsonElement v,int min,int max) {
        require(v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber(),"Expected integer");
        int value=v.getAsBigDecimal().intValueExact();
        require(value>=min && value<=max,"Expected "+min+" to "+max);
        return value;
    }

    private static void require(boolean valid,String message) {
        if (!valid) throw new IllegalArgumentException(message);
    }
}
