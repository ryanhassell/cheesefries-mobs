package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static org.realisticworldgen.fabric.fauna.SeahorseRules.*;

/** SF2-27. One short-lived invitation for the two MOVE goals. Both cross to
 * opposite edges of the same circle before either starts its bright turn. */
final class SeahorseDance {
    static abstract class Dancer extends Goal {
        private SeahorseDance dance;
        Dancer() {setFlags(EnumSet.of(Flag.MOVE));}
        abstract Vec3 feet();
        abstract boolean calm(LevelReader sea);
        abstract long clock();
        abstract void swim(Vec3 motion,int brightTicksLeft);
        abstract void release();

        final boolean invited() {return dance!=null;}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {return invited();}
        @Override public void tick() {if(invited())dance.tick(this,clock());}
        @Override public void stop() {if(invited())dance.stop();}
    }

    private final Dancer a,b;
    private final LevelReader sea;
    private final long invited;
    private final Vec3 center,axis;
    private long seenA=-1,seenB=-1,lastFrame=-1,start=-1;
    private Vec3 expectedA,expectedB;
    private boolean ended;

    private SeahorseDance(LevelReader sea,Dancer a,Dancer b,long now) {
        this.sea=sea;
        this.a=a;
        this.b=b;
        invited=now;
        expectedA=a.feet();
        expectedB=b.feet();
        center=expectedA.lerp(expectedB,.5);
        var line=expectedA.subtract(expectedB).multiply(1,0,1);
        axis=line.horizontalDistanceSqr()<.0001?new Vec3(1,0,0):line.normalize();
    }

    static SeahorseDance invite(LevelReader sea,Dancer a,Dancer b,long now) {
        if(a==b||a.invited()||b.invited()||!a.calm(sea)||!b.calm(sea)
                ||a.feet().distanceToSqr(b.feet())>GREET_RANGE*GREET_RANGE)return null;
        var pair=new SeahorseDance(sea,a,b,now);
        if(sweep(a.feet(),a.feet()).intersects(sweep(b.feet(),b.feet())))return null;
        // Preflight the turn and the two short approaches before either leaves its blade.
        var edge=new Vec3(CIRCLE_RADIUS,0,CIRCLE_RADIUS);
        var radius=pair.axis.scale(CIRCLE_RADIUS);
        if(!pair.clear(sweep(pair.center.subtract(edge),pair.center.add(edge)))
                ||!pair.clear(sweep(a.feet(),pair.center.add(radius)))
                ||!pair.clear(sweep(b.feet(),pair.center.subtract(radius))))return null;
        a.dance=b.dance=pair;
        return pair;
    }

    // The adult's .30 x .85 box with a little clearance. Never acquire a chunk.
    private static AABB sweep(Vec3 from,Vec3 to) {
        return new AABB(from,to).inflate(.17,0,.17).expandTowards(0,.90,0);
    }
    private boolean clear(AABB box) {
        for(var p:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),
                BlockPos.containing(box.maxX,box.maxY,box.maxZ))) {
            if(!sea.hasChunkAt(p))return false;
            var state=sea.getBlockState(p);
            if(state.is(Blocks.WATER)?!state.getFluidState().isSource():!SeahorseRules.holdable(state))return false;
        }
        return true;
    }

    void stop() {
        if(ended)return;
        ended=true;
        a.dance=b.dance=null;
        a.release();
        b.release();
    }

    // Called by both goals. Plan both motions once, before either travels. Wait
    // for the next whole tick after the second goal acquires MOVE.
    void tick(Dancer caller,long now) {
        if(ended)return;
        if(!a.calm(sea)||!b.calm(sea)) {stop();return;}
        boolean waiting=seenA<0||seenB<0;
        if(!waiting&&Math.min(seenA,seenB)<now-1) {stop();return;}
        if(caller==a)seenA=now;else seenB=now;
        if(waiting) {
            lastFrame=now;
            if(now-invited>=8)stop();
            return;
        }
        if(now<lastFrame) {stop();return;}
        if(lastFrame==now)return;
        lastFrame=now;
        var first=a.feet();
        var second=b.feet();
        if(first.distanceToSqr(expectedA)>.12*.12||second.distanceToSqr(expectedB)>.12*.12
                ||first.distanceToSqr(second)>GREET_RANGE*GREET_RANGE) {stop();return;}

        var radius=axis.scale(CIRCLE_RADIUS);
        if(start<0) {
            if(now-invited>100) {stop();return;}
            if(first.distanceToSqr(center.add(radius))<.02*.02
                    &&second.distanceToSqr(center.subtract(radius))<.02*.02)start=now;
        }
        int left=0;
        if(start>=0) {
            long age=now-start;
            if(age>=GREET_TICKS) {stop();return;}
            left=GREET_TICKS-(int)age;
            var p=circlePoint(0,0,(int)age+1,false);
            radius=new Vec3(axis.x*p[0]-axis.z*p[1],0,axis.z*p[0]+axis.x*p[1]);
        }
        var da=step(first,center.add(radius));
        var db=step(second,center.subtract(radius));
        expectedA=first.add(da);
        expectedB=second.add(db);
        var port=sweep(first,expectedA);
        var starboard=sweep(second,expectedB);
        if(port.intersects(starboard)||!clear(port)||!clear(starboard)) {stop();return;}
        a.swim(da,left);
        b.swim(db,left);
    }

    private static Vec3 step(Vec3 from,Vec3 to) {
        var delta=to.subtract(from);
        return delta.lengthSqr()>SWIM_TOP*SWIM_TOP?delta.normalize().scale(SWIM_TOP):delta;
    }
}
