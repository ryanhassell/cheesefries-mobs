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
import net.minecraft.world.level.block.Blocks;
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
                .add(Attributes.SAFE_FALL_DISTANCE,5).add(Attributes.TEMPT_RANGE,8);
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
        WildCompanions.register(this,goalSelector);
        goalSelector.addGoal(1,new PanicGoal(this,1.52));
        goalSelector.addGoal(2,new TemptGoal(this,1.08,stack->WildCompanions.likes(this,stack),false));
        goalSelector.addGoal(2,new Bound());
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.74,129));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override protected float getSoundVolume() {return .12F;}
    @Override public int getAmbientSoundInterval() {return 440;}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.LESSER_EGYPTIAN_JERBOA_CHIRP.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.LESSER_EGYPTIAN_JERBOA_SQUEAK.event();}
    @Override public boolean isPickable() {return !CompanionShoulder.riding(this)&&super.isPickable();}
    @Override public boolean canBeLeashed() {return !CompanionShoulder.riding(this)&&super.canBeLeashed();}
    @Override public boolean canUsePortal(boolean passengers) {
        return !CompanionShoulder.riding(this)&&super.canUsePortal(passengers);
    }
    @Override public boolean isPushable() {return !CompanionShoulder.riding(this)&&super.isPushable();}

    @Override public void aiStep() {
        if(CompanionShoulder.tick(this))return;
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
    static boolean shelf(LevelAccessor level,BlockPos p) {
        if(!level.hasChunkAt(p)||!level.getBlockState(p).isAir()
                ||!level.getBlockState(p.above()).isSolid())return false;
        var floor=p.below();
        var state=level.getBlockState(floor);
        return state.isSolid()&&state.getFluidState().isEmpty()&&!state.is(Blocks.MAGMA_BLOCK)
                &&state.isFaceSturdy(level,floor,Direction.UP);
    }
    static final int LISTEN_TICKS=36;
    // Check the side of the last bound, look across the entrance, then face forward to slip inside.
    static int glance(int elapsed,int side) {
        return elapsed<10?side:elapsed<24?-side:0;
    }
    private final class Bound extends Goal {
        private int ready,side,jumps,air,wait,listen;
        private Vec3 end,across,landing;
        private BlockPos hole;
        private boolean done;
        Bound() {setFlags(EnumSet.of(Flag.LOOK,Flag.MOVE,Flag.JUMP));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        private boolean night() {return !Lion.daylight(level().getDefaultClockTime());}
        private boolean free() {
            return isAlive()&&!isNoAi()&&hurtTime==0&&!isLeashed()&&!isPassenger()&&!isVehicle()
                    &&!isInWater()&&!isInLava()&&!isOnFire()
                    &&!WildCompanions.bonded(Jerboa.this)&&!WildCompanions.eating(Jerboa.this);
        }
        @Override public boolean canUse() {
            if(tickCount<ready||!onGround()||!free())return false;
            ready=tickCount+74;
            if(!night()||!pad(blockPosition()))return false;
            var start=blockPosition();
            hole=null;
            BlockPos best=null;
            for(int dx=-10;dx<=10;dx++)for(int dz=-10;dz<=10;dz++) {
                int d=dx*dx+dz*dz;
                if(d<36||d>100)continue;
                var p=start.offset(dx,0,dz);
                if(!shelf(level(),p))continue;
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
            jumps=air=wait=listen=0;
            done=false;
        }
        @Override public boolean canContinueToUse() {
            return !done&&night()&&free()&&air<22&&(listen>0||hole==null||shelf(level(),hole));
        }
        @Override public void stop() {
            done=true;
            entityData.set(LEAN,0);
            ready=tickCount+132;
        }
        private void enter() {
            done=true;
            if(hole!=null&&hole.closerThan(blockPosition(),2))
                navigation.moveTo(hole.getX()+.5,hole.getY(),hole.getZ()+.5,.78);
        }
        private void listenAtLip() {
            if(!canContinueToUse()||!onGround()||!navigation.isDone()||horizontalCollision
                    ||position().distanceToSqr(end)>.09) {done=true;return;}
            // Only two columns. Recheck on arrival, every five ticks and immediately before entry.
            if(listen%5==1) {
                var lip=BlockPos.containing(end);
                if(!shelf(level(),hole)||!HornedLizard.loose(level(),lip.below())
                        ||!level().getBlockState(lip).isAir()||!level().getBlockState(lip.above()).isAir()) {
                    done=true;
                    return;
                }
            }
            // The lip and shelter are cardinal neighbours. Reuse this axis instead of searching again.
            double dx=hole.getX()+.5-end.x,dz=hole.getZ()+.5-end.z;
            int turn=glance(LISTEN_TICKS-listen,side);
            float facing=(float)(Mth.atan2(dz,dx)*Mth.RAD_TO_DEG)-90;
            setYRot(Mth.approachDegrees(getYRot(),facing+turn*11,8));
            setYBodyRot(getYRot());
            getLookControl().setLookAt(getX()+dx-turn*dz,getEyeY()+(turn==0?-.12:.28),getZ()+dz+turn*dx,8,6);
            if(--listen==0)enter();
        }
        @Override public void tick() {
            if(done)return;
            if(listen>0) {listenAtLip();return;}
            if(!free()||!night()) {stop();return;}
            if(onGround()&&air>1) {
                if(hole!=null&&!shelf(level(),hole)) {stop();return;}
                setDeltaMovement(Vec3.ZERO);
                entityData.set(LEAN,0);
                air=0;
                if(++jumps>=3||horizontalCollision) {
                    if(hole!=null&&!horizontalCollision&&position().distanceToSqr(end)<=.09)
                        listen=LISTEN_TICKS;
                    else enter();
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
