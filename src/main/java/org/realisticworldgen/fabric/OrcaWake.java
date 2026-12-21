package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.OrcaFamilyRoll.Swim;

/** R333. A trailing calf takes the cow's line through a pinch in the reef,
 * then fans back out on its own side before catching up. No order to the cow. */
final class OrcaWake {
    static final int LIMIT=100,REST=160;
    private OrcaWake leader;
    private long last,start,next,claimed;
    private int follower;
    private boolean returning;

    boolean active() {return leader!=null;}

    void finish() {
        if(active()) {
            leader=null;
            returning=false;
            next=last+REST;
        }
    }

    static boolean available(Orca.Work work,boolean calm,boolean family,boolean feeding,boolean turning) {
        return work==Orca.Work.CRUISE&&calm&&!family&&!feeding&&!turning;
    }

    // Only called for a blocked flank or a pass already in progress. The cow
    // grants one place per tick, even if the previous calf stops ticking.
    Vec3 step(LevelReader sea,long now,int id,OrcaWake cow,boolean ready,int side,
              Swim adult,Swim calf,Vec3 flank,boolean open) {
        if(!ready||now<next||active()&&(leader!=cow||now!=last+1||now-start>=LIMIT)
                ||cow.follower!=id&&cow.claimed!=0&&now<=cow.claimed) return stop();
        var f=adult.forward();
        var delta=calf.feet().subtract(adult.feet());
        double aft=-delta.dot(f),across=side*(delta.x*f.z-delta.z*f.x);
        double speed=adult.velocity().dot(f);
        if(aft<8||aft>14||across<-.45||across>4.5||Math.abs(delta.y)>.6
                ||speed<.09||speed>.34||Math.abs(adult.velocity().y)>.035
                ||Math.abs(calf.velocity().y)>.05||Math.abs(adult.velocity().x*f.z-adult.velocity().z*f.x)>.04
                ||calf.velocity().dot(f)>speed+.17||!active()&&(aft<10.5||across>2||calf.forward().dot(f)<.94
                ||calf.velocity().dot(f)<.04||open)) return stop();

        if(!open) {
            // A solid shoulder, not an unloaded target, air gap or blocked next step.
            if(returning||!blocked(sea,flank)) return stop();
        }
        var below=BlockPos.containing(adult.feet().x,adult.feet().y-1.7,adult.feet().z);
        var above=BlockPos.containing(adult.feet().x,adult.feet().y+3.7,adult.feet().z);
        if(!clear(sea,below,above)) return stop();

        // The cow clears the spur first. Check the whole path back up the
        // shoulder, including the intervening rock, before turning out.
        if(open&&(returning||(now-start)%4==0)) {
            var outside=adult.feet().subtract(f.scale(Math.min(aft,8.5)))
                    .add(f.z*side*Orca.FLANK,delta.y,-f.x*side*Orca.FLANK);
            var path=new AABB(calf.feet(),flank).minmax(new AABB(calf.feet(),outside));
            boolean room=clear(sea,path,3,3);
            if(!room&&returning) return stop();
            returning=room;
            if(returning&&across>=2.9) {
                finish();
                return flank;
            }
        }
        double reach=Math.max(0,aft-10.5)*.35;
        double off=side*(returning?Orca.FLANK:across+Math.clamp(-across,-reach,reach));
        // Coast if already on station. Never ask SwimControl to turn back into the pod.
        var dest=adult.feet().subtract(f.scale(Math.min(aft,returning?8.5:10.5)))
                .add(f.z*off,delta.y,-f.x*off);
        if(!returning) {
            // A trailing calf only needs the width of its extended paddles
            // and tail, plus room for the small correction towards centre.
            var heading=calf.forward();
            double x=Math.min(3,1.95+Math.abs(heading.x)*2.7);
            double z=Math.min(3,1.95+Math.abs(heading.z)*2.7);
            if(!clear(sea,new AABB(calf.feet(),dest),x,z)) return stop();
        }
        if(!active()) {
            leader=cow;
            start=now;
        }
        last=now;
        cow.claimed=now+1;
        cow.follower=id;
        return dest;
    }

    private Vec3 stop() {finish();return null;}

    // Check the same half-size box as the usual order. Its trailing edge
    // can still touch the reef a few ticks after its centre has passed.
    private static boolean blocked(LevelReader sea,Vec3 flank) {
        var low=BlockPos.containing(flank.add(-.475,0,-.475));
        var high=BlockPos.containing(flank.add(.475,.95,.475));
        if(!sea.hasChunksAt(low,high)) return false;
        for(var p:BlockPos.betweenClosed(low,high)) if(sea.getBlockState(p).isSolidRender()) return true;
        return false;
    }

    private static boolean clear(LevelReader sea,AABB box,double x,double z) {
        var low=BlockPos.containing(box.minX-x,box.minY-1,box.minZ-z);
        var high=BlockPos.containing(box.maxX+x,box.maxY+2,box.maxZ+z);
        return clear(sea,low,high);
    }

    private static boolean clear(LevelReader sea,BlockPos low,BlockPos high) {
        if(!sea.hasChunksAt(low,high)) return false;
        for(var p:BlockPos.betweenClosed(low,high)) {
            var state=sea.getBlockState(p);
            if(!state.is(Blocks.WATER)||!state.getFluidState().isSource()) return false;
        }
        return true;
    }
}
