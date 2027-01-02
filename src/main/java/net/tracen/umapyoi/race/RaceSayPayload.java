package net.tracen.umapyoi.race;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.Util;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.tracen.umapyoi.Umapyoi;

/**
 * Server to client: a line the commentator begins ({@link RaceCommentary.Line}), without its words, so everyone gets it in
 * their language. Those still running get the loud ones only.
 *
 * @param pick which of the situation's sentences, counted round
 */
public record RaceSayPayload(String kind, String how, int pick, List<Integer> gates, List<Integer> numbers, boolean loud) implements CustomPacketPayload {
    public static final Type<RaceSayPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_say"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RaceSayPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, RaceSayPayload::kind,
            ByteBufCodecs.STRING_UTF8, RaceSayPayload::how,
            ByteBufCodecs.VAR_INT, RaceSayPayload::pick,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), RaceSayPayload::gates,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), RaceSayPayload::numbers,
            ByteBufCodecs.BOOL, RaceSayPayload::loud,
            RaceSayPayload::new);

    /** One subtitle at a time, including the talk before the race. */
    @Nullable
    private static CustomPacketPayload latest;
    private static long shownAt;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(CustomPacketPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            latest = payload;
            shownAt = Util.getMillis();
        });
    }

    @Nullable
    public static CustomPacketPayload latest() {
        return latest;
    }

    public static long shownAt() {
        return shownAt;
    }

    public static void forget() {
        latest = null;
    }
}
