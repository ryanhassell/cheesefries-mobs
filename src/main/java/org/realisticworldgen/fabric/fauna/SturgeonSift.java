package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Two short draws along a soft bed during the sturgeon's night swim. No block or prey is consumed. */
final class SturgeonSift {
    static final int LENGTH=46,FIRST=14,SECOND=34;
    record Step(Vec3 velocity,float yaw,Vec3 sip,BlockState bed) {}

    private Vec3 start;
    private int began,next,floor;
    private float heading;

    static boolean unhurried(boolean fleeing,int hurt,float fear,int mealCooldown) {
        return !fleeing&&hurt==0&&fear<.35F&&mealCooldown==0;
    }

    boolean active() {return start!=null;}
    boolean due(int tick) {return !active()&&tick>=next;}
    void stop() {start=null;}

    boolean begin(LevelReader river,AABB body,Vec3 motion,float yaw,float scale,int tick,float individual) {
        if(!due(tick)) return false;
        next=tick+30+(int)(individual*20);
        var here=body.getBottomCenter();
        floor=(int)Math.floor(here.y);
        if(!gentle(motion,scale)||here.y-floor>.35) return false;
        var forward=Vec3.directionFromRotation(0,yaw);
        if(!clear(river,body,forward,forward.scale(.85),scale)
                ||substrate(river,here,forward,scale)==null
                ||substrate(river,here.add(forward.scale(.6)),forward,scale)==null) return false;
        start=here;
        heading=yaw;
        began=tick;
        next=tick+320+(int)(individual*200);
        return true;
    }

    Step step(LevelReader river,AABB body,Vec3 motion,float scale,int tick) {
        if(!active()) return null;
        int age=tick-began;
        var here=body.getBottomCenter();
        if(age<0||age>=LENGTH||!gentle(motion,scale)||here.distanceToSqr(start)>4
                ||here.y<floor||here.y>floor+.4) {stop();return null;}
        // The two sweeps follow the 20-tick feel of the existing FORAGE pose.
        float yaw=heading+9F*(float)Math.sin(age*Math.PI/20);
        Vec3 forward=Vec3.directionFromRotation(0,yaw);
        int beat=Math.min(Math.abs(age-FIRST),Math.abs(age-SECOND));
        double pace=.006+.024*Math.min(1,beat/6D);
        double height=age>SECOND+3?.20:.025+.06*Math.min(1,beat/6D);
        double rise=Math.clamp((floor+height-here.y)*.32,-.045,.035);
        Vec3 velocity=motion.lerp(forward.scale(pace).add(0,rise,0),.55);
        if(!clear(river,body,forward,velocity,scale)) {stop();return null;}
        var bed=substrate(river,here,forward,scale);
        if(bed==null) {stop();return null;}
        boolean touch=beat==0&&here.y-floor<=.10;
        return new Step(velocity,yaw,touch?sip(here,forward,scale):null,touch?bed:null);
    }

    private static boolean gentle(Vec3 velocity,float scale) {
        return scale>=SturgeonRules.NORMAL_MIN&&scale<=SturgeonRules.OLD_MAX&&velocity.lengthSqr()<=.12*.12;
    }

    /** The whiskers hang roughly ten model units forward of centre. */
    static Vec3 sip(Vec3 here,Vec3 forward,float scale) {
        return here.add(forward.scale(.628*scale)).add(0,.045*scale,0);
    }

    private BlockState substrate(LevelReader river,Vec3 here,Vec3 forward,float scale) {
        var belly=BlockPos.containing(here.x,floor-1,here.z);
        var point=sip(here,forward,scale);
        var bed=BlockPos.containing(point.x,floor-1,point.z);
        if(!river.hasChunkAt(belly)||!river.hasChunkAt(bed)
                ||!river.getBlockState(belly).isFaceSturdy(river,belly,Direction.UP)) return null;
        var state=river.getBlockState(bed);
        return state.is(Blocks.SAND)||state.is(Blocks.RED_SAND)||state.is(Blocks.GRAVEL)?state:null;
    }

    /** Cover the moving fish and its longer visible snout, fins and raised tail. Waterlogged
     *  obstacles and shallow flowing water are deliberately excluded from this optional move. */
    static AABB sweep(AABB body,Vec3 forward,Vec3 travel,float scale) {
        return body.inflate(.05*scale,0,.05*scale)
                .expandTowards(forward.scale(.5*scale)).expandTowards(forward.scale(-.55*scale))
                .expandTowards(0,.45*scale,0).expandTowards(travel);
    }

    private static boolean clear(LevelReader river,AABB body,Vec3 forward,Vec3 travel,float scale) {
        var sweep=sweep(body,forward,travel,scale);
        var lo=BlockPos.containing(sweep.minX,sweep.minY,sweep.minZ);
        var hi=BlockPos.containing(sweep.maxX,sweep.maxY,sweep.maxZ);
        if(!river.hasChunksAt(lo,hi)) return false;
        for(var p:BlockPos.betweenClosed(lo,hi)) {
            var state=river.getBlockState(p);
            if(!state.is(Blocks.WATER)||!state.getFluidState().isSource()) return false;
        }
        return true;
    }
}
