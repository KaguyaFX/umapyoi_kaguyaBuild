package net.tracen.umapyoi.race;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.tracen.umapyoi.block.CourseSliceBlock;
import net.tracen.umapyoi.race.track.TrackGeometry;

/**
 * The figure of a computer runner. It decides nothing: the race tells it how far along the course it is,
 * how far off the inside and how fast, and it stands where that is. Nothing moves it; a player running
 * beside it can't get into it ({@link #shoulder}).
 * <p>
 * Clients are told those numbers instead of positions and work the place out themselves, running on
 * at the last speed between updates; so it follows the curves and moves as smoothly as the frame rate
 * allows. Position packets are ignored. What a client hears is a little old, and its own player is a
 * little ahead of what the server knows, so it shows the runner that much further on: then who is in
 * front of whom looks the way the server sees it.
 */
public class RunnerEntity extends LivingEntity {
    private static final EntityDataAccessor<ItemStack> SOUL = SynchedEntityData.defineId(RunnerEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<CompoundTag> COURSE = SynchedEntityData.defineId(RunnerEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Float> PROGRESS = SynchedEntityData.defineId(RunnerEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> OFFSET = SynchedEntityData.defineId(RunnerEntity.class, EntityDataSerializers.FLOAT);
    /** Blocks per second. */
    private static final EntityDataAccessor<Float> SPEED = SynchedEntityData.defineId(RunnerEntity.class, EntityDataSerializers.FLOAT);
    /** Vanilla Entity's sprint bit, read by animation mods through isSprinting(). */
    private static final int SPRINT_FLAG = 3;
    /** The skill she used last, and when (the level's game time). */
    private static final EntityDataAccessor<String> SKILL = SynchedEntityData.defineId(RunnerEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> SKILL_AT = SynchedEntityData.defineId(RunnerEntity.class, EntityDataSerializers.INT);
    /** Which way she faces when she isn't going anywhere (NaN: along the course). */
    private static final EntityDataAccessor<Float> FACING = SynchedEntityData.defineId(RunnerEntity.class, EntityDataSerializers.FLOAT);
    /** Sitting on a bench. */
    private static final EntityDataAccessor<Boolean> SEATED = SynchedEntityData.defineId(RunnerEntity.class, EntityDataSerializers.BOOLEAN);
    /** How far she has turned her head from where she faces, in degrees. */
    private static final EntityDataAccessor<Float> LOOK = SynchedEntityData.defineId(RunnerEntity.class, EntityDataSerializers.FLOAT);
    /**
     * Strolling round the paddock at a steady pace, told only now and then: her speed is in progress, not blocks
     * (side by side, the outer one keeps up on the curves), and the game time when she was told, so a client
     * carries her on from there exactly instead of pulling her back to where she was.
     */
    private static final EntityDataAccessor<Boolean> STROLLING = SynchedEntityData.defineId(RunnerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Long> TOLD_AT = SynchedEntityData.defineId(RunnerEntity.class, EntityDataSerializers.LONG);
    /** Seated, she is this much lower, so that she sits on a bench's seat (half a block up). */
    private static final double SEAT_DROP = -0.25;
    /** Her stall's number in the race being held; 0 for none. */
    private static final EntityDataAccessor<Integer> GATE = SynchedEntityData.defineId(RunnerEntity.class, EntityDataSerializers.INT);
    /** How long a skill she used shows over her head. */
    public static final int SKILL_SHOWN = 40;

    /** How much of the difference to the server's numbers a client makes up per tick. */
    private static final double CATCH_UP = 0.06;
    /** How many ticks ahead of the server's numbers a client shows it. */
    private static final double LEAD_TICKS = 2;
    /** Further off than this, it jumps there. */
    private static final double SNAP = 8;
    /** A player within this along the course and this to the side is pushed off sideways, this much per block too close. */
    private static final double BESIDE = 0.5;
    private static final double SHOULDER = 0.65;
    private static final double PUSH = 0.5;

    @Nullable
    private TrackGeometry track;
    private BlockPos origin = BlockPos.ZERO;
    // What this client shows.
    private double shownProgress = Double.NaN;
    private double shownOffset;
    private float shownLook;
    /** How much of the way to where she looks her head turns each tick. */
    private static final float LOOK_TURN = 0.12F;

    public RunnerEntity(EntityType<? extends RunnerEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
        noPhysics = true;
        setInvulnerable(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SOUL, ItemStack.EMPTY);
        builder.define(COURSE, new CompoundTag());
        builder.define(PROGRESS, 0F);
        builder.define(OFFSET, 0F);
        builder.define(SPEED, 0F);
        builder.define(SKILL, "");
        builder.define(SKILL_AT, Integer.MIN_VALUE / 2);
        builder.define(GATE, 0);
        builder.define(FACING, Float.NaN);
        builder.define(SEATED, false);
        builder.define(LOOK, 0F);
        builder.define(STROLLING, false);
        builder.define(TOLD_AT, 0L);
    }

    // ---- told by the race (server)

    void place(ItemStack soul, TrackGeometry track, BlockPos origin) {
        this.track = track;
        this.origin = origin;
        CompoundTag course = CourseShape.of(track).save();
        course.putLong("origin", origin.asLong());
        entityData.set(SOUL, soul.copy());
        entityData.set(COURSE, course);
    }

    void gate(int gate) {
        entityData.set(GATE, gate);
    }

    /** For the debug overlay: where the point this far ahead of her and this far off the reference line is; null before she's placed. */
    @Nullable
    public net.minecraft.world.phys.Vec3 courseAhead(double ahead, double offset) {
        if (track == null || Double.isNaN(shownProgress))
            return null;
        TrackGeometry.Point point = track.pointAt(track.wrap(shownProgress + ahead), offset);
        return new Vec3(origin.getX() + point.x(), ground(point), origin.getZ() + point.z());
    }

    /** How far off the reference line the server last put her. */
    public double courseOffset() {
        return entityData.get(OFFSET);
    }

    /** Her stall's number, shown over her head before the race; 0 for none. */
    public int gate() {
        return entityData.get(GATE);
    }

    /** She used a skill: it shows over her head for a moment. */
    void showSkill(ResourceLocation skill) {
        entityData.set(SKILL, skill.toString());
        entityData.set(SKILL_AT, (int) level().getGameTime());
    }

    /** The skill showing over her head, and for how many more ticks; null if none. */
    @Nullable
    public ResourceLocation skillShown() {
        String skill = entityData.get(SKILL);
        return skill.isEmpty() || skillTicksLeft() <= 0 ? null : ResourceLocation.tryParse(skill);
    }

    public int skillTicksLeft() {
        return SKILL_SHOWN - (int) (level().getGameTime() - entityData.get(SKILL_AT));
    }

    /** Stays at a place, facing one way, standing or seated. */
    void still(double progress, double offset, float facing, boolean seated) {
        entityData.set(FACING, facing);
        entityData.set(SEATED, seated);
        show(progress, offset, 0);
    }

    /** Walks round the paddock at a steady pace: where she is now, going on by itself until told again. */
    void stroll(double progress, double offset, double speed) {
        entityData.set(STROLLING, true);
        entityData.set(TOLD_AT, level().getGameTime());
        show(progress, offset, speed);
    }

    /** Turns her head this far from where she faces. */
    void look(float degrees) {
        entityData.set(LOOK, degrees);
    }

    public boolean seated() {
        return entityData.get(SEATED);
    }

    void show(double progress, double offset, double speed) {
        show(progress, offset, speed, false);
    }

    void show(double progress, double offset, double speed, boolean sprinting) {
        entityData.set(PROGRESS, (float) progress);
        entityData.set(OFFSET, (float) offset);
        entityData.set(SPEED, (float) speed);
        // Sync the pose without LivingEntity.setSprinting's movement speed modifier.
        if (sprinting != isSprinting())
            setSharedFlag(SPRINT_FLAG, sprinting);
        stand(progress, offset);
    }

    @Override
    public boolean canSpawnSprintParticle() {
        return false;
    }

    /** Only to look at: an Umamusume who isn't anywhere. */
    public void showSoul(ItemStack soul) {
        entityData.set(SOUL, soul.copy());
    }

    /** The soul of the Umamusume this is. */
    public ItemStack soul() {
        return entityData.get(SOUL);
    }

    // ---- moving

    // Entity Model Features adds these methods to Entity when installed. Give its animations the
    // same course datum at both ends of the tick: following a slope is neither a jump nor a landing.
    public double emf$getY() {
        return CourseLibrary.name(track) == null ? getY() : origin.getY() + 1.0;
    }

    public double emf$prevY() {
        return CourseLibrary.name(track) == null ? yo : origin.getY() + 1.0;
    }

    /** Height of the drawn surface under the runner, or level ground on a stadium track. */
    private double ground(TrackGeometry.Point point) {
        if (CourseLibrary.name(track) == null)
            return origin.getY() + 1;
        return CourseSliceBlock.shownTop(level(), origin, point.x(), point.z());
    }

    private void stand(double progress, double offset) {
        if (track == null)
            return;
        TrackGeometry.Point point = track.pointAt(track.wrap(progress), offset);
        setPos(origin.getX() + point.x(), ground(point) + (seated() ? SEAT_DROP : 0), origin.getZ() + point.z());
        setOnGround(true);
        float facing = entityData.get(FACING);
        float yaw = Float.isNaN(facing) ? point.yaw() : facing;
        setYRot(yaw);
        setYBodyRot(yaw);
        shownLook += (entityData.get(LOOK) - shownLook) * LOOK_TURN;
        setYHeadRot(yaw + shownLook);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (COURSE.equals(key) && level().isClientSide()) {
            CompoundTag course = entityData.get(COURSE);
            TrackGeometry shape = CourseShape.load(course).track();
            if (shape != null) {
                track = shape;
                origin = BlockPos.of(course.getLong("origin"));
            }
        }
    }

    /** No physics, no AI: a client runs it along the course, the server puts it there ({@link #show}). */
    @Override
    public void aiStep() {
        if (!level().isClientSide() || track == null)
            return;
        double perTick = entityData.get(SPEED) / 20.0;
        double offset = entityData.get(OFFSET);
        double progress = entityData.get(PROGRESS);
        boolean strolling = entityData.get(STROLLING);
        // A stroller was told a while ago: carried on to now from then.
        double ahead = LEAD_TICKS + (strolling ? Math.max(0, level().getGameTime() - entityData.get(TOLD_AT)) : 0);
        progress += perTick * ahead * (strolling ? 1 : track.along(progress, offset));
        if (Double.isNaN(shownProgress) || Math.abs(progress - shownProgress) > SNAP) {
            shownProgress = progress;
            shownOffset = offset;
        } else {
            shownProgress += perTick * (strolling ? 1 : track.along(shownProgress, shownOffset));
            shownProgress += (progress - shownProgress) * CATCH_UP;
            shownOffset += (offset - shownOffset) * CATCH_UP;
        }
        stand(shownProgress, shownOffset);
        calculateEntityAnimation(false);
        for (Player player : level().players())
            if (player.isLocalPlayer() && RaceClientState.active())
                shoulder(player);
    }

    /** Two runners side by side don't fit into each other: pushes the player off to the side, softly. */
    private void shoulder(Player player) {
        TrackGeometry.Spot spot = track.locate(player.getX() - origin.getX(), player.getZ() - origin.getZ(), shownProgress);
        double gap = track.step(shownProgress, spot.progress());
        double across = spot.offset() - shownOffset;
        if (Math.abs(gap) >= BESIDE || Math.abs(across) >= SHOULDER)
            return;
        // Straight off the inside of the course there, as a direction.
        TrackGeometry.Point in = track.pointAt(spot.progress(), spot.offset());
        TrackGeometry.Point out = track.pointAt(spot.progress(), spot.offset() + 1);
        double push = (SHOULDER - Math.abs(across)) * PUSH * (across < 0 ? -1 : 1);
        player.push((out.x() - in.x()) * push, 0, (out.z() - in.z()) * push);
    }

    /** Her body goes where she's put, not after her head. */
    @Override
    protected float tickHeadTurn(float yRot, float animStep) {
        return animStep;
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
    }

    @Override
    public void lerpHeadTo(float yaw, int pitch) {
    }

    @Override
    public void lerpMotion(double x, double y, double z) {
    }

    // ---- nothing touches it

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {
    }

    @Override
    protected void pushEntities() {
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean canBeSeenAsEnemy() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    // ---- it wears nothing

    @Override
    public Iterable<ItemStack> getArmorSlots() {
        return List.of();
    }

    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {
    }

    @Override
    public HumanoidArm getMainArm() {
        return HumanoidArm.RIGHT;
    }
}
