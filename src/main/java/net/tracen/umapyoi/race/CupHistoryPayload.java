package net.tracen.umapyoi.race;

import java.util.List;
import java.util.Optional;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.race.CupViewPayload.View;

/** The player's last finished circuits, newest first, and their personal best. */
public record CupHistoryPayload(List<Entry> last, Optional<Entry> best) implements CustomPacketPayload {
    public static final Type<CupHistoryPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "cup_history"));
    public static final StreamCodec<FriendlyByteBuf, CupHistoryPayload> STREAM_CODEC = StreamCodec.composite(
            Entry.STREAM_CODEC.apply(ByteBufCodecs.list(CupRuns.KEPT)), CupHistoryPayload::last,
            ByteBufCodecs.optional(Entry.STREAM_CODEC), CupHistoryPayload::best,
            CupHistoryPayload::new);

    /** @param time when the circuit ended, in milliseconds since 1970 */
    public record Entry(long time, View run) {
        private static final StreamCodec<FriendlyByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_LONG, Entry::time,
                View.STREAM_CODEC, Entry::run,
                Entry::new);

        Entry(CupRuns.Past past) {
            this(past.time(), View.of(past.run(), false));
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(CupHistoryPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> net.tracen.umapyoi.client.screen.CupScreen.receive(payload));
    }
}
