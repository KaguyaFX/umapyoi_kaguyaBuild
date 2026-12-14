package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.events.SkillEvent;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.skills.UmaSkill;
import net.tracen.umapyoi.utils.Aptitude;
import net.tracen.umapyoi.utils.Distance;
import net.tracen.umapyoi.utils.Position;
import net.tracen.umapyoi.utils.Surface;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/**
 * What the Umamusume skills do in a race. A runner's skills give no Minecraft effects there: each has a
 * race version that changes the race's own numbers ({@link RaceBoosts}, stamina, saving up), and an active
 * one can only be used at certain points of the race. The action points it costs are the skill's own, the
 * same as anywhere. After use a skill rests for as long as it lasts (at least a second). Passive skills
 * work by themselves. Computer runners don't use skills.
 */
@EventBusSubscriber(modid = Umapyoi.MODID)
public final class RaceSkills {
    /** Blocks around the user that a hindering skill reaches. */
    static final double REACH = 2.5;
    /** Requiem reaches a little further. */
    static final double REQUIEM_REACH = 3;
    /** Stat levels: C+, B and A. */
    private static final int C_PLUS = 10, B = 11, A = 13, S = 15;
    private static final int SPEED = 0, STAMINA = 1, POWER = 2, GUTS = 3, WISDOM = 4;
    /** I Haven't Lost Yet: saved up anywhere at this much of the last runner's rate, and faster in the back half of the final leg. */
    private static final double NEVER_LOST_FLOOR = 0.2, NEVER_LOST_SPEED = 0.4;
    /** Mountaintop: faster in the back 40% of the final leg (from 60% of the field down). */
    private static final double MOUNTAINTOP_SPEED = 0.2;
    private static final int MOUNTAINTOP_FROM = 60;
    /** Skills that do nothing outside a race. */
    private static final Set<String> RACE_ONLY = Set.of("conqueror_of_stars", "galaxy_destroyer", "blueshift", "redshift");

    private RaceSkills() {
    }

    /** A runner using a skill: what the skill needs to know and do. */
    interface User {
        RaceRunner runner();

        ItemStack soul();

        RaceSetup setup();

        /** On a corner (the final straight isn't one). */
        boolean onCorner();

        /** Hinders everyone else within the hindrance's reach; @return how many */
        int hinder(Hindrance hindrance, Component skill);

        /** How many others are within this many blocks. */
        int near(double reach);
    }

    /** Whether a hindering skill makes them lose touch (save nothing up). */
    enum Touch {
        KEPT, IF_CRUISING, LOST
    }

    /**
     * What a hindering skill does to everyone else further than {@code inner} and within {@code reach}: slows
     * them, and it may make them use more stamina for as long, lose touch for as long, and give the user this
     * share of what they saved up.
     */
    record Hindrance(int level, int ticks, double inner, double reach, double drain, Touch touch, double steal) {
        static Hindrance slow(int level, int ticks) {
            return new Hindrance(level, ticks, 0, REACH, 1, Touch.KEPT, 0);
        }

        void on(RaceRunner runner, ResourceLocation skill, int gate) {
            RaceBoosts boosts = runner.boosts();
            boosts.cast(skill, gate, () -> {
                boosts.slow(level, ticks);
                if (drain != 1)
                    boosts.drain(drain, ticks);
                if (touch == Touch.LOST || touch == Touch.IF_CRUISING && !runner.sprinting())
                    boosts.loseTouch(ticks);
                return ticks;
            });
        }
    }

    /** When an active skill may be used. */
    enum When {
        ANY, MIDDLE, FINAL, FINAL_MIDDLE_RANKS, FINAL_CORNER, FINAL_MIDDLE_DISTANCE, MEDIUM_LONG, SPRINT_MILE, GUTS_ABOVE_A,
        STAMINA_ABOVE_A, FINAL_SPEED_STAMINA_ABOVE_S, CLOSER_LAST_40, FRONT_MIDDLE, STRAIGHT_ABOVE_LOW_LINE;

