package net.tracen.umapyoi.race;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.race.track.TrackDeck;
import net.tracen.umapyoi.race.track.TrackGeometry;

/**
 * The underground passage between the stand and the deck across the course: whoever walks into the doorway
 * at one end comes out at the other. Not for anyone in the stalls or running.
 */
@EventBusSubscriber(modid = Umapyoi.MODID)
final class RacePassage {
    private static final int EVERY = 4;
    /** After coming through, the doorways leave you alone this long. */
    private static final int REST_TICKS = 40;
    private static final Map<UUID, Long> rested = new HashMap<>();

    private RacePassage() {
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        ServerLevel level = RaceWorld.level(event.getServer());
        if (level == null || level.players().isEmpty() || level.getGameTime() % EVERY != 0)
            return;
        RacecourseData data = RacecourseData.get(level);
        TrackGeometry course = data.baseTrack();
        if (!data.built() || course == null)
            return;
        BlockPos origin = data.origin();
        RaceSession session = RaceSession.current();
        long now = level.getGameTime();
        for (ServerPlayer player : level.players()) {
            if (RaceMeeting.bound(player) || session != null && session.running(player) || rested.getOrDefault(player.getUUID(), 0L) > now)
                continue;
            TrackDeck.Door door = TrackDeck.doorAt(course, player.getX() - origin.getX(), player.getY() - origin.getY(), player.getZ() - origin.getZ());
            if (door == null)
                continue;
            TrackDeck.Door to = door == TrackDeck.Door.STAND ? TrackDeck.Door.DECK : TrackDeck.Door.STAND;
            TrackGeometry.Point at = TrackDeck.arrival(course, to);
            player.teleportTo(level, origin.getX() + at.x(), origin.getY() + TrackDeck.arrivalHeight(to), origin.getZ() + at.z(), at.yaw(), 0);
            player.playNotifySound(SoundEvents.WOODEN_DOOR_CLOSE, SoundSource.PLAYERS, 0.7F, 1.1F);
            rested.put(player.getUUID(), now + REST_TICKS);
        }
        rested.values().removeIf(until -> until < now);
    }
}
