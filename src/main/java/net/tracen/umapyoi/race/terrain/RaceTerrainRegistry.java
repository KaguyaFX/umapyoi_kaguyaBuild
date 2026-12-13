package net.tracen.umapyoi.race.terrain;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.tracen.umapyoi.Umapyoi;

/** The race world's own generator ({@link RaceTerrainGenerator}), as the dimension's file names it: umapyoi:race_terrain. */
public final class RaceTerrainRegistry {
    public static final DeferredRegister<MapCodec<? extends ChunkGenerator>> CHUNK_GENERATORS = DeferredRegister.create(Registries.CHUNK_GENERATOR,
            Umapyoi.MODID);
    public static final DeferredHolder<MapCodec<? extends ChunkGenerator>, MapCodec<RaceTerrainGenerator>> RACE_TERRAIN = CHUNK_GENERATORS
            .register("race_terrain", () -> RaceTerrainGenerator.CODEC);

    private RaceTerrainRegistry() {
    }
}
