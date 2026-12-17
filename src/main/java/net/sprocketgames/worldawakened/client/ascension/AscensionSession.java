package net.sprocketgames.worldawakened.client.ascension;

import java.util.UUID;
import net.sprocketgames.worldawakened.network.WorldAwakenedAscensionResultPayload;
import net.sprocketgames.worldawakened.network.WorldAwakenedOpenAscensionOfferPayload;
import net.sprocketgames.worldawakened.network.WorldAwakenedSelectAscensionRewardPayload;

/** Client state for exactly one opening. Preview cannot produce a claim packet. */
final class AscensionSession {
    final WorldAwakenedOpenAscensionOfferPayload offer;
    final boolean preview;
    private int selected = -1;
    private String request;
    private boolean complete;
    private boolean stale;
    private String failure = "";

    AscensionSession(WorldAwakenedOpenAscensionOfferPayload offer, boolean preview) {
        this.offer = offer;
        this.preview = preview;
    }

    int selected() { return selected; }
    boolean waiting() { return request != null; }
    boolean complete() { return complete; }
    String failure() { return failure; }
    boolean locked() { return waiting() || complete || stale; }

    void select(int index) {
        if (offer.instanceId().isEmpty() || locked() || index < 0 || index >= offer.choices().size()) return;
        selected = index;
        failure = "";
    }

    WorldAwakenedSelectAscensionRewardPayload confirm() {
        if (offer.instanceId().isEmpty() || locked() || selected < 0) return null;
        if (preview) {
            complete = true;
            return null;
        }
        request = UUID.randomUUID().toString();
        return new WorldAwakenedSelectAscensionRewardPayload(offer.instanceId(),
                offer.choices().get(selected).id(),request,offer.revision());
    }

    boolean receive(WorldAwakenedAscensionResultPayload reply) {
        if (!waiting() || !request.equals(reply.requestId()) || !offer.instanceId().equals(reply.offerInstanceId())
                || !offer.choices().get(selected).id().equals(reply.rewardId())) return false;
        request = null;
        complete = reply.success();
        stale = reply.close() && !complete;
        if (!complete) {
            failure = reply.messageKey();
            selected = -1;
        }
        return true;
    }
}
