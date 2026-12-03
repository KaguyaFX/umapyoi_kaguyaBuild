package net.tracen.umapyoi.race;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.tracen.umapyoi.Umapyoi;

/**
 * The join window, both ways. Client to server: {@link #ASK} (the key was pressed), {@link #ENTER} or
 * {@link #WATCH}. Server to client, answering ASK: whether this player may enter now, and why not.
 *
 * @param action  what the client asks for; {@link #ANSWER} from the server
 * @param entered the player is already entered
 * @param problem why they can't enter, or empty
 */
public record RaceJoinPayload(int action, boolean entered, Component problem) implements CustomPacketPayload {
    public static final int ASK = 0, ENTER = 1, WATCH = 2, ANSWER = 3;
    public static final Type<RaceJoinPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_join"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RaceJoinPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RaceJoinPayload::action,
            ByteBufCodecs.BOOL, RaceJoinPayload::entered,
            ComponentSerialization.TRUSTED_STREAM_CODEC, RaceJoinPayload::problem,
            RaceJoinPayload::new);

    public static RaceJoinPayload ask(int action) {
        return new RaceJoinPayload(action, false, Component.empty());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(RaceJoinPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player))
                return;
            switch (payload.action()) {
                case ASK -> {
                    if (RaceMeeting.active()) {
                        Component problem = RaceMeeting.joinProblem(player);
                        PacketDistributor.sendToPlayer(player,
                                new RaceJoinPayload(ANSWER, RaceMeeting.entered(player), problem == null ? Component.empty() : problem));
                    } else {
                        player.displayClientMessage(Component.translatable("umapyoi.meeting.problem.none"), true);
                    }
                }
                case ENTER -> tell(player, RaceMeeting.enter(player));
                case WATCH -> tell(player, RaceMeeting.watch(player));
                default -> {
                }
            }
        });
    }

    private static void tell(ServerPlayer player, Component problem) {
        if (problem != null)
            player.displayClientMessage(problem, true);
    }

    public static void handleClient(RaceJoinPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> net.tracen.umapyoi.client.screen.RaceJoinScreen.open(payload));
    }
}
