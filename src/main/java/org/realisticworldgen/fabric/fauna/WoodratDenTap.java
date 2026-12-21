package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.TradeRatGoal;

/** At the end of a trade run, test the new find against the den floor without releasing it. */
public final class WoodratDenTap extends Goal {
    public static final int FIRST=9,SECOND=19,DURATION=29;
    private final CaveWoodrat rat;
    private long readyAt;
    private Vec3 origin;
    private ItemStack held;
    private int lastTap;

    WoodratDenTap(CaveWoodrat rat) {
        this.rat=rat;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    static boolean arrival(long traded,long now,BlockPos home,Vec3 at) {
        // TradeRatGoal releases MOVE within 2.2 blocks of its home point.
        return traded>=0&&now>traded&&now-traded<=TradeRatGoal.HOME_GIVE_UP&&atHome(home,at);
    }
    private static boolean atHome(BlockPos home,Vec3 at) {
        return home!=null&&Math.abs(home.getY()-at.y)<=1&&at.distanceToSqr(Vec3.atBottomCenterOf(home))<=2.2*2.2;
    }
    // Let the return stride coast to a stop before the first dip. A push during either tap cancels it.
    static boolean steady(float age,double displacementSqr,double speedSqr) {
        return age<4?displacementSqr<.25*.25&&speedSqr<.20*.20
                :displacementSqr<.10*.10&&speedSqr<.025*.025;
    }

    // The lowest edge of the plate in the teeth is 7.88 model units forward.
    public static Vec3 contact(Vec3 at,float yaw,float scale) {
        double angle=Math.toRadians(yaw),reach=.493*scale;
        return at.add(-Math.sin(angle)*reach,0,Math.cos(angle)*reach);
    }
    private static boolean stone(BlockState s) {
        return s.is(Blocks.STONE)||s.is(Blocks.DEEPSLATE)||s.is(Blocks.TUFF)||s.is(Blocks.BASALT)
                ||s.is(Blocks.SMOOTH_BASALT)||s.is(Blocks.BLACKSTONE)||s.is(Blocks.ANDESITE)
                ||s.is(Blocks.GRANITE)||s.is(Blocks.DIORITE)||s.is(Blocks.CALCITE)||s.is(Blocks.DRIPSTONE_BLOCK);
    }
    private boolean clearFloor() {
        Level level=rat.level();
        BlockPos feet=rat.blockPosition();
        float scale=rat.getScale();
        if(scale<.5F||scale>1||rat.getY()-feet.getY()>.001||!level.isLoaded(feet)
                ||!stone(level.getBlockState(feet.below())))return false;
        // Leave space for the tail as well as the snout. Only check the local footprint.
        var at=new BlockPos.MutableBlockPos();
        double r=.61*scale;
        for(int x=Mth.floor(rat.getX()-r);x<=Mth.floor(rat.getX()+r);x++)
            for(int z=Mth.floor(rat.getZ()-r);z<=Mth.floor(rat.getZ()+r);z++) {
                at.set(x,feet.getY(),z);
                if(!level.isLoaded(at)||!level.getBlockState(at).isAir())return false;
            }
        var point=contact(rat.position(),rat.yBodyRot,scale);
        double edge=.064*scale;
        for(int x=Mth.floor(point.x-edge);x<=Mth.floor(point.x+edge);x++)
            for(int z=Mth.floor(point.z-edge);z<=Mth.floor(point.z+edge);z++)
                if(!stone(level.getBlockState(at.set(x,feet.getY()-1,z))))return false;
        return true;
    }
    private boolean calm() {
        return rat.isAlive()&&!rat.isNoAi()&&!rat.isAlert()&&rat.hurtTime==0&&!rat.isOnFire()
                &&!rat.isPassenger()&&!rat.isVehicle()&&!rat.isLeashed()&&rat.getTarget()==null
                &&rat.onGround()&&!rat.isInWater()&&rat.getNavigation().isDone()&&rat.awake()
                &&!WildlifeCourtship.seeking(rat,rat.level().getGameTime())
                &&rat.carrying()&&rat.carried().getCount()==1;
    }

    @Override public boolean canUse() {
        long now=rat.level().getGameTime();
        return now>=readyAt&&arrival(rat.tradedAt(),now,rat.home(),rat.position())
                &&calm()&&steady(0,0,rat.getDeltaMovement().horizontalDistanceSqr())&&clearFloor();
    }
    @Override public void start() {
        origin=rat.position();
        held=rat.carried();
        lastTap=0;
        long now=rat.level().getGameTime();
        readyAt=now+160;
        rat.denTap(now);
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {
        float age=rat.denTapTicks(0);
        return origin!=null&&age>=0&&rat.carried()==held&&calm()&&atHome(rat.home(),rat.position())
                &&steady(age,rat.position().distanceToSqr(origin),rat.getDeltaMovement().horizontalDistanceSqr())
                &&clearFloor();
    }
    @Override public void tick() {
        if(!canContinueToUse()) {stop();return;}
        int age=(int)rat.denTapTicks(0);
        if(age<4)origin=rat.position();
        if((age==FIRST||age==SECOND)&&lastTap!=age&&!rat.isSilent()) {
            lastTap=age;
            var at=contact(rat.position(),rat.yBodyRot,rat.getScale());
            var floor=rat.level().getBlockState(BlockPos.containing(at).below());
            floor.getSounds(rat.level()).hitSound().ifPresent(sound->
                    rat.level().playSound(null,at.x,at.y,at.z,sound.value(),
                            SoundSource.NEUTRAL,.20F,age==FIRST?1.35F:1.55F));
        }
    }
    @Override public void stop() {
        origin=null;
        held=null;
        rat.denTap(-1);
    }
}
