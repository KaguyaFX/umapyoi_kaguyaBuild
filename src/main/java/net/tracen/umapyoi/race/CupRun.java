package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** One horse's circuit. The next race is the first one without a result. */
record CupRun(int id, long seed, ResourceLocation horse, Optional<ItemStack> snapshot, CupDraw settings,
        double runFactor, List<CupLeg> legs, List<Result> results, boolean over) {
    record Result(int place, int points) {
        static final Codec<Result> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.fieldOf("place").forGetter(Result::place),
                Codec.INT.fieldOf("points").forGetter(Result::points)
        ).apply(instance, Result::new));
    }

    static final Codec<CupRun> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("id").forGetter(CupRun::id),
            Codec.LONG.fieldOf("seed").forGetter(CupRun::seed),
            ResourceLocation.CODEC.fieldOf("horse").forGetter(CupRun::horse),
            ItemStack.CODEC.optionalFieldOf("snapshot").forGetter(CupRun::snapshot),
            CupDraw.CODEC.fieldOf("settings").forGetter(CupRun::settings),
            Codec.DOUBLE.fieldOf("run_factor").forGetter(CupRun::runFactor),
            CupLeg.CODEC.listOf(CupDraw.COUNT, CupDraw.COUNT).fieldOf("legs").forGetter(CupRun::legs),
            Result.CODEC.listOf().fieldOf("results").forGetter(CupRun::results),
            Codec.BOOL.fieldOf("over").forGetter(CupRun::over)
    ).apply(instance, CupRun::new));

    boolean hidden() {
        return settings.hidden();
    }

    List<CupCondition> rules() {
        return settings.rules();
    }

    CupLeg next() {
        return legs.get(results.size());
    }

    int total() {
        return results.stream().mapToInt(Result::points).sum();
    }

    /** As it is kept once it is over: the horse's soul isn't needed any more. */
    CupRun withoutSnapshot() {
        return new CupRun(id, seed, horse, Optional.empty(), settings, runFactor, legs, results, over);
    }

    CupRun finished(int place) {
        List<Result> scores = new ArrayList<>(results);
        scores.add(new Result(place, CupDraw.points(place, next().factor(), runFactor)));
        boolean end = scores.size() == legs.size() || rules().stream().anyMatch(rule -> rule.endsRun(place));
        return new CupRun(id, seed, horse, snapshot, settings, runFactor, legs, List.copyOf(scores), end);
    }
}
