package net.sprocketgames.worldawakened.client.ascension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.sprocketgames.worldawakened.client.ascension.AscensionTheme.Style;

class AscensionThemesTest {
    @Test void pressureCornerCutInheritsAndCanBeDisabledPerState() {
        var reader = new ThemeReader(id -> true,id -> true);
        var json = JsonParser.parseString("""
                {"pressure_hud":{"defaults":{"corner_cut":3},"active":{"corner_cut":0}}}
                """).getAsJsonObject();
        var hud = reader.read("corners",json).pressureHud();
        assertEquals(3,hud.get("warning").cornerCut());
        assertEquals(0,hud.get("active").cornerCut());
        assertEquals(0,reader.read("plain",new JsonObject()).pressureHud().get("warning").cornerCut());
    }

    private static final String EXAMPLE = "tideglass:tideglass";

    @Test
    void bundledAndExampleResourcePacksCompileWithRealAssets() throws IOException {
        Path root = projectRoot();
        Path bundled = root.resolve("src/main/resources");
        Path example = root.resolve("example_resourcepacks/tideglass");
        checkPackFormat(example);

        try (var resources = new MultiPackResourceManager(PackType.CLIENT_RESOURCES,
                List.of(pack("worldawakened", bundled), pack("tideglass", example)))) {
            var reader = new ThemeReader(id -> resources.getResource(id).isPresent(),
                    BuiltInRegistries.SOUND_EVENT::containsKey);
            var source = new AscensionThemes().prepare(resources, null);
            var catalog = AscensionThemes.compile(source, reader, (id, error) -> fail(id + " " + error));
            var base = catalog.get(AscensionThemes.DEFAULT);
            var tide = catalog.get(EXAMPLE);
            assertNotNull(base);
            var journal = catalog.get("tideglass:journal");
            assertNotNull(journal);
            assertEquals(0xffce45, base.color("journal_unread"));
            assertEquals(0xd197ff, tide.color("journal_pending"));
            assertEquals(0xffe16f, journal.color("journal_unread"));
            assertEquals(0xcb9aff, journal.color("journal_pending"));
            for (String slot : List.of("journal_icon","journal_panel","journal_unread","journal_pending","journal_banner"))
                checkSprite(resources,journal.textures().get(slot));
            assertNotNull(tide);
            assertTrue(base.textures().get("card").slice() > 0);
            assertTrue(base.motion("reveal").has(Style.STAGGER));
            assertTrue(tide.motion("reveal").has(Style.SCANLINE));
            assertEquals("tideglass", tide.textures().get("card").id().getNamespace());
            assertEquals(base.textures().get("card").slice(), tide.textures().get("card").slice());
            assertEquals(base.textures().get("fallback"), tide.textures().get("fallback"));
            assertEquals("tideglass.heading", tide.label("heading"));
            assertSame(tide, AscensionThemes.resolve(catalog, EXAMPLE, AscensionThemes.DEFAULT));
            assertSame(tide, AscensionThemes.resolve(catalog, "missing:offer", EXAMPLE));
            assertSame(base, AscensionThemes.resolve(catalog, "missing:offer", "missing:world"));
            assertSame(AscensionThemes.SAFE, AscensionThemes.resolve(Map.of(), "", ""));

            JsonObject language = json(Files.readString(bundled.resolve("assets/worldawakened/lang/en_us.json")));
            language.asMap().putAll(json(Files.readString(example.resolve("assets/tideglass/lang/en_us.json"))).asMap());
            for (var theme : List.of(base, tide)) {
                for (String key : theme.labels().values()) assertTrue(language.has(key), key);
                var sprites = Stream.concat(theme.textures().values().stream(),
                        Stream.concat(theme.states().values().stream(), theme.rarities().values().stream())
                                .flatMap(treatment -> treatment.textures().values().stream()));
                for (var sprite : sprites.distinct().toList()) checkSprite(resources, sprite);
            }
        }
    }

