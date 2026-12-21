package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.FoodWeb;
import org.realisticworldgen.fabric.fauna.MoleCrab;

/** SF2-25. A surfaced crab is a single quick peck, never a fish passenger. */
record HeronCrab(MoleCrab crab,int hops) {
    // The model extends its bill about 1.2 blocks ahead and reaches full extension at 35% of the strike.
    static final double REACH=1.5;
    static final int CONTACT=Math.round(.35F*Heron.STRIKE_TICKS);

    static boolean available(Heron bird,MoleCrab crab) {
        return !bird.isBaby()&&!bird.isVehicle()&&!bird.isPassenger()&&!bird.isNoAi()&&bird.hurtTime==0
                &&bird.mind().fear()<.45F&&crab.level()==bird.level()&&!crab.isPassenger()&&!crab.isVehicle()
                &&!crab.isInvisible()&&!FoodWeb.kept(crab)&&crab.takeableBy(bird)&&FoodWeb.allows(bird,crab)
                &&reachable(bird.level(),bird.position(),bird.getEyePosition(),bird.yBodyRot,crab.position());
    }

    static float toward(Vec3 here,Vec3 target) {
        return (float)Math.toDegrees(Math.atan2(target.z-here.z,target.x-here.x))-90;
    }

    static boolean reachable(LevelReader level,Vec3 here,Vec3 eye,float yaw,Vec3 target) {
        double distance=target.subtract(here).horizontalDistanceSqr();
        if(distance<.4*.4||distance>REACH*REACH||Math.abs(target.y-here.y)>1.05
                ||Math.abs(Mth.wrapDegrees(toward(here,target)-yaw))>85) return false;
        var cell=BlockPos.containing(target);
        if(!level.hasChunkAt(cell)) return false;
        var floor=level.getBlockState(cell.below());
        if(!floor.is(Blocks.SAND)&&!floor.is(Blocks.RED_SAND)&&!floor.is(Blocks.GRAVEL)&&!floor.is(Blocks.CLAY)) return false;
        var state=level.getBlockState(cell);
        boolean submerged=state.is(Blocks.WATER);
        if((!submerged&&!state.isAir())||!level.getBlockState(cell.above()).isAir()) return false;
        // A dry-looking sprite must still be on the wet edge. Probe only loaded neighbours.
        boolean wet=submerged;
        if(!wet) for(var side:Direction.Plane.HORIZONTAL) {
            var beside=cell.below().relative(side);
            if(level.hasChunkAt(beside)&&level.getBlockState(beside).is(Blocks.WATER)) {wet=true;break;}
        }
        if(!FoodWeb.heronReaches(FoodWeb.MOLE_CRAB,submerged,submerged?1:0,wet,false,wet)) return false;
        return BlockGetter.traverseBlocks(eye,target.add(0,.06,0),level,(water,p)->{
            if(!water.hasChunkAt(p)) return false;
            var block=water.getBlockState(p);
            return block.isAir()||block.is(Blocks.WATER)?null:Boolean.FALSE;
        },water->true);
    }

    enum Result {AIM,MISS,TAKE}

    static Result result(int tick,boolean eligible,int priorHops,int currentHops) {
        if(!eligible||currentHops!=priorHops||tick>CONTACT) return Result.MISS;
        return tick==CONTACT?Result.TAKE:Result.AIM;
    }
}
