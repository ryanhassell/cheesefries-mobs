package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.UUID;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;

/** Spray the last mouthful over the forehead. One calf can copy a spray it saw.
 * It only gets droplets if it can dip its own trunk in the water. */
public final class ElephantSprayGoal extends Goal {
    public static final int DIP=12,JET=34,LAST=44,DURATION=64;
    static final int FRESH=80,WAIT=6,REMEMBER=36,COOLDOWN=1200;
    static final double WATCH=7,SCOOP=.827;
    // Waterline envelope of the two lowest calf trunk sections through the
    // whole dip, padded for the last degree of turning and uneven footing.
    public static final double DIP_NEAR=.70,DIP_FAR=1.02,DIP_HALF_WIDTH=.09;
    private final Elephant animal;
    private long next,lastDrink=-1;
    private Lesson lesson;
    private BlockPos water;
    private Vec3 stand;
    private float yaw;
    private int turn,tick;
    private boolean calf;

    ElephantSprayGoal(Elephant animal) {
        this.animal=animal;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    record Lesson(UUID adult,long seen) {
        boolean recent(long now) {return now>=seen+WAIT&&now<=seen+REMEMBER;}
    }

    static boolean fresh(long drank,long used,long now) {
        return drank>=0&&drank>used&&now>=drank&&now-drank<=FRESH;
    }

    static boolean free(boolean calm,boolean grounded,boolean busy,Mind.Need need,MobBehaviour.Doing doing) {
        return calm&&grounded&&!busy&&doing==MobBehaviour.Doing.IDLE
                &&need!=Mind.Need.REST&&need!=Mind.Need.SAFETY&&need!=Mind.Need.THIRST;
    }

    private boolean ready() {
        return animal.isAlive()&&!animal.isNoAi()&&animal.hurtTime==0&&!animal.isOnFire()
                &&free(animal.calm(),animal.onGround()&&!animal.isInWater()&&!animal.isInLava(),
                animal.isPassenger()||animal.isVehicle()||animal.isLeashed()||animal.isInLove()
                        ||!animal.getMainHandItem().isEmpty()||animal.saltTick()>=0
                        ||animal.digTick()>=0||animal.pushTick()>=0||animal.getNavigation().isInProgress(),
                animal.mind().need(),animal.doing())&&animal.getDeltaMovement().horizontalDistanceSqr()<.015*.015;
    }

    static Vec3 forward(float yaw) {
        double angle=Math.toRadians(yaw);
        return new Vec3(-Math.sin(angle),0,Math.cos(angle));
    }

    static boolean nearBank(Vec3 feet,BlockPos source) {
        return source!=null&&Math.abs(feet.y-source.getY()-1)<1.1
                &&feet.subtract(Vec3.atCenterOf(source)).horizontalDistanceSqr()<=3*3;
    }

    private static boolean open(ServerLevel level,BlockPos cell) {
        return level.isLoaded(cell)&&level.getBlockState(cell).is(Blocks.WATER)
                &&level.getFluidState(cell).isSource()&&level.getBlockState(cell.above()).isAir();
    }

    /** Check a few bearings from where the calf is already standing. No walk or water claim. */
    static Float scoop(Vec3 feet,float facing,Predicate<BlockPos> water) {
        for(int i=0;i<12;i++) {
            float angle=facing+(i%2==0?1:-1)*((i+1)/2)*30;
            if(fitsWater(feet,angle,water)) return angle;
        }
        return null;
    }

    /** At most four cells. A wet center alone still lets the back edge cut into the bank. */
    static boolean fitsWater(Vec3 feet,float yaw,Predicate<BlockPos> water) {
        if(Math.abs(feet.y-Math.rint(feet.y))>.025) return false;
        Vec3 aim=forward(yaw);
        Vec3 near=feet.add(aim.scale(DIP_NEAR)).add(0,-.15,0);
        Vec3 far=feet.add(aim.scale(DIP_FAR)).add(0,-.15,0);
        var box=new AABB(near,far).inflate(Math.abs(aim.z)*DIP_HALF_WIDTH,0,Math.abs(aim.x)*DIP_HALF_WIDTH);
        for(var cell:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),
                BlockPos.containing(box.maxX,box.maxY,box.maxZ)))
            if(!water.test(cell))return false;
        return true;
    }

    static BlockPos dipCell(Vec3 feet,float yaw) {
        return BlockPos.containing(feet.add(forward(yaw).scale(SCOOP)).add(0,-.15,0));
    }

    private float towards(Vec3 target) {
        return (float)Math.toDegrees(Math.atan2(animal.getX()-target.x,target.z-animal.getZ()));
    }

    private Elephant teacher(ServerLevel level) {
        if(lesson==null||!(level.getEntity(lesson.adult) instanceof Elephant adult)) return null;
        double d=animal.distanceToSqr(adult);
        return adult.isAlive()&&!adult.isBaby()&&adult.calm()&&d>=3*3&&d<=WATCH*WATCH
                &&animal.hasLineOfSight(adult)?adult:null;
    }

    @Override public boolean canUse() {
        if(!(animal.level() instanceof ServerLevel level)) return false;
        long now=level.getGameTime();
        if(now<next) return false;
        calf=animal.isBaby();
        if(calf) {
            if(lesson==null) return false;
            if(now>lesson.seen+REMEMBER) lesson=null;
            if(lesson==null||!lesson.recent(now)||!ready()) return false;
            var adult=teacher(level);
            if(adult==null) return false;
            float look=towards(adult.position());
            Float wet=animal.getScale()==1?scoop(animal.position(),look,c->open(level,c)):null;
            yaw=wet==null?look:wet;
            water=wet==null?null:dipCell(animal.position(),yaw);
        } else {
            lesson=null;
            if(!fresh(animal.mind().drankAt(),lastDrink,now)||!ready()) return false;
            water=animal.mind().water();
            if(!nearBank(animal.position(),water)||!open(level,water)) return false;
            yaw=towards(Vec3.atCenterOf(water));
        }
        return clear(level);
    }

    /** Keep the entire lift and the short arc over the forehead out of solid blocks. */
    private boolean clear(ServerLevel level) {
        double scale=animal.getScale();
        Vec3 end=animal.position().add(forward(yaw).scale((calf?1.4:4.1)*scale))
                .add(0,(calf?1.35:4.0)*scale,0);
        double radius=(calf?.11:.24)*scale;
        var sweep=new AABB(animal.position(),end).inflate(radius,0,radius);
        for(var p:BlockPos.betweenClosed(BlockPos.containing(sweep.minX,sweep.minY+.025,sweep.minZ),
                BlockPos.containing(sweep.maxX,sweep.maxY,sweep.maxZ))) {
            if(!level.isLoaded(p)||!level.getBlockState(p).getCollisionShape(level,p).isEmpty()
                    ||!level.getFluidState(p).isEmpty()) return false;
        }
        return true;
    }

    @Override public void start() {
        stand=animal.position();
        next=animal.level().getGameTime()+COOLDOWN;
        if(!calf) lastDrink=animal.mind().drankAt();
        tick=turn=0;
        animal.getNavigation().stop();
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {
        if(stand==null||tick>=DURATION||turn>=20||animal.isBaby()!=calf||!ready()
                ||stand.distanceToSqr(animal.position())>=.0025||!(animal.level() instanceof ServerLevel level))return false;
        if(!calf)return open(level,water);
        return teacher(level)!=null&&(water==null||animal.getScale()==1&&water.equals(dipCell(animal.position(),yaw))
                &&fitsWater(animal.position(),yaw,c->open(level,c)));
    }

    private void demonstrate(ServerLevel level) {
        Elephant best=null;
        double closest=WATCH*WATCH;
        long now=level.getGameTime();
        for(var young:level.getEntitiesOfClass(Elephant.class,animal.getBoundingBox().inflate(WATCH),Elephant::isBaby)) {
            var copy=young.spray;
            double distance=animal.distanceToSqr(young);
            if(copy==null||copy.stand!=null||copy.next>now||distance>closest||distance<9
                    ||copy.lesson!=null&&now<=copy.lesson.seen+REMEMBER||!copy.ready()||!young.hasLineOfSight(animal)) continue;
            best=young;
            closest=distance;
        }
        if(best!=null) best.spray.lesson=new Lesson(animal.getUUID(),now);
    }

    /** In blocks along the animal's heading and above its feet. The endpoints are
     * measured from the held pose on the two different rigs. */
    public static Vec3 jet(boolean calf,double scale,Vec3 feet,float yaw,double phase) {
        double f=Mth.lerp(phase,calf?.862:2.669,calf?.43:1.38);
        double h=Mth.lerp(phase,calf?.934:3.019,calf?.95:2.73)+(calf?1.05:3.1)*phase*(1-phase);
        return feet.add(forward(yaw).scale(f*scale)).add(0,h*scale,0);
    }

    @Override public void tick() {
        if(!canContinueToUse()) {stop();return;}
        var level=(ServerLevel)animal.level();
        float facing=Mth.approachDegrees(animal.getYRot(),yaw,14);
        animal.setYRot(facing);
        animal.setYBodyRot(facing);
        animal.setYHeadRot(facing);
        if(Math.abs(Mth.wrapDegrees(yaw-facing))>1) {turn++;return;}
        if(tick%4==0||tick==JET) {
            if(!clear(level)) {stop();return;}
        }
        animal.setSpray(tick,calf&&water!=null);
        if(tick==JET&&!calf) demonstrate(level);
        if(water!=null&&tick>=JET&&tick<=LAST&&(tick-JET)%2==0) {
            Vec3 at=jet(calf,animal.getScale(),animal.position(),yaw,(tick-JET)/(double)(LAST-JET));
            if(level.hasNearbyAlivePlayer(at.x,at.y,at.z,40)) {
                double spread=calf?.035:.075;
                level.sendParticles(ParticleTypes.SPLASH,at.x,at.y,at.z,calf?2:4,spread,spread,spread,.01);
            }
        }
        tick++;
    }

    @Override public void stop() {
        stand=null;
        lesson=null;
        water=null;
        animal.setSpray(-1,false);
    }
}
