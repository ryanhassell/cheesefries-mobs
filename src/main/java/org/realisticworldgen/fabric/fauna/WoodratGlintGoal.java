package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** An empty-handed packrat pauses to nose a sparkling face. Only a short, open, level run. */
final class WoodratGlintGoal extends Goal {
    private static final Identifier BASALT=Identifier.fromNamespaceAndPath("realistic_worldgen","basalt_diamond_ore");
    private final CaveWoodrat rat;
    private long next;
    private Direction direction;
    private BlockPos face;
    private int ticks,sniff;

    WoodratGlintGoal(CaveWoodrat rat) {
        this.rat=rat;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    private BlockState read(BlockPos p) {
        var level=rat.level();
        return level.getWorldBorder().isWithinBounds(p)&&level.isLoaded(p)?level.getBlockState(p):null;
    }

    // Stop at the FIRST non-air block. An unavailable cell or a missing foothold ends the ray.
    static BlockPos visible(BlockPos feet,Direction dir,int reach,Function<BlockPos,BlockState> read) {
        for(int step=0;step<=reach&&step<=4;step++) {
            var pos=feet.relative(dir,step);
            var s=read.apply(pos);
            if(s==null)return null;
            if(!s.isAir()) {
                if(step==0)return null;
                return s.is(Blocks.AMETHYST_BLOCK)||s.is(Blocks.BUDDING_AMETHYST)||s.is(Blocks.DIAMOND_ORE)
                        ||s.is(Blocks.DEEPSLATE_DIAMOND_ORE)||BASALT.equals(BuiltInRegistries.BLOCK.getKey(s.getBlock()))
                        ?pos:null;
            }
            var floor=read.apply(pos.below());
            if(floor==null||!(WoodratDenTap.stone(floor)||floor.is(Blocks.SULFUR)))return null;
        }
        return null;
    }

    private boolean free() {
        var feet=rat.blockPosition();
        return rat.isAlive()&&!rat.isNoAi()&&!rat.isAlert()&&rat.hurtTime==0&&!rat.isOnFire()
                &&!rat.isPassenger()&&!rat.isVehicle()&&!rat.isLeashed()&&rat.getTarget()==null
                &&rat.onGround()&&!rat.isInWater()&&rat.getNavigation().isDone()&&rat.awake()
                &&!rat.carrying()&&rat.carried().isEmpty()&&!WildlifeCourtship.seeking(rat,rat.level().getGameTime())
                &&rat.getScale()<=1&&rat.getY()-feet.getY()<.001;
    }
    private boolean centered(Direction dir) {
        var feet=rat.blockPosition();
        return dir.getStepX()==0?Math.abs(rat.getX()-feet.getX()-.5)<=.29:Math.abs(rat.getZ()-feet.getZ()-.5)<=.29;
    }

    @Override public boolean canUse() {
        long now=rat.level().getGameTime();
        if(rat.level().isClientSide()||now<next||rat.home()==null)return false;
        next=now+40;
        if(!free()||!centered(Direction.NORTH)||!centered(Direction.EAST)
                ||rat.getDeltaMovement().horizontalDistanceSqr()>.025*.025)return false;
        var feet=rat.blockPosition();
        for(var dir:Direction.Plane.HORIZONTAL) {
            var hit=visible(feet,dir,4,this::read);
            if(hit==null||!hit.closerThan(rat.home(),24))continue;
            face=hit;
            direction=dir;
            return true;
        }
        return false;
    }

    @Override public void start() {
        ticks=sniff=0;
        next=rat.level().getGameTime()+1200;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {return face!=null&&ticks<75&&sniff<32;}
    @Override public void stop() {face=null;}

    @Override public void tick() {
        if(!canContinueToUse()||!free()) {stop();return;}
        var at=rat.blockPosition();
        int left=at.distManhattan(face);
        if(!centered(direction)||left>4||!at.relative(direction,left).equals(face)||!face.equals(visible(at,direction,left,this::read))) {
            stop();return;
        }
        ticks++;
        Vec3 stand=Vec3.atBottomCenterOf(face.relative(direction.getOpposite()))
                .add(-.08*direction.getStepX(),0,-.08*direction.getStepZ());
        float yaw=direction.toYRot();
        if(stand.distanceToSqr(rat.position())>.16*.16) {
            if(sniff>0) {stop();return;}
            // Turn before moving. Do not ask the pathfinder about adjacent chunks or detours.
            rat.setYRot(Mth.approachDegrees(rat.getYRot(),yaw,30));
            if(Math.abs(Mth.wrapDegrees(yaw-rat.getYRot()))<1)
                rat.getMoveControl().setWantedPosition(stand.x,stand.y,stand.z,.82);
            return;
        }
        // The model's muzzle follows body yaw. Sweep across the exposed face and settle square to it.
        float aim=yaw+14*(float)Math.sin(++sniff*Math.PI/16);
        rat.setYRot(Mth.approachDegrees(rat.getYRot(),aim,24));
        rat.setYHeadRot(rat.getYRot());
        rat.yBodyRot=rat.getYRot();
    }
}
