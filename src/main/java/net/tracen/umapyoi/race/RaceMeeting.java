package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.tracen.umapyoi.advancements.trigger.UmapyoiActionTrigger;
import net.tracen.umapyoi.registry.races.RaceDifficulty;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.api.UmapyoiAPI;
import net.tracen.umapyoi.block.CourseSliceBlock;
import net.tracen.umapyoi.data.builtin.UmaDataRegistry;
import net.tracen.umapyoi.item.UmaRaceTicketItem;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.race.track.TrackGeometry;
import net.tracen.umapyoi.registry.races.Race;
import net.tracen.umapyoi.registry.races.RaceLoot;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.utils.UmaSkillUtils;
import net.tracen.umapyoi.registry.races.RaceRegistry;
import net.tracen.umapyoi.registry.races.field.RaceField;
import net.tracen.umapyoi.registry.umadata.Motivations;
import net.tracen.umapyoi.registry.umadata.UmaDataAptitude;
import net.tracen.umapyoi.registry.umadata.UmaDataBasicStatus;
import net.tracen.umapyoi.utils.Aptitude;
import net.tracen.umapyoi.utils.Distance;
import net.tracen.umapyoi.utils.Surface;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/**
 * A race anyone on the server can come to: someone hands in a race ticket, the race world is laid out for
 * that race and opens, and after it the world closes again. There's one at a time; the rest of the time
 * nobody gets in.
 * <ul>
 * <li>PREPARING: the course is built and dressed.</li>
 * <li>OPEN: people come to run or to watch, and come and go as they like. The field is full of computer
 * runners from the start; whoever enters takes one's stall. A runner who is out when entries close has
 * withdrawn.</li>
 * <li>CLOSED: the field is settled; leaving now is giving up. Shortly before the start the runners
 * are put into the stalls; if nobody is there by then, it's off and the ticket goes back.</li>
 * <li>RUNNING: the race ({@link RaceSession}). If nobody is there to run or watch, and nobody has bet on it, it's simply off.</li>
 * <li>RESULTS: everyone is in, and it takes a moment until the result is announced.</li>
 * <li>LEAVING: fireworks, and time to go (15 seconds at most once nobody is left).</li>
 * </ul>
 * Nothing of it is saved: when the server stops before the start, the ticket is returned
 * ({@link RaceMail}).
 */
@EventBusSubscriber(modid = Umapyoi.MODID)
public final class RaceMeeting {
    public enum Stage {
        PREPARING, OPEN, CLOSED, RUNNING, RESULTS, LEAVING;

