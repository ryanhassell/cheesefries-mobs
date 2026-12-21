package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;

/** BF-I6. An adult already standing beside loose, dry soil can throw dust over one shoulder.
 * The reach and the release point come from the adult trunk rig, including the bull scale. */
public final class ElephantDustGoal extends Goal {
    public static final int SCOOP=16,THROW=38,LAST=50,DURATION=64;
    static final int RETRY=100,COOLDOWN=2400;
    private final Elephant animal;
    private int next,tick;
    private Vec3 stand;
    private float yaw,scale;
    private BlockPos source;
    private BlockState soil;

    ElephantDustGoal(Elephant animal) {
        this.animal=animal;
        next=80+Math.floorMod(animal.getId()*37,RETRY);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    static boolean idle(boolean adult,boolean calm,Mind.Need need,MobBehaviour.Doing doing) {
        return adult&&calm&&doing==MobBehaviour.Doing.IDLE&&(need==Mind.Need.NONE||need==Mind.Need.COMPANY);
    }

    private boolean ready() {
        return animal.isAlive()&&!animal.isNoAi()&&animal.hurtTime==0&&animal.onGround()
                &&!animal.isOnFire()&&!animal.isInWater()&&!animal.isInLava()&&!animal.isPassenger()
                &&!animal.isVehicle()&&!animal.isInLove()&&!animal.isLeashed()&&animal.getMainHandItem().isEmpty()
                &&animal.digTick()<0&&animal.pushTick()<0&&animal.saltTick()<0&&animal.sprayTick()<0
                &&animal.getNavigation().isDone()&&animal.getDeltaMovement().horizontalDistanceSqr()<.015*.015
                &&idle(!animal.isBaby(),animal.calm(),animal.mind().need(),animal.doing());
    }

    static boolean loose(BlockState floor,BlockState cover) {
        return floor.is(Blocks.DIRT)||floor.is(Blocks.COARSE_DIRT)||floor.is(Blocks.SAND)||floor.is(Blocks.RED_SAND)
                ||floor.is(Blocks.GRASS_BLOCK)&&(cover.is(Blocks.SHORT_DRY_GRASS)||cover.is(Blocks.TALL_DRY_GRASS));
    }

    static boolean open(BlockState state) {
        return state.isAir()||state.is(Blocks.SHORT_DRY_GRASS)||state.is(Blocks.TALL_DRY_GRASS)
                ||state.is(Blocks.SHORT_GRASS)||state.is(Blocks.TALL_GRASS);
    }

    static Vec3 point(Vec3 feet,float yaw,double scale,int time) {
        Vec3 forward=ElephantSprayGoal.forward(yaw);
        if(time==SCOOP)return feet.add(forward.scale(3.062*scale)).add(0,.047*scale,0);
        double t=(time-THROW)/(double)(LAST-THROW);
        double side=-.455-.14*t;
        double height=3.19-.54*t+3.1*t*(1-t);
        return feet.add(forward.scale((2.731-2.35*t)*scale))
                .add(forward.z*side*scale,height*scale,-forward.x*side*scale);
    }

    static boolean puff(int time) {
        return time==SCOOP||time>=THROW&&time<=LAST&&(time-THROW)%2==0;
    }

    static boolean clear(Vec3 feet,float yaw,double scale,Predicate<BlockPos> open) {
        var end=feet.add(ElephantSprayGoal.forward(yaw).scale(4.2*scale)).add(0,3.9*scale,0);
        var area=new AABB(feet,end).inflate(.75*scale,0,.75*scale);
        for(var p:BlockPos.betweenClosed(BlockPos.containing(area.minX,area.minY+.01,area.minZ),
                BlockPos.containing(area.maxX,area.maxY,area.maxZ)))if(!open.test(p))return false;
        return true;
    }

    private boolean clear(ServerLevel level) {
        return clear(stand,yaw,scale,p->level.isLoaded(p)&&open(level.getBlockState(p)));
    }

    private boolean dry(ServerLevel level) {
        // A biome lookup for rain can sample across the nearest chunk boundary.
        int x=source.getX(),z=source.getZ();
        for(int cx=(x-4)>>4;cx<=(x+4)>>4;cx++)
            for(int cz=(z-4)>>4;cz<=(z+4)>>4;cz++)
                if(level.getChunkSource().getChunkNow(cx,cz)==null)return false;
        return level.isBrightOutside()&&level.canSeeSky(source.above())
                &&!level.isRainingAt(source.above());
    }

    @Override public boolean canUse() {
        if(animal.tickCount<next)return false;
        next=animal.tickCount+RETRY;
        if(!(animal.level() instanceof ServerLevel level)||!ready())return false;
        scale=animal.getScale();
        if(scale!=1&&scale!=(float)Elephant.BULL_SCALE)return false;
        stand=animal.position();
        if(Math.abs(stand.y-Math.rint(stand.y))>.005)return false;
        yaw=animal.yBodyRot;
        source=BlockPos.containing(point(stand,yaw,scale,SCOOP)).below();
        if(!level.isLoaded(source))return false;
        soil=level.getBlockState(source);
        return loose(soil,level.getBlockState(source.above()))&&dry(level)&&clear(level);
    }

    @Override public void start() {
        tick=0;
        next=animal.tickCount+COOLDOWN+animal.getRandom().nextInt(1201);
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {
        return stand!=null&&tick<DURATION&&ready()&&animal.getScale()==scale
                &&stand.distanceToSqr(animal.position())<.0025&&Math.abs(Mth.wrapDegrees(animal.yBodyRot-yaw))<1
                &&animal.level() instanceof ServerLevel level&&level.isLoaded(source)&&level.getBlockState(source)==soil
                &&loose(soil,level.getBlockState(source.above()));
    }

    @Override public void tick() {
        // Running-only ticks may omit the selector's continuation check.
        if(!canContinueToUse()){stop();return;}
        var level=(ServerLevel)animal.level();
        if((tick%5==0||puff(tick))&&(!dry(level)||!clear(level))){stop();return;}
        animal.setDustTick(tick);
        if(puff(tick)) {
            Vec3 p=point(stand,yaw,scale,tick);
            if(level.hasNearbyAlivePlayer(p.x,p.y,p.z,40)) {
                var material=soil.is(Blocks.GRASS_BLOCK)?Blocks.DIRT.defaultBlockState():soil;
                double spread=tick==SCOOP?.04:.09+.012*(tick-THROW);
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,material),p.x,p.y,p.z,
                        2,spread,.045,spread,.018);
            }
        }
        tick++;
    }

    @Override public void stop() {
        stand=null;
        animal.setDustTick(-1);
    }
}
