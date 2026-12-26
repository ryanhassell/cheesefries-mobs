package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.Orca.Work;

/** R333. In a quiet stretch of the dive the cow rolls her pale underside
 * toward her calf. The calf answers a beat later on the opposite shoulder.
 * The normal flank order keeps them moving. Only the calf checks the water. */
final class OrcaFamilyRoll {
    static final int CHECK=12,DELAY=7,LENGTH=42,REST=800;
    private OrcaFamilyRoll partner;
    private long start,last,next;
    private int side;
    private boolean follower;

    static Vec3 flank(Vec3 feet,float yaw,int side) {
        // A pitched look vector shortens the horizontal offset as the cow dives.
        var f=Vec3.directionFromRotation(0,yaw);
        return feet.add(f.z*side*Orca.FLANK,0,-f.x*side*Orca.FLANK).subtract(f.scale(1.4));
    }

    static boolean loaded(LevelReader water,Vec3 from,Vec3 to,float width) {
        double r=width*.5;
        return water.hasChunksAt(Mth.floor(Math.min(from.x,to.x)-r),Mth.floor(Math.min(from.z,to.z)-r),
                Mth.floor(Math.max(from.x,to.x)+r),Mth.floor(Math.max(from.z,to.z)+r));
    }

    // Do not steer a calf into a reef or a gap under ice. Validate the next
    // step as well as the destination, and leave ordinary navigation alone
    // when either one is blocked. The bounds include the full calf box.
    static boolean openFlank(LevelReader water,Vec3 from,Vec3 to,float width,float height) {
        if(!loaded(water,from,to,width)) return false;
        var d=to.subtract(from);
        return fits(water,to,width,height)
                &&(d.lengthSqr()<=1||fits(water,from.add(d.normalize()),width,height));
    }

    private static boolean fits(LevelReader water,Vec3 at,float width,float height) {
        double r=width*.5;
        var low=BlockPos.containing(at.x-r,at.y,at.z-r);
        var high=BlockPos.containing(at.x+r,at.y+height,at.z+r);
        for(var p:BlockPos.betweenClosed(low,high)) {
            var state=water.getBlockState(p);
            if(!state.is(Blocks.WATER)&&!state.is(Blocks.KELP)&&!state.is(Blocks.KELP_PLANT)
                    &&!state.is(Blocks.SEAGRASS)&&!state.is(Blocks.TALL_SEAGRASS)) return false;
        }
        return true;
    }

    static boolean cruising(Work work,int air,int full) {
        return air>=full&&(work==Work.CRUISE||work==Work.FAMILY_LEFT||work==Work.FAMILY_RIGHT);
    }

    record Swim(Vec3 feet,Vec3 forward,Vec3 velocity) {
        static Swim of(Orca orca) {
            return new Swim(orca.position(),Vec3.directionFromRotation(0,orca.yBodyRot),orca.getDeltaMovement());
        }

        private boolean steady() {
            double speed=forward.dot(velocity);
            return speed>=.035&&speed<=.34&&Math.abs(velocity.y)<=.045
                    &&Math.abs(velocity.x*forward.z-velocity.z*forward.x)<=.045;
        }

        private boolean beside(Swim calf,int side) {
            var offset=calf.feet.subtract(feet);
            double aft=-offset.dot(forward);
            double across=side*(offset.x*forward.z-offset.z*forward.x);
            // At cruise the calf coasts inside SwimControl.ARRIVED for up to
            // five ticks. Allow that brief loss of speed, never a fast run-in.
            double lag=velocity.subtract(calf.velocity).dot(forward);
            return across>=3.15&&across<=3.9&&aft>=1.1&&aft<=2.8&&Math.abs(offset.y)<=.5
                    &&forward.dot(calf.forward)>.995&&lag>=-.08&&lag<=.13
                    &&steady()&&calf.steady();
        }

        // Include the extended paddles, raised dorsal and the beating tail.
        private AABB sweep(double size) {
            return new AABB(feet.subtract(forward.scale(5.35*size)),feet.add(forward.scale(3.5*size)))
                    .inflate(Math.abs(forward.z)*2.6*size,0,Math.abs(forward.x)*2.6*size)
                    .expandTowards(0,-1.7*size,0).expandTowards(0,3.7*size,0);
        }
    }

    private static boolean clear(LevelReader water,Swim cow,Swim calf) {
        var area=cow.sweep(1).minmax(calf.sweep(.5));
        var low=BlockPos.containing(area.minX,area.minY,area.minZ);
        var high=BlockPos.containing(area.maxX,area.maxY,area.maxZ);
        if(!water.hasChunksAt(low,high)) return false;
        for(var p:BlockPos.betweenClosed(low,high)) {
            var state=water.getBlockState(p);
            if(!state.is(Blocks.WATER)||!state.getFluidState().isSource()) return false;
        }
        return true;
    }

    boolean active() {return partner!=null;}
    boolean due(long now) {return active()||now>=next;}
    boolean renew(long now,boolean calf) {
        if(!active()||follower!=calf||now<last||now-last>1||now-partner.last>1||now-start>=LENGTH)
            return false;
        last=now;
        return true;
    }

    // Only the recorded calf initiates the pair. Both must keep ticking. A sibling cannot
    // claim the same cow, and an unticked calf cannot hold her in a pose.
    void meet(LevelReader water,long now,OrcaFamilyRoll adult,int flank,boolean calm,Swim cow,Swim calf) {
        if(!due(now)) return;
        if(active()) {
            if(partner!=adult||!renew(now,true)||side!=-flank) {finish();return;}
        } else {
            next=now+CHECK;
            if(adult.active()||!adult.due(now)) return;
        }
        if(!calm||!cow.beside(calf,flank)||!clear(water,cow,calf)) {finish();return;}
        if(!active()) {
            begin(adult,now,-flank,true);
            adult.begin(this,now,flank,false);
        }
    }

    private void begin(OrcaFamilyRoll other,long now,int sign,boolean calf) {
        partner=other;
        start=last=now;
        next=now+REST;
        side=sign;
        follower=calf;
    }

    void finish() {
        if(!active()) return;
        partner.partner=null;
        partner=null;
    }

    Work work() {return side>0?Work.FAMILY_LEFT:Work.FAMILY_RIGHT;}
    float phase(long now) {return (float)(now-start)/LENGTH;}

    private static float smooth(float t) {
        t=Math.clamp(t,0,1);
        return t*t*(3-2*t);
    }
    static float ease(float value,Work work,float phase,boolean calf) {
        int sign=work==Work.FAMILY_LEFT?1:work==Work.FAMILY_RIGHT?-1:0;
        int age=Math.round(phase*LENGTH)-(calf?DELAY:0);
        float lift=smooth(age/12F)*smooth((LENGTH-DELAY-age)/15F);
        float target=sign*lift;
        // After a right roll, -0.0 and +0.0 compare equal but can reverse the clamp bounds in approach.
        return value==target?target:Mth.approach(value,target,.15F);
    }
}
