package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.utils.RaceRanking;
import net.tracen.umapyoi.utils.Surface;

/** The entrant's circuit as it can be shown now. */
public record CupViewPayload(boolean show, boolean busy, int best, Optional<View> run, Optional<Component> notice) implements CustomPacketPayload {
    public static final Type<CupViewPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "cup_view"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CupViewPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, CupViewPayload::show,
            ByteBufCodecs.BOOL, CupViewPayload::busy,
            ByteBufCodecs.VAR_INT, CupViewPayload::best,
            ByteBufCodecs.optional(View.STREAM_CODEC), CupViewPayload::run,
            ByteBufCodecs.optional(ComponentSerialization.TRUSTED_STREAM_CODEC), CupViewPayload::notice,
            CupViewPayload::new);
    static final CupViewPayload CLOSE = new CupViewPayload(false, false, 0, Optional.empty(), Optional.empty());

    /** A hidden race stays blank until it has a result, even if the circuit ends early. */
    public record View(int id, ResourceLocation horse, CupDraw settings, double runFactor, List<Optional<Leg>> legs,
            List<Result> results, boolean over, boolean record) {
        static final StreamCodec<FriendlyByteBuf, View> STREAM_CODEC = StreamCodec.of(
                (buf, view) -> {
                    buf.writeInt(view.id);
                    buf.writeResourceLocation(view.horse);
                    CupDraw.STREAM_CODEC.encode(buf, view.settings);
                    buf.writeDouble(view.runFactor);
                    buf.writeCollection(view.legs, (b, leg) -> b.writeOptional(leg, Leg::write));
                    buf.writeCollection(view.results, (b, result) -> {
                        b.writeVarInt(result.place);
                        b.writeVarInt(result.points);
                    });
                    buf.writeBoolean(view.over);
                    buf.writeBoolean(view.record);
                },
                buf -> new View(buf.readInt(), buf.readResourceLocation(), CupDraw.STREAM_CODEC.decode(buf), buf.readDouble(),
                        buf.readList(b -> b.readOptional(Leg::read)), buf.readList(b -> new Result(b.readVarInt(), b.readVarInt())),
                        buf.readBoolean(), buf.readBoolean()));

        public int score() {
            return results.stream().mapToInt(Result::points).sum();
        }

        static View of(CupRun run, boolean record) {
            List<Optional<Leg>> legs = new ArrayList<>();
            for (int i = 0; i < run.legs().size(); i++)
                legs.add(run.hidden() && i >= run.results().size() ? Optional.empty() : Optional.of(new Leg(run.legs().get(i))));
            List<Result> results = run.results().stream().map(result -> new Result(result.place(), result.points())).toList();
            return new View(run.id(), run.horse(), run.settings(), run.runFactor(), legs, results, run.over(), record);
        }
    }

    public record Result(int place, int points) {
    }

    /** Only the details on the race card. */
    public record Leg(ResourceLocation race, RaceRanking ranking, ResourceLocation field, Surface surface,
            int meters, int level, RaceWeather weather, List<CupCondition> conditions) {
        private Leg(CupLeg leg) {
            this(leg.race(), leg.ranking(), leg.field(), leg.surface(), leg.meters(), leg.level(), leg.weather(), leg.conditions());
        }

        private static void write(FriendlyByteBuf buf, Leg leg) {
            buf.writeResourceLocation(leg.race);
            buf.writeEnum(leg.ranking);
            buf.writeResourceLocation(leg.field);
            buf.writeEnum(leg.surface);
            buf.writeVarInt(leg.meters);
            buf.writeVarInt(leg.level);
            buf.writeEnum(leg.weather);
            buf.writeCollection(leg.conditions, FriendlyByteBuf::writeEnum);
        }

        private static Leg read(FriendlyByteBuf buf) {
            return new Leg(buf.readResourceLocation(), buf.readEnum(RaceRanking.class), buf.readResourceLocation(),
                    buf.readEnum(Surface.class), buf.readVarInt(), buf.readVarInt(), buf.readEnum(RaceWeather.class),
                    buf.readList(b -> b.readEnum(CupCondition.class)));
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(CupViewPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> net.tracen.umapyoi.client.screen.CupScreen.receive(payload));
    }
}
