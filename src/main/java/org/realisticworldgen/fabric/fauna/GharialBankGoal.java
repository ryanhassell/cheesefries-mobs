package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A gharial already resting beside open water lifts its snout and gapes in the sun.
 * A close observer makes it shut its jaws. The fish sweep always takes precedence. */
final class GharialBankGoal extends Goal {
    static final int RETRY=80, CHECK=6, DURATION=180;
    private final Gharial animal;
    private int next,age;
    private Vec3 stand;
    private float yaw;
    private BlockPos feet,water;

    GharialBankGoal(Gharial animal) {
        this.animal=animal;
        next=40+Math.floorMod(animal.getId()*37,RETRY);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    static float ease(float value,boolean basking,int strokeAge) {
        return strokeAge!=0?0:Mth.approach(value,basking?1:0,basking?.05F:.2F);
    }

    static boolean bank(BlockState floor) {
        return floor.is(Blocks.SAND)||floor.is(Blocks.RED_SAND)||floor.is(Blocks.GRAVEL);
    }

    static boolean disturbs(double distanceSqr,boolean sneaking,boolean sprinting) {
        return distanceSqr<(sneaking&&!sprinting?4:25);
    }

    private boolean undisturbed(ServerLevel level) {
        return level.getNearestPlayer(stand.x,stand.y,stand.z,5,e->e instanceof Player p&&p.isAlive()
                &&!p.isCreative()&&!p.isSpectator()&&disturbs(p.distanceToSqr(animal),p.isShiftKeyDown(),p.isSprinting()))==null;
    }

    private boolean resting() {
        return animal.isAlive()&&!animal.isNoAi()&&!animal.isOnFire()&&animal.hurtTime==0
                &&animal.onGround()&&!animal.isInWater()&&!animal.isInLava()&&animal.getAirSupply()>=2500
                &&!animal.isPassenger()&&!animal.isVehicle()&&!animal.isLeashed()&&animal.getScale()==1
                &&animal.stroke()==0&&animal.getTarget()==null&&animal.getNavigation().isDone()
                &&animal.getDeltaMovement().horizontalDistanceSqr()<.015*.015;
    }

    static boolean clear(Vec3 stand,float yaw,Predicate<BlockPos> open) {
        double a=Math.toRadians(yaw);
        double sin=Math.sin(a),cos=Math.cos(a);
        var end=stand.add(-2.03*sin,0,2.03*cos);
        // A turned snout sweeps up to one block sideways while straightening.
        // Include small shifts in body position and yaw between checks.
        var area=new AABB(stand,end).inflate(Math.abs(cos)+.10,0,Math.abs(sin)+.10);
        for(var p:BlockPos.betweenClosed(BlockPos.containing(area.minX,stand.y+.01,area.minZ),
                BlockPos.containing(area.maxX,stand.y+.01,area.maxZ)))if(!open.test(p))return false;
        return true;
    }

    private boolean sunny(ServerLevel level) {
        if(!level.isBrightOutside()||!level.isLoaded(feet)||!bank(level.getBlockState(feet.below()))
                ||!level.canSeeSky(feet))return false;
        // The biome sample for rain may straddle a chunk border.
        int x=feet.getX(),z=feet.getZ();
        for(int cx=(x-4)>>4;cx<=(x+4)>>4;cx++)
            for(int cz=(z-4)>>4;cz<=(z+4)>>4;cz++)
                if(level.getChunkSource().getChunkNow(cx,cz)==null)return false;
        return !level.isRainingAt(feet);
    }

    private static boolean edge(ServerLevel level,BlockPos water) {
        return level.isLoaded(water)&&level.getBlockState(water).is(Blocks.WATER)
                &&level.getBlockState(water.above()).isAir();
    }

    private boolean lookout(ServerLevel level) {
        return clear(stand,yaw,p->level.isLoaded(p)&&level.getBlockState(p).isAir())&&undisturbed(level);
    }

    @Override public boolean canUse() {
        if(animal.tickCount<next)return false;
        next=animal.tickCount+RETRY;
        if(!(animal.level() instanceof ServerLevel level)||!resting())return false;
        stand=animal.position();
        if(Math.abs(stand.y-Math.rint(stand.y))>.005)return false;
        feet=BlockPos.containing(stand.add(0,.01,0));
        yaw=animal.yBodyRot;
        if(!sunny(level))return false;
        for(Direction side:Direction.Plane.HORIZONTAL) {
            for(int i=1;i<=3;i++) {
                BlockPos p=feet.relative(side,i);
                if(!level.isLoaded(p)||!level.getBlockState(p).isAir())break;
                if(edge(level,p.below())) {
                    water=p.below();
                    return lookout(level);
                }
            }
        }
        return false;
    }

    @Override public void start() {
        age=0;
        next=animal.tickCount+900+animal.getRandom().nextInt(901);
        animal.setBasking(true);
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {
        return animal.basking()&&age<DURATION&&resting()&&stand.distanceToSqr(animal.position())<.0025
                &&Math.abs(Mth.wrapDegrees(animal.yBodyRot-yaw))<1;
    }

    @Override public void tick() {
        // Selector running-only ticks can skip the continuation check.
        if(!canContinueToUse()){stop();return;}
        if(++age%CHECK!=0)return;
        if(!(animal.level() instanceof ServerLevel level)||!sunny(level)||!edge(level,water)||!lookout(level))stop();
    }

    @Override public void stop() {
        animal.setBasking(false);
    }
}