        boolean holds(User user) {
            RaceRunner runner = user.runner();
            RacePhase phase = runner.phase();
            boolean last = phase == RacePhase.FINAL || phase == RacePhase.LAST_SPURT;
            Distance category = user.setup().category();
            return switch (this) {
                case ANY -> true;
                case MIDDLE -> phase == RacePhase.MIDDLE;
                case FINAL -> last;
                case FINAL_MIDDLE_RANKS -> last && runner.rank() >= order(runner.field(), 20) && runner.rank() <= order(runner.field(), 60);
                case FINAL_CORNER -> last && user.onCorner() && (category == Distance.MEDIUM || category == Distance.LONG);
                case FINAL_MIDDLE_DISTANCE -> last && category == Distance.MEDIUM;
                case MEDIUM_LONG, SPRINT_MILE -> fits(category);
                case GUTS_ABOVE_A -> stat(user, GUTS) >= A;
                case STAMINA_ABOVE_A -> stat(user, STAMINA) >= A && phase != RacePhase.OPENING;
                case FINAL_SPEED_STAMINA_ABOVE_S -> last && stat(user, SPEED) >= S && stat(user, STAMINA) >= S && category != Distance.LONG;
                case CLOSER_LAST_40 -> closer(runner.stats().style()) && runner.progress() >= runner.layout().distance() * 0.6;
                case FRONT_MIDDLE -> !closer(runner.stats().style()) && phase == RacePhase.MIDDLE;
                // on a straight, not below the low line at that moment
                case STRAIGHT_ABOVE_LOW_LINE -> !user.onCorner() && runner.staminaFraction() >= runner.stats().lowLine();
            };
        }

        private static boolean closer(Position style) {
            return style == Position.LATE_SURGER || style == Position.END_CLOSER;
        }

        /** Whether a race of this length is one for it at all. */
        boolean fits(Distance category) {
            return switch (this) {
                case MEDIUM_LONG -> category == Distance.MEDIUM || category == Distance.LONG;
                case SPRINT_MILE -> category == Distance.SPRINT || category == Distance.MILE;
                case FINAL_SPEED_STAMINA_ABOVE_S -> category != Distance.LONG;
                default -> true;
            };
        }

        /** Why it can't be used now. */
        MutableComponent why(Component skill, User user) {
            String key = "umapyoi.race.skill.when." + name().toLowerCase(java.util.Locale.ROOT);
            if (this == FINAL_MIDDLE_RANKS) {
                int field = user.runner().field();
                return Component.translatable(key, skill, order(field, 20), order(field, 60));
            }
            return Component.translatable(key, skill);
        }
    }

    /** An active skill's race version. */
    record Active(When when, Effect effect) {
        int apply(User user, ResourceLocation id) {
            return user.runner().boosts().cast(id, 0, () -> effect.apply(user));
        }
    }

    /** @return how long it lasts, in ticks (0 = all at once) */
    interface Effect {
        int apply(User user);
    }

    private static final Map<String, Active> ACTIVE = new HashMap<>();
    /** Work by themselves in a race. */
    private static final Set<String> PASSIVE = Set.of("serene", "steel_will", "turf_runner", "dirt_runner", "inquisitive_mind", "havent_lost_yet",
            "mountaintop");

