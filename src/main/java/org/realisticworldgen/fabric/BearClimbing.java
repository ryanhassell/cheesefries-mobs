package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.EnumSet;

/** A short excursion up a trunk. A wild hive raid can borrow the same movement while it owns MOVE. */
public final class BearClimbing extends Goal {
    // Even a sudden interruption (a rider, a broken log or an attack) leaves less than a normal damaging fall.
    private static final double MAX_RISE=2.8;
    private record Route(BlockPos feet,Direction facing,double rise) {}
    private final BrownBear bear;
    private Route route;
    private int nextLook,elapsed,paused,lowering;

    public BearClimbing(BrownBear bear) {
        this.bear=bear;
        nextLook=40+bear.getRandom().nextInt(160);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    private boolean free() {
        if(bear.isPassenger()||bear.isVehicle()||bear.onShoulder()||bear.isOrderedToSit()||bear.isLeashed()
                ||bear.isInWater()||bear.isOnFire()||bear.asleep()||bear.resting()||bear.isEatingComb()||bear.isInLove()
                ||bear.getTarget()!=null||bear.angry()||bear.retreating()) return false;
        return !bear.isTame()||bear.getOwner() instanceof Player owner&&owner.isAlive()&&!owner.isSpectator()
                &&owner.level()==bear.level()&&bear.distanceToSqr(owner)<36;
    }

    @Override public boolean canUse() {
        if(bear.tickCount<nextLook||!bear.onGround()||!free()) return false;
        nextLook=bear.tickCount+500+bear.getRandom().nextInt(500);
        var level=bear.level();
        var from=bear.blockPosition();
        double best=25;
        route=null;
        for(int x=-5;x<=5;x++) for(int z=-5;z<=5;z++) {
            var trunk=from.offset(x,0,z);
            if(!level.hasChunk(trunk.getX()>>4,trunk.getZ()>>4)||!level.getBlockState(trunk).is(BlockTags.LOGS)) continue;
            for(var facing:Direction.Plane.HORIZONTAL) {
                var feet=trunk.relative(facing.getOpposite());
                double distance=feet.distToCenterSqr(bear.position());
                if(distance>=best) continue;
                var candidate=new Route(feet,facing,2);
                if(clear(candidate)) {route=candidate;best=distance;}
            }
        }
        return route!=null;
    }

    @Override public boolean canContinueToUse() {return route!=null&&elapsed<160&&free();}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {elapsed=paused=lowering=0;}
    @Override public void tick() {
        if(paused>=30) descend();
        else if(!ascend()) paused++;
    }
    @Override public void stop() {
        route=null;
        bear.setTreeClimbing(false);
        bear.getNavigation().stop();
    }

    /** A nest attached to the trunk leaves room to climb directly underneath it. */
    public void approachNest(BlockPos nest) {
        start();
        route=null;
        if(!free()) return;
        for(int height=3;height<=6;height++) {
            var feet=nest.below(height);
            for(var facing:Direction.Plane.HORIZONTAL) {
                var candidate=new Route(feet,facing,Math.min(MAX_RISE,height-1.5));
                if(clear(candidate)) {route=candidate;return;}
            }
        }
    }

    /** Check again as the bear moves. Neither a missing log nor a new obstacle becomes a ladder. */
    private boolean clear(Route path) {
        var level=bear.level();
        var at=path.feet;
        var tree=at.relative(path.facing);
        if(!level.hasChunk(at.getX()>>4,at.getZ()>>4)||!level.hasChunk(tree.getX()>>4,tree.getZ()>>4)
                ||!level.getWorldBorder().isWithinBounds(at)) return false;
        var ground=level.getBlockState(at.below());
        if(!ground.isFaceSturdy(level,at.below(),Direction.UP)||bear.getType().isBlockDangerous(ground)
                ||!ground.getFluidState().isEmpty()) return false;
        for(int i=0;i<=Math.ceil(path.rise);i++) {
            var log=level.getBlockState(tree.above(i));
            if(!log.is(BlockTags.LOGS)||log.getValueOrElse(BlockStateProperties.AXIS,Direction.Axis.Y)!=Direction.Axis.Y)
                return false;
        }
        for(int i=0;i<path.rise+bear.getBbHeight();i++)
            if(!level.getBlockState(at.above(i)).isAir()) return false;
        return true;
    }

    /** True while approaching. At the top keep holding on while the raid checks reach and works the hive. */
    public boolean ascend() {
        if(route==null) return false;
        if(!free()||!clear(route)) {stop();return false;}
        elapsed++;
        var feet=route.feet;
        double x=feet.getX()+.5,z=feet.getZ()+.5;
        double dx=x-bear.getX(),dz=z-bear.getZ(),d2=dx*dx+dz*dz;
        if(!bear.isTreeClimbing()) {
            if(!bear.onGround()&&bear.getY()>feet.getY()+.15) return true;
            if(d2>.8||Math.abs(feet.getY()-bear.getY())>.15) {
                // The default one-block tolerance ends the path outside the bear's reach.
                if(elapsed%10==1&&bear.getNavigation().isDone())
                    bear.getNavigation().moveTo(x,feet.getY(),z,0,1);
                return true;
            }
            bear.getNavigation().stop();
            if(d2>.0004) {
                bear.setDeltaMovement(dx*.4,bear.getDeltaMovement().y,dz*.4);
                return true;
            }
            bear.setTreeClimbing(true);
        }
        double remaining=feet.getY()+route.rise-bear.getY();
        if(d2>.09||remaining<-.5||bear.getY()<feet.getY()-.1) {
            // A knock can break the grip without invalidating the trunk. Land and approach it
            // again within the existing walk budget. A missing log still cancels via clear().
            bear.setTreeClimbing(false);
            return true;
        }
        move(Math.clamp(remaining,-.12,.12));
        return remaining>.05;
    }

    /** Release at the foot, so the feeding pose only starts once the bear reaches the ground. */
    public boolean descend() {
        if(route==null||!bear.isTreeClimbing()) return false;
        double dx=route.feet.getX()+.5-bear.getX(),dz=route.feet.getZ()+.5-bear.getZ();
        if(bear.onGround()||bear.getY()<=route.feet.getY()||dx*dx+dz*dz>.09||lowering++>=40||!clear(route)) {
            stop();
            return false;
        }
        move(-.14);
        return true;
    }

    private void move(double vertical) {
        float yaw=route.facing.toYRot();
        bear.setYRot(yaw);bear.yBodyRot=yaw;bear.yHeadRot=yaw;
        bear.resetFallDistance();
        bear.setDeltaMovement((route.feet.getX()+.5-bear.getX())*.5,vertical,(route.feet.getZ()+.5-bear.getZ())*.5);
    }
}
