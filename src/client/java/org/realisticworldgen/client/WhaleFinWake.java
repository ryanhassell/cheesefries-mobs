package org.realisticworldgen.client;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.Whale;

/** A single wet-to-air-to-water passage of the posed wrist. An interrupted
 * display loses the contact history even while its pose is easing out. */
final class WhaleFinWake {
    final UUID owner;
    private Vec3 previous;
    private double surface;
    private float phase;
    private int tick;
    private boolean wet,lifted,done;

    WhaleFinWake(UUID owner) {this.owner=owner;}
    boolean done() {return done;}

    static boolean tracking(Whale.Work work,boolean swimming,int hurt,double distanceSqr) {
        return work==Whale.Work.ROLL&&swimming&&hurt==0&&distanceSqr<56*56;
    }

    Vec3 step(LevelReader sea,WhaleThrows.Surface water,Vec3 tip,float size,int now,float progress) {
        if(done||!(size>=.3F&&size<=2)||(now==tick&&previous!=null))return null;
        double line=open(sea,water,tip,size);
        double reach=.25+.85*size;
        if(!Double.isFinite(line)||(previous!=null&&(now!=tick+1||progress<phase||progress>phase+.08F
                ||Math.abs(line-surface)>.025||tip.distanceToSqr(previous)>reach*reach))) {
            previous=null;
            wet=lifted=false;
            return null;
        }
        Vec3 cut=null;
        if(tip.y<line-.05*size)wet=true;
        // The stroke can nick the water on the way up. Only the return from
        // the peak bank leaves a wake.
        if(wet&&progress>=WhaleModel.PEAK_BANK&&tip.y>line+.12*size)lifted=true;
        if(lifted&&previous!=null&&previous.y>surface&&tip.y<=line) {
            done=true;
            // Locate the crossing along the moving edge, including sideways travel.
            double from=previous.y-surface;
            var point=previous.lerp(tip,from/(from+line-tip.y));
            double height=open(sea,water,point,size);
            if(Math.abs(height-line)<.025)cut=new Vec3(point.x,height,point.z);
        }
        previous=tip;
        surface=line;
        phase=progress;
        tick=now;
        return cut;
    }

    private static double open(LevelReader sea,WhaleThrows.Surface water,Vec3 tip,float size) {
        var pos=BlockPos.containing(tip);
        int x=pos.getX(),z=pos.getZ();
        if(!sea.hasChunk(x>>4,z>>4))return Double.NaN;
        double line=water.at(x,z);
        if(!Double.isFinite(line)||Math.abs(tip.y-line)>7*size)return Double.NaN;
        int y=(int)Math.ceil(line)-1;
        var cap=sea.getBlockState(pos.atY(y));
        if(!cap.is(Blocks.WATER)||!cap.getFluidState().isSource())return Double.NaN;
        for(int air=y+1;air<=Math.max(y+1,pos.getY());air++)
            if(!sea.getBlockState(pos.atY(air)).isAir())return Double.NaN;
        return line;
    }
}
