package net.tracen.umapyoi.race;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.tracen.umapyoi.Umapyoi;

/** Sent once at the gates with the runner's course and the distance to the finish in blocks. */
public record RaceCoursePayload(CourseShape shape, float distance) implements CustomPacketPayload {
    public static final Type<RaceCoursePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_course"));
    public static final StreamCodec<FriendlyByteBuf, RaceCoursePayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                p.shape.write(buf);
                buf.writeFloat(p.distance);
            },
            buf -> new RaceCoursePayload(CourseShape.read(buf), buf.readFloat()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(RaceCoursePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> RaceClientState.course(payload));
    }
}
