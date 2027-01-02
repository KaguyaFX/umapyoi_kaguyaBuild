package net.tracen.umapyoi.race;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.tracen.umapyoi.Umapyoi;

/**
 * Client to server: how long this player took to get out of the stall, by their own clock (the server would add the
 * network's time). Only the commentator goes by it.
 */
public record RaceStartPayload(float seconds) implements CustomPacketPayload {
    public static final Type<RaceStartPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_start"));
    public static final StreamCodec<ByteBuf, RaceStartPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, RaceStartPayload::seconds,
            RaceStartPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(RaceStartPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> RaceMeeting.leftStall((ServerPlayer) context.player(), payload.seconds));
    }
}
