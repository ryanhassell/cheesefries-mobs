package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.EnumSet;
import java.util.UUID;

/** A boar rubs on all fours. Its day bed stays in Keeps and the bark stays on the tree. */
final class WildBoarRubGoal extends Goal {
    static final int RANGE=5,APPROACH=160,HOLD=80,REST=2400;
    private final WildBoar boar;
    private Site site;
    private Spots.Approach walk;
    private int approaching,rubbing;
    private long next;

    WildBoarRubGoal(WildBoar boar) {
        this.boar=boar;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    /** Turn parallel to the trunk with the +X shoulder against it. Approach from a nose length away,
     * then sidestep the last stretch so the snout doesn't have to pass through the trunk. */
    record Site(BlockPos trunk,Direction outside) {
        Direction forward() {return outside.getCounterClockWise();}
        Vec3 approach() {
            return Vec3.atBottomCenterOf(trunk).relative(outside,1.7).relative(forward(),-.22);
        }
        double offset(Vec3 feet,Direction axis) {
            return (feet.x-trunk.getX()-.5)*axis.getStepX()+(feet.z-trunk.getZ()-.5)*axis.getStepZ();
        }
        double gap(Vec3 feet) {return offset(feet,outside)-.5;}
        double along(Vec3 feet) {return offset(feet,forward())+.22;}
        boolean level(Vec3 feet) {return Math.abs(feet.y-trunk.getY())<.025;}
        boolean touching(Vec3 feet,double width) {
            double clearance=gap(feet)-width/2;
            return level(feet)&&clearance>=-.001&&clearance<=.016&&Math.abs(along(feet))<=.15;
        }
        boolean clear(LevelReader level) {
            for(int depth=1;depth<=2;depth++) for(int step=-1;step<=1;step++) {
                var cell=trunk.relative(outside,depth).relative(forward(),step);
                if(!level.hasChunkAt(cell)) return false;
                var ground=cell.below();
                var floor=level.getBlockState(ground);
                if(!floor.isFaceSturdy(level,ground,Direction.UP)||!floor.getFluidState().isEmpty()
                        ||floor.is(Blocks.MAGMA_BLOCK)||floor.is(Blocks.CAMPFIRE)||floor.is(Blocks.SOUL_CAMPFIRE)) return false;
                var space=level.getBlockState(cell);
                if(!space.isAir()&&!space.is(Blocks.SHORT_GRASS)&&!space.is(Blocks.FERN)&&!space.is(Blocks.LEAF_LITTER)) return false;
            }
            return true;
        }
    }

    static boolean tree(LevelReader level,BlockPos base) {
        if(!level.hasChunkAt(base)) return false;
        var log=level.getBlockState(base);
        if(!log.is(BlockTags.LOGS)||!level.getBlockState(base.below()).is(BlockTags.DIRT)) return false;
        for(int i=0;i<3;i++) {
            var block=level.getBlockState(base.above(i));
            if(!block.is(log.getBlock())||!block.getFluidState().isEmpty()
                    ||block.getValueOrElse(BlockStateProperties.AXIS,Direction.Axis.Y)!=Direction.Axis.Y)
                return false;
        }
        return true;
    }

    static Site find(LevelReader level,BlockPos feet,Vec3 from,Spots.Claims claims,UUID id,long now) {
        Site best=null;
        double nearest=RANGE*RANGE;
        for(var p:BlockPos.spiralAround(feet,RANGE,Direction.EAST,Direction.SOUTH)) {
            if(!tree(level,p)||!claims.free(p,LooseSpots.RUB,id,1,now)) continue;
            for(var side:Direction.Plane.HORIZONTAL) {
                var candidate=new Site(p.immutable(),side);
                double d=candidate.approach().distanceToSqr(from);
                if(d<nearest&&candidate.clear(level)) {
                    best=candidate;
                    nearest=d;
                }
            }
        }
        return best!=null&&claims.claim(best.trunk,LooseSpots.RUB,id,1,now)?best:null;
    }

    @Override public boolean canUse() {
        long now=boar.level().getGameTime();
        if(next==0) next=now+60+boar.getRandom().nextInt(100);
        if(now<next||!boar.onGround()||!boar.canRub()||boar.doing()!=MobBehaviour.Doing.IDLE) return false;
        next=now+200+boar.getRandom().nextInt(160);
        site=find(boar.level(),boar.blockPosition(),boar.position(),Spots.Claims.of(boar.level()),boar.getUUID(),now);
        return site!=null;
    }

    @Override public void start() {
        approaching=rubbing=0;
        walk=Spots.approach(boar,site.approach(),.78);
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {
        if(site==null||!boar.canRub()) return false;
        if(rubbing==0) return approaching<APPROACH;
        return rubbing<HOLD&&boar.onGround()&&site.touching(boar.position(),boar.getBbWidth())
                &&boar.getDeltaMovement().horizontalDistanceSqr()<.025*.025;
    }

    @Override public void tick() {
        var level=boar.level();
        if(!canContinueToUse()||!tree(level,site.trunk)||!site.clear(level)
                ||!Spots.Claims.of(level).refresh(site.trunk,LooseSpots.RUB,boar.getUUID(),level.getGameTime())) {
            stop();
            return;
        }
        if(rubbing==0) {
            approaching++;
            var state=walk.tick();
            if(state==Spots.State.GAVE_UP) {stop();return;}
            if(state==Spots.State.MOVING) return;
        }
        boar.getNavigation().stop();
        var feet=boar.position();
        if(!boar.onGround()||!site.level(feet)||Math.abs(site.along(feet))>.55||site.gap(feet)>1.6) {stop();return;}
        float heading=site.forward().toYRot();
        float yaw=Mth.approachDegrees(boar.getYRot(),heading,15);
        boar.setYRot(yaw);
        boar.yHeadRot=boar.yBodyRot=yaw;
        boar.setXxa(0);
        if(Math.abs(Mth.wrapDegrees(yaw-heading))>.1F) return;
        if(!site.touching(feet,boar.getBbWidth())) {
            float ahead=(float)Math.clamp(-site.along(feet)*2,-.24,.24);
            boar.getMoveControl().strafe(ahead,site.gap(feet)>boar.getBbWidth()/2+.01?.32F:0);
            return;
        }
        if(boar.getDeltaMovement().horizontalDistanceSqr()>=.025*.025) return;
        boar.setDoing(MobBehaviour.Doing.RUB);
        rubbing++;
    }

    @Override public void stop() {
        if(site==null) return;
        Spots.Claims.of(boar.level()).release(site.trunk,LooseSpots.RUB,boar.getUUID());
        boar.getNavigation().stop();
        boar.setXxa(0);
        if(boar.doing()==MobBehaviour.Doing.RUB) boar.setDoing(MobBehaviour.Doing.IDLE);
        next=boar.level().getGameTime()+(rubbing>0?REST:300)+boar.getRandom().nextInt(200);
        site=null;
        walk=null;
    }
}
