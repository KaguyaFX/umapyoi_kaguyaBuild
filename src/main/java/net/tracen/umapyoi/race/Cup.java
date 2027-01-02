package net.tracen.umapyoi.race;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.tracen.umapyoi.advancements.trigger.UmapyoiActionTrigger;
import net.tracen.umapyoi.api.UmapyoiAPI;
import net.tracen.umapyoi.block.BlockRegistry;
import net.tracen.umapyoi.item.ItemRegistry;
import net.tracen.umapyoi.item.UmaRaceTicketItem;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.race.CupActionPayload.Action;
import net.tracen.umapyoi.race.CupHistoryPayload.Entry;
import net.tracen.umapyoi.registry.races.Race;
import net.tracen.umapyoi.registry.races.RaceRegistry;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/** Race Circuit: enter one soul, then hold each of its races when the player asks. */
public final class Cup {
    private static final Map<ServerPlayer, GlobalPos> MACHINES = new WeakHashMap<>();
    private static final int SS_PLUS = 18, LG_MINUS = 39;
    private static final List<CupCondition> LOCKS = List.of(CupCondition.BUFF_LOCK, CupCondition.HEAL_LOCK, CupCondition.HINDER_LOCK,
            CupCondition.PASSIVE_LOCK, CupCondition.UNIQUE_LOCK);

    private Cup() {
    }

    public static void open(ServerPlayer player, BlockPos machine) {
        MACHINES.put(player, GlobalPos.of(player.level().dimension(), machine.immutable()));
        show(player, null);
    }

    private static boolean allowed(ServerPlayer player) {
        GlobalPos machine = MACHINES.get(player);
        return machine != null && machine.dimension() == player.level().dimension()
                && player.canInteractWithBlock(machine.pos(), 4)
                && player.level().getBlockState(machine.pos()).is(BlockRegistry.CUP_MACHINE.get());
    }

    static void action(ServerPlayer player, CupActionPayload payload) {
        if (!allowed(player) || (payload.action() == Action.START) != payload.settings().isPresent()) {
            PacketDistributor.sendToPlayer(player, CupViewPayload.CLOSE);
            return;
        }
        CupRuns data = CupRuns.get(player.server);
        CupRun run = data.run(player.getUUID());
        Component notice = null;
        switch (payload.action()) {
            case HISTORY -> {
                List<Entry> last = data.history(player.getUUID()).stream().map(Entry::new).toList();
                Optional<Entry> best = Optional.ofNullable(data.best(player.getUUID())).map(CupRuns.Best::past).map(Entry::new);
                PacketDistributor.sendToPlayer(player, new CupHistoryPayload(last, best));
                return;
            }
            case START -> notice = start(player, data, run, payload.settings().orElseThrow());
            case NEXT -> {
                notice = next(player, run);
                if (notice == null) {
                    PacketDistributor.sendToPlayer(player, CupViewPayload.CLOSE);
                    return;
                }
            }
            case ABANDON -> {
                if (run == null || run.over())
                    notice = text("none");
                else {
                    if (RaceMeeting.inCup(player))
                        RaceMeeting.stop();
                    data.remove(player.getUUID());
                }
            }
            case CLOSE -> {
                if (run != null && run.over()) {
                    returnSoul(player, run);
                    data.remove(player.getUUID());
                }
            }
        }
        show(player, notice);
    }

    private static void show(ServerPlayer player, @Nullable Component notice) {
        CupRuns data = CupRuns.get(player.server);
        CupRun run = data.run(player.getUUID());
        CupRuns.Best best = data.best(player.getUUID());
        int score = best == null ? 0 : best.score();
        boolean record = run != null && run.over() && best != null && best.past().run().id() == run.id();
        boolean busy = RaceWorld.busy() && !RaceMeeting.cupDone(player);
        PacketDistributor.sendToPlayer(player, new CupViewPayload(true, busy, record ? best.previous() : score,
                Optional.ofNullable(run).map(value -> CupViewPayload.View.of(value, record)), Optional.ofNullable(notice)));
    }

    /** End a meeting that still has the entrant wearing a borrowed soul. */
    private static void returnSoul(ServerPlayer player, CupRun run) {
        if (run.snapshot().isPresent() && RaceMeeting.cupDone(player))
            RaceMeeting.stop();
    }

