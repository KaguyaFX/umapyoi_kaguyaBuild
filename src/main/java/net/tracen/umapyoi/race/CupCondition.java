package net.tracen.umapyoi.race;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.BiPredicate;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import com.mojang.serialization.Codec;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.api.UmapyoiAPI;
import net.tracen.umapyoi.registry.skills.SkillType;
import net.tracen.umapyoi.registry.umadata.Motivations;
import net.tracen.umapyoi.utils.GachaRanking;
import net.tracen.umapyoi.utils.UmaSoulUtils;
import net.tracen.umapyoi.utils.UmaStatusUtils;

/** A condition drawn for one race, a rule for the whole circuit, or both. */
public enum CupCondition implements StringRepresentable {
    HIGH_SPIRITS("rival_mood", 10, 1.10, true, leg -> leg.moods = List.of(Motivations.GOOD, Motivations.PERFECT)),
    COLLAPSE("rival_mood", 8, 0.80, true, leg -> leg.moods = List.of(Motivations.DOWN, Motivations.BAD)),
    NEVER_SAID("rival_mood", 6, 0.95, true, leg -> leg.moods = List.of(Motivations.NORMAL)),
    FULL_FIELD("field", 8, 1.05, false, leg -> leg.runners = 18),
    SMALL_FIELD("field", 8, 0.95, false, leg -> leg.runners = 8),
    RAIN("weather", 8, 1.00, false, leg -> leg.weather = RaceWeather.RAIN),
    STORM("weather", 5, 1.00, false, leg -> leg.weather = RaceWeather.THUNDER),
    RARE_RIVALS("rival_skill", 7, 1.15, false, leg -> leg.rareRivals = true),
    ALL_MALACCLIMATIZATION("drawback", 4, 1.00, false, skill("malacclimatization")),
    ALL_DECOMPENSATION("drawback", 4, 1.00, false, skill("decompensation")),
    SUDDEN_DEATH_1(1, 2.00),
    SUDDEN_DEATH_2(2, 1.60),
    SUDDEN_DEATH_3(3, 1.35),
    BUFF_LOCK(null, 0, 1.40, true, leg -> leg.locked.add(SkillType.BUFF)),
    HEAL_LOCK(null, 0, 1.10, true, leg -> leg.locked.add(SkillType.HEAL)),
    HINDER_LOCK(null, 0, 1.05, true, leg -> leg.locked.add(SkillType.HINDER)),
    PASSIVE_LOCK(null, 0, 1.20, true, leg -> leg.locked.add(SkillType.PASSIVE)),
    UNIQUE_LOCK(null, 0, 1.05, true, leg -> leg.lockUnique = true),
    UNWILLING(1.00, (level, soul) -> true, UmaStatusUtils::downMotivation),
    SYNTHETIC_FAN(null, 0, 1.00, true, CupLeg.Draw::synthetic),
    NAMELESS(1.50, CupCondition::rankR, soul -> {}),
    APTITUDE_DOWN("aptitude", 6, 1.00, false, leg -> leg.aptitudeDrop = 1),
    SCATTERED_GATES(null, 6, 1.10, false, leg -> leg.scatteredGates = true),
    FOG_OF_WAR(null, 5, 1.10, true, leg -> leg.fog = true),
    LATE_GATES(null, 6, 1.00, false, leg -> leg.gateWait = CupCondition.LATE_WAIT),
    UNCHANGING(null, 0, 1.00, true, leg -> {}),
    AMAZING_FAVOURITE("drawback", 4, 1.00, false, skill("amazing_favourite")),
    ENEMYS_ENEMY(null, 0, 1.30, true, leg -> leg.copy = true),
    GENIUS_SYNDROME("aptitude", 0, 1.15, true, leg -> leg.giftedRivals = true);

    private static final int LATE_WAIT = 10;

    static final Codec<CupCondition> CODEC = StringRepresentable.fromEnum(CupCondition::values);
    public static final List<CupCondition> RULES = Arrays.stream(values()).filter(condition -> condition.rule).toList();

    public final String id = name().toLowerCase(Locale.ROOT);
    @Nullable
    private final String group;
    final int weight;
    public final double factor;
    private final boolean rule;
    final Consumer<CupLeg.Draw> apply;
    final BiPredicate<Level, ItemStack> admits;
    final Consumer<ItemStack> after;
    private final int top;

    CupCondition(@Nullable String group, int weight, double factor, boolean rule, Consumer<CupLeg.Draw> apply) {
        this(group, weight, factor, rule, apply, (level, soul) -> true, soul -> {}, 0);
    }

    CupCondition(double factor, BiPredicate<Level, ItemStack> admits, Consumer<ItemStack> after) {
        this(null, 0, factor, true, leg -> {}, admits, after, 0);
    }

    CupCondition(int top, double factor) {
        this("sudden_death", 0, factor, true, leg -> {}, (level, soul) -> true, soul -> {}, top);
    }

    CupCondition(@Nullable String group, int weight, double factor, boolean rule, Consumer<CupLeg.Draw> apply,
            BiPredicate<Level, ItemStack> admits, Consumer<ItemStack> after, int top) {
        this.group = group;
        this.weight = weight;
        this.factor = factor;
        this.rule = rule;
        this.apply = apply;
        this.admits = admits;
        this.after = after;
        this.top = top;
    }

    private static boolean rankR(Level level, ItemStack soul) {
        return UmapyoiAPI.getUmaDataRegistry(level).getOptional(UmaSoulUtils.getName(soul))
                .filter(data -> data.ranking() == GachaRanking.R).isPresent();
    }

    private static Consumer<CupLeg.Draw> skill(String path) {
        ResourceLocation skill = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, path);
        return leg -> leg.skills.add(skill);
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    public Component title() {
        return Component.translatable("umapyoi.cup." + id);
    }

    public Component description() {
        String key = "umapyoi.cup." + id + ".description";
        if (this == LATE_GATES)
            return Component.translatable(key, BigDecimal.valueOf(RaceSession.minimumWait(LATE_WAIT)).stripTrailingZeros().toPlainString(), LATE_WAIT);
        return Component.translatable(key);
    }

    public boolean available(Collection<CupCondition> chosen) {
        return !chosen.contains(this) && (group == null || chosen.stream().noneMatch(other -> group.equals(other.group)));
    }

    public boolean endsRun(int place) {
        return top > 0 && (place == 0 || place > top);
    }
}
