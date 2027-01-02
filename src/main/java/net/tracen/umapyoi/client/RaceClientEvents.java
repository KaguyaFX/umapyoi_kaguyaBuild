package net.tracen.umapyoi.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.race.RaceBetClient;
import net.tracen.umapyoi.race.RaceClientState;
import net.tracen.umapyoi.race.RaceMeetingClient;

/** Keeps the race clocks to the game's time, and forgets the race state when leaving a world. */
@EventBusSubscriber(modid = Umapyoi.MODID, value = Dist.CLIENT)
public final class RaceClientEvents {
    private RaceClientEvents() {
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Pre event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null)
            RaceMeetingClient.time(level.getGameTime());
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        RaceClientState.reset();
        RaceStart.forget();
        RaceMeetingClient.reset();
        RaceBetClient.reset();
        net.tracen.umapyoi.race.RacePlatePayload.forget();
        net.tracen.umapyoi.race.RaceSayPayload.forget();
    }
}