        public String key() {
            return "umapyoi.meeting.stage." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Fireworks go up this long, one every so many ticks. */
    private static final int FIREWORK_TICKS = 20 * 20;
    private static final int FIREWORK_EVERY = 8;
    /** Once nobody is left in the race world, it closes in this long at most. */
    private static final int EMPTY_LEAVE_TICKS = 15 * 20;
    /** Those who watch are told where everyone is every so many ticks. */
    static final int LIVE_EVERY = 2;
    /** Computer runners start walking up to the stalls this long before the players are put in. */
    private static final int WALK_IN_SECONDS = 15;
    /** How long the runners' screens take to go dark before the call (the fade on the client is as long). */
    private static final int CALL_FADE_TICKS = 7;
    /** Runners arrive this many blocks before the line. */
    private static final double ARRIVE_BEFORE_LINE = 14;

    /** A stall: a computer runner, or the player who took her place. */
    static final class Slot {
        final int lane;
        private final RaceOpponent opponent;
        /** A time trial's stall for any player who comes: its computer runner never runs. */
        final boolean spare;
        /** The copy of the entrant's horse. */
        private final boolean copy;
        @Nullable
        private UUID player;
        String playerName = "";
        /** The runner's soul: the player's, as far as known, or hers. */
        ItemStack soul;
        private OddsFingerprint oddsFingerprint;
        /** The player gave up after entries closed: the stall stays empty. */
        boolean scratched;

        private Slot(int lane, RaceOpponent opponent, boolean spare, boolean copy) {
            this.lane = lane;
            this.opponent = opponent;
            this.spare = spare;
            this.copy = copy;
            this.soul = opponent.soul();
        }

        @Nullable
        UUID player() {
            return player;
        }

        /** Somebody is in it, as far as is known now. */
        boolean runs() {
            return !scratched && (player != null || !spare);
        }
    }

    /** What the odds were last worked out with for one runner. */
    private record OddsFingerprint(ResourceLocation name, Motivations mood, UmaDataBasicStatus stats,
            List<ResourceLocation> skills, UmaDataAptitude aptitudes, List<Aptitude> styles) {
    }

    private record Finisher(UUID player, int place, ItemStack soul) {
    }

    @Nullable
    private static RaceMeeting current;

    private final MinecraftServer server;
    final int meetingId;
    final ServerLevel level;
    final Race race;
    final RaceSetup setup;
    /** A custom race's settings (no rewards, anyone may run); null for any other race. */
    @Nullable
    final CustomRace custom;
    @Nullable
    final CupRun cup;
    /** The racecourse it stands for. */
    final ResourceLocation field;
    final UUID applicant;
    final String applicantName;
    private final boolean applicantRuns;
    private final ItemStack ticket;
    final int runnerLevel;
    /** What the computer runners' stats are around: speed, stamina, power, guts, wisdom. */
    private final int[] around;
    private final RaceMeetingView view;
    final List<Slot> slots = new ArrayList<>();
    /** Who came through the meeting, as opposed to an operator who was there anyway. */
    private final Set<UUID> visitors = new HashSet<>();
    /** Operators looking round freely ({@code /umapyoi race bypass}): nothing keeps them off the course or to the grounds. */
    private static final Set<UUID> BYPASS = new HashSet<>();
    private final Map<UUID, Finisher> finishers = new LinkedHashMap<>();
    /** Runners from the stalls until the result is out: there's no leaving for them. */
    final Set<UUID> bound = new HashSet<>();
    Stage stage = Stage.PREPARING;
    private int preparedPercent;
    /** Ticks to the start, then (RESULTS, LEAVING) to the end of the stage. */
    int left;
    int age;
    /** The runners are on their way to the stalls; the players are in them. */
    private boolean called;
    private boolean faded;
    /** When the call's fade was sent ({@link #age}): the call waits for the screens to be dark, even after a skip. */
    private int fadedAt;
    private final RaceParade paddock;
    private boolean loaded;
    private boolean awarded;
    /** The result, once it's announced. */
    List<RaceSession.Place> result = List.of();
    @Nullable
    RaceSession session;
    @Nullable
    RaceBets bets;
    /** The stalls from the favourite on, as last told. */
    private List<Integer> favourites = List.of();

    private RaceMeeting(ServerPlayer applicant, ServerLevel level, Race race, RaceSetup setup, @Nullable CustomRace custom,
            @Nullable CupRun cup, ResourceLocation field, boolean applicantRuns, ItemStack ticket) {
        this.server = applicant.server;
        this.meetingId = level.getRandom().nextInt();
        this.level = level;
        this.race = race;
        this.setup = setup;
        this.custom = custom;
        this.cup = cup;
        this.field = field;
        this.applicant = applicant.getUUID();
        this.applicantName = applicant.getScoreboardName();
        this.applicantRuns = applicantRuns;
        this.ticket = ticket.copyWithCount(1);
        if (custom != null) {
            this.around = new int[5];
            Arrays.fill(this.around, custom.level());
        } else {
            this.around = around(race, UmapyoiAPI.getUmaSoul(applicant), level.getRandom());
        }
        this.runnerLevel = Math.round((float) Arrays.stream(around).sum() / around.length);
        this.paddock = new RaceParade(level);
        this.view = new RaceMeetingView(this);
    }

    // ---- asking for one

    public static boolean active() {
        return current != null;
    }

    /** The race being held; null if there's none. */
    @Nullable
    static RaceSetup setup() {
        return current == null ? null : current.setup;
    }

    /**
     * Asks for the race on a ticket.
     *
     * @param run whether the applicant means to run in it
     * @return why not, or null: then the ticket is used up
     */
    @Nullable
    public static Component apply(ServerPlayer player, ItemStack ticket, boolean run) {
        if (RaceWorld.busy())
            return Component.translatable("umapyoi.meeting.problem.busy");
        ServerLevel level = RaceWorld.level(player.server);
        if (level == null)
            return Component.translatable("umapyoi.command.race.missing");
        ResourceLocation id = UmaRaceTicketItem.getRaceID(ticket);
        Race race = id.equals(RaceRegistry.DEFAULT.location()) ? null : UmapyoiAPI.getRaceRegistry(level).get(id);
        if (race == null)
            return Component.translatable("tooltip.umapyoi.race.unavailable.invalid");
        ItemStack soul = UmapyoiAPI.getUmaSoul(player);
        if (adaptive(race) && !run)
            return Component.translatable("umapyoi.meeting.problem.adaptive");
        if (run) {
            Component problem = problem(race, soul);
            if (problem != null)
                return problem;
        }
        RandomSource random = level.getRandom();
        CustomRace custom = race.custom() ? ticket.getOrDefault(DataComponentsTypeRegistry.CUSTOM_RACE, CustomRace.DEFAULT).clamped() : null;
        double sky = random.nextDouble();
        double storm = UmapyoiConfig.RACE_MEETING_STORM_CHANCE.get();
        RaceWeather weather = custom != null && custom.fixedWeather() != null ? custom.fixedWeather() : sky < storm ? RaceWeather.THUNDER
                : sky < storm + UmapyoiConfig.RACE_MEETING_RAIN_CHANCE.get() ? RaceWeather.RAIN : RaceWeather.SUNNY;
        RaceSetup setup;
        ResourceLocation fieldId;
        if (custom != null) {
            RaceField field = UmapyoiAPI.getRaceFieldRegistry(level).get(custom.field());
            fieldId = custom.field();
            setup = new RaceSetup(custom.meters(), custom.surface(), field != null && field.leftHanded(), weather);
        } else {
            RaceField field = race.field(level, soul);
            fieldId = field != null ? field.id() : race.field();
            int usual = race.length(soul), meters = race.rules().meters(weather.thundering(), usual);
            if (meters != usual)
                player.sendSystemMessage(Component.translatable("umapyoi.meeting.course_closed", meters).withStyle(ChatFormatting.YELLOW));
            setup = new RaceSetup(meters, race.surface(soul), field != null && field.leftHanded(), weather, race.attrCorr, null, race.rules().skills());
        }
        hold(player, level, race, setup, custom, null, fieldId, run, ticket);
        return null;
    }

    /** Holds the next circuit race using only its saved course and field. */
    @Nullable
    static Component cup(ServerPlayer player, CupRun run) {
        CupLeg leg = run.next();
        ServerLevel level = RaceWorld.level(player.server);
        if (level == null)
            return Component.translatable("umapyoi.command.race.missing");
        RaceSetup setup = new RaceSetup(leg.meters(), leg.surface(), leg.leftHanded(), leg.weather(), leg.corrected(), null, leg.skills(), leg.twists());
        hold(player, level, leg.meetingRace(), setup, leg.custom(), run, leg.field(), true, ItemStack.EMPTY);
        return null;
    }

    static boolean inCup(ServerPlayer player) {
        return current != null && current.cup != null && current.applicant.equals(player.getUUID());
    }

    /** The entered soul to wear in place of the player's own, if this meeting lends one. */
    static ItemStack loan(ServerPlayer player) {
        if (!inCup(player) || current.cup.snapshot().isEmpty())
            return ItemStack.EMPTY;
        Slot slot = current.slot(player.getUUID());
        if (slot == null || slot.scratched || Cup.problem(current.cup, Cup.ownSoul(player)) != null)
            return ItemStack.EMPTY;
        return slot.soul.copy();
    }

    /** This player's circuit race is over and its result out. */
    static boolean cupDone(ServerPlayer player) {
        return inCup(player) && current.stage == Stage.LEAVING;
    }

    private static void hold(ServerPlayer player, ServerLevel level, Race race, RaceSetup setup, @Nullable CustomRace custom,
            @Nullable CupRun cup, ResourceLocation fieldId, boolean run, ItemStack ticket) {
        // a venue with two loops of the race's surface (Kyoto's turf): which one, decided once for the whole meeting
        CourseLibrary.Venue venue = RaceWorld.venueFor(fieldId);
        if (venue != null)
            setup = setup.withLoop(venue.choose(setup.surface(), setup.distanceMeters(),
                    custom != null ? RaceLoop.of(custom.loop()) : RaceLoop.of(level, race), level.getRandom()));
        current = new RaceMeeting(player, level, race, setup, custom, cup, fieldId, run, ticket);
        current.prepare();
    }

    /** A race whose distance or surface goes by the soul that runs it. */
    public static boolean adaptive(Race race) {
        return race.distance == Distance.ADAPTIVE || race.surface == Surface.ADAPTIVE;
    }

    /** Why this soul can't run in the race, or null. */
    @Nullable
    public static Component problem(Race race, ItemStack soul) {
        if (!UmaSoulUtils.hasSoulData(soul))
            return Component.translatable("umapyoi.meeting.problem.no_soul");
        return race.getUnavailableReason(soul);
    }

    /**
     * What the computer runners' stats are around, by the race's grade and what its data adds; for a
     * Major Match, the least they can be (their floor).
     */
    public static int runnerLevel(Race race) {
        if (race.difficulty().isMajor())
            return race.difficulty().major().get().floor();
        List<? extends Integer> levels = UmapyoiConfig.RACE_MEETING_LEVELS.get();
        int index = Math.min(race.ranking().ordinal(), levels.size() - 1);
        return index < 0 ? 10 : Mth.clamp(levels.get(index) + race.difficulty().strength(), 1, UmaSoulUtils.MAX_PROPERTY);
    }

    /**
     * Each of the computer runners' five stats is around this. For a Major Match it goes by the soul of
     * the player who holds it, a few grades higher, and never under the floor; otherwise by the race.
     */
    private static int[] around(Race race, ItemStack host, RandomSource random) {
        int[] around = new int[5];
        if (race.difficulty().major().isEmpty()) {
            Arrays.fill(around, runnerLevel(race));
            return around;
        }
        RaceDifficulty.Major major = race.difficulty().major().get();
        int above = major.above().draw(random);
        int[] own = UmaSoulUtils.hasSoulData(host) ? UmaSoulUtils.getProperty(host).toArray() : new int[5];
        for (int i = 0; i < 5; i++)
            around[i] = Mth.clamp(Math.max(own[i] + above, major.floor()), 1, UmaSoulUtils.MAX_PROPERTY);
        return around;
    }

    private void prepare() {
        sync();
        // Held at its field's venue, or at Nullum (the stadium) if the field has none: built there first if need be.
        if (RaceWorld.switchTo(level, field, percent -> progress(percent / 2), () -> {
            if (current == this)
                dress();
        }))
            return;
        RacecourseData data = RacecourseData.get(level);
        if (data.built()) {
            dress();
            return;
        }
        RaceWorld.build(level, RaceWorld.configuredTrack(), percent -> progress(percent / 2), result -> {
            if (current == this)
                dress();
        });
    }

    private void dress() {
        boolean dressing = RaceWorld.dress(level, setup, percent -> progress(50 + percent / 2), () -> {
            if (current == this)
                open();
        });
        if (!dressing)
            open();
    }

    private void progress(int percent) {
        preparedPercent = percent;
        ServerPlayer player = server.getPlayerList().getPlayer(applicant);
        if (current == this && player != null)
            player.displayClientMessage(Component.translatable("umapyoi.race.trial.preparing", percent), true);
    }

    private void open() {
        RacecourseData data = RacecourseData.get(level);
        RaceWorld.hoist(level, data, field);
        TrackGeometry track = RaceWorld.raceTrack(data, setup);
        boolean trial = custom != null && custom.trial();
        session = new RaceSession(level, track, data.origin(), setup, UmapyoiConfig.RACE_MEETING_STRAGGLER_SECONDS.get() * 20, new RaceSession.Listener() {
            @Override
            public void opened() {
                stage = Stage.RUNNING;
                if (!trial && UmapyoiConfig.RACE_EXPERIMENTAL_ATMOSPHERE.get())
                    view.startCommentary();
                sync();
            }

            @Override
            public void finished(ServerPlayer player, int place, double time) {
                ItemStack soul = UmapyoiAPI.getUmaSoul(player);
                finishers.put(player.getUUID(), new Finisher(player.getUUID(), place, soul.copy()));
                record(player, place == 1);
                if (place == 1 && custom == null && race.id().equals(RaceRegistry.ARIMA_KINEN.location())
                        && UmaSoulUtils.getName(soul).equals(UmaDataRegistry.HARU_URARA.location()))
                    UmapyoiActionTrigger.fire(player, UmapyoiActionTrigger.URARA_ARIMA);
            }

            @Override
            public void gaveUp(ServerPlayer player, boolean timedOut) {
                if (cup != null && timedOut)
                    return;
                Slot slot = slot(player.getUUID());
                if (slot != null && session != null && session.opened())
                    slot.scratched = true;
                else if (slot != null)
                    scratch(slot);
                if (session != null && session.opened())
                    record(player, false);
                // Out of the race (left behind at a course switch, say): free to go, and a spectator from now on (the
                // grounds send them to the stand, where they get the kit).
                bound.remove(player.getUUID());
                sync();
            }
        });
        session.loopSwitch(RaceWorld.loopSwitch(level, setup));
        int runners = custom != null ? custom.runners() : race.runners();
        runners = Mth.clamp(runners, trial ? 1 : 2, RaceSession.stalls(track));
        // A time trial has every stall ready: players who come when it's full take a spare one.
        int made = trial ? RaceSession.stalls(track) : runners;
        List<Double> stalls = new ArrayList<>();
        for (int lane = 0; lane < RaceSession.stalls(track); lane++)
            stalls.add(RaceSession.stallOffset(track, lane));
        if (setup.twists().scatteredGates())
            Util.shuffle(stalls, level.getRandom());
        List<RaceOpponent> field = RaceOpponent.field(level, track, setup, session.layout(), session.distance(), RaceSession.PLAIN_SPRINT,
                around.clone(), rivalSkills(runners), moods(), stalls.subList(0, made), ItemStack.EMPTY, level.getRandom());
        ItemStack copied = setup.twists().copy() ? copied() : ItemStack.EMPTY;
        int copy = copied.isEmpty() ? -1 : level.getRandom().nextInt(field.size());
        if (copy >= 0) {
            double boost = UmapyoiConfig.CUP_COPY_BOOST.get();
            field.set(copy, RaceOpponent.of(UmapyoiAPI.getUmaDataRegistry(level), track, setup, session.layout(), session.distance(),
                    RaceSession.PLAIN_SPRINT, copied, boost, boost, true, stalls.get(copy), level.getRandom()));
        }
        for (int i = 0; i < field.size(); i++) {
            RaceOpponent opponent = field.get(i);
            Slot slot = new Slot(opponent.lane(track), opponent, i >= runners, i == copy);
            slots.add(slot);
            if (!slot.spare)
                session.add(opponent);
        }
        List<? extends Integer> pools = UmapyoiConfig.RACE_BET_POOLS.get();
        int pool = pools.isEmpty() ? 0 : pools.get(Math.min(race.ranking().ordinal(), pools.size() - 1));
        bets = new RaceBets(server, level, track, setup, session, pool, custom != null);
        bets.field(entries());
        stage = Stage.OPEN;
        // Nobody else can enter a circuit race: it starts where entries close, with the time to look at the field.
        left = (cup != null ? UmapyoiConfig.RACE_MEETING_CLOSE_SECONDS : UmapyoiConfig.RACE_MEETING_OPEN_SECONDS).get() * 20;
        if (cup == null)
            announceOpening();
        ServerPlayer player = server.getPlayerList().getPlayer(applicant);
        if (applicantRuns && player != null && player.isAlive()) {
            Component problem = enterThis(player);
            if (problem != null)
                card(player, RaceCardPayload.BAD, problem);
        }
        if (cup != null && (slot(applicant) == null || player.level() != level))
            end(null);
        else
            sync();
    }

    /** The entrant's horse as a rival: as she is, but with no stat below the field's level. */
    private ItemStack copied() {
        ServerPlayer player = server.getPlayerList().getPlayer(applicant);
        ItemStack soul = cup.snapshot().orElseGet(() -> player == null ? ItemStack.EMPTY : Cup.ownSoul(player));
        if (!UmaSoulUtils.hasSoulData(soul))
            return ItemStack.EMPTY;
        ItemStack copy = CupDraw.copy(soul);
        copy.set(DataComponentsTypeRegistry.UMADATA_BASIC_STATUS, UmaDataBasicStatus.init(
                Arrays.stream(UmaSoulUtils.getProperty(soul).toArray()).map(stat -> Math.max(stat, runnerLevel)).toArray()));
        return copy;
    }

    private List<Motivations> moods() {
        if (cup != null)
            return setup.twists().moods();
        Motivations fixed = custom == null ? null : custom.fixedMood();
        return fixed == null ? List.of() : List.of(fixed);
    }

    @Nullable
    private RaceDifficulty.Major rivalSkills(int runners) {
        if (!setup.twists().rareRivals())
            return race.difficulty().major().orElse(null);
        return new RaceDifficulty.Major(1, RaceDifficulty.Range.ZERO, RaceDifficulty.Range.ZERO, RaceDifficulty.Moods.USUAL, false)
                .withRare(RivalSkills.RARE, runners);
    }

    private void announceOpening() {
        // A card for everyone (the join key opens the window), and one grey line in chat to look back on.
        boolean major = race.difficulty().major().map(RaceDifficulty.Major::announce).orElse(false);
        Component log = Component.translatable("umapyoi.meeting.opened", name(), description(), clock(left)).withStyle(ChatFormatting.GRAY);
        Component sub = Component.translatable(major ? "umapyoi.notice.major.sub" : "umapyoi.notice.open.sub", course(), clock(left));
        RaceCardPayload card = new RaceCardPayload(major ? RaceCardPayload.MAJOR : RaceCardPayload.RACE, race.ranking().ordinal(), name().plainCopy(), sub);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.sendSystemMessage(log);
            PacketDistributor.sendToPlayer(player, card);
            // A Major Match: a fanfare too.
            if (major)
                player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 0.8F, 1.0F);
        }
    }

