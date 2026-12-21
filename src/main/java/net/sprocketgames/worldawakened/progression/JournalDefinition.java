package net.sprocketgames.worldawakened.progression;

import static net.sprocketgames.worldawakened.narrative.NarrativeDefinition.*;
import com.google.gson.*;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.sprocketgames.worldawakened.data.codec.WorldAwakenedJsonCodecs;
import net.sprocketgames.worldawakened.data.definition.WorldAwakenedDataDefinition;
import net.sprocketgames.worldawakened.narrative.NarrativeDefinition;
import net.sprocketgames.worldawakened.narrative.NarrativeInbox;
import net.sprocketgames.worldawakened.rules.runtime.WorldAwakenedRuleEngine;

public record JournalDefinition(int schemaVersion, Identifier id, boolean enabled, boolean bestiary,
        int order, boolean branch, List<Gate> conditions, NarrativeDefinition page, List<Identifier> chapterKeys, String json)
        implements WorldAwakenedDataDefinition {
    public static final Codec<JournalDefinition> CODEC=WorldAwakenedJsonCodecs.JSON_OBJECT.comapFlatMap(o->{
        try {return DataResult.success(parse(o));}
        catch (RuntimeException ex) {return DataResult.error(()->"Journal entry: "+ex.getMessage());}
    },e->JsonParser.parseString(e.json()).getAsJsonObject());

    public record Knowledge(Set<Identifier> active,WorldAwakenedStageRegistry registry,Set<Identifier> rewards,
                            NarrativeInbox stories,Set<Identifier> flags) {}
    public record Gate(String type,Identifier value) {
        boolean matches(Knowledge k) {
            return switch(type) {
                case "stage_unlocked" -> k.registry().definition(value).filter(s -> s.enabled() && s.visibleToPlayers()).isPresent()
                        && WorldAwakenedRuleEngine.hasStage(k.active(),k.registry(),value);
                case "ascension_reward_owned" -> k.rewards().contains(value);
                case "narrative_completed" -> k.stories().state(value)==NarrativeInbox.State.COMPLETED;
                case "narrative_viewed" -> k.stories().state(value)==NarrativeInbox.State.VIEWED
                        || k.stories().state(value)==NarrativeInbox.State.COMPLETED;
                case "player_flag" -> k.flags().contains(value);
                default -> false;
            };
        }
    }

    public Optional<Identifier> missing(Set<Identifier> stages, Set<Identifier> rewards,
                                        Set<Identifier> stories, Set<Identifier> mutators) {
        if (bestiary && !mutators.contains(id)) return Optional.of(id);
        for (Gate gate : conditions) {
            boolean known = switch (gate.type()) {
                case "stage_unlocked" -> stages.contains(gate.value());
                case "ascension_reward_owned" -> rewards.contains(gate.value());
                case "narrative_viewed", "narrative_completed" -> stories.contains(gate.value());
                case "player_flag" -> true;
                default -> false;
            };
            if (!known) return Optional.of(gate.value());
        }
        return Optional.empty();
    }

    public static JournalDefinition parse(JsonObject o) {
        String kind=string(o,"kind","");
        boolean beast=kind.equals("bestiary");
        if (!beast && !kind.equals("recap")) throw new IllegalArgumentException("Choose recap or bestiary");
        keys(o,"schema_version id enabled kind display_name theme image "+(beast?"tell observation response":"order branch conditions body chapters"));
        Identifier id=identifier(string(o,"id",""));
        var gates=new ArrayList<Gate>();
        if (o.has("conditions") && o.getAsJsonArray("conditions").size()>32) throw new IllegalArgumentException("At most 32 conditions");
        if (o.has("conditions")) for (var element:o.getAsJsonArray("conditions")) {
            var node=element.getAsJsonObject();
            keys(node,"type parameters");
            var type=identifier(string(node,"type",""));
            if (!type.getNamespace().equals("worldawakened")) throw new IllegalArgumentException("Unknown condition "+type);
            String key=switch(type.getPath()) {
                case "stage_unlocked" -> "stage";
                case "ascension_reward_owned" -> "reward";
                case "narrative_viewed","narrative_completed" -> "narrative";
                case "player_flag" -> "flag";
                default -> throw new IllegalArgumentException("Unsupported journal condition "+type);
            };
            var params=node.getAsJsonObject("parameters");
            keys(params,key);
            gates.add(new Gate(type.getPath(),identifier(string(params,key,""))));
        }
        int order=number(o,"order",0,0,1000000);
        boolean branch=bool(o,"branch",false);
        if (gates.isEmpty() && (order>0 || branch)) throw new IllegalArgumentException("A later recap needs a condition");
        var view=new JsonObject();
        view.addProperty("id",id.toString());
        if (o.has("theme")) view.add("theme",o.get("theme"));
        var page=new JsonObject();
        var title=o.has("display_name") ? o.get("display_name") : beast ? new JsonPrimitive(id.getPath().replace('_',' '))
                : JsonParser.parseString("{\"translate\":\"worldawakened.journal.recap\"}");
        page.add("title",title);view.add("display_name",title);
        if (o.has("image")) page.add("image",o.get("image"));
        page.addProperty("fade_ms",0);page.addProperty("particles",false);
        var lines=new JsonArray();
        for (String field:beast ? List.of("tell","observation","response") : List.of("body")) {
            if (!o.has(field)) throw new IllegalArgumentException("Missing "+field);
            if (beast) {
                text(o.get(field));
                lines.add(o.get(field));
            } else lines = paragraphs(o.get(field));
        }
        page.add("lines",lines);
        var pages=new JsonArray();
        pages.add(page);
        var chapterKeys = new ArrayList<Identifier>();
        if (o.has("chapters")) {
            var chapters = o.getAsJsonArray("chapters");
            if (chapters.isEmpty() || chapters.size() > 15)
                throw new IllegalArgumentException("Supply 1 to 15 chapters or omit chapters");
            for (var item : chapters) {
                var chapter = item.getAsJsonObject();
                keys(chapter, "title body image");
                var part = new JsonObject();
                if (chapter.has("title")) part.add("title", chapter.get("title"));
                part.add("lines", paragraphs(chapter.get("body")));
                // Recap variants can reorder chapters and change artwork. Share receipts for identical prose.
                var key = java.util.UUID.nameUUIDFromBytes(part.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                chapterKeys.add(Identifier.fromNamespaceAndPath(id.getNamespace(), "chapter/" + key));
                if (chapter.has("image")) part.add("image", chapter.get("image"));
                part.addProperty("fade_ms", 0);
                part.addProperty("particles", false);
                pages.add(part);
            }
        }
        view.add("pages",pages);
        return new JournalDefinition(number(o,"schema_version",1,1,1),id,bool(o,"enabled",true),beast,order,branch,
                List.copyOf(gates),NarrativeDefinition.parse(view),List.copyOf(chapterKeys),o.toString());
    }

    /** Only pair chapters with an unambiguous, ordered list of phase gates. */
    int displayedChapter(Identifier phase) {
        if (phase == null || chapterKeys.isEmpty()) return -1;
        int position = 0, match = -1;
        for (var gate : conditions) {
            if (!gate.type().equals("stage_unlocked")) continue;
            if (gate.value().equals(phase)) {
                if (match >= 0) return -1;
                match = position;
            }
            position++;
        }
        return position == chapterKeys.size() ? match : -1;
    }

    int unreadChapters(Set<Identifier> read) {
        int mask = 0;
        for (int i = 0; i < chapterKeys.size(); i++) {
            if (!read.contains(chapterKeys.get(i))) mask |= 1 << i;
        }
        return mask;
    }

    private static JsonArray paragraphs(JsonElement body) {
        if (body == null) throw new IllegalArgumentException("Missing paragraph text");
        var lines = new JsonArray();
        if (body.isJsonArray()) lines.addAll(body.getAsJsonArray());
        else lines.add(body);
        if (lines.isEmpty() || lines.size() > 64)
            throw new IllegalArgumentException("Supply 1 to 64 paragraphs");
        for (var line : lines) text(line);
        return lines;
    }

    /** Parallel variations can replace only an already qualified main beat at exactly the same order. */
    static JournalDefinition select(List<JournalDefinition> sorted,Knowledge k) {
        JournalDefinition variant=null;
        for (var entry:sorted) {
            if (!entry.enabled() || entry.bestiary() || !entry.conditions().stream().allMatch(g->g.matches(k))) continue;
            if (entry.branch()) {
                if (variant==null || variant.order()!=entry.order()) variant=entry;
            } else return variant!=null && variant.order()==entry.order() ? variant : entry;
        }
        return null;
    }

    static final Comparator<JournalDefinition> ORDER=Comparator.comparingInt(JournalDefinition::order).reversed()
            .thenComparing(e->!e.branch()).thenComparing(e->e.id().toString());
}
