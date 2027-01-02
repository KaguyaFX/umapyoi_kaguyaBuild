package net.tracen.umapyoi.command.commands;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.item.ItemRegistry;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.race.CourseLibrary;
import net.tracen.umapyoi.race.RaceAccounts;
import net.tracen.umapyoi.race.RaceMeeting;
import net.tracen.umapyoi.race.RaceWorld;
import net.tracen.umapyoi.race.RacecourseData;
import net.tracen.umapyoi.registry.races.Race;
import net.tracen.umapyoi.race.track.TrackBuilder;
import net.tracen.umapyoi.race.track.OvalTrack;

/**
 * Race meetings, for everyone: /umapyoi meeting enter, watch, withdraw, leave (and hurry: skip ahead to the stalls,
 * for operators or in single player). They do what the race terminal's
 * page does (and the links in chat), and leave is the way home.
 * <p>
 * Operator commands:
 * <ul>
 * <li>/umapyoi race ticket (player) (amount): put horse tickets on somebody's account (below zero: take them off).</li>
 * <li>/umapyoi race hold (race) [run]: hold a race meeting without a ticket; skip: on to its next stage; stop: call it off.</li>
 * <li>/umapyoi race bypass: fly as a spectator anywhere at the racecourse, over the course during a race too, to watch the
 * runners close up; again: back to adventure mode and the usual rules.</li>
 * <li>/umapyoi race debug: show over each computer runner what she's doing and why (race_ai_debug); again: hide it.</li>
 * <li>/umapyoi race duel [seconds]: duel without a rival, to try how it feels (race_ai_debug), so many seconds on and off in
 * turn if given; again without seconds: stop.</li>
 * <li>/umapyoi racetrack rebuild [lap_m straight_m width]: rebuild the course from the config or
 * the given sizes, clearing the old one.</li>
 * </ul>
 */
public class RaceCommand {