    // ---- coming and going

    private static Component none() {
        return Component.translatable("umapyoi.meeting.problem.none");
    }

    /** For the join window: why this player can't enter now, or null if they can (or are entered already). */
    @Nullable
    public static Component joinProblem(ServerPlayer player) {
        if (current == null)
            return none();
        if (current.slot(player.getUUID()) != null)
            return null;
        return current.entryProblem(player, UmapyoiAPI.getUmaSoul(player));
    }

    @Nullable
    private Component entryProblem(ServerPlayer player, ItemStack soul) {
        if (cup != null && !applicant.equals(player.getUUID()))
            return Component.translatable("umapyoi.cup.private");
        if (stage != Stage.OPEN)
            return Component.translatable("umapyoi.meeting.problem.closed");
        return problem(soul);
    }

    @Nullable
    private Component problem(ItemStack soul) {
        return cup == null ? problem(race, soul) : Cup.problem(cup, soul);
    }

    public static boolean entered(ServerPlayer player) {
        return current != null && current.slot(player.getUUID()) != null;
    }

    static void sendDetails(ServerPlayer player, RaceDetailRequestPayload request) {
        if (current == null || !current.race.id().equals(request.race()))
            return;
        Slot slot = current.slot(player.getUUID());
        if (slot == null || slot.scratched || slot.lane + 1 != request.gate())
            return;
        // After the call, keep the soul she raced with.
        ItemStack soul = current.loaded ? slot.soul : UmapyoiAPI.getUmaSoul(player);
        if (!current.enteredSoul(soul))
            soul = slot.soul;
        RaceSetup setup = current.setup;
        RaceSkills.Start start = RaceSkills.Start.of(soul, setup, current.level, current.session.isFavourite(slot.lane));
        RaceStats stats = RaceStats.of(soul, start.style(), setup, 1, false);
        RaceGround ground = setup.ground();
        PacketDistributor.sendToPlayer(player, new RaceDetailPayload(current.race.id(), slot.lane + 1, current.view.form(soul, false), stats.style(),
                stats.mood(), ground.accel(), ground.drain(), List.copyOf(setup.corrected()), RaceSkills.passives(start),
                stats.bonusRatio(), stats.accelOn(ground), stats.stamina(), stats.emptyFloor()));
    }

