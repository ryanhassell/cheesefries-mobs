package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.PatrolWaterGoal;

/** MF-B13. A single broadside look during the last few blocks of a curious pass.
 * Never aim the move control at the swimmer or change who has the patrol claim. */
final class ReefSharkGlance {
    private static final int HOLD=28;
    private int tried=-1,until,next;
    private Player diver;
    private byte side;

    void stop() {diver=null;side=0;tried=-1;}

    // The shark has no stations. Only a curious leg uses ring claims instead of a leg cell.
    static boolean pass(PatrolWaterGoal.Run run) {
        return run.phase()==PatrolWaterGoal.Phase.MOVE&&run.legCell()==null&&run.target()!=null;
    }

    boolean due(PatrolWaterGoal.Run run,Vec3 here,int tick) {
        if(!pass(run)||tried==run.legs||tick<next||here.distanceToSqr(run.target())>4*4)return false;
        tried=run.legs;
        next=tick+100;
        return true;
    }

    static byte bearing(Vec3 from,float yaw,Vec3 eye) {
        var d=eye.subtract(from);
        double flat=d.horizontalDistanceSqr();
        if(flat<3.5*3.5||d.lengthSqr()>7.5*7.5||Math.abs(d.y)>2)return 0;
        var f=Vec3.directionFromRotation(0,yaw);
        double cosine=d.dot(f)/Math.sqrt(flat);
        if(cosine<-.58||cosine>.82)return 0;
        return (byte)(f.x*d.z-f.z*d.x>0?1:-1);
    }

    static boolean open(LevelReader sea,Vec3 from,Vec3 eye) {
        return BlockGetter.traverseBlocks(from,eye,sea,(level,p)->
                level.hasChunkAt(p)&&level.getBlockState(p).is(Blocks.WATER)?null:Boolean.FALSE,level->true);
    }

    private static boolean swimmer(Player p) {
        return p.isAlive()&&!p.isSpectator()&&!p.isInvisible()&&!p.isPassenger()&&p.isUnderWater();
    }

    byte tick(ReefShark shark,PatrolWaterGoal.Run run) {
        int now=shark.tickCount;
        if(!pass(run)||shark.hurtTime>0||!shark.isAlive()||shark.isNoAi()||!shark.isInWater()
                ||shark.isPassenger()||shark.isVehicle()||shark.getTarget()!=null||shark.tellTicks()!=0
                ||shark.horizontalCollision||shark.verticalCollision) {
            diver=null;
            return 0;
        }
        if(diver!=null&&tried!=run.legs)diver=null;
        var sea=shark.level();
        if(diver==null) {
            if(!due(run,shark.position(),now))return 0;
            diver=sea.getNearestPlayer(shark.getX(),shark.getY(),shark.getZ(),8,
                    e->e instanceof Player p&&swimmer(p));
            if(diver==null)return 0;
            side=0;
            until=now+HOLD;
        }
        if(now<until&&diver.level()==sea&&swimmer(diver)) {
            Vec3 from=shark.getEyePosition(),eye=diver.getEyePosition();
            byte turn=bearing(from,shark.getYRot(),eye);
            if(turn!=0&&(side==0||side==turn)&&open(sea,from,eye))return side=turn;
        }
        diver=null;
        return 0;
    }
}
