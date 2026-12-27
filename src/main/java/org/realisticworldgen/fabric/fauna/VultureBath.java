package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.planet.Deposits;
import org.realisticworldgen.planet.HostOres;

/** PF-V4. A stained bird works its breast feathers against the wet rock.
 * Only a level step or two from the landing, with room to shake both wings. */
final class VultureBath extends Goal {
    static final int DURATION=60,COOLDOWN=1200;
    private final Vulture bird;
    private Site site;
    private int ready,until;

    VultureBath(Vulture bird) {
        this.bird=bird;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    static boolean iron(BlockState rock) {
        if(rock.isAir())return false;
        if(rock.is(BlockTags.IRON_ORES))return true;
        // The Core table also covers vanilla iron. Never initialize optional blocks here.
        var id=BuiltInRegistries.BLOCK.getKey(rock.getBlock());
        return id!=null&&HostOres.oreOf(id.toString())==Deposits.Ore.IRON;
    }

    private static boolean step(LevelReader level,BlockPos feet) {
        if(!level.hasChunkAt(feet)||!level.getBlockState(feet).isAir()||!level.getBlockState(feet.above()).isAir())return false;
        var floor=level.getBlockState(feet.below());
        return floor.getFluidState().isEmpty()&&floor.isFaceSturdy(level,feet.below(),Direction.UP)
                &&!floor.is(Blocks.MAGMA_BLOCK)&&!floor.is(Blocks.CACTUS)&&!floor.is(Blocks.CAMPFIRE)
                &&!floor.is(Blocks.SOUL_CAMPFIRE);
    }

    record Site(BlockPos feet,Direction water) {
        boolean clear(LevelReader level) {
            var edge=feet.relative(water).below();
            if(!step(level,feet)||!iron(level.getBlockState(feet.below()))
                    ||!level.hasChunkAt(edge)||!level.getBlockState(edge).is(Blocks.WATER))return false;
            // The forward hook can extend beyond the water cell while crouching.
            var left=water.getCounterClockWise();
            var backCorner=feet.relative(water.getOpposite()).relative(left);
            var frontCorner=feet.relative(water,2).relative(left.getOpposite());
            for(var p:BlockPos.betweenClosed(backCorner,frontCorner))
                if(!level.hasChunkAt(p)||!level.getBlockState(p).isAir()||!level.getBlockState(p.above()).isAir())return false;
            return true;
        }
        boolean near(Vec3 pos) {
            return Math.abs(pos.y-feet.getY())<.06&&Vec3.atBottomCenterOf(feet).distanceToSqr(pos)<.04;
        }
    }

    private static Site at(LevelReader level,BlockPos feet) {
        if(!iron(level.getBlockState(feet.below())))return null;
        for(var water:Direction.Plane.HORIZONTAL) {
            var site=new Site(feet,water);
            if(site.clear(level))return site;
        }
        return null;
    }

    static Site find(LevelReader level,BlockPos from) {
        if(!step(level,from))return null;
        var here=at(level,from);
        if(here!=null)return here;
        for(int n=1;n<=2;n++)for(var d:Direction.Plane.HORIZONTAL) {
            var feet=from.relative(d,n);
            if(!step(level,feet)||(n==2&&!step(level,from.relative(d))))continue;
            var site=at(level,feet);
            if(site!=null)return site;
        }
        // A diagonal landing is also two level steps from the wet rock.
        // Prefer the straight approaches and never squeeze past a missing corner.
        for(var d:Direction.Plane.HORIZONTAL) {
            var feet=from.relative(d).relative(d.getClockWise());
            if(!step(level,feet))continue;
            var site=at(level,feet);
            if(site!=null&&clearCorner(level,from,feet))return site;
        }
        return null;
    }

    private static boolean clearCorner(LevelReader level,BlockPos from,BlockPos to) {
        return step(level,from.offset(to.getX()-from.getX(),0,0))
                &&step(level,from.offset(0,0,to.getZ()-from.getZ()));
    }

    private boolean calm() {
        return bird.stained()&&bird.onGround()&&bird.isAlive()&&!bird.isInWater()&&!bird.isOnFire()
                &&!bird.isPassenger()&&!bird.isVehicle()&&!bird.isLeashed()&&!bird.flyingAway()
                &&bird.hurtTime==0&&bird.action()==Vulture.REST&&bird.getMainHandItem().isEmpty()
                &&(bird.getLastHurtByMob()==null||bird.tickCount-bird.getLastHurtByMobTimestamp()>40);
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canUse() {
        if(bird.tickCount<ready||!calm())return false;
        ready=bird.tickCount+60;
        site=find(bird.level(),bird.blockPosition());
        return site!=null;
    }
    @Override public void start() {
        bird.getNavigation().stop();
        until=bird.tickCount+48;
    }
    @Override public boolean canContinueToUse() {
        if(site==null||bird.tickCount>=until||!calm()||!site.clear(bird.level()))return false;
        if(bird.bathing())return site.near(bird.position());
        var from=bird.blockPosition();
        if(from.equals(site.feet))return true;
        int steps=from.distManhattan(site.feet);
        if(from.getY()!=site.feet.getY()||steps>2||!step(bird.level(),from))return false;
        int dx=site.feet.getX()-from.getX(),dz=site.feet.getZ()-from.getZ();
        if(dx!=0&&dz!=0)return clearCorner(bird.level(),from,site.feet);
        return steps==1||step(bird.level(),from.offset(dx/2,0,dz/2));
    }
    @Override public void tick() {
        // The selector can tick a running goal between its continuation checks.
        if(site==null)return;
        if(bird.bathing()) {
            if(bird.tickCount>=until||!calm()||!site.near(bird.position()))stop();
            return;
        }
        if(!canContinueToUse()) {stop();return;}
        if(!site.near(bird.position())) {
            var to=Vec3.atBottomCenterOf(site.feet);
            bird.getMoveControl().setWantedPosition(to.x,to.y,to.z,.72);
            return;
        }
        float target=site.water.toYRot();
        float yaw=Mth.approachDegrees(bird.getYRot(),target,18);
        bird.setYRot(yaw);
        bird.setYHeadRot(yaw);
        bird.setYBodyRot(yaw);
        if(Mth.degreesDifferenceAbs(yaw,target)>.5F)return;
        bird.bathing(true);
        until=bird.tickCount+DURATION;
    }
    @Override public void stop() {
        if(site==null)return;
        ready=bird.tickCount+(bird.bathing()?COOLDOWN:100);
        bird.bathing(false);
        site=null;
    }
}
