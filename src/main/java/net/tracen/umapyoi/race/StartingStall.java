package net.tracen.umapyoi.race;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * One starting stall of a race: the stall's frame and its door, standing square to the start line however that runs, at
 * the stall's very place. Only drawn: runners are kept in their stalls by the race, not by walls. Never saved: a race
 * puts them up and takes them away.
 * <p>
 * Stands where the runner stands, half a block behind the line, facing the way the race runs; the door is a block in
 * front of it.
 */
public class StartingStall extends Entity {
    private static final EntityDataAccessor<Boolean> OPEN = SynchedEntityData.defineId(StartingStall.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> GATE = SynchedEntityData.defineId(StartingStall.class, EntityDataSerializers.INT);
    /** Ticks the doors take to swing open, as the stadium's ({@link net.tracen.umapyoi.block.entity.GateEntity#MAX_OPEN}). */
    public static final int OPENING = 3;

    /** How far open the doors are, 0 to {@link #OPENING} (on the client). */
    public int open;

    public StartingStall(EntityType<? extends StartingStall> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        setInvulnerable(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OPEN, false);
        builder.define(GATE, 0);
    }

    public boolean isOpen() {
        return entityData.get(OPEN);
    }

    public void setOpen(boolean open) {
        entityData.set(OPEN, open);
    }

    /** Its number, 1 the innermost. */
    public int gate() {
        return entityData.get(GATE);
    }

    void gate(int gate) {
        entityData.set(GATE, gate);
    }

    /** Where its door is, in the world. */
    public double doorX() {
        return getX() - Mth.sin(getYRot() * Mth.DEG_TO_RAD);
    }

    public double doorZ() {
        return getZ() + Mth.cos(getYRot() * Mth.DEG_TO_RAD);
    }

    @Override
    public void tick() {
        if (level().isClientSide())
            open = Mth.clamp(open + (isOpen() ? 1 : -1), 0, OPENING);
    }

    /** Its door stands a block in front of it, its number over it: seen as long as any of them is. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(1.5, 1, 1.5);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
