package net.sprocketgames.worldawakened.invasion;

import com.google.gson.*;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.sprocketgames.worldawakened.mutator.component.MutationScaling;

/** Ordered presets compiled outside the spawn loop. A wave inherits encounter defaults. */
public record EncounterPlan(Settings base, List<MutationScaling.Variant<Settings>> overrides) {
    public record Entry(String entity, int weight, String name, List<Identifier> mutations) {}
    public record Wave(List<Entry> pool, Entry commander, int count, int group, int interval, int preparation,
            int delay, int seconds, int cap, double mutation, double extra, Identifier mutationPool,
            double health, double damage, double eliteChance, Entry elite, Identifier story) {}
    public record Settings(String mode, String audience, boolean overlap, boolean once, int maxPlayers,
            int weight, double chance, int duration, int minDistance, int maxDistance, int vertical, int light,
            boolean hidden, boolean sky, int attempts, int cap, int total, double perPlayer,
            String objective, int kills, int radius, int absence, List<Wave> waves,
            Map<String,Identifier> hooks, int xp, Identifier item, int quantity, boolean show,
            Identifier protection, Identifier trigger, int frequency, String subtitle) {}

    public Settings resolve(Set<Identifier> stages) {
        return MutationScaling.resolve(base, overrides, stages::contains);
    }

    public static EncounterPlan compile(JsonElement raw, int duration) {
        if (raw == null || !raw.isJsonObject()) throw new IllegalArgumentException("encounter must be an object");
        var root = raw.getAsJsonObject();
        var variants = new ArrayList<MutationScaling.Variant<Settings>>();
        var seen = new HashSet<Identifier>();
        for (var row : array(root, "stage_overrides")) {
            var patch = row.getAsJsonObject();
            var id = id(patch, "stage");
            if (id == null || !seen.add(id) || patch.size() < 2) throw new IllegalArgumentException("Missing or duplicate encounter stage " + id);
            var merged = root.deepCopy();
            for (String key : patch.keySet()) {
                if (key.equals("stage")) continue;
                if (!SCALING.contains(key)) throw new IllegalArgumentException("Unsupported scaling field " + key);
                merged.add(key, patch.get(key));
            }
            variants.add(new MutationScaling.Variant<>(id, settings(merged, duration)));
        }
        return new EncounterPlan(settings(root, duration), List.copyOf(variants));
    }

    private static final Set<String> SCALING = Set.of("waves","count","group_size","interval_ticks","mutation_chance",
            "extra_mutation_chance","max_active","max_total","duration_seconds","weight","chance","xp","quantity",
            "elite_chance","health_multiplier","damage_multiplier","frequency_seconds","pool","mutation_pool","per_extra_player");
    private static final Set<String> HOOKS = Set.of("warning_story","start_story","commander_story","success_story",
            "failure_story","success_stage","success_flag","discovery_flag","failure_flag","success_offer","success_event",
            "success_loot","success_advancement","sound","artwork");
    private static final Set<String> WAVE = Set.of("pool","count","group_size","interval_ticks","prepare_seconds",
            "delay_seconds","wave_seconds","max_active","mutation_chance","extra_mutation_chance","mutation_pool",
            "commander","elite","elite_chance","health_multiplier","damage_multiplier","story");
    private static final Set<String> FIELDS = Set.of("mode","audience","overlap","once","max_players","min_distance",
            "max_distance","vertical","max_light","hidden","sky","attempts","objective","kills","radius","absence_seconds",
            "item","show","protect_block","trigger_stage","subtitle","stage_overrides");

    private static Settings settings(JsonObject p, int duration) {
        for (var key : p.keySet())
            if (!HOOKS.contains(key) && !FIELDS.contains(key) && !WAVE.contains(key) && !SCALING.contains(key))
                throw new IllegalArgumentException("Unknown encounter field " + key);
        String mode = choice(p,"mode","invasion","pressure_only","invasion","combined");
        String objective = choice(p,"objective",mode.equals("pressure_only") ? "survive" : "clear",
                "survive","clear","kills","commander","protect","none");
        var waves = new ArrayList<Wave>();
        if (!mode.equals("pressure_only")) {
            if (p.has("waves")) {
                for (var raw : array(p,"waves")) {
                    var fields = raw.getAsJsonObject();
                    var merged = new JsonObject();
                    for (var key : WAVE) if (p.has(key)) merged.add(key,p.get(key));
                    for (var key : fields.keySet()) {
                        if (!WAVE.contains(key)) throw new IllegalArgumentException("Unknown wave field " + key);
                        merged.add(key,fields.get(key));
                    }
                    waves.add(wave(merged));
                }
            } else waves.add(wave(p));
            if (waves.isEmpty() || waves.size() > 32) throw new IllegalArgumentException("Expected 1 to 32 waves");
        } else if (p.has("waves") || p.has("pool") || !Set.of("survive","none","protect").contains(objective))
            throw new IllegalArgumentException("Pressure-only events cannot require enemies");
        if (objective.equals("commander") && waves.stream().noneMatch(w -> w.commander != null))
            throw new IllegalArgumentException("Commander objective requires commander");
        if (objective.equals("protect") && !p.has("protect_block")) throw new IllegalArgumentException("Missing protect_block");
        int min = integer(p,"min_distance",16,6,96);
        var hooks = new HashMap<String,Identifier>();
        for (String key : HOOKS) if (p.has(key)) hooks.put(key,id(p,key));
        var item = id(p,"item");
        if (item != null && !BuiltInRegistries.ITEM.containsKey(item)) throw new IllegalArgumentException("Unknown item " + item);
        int total = integer(p,"max_total",128,1,1024);
        if (waves.stream().mapToInt(Wave::count).sum() > total) throw new IllegalArgumentException("Wave counts exceed max_total");
        return new Settings(mode,choice(p,"audience","shared","shared","player","party"),bool(p,"overlap",false),
                bool(p,"once",false),integer(p,"max_players",128,1,1024),integer(p,"weight",1,1,10000),
                number(p,"chance",1,0,1),integer(p,"duration_seconds",duration,1,86400),min,
                integer(p,"max_distance",Math.max(32,min),min,128),integer(p,"vertical",6,0,32),integer(p,"max_light",7,0,15),
                bool(p,"hidden",true),bool(p,"sky",false),integer(p,"attempts",6,1,32),integer(p,"max_active",12,1,128),
                total,number(p,"per_extra_player",0,0,5),objective,integer(p,"kills",1,1,total),integer(p,"radius",64,8,256),
                integer(p,"absence_seconds",30,1,600),List.copyOf(waves),Map.copyOf(hooks),integer(p,"xp",0,0,1000000),
                item,integer(p,"quantity",1,1,64),bool(p,"show",true),id(p,"protect_block"),id(p,"trigger_stage"),
                integer(p,"frequency_seconds",30,1,86400),text(p,"subtitle",""));
    }

