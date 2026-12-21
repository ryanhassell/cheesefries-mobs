package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import org.realisticworldgen.fabric.Beaver;
import org.realisticworldgen.fabric.BeaverLodgeBlockEntity;
import org.realisticworldgen.fabric.RiverObservation;

/** GOING HOME, AND GOING IN: what a bee does at its hive, for any animal that lives in a block that keeps it.
 *
 *  A {@link Housing} is a block entity that holds animals the way a beehive holds bees -- the animal is taken out of the
 *  world while it is in, and put back beside the house when it comes out. This goal is the half of that the animal
 *  does: when it wants to be home it walks or swims to the house's door, and at the door it goes in. What "wants to be
 *  home" means is the animal's own ({@link Housed#homing}): a beaver's day, a fright, a rest between loads.
 *
 *  <h2>Cheap</h2>
 *  It thinks on a countdown, never on {@code tickCount % n} (the goal selector asks on alternate ticks, so a modulo of
 *  an even number never comes round for half the animals in a world), and the house is asked for its door once, when
 *  the goal starts. An animal that cannot reach its door in {@link #GIVE_UP} ticks stops trying for a while. */
public final class HomeGoal extends Goal {
    /** A block entity that keeps animals in it: whether there is room, where an animal goes to go in, and taking it. */
    public interface Housing {
        boolean room();
        /** Where an animal stands to go in: a block beside the house it can reach. Null if there is none. */
        BlockPos door(Level level);
        /** Takes the animal in, out of the world. Returns whether it went. */
        boolean take(Mob mob);
        /** RL-19b. Whether this animal may go in now (a re-entry cooldown): a goal does not walk to a door it cannot use. */
        default boolean admits(Mob mob) {return true;}
        /** RL-19b. How many ticks the animal sinks toward the door's mouth before the hand-over; 0 goes in at once, as an
         *  otter goes into a holt. A lodge with an entrance block dives. */
        default int dives(Level level) {return 0;}
    }
    /** An animal with a house. */
    public interface Housed {
        /** The house's block, or null for an animal with none. */
        BlockPos home();
        /** Whether the door search can run without waiting for terrain beyond the house. */
        default boolean homeReady(BlockPos house) {return true;}
        /** Whether it wants to be home now. */
        boolean homing();
        /** Whether it is going home at a run. */
        boolean hurried();
        /** Whether it has gone into its house: out of the world, and not dead. A smoke that watches animals reads it. */
        boolean housed();
    }

    /** How near its door counts as there, how often it thinks about home, and how long it tries to reach it. */
    public static final double AT=1.6;
    public static final int THINK_EVERY=20,GIVE_UP=600,REST_AFTER=400;
    /** RL-19b. The dive: the hand-over waits at most this many ticks while the animal sinks at {@link #SINK} a tick toward
     *  the mouth, and the server shows {@link #BUBBLES} bubbles and {@link #SPLASHES} splashes with the splash sound. */
    public static final int DIVE_MOST=10,BUBBLES=6,SPLASHES=4;
    public static final double SINK=-.08,DIVE_DRIFT=.04;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final Housed housed;
    private final double speed,hurry;
    private BlockPos door,house;
    private int think,walking,repath,cooldown,diveFor=-1,sunk;
    private static final net.minecraft.resources.Identifier DIVE=RiverObservation.id("beaver_dive");
    private List<UUID> watchers=List.of();
    private int splashTick;
    private double splashY;

