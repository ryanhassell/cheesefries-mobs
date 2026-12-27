package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;

import java.util.EnumSet;
import java.util.function.Predicate;

public final class Frostling extends PathfinderMob implements SmallFauna {
    public enum Activity {WANDER, DIG, BURROW, EMERGE}
    private static final Activity[] STATES=Activity.values();
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(Frostling.class,EntityDataSerializers.BYTE);
    private boolean stocked;
    private float previous,burrow;

    public Frostling(EntityType<? extends Frostling> type,Level level) {super(type,level);}

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,10).add(Attributes.MOVEMENT_SPEED,0.225)
                .add(Attributes.FOLLOW_RANGE,16);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STATE,(byte)0);
    }
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean value) {stocked=value;}
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this))super.checkDespawn();}
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}
    @Override protected SoundEvent getAmbientSound() {return SoundEvents.AMETHYST_BLOCK_CHIME;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return SoundEvents.SNOW_GOLEM_HURT;}
    @Override public int getAmbientSoundInterval() {return 540;}
    @Override protected float getSoundVolume() {return .11F;}

    public Activity activity() {return STATES[entityData.get(STATE)];}
    private void act(Activity phase) {entityData.set(STATE,(byte)phase.ordinal());}
    public float burrow(float partial) {return Mth.lerp(partial,previous,burrow);}
    @Override public void aiStep() {
        super.aiStep();
        previous=burrow;
        burrow=Mth.approach(burrow,activity()==Activity.DIG||activity()==Activity.BURROW?1:0,.10F);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.38));
        goalSelector.addGoal(2,new Dive());
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.87,80));
        goalSelector.addGoal(4,new RandomLookAroundGoal(this));
    }

    @Override public boolean canFreeze() {return false;}

    // Seek powder and pond edges. A blocked or unloaded neighbour does not warrant a chunk load.
    @Override public float getWalkTargetValue(BlockPos pos,LevelReader view) {
        var center=view instanceof WorldGenRegion region?region.getCenter():null;
        if(center!=null&&!center.contains(pos))return super.getWalkTargetValue(pos,view);
        var base=pos.below();
        if(!SnowCountry.iceOrSnow(view.getBlockState(base)))return super.getWalkTargetValue(pos,view);
        return iceValue(base,center,p->view.hasChunkAt(p)&&view.getFluidState(p).is(FluidTags.WATER));
    }

    // PathfinderMob scores the spawn cell during generation. hasChunkAt also sees unfinished neighbours.
    static float iceValue(BlockPos base,ChunkPos center,Predicate<BlockPos> water) {
        for(var dir:Direction.Plane.HORIZONTAL) {
            var side=base.relative(dir);
            if(center!=null&&!center.contains(side))continue;
            if(water.test(side))return 9;
        }
        return 4;
    }

    private void flurry(int count) {
        if(level() instanceof ServerLevel server)
            server.sendParticles(ParticleTypes.SNOWFLAKE,getX(),getY()+.08,getZ(),count,.14,.045,.14,.016);
    }

    /** The powder mantle sinks in the renderer. The server keeps solid snow and the hitbox intact. */
    private final class Dive extends Goal {
        private BlockPos den;
        private int nextDive,hiddenUntil,age;
        Dive() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}

        private boolean free() {
            return isAlive()&&!isNoAi()&&!isPassenger()&&!isVehicle()&&!mayBeLeashed()
                    &&hurtTime==0&&!isInWater()&&!isInLava()&&!isOnFire();
        }
        @Override public boolean canUse() {
            if(tickCount<nextDive||!free()||!onGround())return false;
            nextDive=tickCount+20;
            return SnowCountry.frostlingSite(level(),blockPosition());
        }
        @Override public void start() {
            navigation.stop();
            age=0;
            den=blockPosition().immutable();
            hiddenUntil=70+random.nextInt(50);
            act(Activity.DIG);
            playSound(SoundEvents.POWDER_SNOW.breakSound().orElseThrow().value(),.15F,1.1F);
            flurry(5);
        }
        @Override public boolean canContinueToUse() {
            if(!free()||age>=hiddenUntil+15||den==null)return false;
            if(activity()==Activity.EMERGE)return true;
            return onGround()&&blockPosition().equals(den)&&SnowCountry.frostlingSite(level(),den);
        }
        @Override public void stop() {
            act(Activity.WANDER);
            nextDive=tickCount+100+random.nextInt(120);
            den=null;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void tick() {
            if(!canContinueToUse())return;
            age++;
            if(age==6)flurry(3);
            if(age==12)act(Activity.BURROW);
            if(age<hiddenUntil&&age%22==0)flurry(1);
            if(age==hiddenUntil-6)playSound(SoundEvents.AMETHYST_BLOCK_CHIME,.13F,1.15F);
            if(age==hiddenUntil) {
                act(Activity.EMERGE);
                flurry(8);
            }
            if(age==hiddenUntil+6&&onGround()&&level().noCollision(Frostling.this,getBoundingBox().expandTowards(0,.48,0))) {
                setDeltaMovement(0,.23,0);
                needsSync=true;
            }
        }
    }
}
