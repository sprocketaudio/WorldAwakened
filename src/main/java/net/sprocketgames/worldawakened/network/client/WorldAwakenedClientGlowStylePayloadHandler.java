package net.sprocketgames.worldawakened.network.client;
import net.sprocketgames.worldawakened.network.WorldAwakenedGlowStylePayload;
import net.sprocketgames.worldawakened.client.render.WorldAwakenedClientGlowStyleService;
public final class WorldAwakenedClientGlowStylePayloadHandler {
 private WorldAwakenedClientGlowStylePayloadHandler(){}
 public static void handleGlowStyleState(WorldAwakenedGlowStylePayload payload) {
  if(payload.styles().isEmpty()) WorldAwakenedClientGlowStyleService.removeGlowStyle(payload.entityId());
  else WorldAwakenedClientGlowStyleService.upsertGlowStyles(payload);
 }
}
