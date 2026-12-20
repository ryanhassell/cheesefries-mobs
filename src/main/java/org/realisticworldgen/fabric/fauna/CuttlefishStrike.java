package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** MF-B16. Cut in ahead of a moving fish. Once the arms fire the aim
 * stays fixed, so a fish that turns or slips behind coral can get away. */
final class CuttlefishStrike {
    // The picked rig's extended tip is 8.4 model units in front of the body.
    static final double TIP=.52,DRIVE=.30;
    private final Vec3 heading,slide;
    private int age=-1;

    private CuttlefishStrike(Vec3 heading,Vec3 slide) {
        this.heading=heading;
        this.slide=slide;
    }

    static Vec3 stalk(Vec3 hunter,Vec3 fish,Vec3 drift) {
        var line=hunter.subtract(fish);
        var moving=drift.multiply(1,0,1);
        // Close the last block directly. Stopping one block short forever
        // would leave the arms out of reach of a stationary fish.
        if(line.horizontalDistance()<=1.4||moving.lengthSqr()<.015*.015)return fish;
        return fish.add(moving.normalize().scale(CuttlefishRules.STANDOFF));
    }

    static CuttlefishStrike launch(LevelReader sea,Vec3 hunter,Vec3 facing,AABB fish) {
        var line=fish.getCenter().subtract(hunter);
        double gap=line.horizontalDistance()-fish.getXsize()*.5;
        if(line.lengthSqr()>CuttlefishRules.STRIKE_AT*CuttlefishRules.STRIKE_AT
                ||gap>TIP+DRIVE||gap<.10||Math.abs(line.y)>.22)return null;
        var aim=line.multiply(1,0,1).normalize();
        if(aim.dot(facing)<.96)return null;
        var slide=aim.scale(Math.clamp(gap-.43,0,DRIVE)).add(0,Math.clamp(line.y,-.12,.12),0);
        var cast=new CuttlefishStrike(aim,slide);
        return cast.clear(sea,hunter,slide)&&cast.touches(hunter.add(slide),fish)?cast:null;
    }

    boolean recovering() {return age>=CuttlefishRules.TAKE_TICK;}
    boolean done() {return age>=CuttlefishRules.STRIKE_TICKS;}
    Vec3 heading() {return heading;}
    record Frame(Vec3 motion,boolean snap,boolean contact) {}

    Frame advance(LevelReader sea,Vec3 hunter,AABB fish) {
        if(done())return null;
        // The three recovery frames have no target, even after a miss.
        if(recovering()) {age++;return new Frame(Vec3.ZERO,false,false);}
        if(fish==null)return null;
        int next=age+1;
        var motion=slide.scale(next==0?.25:next==1?.45:next==2?.30:0);
        if(!clear(sea,hunter,motion))return null;
        age++;
        // Movement is applied by travel later in the tick. Check contact
        // on the third tick at the real position, before that next stroke.
        boolean snap=age==CuttlefishRules.TAKE_TICK;
        return new Frame(motion,snap,snap&&touches(hunter,fish));
    }
    private boolean touches(Vec3 hunter,AABB fish) {
        var end=hunter.add(heading.scale(TIP));
        var body=fish.inflate(.025);
        return fish.getCenter().subtract(hunter).dot(heading)>.10
                &&(body.contains(end)||body.clip(hunter,end).isPresent());
    }
    private boolean clear(LevelReader sea,Vec3 hunter,Vec3 step) {
        var next=hunter.add(step);
        var body=new AABB(hunter,next).inflate(.23,.101,.23);
        var arms=new AABB(next,next.add(heading.scale(TIP))).inflate(.03);
        return water(sea,body.minmax(arms));
    }

    // Check only the original school. A fish that swam away or is behind
    // a reef cannot see this strike and must not be nudged remotely.
    static boolean nearby(LevelReader sea,Vec3 hunter,AABB fish,Vec3 drift) {
        var centre=fish.getCenter();
        return hunter.distanceToSqr(centre)<=9&&drift.lengthSqr()<=.25*.25
                &&water(sea,new AABB(hunter,centre).inflate(.02))
                &&water(sea,fish.expandTowards(drift.add(centre.subtract(hunter).normalize().scale(.2)).scale(3)));
    }

    // A single impulse, with a level lane on either side when the straight
    // exit meets a bank. Never boost a fish already bolting out of reach.
    static Vec3 escape(LevelReader sea,Vec3 hunter,AABB fish,Vec3 drift) {
        var away=fish.getCenter().subtract(hunter).multiply(1,0,1);
        if(away.lengthSqr()<.001||away.lengthSqr()>2||drift.lengthSqr()>.25*.25
                ||fish.getXsize()>1||fish.getYsize()>1||fish.getZsize()>1)return Vec3.ZERO;
        var straight=away.normalize();
        double sign=drift.x*straight.z-drift.z*straight.x<0?-1:1;
        for(int i=0;i<5;i++) {
            var dir=straight.yRot((float)(sign*switch(i) {case 1->.79;case 2->-.79;case 3->1.57;case 4->-1.57;default->0;}));
            if(water(sea,fish.expandTowards(dir.scale(4))))return CuttlefishRules.dart(Vec3.ZERO,dir);
        }
        return Vec3.ZERO;
    }

    static boolean water(LevelReader sea,AABB area) {
        if(!(area.getXsize()<=6&&area.getYsize()<=6&&area.getZsize()<=6))return false;
        var low=BlockPos.containing(area.minX,area.minY,area.minZ);
        var high=BlockPos.containing(area.maxX,area.maxY,area.maxZ);
        if(!sea.hasChunksAt(low,high))return false;
        for(var p:BlockPos.betweenClosed(low,high)) {
            var state=sea.getBlockState(p);
            if(!state.getFluidState().is(Fluids.WATER)||!state.getCollisionShape(sea,p).isEmpty())return false;
        }
        return true;
    }
}