    @Test
    void standaloneTerminalThemeLoadsWithItsOwnAssetsAndSoundEvents() throws IOException {
        Path packRoot = projectRoot().resolve("example_resourcepacks/mainframe");
        Path assets = packRoot.resolve("assets/digital_ascension");
        checkPackFormat(packRoot);
        var events = json(Files.readString(assets.resolve("sounds.json")));
        var language = json(Files.readString(assets.resolve("lang/en_us.json")));
        try (var resources = new MultiPackResourceManager(PackType.CLIENT_RESOURCES,
                List.of(pack("mainframe", packRoot)))) {
            var reader = new ThemeReader(id -> resources.getResource(id).isPresent(),
                    id -> id.getNamespace().equals("digital_ascension") && events.has(id.getPath()));
            var catalog = AscensionThemes.compile(new AscensionThemes().prepare(resources, null),
                    reader, (id, error) -> fail(id + " " + error));
            var theme = catalog.get("digital_ascension:mainframe");
            assertNotNull(theme);
            assertTrue(theme.motion("reveal").has(Style.SCANLINE));
            assertTrue(theme.motion("depart").has(Style.DISSOLVE));
            for (String key : theme.labels().values()) assertTrue(language.has(key), key);
            assertEquals(7, theme.sounds().size());
            for (var event : events.entrySet()) {
                var definition = event.getValue().getAsJsonObject();
                assertTrue(language.has(definition.get("subtitle").getAsString()));
                for (var sound : definition.getAsJsonArray("sounds")) {
                    var id = Identifier.parse(sound.getAsString()).withPath(path -> "sounds/" + path + ".ogg");
                    try (var input = resources.getResourceOrThrow(id).open()) {
                        assertEquals("OggS", new String(input.readNBytes(4), StandardCharsets.US_ASCII), id.toString());
                    }
                }
            }
            for (var sprite : theme.textures().values()) checkSprite(resources, sprite);
        }
    }

    @Test
    void successiveReloadsMergeNestedOverridesWithoutMutatingParentsOrOldCatalogues() {
        var base = json("""
                {"layout":{"gap":12,"width":144},"colors":{"heading":"#112233"},
                 "animations":{"reveal":{"styles":["fade","stagger"],"stagger":100,"duration":400}},
                 "sounds":{"open":{"id":"demo:note"}}}
                """);
        var child = json("""
                {"parent":"test:base","layout":{"gap":18},"animations":{"reveal":{"styles":["wipe"]}},
                 "sounds":{"open":null},"rarities":{"pack:mythic":{"color":"#CDEFAB","particles":1.5}}}
                """);
        var source = Map.of("test:base", base, "test:child", child);
        var reader = new ThemeReader(id -> false, id -> id.toString().equals("demo:note"));
        var first = AscensionThemes.compile(source, reader, (id, error) -> fail(id + " " + error));
        var theme = first.get("test:child");
        assertEquals(18, theme.layout().gap());
        assertEquals(144, theme.layout().width());
        assertEquals(Set.of(Style.WIPE), theme.motion("reveal").styles());
        assertEquals(400, theme.motion("reveal").duration());
        assertEquals(0xCDEFAB, theme.rarity("pack:mythic").color());
        assertFalse(theme.sounds().containsKey("open"));
        assertTrue(first.get("test:base").sounds().containsKey("open"));
        assertEquals(12, base.getAsJsonObject("layout").get("gap").getAsInt());
        base.getAsJsonObject("colors").addProperty("heading", "#FFAA33");
        var second = AscensionThemes.compile(source, reader, (id, error) -> fail(id + " " + error));
        assertEquals(0xFFAA33, second.get("test:child").color("heading"));
        assertEquals(0x112233, theme.color("heading"));
    }

    @Test
    void invalidThemesReportTheirOwnIdsAndLeaveOthersUsable() {
        var source = new HashMap<String, JsonObject>();
        source.put("test:ok", new JsonObject());
        source.put("test:a", json("""
                {"parent":"test:b"}
                """));
        source.put("test:b", json("""
                {"parent":"test:a"}
                """));
        source.put("test:orphan", json("""
                {"parent":"test:missing"}
                """));
        source.put("test:texture", json("""
                {"textures":{"card":{"id":"test:textures/missing.png"}}}
                """));
        source.put("test:sound", json("""
                {"sounds":{"select":{"id":"test:silent"}}}
                """));
        source.put("test:color", json("""
                {"colors":{"title":"FF00CC"}}
                """));
        source.put("test:typo", json("""
                {"animations":{"reveal":{"duraton":150}}}
                """));
        source.put("test:size", json("""
                {"layout":{"width":-10}}
                """));
        source.put("test:slice", json("""
                {"textures":{"card":{"id":"test:real.png","width":32,"height":48,"slice":16}}}
                """));
        source.put("test:style", json("""
                {"animations":{"hover":{"styles":["unimplemented"]}}}
                """));
        source.put("test:duration", json("""
                {"animations":{"select":{"duration":999999}}}
                """));
        source.put("test:particles", json("""
                {"ambient":{"particles":10000}}
                """));
        var errors = new HashMap<String, String>();
        var catalog = AscensionThemes.compile(source,
                new ThemeReader(id -> id.toString().equals("test:real.png"), id -> false), errors::put);
        assertEquals(Set.of("test:ok"), catalog.keySet());
        assertEquals(source.size() - 1, errors.size());
        assertTrue(errors.get("test:a").contains("Circular"));
        assertTrue(errors.get("test:orphan").contains("test:missing"));
        assertTrue(errors.get("test:texture").contains("test:textures/missing.png"));
        assertTrue(errors.get("test:sound").contains("test:silent"));
    }

