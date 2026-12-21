package org.realisticworldgen.fabric.mob;

import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RiverOtter;

/** RL-34. A dependent pup closes the gap from ordinary family spacing to the
 * adult's jaws. The parent stays at the perch and owns the only handoff. */
public final class OtterPerchGoal extends Goal {
    private final RiverOtter pup;
    private UUID adult;
    private ItemStack fish;
    private long lastCall;
    private Vec3 order;

    public OtterPerchGoal(RiverOtter pup) {
        this.pup=pup;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    static boolean perched(RiverOtter parent) {
        return parent.onGround()&&!parent.isInWater()&&!parent.isUnderWater();
    }

    // Only on a fresh bank offer. There is no search for a parent or for food.
    static OtterPerchGoal invite(RiverOtter parent,RiverOtter pup,ItemStack meal) {
        if(!clear(parent.level(),pup.getBoundingBox(),parent.position())||!parent.hasLineOfSight(pup)) return null;
        for(var wrapped:pup.getGoalSelector().getAvailableGoals()) {
            if(wrapped.getGoal() instanceof OtterPerchGoal goal) {
                goal.adult=parent.getUUID();
                goal.fish=meal;
                goal.lastCall=parent.level().getGameTime();
                return goal;
            }
        }
        return null;
    }

    boolean renew(ItemStack meal,long now) {
        if(fish!=meal||now-lastCall>2) return false;
        lastCall=now;
        return true;
    }

    void withdraw(ItemStack meal) {
        if(fish==meal) {adult=null;fish=null;}
    }

    /** Leave a forebody's length in front of the adult. A pup must never
     * have to walk off the bank into a pool to take the offered fish. */
    static Vec3 aim(Vec3 from,Vec3 to) {
        return new Vec3(to.x,from.y,to.z).add(from.subtract(to).multiply(1,0,1).normalize());
    }

    static boolean clear(LevelReader level,AABB body,Vec3 to) {
        var from=body.getBottomCenter();
        double d=from.distanceToSqr(to);
        if(d<=OtterProvision.REACH*OtterProvision.REACH||d>OtterProvision.RANGE*OtterProvision.RANGE||body.getYsize()>1
                ||Math.abs(to.y-from.y)>.7||body.getXsize()>1||body.getZsize()>1) return false;
        var lane=body.expandTowards(aim(from,to).subtract(from));
        var lo=BlockPos.containing(lane.minX,from.y-.01,lane.minZ);
        var hi=BlockPos.containing(lane.maxX-1e-6,from.y-.01,lane.maxZ-1e-6);
        if(Math.abs(lo.getY()+1-from.y)>.01||!level.hasChunksAt(lo,hi)) return false;
        for(var p:BlockPos.betweenClosed(lo,hi)) {
            var floor=level.getBlockState(p);
            if(!(floor.is(Blocks.STONE)||floor.is(Blocks.DIRT)||floor.is(Blocks.GRASS_BLOCK)
                    ||floor.is(Blocks.GRAVEL)||floor.is(Blocks.SAND)||floor.is(Blocks.COBBLESTONE)
                    ||floor.is(BlockTags.BASE_STONE_OVERWORLD)||floor.is(BlockTags.LOGS))
                    ||!level.getBlockState(p.above()).isAir()) return false;
        }
        return true;
    }

    private RiverOtter waiting() {
        if(adult==null||!(pup.level() instanceof ServerLevel level)) return null;
        if(level.getGameTime()-lastCall<=2&&level.getEntity(adult) instanceof RiverOtter parent
                &&parent.getMainHandItem()==fish&&parent.doing()==MobBehaviour.Doing.HAUL
                &&parent.pupForMeal()==pup&&pup.onGround()&&!pup.isInWater()&&!pup.horizontalCollision
                &&perched(parent)&&clear(level,pup.getBoundingBox(),parent.position())) return parent;
        withdraw(fish);
        return null;
    }

    @Override public boolean canUse() {return waiting()!=null;}
    @Override public boolean canContinueToUse() {return waiting()!=null;}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {pup.getNavigation().stop();}

    @Override public void tick() {
        var parent=waiting();
        if(parent==null) {stop();return;}
        order=aim(pup.position(),parent.position());
        pup.getLookControl().setLookAt(parent);
        pup.getMoveControl().setWantedPosition(order.x,order.y,order.z,RiverOtter.SPEED_CRUISE);
    }

    @Override public void stop() {
        var move=pup.getMoveControl();
        if(order!=null&&move.hasWanted()&&move.getSpeedModifier()==RiverOtter.SPEED_CRUISE
                &&move.getWantedX()==order.x&&move.getWantedY()==order.y&&move.getWantedZ()==order.z)
            move.setWantedPosition(pup.getX(),pup.getY(),pup.getZ(),0);
        order=null;
        withdraw(fish);
    }
}
