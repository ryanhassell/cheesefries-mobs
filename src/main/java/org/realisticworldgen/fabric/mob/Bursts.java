package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;

/** R306. MOVEMENT IN BURSTS: run, stop, flick, run.
 *
 *  A small prey animal crossing open ground does not walk. It dashes a few body lengths, stops dead and looks, and dashes
 *  again, because a moving animal is seen and a still one is not, and the stops are when it checks. That rhythm is the
 *  single thing that makes a squirrel read as a squirrel from across a clearing -- far more than its tail -- and a rat, a
 *  vole or a lizard is the same rhythm at another setting, so it is here and not in the squirrel.
 *
 *  It rides on the navigation the animal already has rather than beside it. A path is asked for ONCE, when the animal is
 *  told where to go; a stop is the same path with its speed turned down to nothing, and a dash is the speed turned back
 *  up. So a burst of ten stops costs one path and not ten, and the animal stops exactly where it was on its way rather
 *  than being sent a fresh route every time it moves.
 *
 *  {@link #frozen()} is what a model reads to draw the stop -- the sit-up, the look, the tail flicked over the back. */
public final class Bursts {
    private final PathfinderMob mob;
    /** How long a dash lasts and how long a stop lasts, in ticks: the shortest and the most added to it. */
    private final int dashLeast,dashSpread,stopLeast,stopSpread;
    private BlockPos target;
    private double speed;
    private int accuracy;
    private boolean frozen;
    private int timer;

    public Bursts(PathfinderMob mob,int dashLeast,int dashSpread,int stopLeast,int stopSpread) {
        this.mob=mob;this.dashLeast=dashLeast;this.dashSpread=dashSpread;this.stopLeast=stopLeast;this.stopSpread=stopSpread;
    }

    /** Set off for a place at a speed, in bursts. Returns whether a path there exists. */
    public boolean go(BlockPos to,double speed) {
        return go(to,speed,1);
    }
    /** Use zero for work that requires standing in the destination cell. Keep it on a retry. */
    public boolean go(BlockPos to,double speed,int accuracy) {
        this.speed=speed;
        this.accuracy=accuracy;
        if(!navigate(to,speed)) {target=null;return false;}
        target=to;frozen=false;timer=dashLeast+mob.getRandom().nextInt(dashSpread+1);
        return true;
    }
    private boolean navigate(BlockPos to,double speed) {
        return accuracy==1?mob.getNavigation().moveTo(to.getX()+.5,to.getY(),to.getZ()+.5,speed)
                :mob.getNavigation().moveTo(to.getX()+.5,to.getY(),to.getZ()+.5,accuracy,speed);
    }
    /** Stop going anywhere. */
    public void stop() {target=null;frozen=false;mob.getNavigation().stop();}
    public boolean going() {return target!=null;}
    public BlockPos target() {return target;}
    /** Whether it is in one of its stops. */
    public boolean frozen() {return target!=null&&frozen;}
    /** Whether it has got there, or its path has run out. */
    public boolean done() {return target==null||!frozen&&mob.getNavigation().isDone();}

    /** One tick of it. A frightened animal passes a SHORTER stop: it still stops -- a squirrel running for a tree still
     *  checks -- but it does not sit and look. */
    public void tick(boolean hurried) {
        if(target==null) return;
        if(--timer>0) return;
        frozen=!frozen;
        if(frozen) {
            mob.getNavigation().setSpeedModifier(0);
            timer=(hurried?stopLeast/3:stopLeast)+mob.getRandom().nextInt((hurried?stopSpread/3:stopSpread)+1);
        } else {
            mob.getNavigation().setSpeedModifier(hurried?speed*1.35:speed);
            timer=dashLeast+mob.getRandom().nextInt(dashSpread+1);
            // A path that ran out while it was sitting still is asked for again, once.
            if(mob.getNavigation().isDone()) {
                if(!navigate(target,hurried?speed*1.35:speed)) target=null;
            }
        }
    }
}
