package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.mojang.logging.LogUtils;

import net.minecraft.util.Mth;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.tracen.umapyoi.registry.SoundRegistry;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.advancements.trigger.UmapyoiActionTrigger;
import net.tracen.umapyoi.api.UmapyoiAPI;
import net.tracen.umapyoi.block.BlockRegistry;
import net.tracen.umapyoi.block.CourseSliceBlock;
import net.tracen.umapyoi.block.Gate;
import net.tracen.umapyoi.block.GateDoor;
import net.tracen.umapyoi.events.SkillEvent;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.skills.SkillType;
import net.tracen.umapyoi.registry.skills.UmaSkill;
import net.tracen.umapyoi.race.track.TrackBuilder;
import net.tracen.umapyoi.race.track.TrackGeometry;
import net.tracen.umapyoi.utils.ThreeBlockPart;
import net.tracen.umapyoi.utils.UmaSkillUtils;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/**
 * One race being run on the race world's course, with any number of players and computer runners
 * ({@link RaceOpponent}). The fixed start is the finish line in front of the stand, so a race as long as
 * the lap starts and ends there. Everyone waits in a starting stall, is told to keep still, the gates
 * open a few seconds later when nobody knows, and they are taken off the course a few seconds after that. There is at most one at a time.
 * <p>
 * Distance is counted, not inferred from where a runner stands: every tick adds how far they moved along
 * the course, and a jump of more than {@link RaceRunner#MAX_STEP} blocks (a teleport, a cut through the
 * infield) counts for nothing. Running backwards takes distance off. So skipping part of the course never
 * helps, which is what checkpoints would be for.
 * <p>
 * Stamina: sprinting costs one point per block, each jump costs a few more, walking (cruising)
 * costs nothing, and standing still for a moment slowly brings some back. Below the low line the
 * Umamusume speed bonus drops ({@link RaceStats#bonusLeft}), the plain player's speed doesn't. With
 * none left the runner is exhausted until some of it is back: cruising slows further, sprinting is
 * hardly faster than cruising, and there is no jumping and no action point recovery. So the last
 * point of stamina is worth keeping. The action points are filled up before the start.
 * The client gets the result every tick and moves at that speed ({@link RaceSpeed}).
 */
@EventBusSubscriber(modid = Umapyoi.MODID)
final class RaceSession {
    static final int STALLS = 18;
    /** Standing in a stall, the middle of which is half a block behind the line. */
    static final double START = -0.5;
    /** How fast a plain player sprints, in blocks per second: what computer runners are built on. */
    static final double PLAIN_SPRINT = 0.1 * 1.3 * RaceSpeed.BLOCKS_PER_SECOND;
    /** The finish line's sparks: how often, how far apart across the course, how many layers and how far apart up. */
    private static final int FINISH_EVERY = 8, FINISH_LAYERS = 6;
    private static final double FINISH_SPACING = 1.5, FINISH_LAYER_HEIGHT = 1.5;
    /** The race goes on this long after the last one is in, so they're seen crossing the line. */
    private static final int LINGER_TICKS = 40;
    /** How quickly a player's speed across the course is taken up (per tick), and from what slowing for it shows on the HUD. */
    private static final double SIDEWAYS_SMOOTHING = 0.3, SWERVE_SHOWN = 0.02;
    /** Gives up after this long. */
    private static final int TIME_LIMIT_TICKS = 20 * 60 * 10;
    /** Keeps the whole course loaded while the session ticks; for a meeting that is from entries opening. */
    private static final TicketType<ChunkPos> COURSE_TICKET = TicketType.create("umapyoi_race",
            Comparator.comparingLong(ChunkPos::toLong), 100);

    /** What whoever holds the race wants to hear about. */
    interface Listener {
        /** The gates open. */
        default void opened() {
        }

        /** A player crossed the line. */
        default void finished(ServerPlayer player, int place, double time) {
        }

        /** A player left, or ran out of time. */
        default void gaveUp(ServerPlayer player, boolean timedOut) {
        }
    }

    /**
     * Someone's place in the field.
     *
     * @param time   seconds; below zero if they didn't finish
     * @param player null for a computer runner
     */
    record Place(Component name, double time, double progress, int lane, @Nullable ServerPlayer player) {
    }

    @Nullable
    private static RaceSession current;

    private final ServerLevel level;
    private final TrackGeometry track;
    private final BlockPos origin;
    private final RaceSetup setup;
    private final double distance;
    private final double metersPerBlock;
    private final RaceLayout layout;
    private final int stragglerTicks;
    private final Listener listener;
    private final List<BlockPos> gateBlocks = new ArrayList<>();
    private final List<BlockPos> doors = new ArrayList<>();
    /**
     * On a venue (new track system) the stalls are entities, square to the start line however it runs, each at its
     * stall's very place; on the stadium they are blocks.
     */
    private final boolean stallEntities;
    private final List<StartingStall> stallBodies = new ArrayList<>();
    private final List<Racer> racers = new ArrayList<>();
    private final List<RaceOpponent> opponents = new ArrayList<>();
    private int ticks;
    /** Ticks until the call to stand still; below zero while nobody counts. */
    private int countdown = -1;
    /** Ticks from the call to stand still until the gates open; below zero until the call. */
    private int wait = -1;
    private int openTick = -1;
    /** The favourite's stall when betting closed, or -1 without a popularity order. */
    private int favourite = -1;
    /** Whom the computer runners pace on; picked when the gates open. */
    @Nullable
    private RacePacemaker pacemaker;
    /** Fights for position and duels, from when the gates open. */
    @Nullable
    private RaceContests contests;
    /** When the winner, and the last one, crossed the line. */
    private int firstTick = -1;
    private int allTick = -1;
    private boolean over;
    private boolean gathered;