    /** Enters a player as a runner, or brings an entered one back to the course. @return why not, or null */
    @Nullable
    public static Component enter(ServerPlayer player) {
        return current == null ? none() : current.enterThis(player);
    }

    @Nullable
    private Component enterThis(ServerPlayer player) {
        Slot slot = slot(player.getUUID());
        if (slot == null) {
            if (stage == Stage.OPEN && inCup(player) && cup.snapshot().isPresent() && player.level() == level)
                RaceWorld.leave(player);
            ItemStack soul = cup == null ? UmapyoiAPI.getUmaSoul(player) : Cup.ownSoul(player);
            Component problem = entryProblem(player, soul);
            if (problem != null)
                return problem;
            if (cup != null)
                soul = cup.snapshot().map(ItemStack::copy).orElse(soul);
            slot = freeSlot(soul);
            if (slot == null)
                return Component.translatable("umapyoi.meeting.problem.full");
            bets.giveBack(slot.lane);
            slot.player = player.getUUID();
            slot.playerName = player.getScoreboardName();
            soul.set(DataComponentsTypeRegistry.RACE_MEETING, meetingId);
            slot.soul = soul.copy();
            session.remove(slot.opponent);
            Component entered = Component.translatable("umapyoi.meeting.entered", player.getDisplayName(), UmaSoulUtils.getTranslatedUmaName(slot.soul), slot.lane + 1);
            for (ServerPlayer other : level.players())
                if (other != player)
                    card(other, RaceCardPayload.MEETING, entered);
            if (cup == null)
                card(player, RaceCardPayload.MEETING, Component.translatable("umapyoi.notice.entered_self", slot.lane + 1, clock(closeTicks())));
            bets.field(entries());
            sync();
        } else if (stage != Stage.OPEN) {
            return Component.translatable("umapyoi.meeting.problem.closed");
        }
        sendRunner(player);
        return null;
    }

    /** The stall of the same Umamusume, or else any computer runner's. */
    @Nullable
    private Slot freeSlot(ItemStack soul) {
        var registry = UmapyoiAPI.getUmaDataRegistry(level);
        ResourceLocation identifier = RaceOpponent.identifier(registry, soul);
        // A computer runner's stall first; a spare one only when they are all taken.
        List<Slot> computers = slots.stream().filter(slot -> slot.player == null && !slot.spare && !slot.copy).toList();
        List<Slot> free = computers.isEmpty() ? slots.stream().filter(slot -> slot.player == null).limit(1).toList() : computers;
        if (free.isEmpty())
            return null;
        // Otherwise one without a Major Match's rare skills, so those stay in the field.
        List<ResourceLocation> rare = race.difficulty().major().map(RaceDifficulty.Major::rareSkills).orElse(List.of());
        List<Slot> plain = free.stream().filter(slot -> UmaSoulUtils.getSkills(slot.opponent.soul()).stream().noneMatch(rare::contains)).toList();
        List<Slot> pick = plain.isEmpty() ? free : plain;
        return free.stream().filter(slot -> RaceOpponent.identifier(registry, slot.opponent.soul()).equals(identifier)).findFirst()
                .orElseGet(() -> pick.get(level.getRandom().nextInt(pick.size())));
    }

    /** Takes an entry back while entries are open. @return why not, or null */
    @Nullable
    public static Component withdraw(ServerPlayer player) {
        if (current == null)
            return none();
        Slot slot = current.slot(player.getUUID());
        if (slot == null)
            return Component.translatable("umapyoi.meeting.problem.not_entered");
        if (current.stage != Stage.OPEN)
            return Component.translatable("umapyoi.meeting.problem.closed");
        current.free(slot);
        current.bets.field(current.entries());
        if (RaceWorld.isRaceWorld(player.level()))
            current.sendToStand(player);
        current.card(player, RaceCardPayload.MEETING, Component.translatable("umapyoi.meeting.withdrawn"));
        current.sync();
        return null;
    }

    /** Gives a stall back to its computer runner. */
    private void free(Slot slot) {
        bets.giveBack(slot.lane);
        slot.player = null;
        slot.playerName = "";
        slot.soul = slot.opponent.soul();
        if (!slot.spare)
            session.add(slot.opponent);
    }

    /** This runner doesn't start after all. */
    private void scratch(Slot slot) {
        if (slot.scratched)
            return;
        slot.scratched = true;
        bets.scratch(slot.lane);
        if (!bets.closed())
            bets.field(entries());
    }

