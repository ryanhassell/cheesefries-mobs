package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;

/** Bare-soil colonies have no mound to tear. Follow a worker on flat soil and catch it on a feeding pause. */
final class AardvarkForage extends Goal {
    private static final double MIN_SQUARE=.67*.67;
    private static final int SCAN_INTERVAL=40,SCRAPE=8,MEAL=18;
    private final Aardvark animal;
    private Termite worker;
    private int nextScan,until,work;

    AardvarkForage(Aardvark animal) {
        this.animal=animal;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    static boolean reaches(double square) {
        // The lowered nose sits 13 to 14 model units forward. Allow for the worker's width.
        return square>=MIN_SQUARE&&square<=.98*.98;
    }

    static boolean canFollow(TermiteWalk.Plan plan,double square,boolean scraping) {
        if(plan==null||plan.gone()||plan.phase()==TermiteWalk.Plan.Phase.HOME) return false;
        return scraping?plan.feeding()&&reaches(square):square>=MIN_SQUARE&&square<=9;
    }

    private static boolean free(Mob mob) {
        return mob.isAlive()&&mob.onGround()&&!mob.isNoAi()&&!mob.isPassenger()&&!mob.isVehicle()
                &&!mob.mayBeLeashed()&&!mob.isInWater()&&!mob.isOnFire()&&mob.hurtTime==0;
    }

    private static boolean soil(Level level,BlockPos pos) {
        if(!level.isInWorldBounds(pos)||!level.isInWorldBounds(pos.below())||!level.getWorldBorder().isWithinBounds(pos)
                ||!level.hasChunkAt(pos)||!level.getBlockState(pos).isAir()) return false;
        var ground=level.getBlockState(pos.below());
        return ground.is(Blocks.GRASS_BLOCK)||ground.is(Blocks.DIRT)||ground.is(Blocks.COARSE_DIRT);
    }

    private boolean hungry() {
        return free(animal)&&TermiteWalk.hourOpen(animal.level().getDefaultClockTime())&&animal.ready();
    }

    private boolean available(Termite t) {
        Level level=animal.level();
        if(t.level()!=level||!free(t)||t.hasCustomName()||t.isInvisible()||t.finished()||t.soldier()||t.fighting()
                ||t.nest()!=null
                ||t.getBlockY()!=animal.getBlockY()||Math.abs(t.getY()-animal.getY())>.1) return false;
        double d=animal.distanceToSqr(t);
        if(!canFollow(t.plan(),d,work>0)) return false;
        var mouth=t.plan().mouth();
        if(!level.hasChunkAt(BlockPos.containing(mouth.x(),mouth.y(),mouth.z()))) return false;
        var from=animal.blockPosition();
        var to=t.blockPosition();
        var route=new AABB(animal.position(),t.position()).inflate(1e-6);
        if(!level.hasChunksAt(BlockPos.containing(route.getMinPosition()),BlockPos.containing(route.getMaxPosition()))
                ||!soil(level,from)||!soil(level,to)||level.isRainingAt(to)) return false;
        // No path search. Check the next foothold before each short step.
        if(!reaches(d)&&!soil(level,BlockPos.containing(animal.position().lerp(t.position(),.55/Math.sqrt(d))))) return false;
        return animal.hasLineOfSight(t);
    }

    @Override public boolean canUse() {
        if(animal.tickCount<nextScan||animal.doing()!=Doing.IDLE||!hungry()) return false;
        nextScan=animal.tickCount+SCAN_INTERVAL;
        worker=null;
        for(var t:animal.level().getEntitiesOfClass(Termite.class,animal.getBoundingBox().inflate(3,.5,3))) {
            if((worker==null||animal.distanceToSqr(t)<animal.distanceToSqr(worker))&&available(t)) worker=t;
        }
        return worker!=null;
    }
    @Override public void start() {
        until=animal.tickCount+100;
        animal.getNavigation().stop();
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {
        return worker!=null&&animal.tickCount<until&&animal.doing()==pose()&&hungry()&&available(worker);
    }
    private Doing pose() {
        if(work==0) return Doing.IDLE;
        return work<=SCRAPE?Doing.DIG:Doing.RAID;
    }
    @Override public void tick() {
        if(!canContinueToUse()) {stop();return;}
        if(!reaches(animal.distanceToSqr(worker))) {
            animal.getMoveControl().setWantedPosition(worker.getX(),worker.getY(),worker.getZ(),.48);
            return;
        }
        animal.getMoveControl().setWait();
        animal.setZza(0);
        float yaw=(float)(Mth.atan2(worker.getZ()-animal.getZ(),worker.getX()-animal.getX())*Mth.RAD_TO_DEG)-90;
        animal.setYRot(yaw);
        animal.setYBodyRot(yaw);
        animal.setYHeadRot(yaw);
        if(!worker.plan().feeding()) return;
        work++;
        animal.setDoing(pose());
        animal.setDoingPhase(work/(float)MEAL);
        if(work==MEAL) {
            animal.eatWorker(worker);
            stop();
        }
    }
    @Override public void stop() {
        if(worker==null) return;
        worker=null;
        nextScan=animal.tickCount+SCAN_INTERVAL;
        if(animal.doing()==pose()) {
            animal.getMoveControl().setWait();
            animal.setZza(0);
            if(work>0) {
                animal.setDoing(Doing.IDLE);
                animal.setDoingPhase(0);
            }
        }
        work=0;
    }
}
