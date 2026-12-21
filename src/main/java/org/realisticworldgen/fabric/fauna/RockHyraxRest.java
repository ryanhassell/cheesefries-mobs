package org.realisticworldgen.fabric.fauna;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.mob.HomeRestGoal;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Spots;

/** The usual night and rain trip home, or an awake pause just inside the sun line at midday. */
final class RockHyraxRest extends Goal {
    private final RockHyrax mob;
    private final HomeRestGoal home;
    private final Predicate<BlockState> rock;
    private Lip lip;
    private int next,until;
    private boolean cooling;

    RockHyraxRest(RockHyrax mob,Predicate<BlockState> rock) {
        this.mob=mob;
        this.rock=rock;
        home=new HomeRestGoal(mob,mob::home,mob::resting,mob::individual,.9);
        setFlags(home.getFlags());
    }

    /** The shaded block, and the way out onto exposed rock. No travel beyond one step. */
    record Lip(BlockPos shade,Direction outward) {
        BlockPos edge() {return shade.relative(outward);}

        boolean intact(Predicate<BlockPos> rock,Predicate<BlockPos> clear,Predicate<BlockPos> sun) {
            var out=edge();
            return clear.test(shade)&&clear.test(out)&&clear.test(out.above())
                    &&rock.test(shade.below())&&rock.test(out.below())
                    &&rock.test(shade.above())&&sun.test(out);
        }

        static Lip find(BlockPos here,boolean young,Predicate<BlockPos> rock,Predicate<BlockPos> clear,
                        Predicate<BlockPos> sun) {
            boolean inside=rock.test(here.above());
            if(!inside&&young)return null;
            for(var side:Direction.Plane.HORIZONTAL) {
                var lip=inside?new Lip(here,side):new Lip(here.relative(side),side.getOpposite());
                if(lip.intact(rock,clear,sun))return lip;
            }
            return null;
        }
    }

    static boolean midday(long clock) {
        long time=Math.floorMod(clock,24000);
        return time>=5000&&time<7500;
    }

    private boolean calm() {
        return midday(mob.level().getDefaultClockTime())&&mob.dayOut()&&mob.onGround()&&mob.isAlive()
                &&!mob.isInWater()&&!mob.isInLava()&&!mob.isOnFire()&&mob.hurtTime==0&&!mob.isNoAi()
                &&!mob.isPassenger()&&!mob.isVehicle()&&!mob.isLeashed()&&!mob.isInLove()
                &&!mob.disturbed()&&mob.mind().fear()<.3F&&mob.mind().hunger()<=.3F
                &&mob.doing()==MobBehaviour.Doing.IDLE;
    }

    private boolean rockAt(BlockPos p) {
        return mob.level().isLoaded(p)&&rock.test(mob.level().getBlockState(p));
    }
    private boolean clearAt(BlockPos p) {
        return mob.level().isLoaded(p)&&mob.level().isEmptyBlock(p);
    }
    private boolean sunny(BlockPos p) {
        return mob.level().canSeeSky(p)&&!mob.level().isRainingAt(p);
    }
    boolean cooling() {return cooling;}

    @Override public boolean canUse() {
        if(home.canUse())return true;
        if(mob.level().isClientSide()||mob.tickCount<next)return false;
        next=mob.tickCount+40;
        if(!calm())return false;
        var spot=Lip.find(mob.blockPosition(),mob.isBaby(),this::rockAt,this::clearAt,this::sunny);
        if(spot==null||!Spots.Claims.of(mob.level()).claim(spot.shade,LooseSpots.BED,mob.getUUID(),1,
                mob.level().getGameTime()))return false;
        lip=spot;
        return true;
    }

    @Override public void start() {
        if(lip==null) {home.start();return;}
        mob.getNavigation().stop();
        until=mob.tickCount+40;
    }

    @Override public boolean canContinueToUse() {
        if(lip==null)return home.canContinueToUse();
        var here=mob.blockPosition();
        return mob.tickCount<until&&calm()&&(here.equals(lip.shade)||!cooling&&here.equals(lip.edge()))
                &&lip.intact(this::rockAt,this::clearAt,this::sunny);
    }

    @Override public void tick() {
        if(lip==null) {home.tick();return;}
        if(!canContinueToUse()||!Spots.Claims.of(mob.level()).refresh(lip.shade,LooseSpots.BED,mob.getUUID(),
                mob.level().getGameTime())) {until=mob.tickCount;cooling=false;return;}
        var to=lip.shade;
        double x=to.getX()+.5,z=to.getZ()+.5;
        if(!cooling&&mob.distanceToSqr(x,to.getY(),z)>.32*.32) {
            float yaw=(float)(Mth.atan2(mob.getX()-x,z-mob.getZ())*Mth.RAD_TO_DEG);
            mob.setYRot(Mth.approachDegrees(mob.getYRot(),yaw,35));
            if(Math.abs(Mth.wrapDegrees(yaw-mob.getYRot()))<10)
                mob.getMoveControl().setWantedPosition(x,to.getY(),z,.64);
            return;
        }
        if(!cooling) {
            cooling=true;
            until=mob.tickCount+120+mob.getRandom().nextInt(81);
        }
        float turn=Mth.approachDegrees(mob.getYRot(),lip.outward.toYRot(),25);
        mob.setYRot(turn);
        mob.setYBodyRot(turn);
        mob.setYHeadRot(turn);
    }

    @Override public void stop() {
        if(lip==null) {home.stop();return;}
        Spots.Claims.of(mob.level()).release(lip.shade,LooseSpots.BED,mob.getUUID());
        lip=null;
        cooling=false;
        next=mob.tickCount+600;
        mob.getNavigation().stop();
    }
}