    private static Wave wave(JsonObject p) {
        var entries = new ArrayList<Entry>();
        for (var raw : array(p,"pool")) entries.add(entry(raw.getAsJsonObject()));
        var commander = p.has("commander") ? entry(p.getAsJsonObject("commander")) : null;
        int count = integer(p,"count",4,1,1024);
        if (entries.size() > 64 || entries.isEmpty() && (commander == null || count != 1))
            throw new IllegalArgumentException("Provide a weighted pool of 1 to 64 enemies");
        if (p.has("elite_chance") && !p.has("elite")) throw new IllegalArgumentException("Missing elite");
        return new Wave(List.copyOf(entries),commander,count,integer(p,"group_size",1,1,32),
                integer(p,"interval_ticks",40,1,72000),integer(p,"prepare_seconds",0,0,3600),
                integer(p,"delay_seconds",0,0,3600),integer(p,"wave_seconds",0,0,86400),integer(p,"max_active",12,1,128),
                number(p,"mutation_chance",0,0,1),number(p,"extra_mutation_chance",0,0,1),id(p,"mutation_pool"),
                number(p,"health_multiplier",1,0.01,100),number(p,"damage_multiplier",1,0.01,100),
                number(p,"elite_chance",0,0,1),p.has("elite") ? entry(p.getAsJsonObject("elite")) : null,id(p,"story"));
    }

    private static Entry entry(JsonObject p) {
        for (String key : p.keySet()) if (!Set.of("entity","weight","name","mutations").contains(key))
            throw new IllegalArgumentException("Unknown enemy field " + key);
        String entity = text(p,"entity","");
        if (!entity.equals("biome")) {
            Identifier type = Identifier.parse(entity.startsWith("#") ? entity.substring(1) : entity);
            if (!entity.startsWith("#") && !BuiltInRegistries.ENTITY_TYPE.containsKey(type))
                throw new IllegalArgumentException("Unknown entity " + entity);
        }
        var mutations = new LinkedHashSet<Identifier>();
        for (var id : array(p,"mutations"))
            if (!mutations.add(Identifier.parse(id.getAsString())) || mutations.size() > 8)
                throw new IllegalArgumentException("Duplicate or excessive mutations");
        return new Entry(entity,integer(p,"weight",1,1,10000),text(p,"name",""),List.copyOf(mutations));
    }

    static int scaled(int count, int players, double factor, int available) {
        return Math.min(available,(int)Math.ceil(count * (1 + Math.max(0, players - 1) * factor)));
    }

    private static JsonArray array(JsonObject p,String k) {
        if (!p.has(k)) return new JsonArray();
        if (!p.get(k).isJsonArray()) throw new IllegalArgumentException("Expected array " + k);
        return p.getAsJsonArray(k);
    }
    private static String text(JsonObject p,String k,String fallback) {
        if (!p.has(k)) return fallback;
        if (!p.getAsJsonPrimitive(k).isString()) throw new IllegalArgumentException("Expected text " + k);
        return p.get(k).getAsString();
    }
    private static Identifier id(JsonObject p,String k) {
        return p.has(k) ? Identifier.parse(text(p,k,"")) : null;
    }
    private static String choice(JsonObject p,String k,String fallback,String... allowed) {
        String value = text(p,k,fallback);
        if (!List.of(allowed).contains(value)) throw new IllegalArgumentException("Invalid " + k);
        return value;
    }
    private static boolean bool(JsonObject p,String k,boolean fallback) {
        if (!p.has(k)) return fallback;
        if (!p.getAsJsonPrimitive(k).isBoolean()) throw new IllegalArgumentException("Expected boolean " + k);
        return p.get(k).getAsBoolean();
    }
    private static int integer(JsonObject p,String k,int fallback,int min,int max) {
        double n = number(p,k,fallback,min,max);
        if (n != Math.rint(n)) throw new IllegalArgumentException("Expected integer " + k);
        return (int)n;
    }
    private static double number(JsonObject p,String k,double fallback,double min,double max) {
        if (p.has(k) && !p.getAsJsonPrimitive(k).isNumber()) throw new IllegalArgumentException("Expected number " + k);
        double value = p.has(k) ? p.get(k).getAsDouble() : fallback;
        if (!Double.isFinite(value) || value < min || value > max) throw new IllegalArgumentException(k+" outside "+min+".."+max);
        return value;
    }
}
