package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.season.FaunaClimate;
import org.realisticworldgen.planet.season.SeasonCalendar;

import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.function.BiFunction;

/** A tame bear walks to the owner's actual bed only after the pair come home.
 * Sleeping is a seasonal activity. Never set vanilla Sitting or occupy a player's bed. */
final class CompanionDenGoal extends Goal {
    private static final int HOME=16, RETRY=80, RECHECK=40;
    private final BrownBear bear;
    private final BiFunction<ServerLevel,BlockPos,FaunaClimate.Reading> climate;
    private BlockPos resume,head,foot;
    private Path route;
    private int next,check,walking;
    private boolean asleep;

    CompanionDenGoal(BrownBear bear) {this(bear,FaunaClimate::at);}
    CompanionDenGoal(BrownBear bear,BiFunction<ServerLevel,BlockPos,FaunaClimate.Reading> climate) {
        this.bear=bear;
        this.climate=climate;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    BlockPos restingAt() {return asleep?head:resume;}
    void restore(BlockPos pos) {resume=pos;next=0;}
    void wake() {resume=null;next=bear.tickCount+20*60;}

    private static boolean loaded(ServerLevel level,BlockPos pos) {
        return level.isInWorldBounds(pos)&&level.getWorldBorder().isWithinBounds(pos)
                &&level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)!=null;
    }

    // Resolve the head from either half. Do not read blocks at a remote spawn point.
    private BlockPos home(ServerLevel level,BlockPos remembered) {
        BlockPos pos=remembered;
        if(bear.getOwner() instanceof ServerPlayer owner) {
            var spawn=owner.getRespawnConfig();
            if(spawn==null||spawn.forced()||spawn.respawnData().dimension()!=level.dimension())return null;
            pos=spawn.respawnData().pos();
            if(remembered==null&&(!owner.isAlive()||owner.isSpectator()||owner.level()!=level
                    ||pos.distToCenterSqr(owner.position())>HOME*HOME))return null;
        } else if(remembered==null||bear.getOwnerReference()==null)return null;
        if(pos.distToCenterSqr(bear.position())>HOME*HOME||!loaded(level,pos))return null;
        var state=level.getBlockState(pos);
        if(!(state.getBlock() instanceof AbstractBedBlock bed))return null;
        var other=pos.relative(AbstractBedBlock.getConnectedDirection(state));
        if(!loaded(level,other))return null;
        var mate=level.getBlockState(other);
        if(!mate.is(bed)||state.getValue(AbstractBedBlock.PART)==mate.getValue(AbstractBedBlock.PART)
                ||state.getValue(AbstractBedBlock.FACING)!=mate.getValue(AbstractBedBlock.FACING))return null;
        var pillow=state.getValue(AbstractBedBlock.PART)==BedPart.HEAD?pos:other;
        if(remembered!=null&&!pillow.equals(remembered))return null;
        if(!bed.getBedRule(level,pillow).canSetSpawn(level))return null;
        var weather=climate.apply(level,pillow);
        if(weather.noWinter()||weather.season()!=SeasonCalendar.Season.WINTER)return null;
        foot=pillow.equals(pos)?other:pos;
        return pillow;
    }

