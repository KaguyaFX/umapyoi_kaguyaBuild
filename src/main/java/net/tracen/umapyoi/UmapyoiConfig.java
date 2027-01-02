package net.tracen.umapyoi;

import net.neoforged.neoforge.common.ModConfigSpec;
import net.tracen.umapyoi.utils.UmaSoulUtils;

public class UmapyoiConfig {

    /**
     * An entry of a list option, as a number: whole numbers in the file read as integers, not doubles. {@code otherwise}
     * if the list is too short.
     */
    public static double entry(java.util.List<?> values, int index, double otherwise) {
        return index >= 0 && index < values.size() && values.get(index) instanceof Number number ? number.doubleValue() : otherwise;
    }

    /**
     * What decides how strong anyone is, how they grow and how races turn out: the mod's own number, so that an update
     * reaches everyone. The one in umapyoi-custom-setting.toml counts only with {@link #CUSTOM_SETTING} on.
     */
    public record Custom<T>(ModConfigSpec.ConfigValue<T> value) {
        public T get() {
            return CUSTOM_SETTING.get() ? value.get() : value.getDefault();
        }
    }

    private static <T> Custom<T> custom(ModConfigSpec.ConfigValue<T> value) {
        return new Custom<>(value);
    }

    public static final int DEFAULT_GACHA_PROBABILITY_SUM = 100;
    public static final int DEFAULT_GACHA_PROBABILITY_R = 70;
    public static final int DEFAULT_GACHA_PROBABILITY_SR = 20;
    public static final int DEFAULT_GACHA_PROBABILITY_SSR = 10;
    
    public static ModConfigSpec COMMON_CONFIG;
    public static ModConfigSpec CUSTOM_CONFIG;
    public static ModConfigSpec.BooleanValue CUSTOM_SETTING;
    
    public static Custom<Double> APTITUDE_FACTOR_CHANCE;
    public static Custom<Integer> STAT_LIMIT_VALUE;
    public static Custom<Double> STAT_LIMIT_REDUCTION_RATE;
    
    public static Custom<Double> CHANCE_MOTIVATION_EFFECT;
    public static Custom<Double> DAMAGE_MOTIVATION_EFFECT;
    
    public static ModConfigSpec.IntValue GACHA_PROBABILITY_SUM;
    public static ModConfigSpec.IntValue GACHA_PROBABILITY_R;
    public static ModConfigSpec.IntValue GACHA_PROBABILITY_SR;
    public static ModConfigSpec.IntValue GACHA_PROBABILITY_SSR;
    public static ModConfigSpec.ConfigValue<java.util.List<? extends String>> POOL_NAMESPACES;

    public static ModConfigSpec CLIENT_CONFIG;
    public static ModConfigSpec.BooleanValue VANILLA_ARMOR_RENDER;
    public static ModConfigSpec.BooleanValue HIDE_PARTS_RENDER;
    public static ModConfigSpec.BooleanValue ELYTRA_RENDER;

    public static ModConfigSpec.IntValue EAR_ANIMATION_INTERVAL;
    public static ModConfigSpec.IntValue TAIL_ANIMATION_INTERVAL;

    public static ModConfigSpec.BooleanValue OVERLAY_SWITCH;
    public static ModConfigSpec.BooleanValue TOOLTIP_SWITCH;

    public static ModConfigSpec.BooleanValue DISPLAY_DETAIL;

    public static Custom<Double> ACUPUNCTUIST_SUPPORT_CHANCE;
    
    public static ModConfigSpec.DoubleValue UMASOUL_MAX_SPEED;
    public static ModConfigSpec.DoubleValue UMASOUL_MAX_STRENGTH_ATTACK;
    public static ModConfigSpec.DoubleValue UMASOUL_MAX_STAMINA_HEALTH;
    public static ModConfigSpec.DoubleValue UMASOUL_MAX_GUTS_ARMOR;
    public static ModConfigSpec.DoubleValue UMASOUL_MAX_GUTS_ARMOR_TOUGHNESS;
    
    public static ModConfigSpec.BooleanValue UMASOUL_SPEED_PRECENT_ENABLE;
    public static ModConfigSpec.BooleanValue UMASOUL_STRENGTH_PRECENT_ENABLE;
    public static ModConfigSpec.BooleanValue UMASOUL_STAMINA_PRECENT_ENABLE;
    public static ModConfigSpec.BooleanValue UMASOUL_GUTS_PRECENT_ENABLE;

    public static Custom<Double> SLOW_METABOLISM_PROBABILITY;
    public static Custom<Long> NIGHT_OWL_THRESHOLD;
    public static Custom<Double> NIGHT_OWL_PROBABILITY_DOWN_MOTIVATION;

    public static ModConfigSpec.BooleanValue GRANT_GUIDE_ON_FIRST_JOIN;

    // Three-year career. Point values are per action.
    public static ModConfigSpec.IntValue CAREER_LENGTH_MINUTES;
    public static Custom<Integer> CAREER_POINTS_PER_LEVEL;
    public static Custom<Integer> CAREER_BASE_REWARD_PERCENT;
    public static Custom<Integer> CAREER_DEATH_KEEP_PERMILLE;
    public static Custom<Integer> CAREER_SPEED_WALK_PER_SECOND;
    public static Custom<Integer> CAREER_SPEED_SPRINT_PER_SECOND;
    public static Custom<Integer> CAREER_STAMINA_PER_FOOD;
    public static Custom<Integer> CAREER_STAMINA_PER_HEAL;
    public static Custom<Integer> CAREER_STRENGTH_PER_HARDNESS;
    public static Custom<Integer> CAREER_STRENGTH_PER_DAMAGE;
    public static Custom<Integer> CAREER_GUTS_PER_DAMAGE_TAKEN;
    public static Custom<Integer> CAREER_GUTS_PER_DAMAGE_BLOCKED;
    public static Custom<Integer> CAREER_GUTS_PER_SECOND_HARMFUL;
    public static Custom<Integer> CAREER_WISDOM_PER_LEVEL_SPENT;
    public static Custom<Integer> CAREER_WISDOM_PER_POTION;
    public static Custom<Integer> CAREER_WISDOM_PER_XP;
    public static Custom<Integer> CAREER_CARD_PERCENT_PER_LEVEL;
    public static Custom<Double> NOTEBOOK_CAP_LOW_CHANCE;
    public static Custom<Integer> NOTEBOOK_CAP_MID;
    public static Custom<Integer> NOTEBOOK_CAP_HIGH;

    // Uma traits and fright. Checked once per second.
    public static Custom<Double> FRIGHT_BONUS_CUT;
    public static Custom<Integer> FRIGHT_SECONDS;
    public static Custom<Integer> FRIGHT_MOOD_INTERVAL_SECONDS;
    public static Custom<Double> FRIGHT_MOOD_CHANCE;
    public static Custom<Integer> TRAIT_FEAR_RANGE;
    public static Custom<Integer> TRAIT_FIRE_RANGE;
    public static Custom<Integer> TRAIT_CRAMPED_MAX_OPEN_CELLS;
    public static Custom<Integer> TRAIT_CRAMPED_SECONDS;
    public static Custom<Integer> TRAIT_RESTLESS_SECONDS;
    public static Custom<Integer> TRAIT_CURIOUS_COOLDOWN_SECONDS;
    public static Custom<Integer> TRAIT_HORSE_RANGE;
    public static Custom<Integer> TRAIT_HORSE_SECONDS;

    // Personality traits. Active whenever a soul that has them is worn.
    public static Custom<Double> TIMID_CHANCE;
    public static Custom<Integer> TIMID_SLOWNESS_SECONDS;
    public static Custom<Integer> COWARDLY_RANGE;
    public static Custom<Integer> COWARDLY_WEAKNESS_SECONDS;
    public static Custom<Double> DULL_MOOD_GAIN_FAIL_CHANCE;
    public static Custom<Integer> AFRAID_OF_DARK_LIGHT;
    public static Custom<Double> GLUTTON_HUNGER_MULTIPLIER;
    public static Custom<Double> SLEEPY_NIGHT_OWL_FACTOR;
    public static Custom<Integer> PICKY_EATER_SAME_FOOD;
    public static Custom<Integer> HATES_RAIN_SECONDS;
    public static Custom<Double> FRAGILE_HURT_MOOD_MULTIPLIER;
    public static Custom<Integer> LIGHT_AVERSE_DAY_PERMILLE;
    public static Custom<Integer> LIGHT_AVERSE_NIGHT_PERMILLE;
    public static Custom<Double> TENACIOUS_HEALTH;
    public static Custom<Double> CHEERFUL_MOOD_DROP_MULTIPLIER;
    public static Custom<Double> STUDIOUS_XP_BONUS;
    public static Custom<Integer> STEADY_PERMILLE;
    public static Custom<Integer> EXCITABLE_COMBAT_PERMILLE;
    public static Custom<Integer> EXCITABLE_AP_PAUSE_SECONDS;

    // Food likes and the Umamusume's own food habits.
    public static Custom<Double> DISLIKED_FOOD_MOOD_CHANCE;
    public static Custom<Double> CARROT_MOOD_CHANCE;
    public static Custom<Double> RAW_MEAT_MOOD_CHANCE;
    public static Custom<Double> SENSITIVE_STOMACH_MULTIPLIER;

    // Career events.
    public static Custom<Double> EVENT_CHANCE_PER_TURN;
    public static Custom<Integer> EVENT_OPTIONAL_TURNS;
    public static Custom<Integer> EVENT_MANDATORY_TURNS;
    public static Custom<Integer> EVENT_FAIL_KEEP_PERMILLE;
    public static Custom<Integer> EVENT_HUNGRY_MAX_FOOD;
    public static Custom<Integer> EVENT_RUN_SECONDS;
    public static Custom<Integer> EVENT_STAY_SECONDS;
    public static Custom<Integer> EVENT_HORSE_SECONDS;
    public static Custom<Integer> EVENT_HOME_DISTANCE;
    public static Custom<Integer> EVENT_BRIGHT_LIGHT;
    public static Custom<Integer> EVENT_LAZY_POINTS_PERMILLE;
    public static Custom<Double> DULL_EVENT_CHANCE_MULTIPLIER;
    public static Custom<Integer> IMPATIENT_FEWER_TURNS;
    public static Custom<Integer> IMPATIENT_FAIL_MOOD_STEPS;
    public static Custom<Double> EVENT_SKILL_CHANCE;