    /** Who runs, for the odds. */
    private List<RaceOdds.Entry> entries() {
        refreshSouls();
        RaceAccounts accounts = RaceAccounts.get(server);
        List<RaceOdds.Entry> entries = new ArrayList<>();
        for (Slot slot : slots) {
            if (!slot.runs())
                continue;
            slot.oddsFingerprint = fingerprint(slot.soul);
            entries.add(new RaceOdds.Entry(slot.lane, slot.soul.copy(), slot.player == null ? slot.opponent.trim() : 1,
                    slot.player != null || slot.copy, slot.player == null, slot.player == null ? 0 : accounts.edge(slot.player)));
        }
        return entries;
    }

    private OddsFingerprint fingerprint(ItemStack soul) {
        return new OddsFingerprint(UmaSoulUtils.getName(soul), UmaSoulUtils.getMotivation(soul), UmaSoulUtils.getProperty(soul),
                List.copyOf(UmaSoulUtils.getSkills(soul)), soul.getOrDefault(DataComponentsTypeRegistry.UMADATA_APTITUDE, UmaDataAptitude.DEFAULT),
                List.of(RaceStyle.aptitudes(soul, level)));
    }

    private boolean enteredSoul(ItemStack soul) {
        return UmaSoulUtils.hasSoulData(soul) && Integer.valueOf(meetingId).equals(soul.get(DataComponentsTypeRegistry.RACE_MEETING))
                && (cup == null || cup.snapshot().isEmpty() || RaceStash.borrowed(soul));
    }

    /** What the players who run look like now. */
    void refreshSouls() {
        for (Slot slot : slots) {
            ServerPlayer player = slot.player == null ? null : server.getPlayerList().getPlayer(slot.player);
            ItemStack soul = player == null ? ItemStack.EMPTY : UmapyoiAPI.getUmaSoul(player);
            if (enteredSoul(soul))
                slot.soul = soul.copy();
        }
    }

    /** Ticks until no more bets are taken. */
    private int betTicks() {
        return stage.ordinal() >= Stage.RUNNING.ordinal() ? 0 : Math.max(0, left - UmapyoiConfig.RACE_BET_CLOSE_SECONDS.get() * 20);
    }

    /** A bet. @return why not, or null */
    @Nullable
    static Component bet(ServerPlayer player, int gate, boolean place, long amount) {
        if (current == null || current.bets == null)
            return none();
        if (!RaceWorld.isRaceWorld(player.level()) || !current.visitors.contains(player.getUUID()))
            return Component.translatable("umapyoi.ticket.problem.not_there");
        Component problem = current.bets.bet(player, gate - 1, place, amount);
        if (problem == null) {
            player.displayClientMessage(Component.translatable("umapyoi.ticket.bought", amount, gate).withStyle(ChatFormatting.GREEN), true);
            current.bets.tell(player, current.betTicks());
        }
        return problem;
    }

    /**
     * Lets an operator in the race world look round freely, flying as a spectator wherever they like, even over the
     * course during a race; or, asked again, puts them back in adventure mode under the usual rules.
     *
     * @return whether they're free now
     */
    public static boolean bypass(ServerPlayer player) {
        UUID id = player.getUUID();
        boolean free = !bypassing(player);
        if (free)
            BYPASS.add(id);
        else
            BYPASS.remove(id);
        player.setGameMode(free ? GameType.SPECTATOR : GameType.ADVENTURE);
        return free;
    }

    /**
     * Whether an operator is looking round freely ({@link #bypass}): asked to, still an operator, and still a spectator
     * (coming through the meeting again puts them back in adventure mode, and then the usual rules hold).
     */
    private static boolean bypassing(ServerPlayer player) {
        return BYPASS.contains(player.getUUID()) && player.isSpectator() && player.hasPermissions(2);
    }

    /** Lets a player in to watch. @return why not, or null */
    @Nullable
    public static Component watch(ServerPlayer player) {
        if (current == null)
            return none();
        if (current.stage == Stage.PREPARING || current.stage == Stage.LEAVING)
            return Component.translatable("umapyoi.meeting.problem.not_open");
        if (RaceWorld.isRaceWorld(player.level()) && current.session != null && current.session.running(player))
            return Component.translatable("umapyoi.meeting.problem.running");
        current.sendToStand(player);
        return null;
    }

    /** Sends a player home. @return why not, or null */
    @Nullable
    public static Component leave(ServerPlayer player) {
        if (bound(player))
            return Component.translatable("umapyoi.meeting.exit.racing");
        return RaceWorld.leave(player) ? null : Component.translatable("umapyoi.command.race.not_there");
    }

    static void leftStall(ServerPlayer player, double seconds) {
        if (current != null && current.session != null)
            current.session.leftStall(player, seconds);
    }

    /** Whether a player is in a race and has to stay until the result is out. */
    static boolean bound(ServerPlayer player) {
        return current != null && current.bound.contains(player.getUUID());
    }

    /** Whether leaving now would be giving up a race. */
    static boolean committed(ServerPlayer player) {
        if (current == null)
            return false;
        Slot slot = current.slot(player.getUUID());
        return slot != null && !slot.scratched && (current.stage == Stage.CLOSED
                || current.stage == Stage.RUNNING && current.session.running(player));
    }

    /** Someone who would have died: back to the stand, out of the race. @return false if they aren't here for one */
    static boolean rescue(ServerPlayer player) {
        if (current == null || !current.visitors.contains(player.getUUID()))
            return false;
        if (current.session.giveUp(player))
            current.bound.remove(player.getUUID());
        current.sendToStand(player);
        return true;
    }

    /** A runner goes to the paddock until the call to the stalls, then to the track. */
    private void sendRunner(ServerPlayer player) {
        if (called)
            sendToTrack(player);
        else
            sendToPaddock(player);
    }

    private void sendToPaddock(ServerPlayer player) {
        RacecourseData data = RacecourseData.get(level);
        RaceGrounds grounds = RaceGrounds.of(data);
        if (grounds == null)
            return;
        RaceGrounds.Arrival at = grounds.runnerWaiting(level.getRandom());
        arrive(player, at.at(), data.origin(), at.height());
    }

    /** At the call, the runners in the paddock (or anywhere) go out onto the track, to walk to the stalls. */
    private void toTheTrack() {
        for (Slot slot : slots) {
            if (slot.player == null || slot.scratched)
                continue;
            ServerPlayer player = server.getPlayerList().getPlayer(slot.player);
            if (player != null && player.level() == level)
                sendToTrack(player);
        }
    }

    /** The computer runners in the paddock, until the call to the stalls ({@link RaceParade}). */
    private void parade() {
        paddock.tick(slots.stream().filter(slot -> slot.runs() && slot.player == null)
                .map(slot -> new RaceParade.Runner(slot.lane, slot.soul)).toList(), age);
    }

    private void sendToTrack(ServerPlayer player) {
        RacecourseData data = RacecourseData.get(level);
        TrackGeometry track = session != null ? session.track() : RaceWorld.raceTrack(data, setup);
        double before = Math.min(ARRIVE_BEFORE_LINE, track.behindStart() - 1); // a chute may end only a little behind its start
        TrackGeometry.Point at = track.pointAt(track.lap() - before, track.middle() + level.getRandom().nextDouble() * 6 - 3);
        arrive(player, at, data.origin(), 1);
    }

    /** Spectators come in at the stand ({@link RaceGrounds#spectatorArrival}). */
    private void sendToStand(ServerPlayer player) {
        RacecourseData data = RacecourseData.get(level);
        RaceGrounds grounds = RaceGrounds.of(data);
        if (grounds == null)
            return;
        RaceGrounds.Arrival at = grounds.spectatorArrival(level.getRandom());
        arrive(player, at.at(), data.origin(), at.height());
    }