    /** @param stragglerTicks how long the rest get once the winner is in; 0 = as long as they like */
    RaceSession(ServerLevel level, TrackGeometry track, BlockPos origin, RaceSetup setup, int stragglerTicks, Listener listener) {
        this.level = level;
        this.track = track;
        this.origin = origin;
        this.setup = setup;
        this.metersPerBlock = UmapyoiConfig.RACE_METERS_PER_BLOCK.get();
        this.distance = setup.distanceMeters() / metersPerBlock;
        this.layout = new RaceLayout(track, distance);
        this.stragglerTicks = stragglerTicks;
        this.listener = listener;
        this.stallEntities = CourseLibrary.name(track) != null;
        for (int lane = 0; lane < stalls(track); lane++) {
            double offset = stallOffset(track, lane);
            TrackGeometry.Point stall = track.pointAt(track.lap() - 0.5, offset);
            TrackGeometry.Point door = track.pointAt(0.5, offset);
            if (stallEntities)
                placeStallEntity(stall);
            else
                placeStall(cell(stall), cell(door), Direction.fromYRot(stall.yaw()));
        }
        current = this;
    }

    /** How many stalls there's room for. */
    static int stalls(TrackGeometry track) {
        return Math.min(STALLS, (int) track.width());
    }

    /** The middle of a stall (0 = innermost), as an offset from the course's reference line. */
    static double stallOffset(TrackGeometry track, int lane) {
        return track.inner() + 0.5 + lane;
    }

    @Nullable
    static RaceSession current() {
        return current;
    }

    /** Whether this player is running a race and out of stamina. */
    /** How fast action points come back for a player: her race's rate while she runs one, else her soul's. */
    static double apRegen(ServerPlayer player, net.minecraft.world.item.ItemStack soul) {
        Racer racer = current == null ? null : current.racer(player);
        return racer != null ? racer.stats.apRegen() : RaceStats.apRegen(soul);
    }

    static boolean exhausted(ServerPlayer player) {
        Racer racer = current == null ? null : current.racer(player);
        return racer != null && racer.runner.exhausted();
    }

    @SubscribeEvent
    public static void onJump(LivingEvent.LivingJumpEvent event) {
        if (current == null || !(event.getEntity() instanceof ServerPlayer player))
            return;
        Racer racer = current.racer(player);
        if (racer != null)
            racer.jump();
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        if (current != null)
            current.cleanUp();
    }

    // ---- the field

    RaceSetup setup() {
        return setup;
    }

    /** The course as this race sees it: progress 0 at its start. */
    TrackGeometry track() {
        return track;
    }

    double distance() {
        return distance;
    }

    RaceLayout layout() {
        return layout;
    }

    void setFavourite(int lane) {
        favourite = lane;
    }

    boolean isFavourite(int lane) {
        return lane == favourite;
    }

    boolean opened() {
        return openTick >= 0;
    }

    /** Ticks left until whoever is still running is too late; below zero if nobody is waiting for that. */
    int stragglerTicksLeft() {
        return firstTick < 0 || stragglerTicks <= 0 || allTick >= 0 ? -1 : Math.max(0, stragglerTicks - (ticks - firstTick));
    }

    void add(RaceOpponent opponent) {
        opponents.add(opponent);
        if (gathered)
            opponent.appear(level, track, origin, START);
    }

    /** The computer runners turn up: in their stalls, or walking up to them. */
    void gather(boolean walk) {
        if (gathered)
            return;
        gathered = true;
        for (RaceOpponent opponent : opponents)
            if (walk)
                opponent.comeUp(level, track, origin, START);
            else
                opponent.appear(level, track, origin, START);
    }

    void remove(RaceOpponent opponent) {
        opponents.remove(opponent);
        opponent.disappear();
    }

    /** Puts a player into a stall. */
    void add(ServerPlayer player, int lane) {
        racers.add(new Racer(player, lane));
    }

    /** A player in the race uses a skill, its race version ({@link RaceSkills}). */
    void useSkill(ServerPlayer player, ResourceLocation skill, int cost) {
        Racer racer = racer(player);
        if (racer != null)
            racer.useSkill(skill, cost);
    }

    /** Tells a player something for a moment, just above the action bar. */
    static void notice(ServerPlayer player, Component text) {
        PacketDistributor.sendToPlayer(player, new RaceNoticePayload(text));
    }

    /** Whether this player is in the race and hasn't finished or left it. */
    boolean running(ServerPlayer player) {
        return racer(player) != null;
    }

    boolean finished(ServerPlayer player) {
        return racers.stream().anyMatch(racer -> racer.player == player && racer.time >= 0);
    }

    /** Anyone among the players who finished. */
    boolean anyFinished() {
        return racers.stream().anyMatch(racer -> racer.time >= 0);
    }

    @Nullable
    private Racer racer(ServerPlayer player) {
        for (Racer racer : racers)
            if (racer.player == player && racer.running())
                return racer;
        return null;
    }

    /** Takes a player out of the race. @return false if they weren't running in it */
    boolean giveUp(ServerPlayer player) {
        Racer racer = racer(player);
        if (racer == null)
            return false;
        racer.out = true;
        racer.release();
        if (openTick < 0)
            racers.remove(racer);
        listener.gaveUp(player, over);
        return true;
    }

    /** A player's stamina left at the line, as a fraction; below zero if they haven't finished. */
    /** Ticks the winner's result card waits for the second to cross, to show the margin. */
    private static final int WINNER_WAITS = 40;

