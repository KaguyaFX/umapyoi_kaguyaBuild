package net.tracen.umapyoi.race;

import java.util.Optional;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.tracen.umapyoi.Umapyoi;

/** A choice at the circuit machine. Only START carries settings. */
public record CupActionPayload(Action action, Optional<CupDraw> settings) implements CustomPacketPayload {
    public enum Action {
        START, NEXT, ABANDON, CLOSE, HISTORY
    }

    public static final Type<CupActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "cup_action"));
    public static final StreamCodec<FriendlyByteBuf, CupActionPayload> STREAM_CODEC = StreamCodec.composite(
            NeoForgeStreamCodecs.enumCodec(Action.class), CupActionPayload::action,
            ByteBufCodecs.optional(CupDraw.STREAM_CODEC), CupActionPayload::settings,
            CupActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(CupActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player)
                Cup.action(player, payload);
        });
    }
}
