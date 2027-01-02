package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.List;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.tracen.umapyoi.Umapyoi;

/**
 * Server to an operator who turned the race debug overlay on ({@code /umapyoi race debug}), a few times a second
 * while a race runs: what each runner is doing, for drawing over them.
 */
public record RaceDebugPayload(List<Entry> entries) implements CustomPacketPayload {
    /** The field's pacemaker. */
    public static final int PACEMAKER = 1;
    /** Clear of the rest... */
    public static final int CLEAR = 2;
    /** ...and being chased (otherwise let go). */
    public static final int CHASED = 4;
    /** In a fight for position, in a duel. */
    public static final int FIGHT = 8, DUEL = 16;
    /** What she gets wrong with her action points: keeping too little for the final leg, sparing it until the last spurt, spending the rest at once,
     * getting stamina back too late, hindering whoever is near. */
    public static final int KEEPS_TOO_LITTLE = 32, SPENDS_AT_ONCE = 64, STARTS_TOO_LATE = 128, RESTS_TOO_LATE = 256, HINDERS_ANYBODY = 512;

    /**
     * One runner.
     *
     * @param entity  her figure's (or the player's) entity id
     * @param doing   {@link RaceAi.Doing} ordinal; -1 for a player
     * @param stamina left, a fraction of her stamina
     * @param keeping what she keeps for the final leg, a fraction (0 for a player)
     * @param aim     where across the course she's heading (NaN for a player)
     * @param blocker the entity id of who holds her up; -1 for nobody
     * @param flags   {@link #PACEMAKER} and the others
     * @param points  her action points; -1 for a player and for a runner without skills
     * @param kept    those she keeps for the final leg
     * @param change  what she can spend before it
     */
    public record Entry(int entity, int doing, float stamina, float keeping, float aim, int blocker, int flags, int points, int kept, int change) {
    }

    public static final Type<RaceDebugPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_debug"));
    public static final StreamCodec<ByteBuf, RaceDebugPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeShort(p.entries.size());
                for (Entry e : p.entries) {
                    buf.writeInt(e.entity);
                    buf.writeByte(e.doing);
                    buf.writeFloat(e.stamina);
                    buf.writeFloat(e.keeping);
                    buf.writeFloat(e.aim);
                    buf.writeInt(e.blocker);
                    buf.writeShort(e.flags);
                    buf.writeInt(e.points);
                    buf.writeInt(e.kept);
                    buf.writeInt(e.change);
                }
            },
            buf -> {
                int size = buf.readShort();
                List<Entry> entries = new ArrayList<>(size);
                for (int i = 0; i < size; i++)
                    entries.add(new Entry(buf.readInt(), buf.readByte(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readInt(),
                            buf.readShort(), buf.readInt(), buf.readInt(), buf.readInt()));
                return new RaceDebugPayload(entries);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(RaceDebugPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> RaceDebugClient.set(payload));
    }
}