    static {
        active("basic_pace", When.MIDDLE, user -> speed(user, 1, stat(user, WISDOM) >= C_PLUS ? 12 : 10));
        active("last_leg", When.FINAL, user -> speed(user, 1 + byPower(user), 5));
        active("heart_and_soul", When.FINAL, user -> speed(user, 2 + byPower(user), 5));
        active("rapid", When.ANY, user -> {
            lateRest(user);
            return speed(user, 1, 6);
        });
        active("divine_speed", When.ANY, user -> {
            lateRest(user);
            return speed(user, 2, 8);
        });
        active("low_health_buff", When.FINAL_MIDDLE_RANKS, user -> speed(user, 1, 10));
        active("adv_low_health_buff", When.FINAL_MIDDLE_RANKS, user -> speed(user, 2, 10));
        active("top_umamusme", When.FINAL_CORNER, user -> {
            user.runner().boosts().accel(1.5, 5 * 20);
            return speed(user, 5, 5);
        });
        active("deep_breaths", When.MIDDLE, user -> rest(user, 0.05));
        active("cooldown", When.MIDDLE, user -> rest(user, 0.10));
        active("low_health_heal", When.FINAL_MIDDLE_DISTANCE, user -> {
            rest(user, 0.03);
            return speed(user, 1, 5);
        });
        active("adv_low_health_heal", When.FINAL_MIDDLE_DISTANCE, user -> {
            rest(user, 0.05);
            return speed(user, 1, 6);
        });
        active("nutritional_supplements", When.MIDDLE, user -> {
            rest(user, 0.07);
            return slow(user, 1, 5);
        });
        active("big_eater", When.MIDDLE, user -> {
            rest(user, 0.12);
            return slow(user, 1, 6);
        });
        active("tether", When.ANY, user -> hinder(user, "tether", 1, 5));
        active("dominator", When.ANY, user -> hinder(user, "dominator", 1, 8));
        // The zodiac cups' computer runners. Mid-race it saves up faster; in the final leg what was saved goes
        // further. A runner low on stamina gets some back.
        active("conqueror_of_stars", When.MEDIUM_LONG, user -> {
            RaceRunner runner = user.runner();
            if (runner.staminaFraction() < 0.5)
                rest(user, 0.15);
            runner.boosts().charge(1.25, 15 * 20);
            runner.boosts().release(0.35, 15 * 20);
            return 15 * 20;
        });
        // A quarter of the stamina at once, though never below half (where the speed bonus starts to fall), then six
        // seconds faster that cost none (less faster if already below half).
        active("galaxy_destroyer", When.SPRINT_MILE, user -> {
            RaceRunner runner = user.runner();
            double left = runner.staminaFraction();
            runner.spend(Math.min(0.25, Math.max(0, left - 0.5)));
            runner.boosts().flat(left < 0.5 ? 0.15 : 0.3, 6 * 20);
            runner.boosts().free(6 * 20);
            return 6 * 20;
        });
        // From the Brink evolved: stamina back and speed II, and for as long the speed bonus doesn't fall below half stamina.
        active("trinitas", When.STAMINA_ABOVE_A, user -> {
            rest(user, 0.10);
            user.runner().boosts().keepBonus(6 * 20);
            return speed(user, 2, 6);
        });
        // Prepared to Die evolved: speed V at 1.55 times the stamina, over at once if she runs out.
        active("determination", When.FINAL_SPEED_STAMINA_ABOVE_S, user -> {
            user.runner().boosts().drainUntilSpent(1.70, 7 * 20);
            user.runner().boosts().speedUntilSpent(5, 7 * 20);
            return 7 * 20;
        });
        // Dominator evolved: further, harder, and it wears them out; anyone just cruising loses touch.
        active("requiem", When.GUTS_ABOVE_A, user -> {
            user.hinder(new Hindrance(2, 5 * 20, 0, REQUIEM_REACH, 1.10, Touch.IF_CRUISING, 0), Component.translatable("uma_skill.umapyoi.requiem"));
            return 5 * 20;
        });
        // For late surgers and end closers, from 40% to go: every action point left gone; full speed rises
        // by 0.05 every half second for two minutes, with no top yet, but acceleration is at 0.4 times, so
        // power decides who keeps up; what was saved goes 0.1 further.
        active("blueshift", When.CLOSER_LAST_40, user -> {
            UmaSoulUtils.setActionPoint(user.soul(), 0);
            RaceBoosts boosts = user.runner().boosts();
            boosts.ramp(0.15, 0.05 / 10, 120 * 20);
            boosts.accel(0.4, 120 * 20);
            boosts.release(0.1, 120 * 20);
            return 120 * 20;
        });
        // For front runners and pace chasers, mid-race: those within 2 blocks slowed and a quarter of what they
        // saved up taken; those 2 to 4.5 blocks away slowed more and out of touch.
        // Straightaway Adept: speed I on a straight.
        active("straightaway_adept", When.STRAIGHT_ABOVE_LOW_LINE, user -> speed(user, 1, 5));
        // Beeline Burst: speed II on a straight, and speed I for four seconds more if still on one when it ends.
        active("beeline_burst", When.STRAIGHT_ABOVE_LOW_LINE, user -> {
            user.runner().boosts().then(5 * 20, () -> {
                if (!user.onCorner())
                    user.runner().boosts().speed(1, 4 * 20);
            });
            return speed(user, 2, 5);
        });
        active("redshift", When.FRONT_MIDDLE, user -> {
            Component name = Component.translatable("uma_skill.umapyoi.redshift");
            user.hinder(new Hindrance(1, 3 * 20, 0, 2, 1, Touch.KEPT, 0.25), name);
            user.hinder(new Hindrance(2, 5 * 20, 2, 4.5, 1, Touch.LOST, 0), name);
            return 5 * 20;
        });
    }

    private static void active(String name, When when, Effect effect) {
        ACTIVE.put(name, new Active(when, effect));
    }

    /** The race version of an active skill, or null if it has none (it may be passive, or do nothing here). */
    @Nullable
    static Active active(ResourceLocation skill) {
        return Umapyoi.MODID.equals(skill.getNamespace()) ? ACTIVE.get(skill.getPath()) : null;
    }

