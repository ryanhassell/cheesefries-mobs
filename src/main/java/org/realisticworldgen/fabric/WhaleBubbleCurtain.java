package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.BlowGoal;
import org.realisticworldgen.fabric.mob.LungeGoal;

/** A brief exhalation on the last approach under a fish ball. The existing
 * lunge owns pursuit, packing the fish and the swallow. No search of our own. */
final class WhaleBubbleCurtain {
    static final int LENGTH=34,REST=LungeGoal.APPROACH;
    private int started,again;
    private long key;
    private boolean active;
    private Vec3 released,heading;

    record Ball(long key,Vec3 centre,double radius,double surface,int count,double packed) {}

    float tick(Whale whale,boolean displaying) {
        if(!active&&whale.tickCount<again) return -1;
        var hunt=whale.lungeGoal();
        if(hunt==null||hunt.phase()!=LungeGoal.Phase.UNDER) return stop();
        var fish=hunt.shoal(); // Null for krill, even when a lunge is imminent.
        if(fish==null||fish.over()||displaying||!whale.isAlive()||whale.isNoAi()||whale.isBaby()
                ||whale.getScale()!=1||!whale.isUnderWater()||!whale.isInWater()||whale.isPassenger()
                ||whale.hurtTime>0||whale.getLastHurtByMob()!=null||whale.getTarget()!=null
                ||whale.mind().fear()>=.3F||whale.mind().threat()!=null) return stop();
        var breath=whale.blowGoal();
        if(breath==null) return stop();
        var ball=new Ball(fish.key(),fish.centre(),fish.radius(),fish.surface(),fish.size(),fish.balled());
        return step(whale.level(),whale.tickCount,whale.position(),Vec3.directionFromRotation(0,whale.yBodyRot),
                ball,breath.breath(),breath.canUse());
    }

    private float stop() {active=false;released=heading=null;return -1;}

    float step(LevelReader sea,int tick,Vec3 feet,Vec3 forward,Ball ball,BlowGoal.Breath breath,boolean due) {
        if(!active&&tick<again) return -1;
        if(ball==null||breath!=BlowGoal.Breath.DOWN||due||!close(feet,forward,ball,active)) return stop();
        int age=active?tick-started:0;
        if(active&&(ball.key!=key||age<0||age>LENGTH)) return stop();
        // Air left the animal at the start. Recheck that column even as the whale moves on.
        if(!open(sea,active?released:feet,active?heading:forward,ball,age%4==0)) {
            if(!active) again=tick+12;
            return stop();
        }
        if(!active) {
            active=true;
            key=ball.key;
            released=feet;
            heading=forward;
            started=tick;
            again=tick+REST;
        }
        return age/(float)LENGTH;
    }

    private static boolean close(Vec3 feet,Vec3 forward,Ball ball,boolean active) {
        if(ball.count<20||!(ball.packed>=.75)||!Double.isFinite(ball.surface)) return false;
        var d=ball.centre.subtract(feet);
        double depth=ball.surface-ball.centre.y;
        double along=d.dot(forward);
        double across=Math.abs(d.x*forward.z-d.z*forward.x);
        return depth>=ball.radius+.2&&depth<=5.5&&d.y>=3.4+LungeGoal.HEAD+ball.radius&&d.y<=21
                &&along>=(active?3.5:7)&&d.horizontalDistanceSqr()<=11*11&&across<=3;
    }

    // Check the head, both sides of the arc, and the fish. Include the whole
    // approach in the chunk test before inspecting even one column.
    private static boolean open(LevelReader sea,Vec3 feet,Vec3 forward,Ball ball,boolean inspect) {
        var area=new AABB(feet,ball.centre).inflate(5,1,5);
        int top=(int)Math.ceil(ball.surface)-1;
        int low=(int)Math.floor(feet.y+2);
        if(!sea.hasChunksAt(BlockPos.containing(area.minX,low,area.minZ),
                BlockPos.containing(area.maxX,top+1,area.maxZ))) return false;
        if(!inspect) return true;
        var vent=feet.add(forward.scale(3.6));
        var side=new Vec3(forward.z,0,-forward.x).scale(2.6);
        return column(sea,vent,low,top)&&column(sea,vent.add(side),low,top)
                &&column(sea,vent.subtract(side),low,top)&&column(sea,ball.centre,low,top);
    }

    private static boolean column(LevelReader sea,Vec3 point,int low,int top) {
        var p=new BlockPos.MutableBlockPos();
        for(int y=low;y<=top;y++)
            if(!sea.getBlockState(p.set(point.x,y,point.z)).is(Blocks.WATER)) return false;
        return sea.getBlockState(p.set(point.x,top+1,point.z)).isAir();
    }
}
