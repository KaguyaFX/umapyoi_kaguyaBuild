package net.tracen.umapyoi.race;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.tracen.umapyoi.Umapyoi;

/**
 * Server to client, to a runner who has just crossed the line: what the result card shows at once.
 *
 * @param margin  seconds to the one just ahead, or to the second for the winner; below 0 when there's none
 * @param top     the best speed she reached, blocks a second
 * @param stamina what was left of it at the line, 0 to 1
 */
public record RaceFinishPayload(int place, int field, float time, float margin, boolean solo, float top, float stamina) implements CustomPacketPayload {
    public static final Type<RaceFinishPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_finish"));
    public static final StreamCodec<ByteBuf, RaceFinishPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        buf.writeInt(p.place);
        buf.writeInt(p.field);
        buf.writeFloat(p.time);
        buf.writeFloat(p.margin);
        buf.writeBoolean(p.solo);
        buf.writeFloat(p.top);
        buf.writeFloat(p.stamina);
    }, buf -> new RaceFinishPayload(buf.readInt(), buf.readInt(), buf.readFloat(), buf.readFloat(), buf.readBoolean(), buf.readFloat(), buf.readFloat()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(RaceFinishPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> net.tracen.umapyoi.client.race.RaceResultCard.finished(payload));
    }
}