    /** Whether a race of this length is one for the skill at all (some are only for some lengths). */
    static boolean fits(ResourceLocation skill, Distance category) {
        Active active = active(skill);
        return active == null || active.when().fits(category);
    }

    static boolean passive(ResourceLocation skill) {
        return Umapyoi.MODID.equals(skill.getNamespace()) && PASSIVE.contains(skill.getPath());
    }

    /**
     * A position condition in the original game's way: a percentage of the field, turned into a place
     * (rounded) before comparing. 1 = first.
     */
    static int order(int field, int percent) {
        return (int) Math.round(field * percent / 100.0);
    }

    // ---- what they do

    private static int stat(User user, int stat) {
        return UmaSoulUtils.getProperty(user.soul()).toArray()[stat];
    }

    /** Last-leg skills grow with power: one level from B, two from A. */
    private static int byPower(User user) {
        int power = stat(user, POWER);
        return power >= A ? 2 : power >= B ? 1 : 0;
    }

    private static int speed(User user, int level, int seconds) {
        user.runner().boosts().speed(level, seconds * 20);
        return seconds * 20;
    }

    private static int slow(User user, int level, int seconds) {
        user.runner().boosts().slow(level, seconds * 20);
        return seconds * 20;
    }

    private static int rest(User user, double fraction) {
        user.runner().restore(fraction);
        return 0;
    }

    /** A little stamina back too, when used in the final leg. */
    private static void lateRest(User user) {
        RacePhase phase = user.runner().phase();
        if (phase == RacePhase.FINAL || phase == RacePhase.LAST_SPURT)
            user.runner().restore(0.03);
    }

    private static int hinder(User user, String skill, int level, int seconds) {
        user.hinder(Hindrance.slow(level, seconds * 20), Component.translatable("uma_skill.umapyoi." + skill));
        return seconds * 20;
    }

    // ---- who is within reach

    /** Everyone else running and off already within this many blocks of a runner. */
    static List<RaceTraffic.Body> within(Object self, RaceRunner runner, double offset, List<RaceTraffic.Body> everyone, double reach) {
        return everyone.stream().filter(other -> other.who() != self && other.runner().started()
                && Math.hypot(other.progress() - runner.progress(), other.offset() - offset) <= reach).toList();
    }

    /** Slows everyone within reach; players are told who did it. @return how many */
    static int hinder(Object self, RaceRunner runner, double offset, List<RaceTraffic.Body> everyone, Hindrance hindrance,
            int gate, Component by, Component skill) {
        List<RaceTraffic.Body> caught = within(self, runner, offset, everyone, hindrance.reach()).stream()
                .filter(other -> Math.hypot(other.progress() - runner.progress(), other.offset() - offset) > hindrance.inner()).toList();
        for (RaceTraffic.Body other : caught) {
            hindrance.on(other.runner(), runner.boosts().skill(), gate);
            if (hindrance.steal() > 0)
                runner.addCharge(other.runner().takeCharge(hindrance.steal()));
            if (other.who() instanceof ServerPlayer player)
                RaceSession.notice(player, Component.translatable("umapyoi.race.skill.hit", by, skill, hindrance.ticks() / 20)
                        .withStyle(ChatFormatting.RED));
        }
        return caught.size();
    }

    // ---- passive skills

    public enum Bonus {
        SPEED, CHARGE_FLOOR
    }

    public record Passive(ResourceLocation skill, Bonus bonus, double amount) {
    }

    /** At the start: what passive skills give for the whole race. */
    static List<Passive> passives(ItemStack soul, RaceSetup setup) {
        List<Passive> result = new ArrayList<>();
        int[] stats = UmaSoulUtils.getProperty(soul).toArray();
        for (ResourceLocation skill : UmaSoulUtils.getSkills(soul)) {
            if (!Umapyoi.MODID.equals(skill.getNamespace()))
                continue;
            switch (skill.getPath()) {
                case "turf_runner" -> {
                    if (setup.surface() == Surface.TURF)
                        result.add(new Passive(skill, Bonus.SPEED, 0.05));
                }
                case "dirt_runner" -> {
                    if (setup.surface() == Surface.DIRT)
                        result.add(new Passive(skill, Bonus.SPEED, 0.05));
                }
                case "inquisitive_mind" -> {
                    if (stats[SPEED] >= S)
                        result.add(new Passive(skill, Bonus.SPEED, stats[WISDOM] >= S ? 0.3 : 0.2));
                }
                case "havent_lost_yet" -> {
                    if (neverLost(stats))
                        result.add(new Passive(skill, Bonus.CHARGE_FLOOR, NEVER_LOST_FLOOR));
                }
                default -> {
                }
            }
        }
        return result;
    }