    private void sendFinishCards() {
        for (Racer racer : racers) {
            if (racer.cardDue < 0)
                continue;
            List<Place> places = places();
            boolean secondIn = places.size() > 1 && places.get(1).time() >= 0;
            if (ticks < racer.cardDue && !(racer.place == 1 && secondIn))
                continue;
            racer.cardDue = -1;
            double margin = -1;
            for (int i = 0; i < places.size(); i++)
                if (places.get(i).player() == racer.player) {
                    if (i > 0 && places.get(i - 1).time() >= 0)
                        margin = racer.time - places.get(i - 1).time();
                    else if (i == 0 && secondIn)
                        margin = places.get(1).time() - racer.time;
                }
            PacketDistributor.sendToPlayer(racer.player, new RaceFinishPayload(racer.place, fieldSize(), (float) racer.time, (float) margin,
                    fieldSize() == 1, (float) racer.top, (float) Math.max(0, racer.staminaAtLine)));
        }
    }

    double staminaAtLine(ServerPlayer player) {
        for (Racer racer : racers)
            if (racer.player == player)
                return racer.out ? -1 : racer.staminaAtLine;
        return -1;
    }

    /** Everyone in the order they came in, or are lying now. */
    List<Place> places() {
        List<Place> places = new ArrayList<>();
        for (Racer racer : racers)
            places.add(new Place(racer.player.getDisplayName(), racer.out ? -1 : racer.time, racer.out ? -1 : racer.runner.progress(), racer.lane, racer.player));
        for (RaceOpponent opponent : opponents)
            places.add(new Place(opponent.name(), opponent.time(), opponent.runner().progress(), opponent.lane(track), null));
        places.sort((a, b) -> a.time() >= 0 && b.time() >= 0 ? Double.compare(a.time(), b.time())
                : a.time() >= 0 ? -1 : b.time() >= 0 ? 1 : Double.compare(b.progress(), a.progress()));
        return places;
    }

    /** Where everyone is. */
    List<RaceLivePayload.Spot> spots() {
        List<RaceLivePayload.Spot> spots = new ArrayList<>();
        for (Racer racer : racers)
            spots.add(new RaceLivePayload.Spot(racer.lane + 1, (float) racer.runner.progress(), (float) racer.offset,
                    racer.out ? RaceLivePayload.OUT : racer.time >= 0 ? RaceLivePayload.HOME : RaceLivePayload.RUNNING, racer.runner.usedUp()));
        for (RaceOpponent opponent : opponents)
            spots.add(new RaceLivePayload.Spot(opponent.lane(track) + 1, (float) opponent.runner().progress(), (float) opponent.offset(),
                    opponent.finished() ? RaceLivePayload.HOME : RaceLivePayload.RUNNING, opponent.runner().usedUp()));
        return spots;
    }

    /** Ticks since the gates opened. */
    int raceTicks() {
        return openTick < 0 ? 0 : ticks - openTick;
    }

    private int fieldSize() {
        return racers.size() + opponents.size();
    }

    /** Everyone still running. */
    private List<RaceTraffic.Body> bodies() {
        List<RaceTraffic.Body> bodies = new ArrayList<>();
        for (Racer racer : racers)
            if (racer.running())
                bodies.add(racer.body());
        for (RaceOpponent opponent : opponents)
            if (!opponent.finished())
                bodies.add(opponent.body());
        return bodies;
    }

    private List<RaceTraffic.Body> finishedBodies() {
        return opponents.stream().filter(RaceOpponent::finished).map(RaceOpponent::body).toList();
    }

    /** A race that switches loops on the way (Nakayama's Arima Kinen), or null: see {@link LoopSwitch}. */
    @Nullable
    private LoopSwitch loopSwitch;
    private boolean switched;

    void loopSwitch(@Nullable LoopSwitch loopSwitch) {
        this.loopSwitch = loopSwitch;
    }

    /**
     * Switches the race to its own loop's layout once every runner is past the join, or once the leader is about to
     * come round to where the layouts differ; players not past the join by then are out (they idled at the gate).
     */
    private void switchLoops() {
        if (loopSwitch == null || switched)
            return;
        double least = Double.MAX_VALUE, most = -Double.MAX_VALUE;
        for (RaceRunner runner : runners()) {
            least = Math.min(least, runner.progress());
            most = Math.max(most, runner.progress());
        }
        if (most == -Double.MAX_VALUE || least < loopSwitch.mergeAt() && most < loopSwitch.deadlineAt())
            return;
        switched = true;
        for (Racer racer : List.copyOf(racers))
            if (racer.running() && racer.runner.progress() < loopSwitch.mergeAt())
                giveUp(racer.player);
        LogUtils.getLogger().debug("Race switches loops at tick {}: slowest at {}, leader at {} (past the join at {}, deadline {})", ticks,
                Math.round(least), Math.round(most), Math.round(loopSwitch.mergeAt()), Math.round(loopSwitch.deadlineAt()));
        loopSwitch.start().run();
    }

    private List<RaceRunner> runners() {
        List<RaceRunner> runners = new ArrayList<>();
        for (Racer racer : racers)
            if (racer.running())
                runners.add(racer.runner);
        for (RaceOpponent opponent : opponents)
            if (!opponent.finished() && opponent.runner().started())
                runners.add(opponent.runner());
        return runners;
    }

    /**
     * Everyone saves up for the last leg, by their place in the field.
     *
     * @param home how many have crossed the line: ahead of all of these
     */
    static void chargeUp(List<RaceRunner> running, int home) {
        List<RaceRunner> order = new ArrayList<>(running);
        order.sort(Comparator.comparingDouble(RaceRunner::progress).reversed());
        for (int i = 0; i < order.size(); i++)
            order.get(i).chargeUp(home + i + 1, home + order.size(), i == 0 ? 0 : order.get(i - 1).progress() - order.get(i).progress());
    }

    // ---- running it

