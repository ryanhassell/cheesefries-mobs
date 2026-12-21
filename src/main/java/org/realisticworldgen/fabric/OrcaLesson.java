package org.realisticworldgen.fabric;

import java.util.UUID;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.BaitBallGoal;

/** A calf holding the ring looks across a passing adult, then faces in again. */
final class OrcaLesson {
    private OrcaLesson() {}

    static boolean paired(UUID mother,UUID adult,boolean tracked,boolean sameBall,Orca.Work work) {
        return tracked&&sameBall&&adult.equals(mother)&&work==Orca.Work.PASS;
    }

    // Only BALL uses these values. Zero keeps the existing idle pose.
    // Hundredths 5..45 encode a signed look in twenty steps per side.
    static float phase(LevelReader sea,Vec3 eye,float yaw,Vec3 adult,Vec3 ball,double radius) {
        var line=adult.subtract(eye);
        double range=line.horizontalDistance();
        double station=eye.subtract(ball).horizontalDistance();
        if(range<3||range>16||Math.abs(line.y)>5||station<radius+.4
                ||station>radius+BaitBallGoal.STATION+5||adult.distanceToSqr(ball)>(radius+5)*(radius+5))
            return 0;
        var forward=Vec3.directionFromRotation(0,yaw);
        if(forward.dot(line)<=0)return 0;
        // Positive is the animal's left. A straight-ahead pass needs no correction.
        double side=(line.x*forward.z-line.z*forward.x)/range;
        int aim=(int)Math.round(Math.clamp(side*1.8,-1,1)*20);
        if(aim==0)return 0;
        boolean clear=BlockGetter.traverseBlocks(eye,adult,sea,(level,p)->{
            if(!level.hasChunkAt(p))return Boolean.FALSE;
            var block=level.getBlockState(p);
            return block.is(Blocks.WATER)||block.is(Blocks.SEAGRASS)||block.is(Blocks.TALL_SEAGRASS)
                    ?null:Boolean.FALSE;
        },level->true);
        return clear?(25+aim)*.01F:0;
    }

    static float ease(float value,Orca.Work work,float phase,boolean calf) {
        int code=Math.round(phase*100);
        float aim=calf&&work==Orca.Work.BALL&&code>=5&&code<=45?(code-25)/20F:0;
        return Mth.approach(value,aim,.16F);
    }
}