    static void start(RaceRunner runner, ItemStack soul, RaceSetup setup) {
        for (Passive passive : passives(soul, setup))
            switch (passive.bonus()) {
                case SPEED -> runner.passive(passive.amount(), 1);
                case CHARGE_FLOOR -> runner.chargeFloor(passive.amount());
            }
    }

    /**
     * Every tick: an end closer (aptitude A or better) held up at the back of the field saves up faster
     * while that lasts, with Serene or Iron Will.
     */
    static void charge(RaceRunner runner, ItemStack soul) {
        double times = 1;
        if (runner.heldTicks() > 0 && runner.rank() >= order(runner.field(), 70)
                && runner.styles()[Position.END_CLOSER.ordinal()].ordinal() >= Aptitude.A.ordinal())
            for (ResourceLocation skill : UmaSoulUtils.getSkills(soul))
                if (Umapyoi.MODID.equals(skill.getNamespace()))
                    times = Math.max(times, switch (skill.getPath()) {
                        case "serene" -> 1.05;
                        case "steel_will" -> 1.10;
                        default -> 1;
                    });
        runner.chargeTimes(times);
        // I Haven't Lost Yet: faster in the back half of the final leg, until she's in the front half.
        RacePhase phase = runner.phase();
        boolean behind = (phase == RacePhase.FINAL || phase == RacePhase.LAST_SPURT) && runner.rank() >= order(runner.field(), 50)
                && UmaSoulUtils.hasSkill(soul, ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "havent_lost_yet"))
                && neverLost(UmaSoulUtils.getProperty(soul).toArray());
        // Mountaintop: a little of that, further back, with speed and guts at A or better.
        int[] stats = UmaSoulUtils.getProperty(soul).toArray();
        boolean climbing = (phase == RacePhase.FINAL || phase == RacePhase.LAST_SPURT) && runner.rank() >= order(runner.field(), MOUNTAINTOP_FROM)
                && UmaSoulUtils.hasSkill(soul, ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "mountaintop"))
                && stats[SPEED] >= A && stats[GUTS] >= A;
        runner.conditionalSpeed(behind ? NEVER_LOST_SPEED : climbing ? MOUNTAINTOP_SPEED : 0);
    }

    /** I Haven't Lost Yet works with speed and guts both at S or better (every stat threshold is 'at least'). */
    private static boolean neverLost(int[] stats) {
        return stats[SPEED] >= S && stats[GUTS] >= S;
    }

    // ---- using one

    /**
     * A runner's skills work the race way. Runs after everything else that may change the price (a
     * blessing halves it), then takes the use over. In the race world skills are for the race only:
     * before it (in the paddock, say) or watching, they do nothing, or their survival effects would
     * carry into it, a better mood for one, for points given back at the stall.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onUseSkill(SkillEvent.UseSkillEvent event) {
        if (event.isCanceled() || !(event.getPlayer() instanceof ServerPlayer player))
            return;
        if (!RaceWorld.isRaceWorld(player.level())) {
            ResourceLocation id = event.getSkillResourceLocation();
            if (Umapyoi.MODID.equals(id.getNamespace()) && RACE_ONLY.contains(id.getPath())) {
                event.setCanceled(true);
                UmaSkill skill = UmaSkillRegistry.REGISTRY.get(id);
                Component name = skill == null ? Component.literal(id.toString()) : skill.getDescription();
                player.displayClientMessage(Component.translatable("umapyoi.skill.race_only", name).withStyle(ChatFormatting.YELLOW), true);
            }
            return;
        }
        event.setCanceled(true);
        RaceSession session = RaceSession.current();
        if (session == null || !session.running(player)) {
            UmaSkill skill = UmaSkillRegistry.REGISTRY.get(event.getSkillResourceLocation());
            Component name = skill == null ? Component.literal(event.getSkillResourceLocation().toString()) : skill.getDescription();
            RaceSession.notice(player, Component.translatable("umapyoi.race.skill.race_only", name).withStyle(ChatFormatting.YELLOW));
            return;
        }
        session.useSkill(player, event.getSkillResourceLocation(), event.getAp());
    }
}
