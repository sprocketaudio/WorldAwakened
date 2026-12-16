package net.sprocketgames.worldawakened.client.ascension;

import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.sprocketgames.worldawakened.narrative.NarrativeDefinition;
import net.sprocketgames.worldawakened.network.*;

public final class NarrativeClient {
    private NarrativeClient() {}
    private static String next="";
    private static int idle, cooldown, delay;
    private static Object level;

    static void clear() { next=""; level=null; idle=cooldown=delay=0; }

    static void update(JournalStatus status) {
        if (!next.equals(status.next()) || status.clearBanners()) idle=cooldown=0;
        next=status.next();
        delay=status.delay()/50;
    }

    static boolean danger() {
        var p=Minecraft.getInstance().player;
        return p==null || !p.isAlive() || !p.onGround() || p.isInWater() || p.isInLava() || p.isOnFire()
                || p.isPassenger() || p.isSleeping() || p.hurtTime>0 || p.isFallFlying();
    }

    static void tick(boolean clear) {
        if (next.isEmpty()) return;
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if (mc.level!=level) { level=mc.level; idle=0; }
        if (cooldown>0) cooldown--;
        if (!clear || danger() || p.tickCount<60 || p.isUsingItem() || p.getDeltaMovement().horizontalDistanceSqr()>.002
                || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown()) {
            idle=0;
            return;
        }
        if (++idle >= 60+delay && cooldown==0) {
            request(next,"auto",0);
            cooldown=200;
        }
    }

    static void request(String id,String operation,long token) {
        ClientPacketDistributor.sendToServer(new NarrativeRequest(id,operation,token));
    }

    public static void receive(NarrativePayload packet) {
        var mc=Minecraft.getInstance();
        if (mc.player==null) return;
        boolean automatic=packet.mode().equals("auto");
        boolean reading=packet.mode().equals("field") || packet.mode().equals("recap");
        boolean manual=reading || packet.mode().equals("manual") || packet.mode().equals("replay");
        if (manual ? !(mc.screen instanceof JourneyScreen) : mc.screen!=null) return;
        if (automatic && (danger() || mc.options.hideGui || idle<60 || mc.getOverlay()!=null)) return;
        var story=NarrativeDefinition.parse(JsonParser.parseString(packet.json()).getAsJsonObject());
        if (automatic && !story.id().toString().equals(next)) return;
        var screen=new NarrativeScreen(mc.screen,story,packet.theme(),packet.mode(),reading?0:packet.token());
        if (reading) {
            var parent=(JourneyScreen)mc.screen;
            mc.setScreen(screen);
            if (mc.screen==screen && packet.mode().equals("field")) {
                parent.fieldRead(story.id().toString());
                request(story.id().toString(),"field_read",packet.token());
            }
            return;
        }
        mc.setScreen(screen);
        if (mc.screen==screen && packet.token()!=0) {
            request(story.id().toString(),"view",packet.token());
            if (automatic) next="";
        }
    }
}
