package net.sprocketgames.worldawakened.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;

import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.players.NameAndId;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

class WorldAwakenedConfigServiceTest {
    @AfterEach
    void resetRuntimeSettings() {
        WorldAwakenedConfigService.resetForTests();
    }

    @Test
    void applyCommitsMatchingRevisionAndRejectsStaleDraft() {
        ServerLevel level = transientLevel();
        WorldAwakenedConfigSavedData data = WorldAwakenedConfigSavedData.get(level);
        data.initialize(WorldAwakenedEditorSettings.builtInDefaults());
        WorldAwakenedEditorSettings changed = new WorldAwakenedEditorSettings(
                true, 1.25D, true, 1.5D, false, 4, true, 2.0D, false);

        WorldAwakenedConfigService.ApplyResult accepted =
                WorldAwakenedConfigService.apply(level, data.revision(), changed, "test");
        WorldAwakenedConfigService.ApplyResult stale =
                WorldAwakenedConfigService.apply(level, data.revision() - 1L, WorldAwakenedEditorSettings.builtInDefaults(), "stale");

        assertTrue(accepted.accepted());
        assertEquals(changed, accepted.current().settings());
        assertEquals(WorldAwakenedConfigService.ApplyStatus.STALE_REVISION, stale.status());
        assertEquals(changed, stale.current().settings());
    }

    @Test
    void invalidDraftDoesNotAdvanceRevision() {
        ServerLevel level = transientLevel();
        WorldAwakenedConfigSavedData data = WorldAwakenedConfigSavedData.get(level);
        data.initialize(WorldAwakenedEditorSettings.builtInDefaults());
        long revision = data.revision();
        WorldAwakenedEditorSettings invalid = new WorldAwakenedEditorSettings(
                true, 99.0D, true, 1.0D, true, 2, true, 1.0D, true);

        WorldAwakenedConfigService.ApplyResult result =
                WorldAwakenedConfigService.apply(level, revision, invalid, "test");

        assertFalse(result.accepted());
        assertEquals(WorldAwakenedConfigService.ApplyStatus.VALIDATION_FAILED, result.status());
        assertEquals(revision, result.current().revision());
    }

    @Test
    void authorizationAcceptsOperatorsAndIntegratedServerOwnerOnly() {
        MinecraftServer server = mock(MinecraftServer.class);
        ServerPlayer operator = mock(ServerPlayer.class);
        ServerLevel level = mock(ServerLevel.class);
        when(level.getServer()).thenReturn(server);
        when(operator.permissions()).thenReturn(PermissionSet.ALL_PERMISSIONS);

        ServerPlayer owner = mock(ServerPlayer.class);
        NameAndId ownerProfile = new NameAndId(java.util.UUID.randomUUID(), "Owner");
        when(owner.permissions()).thenReturn(permission -> false);
        when(owner.level()).thenReturn(level);
        when(owner.nameAndId()).thenReturn(ownerProfile);
        when(server.isSingleplayerOwner(ownerProfile)).thenReturn(true);

        ServerPlayer ordinary = mock(ServerPlayer.class);
        NameAndId ordinaryProfile = new NameAndId(java.util.UUID.randomUUID(), "Ordinary");
        when(ordinary.permissions()).thenReturn(permission -> false);
        when(ordinary.level()).thenReturn(level);
        when(ordinary.nameAndId()).thenReturn(ordinaryProfile);
        when(server.isSingleplayerOwner(ordinaryProfile)).thenReturn(false);

        assertTrue(WorldAwakenedConfigService.isAuthorized(operator));
        assertTrue(WorldAwakenedConfigService.isAuthorized(owner));
        assertFalse(WorldAwakenedConfigService.isAuthorized(ordinary));
    }

    @Test
    void nestedPreviewScopesRestoreThePreviousSettingsView() {
        WorldAwakenedEditorSettings defaults = WorldAwakenedEditorSettings.builtInDefaults();
        WorldAwakenedEditorSettings serverWide = new WorldAwakenedEditorSettings(
                defaults.defaultGameplayEnabled(),
                defaults.difficultyIntensity(),
                defaults.mutationsEnabled(),
                defaults.mutationFrequencyMultiplier(),
                defaults.allowMultipleMutations(),
                defaults.maximumMutationsPerMob(),
                defaults.pressureEventsEnabled(),
                defaults.eventFrequencyMultiplier(),
                defaults.ascensionEnabled(),
                net.sprocketgames.worldawakened.progression.WorldAwakenedProgressionMode.PER_SERVER);

        try (WorldAwakenedConfigService.PreviewSettingsScope outer =
                WorldAwakenedConfigService.pushPreviewSettings(serverWide)) {
            assertEquals(serverWide, WorldAwakenedConfigService.settings());
            try (WorldAwakenedConfigService.PreviewSettingsScope inner =
                    WorldAwakenedConfigService.pushPreviewSettings(defaults)) {
                assertEquals(defaults, WorldAwakenedConfigService.settings());
            }
            assertEquals(serverWide, WorldAwakenedConfigService.settings());
        }

        assertEquals(defaults, WorldAwakenedConfigService.settings());
    }

    private static ServerLevel transientLevel() {
        ServerLevel level = mock(ServerLevel.class);
        when(level.getServer()).thenReturn(null);
        when(level.getDataStorage()).thenReturn(null);
        return level;
    }
}
