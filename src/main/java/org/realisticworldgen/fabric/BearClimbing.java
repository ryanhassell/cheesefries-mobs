package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** A bear climbs for a colony, to escape danger, or to reach its current opponent. */
public final class BearClimbing extends Goal {
    // Even a sudden interruption (a rider, a broken log or an attack) leaves less than a normal damaging fall.
    private static final double MAX_RISE=2.8;
    private record Route(BlockPos feet,Direction facing,double rise) {}
    private final BrownBear bear;
    private Route route;
    private int nextLook,elapsed,paused,lowering;
    private boolean escape,honey;

    public BearClimbing(BrownBear bear) {
        this.bear=bear;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    private boolean free() {
        // A saved lead still restrains the bear while its holder is loading.
        if(bear.isPassenger()||bear.isVehicle()||bear.onShoulder()||bear.isOrderedToSit()||bear.mayBeLeashed()
                ||bear.isInWater()||bear.isOnFire()||bear.asleep()||bear.resting()||bear.isEatingComb()||bear.isInLove())
            return false;
        return !bear.isTame()||bear.getOwner() instanceof Player owner&&owner.isAlive()&&!owner.isSpectator()
                &&owner.level()==bear.level()&&bear.distanceToSqr(owner)<100;
    }

    public boolean canSeekHoney() {
        return free()&&bear.getTarget()==null&&!bear.angry()&&!bear.retreating();
    }

    public boolean withinOwnerRange(BlockPos pos) {
        return !bear.isTame()||bear.getOwner() instanceof Player owner&&pos.distToCenterSqr(owner.position())<=81;
    }

    private boolean fleeing() {return bear.blackBear()&&!bear.isTame()&&bear.retreating();}

    // Only climb toward an opponent high beside this trunk. Never acquire a target here.
    private boolean above(Route path) {
        var target=bear.getTarget();
        if(target==null||!target.isAlive()||target.level()!=bear.level()) return false;
        double dy=target.getY()-path.feet.getY();
        double dx=target.getX()-path.feet.getX()-.5,dz=target.getZ()-path.feet.getZ()-.5;
        return dy>=2&&dy<=4&&dx*dx+dz*dz<=2.25;
    }

    @Override public boolean canUse() {
        if(bear.tickCount<nextLook||!bear.onGround()||!free()) return false;
        escape=fleeing();
        if(!escape&&(!bear.pursuing()||bear.getTarget().getY()-bear.getY()<2)) return false;
        nextLook=bear.tickCount+20;
        var level=bear.level();
        var from=bear.blockPosition();
        double best=25;
        route=null;
        for(int x=-5;x<=5;x++) for(int z=-5;z<=5;z++) {
            var trunk=from.offset(x,0,z);
            if(!ready(trunk)||!level.getBlockState(trunk).is(BlockTags.LOGS)) continue;
            for(var facing:Direction.Plane.HORIZONTAL) {
                var feet=trunk.relative(facing.getOpposite());
                double distance=feet.distToCenterSqr(bear.position());
                if(distance>=best) continue;
                var candidate=new Route(feet,facing,2);
                if((escape||above(candidate))&&clear(candidate)) {route=candidate;best=distance;}
            }
        }
        return route!=null;
    }

    @Override public boolean canContinueToUse() {
        // Escape and combat start within five blocks. Allow a step of drift on the approach.
        // Hive raids have their own longer approach and call ascend and descend directly.
        return route!=null&&elapsed<160&&route.feet.distToCenterSqr(bear.position())<=36&&free()
                &&(paused>=30||(escape?fleeing():bear.pursuing()&&above(route)));
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {elapsed=paused=lowering=0;}
    @Override public void tick() {
        // Running goals also tick between the selector's continuation checks.
        if(!canContinueToUse()) {stop();return;}
        if(paused>=30) descend();
        else if(!ascend()&&route!=null) {
            paused++;
            var target=bear.getTarget();
            if(!escape&&bear.pursuing()&&above(route)&&bear.isWithinMeleeAttackRange(target)
                    &&bear.getSensing().hasLineOfSight(target)) {
                bear.swingForAttack(net.minecraft.world.InteractionHand.MAIN_HAND);
                bear.doHurtTarget((net.minecraft.server.level.ServerLevel)bear.level(),target);
                paused=30;
            }
        }
    }
    @Override public void stop() {
        if(!honey&&route!=null) nextLook=bear.tickCount+120;
        honey=false;
        route=null;
        bear.setTreeClimbing(false);
        bear.getNavigation().stop();
    }

    /** A nest attached to the trunk leaves room to climb directly underneath it. */
    public void approachNest(BlockPos nest) {
        start();
        route=null;
        honey=true;
        if(!canSeekHoney()) return;
        for(int height=3;height<=6;height++) {
            var feet=nest.below(height);
            for(var facing:Direction.Plane.HORIZONTAL) {
                var candidate=new Route(feet,facing,Math.min(MAX_RISE,height-1.5));
                if(clear(candidate)) {route=candidate;return;}
            }
        }
        // A nest sitting on a solid post has no open column underneath. Climb the nearest open side.
        double best=Double.POSITIVE_INFINITY;
        for(int height=3;height<=6;height++) {
            var base=nest.below(height);
            for(var facing:Direction.Plane.HORIZONTAL) {
                var feet=base.relative(facing.getOpposite());
                double distance=feet.distToCenterSqr(bear.position());
                if(distance>=best) continue;
                var candidate=new Route(feet,facing,Math.min(MAX_RISE,height-1.5));
                if(clear(candidate)) {route=candidate;best=distance;}
            }
        }
    }

    /** Aim just inside the near face. The supporting log can hide the centre while that face is exposed. */
    public Vec3 nestAim(BlockPos nest) {
        var centre=Vec3.atCenterOf(nest);
        if(!bear.isTreeClimbing()||route==null||!route.feet.relative(route.facing).atY(nest.getY()).equals(nest))
            return centre;
        return centre.relative(route.facing.getOpposite(),.499);
    }

    private boolean ready(BlockPos pos) {
        return bear.level().getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)!=null;
    }

    private static boolean upright(BlockState log) {
        return log.is(BlockTags.LOGS)&&log.getValueOrElse(BlockStateProperties.AXIS,Direction.Axis.Y)==Direction.Axis.Y;
    }

    /** A bear beside a short trunk can brace against it from the ground. Taller posts use approachNest. */
    public boolean canBraceBelow(BlockPos nest) {
        if(!bear.onGround()||bear.isTreeClimbing()||nest.getY()-bear.getY()>=3||!ready(nest)) return false;
        return upright(bear.level().getBlockState(nest.below()))&&upright(bear.level().getBlockState(nest.below(2)));
    }

    /** Check again as the bear moves. Neither a missing log nor a new obstacle becomes a ladder. */
    private boolean clear(Route path) {
        var level=bear.level();
        var at=path.feet;
        var tree=at.relative(path.facing);
        if(!ready(at)||!ready(tree)||!level.getWorldBorder().isWithinBounds(at)) return false;
        var ground=level.getBlockState(at.below());
        if(!ground.isFaceSturdy(level,at.below(),Direction.UP)||bear.getType().isBlockDangerous(ground)
                ||!ground.getFluidState().isEmpty()) return false;
        for(int i=0;i<=Math.ceil(path.rise);i++) if(!upright(level.getBlockState(tree.above(i)))) return false;
        for(int i=0;i<path.rise+bear.getBbHeight();i++) {
            var state=level.getBlockState(at.above(i));
            // A hive route can start in dry grass or ferns. Other passable blocks can snag or hurt the bear.
            if(state.isAir()||honey&&i<2&&(state.is(Blocks.SHORT_GRASS)||state.is(Blocks.TALL_GRASS)
                    ||state.is(Blocks.FERN)||state.is(Blocks.LARGE_FERN))) continue;
            return false;
        }
        return true;
    }

    /** A planned route must not pull a bear off a ledge where it can already reach the hive.
     * Once it grips the trunk, ascend must keep running to support its weight. */
    public boolean groundedApproach() {
        return route!=null&&bear.onGround()&&!bear.isTreeClimbing();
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
        // After harvest the raid no longer checks willingness. Yield motion to a new lead.
        if(bear.mayBeLeashed()||bear.onGround()||bear.getY()<=route.feet.getY()
                ||bear.getY()>route.feet.getY()+route.rise+.5
                ||dx*dx+dz*dz>.09||lowering++>=40||!clear(route)) {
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
