package net.sprocketgames.worldawakened.client.ascension;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.sprocketgames.worldawakened.ascension.AscensionThemeId;
import net.minecraft.sounds.SoundEvent;
import net.sprocketgames.worldawakened.client.ascension.AscensionTheme.*;

/** Parses an already inherited theme. No resource lookups or JSON access are needed while drawing. */
final class ThemeReader {
    private static final Set<String> SLOTS = Set.of("background", "overlay", "vignette", "card", "trim",
            "border", "frame", "halo", "fallback", "heading", "divider", "marker", "button", "spark", "focus",
            "journal_button_glow", "journal_icon", "journal_unread", "journal_pending", "journal_panel", "journal_banner");
    private static final Set<String> STAGES = Set.of("background", "heading", "reveal", "controls", "hover",
            "select", "depart", "ascend", "completion", "exit");
    private static final Set<String> STATES = Set.of("normal", "hovered", "selected", "disabled", "confirmed", "pressed");
    private static final Set<String> CUES = Set.of("open", "reveal", "hover", "select", "change", "confirm", "success");
    private static final Set<String> LABELS = Set.of("available", "queued", "heading", "confirm", "later",
            "complete", "waiting", "details", "back", "replay", "recap", "current", "bestiary", "prev", "next", "skip", "continue", "position", "range");
    private final Predicate<Identifier> exists;
    private final Predicate<Identifier> sound;

    ThemeReader(Predicate<Identifier> exists, Predicate<Identifier> sound) {
        this.exists = exists;
        this.sound = sound;
    }

    AscensionTheme read(String id, JsonObject root) {
        keys(root, Set.of("parent","textures","colors","layout","text","ambient","states","rarities","animations","sounds","labels","reader","pressure_hud"));
        JsonObject l = object(root, "layout");
        keys(l,Set.of("width","height","gap","padding","columns","footer_gap","icon","frame","icon_offset","ornament","button_height"));
        Layout layout = new Layout(integer(l,"width",148,112,260), integer(l,"height",200,160,340),
                integer(l,"gap",12,4,40), integer(l,"padding",12,6,24), integer(l,"columns",5,1,8),
                integer(l,"footer_gap",10,4,24), integer(l,"icon",32,16,64), integer(l,"frame",64,36,96),
                integer(l,"icon_offset",0,-8,12), integer(l,"ornament",76,0,128), integer(l,"button_height",24,19,32));
        JsonObject t = object(root, "text");
        keys(t,Set.of("font","shadow","alignment","heading_scale","name_scale","body_scale"));
        Identifier font = identifier(string(t,"font","minecraft:default"));
        if (!font.toString().equals("minecraft:default")) asset(font.withPath(path -> "font/" + path + ".json"));
        Typography text = new Typography(new FontDescription.Resource(font), bool(t,"shadow",true),
                enumeration(Alignment.class, string(t,"alignment","center")), number(t,"heading_scale",1.6f,1,2.5f),
                number(t,"name_scale",1.15f,1,1.6f), number(t,"body_scale",1,1,1.3f));
        JsonObject a = object(root,"ambient");
        keys(a,Set.of("darkness","opacity","vignette","overlay","particles","drift","pulse","bob","highlight","burst","period"));
        Ambient ambient = new Ambient(number(a,"darkness",0.78f,0,1), number(a,"opacity",1,0,1),
                number(a,"vignette",0.85f,0,1), number(a,"overlay",0.3f,0,1), integer(a,"particles",0,0,64),
                number(a,"drift",0,0,32), number(a,"pulse",0,0,1), number(a,"bob",0,0,3),
                number(a,"highlight",0,0,1), integer(a,"burst",0,0,64), integer(a,"period",5200,1200,30000));
        JsonObject r = object(root,"reader");
        keys(r,Set.of("width","scale","fade","hold","period","intensity"));
        Reader reader = new Reader(integer(r,"width",360,160,800), number(r,"scale",1.2f,1,1.6f),
                integer(r,"fade",400,0,3000), integer(r,"hold",1800,0,15000),
                integer(r,"period",3400,1600,30000), number(r,"intensity",.8f,0,1));
        JsonObject c = object(root, "colors");
        Map<String,Integer> colors = new HashMap<>();
        Map.ofEntries(Map.entry("journal_unread",0xffce45), Map.entry("journal_pending",0xd197ff),
                Map.entry("narrative",0xeee6d5), Map.entry("flavour",0xc3bada),
                Map.entry("background",0x070912), Map.entry("heading",0xffda8a), Map.entry("title",0xfff2cd),
                Map.entry("name",0xfff0cd), Map.entry("description",0xe0d7c5), Map.entry("positive",0x98edbc),
                Map.entry("negative",0xff9988), Map.entry("neutral",0xe6e5fc), Map.entry("accent",0xe6b969),
                Map.entry("button",0xffedc1), Map.entry("focus",0xffeb9c), Map.entry("particle",0xffd68d))
                .forEach((key, value) -> colors.put(key, color(c,key,value)));
        colors.put("journal_bonus",color(c,"journal_bonus",colors.get("description")));
        keys(c,colors.keySet());
        Map<String,Motion> animations = new HashMap<>();
        JsonObject animationsJson = object(root,"animations");
        keys(animationsJson,STAGES);
        for (String stage : STAGES) {
            JsonObject m = object(animationsJson,stage);
            keys(m,Set.of("styles","duration","delay","stagger","distance","scale","opacity","easing","direction"));
            EnumSet<Style> styles = EnumSet.noneOf(Style.class);
            if (m.has("styles")) {
                for (JsonElement element : m.getAsJsonArray("styles")) styles.add(enumeration(Style.class,element.getAsString()));
            }
            animations.put(stage, new Motion(Set.copyOf(styles), integer(m,"duration",0,0,3000),
                    integer(m,"delay",0,0,3000), integer(m,"stagger",0,0,250), number(m,"distance",0,0,100),
                    number(m,"scale",1,0.6f,1.25f), number(m,"opacity",0,0,1),
                    enumeration(Easing.class, string(m,"easing","out")), enumeration(Direction.class,string(m,"direction","up"))));
        }
        Map<String,Cue> sounds = new HashMap<>();
        JsonObject soundsJson = object(root,"sounds");
        keys(soundsJson,CUES);
        for (String key : soundsJson.keySet()) sounds.put(key,cue(object(soundsJson,key)));
        Map<String,String> labels = new HashMap<>();
        JsonObject labelsJson = object(root,"labels");
        keys(labelsJson,LABELS);
        for (String key : labelsJson.keySet()) {
            String value = string(labelsJson,key,"");
            if (!value.matches("[a-zA-Z0-9_.:/-]{1,200}")) throw invalid("translation key", value);
            labels.put(key,value);
        }
        JsonObject states = object(root,"states");
        keys(states,STATES);
        return new AscensionTheme(id, textures(object(root,"textures")), Map.copyOf(colors), layout,
                text,ambient,treatments(states,false),treatments(object(root,"rarities"),true),
                Map.copyOf(animations),Map.copyOf(sounds),Map.copyOf(labels),reader,hud(object(root,"pressure_hud"),text,colors));
    }