    @Test
    void malformedJsonIsIsolatedBeforeCompilation() {
        var manager = mock(ResourceManager.class);
        var pack = mock(PackResources.class);
        when(pack.packId()).thenReturn("test");
        when(manager.listResources(eq("ascension/themes"), any())).thenReturn(Map.of(
                Identifier.parse("test:ascension/themes/ok.json"), resource(pack, "{}"),
                Identifier.parse("test:ascension/themes/broken.json"), resource(pack, "{")));
        assertEquals(Set.of("test:ok"), new AscensionThemes().prepare(manager, null).keySet());
    }

    private static void checkPackFormat(Path packRoot) throws IOException {
        var metadata = PackMetadataSection.CLIENT_TYPE.codec().parse(JsonOps.INSTANCE,
                json(Files.readString(packRoot.resolve("pack.mcmeta"))).get("pack")).getOrThrow();
        assertTrue(metadata.supportedFormats().isValueInRange(
                SharedConstants.getCurrentVersion().packVersion(PackType.CLIENT_RESOURCES)));
    }

    private static void checkSprite(MultiPackResourceManager resources, AscensionTheme.Sprite sprite) throws IOException {
        try (var stream = resources.getResourceOrThrow(sprite.id()).open()) {
            var image = ImageIO.read(stream);
            assertNotNull(image, sprite.id().toString());
            if (sprite.slice() > 0) {
                assertEquals(sprite.width(), image.getWidth(), sprite.id().toString());
                assertEquals(sprite.height(), image.getHeight(), sprite.id().toString());
            }
        }
    }

    private static Resource resource(PackResources pack, String text) {
        return new Resource(pack, () -> new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
    }

    private static PathPackResources pack(String id, Path path) {
        return new PathPackResources(new PackLocationInfo(id, Component.literal(id), PackSource.DEFAULT, Optional.empty()), path);
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static Path projectRoot() {
        for (Path p = Path.of("").toAbsolutePath(); p != null; p = p.getParent()) {
            if (Files.isRegularFile(p.resolve("settings.gradle"))) return p;
        }
        throw new IllegalStateException("Could not find the World Awakened source tree");
    }

    @Test void journalBonusColourFollowsBodyAndCanBeOverriddenSeparately() {
        var reader = new ThemeReader(id -> true,id -> true);
        var json = JsonParser.parseString("""
                {"colors":{"description":"#EEECE9","positive":"#68FFAA","narrative":"#FEDCBA"}}
                """).getAsJsonObject();
        var theme = reader.read("body",json);
        assertEquals(0xeeece9,theme.color("journal_bonus"));
        json.getAsJsonObject("colors").addProperty("journal_bonus","#ABCDEF");
        theme = reader.read("override",json);
        assertEquals(0xabcdef,theme.color("journal_bonus"));
        assertEquals(0x68ffaa,theme.color("positive"));
        assertEquals(0xfedcba,theme.color("narrative"));
    }

    @Test void readerSettingsAreOptionalBoundedAndThemeable() {
        var parser = new ThemeReader(id -> true,id -> true);
        assertEquals(360,parser.read("old",new JsonObject()).reader().width());
        var json = JsonParser.parseString("""
                {"reader":{"width":280,"scale":1.3,"fade":350,"hold":2000,"period":4000,"intensity":0.6},
                 "colors":{"flavour":"#66BBFF","narrative":"#DDEEFF","journal_pending":"#CB91FF"},
                 "labels":{"prev":"test.prev","next":"test.next"}}
                """).getAsJsonObject();
        var theme = parser.read("custom",json);
        assertEquals(280,theme.reader().width());
        assertEquals(0x66bbff,theme.color("flavour"));
        assertEquals("test.prev",theme.label("prev"));
        json.getAsJsonObject("reader").addProperty("period",100);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,() -> parser.read("bad",json));
    }

}