    /** Starts the countdown to the call to stand still in the stalls. */
    void begin(int ticks) {
        countdown = ticks;
    }

    /** One tick. @return true when the race is over */
    boolean tick() {
        ticks++;
        if (ticks % 40 == 1)
            keepCourseLoaded();
        if (ticks % FINISH_EVERY == 0)
            showFinishLine();
        for (Racer racer : List.copyOf(racers))
            if (racer.running() && (racer.player.hasDisconnected() || !RaceWorld.isRaceWorld(racer.player.level())))
                giveUp(racer.player);
        // Working out everyone's pacing takes a moment: one of them per tick.
        if (openTick < 0)
            for (RaceOpponent opponent : opponents)
                if (opponent.plan(setup, PLAIN_SPRINT, track) && countdown != 0)
                    break;
        if (openTick < 0) {
            for (RaceOpponent opponent : opponents)
                opponent.walkIn(START);
            if (countdown >= 0)
                countdown();
            return false;
        }

        int sinceOpen = ticks - openTick;
        if (sinceOpen == UmapyoiConfig.RACE_GATE_CLEAR_SECONDS.get() * 20)
            removeGates(true);

        List<RaceTraffic.Body> everyone = bodies();
        List<RaceTraffic.Body> finished = finishedBodies();
        chargeUp(runners(), (int) (racers.stream().filter(racer -> racer.time >= 0).count() + opponents.stream().filter(RaceOpponent::finished).count()));
        if (pacemaker != null)
            pacemaker.update(everyone);
        if (contests != null)
            contests.update(everyone);
        for (RaceOpponent opponent : opponents)
            opponent.tick(track, distance, sinceOpen, START, opponent.finished() ? finished : everyone, pacemaker);
        if (sinceOpen % RaceDebug.EVERY == 0)
            RaceDebug.send(level, opponents, everyone, pacemaker);
        for (Racer racer : racers)
            if (racer.running()) {
                racer.tick(sinceOpen, everyone);
                racer.top = Math.max(racer.top, racer.runner.speed());
            }
        for (RaceRunner runner : runners())
            runner.boosts().tick();
        switchLoops();
        // Only now is it known who of those who crossed the line this tick was first.
        for (Racer racer : racers)
            if (racer.time >= 0 && !racer.told)
                racer.finish();
        sendFinishCards();

        boolean all = racers.stream().noneMatch(Racer::running) && opponents.stream().allMatch(RaceOpponent::finished);
        if (firstTick < 0 && (anyFinished() || opponents.stream().anyMatch(RaceOpponent::finished)))
            firstTick = ticks;
        if (all && allTick < 0)
            allTick = ticks;
        if (allTick >= 0)
            over = ticks - allTick >= LINGER_TICKS || fieldSize() == 1;
        else if (sinceOpen > TIME_LIMIT_TICKS || firstTick >= 0 && stragglerTicks > 0 && ticks - firstTick >= stragglerTicks)
            over = true;
        if (over)
            for (Racer racer : racers)
                if (racer.running())
                    giveUp(racer.player);
        return over;
    }

    /** After the race: computer runners run on, slowly. */
    void coast() {
        ticks++;
        if (ticks % 40 == 1)
            keepCourseLoaded();
        List<RaceTraffic.Body> finished = finishedBodies();
        for (RaceOpponent opponent : opponents)
            opponent.tick(track, distance, ticks - openTick, START, opponent.finished() ? finished : List.of());
    }

