package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobBehaviour;

import java.util.UUID;

/** SMALL FAUNA 2.17 (SF-3). A pseudo-mob: a flat picture on the ground that animates and never moves. The earthworm is
 *  one and the lizard's dropped tail ({@link LizardTail}) is another; the ONE renderer for all of them is
 *  {@code client/FlatSpriteRenderer}.
 *
 *  It is an {@link Entity}, not a {@code LivingEntity} and not a {@code Mob}: no AI, no goals, no navigation, no
 *  attributes, no health, no gravity, no physics, zero velocity, and it is never saved (a reload clears them; whatever
 *  puts them down puts more). {@link #tick} deliberately does NOT call {@code Entity.tick()}: that is fire, fluids,
 *  portals, void damage and the rest, none of which a picture on the grass has, and every one of them is a way for the
 *  position to move. What it does is {@link #advance}: {@code age}, the {@link #periodic} check every
 *  {@link #CHECK_EVERY} ticks, and the leaving countdown.
 *
 *  A sprite ends in one of two ways. Its {@code life} runs out, or something decides it must go; either way it
 *  {@link #leave}s: {@code leaving} (synced) is set, the renderer draws the burrowing frames for {@link #leaveTicks},
 *  and the server discards it when they are done (at once when {@link #leaveTicks} is 0). It is also
 *  {@link MobBehaviour.Prey}: a hunter that asks {@link #takeableBy} gets a yes while it is alive and not leaving, and
 *  {@code taken} (the interface default) discards it.
 *
 *  BUDGET: the stock that puts sprites down caps them per player ({@link #NEAR_CAP} is the most of all kinds the
 *  client is asked to draw near one player), the tracking range is 32 blocks and the update interval 100 ticks (it never
 *  moves, so there are no position packets to speak of).
 *
 *  SMALL FAUNA 2 (SF2-5, 2.0.4 item 4) adds two things and changes nothing for the earthworm. {@link #face}: the surface the
 *  picture lies on, {@link Direction#UP} (the ground, the default and the only one the earthworm and the tail ever use) or a
 *  horizontal direction, the way a sprite on a wall looks out (a starfish on a rock face, a burrow mouth on a bank). And
 *  {@link #relocate}: ONE teleport with ONE position packet, for the sprites that do move a little (the mole crab along the
 *  swash); nothing calls it unless it says so, and {@link #advance} still pins the velocity to zero. */
public abstract class FlatSprite extends Entity implements MobBehaviour.Prey,SmallFauna {
    // Armed only on successful natural admission. No save or tracking data.
    int naturalWatch;
    @Override public void checkDespawn() {
        if(naturalWatch>0&&--naturalWatch==0) {
            naturalWatch=CHECK_EVERY;
            if(!stocked())VanillaWildlife.checkLightRange(this);
        }
    }

