package net.tracen.umapyoi.race;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.tracen.umapyoi.Umapyoi;

/**
 * Starts a race world made by an older version (a flat world, its ground at y = -60) again, once, before it loads.
 * Minecraft gives an existing world's race world the new terrain generator, but the chunks already made stay flat,
 * and venues are built at the terrain's base (y = 64): on an old race world they would float over the old ground.
 * The race world holds nothing of the players' (their stashed belongings, accounts and mail are kept elsewhere), so
 * its chunks and its course record are deleted and it is made again from the new terrain; its venue is built before
 * the next race as in a new world. A player who left the game in there is sent home on logging in as always
 * ({@link RaceStash}). A marker file says the race world is a new one: the check costs one file lookup a start.
 */
@EventBusSubscriber(modid = Umapyoi.MODID)
public final class RaceWorldUpgrade {
    private static final Logger LOGGER = LogUtils.getLogger();
    /** In the race world's folder: written once the race world is made by the new terrain generator. */
    private static final String MARKER = "umapyoi_race_terrain";
    /** What an old race world is made again without: its chunks, its entities, its points of interest, its course record. */
    private static final List<String> CHUNKS = List.of("region", "entities", "poi");
    private static final String COURSE_RECORD = "data/umapyoi_racecourse.dat";

    private RaceWorldUpgrade() {
    }

    @SubscribeEvent
    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        Path folder = DimensionType.getStorageFolder(RaceWorld.RACECOURSE, event.getServer().getWorldPath(LevelResource.ROOT));
        Path marker = folder.resolve(MARKER);
        if (Files.exists(marker))
            return;
        try {
            if (hasChunks(folder)) {
                for (String part : CHUNKS)
                    delete(folder.resolve(part));
                Files.deleteIfExists(folder.resolve(COURSE_RECORD));
                LOGGER.info("The race world was made by an older version (flat ground): made again with the new terrain");
            }
            Files.createDirectories(folder);
            Files.writeString(marker, "The race world is made by umapyoi:race_terrain (NewGen 0.2.0 and later).\n");
        } catch (IOException e) {
            LOGGER.error("Couldn't start the old race world again", e);
        }
    }

    private static boolean hasChunks(Path folder) throws IOException {
        Path region = folder.resolve("region");
        if (!Files.isDirectory(region))
            return false;
        try (Stream<Path> files = Files.list(region)) {
            return files.findAny().isPresent();
        }
    }

    private static void delete(Path path) throws IOException {
        if (!Files.exists(path))
            return;
        try (Stream<Path> all = Files.walk(path)) {
            for (Path p : all.sorted(Comparator.reverseOrder()).toList())
                Files.delete(p);
        }
    }
}
