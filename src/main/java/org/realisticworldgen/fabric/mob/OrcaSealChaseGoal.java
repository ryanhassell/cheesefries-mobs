package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import org.realisticworldgen.fabric.fauna.FoodWeb;
import org.realisticworldgen.fabric.fauna.GreySeal;

import java.util.EnumSet;
import java.util.function.Supplier;

/** BIG FAUNA BF-B4 (1.0, 1.5). THE ORCA'S SEAL CHASE: a hungry orca that sees a grey seal in open water runs it down; it takes ONE seal
 *  and is then sated for a day. A seal that reaches the shallows, a rock or a floe is out of its reach and the chase is given up.
 *
 *  <h2>The rules, pure</h2>
 *  <ul>
 *  <li>{@link #hunts}: it must be hungry ({@link #HUNGRY}) AND past its satiety stamp ({@link #satedUntil}): one seal feeds an orca for
 *      {@link #SATED} ticks (a game day) whatever its belly says, and a chase that came to nothing rests {@link #GIVE_UP_REST} ticks.</li>
 *  <li>{@link #fair}: the seal must pass {@link WildPrey#ok}: an orca never takes a seal that wears a name tag, is leashed or is somebody's.</li>
 *  <li>{@link #reachable}: only a seal swimming in water {@link #DEEP} or more deep. The shallows are the seal's refuge
 *      ({@link RefugeGoal}); an orca does not follow into them.</li>
 *  </ul>
 *
 *  <h2>Cheap</h2>
 *  Asleep it does nothing but a clock read; awake and hungry it makes ONE box query of {@link #LOOK_RANGE} blocks every
 *  {@link #LOOK_EVERY} ticks. Check the short water column before steering and recheck sight on the bite. */
public final class OrcaSealChaseGoal extends Goal {
    /** The hunger (0 to 1) from which a pod goes for a seal. */
    public static final float HUNGRY=.35F;
    /** Ticks an orca is off seals after one: a game day. */
    public static final long SATED=24000L;
    /** Ticks it rests after a chase it gave up. */
    public static final long GIVE_UP_REST=2400L;
    /** How long a chase may run, the reach at which the seal is taken (blocks), and the water under a seal that is open sea. */
    public static final int CHASE_MAX=500,DEEP=2;
    public static final double TAKE=2.6;
    public static final int LOOK_EVERY=40,CHECK_EVERY=10;
    public static final double LOOK_RANGE=26;

    private final PathfinderMob mob;
    private final Supplier<Mind> mind;
    private final double speed;
    private long satedUntil;
    private LivingEntity quarry;
    private int chased,lookIn;
    private boolean ordered;
    private double orderX,orderY,orderZ;

