package net.sprocketgames.worldawakened.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.sprocketgames.worldawakened.WorldAwakenedConstants;
import net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionService.ChooseResult;
import net.sprocketgames.worldawakened.ascension.WorldAwakenedAscensionService.ChooseStatus;

/** Correlate a reply with a single attempt, even if an offer was closed and reopened in transit. */
public record WorldAwakenedAscensionResultPayload(
        String offerInstanceId, String rewardId, String requestId, boolean success, String messageKey, boolean close)
        implements CustomPacketPayload {
    public static final Type<WorldAwakenedAscensionResultPayload> TYPE =
            new Type<>(WorldAwakenedConstants.id("ascension_result"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WorldAwakenedAscensionResultPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, WorldAwakenedAscensionResultPayload::offerInstanceId,
                    ByteBufCodecs.STRING_UTF8, WorldAwakenedAscensionResultPayload::rewardId,
                    ByteBufCodecs.STRING_UTF8, WorldAwakenedAscensionResultPayload::requestId,
                    ByteBufCodecs.BOOL, WorldAwakenedAscensionResultPayload::success,
                    ByteBufCodecs.STRING_UTF8, WorldAwakenedAscensionResultPayload::messageKey,
                    ByteBufCodecs.BOOL, WorldAwakenedAscensionResultPayload::close,
                    WorldAwakenedAscensionResultPayload::new);

    public static WorldAwakenedAscensionResultPayload reply(
            WorldAwakenedSelectAscensionRewardPayload request, ChooseResult result) {
        boolean accepted = result.status() == ChooseStatus.ACCEPTED;
        String reason = switch (result.detail()) {
            case "reward_ineligible" -> "ineligible";
            case "ascension_disabled" -> "disabled";
            case "pending_instance_missing_or_stale" -> "stale";
            case "offer_or_reward_missing", "view_expired" -> "changed";
            default -> "invalid";
        };
        return new WorldAwakenedAscensionResultPayload(request.offerInstanceId(), request.rewardId(),
                request.requestId(), accepted, accepted ? "" : "worldawakened.ascension.rejected." + reason,
                !accepted && !reason.equals("ineligible"));
    }

    @Override
    public Type<WorldAwakenedAscensionResultPayload> type() {
        return TYPE;
    }
}