    private Map<String,Treatment> treatments(JsonObject source, boolean rarity) {
        Map<String,Treatment> result = new HashMap<>();
        for (String key : source.keySet()) {
            if (rarity) identifier(key);
            JsonObject obj = object(source,key);
            keys(obj,Set.of("textures","color","button_text","glow","light","highlight","particles","reveal"));
            result.put(key, new Treatment(textures(object(obj,"textures")), color(obj,"color",-1),
                    color(obj,"button_text",-1), number(obj,"glow",0,0,1), number(obj,"light",1,0.45f,1),
                    number(obj,"highlight",1,0,1), number(obj,"particles",1,0,2),
                    obj.has("reveal") ? cue(object(obj,"reveal")) : null));
        }
        return Map.copyOf(result);
    }

    private Map<String,Hud> hud(JsonObject root, Typography typography, Map<String,Integer> colors) {
        var states = Set.of("warning","active","success","failure");
        keys(root,Set.of("defaults","warning","active","success","failure"));
        var result = new HashMap<String,Hud>();
        for (String state : states) {
            JsonObject o = object(root,"defaults").deepCopy();
            var specific = object(root,state);
            var images = object(o,"textures").deepCopy();
            object(specific,"textures").entrySet().forEach(e -> images.add(e.getKey(),e.getValue()));
            specific.entrySet().forEach(e -> o.add(e.getKey(),e.getValue()));
            keys(o,Set.of("textures","anchor","x","y","width","scale","icon_size","bar_height","accent","title","body",
                    "timer","background","font","shadow","title_scale","body_scale","hold_ms","label","corner_cut"));
            String anchor = string(o,"anchor","top_left");
            if (!Set.of("top_left","top_center","top_right","bottom_left","bottom_center","bottom_right","center").contains(anchor))
                throw invalid("HUD anchor",anchor);
            FontDescription font = typography.font();
            if (o.has("font")) {
                var id = identifier(string(o,"font","minecraft:default"));
                if (!id.toString().equals("minecraft:default")) asset(id.withPath(path -> "font/"+path+".json"));
                font = new FontDescription.Resource(id);
            }
            result.put(state,new Hud(anchor,integer(o,"x",0,-4096,4096),integer(o,"y",0,-4096,4096),
                    integer(o,"width",218,130,600),number(o,"scale",1,.5f,3),integer(o,"icon_size",24,0,40),
                    integer(o,"bar_height",4,0,16),textures(images,Set.of("background","frame","track","fill","icon")),
                    color(o,"accent",colors.get(state.equals("warning")?"heading":state.equals("success")?"positive":"negative")),
                    color(o,"title",0xffffff),color(o,"body",0xced9dc),color(o,"timer",0xf4f6f9),color(o,"background",0x090e17),
                    font,bool(o,"shadow",typography.shadow()),number(o,"title_scale",1,.65f,2),
                    number(o,"body_scale",1,.65f,2),integer(o,"hold_ms",4500,500,30000),string(o,"label",""),
                    integer(o,"corner_cut",0,0,6)));
        }
        return Map.copyOf(result);
    }

