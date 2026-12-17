package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.function.Predicate;

/** VU-F2. DRUM, THEN RUN HOME: what a woodrat does about a thing it fears. It stops, faces it, and thumps its hind feet for
 *  {@link #DRUM_FOR} ticks (the animal's {@link Alarmed#alert} state drives the model's drum pose and {@code beat} plays the
 *  thump), then runs for its home spot and stays there alert until the thing has gone; a quarter of a minute of calm follows.
 *
 *  <h2>Cheap</h2>
 *  One box query every {@link #LOOK_EVERY} ticks while at ease (a countdown); nothing at all while drumming or running beyond
 *  steering. The fear is the animal's predicate, so this compiles without the animals it fears (the Smoldered and Embered are
 *  named by type id). */
public final class DrumFleeGoal extends Goal {
    public static final int LOOK_EVERY=10,DRUM_FOR=30,BEAT_EVERY=5,FLEE_FOR=200,CALM=300;
    public static final double REACH=8;

    /** What the animal gives the goal. */
    public interface Alarmed {
        void alert(boolean on);
        /** One thump of a hind foot (sound, particles). */
        void beat();
        BlockPos home();
    }

    private final PathfinderMob mob;
    private final Alarmed who;
    private final Predicate<Entity> feared;
    private final double reach,speed;
    private Entity threat;
    private int look,timer,calm;
    private Vec3 refuge;

    public DrumFleeGoal(PathfinderMob mob,Alarmed who,Predicate<Entity> feared,double reach,double speed) {
        this.mob=mob;this.who=who;this.feared=feared;this.reach=reach;this.speed=speed;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.JUMP,Goal.Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()) return false;
        if(calm>0) {calm--;return false;}
        if(--look>0) return false;
        look=LOOK_EVERY;
        threat=MobBehaviour.nearest(mob,reach,e->e.isAlive()&&feared.test(e));
        return threat!=null;
    }
    @Override public boolean canContinueToUse() {
        if(timer<DRUM_FOR) return true;
        if(timer>=FLEE_FOR||refuge==null) return false;
        return mob.position().distanceTo(refuge)>2;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        timer=0;refuge=null;
        who.alert(true);
        mob.getNavigation().stop();
    }
    @Override public void stop() {
        who.alert(false);threat=null;refuge=null;calm=CALM;
        mob.getNavigation().stop();
    }
    @Override public void tick() {
        timer++;
        if(timer<=DRUM_FOR) {
            if(threat!=null&&threat.isAlive()) mob.getLookControl().setLookAt(threat,60,60);
            if(timer%BEAT_EVERY==0) who.beat();
            if(timer==DRUM_FOR) {
                who.alert(false);
                refuge=where();
                mob.getNavigation().moveTo(refuge.x,refuge.y,refuge.z,speed);
            }
            return;
        }
        if(mob.getNavigation().isDone()&&refuge!=null) mob.getNavigation().moveTo(refuge.x,refuge.y,refuge.z,speed);
    }
    /** Home, or with none straight away from the thing. */
    private Vec3 where() {
        var home=who.home();
        if(home!=null) return Vec3.atBottomCenterOf(home);
        var from=threat!=null?threat.position():mob.position();
        var away=mob.position().subtract(from).normalize().scale(10);
        return mob.position().add(away.x,0,away.z);
    }
}
