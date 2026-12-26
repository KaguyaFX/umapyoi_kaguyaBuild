package net.tracen.umapyoi.race;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import org.jetbrains.annotations.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.tracen.umapyoi.Umapyoi;

/** Each player's current circuit, their last finished ones and the best of all, kept in the overworld between meetings. */
final class CupRuns extends SavedData {
    static final int KEPT = 10;

    /** @param time when it was over, in milliseconds since 1970 */
    record Past(long time, CupRun run) {
        static final Codec<Past> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.LONG.fieldOf("time").forGetter(Past::time),
                CupRun.CODEC.fieldOf("run").forGetter(Past::run)
        ).apply(instance, Past::new));
    }

    /** @param previous the best score before this one */
    record Best(Past past, int previous) {
        static final Codec<Best> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Past.CODEC.fieldOf("past").forGetter(Best::past),
                Codec.INT.fieldOf("previous").forGetter(Best::previous)
        ).apply(instance, Best::new));

        int score() {
            return past.run().total();
        }
    }

    private final Map<UUID, CupRun> runs = new HashMap<>();
    private final Map<UUID, List<Past>> history = new HashMap<>();
    private final Map<UUID, Best> bests = new HashMap<>();

    static CupRuns get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(CupRuns::new, CupRuns::load, null), "umapyoi_cup_runs");
    }

    @Nullable
    CupRun run(UUID player) {
        return runs.get(player);
    }

    /** The last {@link #KEPT} finished circuits, the newest first. */
    List<Past> history(UUID player) {
        return history.getOrDefault(player, List.of());
    }

    /** Kept however long ago it was; null before the first circuit that scored. */
    @Nullable
    Best best(UUID player) {
        return bests.get(player);
    }

    void put(UUID player, CupRun run) {
        runs.put(player, run);
        if (run.over()) {
            Past past = new Past(System.currentTimeMillis(), run.withoutSnapshot());
            history.put(player, Stream.concat(Stream.of(past), history(player).stream()).limit(KEPT).toList());
            Best best = best(player);
            int previous = best == null ? 0 : best.score();
            if (run.total() > previous)
                bests.put(player, new Best(past, previous));
        }
        setDirty();
    }

    void remove(UUID player) {
        runs.remove(player);
        setDirty();
    }

    private static CupRuns load(CompoundTag tag, HolderLookup.Provider registries) {
        CupRuns data = new CupRuns();
        RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
        CompoundTag runs = tag.getCompound("runs");
        for (String player : runs.getAllKeys())
            CupRun.CODEC.parse(ops, runs.get(player))
                    .resultOrPartial(problem -> Umapyoi.getLogger().warn("Left out a saved circuit: {}", problem))
                    .ifPresent(run -> data.runs.put(UUID.fromString(player), run));
        CompoundTag history = tag.getCompound("history");
        for (String player : history.getAllKeys())
            Past.CODEC.listOf().parse(ops, history.get(player))
                    .resultOrPartial(problem -> Umapyoi.getLogger().warn("Left out finished circuits: {}", problem))
                    .ifPresent(past -> data.history.put(UUID.fromString(player), past));
        CompoundTag bests = tag.getCompound("bests");
        for (String player : bests.getAllKeys())
            Best.CODEC.parse(ops, bests.get(player))
                    .resultOrPartial(problem -> Umapyoi.getLogger().warn("Left out a circuit record: {}", problem))
                    .ifPresent(best -> data.bests.put(UUID.fromString(player), best));
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
        CompoundTag entries = new CompoundTag();
        runs.forEach((player, run) -> entries.put(player.toString(), CupRun.CODEC.encodeStart(ops, run).getOrThrow()));
        tag.put("runs", entries);
        CompoundTag finished = new CompoundTag();
        history.forEach((player, past) -> finished.put(player.toString(), Past.CODEC.listOf().encodeStart(ops, past).getOrThrow()));
        tag.put("history", finished);
        CompoundTag scores = new CompoundTag();
        bests.forEach((player, best) -> scores.put(player.toString(), Best.CODEC.encodeStart(ops, best).getOrThrow()));
        tag.put("bests", scores);
        return tag;
    }
}
