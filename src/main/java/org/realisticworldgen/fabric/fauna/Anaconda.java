package org.realisticworldgen.fabric.fauna;

import java.util.Comparator;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RiverOtter;
import org.realisticworldgen.fabric.mob.SwimControl;
import org.realisticworldgen.fabric.mob.TakeToWaterGoal;
import org.realisticworldgen.fabric.mob.WildPrey;
import org.realisticworldgen.planet.PlanetModel;

/** The warning is a chance to back away. A squeeze never mounts, teleports or locks its target. */
public final class Anaconda extends PathfinderMob {
    public static final int REST=0,WARN=1,COIL=2,FED=3,BASK=4;
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(Anaconda.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> GAP=SynchedEntityData.defineId(Anaconda.class,EntityDataSerializers.FLOAT);
    private long next,fullUntil,playerRest;
    private int dive;
    public float lift,liftO,ring,ringO,meal,mealO,reach,reachO,bask,baskO;
    public Anaconda(EntityType<? extends Anaconda> type,Level level) {
        super(type,level);
        setPathfindingMalus(PathType.WATER,0);
    }
    public static boolean habitat(PlanetModel planet,int x,int z) {return RiverHunt.margin(planet,x,z);}
    static boolean ground(LevelAccessor level,BlockPos pos) {return RiverHunt.bank(level,pos,false);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,32).add(Attributes.MOVEMENT_SPEED,.187)
                .add(Attributes.ATTACK_DAMAGE,2).add(Attributes.ATTACK_KNOCKBACK,0);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(MODE,REST);
        data.define(GAP,1F);
    }
    public int mode() {return entityData.get(MODE);}
    @Override public void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putLong("AnacondaPlayerRest",playerRest);
        out.putLong("AnacondaSatedUntil",fullUntil);
        out.putLong("AnacondaRestUntil",next);
    }
    @Override public void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        playerRest=in.getLongOr("AnacondaPlayerRest",0);
        fullUntil=in.getLongOr("AnacondaSatedUntil",0);
        next=in.getLongOr("AnacondaRestUntil",0);
        entityData.set(MODE,fullUntil>level().getGameTime()?FED:REST);
    }
    @Override protected float getSoundVolume() {return .16F;}
    @Override public int getAmbientSoundInterval() {return 527;}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.ANACONDA_REED.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.ANACONDA_HISS.event();}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new Wrap());
        goalSelector.addGoal(2,new AnacondaBank(this));
        goalSelector.addGoal(3,new TakeToWaterGoal(this,1.12,()->!isInWater()));
        goalSelector.addGoal(5,new RandomStrollGoal(this,.74,135));
    }
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        SwimControl.swimUnderRoof(this,input,0);
        if(dive>0&&getAirSupply()>110) {
            setDeltaMovement(getDeltaMovement().multiply(.72,0,.72).add(0,-.092,0));
            return;
        }
        double top=SwimControl.surfaceAbove(this,RiverOtter.SURFACE_REACH);
        if(Double.isNaN(top))return;
        var v=getDeltaMovement();
        setDeltaMovement(v.x,RiverOtter.holdVelocity(v.y,getY(),RiverOtter.holdTarget(top,getEyeHeight())),v.z);
    }
    @Override public void aiStep() {
        super.aiStep();
        if(dive>0)dive--;
        if(level().isClientSide()) {
            liftO=lift;
            ringO=ring;
            mealO=meal;
            reachO=reach;
            lift=Mth.approach(lift,mode()==WARN?1:0,.11F);
            ring=Mth.approach(ring,mode()==COIL?1:0,.108F);
            baskO=bask;
            bask=Mth.approach(bask,mode()==BASK&&onGround()&&!isInWater()?1:0,.06F);
            meal=Mth.approach(meal,mode()==FED||mode()==BASK?1:0,.044F);
            reach=Mth.approach(reach,entityData.get(GAP),.135F);
        } else if((mode()==FED||mode()==BASK)&&level().getGameTime()>=fullUntil)entityData.set(MODE,REST);
        else if(mode()==BASK&&isNoAi())bask(false);
    }
    boolean canBask() {
        long now=level().getGameTime();
        return (mode()==FED||mode()==BASK)&&dive==0&&now>=next&&now<fullUntil;
    }
    void bask(boolean on) {
        if(on&&mode()==FED)entityData.set(MODE,BASK);
        if(!on&&mode()==BASK)entityData.set(MODE,level().getGameTime()<fullUntil?FED:REST);
    }
    private void release() {
        if(mode()==COIL) {
            playerRest=level().getGameTime()+1200;
            dive=42;
        }
        next=level().getGameTime()+180;
        entityData.set(MODE,fullUntil>level().getGameTime()?FED:REST);
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        boolean hurt=super.hurtServer(level,source,amount);
        if(hurt)release();
        return hurt;
    }
    private boolean allowed(LivingEntity e) {
        if(e==null||e.level()!=level()||!e.isAlive()||e.isPassenger()||e.isVehicle()||isAlliedTo(e)
                ||Math.abs(e.getY()-getY())>1||!hasLineOfSight(e))return false;
        if(e instanceof Player p) {
            if(p.isSpectator()||p.isCreative()||!p.isInWater()||level().getGameTime()<playerRest)return false;
            BlockPos w=p.blockPosition();
            if(!level().getFluidState(w).is(FluidTags.WATER))return false;
            if(level().getFluidState(w.above()).is(FluidTags.WATER))w=w.above();
            return !level().getFluidState(w.above()).is(FluidTags.WATER)
                    &&!level().getFluidState(w.below(2)).is(FluidTags.WATER);
        }
        if(!WildPrey.ok(e)||e instanceof Mob mob&&mob.isPersistenceRequired())return false;
        var id=FoodWeb.id(e);
        return id.equals(FoodWeb.CAPYBARA)||id.equals(FoodWeb.DUCK)
                ||id.equals(FoodWeb.FLAMINGO)||id.equals(FoodWeb.HERON);
    }
    private final class Wrap extends Goal {
        LivingEntity prey;
        int clock;
        Wrap() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean ready() {
            return !isPassenger()&&!isVehicle()&&!isLeashed()&&isInWater()&&getAirSupply()>95
                    &&level().getDifficulty()!=Difficulty.PEACEFUL&&level().getGameTime()>=fullUntil;
        }
        @Override public boolean canUse() {
            if(!ready()||level().getGameTime()<next)return false;
            next=level().getGameTime()+16;
            prey=level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(2.6,1,2.6),
                    e->e!=Anaconda.this&&distanceToSqr(e)<7.29&&allowed(e)).stream()
                    .min(Comparator.comparingDouble(Anaconda.this::distanceToSqr)).orElse(null);
            return prey!=null;
        }
        @Override public void start() {
            clock=0;
            navigation.stop();
            entityData.set(MODE,WARN);
            playSound(BigFaunaCall.ANACONDA_HISS.event(),.27F,1);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return (mode()==WARN||mode()==COIL)&&ready()&&allowed(prey)
                    &&distanceToSqr(prey)<(mode()==WARN?9:3.24);
        }
        @Override public void stop() {
            prey=null;
            release();
        }
        @Override public void tick() {
            if(!canContinueToUse()) {release();return;}
            var line=prey.position().subtract(position()).multiply(1,0,1);
            setYRot((float)(Mth.atan2(line.z,line.x)*Mth.RAD_TO_DEG)-90);
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
            double distance=line.length();
            entityData.set(GAP,(float)distance);
            clock++;
            if(mode()==WARN) {
                var chase=line.normalize().scale(clock>20&&distance>1.12?.215:0);
                setDeltaMovement(chase.x,getDeltaMovement().y,chase.z);
                if(clock>20&&distance<1.32) {
                    clock=0;
                    entityData.set(MODE,COIL);
                    playSound(BigFaunaCall.ANACONDA_GRIP.event(),.23F,1);
                } else if(clock>=31)release();
                return;
            }
            setDeltaMovement(0,getDeltaMovement().y,0);
            prey.setDeltaMovement(prey.getDeltaMovement().multiply(.31,1,.31));
            if(clock%20!=0)return;
            if(doHurtTarget((ServerLevel)level(),prey)&&!prey.isAlive()&&!(prey instanceof Player)) {
                fullUntil=level().getGameTime()+48000;
                release();
            } else if(clock>=100)release();
        }
    }
}
