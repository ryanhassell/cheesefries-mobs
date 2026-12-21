package org.realisticworldgen.fabric;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.planet.Year;

/** RL-25. One short lie-up on a dry bank during a mild night. No digging or block placement. */
final class OtterNightRest extends Goal {
    private final RiverOtter otter;
    private final Stay stay=new Stay();
    private long check;
    private BlockPos bank;
    private Path path;
    private int approach;
    private boolean claimed;

    OtterNightRest(RiverOtter otter) {
        this.otter=otter;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    // Consume the opportunity on arrival, never on a failed path. A fright ends this night's stay.
    static final class Stay {
        private long night=Long.MIN_VALUE;
        private int remaining;
        boolean due(long clock) {return night!=Math.floorDiv(clock,Year.TICKS_A_DAY);}
        void arrive(long clock,int duration) {
            night=Math.floorDiv(clock,Year.TICKS_A_DAY);
            remaining=duration;
        }
        boolean settled() {return remaining>0;}
        boolean tick(long clock) {
            if(due(clock)||remaining<=1) return false;
            remaining--;
            return true;
        }
        void leave() {remaining=0;}
    }

    /** One clear block on a full natural ledge next to open water at the foot of the bank. */
    static boolean suitable(LevelReader level,BlockPos feet) {
        var bed=feet.below();
        if(!level.hasChunkAt(feet)||!level.getBlockState(feet).isAir()
                ||!level.getBlockState(feet.above()).isAir()) return false;
        var floor=level.getBlockState(bed);
        if(!(floor.is(Blocks.GRASS_BLOCK)||floor.is(Blocks.DIRT)||floor.is(BlockTags.SAND)
                ||floor.is(Blocks.SAND)||floor.is(Blocks.GRAVEL)||floor.is(Blocks.STONE))
                ||!floor.isFaceSturdy(level,bed,Direction.UP)) return false;
        for(var side:Direction.Plane.HORIZONTAL) {
            var edge=bed.relative(side);
            if(!level.hasChunkAt(edge)) continue;
            var water=level.getBlockState(edge);
            if(water.is(Blocks.WATER)&&!water.getFluidState().isFalling()
                    &&water.getFluidState().getOwnHeight()>=.5&&level.getBlockState(edge.above()).isAir()) return true;
        }
        return false;
    }

    static boolean willing(float fed,boolean baby,boolean free,int air) {
        return !baby&&free&&fed>=RiverOtter.HUNGRY&&air>=RiverOtter.MAX_AIR/2+80;
    }

    private boolean ready() {
        return otter.activity()==OtterRhythm.NIGHT&&otter.isAlive()&&!otter.isNoAi()&&!otter.mayBeLeashed()
                &&!otter.isPassenger()&&!otter.isVehicle()&&!otter.isOnFire()&&otter.hurtTime==0
                &&otter.getBbWidth()<=1&&!otter.isUnderWater()&&otter.mayRestOnBank();
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public boolean canUse() {
        if(!(otter.level() instanceof ServerLevel level)||level.getGameTime()<check) return false;
        check=level.getGameTime()+80+Math.floorMod(otter.getId(),41);
        if(!stay.due(level.getDefaultClockTime())||otter.doing()!=Doing.IDLE||!ready()) return false;
        if(!otter.isInWater()&&!otter.onGround()) return false;
        var at=otter.blockPosition();
        bank=otter.isInWater()?OtterReach.shore(level,at):at;
        return bank!=null&&suitable(level,bank);
    }

    // Path navigation pads an eight-block search by eight more blocks.
    static boolean routeLoaded(LevelReader level,BlockPos from) {
        return level.hasChunksAt(from.offset(-16,0,-16),from.offset(16,0,16));
    }

    @Override public void start() {
        var level=otter.level();
        claimed=Spots.Claims.of(level).claim(bank,LooseSpots.HAUL_OUT,otter.getUUID(),1,level.getGameTime());
        if(!claimed) return;
        approach=100;
        if(arrived()) {path=otter.getNavigation().getPath();return;}
        if(!routeLoaded(level,otter.blockPosition())) {stop();return;}
        var nav=otter.getNavigation();
        var route=nav.createPath(bank,0,8);
        if(route==null||!route.canReach()||!nav.moveTo(route,RiverOtter.SPEED_FOLLOW)) {stop();return;}
        path=nav.getPath();
    }

    private boolean arrived() {
        return otter.onGround()&&!otter.isInWater()&&otter.blockPosition().equals(bank)
                &&otter.position().closerThan(Vec3.atBottomCenterOf(bank),.7);
    }

    @Override public boolean canContinueToUse() {
        return claimed&&ready()&&otter.level().hasChunkAt(bank)
                &&(stay.settled()?otter.doing()==Doing.GROOM&&arrived():otter.doing()==Doing.IDLE&&approach>0);
    }

    @Override public void tick() {
        if(!canContinueToUse()) {stop();return;}
        var level=otter.level();
        if(otter.tickCount%20==0&&(!suitable(level,bank)
                ||!Spots.Claims.of(level).refresh(bank,LooseSpots.HAUL_OUT,otter.getUUID(),level.getGameTime()))) {
            stop();return;
        }
        long clock=level.getDefaultClockTime();
        if(!stay.settled()) {
            var nav=otter.getNavigation();
            if(nav.getPath()!=path) {stop();return;}
            if(!arrived()) {
                if(nav.isDone()||--approach<=0) stop();
                return;
            }
            if(!suitable(level,bank)) {stop();return;}
            nav.stop();
            path=null;
            otter.getMoveControl().setWantedPosition(otter.getX(),otter.getY(),otter.getZ(),0);
            stay.arrive(clock,600+otter.getRandom().nextInt(601));
            otter.setDoing(Doing.GROOM);
            return;
        }
        if(!stay.tick(clock)) stop();
    }

    @Override public void stop() {
        if(claimed) Spots.Claims.of(otter.level()).release(bank,LooseSpots.HAUL_OUT,otter.getUUID());
        if(path!=null&&otter.getNavigation().getPath()==path) {
            otter.getNavigation().stop();
            otter.getMoveControl().setWantedPosition(otter.getX(),otter.getY(),otter.getZ(),0);
        }
        if(stay.settled()&&otter.doing()==Doing.GROOM) otter.setDoing(Doing.IDLE);
        stay.leave();
        claimed=false;
        bank=null;
        path=null;
    }
}
