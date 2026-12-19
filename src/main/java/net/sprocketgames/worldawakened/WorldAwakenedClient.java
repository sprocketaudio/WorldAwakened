package net.sprocketgames.worldawakened;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.sprocketgames.worldawakened.client.ascension.AscensionThemes;
import net.sprocketgames.worldawakened.client.ascension.ProgressHud;
import net.sprocketgames.worldawakened.client.render.WorldAwakenedClientGlowStyleEventHandlers;
import net.sprocketgames.worldawakened.carrier.WorldAwakenedOwnedClientVisualCarrierEventHandlers;

@Mod(value = WorldAwakenedConstants.MOD_ID, dist = Dist.CLIENT)
public final class WorldAwakenedClient {
    public WorldAwakenedClient(IEventBus modEventBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modEventBus.addListener(AscensionThemes::register);
        modEventBus.addListener(ProgressHud::keys);
        modEventBus.addListener(ProgressHud::layers);
        NeoForge.EVENT_BUS.addListener(ProgressHud::tick);
        NeoForge.EVENT_BUS.addListener(ProgressHud::logout);
        modEventBus.addListener(net.sprocketgames.worldawakened.client.render.MutationNameplates::register);
        NeoForge.EVENT_BUS.addListener(net.sprocketgames.worldawakened.client.render.MutationNameplates::frame);
        NeoForge.EVENT_BUS.addListener(net.sprocketgames.worldawakened.client.render.MutationNameplates::tick);
        NeoForge.EVENT_BUS.addListener(net.sprocketgames.worldawakened.client.render.MutationNameplates::leave);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,
                net.sprocketgames.worldawakened.client.render.MutationNameplates::render);
        WorldAwakenedOwnedClientVisualCarrierEventHandlers visualCarrierHandlers = new WorldAwakenedOwnedClientVisualCarrierEventHandlers();
        WorldAwakenedClientGlowStyleEventHandlers glowStyleHandlers = new WorldAwakenedClientGlowStyleEventHandlers();
        NeoForge.EVENT_BUS.addListener(visualCarrierHandlers::onComputeFogColor);
        NeoForge.EVENT_BUS.addListener(visualCarrierHandlers::onRenderFog);
        modEventBus.addListener(glowStyleHandlers::onRegisterRenderStateModifiers);
        NeoForge.EVENT_BUS.addListener(glowStyleHandlers::onEntityLeaveLevel);
        NeoForge.EVENT_BUS.addListener(glowStyleHandlers::onClientTickPost);
    }
}