    /**
     * Nobody is told when the gates open, so that leaving the stall is a matter of seeing them open.
     * The countdown runs to the call to stand still; the gates open a few seconds after that, when
     * exactly nobody knows.
     */
    private void countdown() {
        for (Racer racer : racers)
            racer.hold();
        if (countdown > 0) {
            countdown--;
            return;
        }
        if (wait < 0) {
            callStill();
            return;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        for (BlockPos door : doors) {
            BlockState state = level.getBlockState(door);
            if (state.getBlock() instanceof GateDoor)
                level.setBlock(door, state.setValue(GateDoor.OPEN, true), Block.UPDATE_CLIENTS);
        }
        if (!doors.isEmpty()) {
            BlockPos middle = doors.get(doors.size() / 2);
            if (level.getBlockState(middle).getBlock() instanceof GateDoor gateDoor)
                gateDoor.playSound(null, level, middle, true);
        }
        for (StartingStall stall : stallBodies)
            stall.setOpen(true);
        if (!stallBodies.isEmpty()) {
            StartingStall middle = stallBodies.get(stallBodies.size() / 2);
            level.playSound(null, middle.doorX(), middle.getY(), middle.doorZ(), SoundRegistry.GATE_OPEN.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        openTick = ticks;
        pacemaker = RacePacemaker.pick(opponents, setup.distanceMeters(), level.getRandom());
        contests = new RaceContests(layout);
        for (RaceOpponent opponent : opponents)
            opponent.runner().favourite = isFavourite(opponent.lane(track));
        for (Racer racer : racers) {
            racer.runner.favourite = isFavourite(racer.lane);
            racer.open();
        }
        listener.opened();
    }

    /** The configured minimum, capped by a race's own maximum. */
    static double minimumWait(int gateWait) {
        double min = UmapyoiConfig.RACE_START_WAIT_MIN.get();
        return gateWait == 0 ? min : Math.min(min, gateWait);
    }

    /** Everyone is in: from now on the runners should keep still, and the gates open at a moment nobody knows. */
    private void callStill() {
        int gateWait = setup.twists().gateWait();
        double min = minimumWait(gateWait);
        double max = gateWait == 0 ? Math.max(min, UmapyoiConfig.RACE_START_WAIT_MAX.get()) : gateWait;
        wait = (int) Math.round((min + level.getRandom().nextDouble() * (max - min)) * 20);
        int allowed = UmapyoiConfig.RACE_START_FIDGETS.get();
        int late = (int) Math.round(UmapyoiConfig.RACE_START_LATE_SECONDS.get() * 20);
        RaceCoursePayload course = new RaceCoursePayload(CourseShape.of(track), (float) distance);
        for (ServerPlayer player : level.players()) {
            Racer racer = racer(player);
            if (racer != null) {
                PacketDistributor.sendToPlayer(player, new RaceGatePayload(racer.door(), allowed, late));
                PacketDistributor.sendToPlayer(player, course);
            }
        }
    }

    private void keepCourseLoaded() {
        TrackGeometry.Bounds box = track.bounds(4);
        ChunkPos from = new ChunkPos(origin.offset(Mth.floor(box.minX()), 0, Mth.floor(box.minZ())));
        ChunkPos to = new ChunkPos(origin.offset(Mth.ceil(box.maxX()), 0, Mth.ceil(box.maxZ())));
        ChunkPos.rangeClosed(from, to).forEach(pos -> level.getChunkSource().addRegionTicket(COURSE_TICKET, pos, 2, pos));
    }

    /**
     * Where the race ends: firework sparks falling across the course, layer upon layer, from the meeting's
     * opening to the end. Sent to everyone in the race world however far away, so the stand sees it too.
     */
    private void showFinishLine() {
        double at = track.wrap(distance);
        List<ServerPlayer> players = level.players();
        for (double offset = track.inner() + 0.5; offset < track.outer(); offset += FINISH_SPACING) {
            TrackGeometry.Point point = track.pointAt(at, offset);
            for (int layer = 0; layer < FINISH_LAYERS; layer++)
                for (ServerPlayer player : players)
                    level.sendParticles(player, ParticleTypes.FIREWORK, true, origin.getX() + point.x(),
                            origin.getY() + 1 + layer * FINISH_LAYER_HEIGHT, origin.getZ() + point.z(), 1, 0.15, 0.2, 0.15, 0);
        }
    }

    /** The players are free to go while the computer runners are still on the course. */
    void release() {
        removeGates(false);
        racers.forEach(Racer::release);
        if (current == this)
            current = null;
    }

    /** Takes everything off the course and lets everyone go. */
    void cleanUp() {
        release();
        opponents.forEach(RaceOpponent::disappear);
    }

    // ---- the stalls

    private BlockPos cell(TrackGeometry.Point point) {
        return new BlockPos(origin.getX() + (int) Math.floor(point.x()), origin.getY() + 1,
                origin.getZ() + (int) Math.floor(point.z()));
    }

    private void placeStall(BlockPos stall, BlockPos door, Direction facing) {
        BlockState gate = BlockRegistry.GATE.get().defaultBlockState().setValue(Gate.FACING, facing);
        ThreeBlockPart[] parts = ThreeBlockPart.values();
        for (int h = 0; h < parts.length; h++) {
            BlockPos pos = stall.above(h);
            level.setBlock(pos, gate.setValue(Gate.PART, parts[h]), TrackBuilder.FLAGS);
            gateBlocks.add(pos);
        }
        // Opened by setting its state, not by redstone; left unpowered so no neighbour update closes it again.
        BlockState closed = BlockRegistry.GATE_DOOR.get().defaultBlockState().setValue(GateDoor.FACING, facing)
                .setValue(GateDoor.OPEN, false).setValue(GateDoor.POWERED, false);
        level.setBlock(door, closed, TrackBuilder.FLAGS);
        gateBlocks.add(door);
        doors.add(door);
    }

    /** A stall on a venue: an entity at the stall's place, facing the way the race runs. */
    private void placeStallEntity(TrackGeometry.Point stall) {
        StartingStall body = RaceEntities.STARTING_STALL.get().create(level);
        if (body == null)
            return;
        body.moveTo(origin.getX() + stall.x(), CourseSliceBlock.feet(level, origin, stall.x(), stall.z()),
                origin.getZ() + stall.z(), stall.yaw(), 0);
        level.addFreshEntity(body);
        stallBodies.add(body);
    }

    private void removeGates(boolean puff) {
        for (BlockPos pos : gateBlocks) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof Gate || state.getBlock() instanceof GateDoor)
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), TrackBuilder.FLAGS);
        }
        if (puff)
            for (BlockPos door : doors)
                level.sendParticles(ParticleTypes.CLOUD, door.getX() + 0.5, door.getY() + 1.0, door.getZ() + 0.5,
                        6, 0.6, 0.8, 0.4, 0.02);
        gateBlocks.clear();
        for (StartingStall stall : stallBodies) {
            if (puff)
                level.sendParticles(ParticleTypes.CLOUD, stall.doorX(), stall.getY() + 1.0, stall.doorZ(), 6, 0.6, 0.8, 0.4, 0.02);
            stall.discard();
        }
        stallBodies.clear();
    }

    static String formatTime(double seconds) {
        int minutes = (int) (seconds / 60);
        return String.format("%d:%05.2f", minutes, seconds - minutes * 60);
    }

    /** A player in the race. */
    private final class Racer implements RaceSkills.User {
        private final ServerPlayer player;
        private final int lane;
        private final RaceStats stats;
        private final RaceRunner runner;
        private final GameType previousMode;
        @Nullable
        private final MobEffectInstance fog;
        private final double stallX;
        private final double stallY;
        private final double stallZ;
        private double lastX;
        private double lastZ;
        private double lastSpot;
        private double offset;
        /** Their speed along the course, smoothed, in blocks per second: what others behind them are held to. */
        private double pace;
        /** How fast they move across the course, blocks per second, smoothed; and where across it they were last tick. */
        private double sideways;
        private double lastOffset = Double.NaN;
        /** Slowed for changing lanes in a hurry this tick, a fraction of full speed and cruise. */
        private double swerve;
        /** Their time in seconds; below zero while still running. */
        private double time = -1;
        /** Stamina left when crossing the line, as a fraction; below zero until then. */
        private double staminaAtLine = -1;
        private boolean told;
        private boolean out;
        private boolean released;
        /** The best speed reached, blocks a second; and the tick the result card is due (below zero: sent or not yet). */
        private double top;
        private int cardDue = -1;
        private int place;
        /** When each skill they used may be used again, in session ticks; and how long it ran (0 = all at once). */
        private final Map<ResourceLocation, Integer> readyAt = new HashMap<>();
        private final Map<ResourceLocation, Integer> ran = new HashMap<>();
        /** What the client was last told about the selected skill. */
        @Nullable
        private RaceSkillPayload toldSkill;
        /** How many the last hindering skill caught; below zero if it wasn't one. */
        private int caught = -1;

        Racer(ServerPlayer player, int lane) {
            this.player = player;
            this.lane = lane;
            this.previousMode = player.gameMode.getGameModeForPlayer();
            ItemStack soul = UmapyoiAPI.getUmaSoul(player);
            this.stats = RaceStats.of(soul, RaceStyle.of(soul, level), setup, 1, false);
            this.runner = new RaceRunner(setup, stats, layout, PLAIN_SPRINT, RaceStyle.aptitudes(soul, level));
            if (UmaSoulUtils.hasSoulData(soul))
                UmaSoulUtils.setActionPoint(soul, UmaSoulUtils.getMaxActionPoint(soul));
            TrackGeometry.Point stall = track.pointAt(track.lap() - 0.5, stallOffset(track, lane));
            BlockPos cell = cell(stall);
            // In a stall entity: just where it stands; in a stall of blocks: the middle of its block.
            this.stallX = stallEntities ? origin.getX() + stall.x() : cell.getX() + 0.5;
            this.stallY = stallEntities ? CourseSliceBlock.feet(level, origin, stall.x(), stall.z()) : origin.getY() + 1;
            this.stallZ = stallEntities ? origin.getZ() + stall.z() : cell.getZ() + 0.5;
            if (previousMode != GameType.ADVENTURE)
                player.setGameMode(GameType.ADVENTURE);
            player.teleportTo(level, stallX, stallY, stallZ, stall.yaw(), 0);
            player.setDeltaMovement(0, 0, 0);
            fog = setup.twists().fog()
                    ? new MobEffectInstance(MobEffects.DARKNESS, MobEffectInstance.INFINITE_DURATION, 0, false, false, false) : null;
            if (fog != null)
                player.addEffect(fog);
        }

        private void clearFog() {
            if (fog != null && player.getEffect(MobEffects.DARKNESS) == fog)
                player.removeEffect(MobEffects.DARKNESS);
        }

        boolean running() {
            return time < 0 && !out;
        }

        /** The door of their stall. */
        BlockPos door() {
            return cell(track.pointAt(0.5, stallOffset(track, lane)));
        }

        /** Stay in the stall: the back of it is open. */
        void hold() {
            tellSkill();
            if (Math.hypot(player.getX() - stallX, player.getZ() - stallZ) > 0.35)
                player.connection.teleport(stallX, stallY, stallZ, player.getYRot(), player.getXRot());
        }

        void open() {
            lastX = player.getX();
            lastZ = player.getZ();
            TrackGeometry.Spot spot = here();
            lastSpot = spot.progress();
            offset = spot.offset();
            // Standing just behind the line: a little below zero.
            double progress = spot.progress() > track.lap() / 2 ? spot.progress() - track.lap() : spot.progress();
            List<RaceSkills.Passive> passives = runner.start(progress, soul());
            runner.boosts().showPassives(setup, passives);
            PacketDistributor.sendToPlayer(player, runner.state(RaceTraffic.FREE));
            if (runner.boosts().changed())
                PacketDistributor.sendToPlayer(player, runner.boosts().snapshot(level.getGameTime()));
        }

        void tick(int sinceOpen, List<RaceTraffic.Body> everyone) {
            double before = runner.progress();
            TrackGeometry.Spot spot = track.locate(player.getX() - origin.getX(), player.getZ() - origin.getZ(), lastSpot);
            double step = track.step(lastSpot, spot.progress());
            lastSpot = spot.progress();
            offset = spot.offset();
            if (Math.abs(step) <= RaceRunner.MAX_STEP) {
                runner.advance(step);
                pace += (step * 20 - pace) * 0.3;
            }
            double limit = RaceTraffic.limit(body(), everyone);
            RaceStatePayload state = runner.state(limit);
            // Changing lanes in a hurry costs speed (computer runners can't move across faster than they do).
            if (!Double.isNaN(lastOffset) && Math.abs(offset - lastOffset) <= RaceRunner.MAX_STEP)
                sideways += (Math.abs(offset - lastOffset) * 20 - sideways) * SIDEWAYS_SMOOTHING;
            lastOffset = offset;
            List<? extends Double> sidestep = UmapyoiConfig.RACE_PLAYER_SIDESTEP.get();
            swerve = Math.min(UmapyoiConfig.entry(sidestep, 2, 0.3),
                    Math.max(0, sideways - UmapyoiConfig.entry(sidestep, 0, 1.5)) * UmapyoiConfig.entry(sidestep, 1, 0.08));
            if (swerve > 0)
                state = state.slower((float) (1 - swerve));
            runner.held(limit < runner.wanted(state, player.isSprinting()));
            RaceSkills.charge(runner, soul());
            runner.move(state, player.isSprinting());
            double moved = Math.hypot(player.getX() - lastX, player.getZ() - lastZ);
            lastX = player.getX();
            lastZ = player.getZ();
            if (runner.useStamina(state, moved))
                gasp();
            PacketDistributor.sendToPlayer(player, state);
            tellSkill();
            if (runner.boosts().changed())
                PacketDistributor.sendToPlayer(player, runner.boosts().snapshot(level.getGameTime()));

            if (runner.progress() >= distance && step > 0) {
                // Crossed during this tick: work out when, between the last tick and this one.
                double fraction = (distance - before) / step;
                time = (sinceOpen - 1 + fraction) / 20.0;
                staminaAtLine = runner.staminaFraction();
                return;
            }
            showHud(state, sinceOpen);
        }

        RaceTraffic.Body body() {
            return new RaceTraffic.Body(player, runner.progress(), offset, pace, runner);
        }

        private TrackGeometry.Spot here() {
            return track.locate(player.getX() - origin.getX(), player.getZ() - origin.getZ());
        }

        @Override
        public RaceRunner runner() {
            return runner;
        }

        @Override
        public ItemStack soul() {
            return UmapyoiAPI.getUmaSoul(player);
        }

        @Override
        public RaceSetup setup() {
            return setup;
        }

        @Override
        public boolean onCorner() {
            return layout.onCorner(runner.progress());
        }

        @Override
        public int hinder(RaceSkills.Hindrance hindrance, Component skill) {
            int hit = RaceSkills.hinder(player, runner, offset, bodies(), hindrance, lane + 1, player.getDisplayName(), skill);
            caught = Math.max(caught, 0) + hit;
            return hit;
        }

        @Override
        public int near(double reach) {
            return RaceSkills.within(player, runner, offset, bodies(), reach).size();
        }

        /** Tells the client how the selected skill stands, if that changed. */
        private void tellSkill() {
            RaceSkillPayload now = selectedSkill();
            if (now != null && !now.equals(toldSkill))
                PacketDistributor.sendToPlayer(player, now);
            toldSkill = now;
        }

        @Nullable
        private RaceSkillPayload selectedSkill() {
            ItemStack soul = soul();
            if (soul.isEmpty() || UmaSoulUtils.getSkills(soul).isEmpty())
                return null;
            ResourceLocation id = UmaSoulUtils.getSelectedSkill(soul);
            UmaSkill skill = UmaSkillRegistry.REGISTRY.get(id);
            boolean passive = RaceSkills.passive(id) || skill != null && UmaSkillUtils.type(soul, id) == SkillType.WEAKEN;
            int cost = skill == null || passive ? 0 : UmaSkillUtils.actionPoints(soul, id);
            if (skill != null && !setup.twists().allows(soul, id))
                return new RaceSkillPayload(RaceSkillPayload.NOT_NOW, cost, 0, 0);
            if (passive && openTick >= 0)
                return new RaceSkillPayload(RaceSkillPayload.READY, cost, 0, 0);
            int left = readyAt.getOrDefault(id, 0) - ticks;
            int lasts = ran.getOrDefault(id, 0);
            if (left > 0 && lasts > 0)
                return new RaceSkillPayload(RaceSkillPayload.RUNNING, cost, left, lasts);
            if (openTick < 0 || runner.usedUp(id))
                return new RaceSkillPayload(RaceSkillPayload.NOT_NOW, cost, 0, 0);
            RaceSkills.Active active = RaceSkills.active(soul, id);
            boolean ready = active != null && left <= 0 && active.holds(this) && UmaSoulUtils.getActionPoint(soul) >= taken(soul, id, cost);
            return new RaceSkillPayload(ready ? RaceSkillPayload.READY : RaceSkillPayload.NOT_NOW, cost, 0, 0);
        }

        private int taken(ItemStack soul, ResourceLocation id, int cost) {
            return UmaSkillUtils.taken(soul, id, cost, UmapyoiAPI.getUmaDataRegistry(player.level()));
        }

        /** Uses a skill the race way: only when it may be, while there are action points for it. */
        void useSkill(ResourceLocation id, int cost) {
            UmaSkill skill = UmaSkillRegistry.REGISTRY.get(id);
            ItemStack soul = soul();
            Component name = UmaSkillUtils.name(soul, id);
            if (skill != null && !setup.twists().allows(soul, id)) {
                notice(player, Component.translatable("umapyoi.race.skill.locked", name).withStyle(ChatFormatting.YELLOW));
                return;
            }
            if (openTick < 0) {
                notice(player, Component.translatable("umapyoi.race.skill.not_started", name).withStyle(ChatFormatting.YELLOW));
                return;
            }
            if (RaceSkills.passive(id)) {
                notice(player, Component.translatable("umapyoi.race.skill.passive", name).withStyle(ChatFormatting.GRAY));
                return;
            }
            RaceSkills.Active active = RaceSkills.active(soul, id);
            if (active == null) {
                notice(player, Component.translatable("umapyoi.race.skill.none", name).withStyle(ChatFormatting.GRAY));
                return;
            }
            if (runner.usedUp(id)) {
                notice(player, Component.translatable("umapyoi.race.skill.used_up", name).withStyle(ChatFormatting.YELLOW));
                return;
            }
            int wait = readyAt.getOrDefault(id, 0) - ticks;
            if (wait > 0) {
                notice(player, Component.translatable("umapyoi.race.skill.resting", name, String.format("%.1f", wait / 20.0))
                        .withStyle(ChatFormatting.YELLOW));
                return;
            }
            var refusal = active.refusal(name, this);
            if (refusal != null) {
                notice(player, refusal.withStyle(ChatFormatting.YELLOW));
                return;
            }
            int points = UmaSoulUtils.getActionPoint(soul), taken = taken(soul, id, cost);
            if (points < taken) {
                notice(player, Component.translatable("umapyoi.race.skill.no_points", name, taken).withStyle(ChatFormatting.YELLOW));
                return;
            }
            UmaSoulUtils.setActionPoint(soul, points - taken);
            if (skill != null)
                player.playNotifySound(skill.getSound(), SoundSource.PLAYERS, 1.0F, 1.0F);
            caught = -1;
            int lasts = active.apply(this, id);
            readyAt.put(id, ticks + RaceSkills.rest(lasts));
            ran.put(id, lasts);
            notice(player, (caught >= 0 ? Component.translatable("umapyoi.race.skill.caught", name, caught)
                    : Component.translatable("umapyoi.race.skill.used", name)).withStyle(ChatFormatting.GOLD));
            // Everyone else sees it over their head, as they do the computer runners'.
            PacketDistributor.sendToPlayersInDimension(player.serverLevel(), new RacePlayerSkillPayload(player.getUUID(), RaceSkillInfo.of(soul, id)));
            NeoForge.EVENT_BUS.post(new SkillEvent.ApplySkillEvent(id, player.level(), player));
        }

        private void gasp() {
            player.playNotifySound(SoundEvents.PLAYER_BREATH, SoundSource.PLAYERS, 1.0F, 0.8F);
            UmapyoiActionTrigger.fire(player, UmapyoiActionTrigger.RACE_EXHAUSTED);
        }

        void jump() {
            if (openTick >= 0 && runner.jump())
                gasp();
        }

        /** Where they are in the field right now (1 = first). */
        private int rank() {
            int rank = 1;
            for (Racer other : racers)
                if (other != this && !other.out && ahead(other.time, other.runner.progress()))
                    rank++;
            for (RaceOpponent opponent : opponents)
                if (ahead(opponent.time(), opponent.runner().progress()))
                    rank++;
            return rank;
        }

        private boolean ahead(double otherTime, double otherProgress) {
            return time >= 0 ? otherTime >= 0 && otherTime < time : otherTime >= 0 || otherProgress > runner.progress();
        }

        void finish() {
            told = true;
            clearFog();
            int rank = rank();
            boolean alone = fieldSize() == 1;
            // The result card: at once, but the winner's waits a moment for the second, to show the margin.
            place = rank;
            cardDue = ticks + (rank == 1 && !alone ? WINNER_WAITS : 0);
            player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.0F);
            PacketDistributor.sendToPlayer(player, RaceStatePayload.INACTIVE);
            PacketDistributor.sendToPlayer(player, RaceEffectsPayload.EMPTY);
            if (!alone)
                player.displayClientMessage(Component.translatable("umapyoi.race.result.waiting"), true);
            listener.finished(player, rank, time);
        }

        /** Back to normal running. */
        void release() {
            if (released)
                return;
            released = true;
            clearFog();
            if (player.hasDisconnected())
                return;
            PacketDistributor.sendToPlayer(player, RaceStatePayload.INACTIVE);
            PacketDistributor.sendToPlayer(player, RaceEffectsPayload.EMPTY);
            if (player.gameMode.getGameModeForPlayer() != previousMode)
                player.setGameMode(previousMode);
        }

        /**
         * The runner's action bar: place, phase and part of the course, the style they run in now, their aptitude
         * for it and what they've saved up, whether they are speeding up or slowing down, and the speed being
         * aimed at, then distance left and time.
         */
        private void showHud(RaceStatePayload state, int sinceOpen) {
            RacePhase phase = runner.phase();
            boolean sprinting = player.isSprinting();
            String motionKey = RaceMotion.blocked(state, sprinting) ? "umapyoi.race.motion.blocked"
                    : runner.exhausted() ? "umapyoi.race.motion.exhausted"
                    : runner.accelerating(state, sprinting) ? "umapyoi.race.motion.accelerating"
                    : runner.decelerating(state, sprinting) ? "umapyoi.race.motion.decelerating"
                    : sprinting ? "umapyoi.race.motion.full" : "umapyoi.race.motion.cruising";
            double target = runner.wanted(state, sprinting);
            double remaining = Math.max(0, distance - runner.progress()) * metersPerBlock;
            MutableComponent place = fieldSize() == 1 ? Component.empty()
                    : Component.translatable("umapyoi.race.rank", rank(), fieldSize()).append(" | ");
            player.displayClientMessage(place.append(Component.translatable(phase.key()))
                    .append(" · ").append(Component.translatable(layout.sectionKey(runner.progress())))
                    .append(" | ").append(Component.translatable(RaceStyle.key(runner.zone()))).append(" ").append(runner.zoneAptitude().styledComponent())
                    .append(" ").append(Component.translatable(runner.lostTouch() ? "umapyoi.race.charge.lost" : "umapyoi.race.charge", Math.round(runner.charge() * 100)))
                    .append(runner.frontSave() > 0 ? Component.literal(" ").append(Component.translatable("umapyoi.race.front_save", Math.round(runner.frontSave() * 100)))
                            : Component.empty())
                    .append(" | ").append(Component.translatable(motionKey))
                    .append(swerve < SWERVE_SHOWN ? Component.empty()
                            : Component.literal(" ").append(Component.translatable("umapyoi.race.sidestep")))
                    .append(runner.contest() == RaceContests.Kind.NONE ? Component.empty()
                            : Component.literal(" ").append(Component.translatable("umapyoi.race.contest." + runner.contest().name().toLowerCase(java.util.Locale.ROOT))))
                    .append(" → ").append(Component.translatable("umapyoi.race.speed", String.format("%.2f", target)))
                    .append(" | ").append(Component.translatable("umapyoi.race.trial.hud",
                            String.format("%.0f", remaining), formatTime(sinceOpen / 20.0))), true);
        }
    }
}
