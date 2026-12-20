package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** SMALL FAUNA 2.0.4 item 4 (SF2-5). A burrow mouth: a hole DECAL, never a carved block. A {@link FlatSprite} bound to an
 *  owner (the animal whose burrow it is) by UUID: a dark oval of three to five texels on a bank face, or on the ground with a
 *  fan of spoil beside it. It never moves, is never saved and is nobody's food.
 *
 *  <p>The picture: the bank hole is the strip {@code burrow_mouth/bank_hole.png}, the ground hole with its spoil
 *  {@code burrow_mouth/ground_hole.png}; the synched {@code alt} flag picks the ground one, and it follows the face
 *  ({@link #setFace}: UP is the ground). The quad is one block, texel for texel with the block it lies on.
 *
 *  <p>The decal ends when its owner does. Every {@link FlatSprite#CHECK_EVERY} ticks it asks whether the owner is still there
 *  and within {@link #KEEP_RADIUS} blocks; if not it is discarded at once (no leaving frames), so no hole is left on a bank
 *  whose bird is gone. A decal that was never bound to an owner is gone at its first check. */
public class BurrowMouth extends FlatSprite {
    /** The farthest the owner may be, blocks. */
    public static final double KEEP_RADIUS=64;
    /** How far outside the block face the decal's point is put, so its light reads the air block and not the bank. */
    public static final double OUT=.002;

    // The owner is server-only and can be outside the client's tracking range.
    private static final EntityDataAccessor<Boolean> BADGER_SETT=
            SynchedEntityData.defineId(BurrowMouth.class,EntityDataSerializers.BOOLEAN);
    private UUID owner;

    public BurrowMouth(EntityType<? extends BurrowMouth> type,Level level) {
        super(type,level);
        setAlt(true);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(BADGER_SETT,false);
    }

    public boolean isBadgerSett() {return entityData.get(BADGER_SETT);}

    // ---------------------------------------------------------------- the pure rules (a test calls these)

    /** Whether the decal stays: the owner exists and is within {@link #KEEP_RADIUS}. */
    public static boolean keeps(boolean ownerPresent,double distanceSq) {return ownerPresent&&distanceSq<KEEP_RADIUS*KEEP_RADIUS;}

    /** The point on the {@code face} of the block {@code solid} where a mouth is centred (a hair outside the surface). */
    public static Vec3 surfacePoint(BlockPos solid,Direction face) {
        return new Vec3(solid.getX()+.5+face.getStepX()*(.5+OUT),solid.getY()+.5+face.getStepY()*(.5+OUT),solid.getZ()+.5+face.getStepZ()*(.5+OUT));
    }

    // ---------------------------------------------------------------- the owner

    public UUID owner() {return owner;}
    /** Binds the decal to its owner and puts it on {@code face} of {@code solid}: a bank face, or UP for the ground. */
    public void bind(UUID owner,BlockPos solid,Direction face) {
        this.owner=owner;
        entityData.set(BADGER_SETT,ownerEntity() instanceof Badger);
        setFace(face);
        setPos(surfacePoint(solid,face));
    }
    /** The ground hole (with the spoil) on UP, the bank hole on a wall. */
    @Override public void setFace(Direction face) {
        super.setFace(face);
        setAlt(face==Direction.UP);
    }

    /** A seam: the owner entity, or null when it is gone or not loaded. */
    protected Entity ownerEntity() {
        return owner!=null&&level() instanceof ServerLevel server?server.getEntity(owner):null;
    }
    @Override protected int leaveTicks() {return 0;}

    @Override protected void periodic() {
        Entity entity=ownerEntity();
        boolean present=entity!=null&&entity.isAlive()&&(!(entity instanceof Meerkat m)||m.ownsEntrance(this));
        if(!keeps(present,present?entity.distanceToSqr(this):0)) leave();
    }

    /** A hole is not a meal. */
    @Override public boolean takeableBy(PathfinderMob hunter) {return false;}
}