    /** Spend the lowest grade first, leaving custom and unidentified tickets until last. */
    public static ItemStack ticket(Player player) {
        Inventory inventory = player.getInventory();
        var races = UmapyoiAPI.getRaceRegistry(player.level());
        ItemStack ticket = ItemStack.EMPTY;
        int lowest = Integer.MAX_VALUE;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.is(ItemRegistry.UMA_RACE_TICKET.get()))
                continue;
            var id = UmaRaceTicketItem.getRaceID(stack);
            Race race = id.equals(RaceRegistry.DEFAULT.location()) ? null : races.get(id);
            int rank = race == null || race.custom() ? Integer.MAX_VALUE : race.ranking().ordinal();
            if (ticket.isEmpty() || rank < lowest) {
                ticket = stack;
                lowest = rank;
            }
        }
        return ticket;
    }

    @Nullable
    private static Component start(ServerPlayer player, CupRuns data, @Nullable CupRun previous, CupDraw draw) {
        if (previous != null) {
            if (!previous.over())
                return text("active");
            returnSoul(player, previous);
        }
        ItemStack soul = ownSoul(player);
        if (!UmaSoulUtils.hasSoulData(soul))
            return text("no_soul");
        Component problem = draw.problem(rule -> rule.admits.test(player.level(), soul));
        if (problem != null)
            return problem;
        List<CupDraw.Candidate> pool = draw.pool(player.level());
        if (pool.size() < CupDraw.COUNT)
            return text("too_few", pool.size(), CupDraw.COUNT);
        ItemStack ticket = ticket(player);
        if (ticket.isEmpty() && !player.hasInfiniteMaterials())
            return text("no_ticket");
        CupRun run = draw.draw(pool, soul, player.getRandom().nextLong());
        data.put(player.getUUID(), run);
        ticket.consume(1, player);
        return null;
    }

    /** Holds the next race. Straight after the last one, still at the course, that one is wound up first. */
    @Nullable
    private static Component next(ServerPlayer player, @Nullable CupRun run) {
        if (run == null || run.over())
            return text("none");
        if (RaceMeeting.cupDone(player))
            RaceMeeting.stop();
        if (RaceWorld.busy())
            return text("busy");
        Component problem = problem(run, ownSoul(player));
        if (problem == null)
            problem = RaceMeeting.cup(player, run);
        if (problem != null)
            return problem;
        player.sendSystemMessage(leg(run.results().size() + 1, run.next()));
        for (CupCondition condition : run.next().conditions())
            player.sendSystemMessage(condition.title().copy().withStyle(ChatFormatting.YELLOW).append("  ")
                    .append(condition.description().copy().withStyle(ChatFormatting.GRAY)));
        return null;
    }

    /** Only the player's own soul can enter a circuit or claim its next race. */
    static ItemStack ownSoul(ServerPlayer player) {
        ItemStack soul = UmapyoiAPI.getUmaSoul(player);
        return RaceStash.borrowed(soul) ? ItemStack.EMPTY : soul;
    }

    @Nullable
    static Component problem(CupRun run, ItemStack soul) {
        if (UmaSoulUtils.hasSoulData(soul) && Integer.valueOf(run.id()).equals(soul.get(DataComponentsTypeRegistry.CUP_RUN)))
            return null;
        return text("wrong_soul", UmaSoulUtils.getTranslatedUmaName(run.horse()));
    }

    static void result(ServerPlayer player, int place) {
        CupRuns data = CupRuns.get(player.server);
        CupRun run = data.run(player.getUUID()).finished(place);
        ItemStack soul = run.snapshot().orElseGet(() -> UmapyoiAPI.getUmaSoul(player));
        run.rules().forEach(rule -> rule.after.accept(soul));
        data.put(player.getUUID(), run);
        CupRun.Result result = run.results().getLast();
        MutableComponent score = place == 0 ? text("dnf") : text("score", place, result.points());
        player.sendSystemMessage(score.withStyle(ChatFormatting.GREEN).append("  ")
                .append(text("total", run.total()).withStyle(ChatFormatting.GOLD)));
        advancements(player, run);
    }

    /** By what happened, never by points, so that multipliers can change. */
    private static void advancements(ServerPlayer player, CupRun run) {
        CupDraw settings = run.settings();
        List<CupCondition> rules = run.rules();
        List<CupRun.Result> results = run.results();
        if (results.size() < CupDraw.COUNT)
            return;
        if (rules.stream().anyMatch(rule -> rule.endsRun(results.getLast().place()))) {
            UmapyoiActionTrigger.fire(player, UmapyoiActionTrigger.CUP_QUIT);
            return;
        }
        if (results.stream().anyMatch(result -> result.place() == 0))
            return;
        UmapyoiActionTrigger.fire(player, UmapyoiActionTrigger.CUP_FINISH);
        if (settings.hidden())
            UmapyoiActionTrigger.fire(player, UmapyoiActionTrigger.CUP_HIDDEN);
        if (settings.level() < SS_PLUS || results.stream().anyMatch(result -> result.place() != 1))
            return;
        if (rules.contains(CupCondition.ENEMYS_ENEMY))
            UmapyoiActionTrigger.fire(player, UmapyoiActionTrigger.CUP_SELF);
        if (rules.containsAll(LOCKS))
            UmapyoiActionTrigger.fire(player, UmapyoiActionTrigger.CUP_LOCKS);
        if (settings.surfaces().size() == 2 && settings.distances().size() == 4 && !rules.contains(CupCondition.SYNTHETIC_FAN))
            UmapyoiActionTrigger.fire(player, UmapyoiActionTrigger.CUP_ALL_ROUND);
        if (settings.level() >= LG_MINUS && rules.contains(CupCondition.NAMELESS))
            UmapyoiActionTrigger.fire(player, UmapyoiActionTrigger.CUP_NIGHTMARE);
    }

    private static Component leg(int number, CupLeg leg) {
        Component race = Component.translatable(Util.makeDescriptionId("race", leg.race()) + ".name").withStyle(leg.ranking().color);
        Component surface = Component.translatable("umapyoi.race.surface." + leg.surface().name().toLowerCase(Locale.ROOT));
        MutableComponent line = text("leg", number, race, CustomRace.fieldName(leg.field(), null), surface, leg.meters(),
                Component.translatable("umastatus.level." + leg.level()));
        if (!leg.conditions().isEmpty())
            line.append("  ").append(ComponentUtils.formatList(leg.conditions(), Component.literal(" · "),
                    condition -> condition.title().copy().withStyle(style -> style.withHoverEvent(
                            new HoverEvent(HoverEvent.Action.SHOW_TEXT, condition.description())))));
        return line;
    }

    private static MutableComponent text(String key, Object... args) {
        return Component.translatable("umapyoi.cup." + key, args);
    }
}
