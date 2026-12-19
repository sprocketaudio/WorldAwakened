package net.sprocketgames.worldawakened.network.client;

import net.minecraft.client.Minecraft;
import net.sprocketgames.worldawakened.client.ascension.AscensionScreen;
import net.sprocketgames.worldawakened.client.ascension.AscensionThemes;
import net.sprocketgames.worldawakened.network.WorldAwakenedAscensionNoticePayload;
import net.sprocketgames.worldawakened.network.WorldAwakenedAscensionResultPayload;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload;

public final class WorldAwakenedClientAscensionPayloadHandler {
    private WorldAwakenedClientAscensionPayloadHandler() {
    }

    public static void handleFlaringEdge(net.sprocketgames.worldawakened.network.FlaringEdgePayload payload) {
        var client = Minecraft.getInstance();
        if (client.level == null) return;
        for (var point : payload.points()) {
            var particle = client.particleEngine.createParticle(net.minecraft.core.particles.ParticleTypes.FLAME,
                    point.x, point.y + 0.06, point.z, 0, 0, 0);
            if (particle != null) particle.setLifetime(2);
        }
    }

    public static void handleChargedStrike(net.sprocketgames.worldawakened.network.ChargedStrikePayload payload) {
        net.sprocketgames.worldawakened.client.render.ChargedStrikeVisual.show(payload);
    }
    public static void handleGuardOrbit(net.sprocketgames.worldawakened.network.GuardOrbitPayload payload) {
        var mc=net.minecraft.client.Minecraft.getInstance();
        if(mc.level==null) return;
        var mob=mc.level.getEntity(payload.entity());
        if(mob==null || !mob.isAlive()) return;
        double radius=Math.max(mob.getBbWidth()*.65,.45);
        for(int i=0;i<3;i++) {
            double angle=payload.time()*Math.PI/10+i*Math.PI*2/3;
            var particle=mc.particleEngine.createParticle(net.minecraft.core.particles.ParticleTypes.END_ROD,
                    mob.getX()+Math.cos(angle)*radius,mob.getY()+mob.getBbHeight()*.5,
                    mob.getZ()+Math.sin(angle)*radius,0,0,0);
            if(particle!=null) particle.setLifetime(2);
        }
    }
    public static void handleDetection(net.sprocketgames.worldawakened.network.DetectionPayload payload) {
        net.sprocketgames.worldawakened.client.render.DetectionOverlay.receive(payload);
    }

    public static void handleNarrative(net.sprocketgames.worldawakened.network.NarrativePayload payload) {
        net.sprocketgames.worldawakened.client.ascension.NarrativeClient.receive(payload);
    }

    public static void handleJournalStatus(net.sprocketgames.worldawakened.network.JournalStatus payload) {
        net.sprocketgames.worldawakened.client.ascension.ProgressHud.status(payload);
    }

    public static void handleClaim(net.sprocketgames.worldawakened.network.ClaimInspection payload) {
        if (Minecraft.getInstance().screen instanceof net.sprocketgames.worldawakened.client.ascension.JourneyScreen screen)
            screen.inspect(payload);
    }

    public static void handleJourney(net.sprocketgames.worldawakened.network.JourneyPayload payload) {
        if (Minecraft.getInstance().player != null && Minecraft.getInstance().screen == null) {
            var screen = new net.sprocketgames.worldawakened.client.ascension.JourneyScreen(payload);
            Minecraft.getInstance().setScreen(screen);
            if (Minecraft.getInstance().screen == screen && payload.token() != 0)
                net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(
                        new net.sprocketgames.worldawakened.network.JournalAck(payload.token()));
        }
    }

    public static void handleProgress(net.sprocketgames.worldawakened.network.ProgressHudPayload payload) {
        net.sprocketgames.worldawakened.client.ascension.ProgressHud.receive(payload);
    }

    public static void handleOpenOffer(WorldAwakenedOpenAscensionOfferPayload offer) {
        AscensionScreen.open(offer);
    }

    public static void handleResult(WorldAwakenedAscensionResultPayload result) {
        if (Minecraft.getInstance().screen instanceof AscensionScreen screen) screen.receive(result);
    }

    public static void handleNotice(WorldAwakenedAscensionNoticePayload notice) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.sendSystemMessage(notice.message(
                AscensionThemes.terminology(notice.theme(),notice.globalTheme(),"available"),
                AscensionThemes.terminology(notice.theme(),notice.globalTheme(),"queued")));
    }
}