    // What any Umamusume player is like.
    public static Custom<Double> UMA_BASE_HEALTH;
    public static Custom<Double> UMA_BASE_SPEED;
    public static Custom<Double> UMA_SPRINT_HUNGER_MULTIPLIER;
    public static Custom<Double> UMA_EXTRA_FALL_DAMAGE;
    public static Custom<Integer> UMA_TREAT_EXTRA_FOOD;
    public static Custom<Integer> EAR_EXPLOSION_RANGE;
    public static Custom<Double> EAR_EXPLOSION_CHANCE;
    public static Custom<Integer> EAR_THUNDER_RANGE;
    public static Custom<Double> EAR_THUNDER_CHANCE;
    public static Custom<Integer> EAR_COOLDOWN_SECONDS;
    public static Custom<Integer> HELMET_MOOD_SECONDS;

    public static Custom<Double> TRACK_STRAIGHT_METERS;
    public static Custom<Double> TRACK_LAP_METERS;
    public static Custom<Integer> TRACK_WIDTH;
    public static Custom<Double> TRACK_FINISH_METERS;
    public static ModConfigSpec.IntValue TRACK_BUILD_COLUMNS_PER_TICK;
    public static Custom<Integer> RACE_COUNTDOWN_SECONDS;
    public static Custom<Double> RACE_START_WAIT_MIN;
    public static Custom<Double> RACE_START_WAIT_MAX;
    public static Custom<Integer> RACE_START_FIDGETS;
    public static Custom<Double> RACE_START_LATE_SECONDS;
    public static Custom<Double> RACE_AI_LATE_START;
    public static Custom<Integer> RACE_GATE_CLEAR_SECONDS;
    public static Custom<Double> RACE_SPEED_MAX_BONUS;
    public static Custom<java.util.List<? extends Integer>> RACE_STAT_CORRECTION;
    public static Custom<Double> RACE_CRUISE_RATIO;
    public static Custom<Double> RACE_STAMINA_BASE;
    public static Custom<Double> RACE_STAMINA_SCALE;
    public static Custom<Double> RACE_LOW_STAMINA;
    public static Custom<Double> RACE_GUTS_LOW_LINE;
    public static Custom<java.util.List<? extends Double>> RACE_PHASE_SPRINT_GAIN;
    public static Custom<java.util.List<? extends Double>> RACE_PHASE_SPRINT_COST;
    public static Custom<java.util.List<? extends Double>> RACE_SLOPE_UP_SPEED;
    public static Custom<java.util.List<? extends Double>> RACE_SLOPE_UP_ACCEL;
    public static Custom<java.util.List<? extends Double>> RACE_SLOPE_UP_COST;
    public static Custom<java.util.List<? extends Double>> RACE_SLOPE_DOWN_SPEED;
    public static Custom<java.util.List<? extends Double>> RACE_SLOPE_DOWN_COST;
    public static Custom<Boolean> RACE_AI_PACING;
    public static ModConfigSpec.BooleanValue RACE_AI_DEBUG;
    public static Custom<Boolean> RACE_AI_FINAL_LANES;
    public static Custom<Boolean> RACE_CONTESTS;
    public static Custom<java.util.List<? extends Double>> RACE_PLAYER_SIDESTEP;
    public static Custom<java.util.List<? extends Double>> RACE_POSITION_FIGHT;
    public static Custom<java.util.List<? extends Double>> RACE_DUEL;
    public static Custom<java.util.List<? extends Double>> RACE_DUEL_RANGE;
    public static Custom<java.util.List<? extends Double>> RACE_AI_BANDS;
    public static Custom<java.util.List<? extends Double>> RACE_AI_KEEP;
    public static Custom<Double> RACE_AI_BAND_UNTIL;
    public static Custom<java.util.List<? extends Double>> RACE_AI_LEAD;
    public static Custom<Double> RACE_AI_PACEMAKER_TEMPO;
    public static Custom<Double> RACE_AI_END_TARGET;
    public static Custom<Double> RACE_PACEMAKER_DROP;
    public static Custom<Double> RACE_LOW_BONUS_START;
    public static Custom<Double> RACE_LOW_BONUS_END;
    public static Custom<Double> RACE_EXHAUSTED_SPEED;
    public static Custom<Double> RACE_AI_ERROR;
    public static ModConfigSpec.IntValue RACE_MEETING_OPEN_SECONDS;
    public static ModConfigSpec.IntValue RACE_MEETING_CLOSE_SECONDS;
    public static ModConfigSpec.IntValue RACE_MEETING_GATE_SECONDS;
    public static ModConfigSpec.IntValue RACE_MEETING_STRAGGLER_SECONDS;
    public static ModConfigSpec.IntValue RACE_MEETING_RESULT_SECONDS;
    public static ModConfigSpec.IntValue RACE_MEETING_LEAVE_SECONDS;
    public static ModConfigSpec.IntValue RACE_MEETING_RUNNERS;
    public static Custom<java.util.List<? extends Integer>> RACE_MEETING_LEVELS;
    public static Custom<java.util.List<? extends Double>> RACE_MEETING_REWARDS;
    public static Custom<Double> RACE_ZODIAC_BOOK_CHANCE;
    public static ModConfigSpec.DoubleValue RACE_MEETING_RAIN_CHANCE;
    public static ModConfigSpec.DoubleValue RACE_MEETING_STORM_CHANCE;
    public static ModConfigSpec.BooleanValue RACE_EXPERIMENTAL_ATMOSPHERE;
    public static Custom<Double> RACE_BLOCK_LENGTH;
    public static Custom<Double> RACE_BLOCK_DECEL;
    public static Custom<Double> RACE_AI_BOOST;
    public static Custom<Double> RACE_EXHAUSTED_SPRINT;
    public static Custom<Double> RACE_EXHAUSTED_ACCEL;
    public static Custom<Double> RACE_EXHAUSTED_UNTIL;
    public static Custom<Double> RACE_JUMP_STAMINA;
    public static Custom<Integer> RACE_REST_SECONDS;
    public static Custom<Double> RACE_STAMINA_REGEN_PERCENT;
    public static Custom<Double> RACE_ACTION_POINT_REGEN;
    public static Custom<Double> RACE_SKILL_SPEED_PER_LEVEL;
    public static Custom<Double> RACE_PHASE_MIDDLE_FROM;
    public static Custom<Double> RACE_PHASE_FINAL_FROM;
    public static Custom<Double> RACE_PHASE_SPURT_FROM;
    public static Custom<Double> RACE_ACCEL_BASE;
    public static Custom<Double> RACE_ACCEL_SCALE;
    public static Custom<Double> RACE_DECEL;
    public static Custom<Double> RACE_START_DASH;
    public static Custom<Double> RACE_START_DASH_POWER;
    public static Custom<Double> RACE_START_SPEED;
    public static Custom<Double> RACE_SPRINT_KICK;
    public static Custom<Double> RACE_STYLE_STRENGTH;
    public static Custom<Double> RACE_CHARGE_BLOCKS;
    public static Custom<Double> RACE_CHARGE_SPEED;
    public static Custom<Double> RACE_CHARGE_GAP;
    public static Custom<Double> RACE_FRONT_STAMINA_SAVE;
    public static Custom<Double> RACE_AI_FORM;
    public static Custom<Double> CUP_COPY_BOOST;
    public static Custom<java.util.List<? extends Integer>> RACE_BET_POOLS;
    public static Custom<Double> RACE_BET_KEEP;
    public static Custom<Double> RACE_BET_CROWD_MAX;
    public static ModConfigSpec.IntValue RACE_BET_CLOSE_SECONDS;
    public static ModConfigSpec.IntValue RACE_BET_RUNS;
    public static Custom<Integer> RACE_BET_UNIT;
    public static Custom<java.util.List<? extends String>> RACE_TICKET_VALUES;
    public static Custom<Integer> RACE_TICKET_JEWEL_PRICE;
    public static Custom<java.util.List<? extends Double>> RACE_MOOD_MULTIPLIERS;
    public static Custom<Double> RACE_GUTS_FLOOR_MAX;
    public static Custom<java.util.List<? extends Double>> RACE_GROUND_ACCEL;
    public static Custom<java.util.List<? extends Double>> RACE_GROUND_DRAIN;
    public static Custom<Double> RACE_ACTION_POINT_REGEN_MAX;
    public static Custom<Double> EVENT_ACUPUNCTURE_CHANCE;
    public static Custom<Integer> EVENT_NEW_YEAR_BUFF_SECONDS;

    public static ModConfigSpec.IntValue TOPLEFT_COORD_SKILL_X;
    public static ModConfigSpec.IntValue TOPLEFT_COORD_SKILL_Y;
    public static ModConfigSpec.IntValue TOPLEFT_COORD_MOTIVATION_Y;
    public static ModConfigSpec.IntValue TOPLEFT_COORD_MOTIVATION_X;
    public static ModConfigSpec.IntValue TOPLEFT_COORD_CAREER_X;
    public static ModConfigSpec.IntValue TOPLEFT_COORD_CAREER_Y;

