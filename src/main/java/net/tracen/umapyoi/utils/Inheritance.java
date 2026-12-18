package net.tracen.umapyoi.utils;

import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.registry.UmaFactorRegistry;
import net.tracen.umapyoi.registry.factors.AptitudeFactor;
import net.tracen.umapyoi.registry.factors.ExtraStatusFactor;
import net.tracen.umapyoi.registry.factors.FactorData;
import net.tracen.umapyoi.registry.factors.LineageParent;
import net.tracen.umapyoi.registry.factors.StatusFactor;
import net.tracen.umapyoi.registry.umadata.UmaDataAptitude;
import net.tracen.umapyoi.registry.umadata.UmaDataExtraStatus;
import net.tracen.umapyoi.utils.UmaStatusUtils.StatusType;

public class Inheritance {
    /** Coloured factors a will gives up for one book. */
    public static final int INITIAL_PICKS = 2;
    public static final int LEVEL_LOSS_PERCENT = 80;
    public static final int UNOPENED_JEWELS = 2, OPENED_JEWELS = 1;
    /** The research table: one use per merge. */
    public static final int MAX_USES = 10, USES_PER_JEWEL = 2;
    private static final int BASE_PRICE = 8, LEVEL_PRICE = 2, EXTRA_LEVEL_PRICE = 8;

    private static final int[] APTITUDE_THRESHOLDS = { 1, 4, 7, 10 };

    public static List<FactorData> factors(ItemStack will) {
        return will.getOrDefault(DataComponentsTypeRegistry.FACTOR_DATA, List.of());
    }

    public static int price(ItemStack left, ItemStack right) {
        int price = BASE_PRICE;
        for (ItemStack will : List.of(left, right)) {
            for (FactorData data : factors(will)) {
                price += data.level() * switch (UmaFactorRegistry.REGISTRY.get(data.id()).getFactorType()) {
                    case STATUS, APTITUDE -> LEVEL_PRICE;
                    case EXTRASTATUS -> EXTRA_LEVEL_PRICE;
                    default -> 0;
                };
            }
        }
        return price;
    }

    private static List<LineageParent> grandparents(List<ItemStack> wills) {
        return wills.stream()
                .flatMap(will -> will.getOrDefault(DataComponentsTypeRegistry.LINEAGE, List.<LineageParent>of()).stream()).toList();
    }

    /** By how many grades each aptitude rises: the levels of both wills count whole, those of their parents half. */
    private static Map<AptitudeFactor, Integer> aptitudeSteps(List<ItemStack> wills) {
        // Count half-levels so odd contributions from grandparents add up before rounding.
        Map<AptitudeFactor, Integer> levels = new TreeMap<>(Comparator.comparingInt(UmaFactorRegistry.REGISTRY::getId));
        for (ItemStack will : wills)
            for (FactorData data : factors(will))
                if (UmaFactorRegistry.REGISTRY.get(data.id()) instanceof AptitudeFactor aptitude)
                    levels.merge(aptitude, 2 * data.level(), Integer::sum);
        for (LineageParent grandparent : grandparents(wills))
            for (FactorData data : grandparent.factors())
                if (UmaFactorRegistry.REGISTRY.get(data.id()) instanceof AptitudeFactor aptitude)
                    levels.merge(aptitude, data.level(), Integer::sum);
        levels.replaceAll((aptitude, total) -> (int) Arrays.stream(APTITUDE_THRESHOLDS).filter(threshold -> total / 2 >= threshold).count());
        return levels;
    }

    public static void apply(ItemStack soul, ItemStack left, ItemStack right) {
        List<ItemStack> wills = List.of(left, right);
        for (ItemStack will : wills)
            UmaFactorUtils.deserializeData(factors(will)).forEach(stack -> stack.applyFactor(soul));

        List<LineageParent> grandparents = grandparents(wills);
        for (LineageParent grandparent : grandparents) {
            for (FactorData data : grandparent.factors()) {
                int level = data.level();
                switch (UmaFactorRegistry.REGISTRY.get(data.id())) {
                case StatusFactor status -> status.addStatus(soul, halfCap(level), level / 3);
                case ExtraStatusFactor extra -> extra.addStatus(soul, level / 2);
                default -> {}
                }
            }
        }
        // Grandparent bonuses come after the last factor event refreshed these values.
        if (!grandparents.isEmpty()) {
            UmaSkillUtils.syncActionPoint(soul);
            soul.update(DataComponentsTypeRegistry.UMADATA_EXTRA_STATUS, UmaDataExtraStatus.DEFAULT,
                    data -> new UmaDataExtraStatus(data.actionPoint(), data.extraActionPoint(),
                            ResultRankingUtils.generateRanking(soul), data.motivation()));
        }

        Aptitude[] surfaces = UmaSoulUtils.getSurfaceAptitude(soul);
        Aptitude[] distances = UmaSoulUtils.getDistanceAptitude(soul);
        aptitudeSteps(wills).forEach((aptitude, steps) -> aptitude.raise(surfaces, distances, steps));
        soul.set(DataComponentsTypeRegistry.UMADATA_APTITUDE, UmaDataAptitude.init(surfaces, distances));
        soul.set(DataComponentsTypeRegistry.LINEAGE, wills.stream().map(Inheritance::parent).toList());
    }

    private static int halfCap(int level) {
        return (level + 1) / 2;
    }

    public record Range(int min, int max) {
        private Range plus(Range other) {
            return new Range(min + other.min, max + other.max);
        }
    }

    /** What the soul of two wills gets for certain. White factors and skills are left to chance. */
    public record Gains(Map<StatusType, Integer> caps, Map<ExtraStatusFactor, Range> extras, Map<AptitudeFactor, Integer> aptitudes) {}

    public static Gains gains(ItemStack left, ItemStack right) {
        List<ItemStack> wills = List.of(left, right);
        Map<StatusType, Integer> caps = new EnumMap<>(StatusType.class);
        Map<ExtraStatusFactor, Range> extras = new TreeMap<>(Comparator.comparingInt(UmaFactorRegistry.REGISTRY::getId));
        for (ItemStack will : wills) {
            for (FactorData data : factors(will)) {
                switch (UmaFactorRegistry.REGISTRY.get(data.id())) {
                case StatusFactor status -> caps.merge(status.getStatusType(), data.level(), Integer::sum);
                case ExtraStatusFactor extra -> extras.merge(extra, extra.getRange(data.level()), Range::plus);
                default -> {}
                }
            }
        }
        for (LineageParent grandparent : grandparents(wills)) {
            for (FactorData data : grandparent.factors()) {
                switch (UmaFactorRegistry.REGISTRY.get(data.id())) {
                case StatusFactor status -> caps.merge(status.getStatusType(), halfCap(data.level()), Integer::sum);
                case ExtraStatusFactor extra when data.level() > 1 -> {
                    int amount = extra.getAmount(data.level() / 2);
                    extras.merge(extra, new Range(amount, amount), Range::plus);
                }
                default -> {}
                }
            }
        }
        Map<AptitudeFactor, Integer> aptitudes = aptitudeSteps(wills);
        aptitudes.values().removeIf(steps -> steps == 0);
        return new Gains(caps, extras, aptitudes);
    }

    private static LineageParent parent(ItemStack will) {
        List<FactorData> factors = factors(will).stream()
                .filter(data -> switch (UmaFactorRegistry.REGISTRY.get(data.id()).getFactorType()) {
                    case STATUS, EXTRASTATUS, APTITUDE -> true;
                    default -> false;
                }).toList();
        return new LineageParent(UmaSoulUtils.getName(will), factors);
    }
}