    public static LiteralArgumentBuilder<CommandSourceStack> registry(LiteralArgumentBuilder<CommandSourceStack> builder) {
        builder.then(Commands.literal("race").requires(source -> source.hasPermission(2))
                .then(Commands.literal("hold").then(Commands.argument("race", ResourceLocationArgument.id())
                        .suggests((ctx, suggestions) -> SharedSuggestionProvider.suggestResource(
                                ctx.getSource().registryAccess().registryOrThrow(Race.REGISTRY_KEY).keySet(), suggestions))
                        .executes(ctx -> hold(ctx.getSource(), ResourceLocationArgument.getId(ctx, "race"), false))
                        .then(Commands.literal("run").executes(ctx -> hold(ctx.getSource(), ResourceLocationArgument.getId(ctx, "race"), true)))))
                .then(Commands.literal("ticket").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("amount", LongArgumentType.longArg(-1_000_000_000L, 1_000_000_000L))
                                .executes(ctx -> ticket(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), LongArgumentType.getLong(ctx, "amount"))))))
                .then(Commands.literal("skip").executes(ctx -> meeting(ctx.getSource(), RaceMeeting.skip())))
                .then(Commands.literal("stop").executes(ctx -> meeting(ctx.getSource(), RaceMeeting.stop())))
                .then(Commands.literal("bypass").executes(ctx -> bypass(ctx.getSource())))
                .then(Commands.literal("debug").executes(ctx -> debug(ctx.getSource())))
                .then(Commands.literal("duel").executes(ctx -> duel(ctx.getSource(), 0))
                        .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 60))
                                .executes(ctx -> duel(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "seconds"))))));
        builder.then(Commands.literal("meeting")
                .then(Commands.literal("enter").executes(ctx -> answer(ctx.getSource(), RaceMeeting.enter(ctx.getSource().getPlayerOrException()))))
                .then(Commands.literal("watch").executes(ctx -> answer(ctx.getSource(), RaceMeeting.watch(ctx.getSource().getPlayerOrException()))))
                .then(Commands.literal("withdraw").executes(ctx -> answer(ctx.getSource(), RaceMeeting.withdraw(ctx.getSource().getPlayerOrException()))))
                .then(Commands.literal("leave").executes(ctx -> answer(ctx.getSource(), RaceMeeting.leave(ctx.getSource().getPlayerOrException()))))
                .then(Commands.literal("hurry").executes(ctx -> answer(ctx.getSource(), RaceMeeting.hurry(ctx.getSource().getPlayerOrException())))));
        return builder.then(Commands.literal("racetrack").requires(source -> source.hasPermission(2))
                .then(Commands.literal("course")
                        .then(Commands.argument("id", ResourceLocationArgument.id())
                                .executes(ctx -> course(ctx.getSource(), ResourceLocationArgument.getId(ctx, "id")))))
                .then(Commands.literal("rebuild")
                        .executes(ctx -> rebuild(ctx.getSource(), RaceWorld.configuredTrack()))
                        .then(Commands.argument("lap_m", DoubleArgumentType.doubleArg(400, 20000))
                                .then(Commands.argument("straight_m", DoubleArgumentType.doubleArg(0, 5000))
                                        .then(Commands.argument("width", IntegerArgumentType.integer(4, 64))
                                                .executes(ctx -> rebuild(ctx.getSource(), RaceWorld.track(
                                                        DoubleArgumentType.getDouble(ctx, "lap_m"),
                                                        DoubleArgumentType.getDouble(ctx, "straight_m"),
                                                        IntegerArgumentType.getInteger(ctx, "width")))))))));
    }

    /** @param problem why it didn't work, or null */
    private static int answer(CommandSourceStack source, Component problem) {
        if (problem == null)
            return 1;
        source.sendFailure(problem);
        return 0;
    }

    private static int hold(CommandSourceStack source, ResourceLocation race, boolean run) throws CommandSyntaxException {
        ItemStack ticket = new ItemStack(ItemRegistry.UMA_RACE_TICKET.get());
        ticket.set(DataComponentsTypeRegistry.RACE_DATA, race);
        return answer(source, RaceMeeting.apply(source.getPlayerOrException(), ticket, run));
    }

    private static int bypass(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!RaceWorld.isRaceWorld(player.level())) {
            source.sendFailure(Component.translatable("umapyoi.command.race.not_there"));
            return 0;
        }
        boolean free = RaceMeeting.bypass(player);
        source.sendSuccess(() -> Component.translatable(free ? "umapyoi.command.race.bypass.on" : "umapyoi.command.race.bypass.off"), false);
        return 1;
    }

    private static int debug(CommandSourceStack source) throws CommandSyntaxException {
        if (!UmapyoiConfig.RACE_AI_DEBUG.get()) {
            source.sendFailure(Component.translatable("umapyoi.command.race.debug.disabled"));
            return 0;
        }
        boolean on = net.tracen.umapyoi.race.RaceDebug.toggle(source.getPlayerOrException());
        source.sendSuccess(() -> Component.translatable(on ? "umapyoi.command.race.debug.on" : "umapyoi.command.race.debug.off"), false);
        return 1;
    }

    private static int duel(CommandSourceStack source, int seconds) throws CommandSyntaxException {
        if (!UmapyoiConfig.RACE_AI_DEBUG.get()) {
            source.sendFailure(Component.translatable("umapyoi.command.race.debug.disabled"));
            return 0;
        }
        boolean on = net.tracen.umapyoi.race.RaceDebug.duel(source.getPlayerOrException(), seconds);
        source.sendSuccess(() -> !on ? Component.translatable("umapyoi.command.race.duel.off")
                : seconds == 0 ? Component.translatable("umapyoi.command.race.duel.on")
                : Component.translatable("umapyoi.command.race.duel.turns", seconds), false);
        return 1;
    }

    private static int ticket(CommandSourceStack source, ServerPlayer player, long amount) {
        long now = RaceAccounts.add(source.getServer(), player.getUUID(), amount);
        source.sendSuccess(() -> Component.translatable("umapyoi.ticket.balance", player.getDisplayName(), now), true);
        return 1;
    }

    private static int meeting(CommandSourceStack source, boolean done) {
        if (!done)
            source.sendFailure(Component.translatable("umapyoi.meeting.problem.none"));
        return done ? 1 : 0;
    }

    /** Builds a venue's bare track (new track system, testing): time trials only for now. */
    private static int course(CommandSourceStack source, ResourceLocation id) {
        if (TrackBuilder.busy()) {
            source.sendFailure(Component.translatable("umapyoi.command.racetrack.busy"));
            return 0;
        }
        if (RaceWorld.busy()) {
            source.sendFailure(Component.translatable("umapyoi.command.race.trial_busy"));
            return 0;
        }
        ServerLevel race = RaceWorld.level(source.getServer());
        if (race == null) {
            source.sendFailure(Component.translatable("umapyoi.command.race.missing"));
            return 0;
        }
        ServerPlayer player = source.getEntity() instanceof ServerPlayer p ? p : null;
        double metersPerBlock = CourseLibrary.METERS_PER_BLOCK;
        boolean known = RaceWorld.buildCourse(race, id,
                percent -> {
                    if (player != null)
                        player.displayClientMessage(Component.translatable("umapyoi.command.racetrack.progress", percent), true);
                },
                result -> {
                    RacecourseData data = RacecourseData.get(race);
                    double lap = data.course().lap();
                    source.sendSuccess(() -> Component.translatable("umapyoi.command.racetrack.built",
                            String.format("%.0f", lap), String.format("%.0f", lap * metersPerBlock),
                            result.sizeX(), result.sizeZ(), result.millis()), true);
                    if (player != null && !player.hasDisconnected() && RaceWorld.isRaceWorld(player.level()))
                        RaceWorld.sendToCourse(player, race, data);
                });
        if (!known)
            source.sendFailure(Component.translatable("umapyoi.command.racetrack.no_course", id.toString()));
        return known ? 1 : 0;
    }

    private static int rebuild(CommandSourceStack source, OvalTrack track) {
        if (TrackBuilder.busy()) {
            source.sendFailure(Component.translatable("umapyoi.command.racetrack.busy"));
            return 0;
        }
        if (RaceWorld.busy()) {
            source.sendFailure(Component.translatable("umapyoi.command.race.trial_busy"));
            return 0;
        }
        ServerLevel race = RaceWorld.level(source.getServer());
        if (race == null) {
            source.sendFailure(Component.translatable("umapyoi.command.race.missing"));
            return 0;
        }
        ServerPlayer player = source.getEntity() instanceof ServerPlayer p ? p : null;
        double metersPerBlock = CourseLibrary.METERS_PER_BLOCK;
        RaceWorld.build(race, track,
                percent -> {
                    if (player != null)
                        player.displayClientMessage(Component.translatable("umapyoi.command.racetrack.progress", percent), true);
                },
                result -> {
                    double lap = track.lap();
                    source.sendSuccess(() -> Component.translatable("umapyoi.command.racetrack.built",
                            String.format("%.0f", lap), String.format("%.0f", lap * metersPerBlock),
                            result.sizeX(), result.sizeZ(), result.millis()), true);
                    if (player != null && !player.hasDisconnected() && RaceWorld.isRaceWorld(player.level()))
                        RaceWorld.sendToCourse(player, race, RacecourseData.get(race));
                });
        return 1;
    }
}