    static {
        ModConfigSpec.Builder COMMON_BUILDER = new ModConfigSpec.Builder();
        CUSTOM_SETTING = COMMON_BUILDER.comment("如果开启了此选项，可能会导致日后更新的数值没法立刻同步，请在默认情况下保持此项关闭。",
                "开启后才会读取 umapyoi-custom-setting.toml 里的数值；关闭时一律使用模组自带的数值。",
                "Please leave this off: with it on, numbers changed by later updates may not reach you.",
                "Only with it on are the numbers in umapyoi-custom-setting.toml read; otherwise the mod's own are used.")
                .define("umapyoi_custom_setting", false);

        COMMON_BUILDER.comment("General settings").push("general");
        
        UMASOUL_SPEED_PRECENT_ENABLE = COMMON_BUILDER.comment("Determines whether to add speed bouns as a percentage.",
                "If enable, the bonus will be calculated as a percentage.").define("umasoul_speed_percent_enable", true);
        
        UMASOUL_MAX_SPEED = COMMON_BUILDER
                .comment("Determining the max speed of umamusume soul.",
                        "Set to 0 will not add any speed.").defineInRange("umasoul_max_speed", 1.20, 0.0, Double.MAX_VALUE);
        
        UMASOUL_STRENGTH_PRECENT_ENABLE = COMMON_BUILDER.comment("Determines whether to add strength bouns as a percentage.",
                "If enable, the bonus will be calculated as a percentage.").define("umasoul_strength_percent_enable", true);
        
        UMASOUL_MAX_STRENGTH_ATTACK = COMMON_BUILDER
                .comment("Determining the max attack of umamusume soul.",
                        "Set to 0 will not add any attack.").defineInRange("umasoul_max_strength_attack", 2.0, 0.0, Double.MAX_VALUE);
        
        UMASOUL_STAMINA_PRECENT_ENABLE = COMMON_BUILDER.comment("Determines whether to add stamina bouns as a percentage.",
                "If enable, the bonus will be calculated as a percentage.").define("umasoul_stamina_percent_enable", false);
        
        UMASOUL_MAX_STAMINA_HEALTH = COMMON_BUILDER
                .comment("Determining the max health of umamusume soul.",
                        "Set to 0 will not add any health.").defineInRange("umasoul_max_stamina_health", 20, 0.0, Double.MAX_VALUE);
        
        UMASOUL_GUTS_PRECENT_ENABLE = COMMON_BUILDER.comment("Determines whether to add guts bouns as a percentage.",
                "If enable, the bonus will be calculated as a percentage.").define("umasoul_guts_percent_enable", false);
        
        UMASOUL_MAX_GUTS_ARMOR = COMMON_BUILDER
                .comment("Determining the max armor of umamusume soul.",
                        "Set to 0 will not add any health.").defineInRange("umasoul_max_guts_armor", 5.0, 0.0, Double.MAX_VALUE);
        
        UMASOUL_MAX_GUTS_ARMOR_TOUGHNESS = COMMON_BUILDER
                .comment("Determining the max armor toughness of umamusume soul.",
                        "Set to 0 will not add any health.").defineInRange("umasoul_max_guts_armor_toughness", 4.0, 0.0, Double.MAX_VALUE);

        GACHA_PROBABILITY_SUM = COMMON_BUILDER
                .comment("Determining the sum of gacha probabilities.",
                        "If the sum of the three gacha probabilities does not equal the expected sum, follow the default configuration.")
                .defineInRange("gacha_probability_sum", DEFAULT_GACHA_PROBABILITY_SUM, 3, Integer.MAX_VALUE);
        
        GACHA_PROBABILITY_R = COMMON_BUILDER
                .comment("Determining the R ranking probability of gacha probabilities.",
                        "If the sum of the three gacha probabilities does not equal the expected sum, follow the default configuration.")
                .defineInRange("gacha_probability_r", DEFAULT_GACHA_PROBABILITY_R, 1, Integer.MAX_VALUE);
        
        GACHA_PROBABILITY_SR = COMMON_BUILDER
                .comment("Determining the SR ranking probability of gacha probabilities.",
                        "If the sum of the three gacha probabilities does not equal the expected sum, follow the default configuration.")
                .defineInRange("gacha_probability_sr", DEFAULT_GACHA_PROBABILITY_SR, 1, Integer.MAX_VALUE);
        
        GACHA_PROBABILITY_SSR = COMMON_BUILDER
                .comment("Determining the SSR ranking probability of gacha probabilities.",
                        "If the sum of the three gacha probabilities does not equal the expected sum, follow the default configuration.")
                .defineInRange("gacha_probability_ssr", DEFAULT_GACHA_PROBABILITY_SSR, 1, Integer.MAX_VALUE);
        POOL_NAMESPACES = COMMON_BUILDER.comment("Umamusume and support cards from these namespaces can be drawn at the pedestals, picked at the",
                "selection lectern and run as computer runners in race meetings. Other mods' (addons') ones still load and are had in their own ways.")
                .defineListAllowEmpty("pool_namespaces", java.util.List.of(Umapyoi.MODID), () -> Umapyoi.MODID,
                        value -> value instanceof String s && !s.isBlank());

        GRANT_GUIDE_ON_FIRST_JOIN = COMMON_BUILDER.comment("Determines if the guide would be given to player on their first join to the world or not.")
                .define("grant_guide_on_first_join", true);

        COMMON_BUILDER.pop();

        COMMON_BUILDER.comment("Three-year career settings").push("career");
        CAREER_LENGTH_MINUTES = COMMON_BUILDER.comment("Real-time length of a three-year career, in minutes.",
                "Time only passes while the soul is worn. Only affects careers started after the change.")
                .defineInRange("career_length_minutes", 45, 1, 6000);
        COMMON_BUILDER.pop();

        COMMON_BUILDER.comment("Races run in person (prototype).").push("race");
        TRACK_BUILD_COLUMNS_PER_TICK = COMMON_BUILDER.comment("Building a racecourse: block columns placed per tick. Lower it if building lags.")
                .defineInRange("track_build_columns_per_tick", 1500, 16, 100000);
        RACE_AI_DEBUG = COMMON_BUILDER.comment("Computer runners: operators may turn on the race debug overlay (/umapyoi race debug): what each runner is doing,",
                "her stamina, where she's heading and who holds her up.")
                .define("race_ai_debug", false);
        RACE_MEETING_OPEN_SECONDS = COMMON_BUILDER.comment("Race meetings: seconds from the race world opening to the start.")
                .defineInRange("race_meeting_open_seconds", 300, 10, 7200);
        RACE_MEETING_CLOSE_SECONDS = COMMON_BUILDER.comment("Race meetings: entries close this many seconds before the start; runners who aren't there then have withdrawn.")
                .defineInRange("race_meeting_close_seconds", 120, 0, 7200);
        RACE_MEETING_GATE_SECONDS = COMMON_BUILDER.comment("Race meetings: runners are put into the stalls this many seconds before the start.")
                .defineInRange("race_meeting_gate_seconds", 15, 3, 600);
        RACE_MEETING_STRAGGLER_SECONDS = COMMON_BUILDER.comment("Race meetings: whoever isn't in this many seconds after the winner hasn't finished (0 = no limit).")
                .defineInRange("race_meeting_straggler_seconds", 20, 0, 600);
        RACE_MEETING_RESULT_SECONDS = COMMON_BUILDER.comment("Race meetings: seconds until the result is announced.")
                .defineInRange("race_meeting_result_seconds", 10, 0, 600);
        RACE_MEETING_LEAVE_SECONDS = COMMON_BUILDER.comment("Race meetings: seconds to leave after that; then everyone is sent home and the race world closes.")
                .defineInRange("race_meeting_leave_seconds", 180, 5, 7200);
        RACE_MEETING_RUNNERS = COMMON_BUILDER.comment("Race meetings: how many run, players included.")
                .defineInRange("race_meeting_runners", 12, 2, 18);
        RACE_BET_CLOSE_SECONDS = COMMON_BUILDER.comment("Betting: no more bets this many seconds before the start.")
                .defineInRange("race_bet_close_seconds", 60, 0, 7200);
        RACE_BET_RUNS = COMMON_BUILDER.comment("Betting: how many times the race is run in the background to find out the odds.")
                .defineInRange("race_bet_runs", 200, 30, 5000);
        RACE_MEETING_RAIN_CHANCE = COMMON_BUILDER.comment("Race meetings: how often it rains.")
                .defineInRange("race_meeting_rain_chance", 0.2, 0.0, 1.0);
        RACE_MEETING_STORM_CHANCE = COMMON_BUILDER.comment("Race meetings: how often there's a thunderstorm.")
                .defineInRange("race_meeting_storm_chance", 0.05, 0.0, 1.0);
        RACE_EXPERIMENTAL_ATMOSPHERE = COMMON_BUILDER.comment("开启仍在开发中的赛场氛围效果：赛前和比赛中的解说字幕（目前只有简体中文）、赛前的号角；快进的时钟会先停在赛前解说。",
                "对本服务器所有玩家生效，默认关闭。今后新增的赛场氛围效果也由此选项控制。",
                "Atmosphere at race meetings is still in development: commentary before and during the race as subtitles (Simplified Chinese only so far),",
                "horns before the race; the clock that skips ahead stops at the talk before the race first.",
                "This setting applies to everyone on the server and is off by default. It will cover future atmosphere effects too.")
                .define("race_experimental_atmosphere", false);
        COMMON_BUILDER.pop();

        COMMON_CONFIG = COMMON_BUILDER.build();

        ModConfigSpec.Builder CUSTOM_BUILDER = new ModConfigSpec.Builder();
        CUSTOM_BUILDER.comment("只有在 umapyoi-common.toml 里开启 umapyoi_custom_setting，才会读取这个文件里的数值。",
                "These numbers are only read with umapyoi_custom_setting on in umapyoi-common.toml.",
                "General settings").push("general");

        ACUPUNCTUIST_SUPPORT_CHANCE = custom(CUSTOM_BUILDER
                .comment("Determining the success chance of acupunctuist support.",
                        "Set to 0 will only fail in trainning.").defineInRange("acupuncturist_support_chance", 0.4, 0.0, 1.0));

        CHANCE_MOTIVATION_EFFECT = custom(CUSTOM_BUILDER.comment("Determining the chance that damage will effect motivation.",
                "Set to 0 to turn off.").defineInRange("chance_motivation_effect", 0.5, 0.0, 1.0));

        DAMAGE_MOTIVATION_EFFECT = custom(CUSTOM_BUILDER
                .comment("Determining the damage that will effect motivation.",
                        "Set to 0 to turn off.").defineInRange("damage_motivation_effect", 4.0, 0.0, Double.MAX_VALUE));
        
        APTITUDE_FACTOR_CHANCE = custom(CUSTOM_BUILDER.comment("Chance that the red factor at registration is an aptitude factor.")
                .defineInRange("aptitude_factor_chance", 0.8, 0.0, 1.0));

        STAT_LIMIT_VALUE = custom(CUSTOM_BUILDER.comment("Determines the threshold for all base stat values.",
                "If the threshold value is exceeded, the attribute effect will be reduced according to stat_limit_reduction.",
                "Some attribute effects no longer increase after exceeding the threshold")
                .defineInRange("stat_limit_value", 18, 18, Integer.MAX_VALUE));
        STAT_LIMIT_REDUCTION_RATE = custom(CUSTOM_BUILDER.comment("Determines the reduction for all base stat values.",
                "If the threshold value is exceeded, the attribute effect will be reduced according to this value.")
                .defineInRange("stat_limit_reduction", 0.6D, 0D, 1D));

        SLOW_METABOLISM_PROBABILITY = custom(CUSTOM_BUILDER.comment("Determines the probability of getting Slow Metabolism effect after player eaten certain food.")
                .defineInRange("slow_metabolism_probability", 0.05d, 0d, 1d));

        NIGHT_OWL_THRESHOLD = custom(CUSTOM_BUILDER.comment("Determines how long of sleepless time before Night Owl effect may occur, unit: tick")
                .defineInRange("night_owl_threshold", 72000L, 0L, Long.MAX_VALUE));

        NIGHT_OWL_PROBABILITY_DOWN_MOTIVATION = custom(CUSTOM_BUILDER.comment("Determines the probability of motivation down per second")
                .defineInRange("night_owl_probability_down_motivation", 0.01d, 0d, 1d));

        CUSTOM_BUILDER.pop();

        CUSTOM_BUILDER.comment("Three-year career settings").push("career");
        CAREER_POINTS_PER_LEVEL = custom(CUSTOM_BUILDER.comment("Training points needed for one stat level.")
                .defineInRange("career_points_per_level", 1000, 1, Integer.MAX_VALUE));
        CAREER_BASE_REWARD_PERCENT = custom(CUSTOM_BUILDER.comment("Base reward at the end of a career, as a percentage of",
                "the worst-case auto-training growth (rounded up). 110 = +10%.")
                .defineInRange("career_base_reward_percent", 110, 0, 1000));
        CAREER_DEATH_KEEP_PERMILLE = custom(CUSTOM_BUILDER.comment("Share of stats kept after dying during a career, per mille. 900 = lose 10%.")
                .defineInRange("career_death_keep_permille", 900, 0, 1000));
        CAREER_SPEED_WALK_PER_SECOND = custom(CUSTOM_BUILDER.comment("Speed points per second of moving on foot.")
                .defineInRange("career_speed_walk_per_second", 2, 0, 100000));
        CAREER_SPEED_SPRINT_PER_SECOND = custom(CUSTOM_BUILDER.comment("Speed points per second of sprinting on foot.")
                .defineInRange("career_speed_sprint_per_second", 4, 0, 100000));
        CAREER_STAMINA_PER_FOOD = custom(CUSTOM_BUILDER.comment("Stamina points per hunger point eaten.")
                .defineInRange("career_stamina_per_food", 35, 0, 100000));
        CAREER_STAMINA_PER_HEAL = custom(CUSTOM_BUILDER.comment("Stamina points per health point healed (not while under Regeneration).")
                .defineInRange("career_stamina_per_heal", 50, 0, 100000));
        CAREER_STRENGTH_PER_HARDNESS = custom(CUSTOM_BUILDER.comment("Strength points per 1.0 hardness of a mined block.")
                .defineInRange("career_strength_per_hardness", 3, 0, 100000));
        CAREER_STRENGTH_PER_DAMAGE = custom(CUSTOM_BUILDER.comment("Strength points per point of melee damage dealt.")
                .defineInRange("career_strength_per_damage", 7, 0, 100000));
        CAREER_GUTS_PER_DAMAGE_TAKEN = custom(CUSTOM_BUILDER.comment("Guts points per point of damage taken.")
                .defineInRange("career_guts_per_damage_taken", 20, 0, 100000));
        CAREER_GUTS_PER_DAMAGE_BLOCKED = custom(CUSTOM_BUILDER.comment("Guts points per point of damage blocked with a shield.")
                .defineInRange("career_guts_per_damage_blocked", 13, 0, 100000));
        CAREER_GUTS_PER_SECOND_HARMFUL = custom(CUSTOM_BUILDER.comment("Guts points per second under any harmful effect.")
                .defineInRange("career_guts_per_second_harmful", 7, 0, 100000));
        CAREER_WISDOM_PER_LEVEL_SPENT = custom(CUSTOM_BUILDER.comment("Wisdom points per experience level spent (enchanting, anvil).")
                .defineInRange("career_wisdom_per_level_spent", 100, 0, 100000));
        CAREER_WISDOM_PER_POTION = custom(CUSTOM_BUILDER.comment("Wisdom points per potion taken out of a brewing stand.")
                .defineInRange("career_wisdom_per_potion", 200, 0, 100000));
        CAREER_WISDOM_PER_XP = custom(CUSTOM_BUILDER.comment("Wisdom points per experience point picked up (orbs from mobs, ores, smelting...).")
                .defineInRange("career_wisdom_per_xp", 8, 0, 100000));
        CAREER_CARD_PERCENT_PER_LEVEL = custom(CUSTOM_BUILDER.comment("Career growth bonus per level of stat support on the cards, in percent, added up across cards.",
                "5 = a card with Speed 3 makes speed grow 15% faster. Only for careers started after the change.")
                .defineInRange("career_card_percent_per_level", 5, 0, 1000));
        NOTEBOOK_CAP_LOW_CHANCE = custom(CUSTOM_BUILDER.comment("During a career, chance that a low notebook also raises its stat's cap by 1.")
                .defineInRange("notebook_cap_low_chance", 0.3, 0.0, 1.0));
        NOTEBOOK_CAP_MID = custom(CUSTOM_BUILDER.comment("During a career, how much a mid notebook raises its stat's cap.")
                .defineInRange("notebook_cap_mid", 1, 0, UmaSoulUtils.MAX_PROPERTY));
        NOTEBOOK_CAP_HIGH = custom(CUSTOM_BUILDER.comment("During a career, how much a high notebook raises its stat's cap.")
                .defineInRange("notebook_cap_high", 2, 0, UmaSoulUtils.MAX_PROPERTY));
        CUSTOM_BUILDER.pop();

        CUSTOM_BUILDER.comment("Uma traits and the fright status. Checked once per second.").push("traits");
        FRIGHT_BONUS_CUT = custom(CUSTOM_BUILDER.comment("Share of the soul's own bonuses that fright takes away. 0.2 = 20%.",
                "It is a share of the soul's bonus, so a frightened player never drops below a player without a soul.")
                .defineInRange("fright_bonus_cut", 0.2, 0.0, 1.0));
        FRIGHT_SECONDS = custom(CUSTOM_BUILDER.comment("Fright is refreshed to this many seconds while its cause is there.")
                .defineInRange("fright_seconds", 10, 1, 600));
        FRIGHT_MOOD_INTERVAL_SECONDS = custom(CUSTOM_BUILDER.comment("While frightened, motivation may drop once every this many seconds.")
                .defineInRange("fright_mood_interval_seconds", 60, 1, 3600));
        FRIGHT_MOOD_CHANCE = custom(CUSTOM_BUILDER.comment("Chance that motivation drops one step at each of those checks.")
                .defineInRange("fright_mood_chance", 0.5, 0.0, 1.0));
        TRAIT_FEAR_RANGE = custom(CUSTOM_BUILDER.comment("Afraid of a creature: frightened when one is seen within this many blocks.")
                .defineInRange("trait_fear_range", 8, 1, 64));
        TRAIT_FIRE_RANGE = custom(CUSTOM_BUILDER.comment("Afraid of fire: frightened when fire, lava or a lit campfire is this close, or when burning.")
                .defineInRange("trait_fire_range", 3, 1, 16));
        TRAIT_CRAMPED_MAX_OPEN_CELLS = custom(CUSTOM_BUILDER.comment("Claustrophobia: cramped when, in a 5x3x5 box at the feet (75 cells), the player can reach",
                "at most this many cells that are not full blocks, and the sky can't be seen. A 1x2 tunnel is about 10, a 2x2 one 20.")
                .defineInRange("trait_cramped_max_open_cells", 20, 0, 75));
        TRAIT_CRAMPED_SECONDS = custom(CUSTOM_BUILDER.comment("Claustrophobia: seconds in a row in a cramped place before fright. Not checked while sleeping.")
                .defineInRange("trait_cramped_seconds", 30, 1, 3600));
        TRAIT_RESTLESS_SECONDS = custom(CUSTOM_BUILDER.comment("Restless: motivation drops one step after this many seconds without sprinting, then again after as many more.")
                .defineInRange("trait_restless_seconds", 300, 10, 36000));
        TRAIT_CURIOUS_COOLDOWN_SECONDS = custom(CUSTOM_BUILDER.comment("Curious: seconds before another new biome can raise motivation.")
                .defineInRange("trait_curious_cooldown_seconds", 300, 0, 36000));
        TRAIT_HORSE_RANGE = custom(CUSTOM_BUILDER.comment("Horse lover: a horse, donkey or mule within this many blocks counts as near.")
                .defineInRange("trait_horse_range", 8, 1, 64));
        TRAIT_HORSE_SECONDS = custom(CUSTOM_BUILDER.comment("Horse lover: motivation rises one step per this many seconds in a row near one.")
                .defineInRange("trait_horse_seconds", 60, 1, 3600));
        CUSTOM_BUILDER.pop();

        CUSTOM_BUILDER.comment("Personality traits. Points multipliers are per mille: 1100 = x1.1.").push("personality");
        TIMID_CHANCE = custom(CUSTOM_BUILDER.comment("Timid: chance to get Slowness I when hurt.")
                .defineInRange("timid_chance", 0.3, 0.0, 1.0));
        TIMID_SLOWNESS_SECONDS = custom(CUSTOM_BUILDER.comment("Timid: how long that Slowness lasts.")
                .defineInRange("timid_slowness_seconds", 3, 1, 600));
        COWARDLY_RANGE = custom(CUSTOM_BUILDER.comment("Cowardly: hurt with no companion this close (another player, a tamed animal, an iron golem) gives Weakness I.")
                .defineInRange("cowardly_range", 8, 1, 64));
        COWARDLY_WEAKNESS_SECONDS = custom(CUSTOM_BUILDER.comment("Cowardly: how long that Weakness lasts.")
                .defineInRange("cowardly_weakness_seconds", 5, 1, 600));
        DULL_MOOD_GAIN_FAIL_CHANCE = custom(CUSTOM_BUILDER.comment("Dull: chance that a motivation gain doesn't happen.")
                .defineInRange("dull_mood_gain_fail_chance", 0.5, 0.0, 1.0));
        AFRAID_OF_DARK_LIGHT = custom(CUSTOM_BUILDER.comment("Afraid of the dark: Darkness while the light at the eyes is at most this.")
                .defineInRange("afraid_of_dark_light", 3, 0, 15));
        GLUTTON_HUNGER_MULTIPLIER = custom(CUSTOM_BUILDER.comment("Glutton: hunger use multiplier.")
                .defineInRange("glutton_hunger_multiplier", 1.3, 1.0, 10.0));
        SLEEPY_NIGHT_OWL_FACTOR = custom(CUSTOM_BUILDER.comment("Sleepy: Night Owl comes after this share of the usual sleepless time. 0.5 = twice as soon.")
                .defineInRange("sleepy_night_owl_factor", 0.5, 0.01, 1.0));
        PICKY_EATER_SAME_FOOD = custom(CUSTOM_BUILDER.comment("Picky eater: eating the same food this many times in a row lowers motivation one step.")
                .defineInRange("picky_eater_same_food", 3, 2, 64));
        HATES_RAIN_SECONDS = custom(CUSTOM_BUILDER.comment("Hates rain: motivation drops one step per this many seconds in a row out in the rain.")
                .defineInRange("hates_rain_seconds", 60, 1, 3600));
        FRAGILE_HURT_MOOD_MULTIPLIER = custom(CUSTOM_BUILDER.comment("Fragile: multiplier on the chance to lose motivation when hurt.")
                .defineInRange("fragile_hurt_mood_multiplier", 2.0, 1.0, 100.0));
        LIGHT_AVERSE_DAY_PERMILLE = custom(CUSTOM_BUILDER.comment("Light-averse: career points in direct daylight, per mille.")
                .defineInRange("light_averse_day_permille", 900, 0, 10000));
        LIGHT_AVERSE_NIGHT_PERMILLE = custom(CUSTOM_BUILDER.comment("Light-averse: career points at night, per mille.")
                .defineInRange("light_averse_night_permille", 1150, 0, 10000));
        TENACIOUS_HEALTH = custom(CUSTOM_BUILDER.comment("Tenacious: Resistance I at or below this share of max health.")
                .defineInRange("tenacious_health", 0.25, 0.0, 1.0));
        CHEERFUL_MOOD_DROP_MULTIPLIER = custom(CUSTOM_BUILDER.comment("Cheerful: multiplier on the chance of every motivation drop. 0.5 = half as likely.")
                .defineInRange("cheerful_mood_drop_multiplier", 0.5, 0.0, 1.0));
        STUDIOUS_XP_BONUS = custom(CUSTOM_BUILDER.comment("Studious: extra experience from picked-up orbs. 0.15 = +15%.")
                .defineInRange("studious_xp_bonus", 0.15, 0.0, 10.0));
        STEADY_PERMILLE = custom(CUSTOM_BUILDER.comment("Steady: career points while motivation is Normal or better, per mille.")
                .defineInRange("steady_permille", 1100, 0, 10000));
        EXCITABLE_COMBAT_PERMILLE = custom(CUSTOM_BUILDER.comment("Excitable: career points from combat (hitting, getting hurt, blocking), per mille.")
                .defineInRange("excitable_combat_permille", 1200, 0, 10000));
        EXCITABLE_AP_PAUSE_SECONDS = custom(CUSTOM_BUILDER.comment("Excitable: action points don't recover for this long after hitting or getting hurt.")
                .defineInRange("excitable_ap_pause_seconds", 10, 0, 600));
        CUSTOM_BUILDER.pop();

        CUSTOM_BUILDER.comment("Food. A soul's liked food always raises motivation one step.").push("food");
        DISLIKED_FOOD_MOOD_CHANCE = custom(CUSTOM_BUILDER.comment("Chance that a disliked food lowers motivation one step. Picky eaters: always.")
                .defineInRange("disliked_food_mood_chance", 0.5, 0.0, 1.0));
        CARROT_MOOD_CHANCE = custom(CUSTOM_BUILDER.comment("Chance that a carrot (item tag umapyoi:carrot_mood) raises motivation one step.")
                .defineInRange("carrot_mood_chance", 0.25, 0.0, 1.0));
        RAW_MEAT_MOOD_CHANCE = custom(CUSTOM_BUILDER.comment("Chance that raw meat (item tag c:foods/raw_meat) lowers motivation one step.")
                .defineInRange("raw_meat_mood_chance", 0.5, 0.0, 1.0));
        SENSITIVE_STOMACH_MULTIPLIER = custom(CUSTOM_BUILDER.comment("Harmful effects a food gives last this many times as long.")
                .defineInRange("sensitive_stomach_multiplier", 2.0, 1.0, 10.0));
        CUSTOM_BUILDER.pop();

        CUSTOM_BUILDER.comment("Career events. A career has 62 turns; at most one new event per turn.").push("events");
        EVENT_CHANCE_PER_TURN = custom(CUSTOM_BUILDER.comment("Chance that a turn without a fixed event draws one from the career's event table.")
                .defineInRange("event_chance_per_turn", 0.15, 0.0, 1.0));
        EVENT_OPTIONAL_TURNS = custom(CUSTOM_BUILDER.comment("Turns an optional event stays before it goes away.")
                .defineInRange("event_optional_turns", 7, 1, 62));
        EVENT_MANDATORY_TURNS = custom(CUSTOM_BUILDER.comment("Turns a mandatory event gives before it fails.")
                .defineInRange("event_mandatory_turns", 4, 1, 62));
        EVENT_FAIL_KEEP_PERMILLE = custom(CUSTOM_BUILDER.comment("Share of every stat kept when a mandatory event fails, per mille. 980 = lose 2%.")
                .defineInRange("event_fail_keep_permille", 980, 0, 1000));
        EVENT_HUNGRY_MAX_FOOD = custom(CUSTOM_BUILDER.comment("Hungry: only comes up at this food level or lower (full is 20).")
                .defineInRange("event_hungry_max_food", 14, 0, 20));
        EVENT_RUN_SECONDS = custom(CUSTOM_BUILDER.comment("Want to run: seconds of sprinting in all to complete it.")
                .defineInRange("event_run_seconds_total", 60, 1, 600));
        EVENT_STAY_SECONDS = custom(CUSTOM_BUILDER.comment("Want company / somewhere bright / to stay indoors: seconds in a row to complete them.")
                .defineInRange("event_stay_seconds", 60, 1, 600));
        EVENT_HORSE_SECONDS = custom(CUSTOM_BUILDER.comment("Want to see horses: seconds in a row near a horse, donkey or mule.")
                .defineInRange("event_horse_seconds", 30, 1, 600));
        EVENT_HOME_DISTANCE = custom(CUSTOM_BUILDER.comment("Want to go home: how close to the respawn point counts as home.")
                .defineInRange("event_home_distance", 10, 1, 256));
        EVENT_BRIGHT_LIGHT = custom(CUSTOM_BUILDER.comment("Want somewhere bright: the light level that counts as bright.")
                .defineInRange("event_bright_light", 12, 0, 15));
        EVENT_LAZY_POINTS_PERMILLE = custom(CUSTOM_BUILDER.comment("Lazy period: career points during it, per mille. 500 = half.")
                .defineInRange("event_lazy_points_permille", 500, 0, 1000));
        DULL_EVENT_CHANCE_MULTIPLIER = custom(CUSTOM_BUILDER.comment("Dull: multiplier on the chance that a turn draws an event.")
                .defineInRange("dull_event_chance_multiplier", 0.5, 0.0, 1.0));
        IMPATIENT_FEWER_TURNS = custom(CUSTOM_BUILDER.comment("Impatient: mandatory events give this many turns fewer (at least 1 is left).")
                .defineInRange("impatient_fewer_turns", 1, 0, 62));
        IMPATIENT_FAIL_MOOD_STEPS = custom(CUSTOM_BUILDER.comment("Impatient: motivation steps lost when a mandatory event fails (normally 1).")
                .defineInRange("impatient_fail_mood_steps", 2, 1, 4));
        EVENT_SKILL_CHANCE = custom(CUSTOM_BUILDER.comment("Chance to learn each support card skill over a whole career; rolled every turn.")
                .defineInRange("event_skill_chance", 0.9, 0.0, 1.0));
        EVENT_ACUPUNCTURE_CHANCE = custom(CUSTOM_BUILDER.comment("Acupuncturist card event: chance that every stat cap goes up by 1 (otherwise motivation drops).")
                .defineInRange("event_acupuncture_chance", 0.4, 0.0, 1.0));
        EVENT_NEW_YEAR_BUFF_SECONDS = custom(CUSTOM_BUILDER.comment("New Year: seconds of Hyper Mood it gives.")
                .defineInRange("event_new_year_buff_seconds", 180, 1, 3600));
        CUSTOM_BUILDER.pop();

        CUSTOM_BUILDER.comment("What any player wearing a soul is like, trained or not.").push("umamusume");
        UMA_BASE_HEALTH = custom(CUSTOM_BUILDER.comment("Extra max health from any worn soul.")
                .defineInRange("uma_base_health", 2.0, 0.0, 100.0));
        UMA_BASE_SPEED = custom(CUSTOM_BUILDER.comment("Extra movement speed from any worn soul. 0.05 = +5%.")
                .defineInRange("uma_base_speed", 0.05, 0.0, 10.0));
        UMA_SPRINT_HUNGER_MULTIPLIER = custom(CUSTOM_BUILDER.comment("Hunger use while sprinting is multiplied by this.")
                .defineInRange("uma_sprint_hunger_multiplier", 1.2, 1.0, 10.0));
        UMA_EXTRA_FALL_DAMAGE = custom(CUSTOM_BUILDER.comment("Umamusume: extra damage on a fall that already hurts (legs are precious).")
                .defineInRange("uma_extra_fall_damage", 1.0, 0.0, 20.0));
        UMA_TREAT_EXTRA_FOOD = custom(CUSTOM_BUILDER.comment("Carrots and sweets (item tag umapyoi:uma_treats) fill this much more.")
                .defineInRange("uma_treat_extra_food", 2, 0, 20));
        EAR_EXPLOSION_RANGE = custom(CUSTOM_BUILDER.comment("Sensitive ears: an explosion this close may lower motivation (wind charges don't count).")
                .defineInRange("ear_explosion_range", 8, 1, 128));
        EAR_EXPLOSION_CHANCE = custom(CUSTOM_BUILDER.comment("Sensitive ears: chance for that.")
                .defineInRange("ear_explosion_chance", 0.5, 0.0, 1.0));
        EAR_THUNDER_RANGE = custom(CUSTOM_BUILDER.comment("Sensitive ears: lightning this close may lower motivation.")
                .defineInRange("ear_thunder_range", 32, 1, 256));
        EAR_THUNDER_CHANCE = custom(CUSTOM_BUILDER.comment("Sensitive ears: chance for that.")
                .defineInRange("ear_thunder_chance", 0.3, 0.0, 1.0));
        EAR_COOLDOWN_SECONDS = custom(CUSTOM_BUILDER.comment("Sensitive ears: at most one drop per this many seconds.")
                .defineInRange("ear_cooldown_seconds", 30, 0, 3600));
        HELMET_MOOD_SECONDS = custom(CUSTOM_BUILDER.comment("A helmet squashes the ears: motivation drops one step per this many seconds wearing one.",
                "Headwear in the item tag umapyoi:ear_friendly_headwear doesn't count.")
                .defineInRange("helmet_mood_seconds", 300, 1, 36000));
        CUSTOM_BUILDER.pop();

        CUSTOM_BUILDER.comment("Races run in person (prototype).").push("race");
        TRACK_STRAIGHT_METERS = custom(CUSTOM_BUILDER.comment("Racecourse: length of each straight, in meters.")
                .defineInRange("track_straight_meters", 480.0, 0.0, 5000.0));
        TRACK_LAP_METERS = custom(CUSTOM_BUILDER.comment("Racecourse: one lap, in meters, measured one block outside the inner rail (where race distance is measured).",
                "The curves take what the two straights leave. 2000 m makes a 2000 m race exactly one lap, starting and finishing in front of the stand.")
                .defineInRange("track_lap_meters", 2000.0, 400.0, 20000.0));
        TRACK_WIDTH = custom(CUSTOM_BUILDER.comment("Racecourse: width of the running surface, in blocks (one starting stall is one block).")
                .defineInRange("track_width", 20, 4, 64));
        TRACK_FINISH_METERS = custom(CUSTOM_BUILDER.comment("Racecourse: the finish line is this many meters before the home straight ends in the curve.")
                .defineInRange("track_finish_meters", 100.0, 0.0, 5000.0));
        RACE_COUNTDOWN_SECONDS = custom(CUSTOM_BUILDER.comment("Time trials: seconds in the starting stall before the call to stand still (race meetings call it when their clock runs out).")
                .defineInRange("race_countdown_seconds", 3, 1, 10));
        RACE_START_WAIT_MIN = custom(CUSTOM_BUILDER.comment("Race start: after the call to stand still the gates open at a moment nobody knows, at least this many seconds later.")
                .defineInRange("race_start_wait_min", 2.0, 0.0, 30.0));
        RACE_START_WAIT_MAX = custom(CUSTOM_BUILDER.comment("Race start: and at most this many seconds later.")
                .defineInRange("race_start_wait_max", 5.0, 0.0, 30.0));
        RACE_START_FIDGETS = custom(CUSTOM_BUILDER.comment("Race start: how often a player may press a movement key in the stall after the call (and is warned) before being late out of it.")
                .defineInRange("race_start_fidgets", 2, 0, 20));
        RACE_START_LATE_SECONDS = custom(CUSTOM_BUILDER.comment("Race start: how long a runner who is late out of the stall is held in it after the gates open.")
                .defineInRange("race_start_late_seconds", 0.5, 0.0, 10.0));
        RACE_AI_LATE_START = custom(CUSTOM_BUILDER.comment("Race start: the chance that a computer runner is late out of the stall.")
                .defineInRange("race_ai_late_start", 0.05, 0.0, 1.0));
        RACE_GATE_CLEAR_SECONDS = custom(CUSTOM_BUILDER.comment("The starting gates are taken off the course this many seconds after they open.")
                .defineInRange("race_gate_clear_seconds", 8, 1, 60));
        RACE_SPEED_MAX_BONUS = custom(CUSTOM_BUILDER.comment("Race speed: the most the speed stat can add to an Umamusume's sprint, as a fraction (survival uses 0.84).",
                "A race sprint is the plain player's sprint plus the Umamusume bonus (body + speed stat, mood and growth rate included).",
                "Graduated and active souls both count at full strength in races for now.")
                .defineInRange("race_speed_max_bonus", 0.5, 0.0, 10.0));
        RACE_STAT_CORRECTION = custom(CUSTOM_BUILDER.comment("Race stat correction: in a race whose data lists stats to correct, every runner's listed stats count this many",
                "levels higher (first number), or this many (second) from the level in the third number (19 = UG-) up; never past MAX.")
                .defineList("race_stat_correction", java.util.List.of(2, 1, 19), () -> 0,
                        value -> value instanceof Integer number && number >= 0 && number <= UmaSoulUtils.MAX_PROPERTY));
        RACE_CRUISE_RATIO = custom(CUSTOM_BUILDER.comment("Race speed: walking (cruising) is this fraction of the current sprint speed, and costs no stamina.")
                .defineInRange("race_cruise_ratio", 0.85, 0.1, 1.0));
        RACE_STAMINA_BASE = custom(CUSTOM_BUILDER.comment("Race stamina: blocks of sprinting any runner has (one point per block sprinted).")
                .defineInRange("race_stamina_base", 250.0, 1.0, 100000.0));
        RACE_STAMINA_SCALE = custom(CUSTOM_BUILDER.comment("Race stamina: blocks the stamina stat adds at most (same curve as speed).")
                .defineInRange("race_stamina_scale", 500.0, 0.0, 100000.0));
        RACE_LOW_STAMINA = custom(CUSTOM_BUILDER.comment("Race stamina: below this fraction of the bar, the Umamusume speed bonus drops (at the lowest guts).")
                .defineInRange("race_low_line", 0.35, 0.0, 1.0));
        RACE_GUTS_LOW_LINE = custom(CUSTOM_BUILDER.comment("Race stamina: guts of 39 (LG-) puts that line this much lower (0 = guts doesn't move it).")
                .defineInRange("race_guts_low_line", 0.08, 0.0, 1.0));
        RACE_PHASE_SPRINT_GAIN = custom(CUSTOM_BUILDER.comment("Race stamina: what sprinting adds over cruising is multiplied by these in the opening, the middle and the final leg",
                "(cruising itself stays the same).")
                .defineList("race_phase_sprint_gain", java.util.List.of(1.0, 0.8, 1.15), () -> 1.0,
                        value -> value instanceof Number number && number.doubleValue() >= 0 && number.doubleValue() <= 10));
        RACE_PHASE_SPRINT_COST = custom(CUSTOM_BUILDER.comment("Race stamina: what sprinting costs is multiplied by these in the opening, the middle and the final leg.")
                .defineList("race_phase_sprint_cost", java.util.List.of(1.0, 0.85, 1.3), () -> 1.0,
                        value -> value instanceof Number number && number.doubleValue() >= 0 && number.doubleValue() <= 10));
        RACE_SLOPE_UP_SPEED = custom(CUSTOM_BUILDER.comment("Race slopes: percent of full speed and cruise lost per 1% of grade uphill, at the lowest power and at 39 (LG-).")
                .defineList("race_slope_up_speed", java.util.List.of(3.0, 0.8), () -> 0.0,
                        value -> value instanceof Number number && number.doubleValue() >= 0 && number.doubleValue() <= 100));
        RACE_SLOPE_UP_ACCEL = custom(CUSTOM_BUILDER.comment("Race slopes: percent of acceleration lost per 1% of grade uphill, at the lowest power and at 39 (LG-) (at least 30% is left).")
                .defineList("race_slope_up_accel", java.util.List.of(25.0, 8.0), () -> 0.0,
                        value -> value instanceof Number number && number.doubleValue() >= 0 && number.doubleValue() <= 100));
        RACE_SLOPE_UP_COST = custom(CUSTOM_BUILDER.comment("Race slopes: how many percent more sprinting costs per 1% of grade uphill, at the lowest guts and at 39 (LG-).")
                .defineList("race_slope_up_cost", java.util.List.of(60.0, 30.0), () -> 0.0,
                        value -> value instanceof Number number && number.doubleValue() >= 0 && number.doubleValue() <= 100));
        RACE_SLOPE_DOWN_SPEED = custom(CUSTOM_BUILDER.comment("Race slopes: percent of full speed and cruise gained per 1% of grade downhill, at the lowest wisdom and at 39 (LG-).")
                .defineList("race_slope_down_speed", java.util.List.of(0.2, 0.5), () -> 0.0,
                        value -> value instanceof Number number && number.doubleValue() >= 0 && number.doubleValue() <= 100));
        RACE_SLOPE_DOWN_COST = custom(CUSTOM_BUILDER.comment("Race slopes: how many percent less sprinting costs per 1% of grade downhill, at the lowest wisdom and at 39 (LG-) (at least 40% is left).")
                .defineList("race_slope_down_cost", java.util.List.of(5.0, 20.0), () -> 0.0,
                        value -> value instanceof Number number && number.doubleValue() >= 0 && number.doubleValue() <= 100));
        RACE_LOW_BONUS_START = custom(CUSTOM_BUILDER.comment("Race stamina: the bonus drops at once to this fraction when stamina falls below the line above...")
                .defineInRange("race_low_bonus_start", 0.8, 0.0, 1.0));
        RACE_LOW_BONUS_END = custom(CUSTOM_BUILDER.comment("...and keeps falling to this fraction at empty.")
                .defineInRange("race_low_bonus_end", 0.1, 0.0, 1.0));
        RACE_EXHAUSTED_SPEED = custom(CUSTOM_BUILDER.comment("Race exhaustion: a runner whose stamina runs out is exhausted. They cruise at this fraction of what cruising would be",
                "without it. They also can't jump and get no action points back.")
                .defineInRange("race_exhausted_speed", 0.8, 0.1, 1.0));
        RACE_EXHAUSTED_SPRINT = custom(CUSTOM_BUILDER.comment("Race exhaustion: sprinting is this many times the exhausted cruise (close to 1: no strength left to sprint).")
                .defineInRange("race_exhausted_sprint", 1.03, 1.0, 2.0));
        RACE_EXHAUSTED_ACCEL = custom(CUSTOM_BUILDER.comment("Race exhaustion: what acceleration is multiplied by.")
                .defineInRange("race_exhausted_accel", 0.5, 0.0, 1.0));
        RACE_EXHAUSTED_UNTIL = custom(CUSTOM_BUILDER.comment("Race exhaustion: it ends when stamina is back to this fraction of the bar, so a short rest doesn't clear it.")
                .defineInRange("race_exhausted_until", 0.1, 0.0, 1.0));
        RACE_BLOCK_LENGTH = custom(CUSTOM_BUILDER.comment("Race traffic: someone this many blocks or less behind another runner, in the same lane, can't run faster than them",
                "and has to go round (0 = runners don't block each other).")
                .defineInRange("race_block_length", 3.0, 0.0, 20.0));
        RACE_BLOCK_DECEL = custom(CUSTOM_BUILDER.comment("Race traffic: how quickly a blocked runner slows down to that, in blocks per second per second.")
                .defineInRange("race_block_decel", 6.0, 0.01, 1000.0));
        RACE_AI_BOOST = custom(CUSTOM_BUILDER.comment("Computer runners: what every one of their stats is multiplied by (like a mood).")
                .defineInRange("race_computer_boost", 1.05, 0.1, 10.0));
        CUP_COPY_BOOST = custom(CUSTOM_BUILDER.comment("Race Circuit, Enemy of My Enemy: what every stat of the copy of your Umamusume is multiplied by, in place of race_computer_boost.")
                .defineInRange("cup_copy_boost", 1.05, 0.1, 10.0));
        RACE_AI_ERROR = custom(CUSTOM_BUILDER.comment("Computer runners: how badly they time their last sprint, as a fraction of the race's distance (standard deviation;",
                "0 = always perfect).")
                .defineInRange("race_ai_error", 0.04, 0.0, 0.5));
        RACE_AI_PACING = custom(CUSTOM_BUILDER.comment("Computer runners: pace on a pacemaker (true), or the old way: one plan worked out alone before the race (false).")
                .define("race_ai_pacing", true));
        RACE_AI_FINAL_LANES = custom(CUSTOM_BUILDER.comment("Computer runners: from the race's last corner on they spread out (the further out, the further) and,",
                "held up, look for any free lane, moving over quicker and not back in; false: they keep to their lanes as before.")
                .define("race_ai_final_lanes", true));
        RACE_PLAYER_SIDESTEP = custom(CUSTOM_BUILDER.comment("Race: a player moving across the course faster than the first number (blocks per second; computer runners move",
                "at 1.2, 2.4 from the last corner) is slowed by the second for each block per second more, at most by the third (fractions of",
                "full speed and cruise): changing lanes in a hurry costs speed.")
                .defineList("race_player_sidestep", java.util.List.of(1.5, 0.08, 0.3), () -> 0.0,
                        value -> value instanceof Number number && number.doubleValue() >= 0 && number.doubleValue() <= 100));
        RACE_CONTESTS = custom(CUSTOM_BUILDER.comment("Race: fights for position and duels (the original game's) for everyone, players too; false: neither.",
                "Fight for position: early on (150 m to a quarter of the race), front runners (or runaways) close together go faster and spend",
                "more stamina for a while. Duel: on the final straight, runners in the front half side by side for a second and a half go faster",
                "and accelerate quicker until one of them drops away. Guts decides how much.")
                .define("race_contests", true));
        RACE_POSITION_FIGHT = custom(CUSTOM_BUILDER.comment("Race fights for position: extra full speed with guts of 39, LG- (a fraction), seconds it lasts, seconds more with that",
                "guts, and what stamina costs meanwhile for front runners and for runaways (times).")
                .defineList("race_position_fight", java.util.List.of(0.02, 6.0, 6.0, 1.4, 2.5), () -> 1.0,
                        value -> value instanceof Number number && number.doubleValue() >= 0 && number.doubleValue() <= 100));
        RACE_DUEL = custom(CUSTOM_BUILDER.comment("Race duels: extra full speed and acceleration with guts of 39, LG- (fractions). Worth about a speed skill of level II.")
                .defineList("race_duel_gain", java.util.List.of(0.14, 0.3), () -> 0.0,
                        value -> value instanceof Number number && number.doubleValue() >= 0 && number.doubleValue() <= 10));
        RACE_DUEL_RANGE = custom(CUSTOM_BUILDER.comment("Race duels: how close side by side is, in blocks: along the course and across it to start one, and across it to stay in one.")
                .defineList("race_duel_range", java.util.List.of(2.0, 2.0, 2.5), () -> 2.0,
                        value -> value instanceof Number number && number.doubleValue() >= 0 && number.doubleValue() <= 100));
        RACE_AI_BANDS = custom(CUSTOM_BUILDER.comment("Computer runners: how many blocks behind the pacemaker pace chasers, late surgers and end closers keep until the bands",
                "end, nearest and furthest, at 2400 m (other distances in proportion). Runaways and front runners keep no band: they go for the lead.")
                .defineList("race_ai_style_bands", java.util.List.of(3.0, 6.5, 7.0, 12.0, 12.0, 18.0), () -> 1.0,
                        value -> value instanceof Number number && number.doubleValue() >= 0 && number.doubleValue() <= 1000));
        RACE_AI_KEEP = custom(CUSTOM_BUILDER.comment("Computer runners: until the final leg they keep the stamina a sprint through it takes, times this, for runaways, front runners,",
                "pace chasers, late surgers and end closers (each one a little more or less); the rest they may spend getting where they want to be.")
                .defineList("race_ai_keep_margin", java.util.List.of(1.04, 1.06, 1.1, 1.15, 1.2), () -> 1.1,
                        value -> value instanceof Number number && number.doubleValue() >= 0 && number.doubleValue() <= 10));
        RACE_AI_BAND_UNTIL = custom(CUSTOM_BUILDER.comment("Computer runners: the bands end at this fraction of the distance (the original game: 10 of 24 sections). From there to",
                "the final leg whoever has stamina to spare moves up or keeps the lead, a couple of seconds at a time.")
                .defineInRange("race_ai_bands_until", 0.42, 0.0, 1.0));
        RACE_AI_LEAD = custom(CUSTOM_BUILDER.comment("Computer runners: the lead a pacemaker keeps (blocks at 2400 m) when she is the only front runner, when she is a runaway,",
                "and when there are several front runners; closer than two thirds of it, she sprints.")
                .defineList("race_ai_lead", java.util.List.of(4.0, 6.5, 2.0), () -> 2.0,
                        value -> value instanceof Number number && number.doubleValue() >= 0 && number.doubleValue() <= 1000));
        RACE_AI_PACEMAKER_TEMPO = custom(CUSTOM_BUILDER.comment("Computer runners: a pacemaker with nobody close goes at this much of her cruise, paying stamina for it (1 = just cruises).")
                .defineInRange("race_ai_pacemaker_tempo", 1.08, 1.0, 2.0));
        RACE_AI_END_TARGET = custom(CUSTOM_BUILDER.comment("Computer runners: they time their last sprint to reach the line with this much of their stamina left; what's below it is for",
                "emergencies (a timing error, somebody going for it, not easing off once going).")
                .defineInRange("race_ai_end_target", 0.10, 0.0, 1.0));
        RACE_PACEMAKER_DROP = custom(CUSTOM_BUILDER.comment("Computer runners: a pacemaker this many blocks clear of the rest (at 2400 m) gets chased by the front runners and the",
                "best of the rest, as long as they are getting closer; once they aren't, she's let go until the gap is back to half that.")
                .defineInRange("race_pacemaker_drop", 10.0, 0.0, 1000.0));
        RACE_AI_FORM = custom(CUSTOM_BUILDER.comment("Computer runners: how they feel on the day, which nobody knows: all their stats are multiplied by 1 plus or minus",
                "about this (standard deviation; 0 = always the same).")
                .defineInRange("race_ai_form", 0.04, 0.0, 0.5));
        RACE_MEETING_LEVELS = custom(CUSTOM_BUILDER.comment("Race meetings: what the computer runners' stats are around (1 to " + UmaSoulUtils.MAX_PROPERTY + "; 15 = S), for debut, pre-open, open, GIII, GII and GI races.",
                "A race's data may add grades on top (\"difficulty\"); Major Matches (URA Finals, the zodiac cups) go by the player who holds them instead.")
                .defineList("race_meeting_grade_levels", java.util.List.of(3, 5, 7, 11, 13, 15), () -> 10,
                        value -> value instanceof Number number && number.intValue() >= 1 && number.intValue() <= UmaSoulUtils.MAX_PROPERTY));
        RACE_MEETING_REWARDS = custom(CUSTOM_BUILDER.comment("Race meetings: what first, second, third and everyone else who finishes gets, as a share of what the",
                "terminal's quick race pays for the same soul.")
                .defineList("race_meeting_rewards", java.util.List.of(1.0, 0.4, 0.25, 0.1), () -> 0.1,
                        value -> value instanceof Number number && number.doubleValue() >= 0 && number.doubleValue() <= 100));
        RACE_ZODIAC_BOOK_CHANCE = custom(CUSTOM_BUILDER.comment("Zodiac cups: the chance that whoever held one and won it also gets a skill book (a special skill more often than an upper one).")
                .defineInRange("race_zodiac_book_chance", 0.08, 0.0, 1.0));
        RACE_BET_POOLS = custom(CUSTOM_BUILDER.comment("Betting: how many horse tickets the crowd bets on a race, for debut, pre-open, open, GIII, GII and GI races.",
                "It's the most anybody can make out of it: whoever stakes a lot against it ruins their own odds. 0 = only what players bet.")
                .defineList("race_bet_pools", java.util.List.of(500, 800, 1200, 2000, 3000, 5000), () -> 1000,
                        value -> value instanceof Number number && number.intValue() >= 0));
        RACE_BET_KEEP = custom(CUSTOM_BUILDER.comment("Betting: the share of the money that is paid out again.")
                .defineInRange("race_bet_keep", 0.8, 0.0, 1.0));
        RACE_BET_CROWD_MAX = custom(CUSTOM_BUILDER.comment("Betting: the crowd puts at most this share of its money on one runner, however sure she is to win.",
                "The more it does, the more those make who bet against a favourite who loses on purpose.")
                .defineInRange("race_bet_crowd_max", 0.5, 0.05, 1.0));
        RACE_BET_UNIT = custom(CUSTOM_BUILDER.comment("Betting: bets are multiples of this many tickets.")
                .defineInRange("race_bet_unit", 10, 1, 1000000));
        RACE_TICKET_VALUES = custom(CUSTOM_BUILDER.comment("Horse tickets: what can be paid in at the race terminal, and how many tickets one of it buys.")
                .defineList("race_ticket_values", java.util.List.of("minecraft:iron_ingot=10", "minecraft:gold_ingot=20", "minecraft:diamond=80", "umapyoi:jewel=80",
                        "minecraft:netherite_ingot=320", "minecraft:iron_block=90", "minecraft:gold_block=180", "minecraft:diamond_block=720", "minecraft:netherite_block=2880"),
                        () -> "minecraft:diamond=80", value -> value instanceof String));
        RACE_TICKET_JEWEL_PRICE = custom(CUSTOM_BUILDER.comment("Horse tickets: how many a jewel costs. Below what things are paid in for, tickets would turn one into the other.")
                .defineInRange("race_ticket_jewel_price", 100, 1, 1000000));
        RACE_JUMP_STAMINA = custom(CUSTOM_BUILDER.comment("Race stamina: points each jump costs (the same as sprinting this many blocks).")
                .defineInRange("race_jump_stamina", 10.0, 0.0, 10000.0));
        RACE_REST_SECONDS = custom(CUSTOM_BUILDER.comment("Race stamina: standing still this long starts a slow recovery.")
                .defineInRange("race_rest_seconds", 2, 0, 60));
        RACE_STAMINA_REGEN_PERCENT = custom(CUSTOM_BUILDER.comment("Race stamina: percent of the bar recovered per second while resting.")
                .defineInRange("race_stamina_regen_percent", 0.5, 0.0, 100.0));
        RACE_ACTION_POINT_REGEN = custom(CUSTOM_BUILDER.comment("Skill action points in the race world recover at this fraction of the usual rate at the lowest wisdom;",
                "higher wisdom raises it along the stat curve, up to race_action_point_regen_max.")
                .defineInRange("race_action_point_regen", 0.5, 0.0, 1.0));
        RACE_SKILL_SPEED_PER_LEVEL = custom(CUSTOM_BUILDER.comment("Race speed: each level of the Speed effect (what speed skills give) multiplies the Umamusume bonus by 1 + this.",
                "It only touches the bonus, never the plain player's speed; vanilla Speed is 0.2 per level of the whole speed.")
                .defineInRange("race_skill_speed_per_level", 0.2, 0.0, 10.0));
        RACE_PHASE_MIDDLE_FROM = custom(CUSTOM_BUILDER.comment("Race phases: the middle part starts at this fraction of the distance (the opening is before it).")
                .defineInRange("race_phase_middle_from", 1.0 / 6, 0.0, 1.0));
        RACE_PHASE_FINAL_FROM = custom(CUSTOM_BUILDER.comment("Race phases: the late part (final leg) starts at this fraction of the distance.")
                .defineInRange("race_phase_final_from", 2.0 / 3, 0.0, 1.0));
        RACE_PHASE_SPURT_FROM = custom(CUSTOM_BUILDER.comment("Race phases: the last spurt starts at this fraction of the distance (the original game splits a race in sixths: 1, 3, 1, 1).")
                .defineInRange("race_phase_spurt_from", 5.0 / 6, 0.0, 1.0));
        RACE_ACTION_POINT_REGEN_MAX = custom(CUSTOM_BUILDER.comment("Skill action points in the race world never recover faster than this fraction of the usual rate.")
                .defineInRange("race_action_point_regen_max", 0.9, 0.0, 1.0));
        RACE_ACCEL_BASE = custom(CUSTOM_BUILDER.comment("Race acceleration, in blocks per second per second, at the lowest power. Sprinting doesn't reach full speed at once:",
                "it climbs at this rate (plus the power part below).")
                .defineInRange("race_accel_base", 0.25, 0.0, 100.0));
        RACE_ACCEL_SCALE = custom(CUSTOM_BUILDER.comment("Race acceleration: what the power stat adds at most (same curve as speed).")
                .defineInRange("race_accel_scale", 0.55, 0.0, 100.0));
        RACE_DECEL = custom(CUSTOM_BUILDER.comment("Race deceleration, in blocks per second per second, when the target drops (stopped sprinting, stamina fell below the line).")
                .defineInRange("race_decel", 0.8, 0.01, 100.0));
        RACE_START_DASH = custom(CUSTOM_BUILDER.comment("Race start: extra acceleration out of the gates, until cruising speed is first reached, at the lowest power.")
                .defineInRange("race_start_dash_base", 2.5, 0.0, 100.0));
        RACE_START_DASH_POWER = custom(CUSTOM_BUILDER.comment("Race start: what the power stat adds to that at most (same curve as speed), so strong runners get away first.")
                .defineInRange("race_start_dash_power", 3.0, 0.0, 100.0));
        RACE_START_SPEED = custom(CUSTOM_BUILDER.comment("Race start: speed when the gates open, as a fraction of the plain player's sprint.")
                .defineInRange("race_start_speed", 0.15, 0.0, 2.0));
        RACE_SPRINT_KICK = custom(CUSTOM_BUILDER.comment("Race: starting to sprint puts you at once this fraction of the way from cruising to full speed (it never stacks).")
                .defineInRange("race_sprint_kick", 0.2, 0.0, 1.0));
        RACE_STYLE_STRENGTH = custom(CUSTOM_BUILDER.comment("Running styles: how strongly the original game's per-phase speed and acceleration coefficients apply (1 = as in the original, 0 = off).")
                .defineInRange("race_style_strength", 1.0, 0.0, 10.0));
        RACE_CHARGE_BLOCKS = custom(CUSTOM_BUILDER.comment("Saving up for the last leg: until the final third, runners save up by their place in the field (nothing in front,",
                "the most at the very back, times their aptitude for running there). Used while sprinting in the final third, a full one is worth",
                "this many blocks (0 = off).")
                .defineInRange("race_charge_blocks", 24.0, 0.0, 1000.0));
        RACE_CHARGE_SPEED = custom(CUSTOM_BUILDER.comment("Saving up for the last leg: how much faster the sprint is while it is used, as a fraction.")
                .defineInRange("race_charge_speed", 0.14, 0.0, 10.0));
        RACE_CHARGE_GAP = custom(CUSTOM_BUILDER.comment("Saving up for the last leg: not while further than this many blocks behind the runner just in front.")
                .defineInRange("race_charge_gap", 10.0, 0.0, 10000.0));
        RACE_FRONT_STAMINA_SAVE = custom(CUSTOM_BUILDER.comment("Leading: until the final third, a runner in the front-runner places (the first two of twelve) uses this much less stamina",
                        "(the first all of it, the one behind half), times their aptitude for running in front; not runaways. What the others get from saving up. 0 = off.")
                .defineInRange("race_front_stamina_save", 0.08, 0.0, 0.9));
        RACE_MOOD_MULTIPLIERS = custom(CUSTOM_BUILDER.comment("Race: what the motivation multiplies every stat by, from perfect to bad (the original game's values).",
                "Survival's multipliers are separate.")
                .defineList("race_mood_multipliers", java.util.List.of(1.04, 1.02, 1.0, 0.98, 0.96), () -> 1.0,
                        value -> value instanceof Number number && number.doubleValue() >= 0 && number.doubleValue() <= 10));
        RACE_GUTS_FLOOR_MAX = custom(CUSTOM_BUILDER.comment("Race stamina: how much of the Umamusume speed bonus is still there at empty with guts of 39, LG- (lowest guts: race_low_bonus_end).")
                .defineInRange("race_guts_floor_max", 0.4, 0.0, 1.0));
        RACE_GROUND_ACCEL = custom(CUSTOM_BUILDER.comment("Race ground: what acceleration is multiplied by on firm, yielding and heavy ground (from the weather: sunny, rain, thunderstorm).")
                .defineList("race_ground_accel", java.util.List.of(1.0, 0.95, 0.88), () -> 1.0,
                        value -> value instanceof Number number && number.doubleValue() >= 0 && number.doubleValue() <= 10));
        RACE_GROUND_DRAIN = custom(CUSTOM_BUILDER.comment("Race ground: what the stamina drain is multiplied by on firm, yielding and heavy ground.")
                .defineList("race_ground_drain", java.util.List.of(1.0, 1.03, 1.08), () -> 1.0,
                        value -> value instanceof Number number && number.doubleValue() >= 0 && number.doubleValue() <= 10));
        CUSTOM_BUILDER.pop();

        CUSTOM_CONFIG = CUSTOM_BUILDER.build();
    }
    static {
        ModConfigSpec.Builder CLIENT_BUILDER = new ModConfigSpec.Builder();
        CLIENT_BUILDER.comment("Client settings").push("client");
        VANILLA_ARMOR_RENDER = CLIENT_BUILDER.comment("Determines whether to render vanilla armor slot's model.",
                "Player's armor won't render after closing this.").define("vanilla_armor_render", false);

        OVERLAY_SWITCH = CLIENT_BUILDER.comment("Decide Overlays' switch")
                .comment("Uma's selected skill and motivation won't render after closing this.")
                .define("overlay_switch", true);

        TOOLTIP_SWITCH = CLIENT_BUILDER.comment("Deciding whether to omit details.")
                .comment("After enabling, some details need to be pressed to display.").define("tooltip_switch", true);

        DISPLAY_DETAIL = CLIENT_BUILDER.comment("Deciding whether to always display skill or factor's details.")
                .define("always_display_details", false);

        HIDE_PARTS_RENDER = CLIENT_BUILDER
                .comment("Determines whether to render model's hiden parts.",
                        "Hiden parts like breasts won't render after closing this.")
                .define("hiden_parts_render", false);
        ELYTRA_RENDER = CLIENT_BUILDER
                .comment("Determines whether to render player's elytra after closed vanilla armor render.",
                        "Player's elytra won't render after closing this.")
                .define("elytra_render", true);

        EAR_ANIMATION_INTERVAL = CLIENT_BUILDER.comment("Determining the interval tick between twice ear animation.")
                .defineInRange("ear_animation_interval", 100, 10, Integer.MAX_VALUE);
        TAIL_ANIMATION_INTERVAL = CLIENT_BUILDER.comment("Determining the interval tick between twice tail animation.")
                .defineInRange("tail_animation_interval", 200, 10, Integer.MAX_VALUE);

        TOPLEFT_COORD_SKILL_X = CLIENT_BUILDER.comment("The x-coordinate of the top-left coordinate of skill overlay. Default: 102")
                .defineInRange("top_left_skill_x", 102, Integer.MIN_VALUE, Integer.MAX_VALUE);
        TOPLEFT_COORD_SKILL_Y = CLIENT_BUILDER.comment("The y-coordinate of the top-left coordinate of skill overlay. Default: -21")
                .defineInRange("top_left_skill_y", -21, Integer.MIN_VALUE, Integer.MAX_VALUE);
        TOPLEFT_COORD_MOTIVATION_X = CLIENT_BUILDER.comment("The x-coordinate of the top-left coordinate of motivation overlay. Default: 118")
                .defineInRange("top_left_motivation_x", 118, Integer.MIN_VALUE, Integer.MAX_VALUE);
        TOPLEFT_COORD_MOTIVATION_Y = CLIENT_BUILDER.comment("The y-coordinate of the top-left coordinate of motivation overlay. Default: -45",
                "(high enough that a skill in use, whose frame burns, doesn't lick at it)")
                .defineInRange("top_left_motivation_y", -45, Integer.MIN_VALUE, Integer.MAX_VALUE);
        TOPLEFT_COORD_CAREER_X = CLIENT_BUILDER.comment("The x-coordinate of the career calendar, from the top-left corner of the screen. Default: 4")
                .defineInRange("top_left_career_x", 4, Integer.MIN_VALUE, Integer.MAX_VALUE);
        TOPLEFT_COORD_CAREER_Y = CLIENT_BUILDER.comment("The y-coordinate of the career calendar, from the top-left corner of the screen. Default: 4")
                .defineInRange("top_left_career_y", 4, Integer.MIN_VALUE, Integer.MAX_VALUE);

        CLIENT_BUILDER.pop();
        CLIENT_CONFIG = CLIENT_BUILDER.build();
    }
}
