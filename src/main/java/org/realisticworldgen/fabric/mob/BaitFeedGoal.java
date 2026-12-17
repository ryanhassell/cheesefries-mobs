package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import org.realisticworldgen.fabric.fauna.FoodWeb;

import java.util.EnumSet;

/** BN-1. A FISH-EATER THAT WORKS A BAIT BALL WITHOUT BEING AN ORCA: the vanilla dolphin (temperate and warm seas) and the
 *  Adelie penguin (cold seas), which {@link org.realisticworldgen.fabric.Baitballs} brings in to the ball and gives this
 *  goal on the spot (no mixin: {@code Mob#getGoalSelector} is public). The seabirds that used to do this are gone.
 *
 *  <ul>
 *  <li>FOUND THE CHEAP WAY: the short list of live shoals, once per {@link MobBehaviour#SEARCH_EVERY} ticks, no box query.</li>
 *  <li>LOOSE TARGETS: every pass is a fresh random point INSIDE the ball (never the centre, never the same block twice),
 *      so a handful of hunters spread through the ball instead of stacking on one block.</li>
 *  <li>TAKES THROUGH THE FOOD WEB: a hunter takes only what {@link FoodWeb#allowsFor} lists for it, one fish per
 *      {@link #PASS} ticks within {@link #REACH} of its mouth.</li>
 *  <li>SATIATES: after {@link #FILL} fish it is full and leaves that ball alone.</li></ul> */
public class BaitFeedGoal extends Goal {
    /** How far a hunter hears a ball, and how many fish make one worth coming to. */
    public static final double DRAW=112;
    public static final int SHOAL=Shoal.END+2;
    /** Ticks between two passes (a new point in the ball and one mouthful), the reach of a mouthful, and the fish that fill it. */
    public static final int PASS=30,FILL=5;
    public static final double REACH=2.6;

    private final Mob mob;
    private final String hunterId;
    private final double speed;
    /** Swimmers on a move control are steered by wanted positions; the penguin swims along a path it plans itself. */
    private final boolean navigate;
    private Shoal shoal;
    private long done=Long.MIN_VALUE;
    private int search,ticks,fed;

    public BaitFeedGoal(Mob mob,String hunterId,double speed,boolean navigate) {
        this.mob=mob;this.hunterId=hunterId;this.speed=speed;this.navigate=navigate;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    public Shoal shoal() {return shoal;}
    public int fed() {return fed;}

    /** Pure: a point inside a ball of {@code radius} around the centre, uniform in the volume, from three uniform draws. */
    public static double[] inside(double radius,double u,double v,double w) {
        double cosT=1-2*u,sinT=Math.sqrt(Math.max(0,1-cosT*cosT)),phi=v*Math.PI*2,r=radius*Math.cbrt(w);
        return new double[]{r*sinT*Math.cos(phi),r*cosT,r*sinT*Math.sin(phi)};
    }

    @Override public boolean canUse() {
        if(!mob.isAlive()||!mob.isInWater()) return false;
        if(--search>0) return false;
        search=MobBehaviour.SEARCH_EVERY;
        var found=Shoal.nearest(mob.level(),mob.getX(),mob.getY(),mob.getZ(),DRAW,SHOAL);
        if(found==null||found.key()==done) return false;
        shoal=found;
        return true;
    }
    @Override public boolean canContinueToUse() {
        return shoal!=null&&!shoal.over()&&shoal.size()>=Shoal.END&&fed<FILL&&mob.isInWater();
    }
    @Override public void start() {ticks=0;fed=0;}
    @Override public void stop() {
        if(shoal!=null&&fed>=FILL) done=shoal.key();
        shoal=null;
        if(navigate) mob.getNavigation().stop();
    }
    @Override public boolean requiresUpdateEveryTick() {return false;}

    @Override public void tick() {
        if(shoal==null) return;
        if(ticks++%PASS==0) {
            // A FRESH POINT IN THE BALL EVERY PASS. The radius is the ball's own, so a big ball is a big target.
            var r=mob.getRandom();
            var p=inside(Math.max(1.0,shoal.radius())*.85,r.nextDouble(),r.nextDouble(),r.nextDouble());
            double tx=shoal.x()+p[0],ty=shoal.y()+p[1],tz=shoal.z()+p[2];
            if(navigate) mob.getNavigation().moveTo(tx,ty,tz,speed);
            else mob.getMoveControl().setWantedPosition(tx,ty,tz,speed);
            mob.getLookControl().setLookAt(shoal.x(),shoal.y(),shoal.z());
            if(ticks>1&&!shoal.fish().isEmpty()) {
                if(FoodWeb.allowsFor(hunterId,shoal.fish().get(0))
                        &&shoal.take(mob,mob.getX(),mob.getEyeY(),mob.getZ(),REACH,1)>0) fed++;
            }
        }
    }
}
