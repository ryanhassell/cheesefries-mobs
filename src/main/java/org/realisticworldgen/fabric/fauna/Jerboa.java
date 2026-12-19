package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

/** Three alternating bounds lead to the lip of a one-block-high shelter. */
public final class Jerboa extends PathfinderMob {
    private static final EntityDataAccessor<Integer> LEAN=SynchedEntityData.defineId(Jerboa.class,EntityDataSerializers.INT);
    public float spring,springO,bank,bankO;
    public Jerboa(EntityType<? extends Jerboa> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,6).add(Attributes.MOVEMENT_SPEED,.23)
                .add(Attributes.SAFE_FALL_DISTANCE,5);
    }
    public static boolean range(PlanetModel p,int x,int z) {return HornedLizard.range(p,x,z);}
    static boolean ground(LevelAccessor level,BlockPos pos) {
        var p=MobSpawns.planet(level);
        return p!=null&&range(p,pos.getX(),pos.getZ())&&Scree.step(level,pos)&&HornedLizard.loose(level,pos.below());
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(LEAN,0);
    }
    public int lean() {return entityData.get(LEAN);}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.52));
        goalSelector.addGoal(2,new Bound());
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.74,129));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override protected float getSoundVolume() {return .12F;}
    @Override public int getAmbientSoundInterval() {return 440;}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.LESSER_EGYPTIAN_JERBOA_CHIRP.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.LESSER_EGYPTIAN_JERBOA_SQUEAK.event();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            springO=spring;
            bankO=bank;
            spring=Mth.approach(spring,!onGround()&&!isInWater()?1:0,.32F);
            bank=Mth.approach(bank,lean(),.32F);
        }
    }
    private boolean pad(BlockPos p) {
        return HornedLizard.loose(level(),p.below())&&Scree.step(level(),p);
    }
    private boolean shelf(BlockPos p) {
        return level().hasChunkAt(p)&&level().getBlockState(p).isAir()
                &&level().getBlockState(p.above()).isSolid()&&level().getBlockState(p.below()).isSolid();
    }
    private final class Bound extends Goal {
        private int ready,side,jumps,air,wait;
        private Vec3 end,across,landing;
        private BlockPos hole;
        private boolean done;
        Bound() {setFlags(EnumSet.of(Flag.LOOK,Flag.MOVE,Flag.JUMP));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        private boolean night() {return !Lion.daylight(level().getDefaultClockTime());}
        @Override public boolean canUse() {
            if(tickCount<ready||!onGround()||isLeashed()||isPassenger()||isInWater())return false;
            ready=tickCount+74;
            if(!night()||!pad(blockPosition()))return false;
            var start=blockPosition();
            hole=null;
            BlockPos best=null;
            for(int dx=-10;dx<=10;dx++)for(int dz=-10;dz<=10;dz++) {
                int d=dx*dx+dz*dz;
                if(d<36||d>100)continue;
                var p=start.offset(dx,0,dz);
                if(!shelf(p))continue;
                for(Direction dir:Direction.Plane.HORIZONTAL) {
                    var lip=p.relative(dir);
                    if(!pad(lip)||lip.distSqr(start)>=d)continue;
                    if(best==null||lip.distSqr(start)<best.distSqr(start)) {best=lip;hole=p;}
                }
            }
            if(best==null) {
                for(int i=0;i<8;i++) {
                    var p=start.offset(random.nextInt(17)-8,0,random.nextInt(17)-8);
                    if(p.distSqr(start)>=36&&p.distSqr(start)<=100&&pad(p)) {best=p;break;}
                }
            }
            if(best==null)return false;
            end=Vec3.atBottomCenterOf(best);
            var dir=end.subtract(position()).normalize();
            across=new Vec3(-dir.z,0,dir.x);
            side=random.nextBoolean()?1:-1;
            return true;
        }
        @Override public void start() {
            navigation.stop();
            jumps=air=wait=0;
            done=false;
        }
        @Override public boolean canContinueToUse() {
            return !done&&night()&&!isLeashed()&&!isPassenger()&&!isInWater()&&air<22&&(hole==null||shelf(hole));
        }
        @Override public void stop() {
            entityData.set(LEAN,0);
            ready=tickCount+132;
        }
        @Override public void tick() {
            if(done)return;
            if(onGround()&&air>1) {
                setDeltaMovement(Vec3.ZERO);
                entityData.set(LEAN,0);
                air=0;
                if(++jumps>=3||horizontalCollision) {
                    done=true;
                    if(hole!=null&&hole.closerThan(blockPosition(),2))navigation.moveTo(hole.getX()+.5,hole.getY(),hole.getZ()+.5,.78);
                    return;
                }
                wait=3;
            }
            if(wait>0) {wait--;return;}
            if(air==0) {
                side=-side;
                landing=position().lerp(end,1.0/(3-jumps)).add(across.scale(jumps==2?0:1.43*side));
                if(!pad(BlockPos.containing(landing))||!level().noCollision(Jerboa.this,getBoundingBox().expandTowards(0,1.5,0))) {
                    done=true;
                    return;
                }
                entityData.set(LEAN,side);
                playSound(BigFaunaCall.LESSER_EGYPTIAN_JERBOA_BOUND.event(),.13F,1+.06F*side);
            }
            var delta=landing.subtract(position()).multiply(1,0,1);
            if(air==0) {
                setYRot((float)(Mth.atan2(delta.z,delta.x)*Mth.RAD_TO_DEG)-90);
                setYBodyRot(getYRot());
                setYHeadRot(getYRot());
            }
            var drive=delta.scale(1.0/Math.max(1,11-air));
            if(drive.lengthSqr()>.18)drive=drive.normalize().scale(.42);
            setDeltaMovement(drive.x,air++==0?.43:getDeltaMovement().y,drive.z);
        }
    }
}