    public HomeGoal(PathfinderMob mob,MobBehaviour.Busy busy,Housed housed,double speed,double hurry) {
        this.mob=mob;this.busy=busy;this.housed=housed;this.speed=speed;this.hurry=hurry;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()) return false;
        if(cooldown>0) {cooldown--;return false;}
        if(--think>0) return false;
        think=THINK_EVERY;
        if(!housed.homing()) return false;
        var at=housed.home();
        if(at==null||!housed.homeReady(at)||!(mob.level().getBlockEntity(at) instanceof Housing home)
                ||!home.room()||!home.admits(mob)) return false;
        door=home.door(mob.level());
        house=at;
        return door!=null;
    }
    @Override public boolean canContinueToUse() {
        return door!=null&&walking<GIVE_UP&&housed.homing()&&housed.homeReady(house)
                &&mob.level().getBlockEntity(house) instanceof Housing home&&home.room()&&home.admits(mob);
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        walking=0;repath=0;diveFor=-1;sunk=0;
        watchers=List.of();
        busy.setDoing(MobBehaviour.Doing.IDLE);
        go();
    }
    @Override public void stop() {
        if(walking>=GIVE_UP) cooldown=REST_AFTER;
        door=null;house=null;
        watchers=List.of();
        mob.getNavigation().stop();
    }
    @Override public void tick() {
        if(door==null) return;
        if(!housed.homeReady(house)) {stop();return;}
        walking++;
        mob.getLookControl().setLookAt(door.getX()+.5,door.getY()+.5,door.getZ()+.5);
        double dx=mob.getX()-(door.getX()+.5),dz=mob.getZ()-(door.getZ()+.5),dy=mob.getY()-door.getY();
        if(dx*dx+dz*dz<AT*AT&&Math.abs(dy)<2) {
            if(!(mob.level().getBlockEntity(house) instanceof Housing home)) return;
            if(diveFor<0) diveFor=home.dives(mob.level());
            if(diveFor>0&&!diveDone(sunk,mob.getY(),door.getY(),diveFor)) {
                dive(house);
                return;
            }
            // A blocked door or an interrupted dive never earns credit. take removes the
            // animal, so keep the witnesses of the splash rather than looking for it later.
            var viewers=watchers;
            boolean dipped=!viewers.isEmpty()&&home instanceof BeaverLodgeBlockEntity&&mob.isInWater()
                    &&completedDive(sunk,mob.tickCount-splashTick,splashY-mob.getY());
            if(home.take(mob)) {
                door=null;
                watchers=List.of();
                if(dipped&&mob.level() instanceof ServerLevel level) RiverObservation.finish(level,mob,DIVE,viewers);
                return;
            }
        }
        if(--repath<=0&&mob.getNavigation().isDone()) go();
    }
    /** RL-19b. Whether the dive is over and the hand-over may come: the time is up, or the animal has sunk to the mouth. Pure. */
    public static boolean diveDone(int sunk,double y,int doorY,int most) {
        return sunk>=Math.min(most,DIVE_MOST)||y<=doorY+.3;
    }
    static boolean completedDive(int sunk,int elapsed,double descent) {
        return sunk>0&&elapsed>0&&elapsed<=DIVE_MOST+1&&descent>.03;
    }
    /** One tick of the dive: sink toward the mouth, and on the first tick the bubbles, the splash and its sound. */
    private void dive(BlockPos house) {
        if(sunk==0&&mob.level() instanceof ServerLevel level) {
            if(mob instanceof Beaver) {
                splashTick=mob.tickCount;
                splashY=mob.getY();
                watchers=RiverObservation.witnesses(level,mob);
            }
            level.sendParticles(ParticleTypes.BUBBLE,mob.getX(),mob.getY()+.4,mob.getZ(),BUBBLES,.2,.2,.2,.02);
            level.sendParticles(ParticleTypes.SPLASH,mob.getX(),mob.getY()+.5,mob.getZ(),SPLASHES,.25,.1,.25,.1);
            level.playSound(null,mob.blockPosition(),SoundEvents.PLAYER_SPLASH,SoundSource.NEUTRAL,.35F,1.3F);
        }
        sunk++;
        mob.getNavigation().stop();
        double dx=house.getX()+.5-mob.getX(),dz=house.getZ()+.5-mob.getZ(),len=Math.max(1e-4,Math.hypot(dx,dz));
        mob.setDeltaMovement(dx/len*DIVE_DRIFT,SINK,dz/len*DIVE_DRIFT);
    }
    private void go() {
        repath=THINK_EVERY;
        mob.getNavigation().moveTo(door.getX()+.5,door.getY(),door.getZ()+.5,housed.hurried()?hurry:speed);
    }
}
