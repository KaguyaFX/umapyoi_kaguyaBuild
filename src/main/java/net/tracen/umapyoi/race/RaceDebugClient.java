package net.tracen.umapyoi.race;

import java.util.HashMap;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;

/** On the client: the latest race debug overlay numbers ({@link RaceDebugPayload}), by entity id. */
public final class RaceDebugClient {
    /** Numbers older than this (ticks) aren't shown: the race is over or the overlay was turned off. */
    private static final int STALE = 20;
    private static final Map<Integer, RaceDebugPayload.Entry> ENTRIES = new HashMap<>();
    private static long receivedAt = Long.MIN_VALUE;

    private RaceDebugClient() {
    }

    static void set(RaceDebugPayload payload) {
        ENTRIES.clear();
        for (RaceDebugPayload.Entry entry : payload.entries())
            ENTRIES.put(entry.entity(), entry);
        receivedAt = now();
    }

    private static long now() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level == null ? 0 : minecraft.level.getGameTime();
    }

    /** What to show over this entity; null for nothing. */
    @Nullable
    public static RaceDebugPayload.Entry get(int entity) {
        if (now() - receivedAt > STALE)
            return null;
        return ENTRIES.get(entity);
    }

    /** The translation key of what a computer runner is doing. */
    public static String doingKey(int doing) {
        RaceAi.Doing[] all = RaceAi.Doing.values();
        String name = doing >= 0 && doing < all.length ? all[doing].name() : "player";
        return "umapyoi.race.debug.doing." + name.toLowerCase(java.util.Locale.ROOT);
    }
}
