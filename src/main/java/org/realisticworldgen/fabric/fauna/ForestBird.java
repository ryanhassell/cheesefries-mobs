package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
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
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Ground displays and a short powered escape through the understorey. */
public abstract class ForestBird extends PathfinderMob {
    private static final EntityDataAccessor<Boolean> FLY=SynchedEntityData.defineId(ForestBird.class,EntityDataSerializers.BOOLEAN);
    public float spread,spreadO;
    ForestBird(EntityType<? extends ForestBird> type,Level level) {super(type,level);}
    static AttributeSupplier.Builder birdAttributes(double health,double speed) {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,health).add(Attributes.MOVEMENT_SPEED,speed)
                .add(Attributes.FALL_DAMAGE_MULTIPLIER,0);
    }
    static boolean ground(net.minecraft.world.level.LevelAccessor level,net.minecraft.core.BlockPos pos) {
        var planet=org.realisticworldgen.fabric.mob.MobSpawns.planet(level);
        if(planet==null||!org.realisticworldgen.fabric.mob.MobSpawns.gliderWoodColumn(planet,pos.getX(),pos.getZ())
                ||!level.getBlockState(pos).isAir()||!level.getBlockState(pos.below()).isSolid())return false;
        for(var cell:net.minecraft.core.BlockPos.withinManhattan(pos.above(2),6))
            if(level.hasChunkAt(cell)&&level.getBlockState(cell).is(net.minecraft.tags.BlockTags.LOGS))return true;
        return false;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(FLY,false);
    }
    public boolean flyingAway() {return entityData.get(FLY);}
    abstract Goal displayGoal();
    abstract SoundEvent alarm();
    @Override protected float getSoundVolume() {return .26F;}
    @Override public int getAmbientSoundInterval() {return 394;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return alarm();}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new Escape());
        goalSelector.addGoal(2,displayGoal());
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.88,70));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            spreadO=spread;
            spread=Mth.approach(spread,flyingAway()||(!onGround()&&!isInWater()&&getDeltaMovement().y<-.25)?1:0,.16F);
        }
    }
    final void face(Vec3 to) {
        setYRot((float)(Mth.atan2(to.z,to.x)*Mth.RAD_TO_DEG)-90);
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
    }
    private final class Escape extends Goal {
        private Vec3 away;
        private int start,ready;
        Escape() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean canUse() {
            if(tickCount<ready||isLeashed()||isPassenger()||!onGround())return false;
            var danger=getLastHurtByMob();
            if(danger==null||!danger.isAlive()||tickCount-getLastHurtByMobTimestamp()>40) {
                danger=level().getNearestPlayer(ForestBird.this,4);
                if(!(danger instanceof Player p)||p.isSpectator()||p.isCreative()||p.isShiftKeyDown())return false;
            }
            away=position().subtract(danger.position()).multiply(1,0,1).normalize();
            if(away.lengthSqr()<.1)away=new Vec3(0,0,1);
            return level().noCollision(ForestBird.this,getBoundingBox().expandTowards(0,1,0));
        }
        @Override public void start() {
            navigation.stop();
            entityData.set(FLY,true);
            start=tickCount;
            playSound(alarm(),.29F,1.03F);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return !isLeashed()&&!isPassenger()&&tickCount-start<80&&(tickCount-start<3||!onGround());
        }
        @Override public void stop() {entityData.set(FLY,false);ready=tickCount+80;}
        @Override public void tick() {
            int age=tickCount-start;
            if(horizontalCollision)away=new Vec3(-away.z,0,away.x);
            face(away);
            double lift=age<11?.32:age<27?.035:-.18;
            setDeltaMovement(away.scale(age<30?.33:.23).add(0,lift,0));
        }
    }
}
