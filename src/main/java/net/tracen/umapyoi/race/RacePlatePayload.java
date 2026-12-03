package net.tracen.umapyoi.race;

import net.minecraft.Util;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.tracen.umapyoi.Umapyoi;

/**
 * Server to client, to those in the race world: the plate at the top of the screen (what the boss bar used to
 * say). Sent every half second while there's a meeting.
 *
 * @param ranking  the race's grade, as {@code RaceRanking.ordinal()}
 * @param status   what's going on, without the race's name
 * @param color    the bar's colour: 0 green, 1 gold, 2 red, 3 teal
 * @param progress how full the bar is
 */
public record RacePlatePayload(boolean shown, Component name, int ranking, Component status, int color, float progress) implements CustomPacketPayload {
    public static final Type<RacePlatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_plate"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RacePlatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, RacePlatePayload::shown,
            ComponentSerialization.TRUSTED_STREAM_CODEC, RacePlatePayload::name,
            ByteBufCodecs.VAR_INT, RacePlatePayload::ranking,
            ComponentSerialization.TRUSTED_STREAM_CODEC, RacePlatePayload::status,
            ByteBufCodecs.VAR_INT, RacePlatePayload::color,
            ByteBufCodecs.FLOAT, RacePlatePayload::progress,
            RacePlatePayload::new);
    public static final RacePlatePayload NONE = new RacePlatePayload(false, Component.empty(), 0, Component.empty(), 0, 0);

    private static RacePlatePayload latest = NONE;
    /** When the plate last came up, for its slide in. */
    private static long shownAt;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(RacePlatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (payload.shown() && !latest.shown())
                shownAt = Util.getMillis();
            latest = payload;
        });
    }

    /** What this client was last told. */
    public static RacePlatePayload latest() {
        return latest;
    }

    public static long shownAt() {
        return shownAt;
    }

    /** On leaving the server. */
    public static void forget() {
        latest = NONE;
    }
}
