package net.sprocketgames.worldawakened.client.ascension;

import java.io.Reader;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.Identifier;
import net.sprocketgames.worldawakened.ascension.AscensionThemeId;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.resources.VanillaClientListeners;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;
import org.slf4j.Logger;

public final class AscensionThemes extends SimplePreparableReloadListener<Map<String,JsonObject>> {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String ROOT = "ascension/themes/";
    static final String DEFAULT = AscensionThemeId.DEFAULT;
    static final AscensionTheme SAFE = new ThemeReader(id -> true, id -> true).read("builtin", new JsonObject());
    private static Map<String,AscensionTheme> current = Map.of();
    private static final Set<String> WARNED = new HashSet<>();
    private static int generation;

    public static void register(AddClientReloadListenersEvent event) {
        Identifier key = WorldAwakenedConstants.id("ascension_themes");
        event.addListener(key, new AscensionThemes());
        event.addDependency(VanillaClientListeners.SOUNDS, key);
    }

    public static List<String> available() {
        return current.keySet().stream().sorted().toList();
    }

    static int generation() { return generation; }

    public static String terminology(String offer, String global, String key) {
        String label = resolve(offer,global).label(key);
        return I18n.exists(label) ? label : AscensionPresentation.PREFIX + key;
    }

    static AscensionTheme resolve(String offer, String global) {
        if (!offer.isBlank() && !current.containsKey(offer)) warnMissing(offer);
        if (!global.isBlank() && !current.containsKey(global)) warnMissing(global);
        return resolve(current,offer,global);
    }

    static AscensionTheme resolve(Map<String, AscensionTheme> catalog, String offer, String global) {
        return catalog.getOrDefault(offer, catalog.getOrDefault(global, catalog.getOrDefault(DEFAULT,SAFE)));
    }

    static void warnMissing(String id) {
        if (WARNED.size() < 256 && WARNED.add(id)) LOG.warn("Ascension presentation resource {} unavailable. Using fallback.",id);
    }

    @Override
    protected Map<String,JsonObject> prepare(ResourceManager manager, ProfilerFiller profiler) {
        Map<String,JsonObject> source = new HashMap<>();
        manager.listResources("ascension/themes", id -> id.getPath().endsWith(".json")).forEach((path, file) -> {
            try (Reader input = file.openAsReader()) {
                String name = path.withPath(s -> s.substring(ROOT.length(), s.length() - 5)).toString();
                ThemeReader.identifier(name);
                JsonObject root = JsonParser.parseReader(input).getAsJsonObject();
                checkDepth(root,0);
                source.put(name,root);
            } catch (Exception ex) {
                LOG.warn("Skipping Ascension theme {} in {}. {}", path, file.sourcePackId(), ex.getMessage());
            }
        });
        return source;
    }

    private static void checkDepth(JsonObject obj, int depth) {
        if (depth > 12) throw new IllegalArgumentException("Theme nesting exceeds 12 levels");
        for (var value : obj.entrySet()) {
            if (value.getValue().isJsonObject()) checkDepth(value.getValue().getAsJsonObject(), depth + 1);
            if (value.getValue().isJsonArray()) {
                for (var style : value.getValue().getAsJsonArray()) {
                    if (!style.isJsonPrimitive()) throw new IllegalArgumentException("Invalid animation styles");
                }
            }
        }
    }

    @Override
    protected void apply(Map<String,JsonObject> source, ResourceManager manager, ProfilerFiller profiler) {
        var sounds = Minecraft.getInstance().getSoundManager();
        ThemeReader reader = new ThemeReader(id -> manager.getResource(id).isPresent(), id -> sounds.getSoundEvent(id) != null);
        current = compile(source, reader, (id,error) -> LOG.warn("Skipping Ascension theme {}. Check ascension/themes JSON. {}",id,error));
        WARNED.clear();
        JournalButtonGlow.reload(current.values(),manager,Minecraft.getInstance().getTextureManager());
        generation++;
        for (var theme : current.values()) {
            for (String key : theme.labels().values()) if (!I18n.exists(key)) warnMissing(theme.id() + " translation " + key);
        }
        if (!current.containsKey(DEFAULT)) warnMissing(DEFAULT);
        LOG.info("Loaded Ascension themes {}", available());
    }

    static Map<String,AscensionTheme> compile(Map<String,JsonObject> source, ThemeReader reader,
            BiConsumer<String,String> report) {
        Map<String,AscensionTheme> result = new HashMap<>();
        Map<String,JsonObject> expanded = new HashMap<>();
        for (String id : source.keySet()) {
            try {
                expand(id, source, expanded, result, reader, new HashSet<>());
            } catch (RuntimeException exception) {
                report.accept(id,exception.toString());
            }
        }
        return Map.copyOf(result);
    }

    private static JsonObject expand(String id, Map<String,JsonObject> source, Map<String,JsonObject> expanded,
            Map<String,AscensionTheme> result, ThemeReader reader, Set<String> chain) {
        if (expanded.containsKey(id)) return expanded.get(id);
        if (!chain.add(id)) throw new IllegalArgumentException("Circular parent " + id);
        if (chain.size() > 32) throw new IllegalArgumentException("Parent chain too deep at " + id);
        JsonObject raw = source.get(id);
        if (raw == null) throw new IllegalArgumentException("Missing parent " + id);
        JsonObject merged = new JsonObject();
        if (raw.has("parent")) {
            String parent = ThemeReader.identifier(ThemeReader.string(raw,"parent","")).toString();
            merged = expand(parent,source,expanded,result,reader,chain).deepCopy();
        }
        merge(merged,raw);
        result.put(id,reader.read(id,merged));
        expanded.put(id,merged);
        return merged;
    }

    private static void merge(JsonObject target, JsonObject overrides) {
        for (var entry : overrides.entrySet()) {
            String key = entry.getKey();
            var value = entry.getValue();
            if (value.isJsonNull()) target.remove(key);
            else if (value.isJsonObject()) {
                if (!target.has(key) || !target.get(key).isJsonObject()) target.add(key,new JsonObject());
                merge(target.getAsJsonObject(key),value.getAsJsonObject());
            } else target.add(key,value);
        }
    }
}