    public OrcaSealChaseGoal(PathfinderMob orca,Supplier<Mind> mind,double speed) {
        this.mob=orca;this.mind=mind;this.speed=speed;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    // ---------------------------------------------------------------- the pure rules

    /** Whether it goes for a seal now: hungry, and past the stamp a seal (or a failed chase) left. */
    public static boolean hunts(float hunger,long now,long satedUntil) {return hunger>=HUNGRY&&now>=satedUntil;}
    /** The stamp after a seal is eaten. */
    public static long satedUntil(long now) {return now+SATED;}
    /** The stamp after a chase is given up. */
    public static long restUntil(long now) {return now+GIVE_UP_REST;}
    /** The stamp after the strike: a kill sates it for a day, a seal that lived rests it only {@link #GIVE_UP_REST}. */
    public static long stampAfter(boolean killed,long now) {return killed?satedUntil(now):restUntil(now);}
    /** Whether the seal is fair prey: a wild one. */
    public static boolean fair(LivingEntity seal) {return seal instanceof GreySeal&&seal.isAlive()&&WildPrey.ok(seal);}
    /** Whether the seal is in water an orca can follow into: swimming, over at least {@link #DEEP} blocks of water. */
    public static boolean reachable(boolean swimming,int waterDepth) {return swimming&&waterDepth>=DEEP;}

    // ---------------------------------------------------------------- the goal

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!mob.isInWater()||mob.isBaby()) return false;
        long now=mob.level().getGameTime();
        if(!hunts(mind.get().hunger(),now,satedUntil)) return false;
        if(--lookIn>0) return false;
        lookIn=LOOK_EVERY;
        LivingEntity best=null;double bestD=Double.MAX_VALUE;
        for(var seal:mob.level().getEntitiesOfClass(GreySeal.class,mob.getBoundingBox().inflate(LOOK_RANGE),s->fair(s))) {
            if(!reachable(seal.isInWater(),depthUnder(seal))) continue;
            double d=mob.distanceToSqr(seal);
            if(d<bestD&&d<=LOOK_RANGE*LOOK_RANGE&&mob.hasLineOfSight(seal)) {bestD=d;best=seal;}
        }
        quarry=best;
        return quarry!=null;
    }
    @Override public boolean canContinueToUse() {return pursuing()&&chased<CHASE_MAX;}
    @Override public void start() {chased=0;}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void tick() {
        if(quarry==null) return;
        chased++;
        long now=mob.level().getGameTime();
        double distance=mob.distanceToSqr(quarry);
        // The seal may reach a beach or get a name tag between the selector's check
        // and this bite. Check sight at contact too, so it can escape behind a floe.
        if(!mob.isInWater()||mob.isBaby()||quarry.level()!=mob.level()||!fair(quarry)
                ||!reachable(quarry.isInWater(),depthUnder(quarry))
                ||(distance<=TAKE*TAKE||chased%CHECK_EVERY==0)&&!mob.hasLineOfSight(quarry)) {
            satedUntil=restUntil(now);release();return;
        }
        mob.getLookControl().setLookAt(quarry,30,30);
        if(distance<=TAKE*TAKE&&mob.level() instanceof ServerLevel server) {
            quarry.hurtServer(server,server.damageSources().mobAttack(mob),1000F);
            if(!quarry.isAlive()) {
                FoodWeb.ate(FoodWeb.id(mob),FoodWeb.id(quarry));
                mind.get().ate(quarry.blockPosition());
            }
            satedUntil=stampAfter(!quarry.isAlive(),now);
            release();
            return;
        }
        // Cut across a swimming seal's course. Limit the lead to two blocks and
        // aim at the seal instead if its projected course crosses the bank.
        var velocity=quarry.getDeltaMovement();
        double lead=Math.min(8,2/Math.max(.001,velocity.horizontalDistance()));
        double x=quarry.getX()+velocity.x*lead,z=quarry.getZ()+velocity.z*lead;
        var intercept=BlockPos.containing(x,quarry.getY(),z);
        if(!mob.level().hasChunk(intercept.getX()>>4,intercept.getZ()>>4)
                ||!mob.level().getFluidState(intercept).is(FluidTags.WATER)
                ||!mob.level().getFluidState(intercept.below()).is(FluidTags.WATER)) {
            x=quarry.getX();z=quarry.getZ();
        }
        orderX=x;orderY=quarry.getY();orderZ=z;ordered=true;
        mob.getMoveControl().setWantedPosition(orderX,orderY,orderZ,speed);
    }
    private void release() {
        quarry=null;
        // SwimControl keeps steering after navigation.stop(). Never erase a newer breath or combat order.
        var move=mob.getMoveControl();
        if(ordered&&move.hasWanted()&&move.getSpeedModifier()==speed&&move.getWantedX()==orderX
                &&move.getWantedY()==orderY&&move.getWantedZ()==orderZ)
            move.setWantedPosition(mob.getX(),mob.getY(),mob.getZ(),0);
        ordered=false;
    }
    @Override public void stop() {
        if(quarry!=null&&chased>=CHASE_MAX) satedUntil=restUntil(mob.level().getGameTime());
        release();mob.getNavigation().stop();
    }
    /** Blocks of water in the column under the animal, up to {@link #DEEP} plus one (the reach test needs no more). */
    private int depthUnder(LivingEntity e) {
        if(!e.level().hasChunkAt(e.blockPosition())) return 0;
        int depth=0;
        var cursor=new BlockPos.MutableBlockPos(e.getBlockX(),e.getBlockY(),e.getBlockZ());
        while(depth<=DEEP&&e.level().getFluidState(cursor).is(FluidTags.WATER)) {depth++;cursor.move(0,-1,0);}
        return depth;
    }
    /** The stamp before which it takes no seal (a test reads it). */
    public long satedUntil() {return satedUntil;}
    public void restore(long until) {
        satedUntil=Math.min(until,satedUntil(mob.level().getGameTime()));
    }
    public boolean pursuing() {return quarry!=null&&quarry.isAlive();}
}
