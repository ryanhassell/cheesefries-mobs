package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A short position history for one diver. No entity reference survives the observation. */
final class OctopusVisitor {
    private Vec3 last;
    private int sampled;
    private int still=-1;

    boolean seen(int tick) {return sampled==tick;}
    boolean quiet() {return still>=0;}
    boolean ready(double range) {return Octopus.curious(range,still);}

    double observe(int now,Vec3 at,double firstSpeed,boolean canWait) {
        int elapsed=now-sampled;
        boolean continuous=last!=null&&elapsed>0&&elapsed<=Octopus.LOOK_EVERY;
        double speed=continuous?at.distanceTo(last)/elapsed:firstSpeed;
        if(!canWait||speed>=.05)still=-1;
        else if(!continuous||still<0)still=0;
        else still=Math.min(Octopus.CURIOUS_STILL,still+elapsed);
        sampled=now;
        last=at;
        return speed;
    }

    // Back away gently while the arm folds, at most one body length over 30 ticks.
    static Vec3 retreat(LevelReader sea,Vec3 feet,AABB body,Vec3 visitor,int age) {
        double t=2.0*age/Octopus.REACH_TICKS-1;
        if(t<=0||t>=1||body.getXsize()>.81||body.getZsize()>.81||body.getYsize()>.51)return Vec3.ZERO;
        var away=feet.subtract(visitor).multiply(1,0,1).normalize();
        var step=away.scale(Octopus.WANDER_SPEED*4*t*(1-t));
        double floor=OctopusPounce.bed(sea,feet);
        if(!Double.isFinite(floor)||OctopusPounce.bed(sea,feet.add(step))!=floor
                ||!OctopusPounce.wet(sea,body.expandTowards(step)))return Vec3.ZERO;
        return step;
    }
}