    private Map<String,Sprite> textures(JsonObject source) { return textures(source,SLOTS); }

    private Map<String,Sprite> textures(JsonObject source, Set<String> allowed) {
        keys(source,allowed);
        Map<String,Sprite> result = new HashMap<>();
        for (String key : source.keySet()) {
            JsonObject obj = object(source,key);
            keys(obj,Set.of("id","width","height","slice"));
            Identifier texture = identifier(string(obj,"id",""));
            if (!texture.getPath().endsWith(".png")) throw invalid("PNG",texture);
            asset(texture);
            int width = integer(obj,"width",1,1,4096);
            int height = integer(obj,"height",1,1,4096);
            int slice = integer(obj,"slice",0,0,(Math.min(width,height)-1)/2);
            result.put(key, new Sprite(texture,width,height,slice));
        }
        return Map.copyOf(result);
    }

    private void asset(Identifier id) {
        if (!exists.test(id)) throw invalid("missing resource",id);
    }

    private Cue cue(JsonObject obj) {
        keys(obj,Set.of("id","volume","pitch","variation"));
        Identifier id = identifier(string(obj,"id",""));
        if (!sound.test(id)) throw invalid("missing sound event",id);
        return new Cue(SoundEvent.createVariableRangeEvent(id),number(obj,"volume",0.4f,0,1),
                number(obj,"pitch",1,0.5f,2),number(obj,"variation",0,0,0.25f));
    }

    static Identifier identifier(String value) {
        if (!AscensionThemeId.valid(value)) throw invalid("identifier",value);
        return Identifier.parse(value);
    }

    private static void keys(JsonObject obj, Set<String> allowed) {
        for (String key : obj.keySet()) if (!allowed.contains(key)) throw invalid("unknown key",key);
    }

    private static JsonObject object(JsonObject obj, String key) {
        if (!obj.has(key)) return new JsonObject();
        if (!obj.get(key).isJsonObject()) throw invalid(key,"expected object");
        return obj.getAsJsonObject(key);
    }

    static String string(JsonObject obj, String key, String fallback) {
        if (!obj.has(key)) return fallback;
        if (!obj.getAsJsonPrimitive(key).isString()) throw invalid(key,"expected string");
        return obj.get(key).getAsString();
    }

    private static boolean bool(JsonObject obj, String key, boolean fallback) {
        if (!obj.has(key)) return fallback;
        if (!obj.getAsJsonPrimitive(key).isBoolean()) throw invalid(key,"expected boolean");
        return obj.get(key).getAsBoolean();
    }

    private static int integer(JsonObject obj, String key, int fallback, int min, int max) {
        float n = number(obj,key,fallback,min,max);
        if (n != (int)n) throw invalid(key,n);
        return (int)n;
    }

    private static float number(JsonObject obj, String key, float fallback, float min, float max) {
        if (!obj.has(key)) return fallback;
        if (!obj.getAsJsonPrimitive(key).isNumber()) throw invalid(key,"expected number");
        float value = obj.get(key).getAsFloat();
        if (!Float.isFinite(value) || value < min || value > max) throw invalid(key,value);
        return value;
    }

    private static int color(JsonObject obj, String key, int fallback) {
        if (!obj.has(key)) return fallback;
        String value = string(obj,key,"");
        if (!value.matches("#[0-9a-fA-F]{6}")) throw invalid(key,value);
        return Integer.parseInt(value.substring(1),16);
    }

    private static <E extends Enum<E>> E enumeration(Class<E> type, String value) {
        return Enum.valueOf(type,value.toUpperCase(Locale.ROOT));
    }

    private static IllegalArgumentException invalid(String field, Object value) {
        return new IllegalArgumentException(field + " = " + value);
    }
}