    private boolean stocked;
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}

    /** The check every this many ticks. */
    public static final int CHECK_EVERY=40;
    /** The most flat sprites of every kind drawn near one player: 16 earthworms (2.17) and 8 lizard tails. */
    public static final int NEAR_CAP=SmallFaunaBudget.WORMS+SmallFaunaBudget.LIZARD_TAILS;
    /** The default time a sprite takes to leave (the burrowing frames). */
    public static final int LEAVE_TICKS=40;

    private static final EntityDataAccessor<Boolean> ALT=SynchedEntityData.defineId(FlatSprite.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> LEAVING=SynchedEntityData.defineId(FlatSprite.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Direction> FACE=SynchedEntityData.defineId(FlatSprite.class,EntityDataSerializers.DIRECTION);
    /** How thick the pick box of a sprite on a wall is, blocks (a ground sprite keeps the type's own box). */
    public static final double WALL_THICKNESS=.06;

    private int age,leaveAge,relocations;
    /** Ticks it lasts before it leaves; negative for no limit (the check ends it). */
    protected int life=-1;

    protected FlatSprite(EntityType<?> type,Level level) {
        super(type,level);
        setNoGravity(true);
        noPhysics=true;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(ALT,false);
        data.define(LEAVING,false);
        data.define(FACE,Direction.UP);
    }

    // ---------------------------------------------------------------- face (SF2-5)

    /** The surface it lies on: {@link Direction#UP} (the ground) or the horizontal direction it looks out from a wall. */
    public Direction face() {return entityData.get(FACE);}
    /** Whether this face is a legal one for a sprite: the ground or a wall, never a ceiling. */
    public static boolean legalFace(Direction face) {return face!=null&&face!=Direction.DOWN;}
    /** Sets the face (and the pick box that goes with it). A ceiling is refused. */
    public void setFace(Direction face) {
        if(!legalFace(face)) throw new IllegalArgumentException("a sprite lies on the ground or a wall, not "+face);
        entityData.set(FACE,face);
        setBoundingBox(makeBoundingBox(position()));
    }
    /** True for a sprite on a wall. */
    public boolean onWall() {return face()!=Direction.UP;}

    /** The box of a sprite on the ground is the type's own; on a wall it is a {@link #WALL_THICKNESS} slab against the wall,
     *  as wide and as tall as the type is wide, so the picture can be clicked from the front. Pure from the face and position. */
    public static AABB wallBox(Vec3 pos,Direction face,double width) {
        double half=width/2,t=WALL_THICKNESS;
        double nx=face.getStepX(),nz=face.getStepZ();
        double cx=pos.x+nx*t/2,cz=pos.z+nz*t/2;
        double hx=nx!=0?t/2:half,hz=nz!=0?t/2:half;
        return new AABB(cx-hx,pos.y-half,cz-hz,cx+hx,pos.y+half,cz+hz);
    }
    @Override protected AABB makeBoundingBox(Vec3 pos) {
        // The constructor sets the position before the synched data exists.
        if(entityData==null||face()==Direction.UP) return super.makeBoundingBox(pos);
        return wallBox(pos,face(),getType().getDimensions().width());
    }

    // ---------------------------------------------------------------- relocate (SF2-5)

    /** Moves the sprite once, to {@code to}, and asks for ONE position packet: {@code needsSync} makes the server's tracker
     *  send the new position on its next tick (a teleport or a move, as the distance says) and then clears the flag, so the
     *  100-tick update that follows has nothing left to say. Server side only; refused (false) once it is leaving or gone.
     *  The earthworm and the lizard tail never call it. */
    public boolean relocate(Vec3 to) {
        if(isRemoved()||leaving()||level().isClientSide()) return false;
        setPos(to);
        setDeltaMovement(Vec3.ZERO);
        needsSync=true;
        relocations++;
        return true;
    }
    /** {@link #relocate(Vec3)} onto another surface too (a starfish walking round a corner). */
    public boolean relocate(Vec3 to,Direction newFace) {
        if(!legalFace(newFace)) return false;
        if(isRemoved()||leaving()||level().isClientSide()) return false;
        entityData.set(FACE,newFace);
        return relocate(to);
    }
    /** How many times it has been relocated: 0 for every sprite that does not move. */
    public int relocations() {return relocations;}

    /** The alternate texture (the earthworm's half-out-of-its-hole strip). */
    public boolean alt() {return entityData.get(ALT);}
    public void setAlt(boolean alt) {entityData.set(ALT,alt);}
    /** On its way out: the renderer draws the leaving frames. */
    public boolean leaving() {return entityData.get(LEAVING);}
    public int age() {return age;}
    /** Ticks since it began to leave (counted on both sides). */
    public int leaveAge() {return leaveAge;}
    /** How long the leaving frames last; 0 for none (it is simply gone). */
    protected int leaveTicks() {return LEAVE_TICKS;}
    /** What the server checks every {@link #CHECK_EVERY} ticks; call {@link #leave} when it fails. */
    protected void periodic() {}

    /** Per-sprite offset so a field of them does not wriggle in step, 0..765 ticks. Pure, from the UUID. */
    public static int phaseOf(UUID id) {return (int)(id.getLeastSignificantBits()&0xFF)*3;}
    /** Per-sprite lie, degrees 0..360, so they lie every way. Pure, from the UUID. */
    public static float yawOf(UUID id) {return (int)((id.getMostSignificantBits()>>>11)&0xFF)*360F/256F;}
    public int phase() {return phaseOf(getUUID());}
    public float lieYaw() {return yawOf(getUUID());}

    /** Starts leaving. Safe to call twice. */
    public void leave() {
        if(leaving()) return;
        if(leaveTicks()<=0) {discard();return;}
        entityData.set(LEAVING,true);
        leaveAge=0;
    }

    /** One tick, on the server or the client. Public so a test drives it without a level. */
    public final void advance(boolean server) {
        age++;
        if(!getDeltaMovement().equals(Vec3.ZERO)) setDeltaMovement(Vec3.ZERO);
        if(leaving()) {
            leaveAge++;
            if(server&&leaveAge>=leaveTicks()) discard();
            return;
        }
        if(!server) return;
        if(life>=0&&age>=life) {leave();return;}
        if(age%CHECK_EVERY==0) periodic();
    }

    @Override public void tick() {
        var level=level();
        advance(level!=null&&!level.isClientSide());
    }

    // ---------------------------------------------------------------- Prey

    @Override public boolean takeableBy(PathfinderMob hunter) {return isAlive()&&!leaving();}
    @Override public float worth() {return .05F;}

    // ---------------------------------------------------------------- an Entity that is only a picture

    /** A reload clears them. */
    @Override public boolean shouldBeSaved() {return false;}
    @Override protected void readAdditionalSaveData(ValueInput input) {}
    @Override protected void addAdditionalSaveData(ValueOutput output) {}
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {return false;}
    @Override public boolean isPickable() {return false;}
    @Override public boolean isPushable() {return false;}
    @Override public boolean canBeCollidedWith(Entity other) {return false;}
    @Override public boolean isAttackable() {return false;}
    @Override protected MovementEmission getMovementEmission() {return MovementEmission.NONE;}
}
