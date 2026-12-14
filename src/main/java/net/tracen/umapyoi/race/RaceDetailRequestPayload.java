package net.tracen.umapyoi.race;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.tracen.umapyoi.Umapyoi;

/** Client to server: the runner opened her own race details. */
public record RaceDetailRequestPayload(ResourceLocation race, int gate) implements CustomPacketPayload {
    public static final Type<RaceDetailRequestPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_detail_request"));
    public static final StreamCodec<FriendlyByteBuf, RaceDetailRequestPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeResourceLocation(p.race);
                buf.writeVarInt(p.gate);
            },
            buf -> new RaceDetailRequestPayload(buf.readResourceLocation(), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(RaceDetailRequestPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player)
                RaceMeeting.sendDetails(player, payload);
        });
    }
}
