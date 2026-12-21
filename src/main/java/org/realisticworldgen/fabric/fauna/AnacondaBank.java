package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.BaskGoal;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Spots;

/** LF2-B7. A full snake can slide from still shallows onto a level sunny bank. */
final class AnacondaBank extends Goal {
    private final Anaconda snake;
    private Route route;
    private Spots.Claims claims;
    private int retry,steps,left,blocked;
    private boolean settled;

    AnacondaBank(Anaconda snake) {
        this.snake=snake;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    private static boolean pool(LevelReader level,BlockPos p) {
        if(!level.hasChunkAt(p))return false;
        var water=level.getBlockState(p.below());
        return water.is(Blocks.WATER)&&water.getFluidState().isSource()&&level.getBlockState(p).isAir();
    }
    private static boolean ground(LevelReader level,BlockPos p) {
        if(!level.hasChunkAt(p)||!level.getBlockState(p).isAir())return false;
        var floor=level.getBlockState(p.below());
        return floor.is(Blocks.GRASS_BLOCK)||floor.is(Blocks.DIRT)||floor.is(Blocks.MUD)
                ||floor.is(Blocks.CLAY)||floor.is(Blocks.SAND)||floor.is(Blocks.GRAVEL)||floor.is(Blocks.STONE);
    }

    // The root is 1.12 blocks across. Leave space at both sides and one block inland.
    record Route(BlockPos from,Direction dir,int steps) {
        BlockPos bed() {return from.relative(dir,steps);}
        boolean clear(LevelReader level) {
            var side=dir.getClockWise();
            for(int i=0;i<=steps+1;i++)for(int j=-1;j<=1;j++) {
                var p=from.relative(dir,i).relative(side,j);
                boolean wet=i<steps-1;
                if(!(wet?pool(level,p):ground(level,p)))return false;
            }
            return level.canSeeSky(bed());
        }
        boolean contains(Vec3 pos) {
            double x=pos.x-from.getX()-.5,z=pos.z-from.getZ()-.5;
            double along=x*dir.getStepX()+z*dir.getStepZ();
            return along>=-.51&&along<=steps+.5&&Math.abs(pos.y-from.getY())<=.65
                    &&Math.abs(x*dir.getStepZ()-z*dir.getStepX())<=.51;
        }
    }
    static Route find(LevelReader level,Vec3 feet,boolean wet) {
        var here=BlockPos.containing(feet.x,Math.rint(feet.y),feet.z);
        if(wet&&!pool(level,here))return null;
        for(var dir:Direction.Plane.HORIZONTAL) {
            int distance=1;
            if(wet)while(distance<=3&&pool(level,here.relative(dir,distance)))distance++;
            if(distance>3)continue;
            var route=new Route(wet?here:here.relative(dir.getOpposite(),2),dir,distance+1);
            if(route.clear(level))return route;
        }
        return null;
    }
    private boolean calm() {
        return snake.canBask()&&snake.isAlive()&&!snake.isNoAi()&&!snake.isPassenger()&&!snake.isVehicle()
                &&!snake.isLeashed()&&!snake.isOnFire()&&!snake.isInLava()&&snake.hurtTime==0
                &&snake.getAirSupply()>110&&snake.getTarget()==null;
    }
    private boolean sunny() {
        var level=snake.level();
        return level.hasChunkAt(route.bed())&&BaskGoal.sunUp(level.getDefaultClockTime(),level.isRainingAt(route.bed()),1000,11000);
    }
    @Override public boolean canUse() {
        if(snake.tickCount<retry||snake.mode()!=Anaconda.FED||!calm())return false;
        retry=snake.tickCount+100+snake.getRandom().nextInt(61);
        var level=snake.level();
        if(!BaskGoal.sunUp(level.getDefaultClockTime(),false,1000,11000)
                ||!snake.isInWater()&&!snake.onGround())return false;
        route=find(level,snake.position(),snake.isInWater());
        return route!=null&&sunny()&&Spots.Claims.of(level).free(route.bed(),LooseSpots.HAUL_OUT,snake.getUUID(),1,level.getGameTime());
    }
    @Override public void start() {
        var level=snake.level();
        claims=Spots.Claims.of(level);
        if(route==null||!calm()||!route.contains(snake.position())||!sunny()||!route.clear(level)
                ||!claims.claim(route.bed(),LooseSpots.HAUL_OUT,snake.getUUID(),1,level.getGameTime())) {
            claims=null;
            route=null;
            return;
        }
        snake.getNavigation().stop();
        snake.getMoveControl().setWait();
        steps=blocked=0;
        settled=false;
        left=300+snake.getRandom().nextInt(301);
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {
        return route!=null&&calm()&&route.contains(snake.position())&&claims==Spots.Claims.of(snake.level())
                &&(settled?left>0&&snake.mode()==Anaconda.BASK:steps<60);
    }
    @Override public void tick() {
        var level=snake.level();
        if(!canContinueToUse()||!sunny()||!ground(level,route.bed())
                ||((!settled||steps%10==0)&&!route.clear(level))
                ||(steps%20==0&&!claims.refresh(route.bed(),LooseSpots.HAUL_OUT,snake.getUUID(),level.getGameTime()))) {
            stop();
            return;
        }
        steps++;
        var target=Vec3.atBottomCenterOf(route.bed());
        var v=target.subtract(snake.position());
        double d=v.horizontalDistance();
        if(d<.28&&snake.onGround()&&!snake.isInWater()) {
            if(!settled) {
                snake.bask(true);
                settled=true;
            }
            left--;
            return;
        }
        if(settled||(snake.horizontalCollision&&++blocked>6)) {stop();return;}
        if(d>.05) {
            float yaw=(float)Math.toDegrees(Math.atan2(-v.x,v.z));
            snake.setYRot(yaw);
            snake.setYHeadRot(yaw);
            snake.setYBodyRot(yaw);
        }
        double factor=Math.min(.45,.115/Math.max(d,.01));
        // Water contact ends just below the rim. Finish the small step even on that dry tick.
        double rise=snake.getDeltaMovement().y;
        if(!snake.onGround()&&d>1.8&&d<2.45)rise=Math.clamp(v.y+.03,0,.12);
        snake.setDeltaMovement(v.x*factor,rise,v.z*factor);
    }
    @Override public void stop() {
        if(claims==null)return;
        claims.release(route.bed(),LooseSpots.HAUL_OUT,snake.getUUID());
        claims=null;
        snake.bask(false);
        route=null;
        retry=snake.tickCount+600+snake.getRandom().nextInt(401);
    }
}