    private boolean suitable(ServerLevel level,Vec3 feet,boolean vacant) {
        var pos=BlockPos.containing(feet);
        if(pos.getY()!=head.getY()||Math.abs(pos.getY()-feet.y)>.12)return false;
        double distance=Math.min(pos.distSqr(head),pos.distSqr(foot));
        // Leave the adjacent blocks free for getting out of bed.
        if(distance<4||distance>12||!loaded(level,pos)||!loaded(level,pos.below()))return false;
        var floor=level.getBlockState(pos.below());
        if(!floor.isFaceSturdy(level,pos.below(),Direction.UP)||bear.getType().isBlockDangerous(floor)
                ||floor.getBlock() instanceof QuicksandBlock||!floor.getFluidState().isEmpty()
                ||floor.is(Blocks.POWDER_SNOW)||floor.is(Blocks.MAGMA_BLOCK))return false;
        var box=bear.getDimensions(bear.getPose()).makeBoundingBox(feet);
        if(!loaded(level,BlockPos.containing(box.minX,box.minY,box.minZ))
                ||!loaded(level,BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                ||!level.noCollision(bear,box)||!level.getWorldBorder().isWithinBounds(box))return false;
        if(level.getBlockStates(box.deflate(1e-6)).anyMatch(s->!s.getFluidState().isEmpty()
                ||s.is(BlockTags.PORTALS)||s.is(BlockTags.INVALID_SPAWN_INSIDE)||s.is(Blocks.POWDER_SNOW)
                ||s.getBlock() instanceof QuicksandBlock||bear.getType().isBlockDangerous(s)))return false;
        if(vacant&&!level.getEntitiesOfClass(LivingEntity.class,box.inflate(.22),
                other->other!=bear&&other.isAlive()&&!other.isSpectator()).isEmpty())return false;
        // Another room, including the far side of a thin wall, is not a bedside.
        return level.clip(new ClipContext(feet.add(0,.7,0),Vec3.atBottomCenterOf(head).add(0,.8,0),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,bear)).getType()==HitResult.Type.MISS;
    }

    @Override public boolean canUse() {
        if(bear.tickCount<next||!(bear.level() instanceof ServerLevel level))return false;
        next=bear.tickCount+RETRY;
        var saved=resume;
        resume=null;
        if(!bear.readyForWinterRest())return false;
        head=home(level,saved);
        if(head==null)return false;
        route=null;
        if(suitable(level,bear.position(),true))return true;
        if(saved!=null)return false;
        var spots=new LinkedHashSet<BlockPos>();
        for(int dx=-4;dx<=4;dx++)for(int dz=-4;dz<=4;dz++) {
            var pos=head.offset(dx,0,dz);
            if(suitable(level,Vec3.atBottomCenterOf(pos),true))spots.add(pos);
        }
        if(spots.isEmpty())return false;
        route=bear.getNavigation().createPath(spots,0);
        return route!=null&&route.canReach()&&spots.contains(route.getTarget());
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        walking=0;
        check=bear.tickCount+RECHECK;
        bear.getNavigation().stop();
        if(route!=null)bear.getNavigation().moveTo(route,.95);
        else settle();
    }

    private void settle() {
        asleep=true;
        bear.getNavigation().stop();
        bear.setDoingPhase(0);
        bear.setDoing(MobBehaviour.Doing.SLEEP);
    }

    @Override public boolean canContinueToUse() {
        if(head==null||!bear.readyForWinterRest()||!(bear.level() instanceof ServerLevel level))return false;
        if(!asleep&&(walking>=200||!(bear.getOwner() instanceof ServerPlayer owner)
                ||!owner.isAlive()||owner.isSpectator()||head.distToCenterSqr(owner.position())>HOME*HOME
                ||bear.getNavigation().isDone()&&!suitable(level,bear.position(),true)))return false;
        if(bear.tickCount<check)return true;
        check=bear.tickCount+RECHECK;
        return home(level,head)!=null&&(!asleep||suitable(level,bear.position(),false));
    }

    @Override public void tick() {
        if(asleep)return;
        walking++;
        if(bear.level() instanceof ServerLevel level&&bear.onGround()&&bear.readyForWinterRest()
                &&suitable(level,bear.position(),true)&&home(level,head)!=null)settle();
    }

    @Override public void stop() {
        bear.getNavigation().stop();
        if(asleep&&bear.doing()==MobBehaviour.Doing.SLEEP&&!bear.isOrderedToSit())bear.setDoing(MobBehaviour.Doing.IDLE);
        asleep=false;
        head=foot=null;
        route=null;
        next=Math.max(next,bear.tickCount+RETRY);
    }
}