    private void arrive(ServerPlayer player, TrackGeometry.Point at, BlockPos origin, int height) {
        visitors.add(player.getUUID());
        double y = height == 1 ? CourseSliceBlock.feet(level, origin, at.x(), at.z()) : origin.getY() + height;
        RaceWorld.visit(player, level, new Vec3(origin.getX() + at.x(), y, origin.getZ() + at.z()), at.yaw());
        if (RaceWorld.isRaceWorld(player.level()) && !bound(player))
            RaceKit.give(player);
        bets.tell(player, betTicks());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player)
            PacketDistributor.sendToPlayer(player, current == null ? RaceMeetingPayload.NONE : current.view.payload());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player))
            return;
        BYPASS.remove(player.getUUID());
        RaceDebug.forget(player);
        if (inCup(player) && current.stage == Stage.PREPARING)
            current.end(null);
        else if (current != null)
            current.gone(player);
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (current != null && event.getFrom() == RaceWorld.RACECOURSE && event.getEntity() instanceof ServerPlayer player)
            current.gone(player);
    }

    /** Someone isn't in the race world any more. */
    private void gone(ServerPlayer player) {
        view.hideBar(player);
        bound.remove(player.getUUID());
        Slot slot = slot(player.getUUID());
        if (slot == null || slot.scratched)
            return;
        if (stage == Stage.OPEN) {
            card(player, RaceCardPayload.MEETING, Component.translatable("umapyoi.meeting.keeps_entry", clock(closeTicks())));
        } else if (stage == Stage.CLOSED || stage == Stage.RUNNING) {
            if (!session.giveUp(player)) {
                if (session.finished(player))
                    return;
                scratch(slot);
            }
            tell(RaceCardPayload.BAD, Component.translatable("umapyoi.meeting.gave_up", player.getDisplayName()));
            sync();
        }
    }

    @Nullable
    private Slot slot(UUID player) {
        for (Slot slot : slots)
            if (player.equals(slot.player))
                return slot;
        return null;
    }

    // ---- as time goes by

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (current != null)
            current.tick();
    }

    private int closeTicks() {
        return Math.max(0, left - UmapyoiConfig.RACE_MEETING_CLOSE_SECONDS.get() * 20);
    }

    private int callAt() {
        return (UmapyoiConfig.RACE_MEETING_GATE_SECONDS.get() + WALK_IN_SECONDS) * 20;
    }

    private void tick() {
        age++;
        switch (stage) {
            case PREPARING -> {
                return;
            }
            case OPEN -> {
                session.tick();
                left--;
                takeBets();
                parade();
                if (closeTicks() <= 0)
                    close();
            }
            case CLOSED -> {
                left--;
                takeBets();
                int gate = UmapyoiConfig.RACE_MEETING_GATE_SECONDS.get();
                // The runners' screens go dark a moment before they're moved, and light again at the gates.
                if (!faded && left <= callAt() + CALL_FADE_TICKS) {
                    faded = true;
                    fadedAt = age;
                    RaceCardPayload call = new RaceCardPayload(RaceCardPayload.CALL, race.ranking().ordinal(), name().plainCopy(), course());
                    for (Slot slot : slots) {
                        ServerPlayer player = slot.player == null || slot.scratched ? null : server.getPlayerList().getPlayer(slot.player);
                        if (player != null && player.level() == level)
                            PacketDistributor.sendToPlayer(player, call);
                    }
                }
                if (!called && left <= callAt() && faded && age >= fadedAt + CALL_FADE_TICKS) {
                    called = true;
                    view.horn(5);
                    paddock.end();
                    toTheTrack();
                    for (ServerPlayer player : level.players())
                        RaceKit.takeHurry(player);
                    session.gather(true);
                    // Runners see the call's fade; the rest a card.
                    for (ServerPlayer player : level.players())
                        if (!bound.contains(player.getUUID()))
                            card(player, RaceCardPayload.MEETING, Component.translatable("umapyoi.meeting.loading"));
                }
                if (!called)
                    parade();
                if (!loaded && called && left <= gate * 20 && !load())
                    return;
                session.tick(); // opens the gates and moves on to RUNNING
            }
            case RUNNING -> {
                bets.close();
                bets.tick(0);
                boolean over = session.tick();
                view.commentate();
                if (age % LIVE_EVERY == 0)
                    view.showLive();
                if (over)
                    finish();
                else if (level.players().isEmpty() && finishers.isEmpty() && !bets.any()) {
                    end(Component.translatable("umapyoi.meeting.nobody", name()));
                    return;
                }
            }
            case RESULTS -> {
                bets.tick(0);
                session.coast();
                view.commentate();
                if (--left <= 0)
                    announceResult();
            }
            case LEAVING -> {
                bets.tick(0);
                int before = left;
                if (cup != null && level.players().isEmpty()) {
                    end(null);
                    return;
                }
                if (left > EMPTY_LEAVE_TICKS && level.players().isEmpty()) {
                    left = EMPTY_LEAVE_TICKS;
                    sync();
                }
                if (--left <= 0) {
                    end(null);
                    return;
                }
                int total = UmapyoiConfig.RACE_MEETING_LEAVE_SECONDS.get() * 20;
                if (total - left < FIREWORK_TICKS) {
                    session.coast();
                    view.commentate();
                    if (age % FIREWORK_EVERY == 0)
                        view.firework();
                } else if (total - before < FIREWORK_TICKS) {
                    // An empty course can skip straight past the last firework.
                    session.cleanUp();
                }
            }
        }
        if (stage == Stage.CLOSED)
            view.talk(callAt(), called, loaded);
        if (age % 10 == 0) {
            keepInPlace();
            view.updateBar();
        }
    }

    private void takeBets() {
        if (betTicks() <= 0)
            bets.close();
        bets.tick(betTicks());
        if (age % 20 != 0)
            return;
        List<Integer> now = bets.favourites();
        if (!now.isEmpty() && !now.equals(favourites)) {
            favourites = now;
            sync();
        }
    }

    /** Entries close: runners must be there wearing the soul they entered with. */
    private void close() {
        stage = Stage.CLOSED;
        boolean withdrawn = false;
        for (Slot slot : slots) {
            if (slot.player == null)
                continue;
            ServerPlayer player = server.getPlayerList().getPlayer(slot.player);
            boolean there = player != null && player.level() == level;
            ItemStack soul = there ? UmapyoiAPI.getUmaSoul(player) : ItemStack.EMPTY;
            if (there && !enteredSoul(soul)) {
                tell(RaceCardPayload.BAD, Component.translatable("umapyoi.meeting.wrong_soul", slot.playerName));
                card(player, RaceCardPayload.BAD, Component.translatable("umapyoi.meeting.wrong_soul_self"));
            } else if (there && problem(soul) == null) {
                slot.soul = soul.copy();
                continue;
            } else {
                tell(RaceCardPayload.BAD, Component.translatable("umapyoi.meeting.missed", slot.playerName));
                if (player != null && !there)
                    card(player, RaceCardPayload.BAD, Component.translatable("umapyoi.meeting.missed_self"));
            }
            free(slot);
            withdrawn = true;
            if (there)
                sendToStand(player);
        }
        if (withdrawn || slots.stream().filter(Slot::runs).anyMatch(slot -> !fingerprint(slot.soul).equals(slot.oddsFingerprint)))
            bets.field(entries());
        tell(RaceCardPayload.MEETING, Component.translatable("umapyoi.meeting.entries_closed", clock(left)));
        for (ServerPlayer player : level.players())
            RaceKit.renewHurry(player);
        sync();
        if ((custom == null || !custom.trial()) && UmapyoiConfig.RACE_EXPERIMENTAL_ATMOSPHERE.get())
            view.startTalk();
    }

    /** Into the stalls. @return false if there's nobody and it's off (the ticket goes back) */
    private boolean load() {
        loaded = true;
        if (level.players().isEmpty()) {
            refund();
            end(Component.translatable("umapyoi.meeting.nobody", name()));
            return false;
        }
        for (Slot slot : slots) {
            if (slot.player == null || slot.scratched)
                continue;
            ServerPlayer player = server.getPlayerList().getPlayer(slot.player);
            if (player == null || player.level() != level) {
                scratch(slot);
                continue;
            }
            if (cup != null) {
                ItemStack soul = UmapyoiAPI.getUmaSoul(player);
                if (!enteredSoul(soul) || problem(soul) != null) {
                    player.sendSystemMessage(Component.translatable("umapyoi.meeting.wrong_soul_self"));
                    end(null);
                    return false;
                }
            }
            session.add(player, slot.lane);
            bound.add(slot.player);
            RaceKit.take(player);
        }
        session.begin(left);
        sync();
        return true;
    }

    /** Everyone is in, or too late. */
    private void finish() {
        stage = Stage.RESULTS;
        left = UmapyoiConfig.RACE_MEETING_RESULT_SECONDS.get() * 20;
        sync();
    }

    private void announceResult() {
        stage = Stage.LEAVING;
        left = UmapyoiConfig.RACE_MEETING_LEAVE_SECONDS.get() * 20;
        List<RaceSession.Place> places = session.places();
        result = places;
        if (cup == null)
            broadcastResult(places);
        else if (bound.contains(applicant)) {
            ServerPlayer player = server.getPlayerList().getPlayer(applicant);
            Finisher finisher = finishers.get(applicant);
            if (player != null && player.level() == level && !player.hasDisconnected())
                Cup.result(player, finisher == null ? 0 : finisher.place());
        }
        for (ServerPlayer player : level.players()) {
            TimeTrial.wonUntired(player, session);
            if (!places.isEmpty() && places.getFirst().time() >= 0 && !bound.contains(player.getUUID()) && custom == null)
                UmapyoiActionTrigger.fire(player, UmapyoiActionTrigger.WATCH_RACE);
            player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        session.release();
        award();
        bets.settle(places);
        learn(places);
        bound.clear();
        for (ServerPlayer player : level.players()) {
            bets.tell(player, 0);
            if (visitors.contains(player.getUUID()))
                RaceKit.give(player);
        }
        sync();
    }

    private void broadcastResult(List<RaceSession.Place> places) {
        MutableComponent top = Component.empty();
        for (int i = 0; i < Math.min(3, places.size()) && places.get(i).time() >= 0; i++)
            top.append(i == 0 ? "" : "  ").append(Component.translatable("umapyoi.meeting.place", i + 1)).append(" ").append(places.get(i).name());
        // A grey line to look back on; those away from the course also get a card with the winner.
        server.getPlayerList().broadcastSystemMessage(Component.translatable("umapyoi.meeting.result", name(), top).withStyle(ChatFormatting.GRAY), false);
        if (!places.isEmpty() && places.getFirst().time() >= 0)
            for (ServerPlayer player : server.getPlayerList().getPlayers())
                if (player.level() != level)
                    card(player, RaceCardPayload.MEETING, Component.translatable("umapyoi.meeting.winner", places.getFirst().name()));
    }

    // ---- what it's worth

    /** The crowd has seen how the players run. */
    private void learn(List<RaceSession.Place> places) {
        if (custom != null)
            return;
        for (RaceSession.Place place : places) {
            double expected = bets.expected(place.lane());
            if (place.player() != null && place.time() >= 0 && expected > 0)
                RaceAccounts.get(server).ran(place.player().getUUID(), (place.time() - expected) / (setup.distanceMeters() / 1000));
        }
    }

    /** On the soul: the race was run, and perhaps won. */
    private void record(ServerPlayer player, boolean won) {
        ItemStack soul = UmapyoiAPI.getUmaSoul(player);
        // A custom race leaves nothing behind.
        if (custom != null || !UmaSoulUtils.hasSoulData(soul))
            return;
        race.followUp(soul, level, won);
        // A Major Match counts as passed only for the one who held it: nobody is carried through by another.
        if (won && (!race.difficulty().isMajor() || player.getUUID().equals(applicant)))
            Race.pass(soul, race.id());
        if (won)
            achievements(player);
        if (won && player.getUUID().equals(applicant) && zodiac() && level.getRandom().nextDouble() < UmapyoiConfig.RACE_ZODIAC_BOOK_CHANCE.get()) {
            ResourceLocation skill = RaceLoot.zodiacSkill(level.getRandom());
            RaceMail.send(server, player.getUUID(), List.of(UmaSkillUtils.getSkillBook(UmaSkillRegistry.REGISTRY.get(skill))),
                    Component.translatable("umapyoi.meeting.skill_book", name(), Component.translatable(Util.makeDescriptionId("uma_skill", skill))));
        }
    }

    boolean zodiac() {
        return level.registryAccess().registryOrThrow(Race.REGISTRY_KEY).getHolder(race.id()).map(holder -> holder.is(Race.ZODIAC_CUPS)).orElse(false);
    }

    /** Achievements for winning this race by running in it; URA Finals and the zodiac cups only one's own. */
    private void achievements(ServerPlayer player) {
        UmapyoiActionTrigger.fire(player, UmapyoiActionTrigger.WIN_PREFIX + race.ranking().name().toLowerCase(java.util.Locale.ROOT));
        if (!player.getUUID().equals(applicant))
            return;
        if (race.id().equals(RaceRegistry.URA_FINALS.location()))
            UmapyoiActionTrigger.fire(player, UmapyoiActionTrigger.WIN_URA);
        if (zodiac())
            UmapyoiActionTrigger.fire(player, UmapyoiActionTrigger.WIN_ZODIAC);
    }

    /** Prizes for everyone who came in. */
    private void award() {
        if (awarded)
            return;
        awarded = true;
        if (custom != null)
            return;
        List<? extends Double> shares = UmapyoiConfig.RACE_MEETING_REWARDS.get();
        if (shares.isEmpty())
            return;
        for (Finisher finisher : finishers.values()) {
            double share = shares.get(Math.min(finisher.place(), shares.size()) - 1);
            List<ItemStack> prizes = RaceLoot.prizes(level, race, finisher.soul(), share);
            if (!prizes.isEmpty())
                RaceMail.send(server, finisher.player(), prizes, Component.translatable("umapyoi.meeting.prize", name(), finisher.place()));
        }
    }

    private void refund() {
        if (!ticket.isEmpty())
            RaceMail.send(server, applicant, List.of(ticket.copy()), Component.translatable("umapyoi.meeting.refund", name()));
    }

    // ---- the end

    /** Skips to the next stage (for testing). */
    public static boolean skip() {
        if (current == null)
            return false;
        switch (current.stage) {
            case OPEN -> current.left = Math.min(current.left, UmapyoiConfig.RACE_MEETING_CLOSE_SECONDS.get() * 20);
            case CLOSED -> {
                if (!current.loaded)
                    current.left = Math.min(current.left, UmapyoiConfig.RACE_MEETING_GATE_SECONDS.get() * 20);
            }
            case RESULTS, LEAVING -> current.left = 1;
            default -> {
                return false;
            }
        }
        current.bets.touch();
        current.sync();
        return true;
    }

    /** How long after skipping ahead the runners go into the stalls. */
    private static final int HURRY_SECONDS = 10;

    /**
     * Whether this player may skip a meeting ahead: an operator, or anyone playing in a world of their own
     * (single player, not opened to LAN). In multiplayer nobody else may, so nobody has to agree.
     */
    static boolean mayHurry(ServerPlayer player) {
        return inCup(player) || player.hasPermissions(2) || player.server.isSingleplayerOwner(player.getGameProfile()) && !player.server.isPublished();
    }

    /** There's a meeting that can still be skipped ahead (before the runners are called to the stalls). */
    static boolean hurryable() {
        return current != null && current.stage.ordinal() <= Stage.CLOSED.ordinal() && !current.called;
    }

    /** The next skip stops where entries close, for the talk before the race; the one after it goes on to the stalls. */
    static boolean hurriesToTalk() {
        return current != null && current.stage == Stage.OPEN && current.closeTicks() > 0 && UmapyoiConfig.RACE_EXPERIMENTAL_ATMOSPHERE.get();
    }

    static int hurrySeconds() {
        return HURRY_SECONDS;
    }

    /** On to the talk before the race ({@link #hurriesToTalk}), or to a little before the stalls: entries and betting close now. @return why not, or null */
    @Nullable
    public static Component hurry(ServerPlayer player) {
        if (current == null)
            return none();
        if (!mayHurry(player))
            return Component.translatable("umapyoi.meeting.problem.hurry_op");
        return current.hurryOn(player);
    }

    @Nullable
    private Component hurryOn(ServerPlayer player) {
        if (stage == Stage.PREPARING)
            return Component.translatable("umapyoi.meeting.problem.hurry_preparing");
        if (called || stage.ordinal() > Stage.CLOSED.ordinal())
            return Component.translatable("umapyoi.meeting.problem.hurry_late");
        if (hurriesToTalk()) {
            left = UmapyoiConfig.RACE_MEETING_CLOSE_SECONDS.get() * 20;
            sync();
            return null;
        }
        // Open: entries close on the next tick (if they close at least this long before the start, as by default).
        // Then the runners are called at once and go into the stalls after this.
        left = Math.min(left, (UmapyoiConfig.RACE_MEETING_GATE_SECONDS.get() + HURRY_SECONDS) * 20);
        if (bets != null)
            bets.close();
        tell(RaceCardPayload.MEETING, Component.translatable("umapyoi.meeting.hurried", player.getDisplayName(), HURRY_SECONDS));
        for (ServerPlayer someone : level.players())
            RaceKit.takeHurry(someone);
        sync();
        return null;
    }

    /** Calls it off ({@link #callOff}). */
    public static boolean stop() {
        if (current == null)
            return false;
        RaceMeeting meeting = current;
        meeting.callOff();
        meeting.end(Component.translatable("umapyoi.meeting.stopped", meeting.name()));
        return true;
    }

    /** The ticket goes back unless the race has started; then whoever is in by now gets a prize. */
    private void callOff() {
        if (stage.ordinal() < Stage.RUNNING.ordinal())
            refund();
        else
            award();
    }

    /** Takes it all down; nobody is sent anywhere. */
    private void tearDown() {
        current = null;
        paddock.end();
        if (bets != null)
            bets.cancel();
        if (session != null)
            session.cleanUp();
        view.hideBar();
    }

    private void end(@Nullable Component announcement) {
        tearDown();
        RaceWorldEvents.restoreLater();
        for (ServerPlayer player : List.copyOf(level.players()))
            if (visitors.contains(player.getUUID())) {
                BYPASS.remove(player.getUUID());
                RaceWorld.leave(player);
            }
        if (announcement != null && cup == null)
            server.getPlayerList().broadcastSystemMessage(announcement, false);
        PacketDistributor.sendToAllPlayers(RaceMeetingPayload.NONE);
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        BYPASS.clear();
        RaceDebug.clear();
        if (current == null)
            return;
        RaceMeeting meeting = current;
        meeting.callOff();
        meeting.tearDown();
    }

    // ---- showing it

    /** Those who came to watch stay off the course while it's in use, and nobody strays from the grounds: there's only open country out there. */
    private void keepInPlace() {
        RacecourseData data = RacecourseData.get(level);
        RaceGrounds grounds = RaceGrounds.of(data);
        if (grounds == null)
            return;
        for (ServerPlayer player : List.copyOf(level.players())) {
            if (!visitors.contains(player.getUUID()))
                continue;
            if (session.running(player) || bypassing(player))
                continue;
            Slot slot = slot(player.getUUID());
            boolean runner = slot != null && !slot.scratched;
            double x = player.getX() - data.origin().getX();
            double z = player.getZ() - data.origin().getZ();
            if (!grounds.onGrounds(x, z)) {
                player.displayClientMessage(Component.translatable("umapyoi.meeting.off_the_grounds").withStyle(ChatFormatting.RED), true);
                if (runner && stage.ordinal() < Stage.RUNNING.ordinal())
                    sendRunner(player);
                else
                    sendToStand(player);
            } else if (!runner && grounds.inPaddock(x, z)) {
                player.displayClientMessage(Component.translatable("umapyoi.meeting.off_the_paddock").withStyle(ChatFormatting.RED), true);
                sendToStand(player);
            } else if (!runner && stage.ordinal() <= Stage.RUNNING.ordinal() && grounds.onCourse(x, z)) {
                player.displayClientMessage(Component.translatable("umapyoi.meeting.off_the_track").withStyle(ChatFormatting.RED), true);
                sendToStand(player);
            }
        }
    }

    /** A card to everyone in the race world. */
    private void tell(int kind, Component message) {
        for (ServerPlayer player : level.players())
            card(player, kind, message);
    }

    /** The ground and the length, as on the cards. */
    private Component course() {
        return Component.translatable("umapyoi.race.surface." + setup.surface().name().toLowerCase(java.util.Locale.ROOT))
                .append(String.format(" %.0fm", setup.distanceMeters()));
    }

    /** A card with this race's name over the message. */
    private void card(ServerPlayer player, int kind, Component message) {
        PacketDistributor.sendToPlayer(player, new RaceCardPayload(kind, race.ranking().ordinal(), name().plainCopy(), message));
    }

    Component name() {
        return Component.translatable(Util.makeDescriptionId("race", race.id()) + ".name").withStyle(race.ranking().color);
    }

    private Component description() {
        MutableComponent tier = Component.translatable("race.umapyoi.tier." + race.ranking().name().toLowerCase(java.util.Locale.ROOT));
        if (custom != null)
            tier.append(" ").append(CustomRace.typeName(custom.trial()));
        return Component.translatable("umapyoi.meeting.description", tier,
                Component.translatable("umapyoi.race.surface." + setup.surface().name().toLowerCase(java.util.Locale.ROOT)),
                String.format("%.0f", setup.distanceMeters()));
    }

    static String clock(int ticks) {
        int seconds = (Math.max(0, ticks) + 19) / 20;
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    private void sync() {
        PacketDistributor.sendToAllPlayers(view.payload());
    }
}
