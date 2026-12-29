package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;

/** A terrestrial hunter. Each footfall tests the target again, so a snake can escape into water. */
public final class Secretarybird extends PathfinderMob implements ShinyCharm.FreshFieldHost {
    private boolean freshCoat = true;

    @Override public boolean claimFreshCoat() {
        boolean first = freshCoat;
        freshCoat = false;
        return first;
    }

    @Override protected void readAdditionalSaveData(ValueInput input) {
        // Residents saved before the wrist marking keep their original wings.
        freshCoat = false;
        super.readAdditionalSaveData(input);
    }

    private static final EntityDataAccessor<Integer> STAMP=SynchedEntityData.defineId(Secretarybird.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> TRACK=SynchedEntityData.defineId(Secretarybird.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> FLY=SynchedEntityData.defineId(Secretarybird.class,EntityDataSerializers.BOOLEAN);
    public float spread,spreadO,focus,focusO;

    public Secretarybird(EntityType<? extends Secretarybird> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,14).add(Attributes.MOVEMENT_SPEED,.29)
                .add(Attributes.FALL_DAMAGE_MULTIPLIER,0);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STAMP,0);
        data.define(TRACK,false);
        data.define(FLY,false);
    }
    public int stamping() {return entityData.get(STAMP);}
    public boolean hunting() {return entityData.get(TRACK);}
    public boolean flyingAway() {return entityData.get(FLY);}
    @Override protected SoundEvent getAmbientSound() {return hunting()?null:BigFaunaCall.SECRETARYBIRD_CROAK.event();}
    @Override protected float getSoundVolume() {return .34F;}
    @Override public int getAmbientSoundInterval() {return 310;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.SECRETARYBIRD_CRY.event();}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new Escape());
        goalSelector.addGoal(2,new Stalk());
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.88,70));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            spreadO=spread;
            spread=Mth.approach(spread,flyingAway()||(!onGround()&&!isInWater()&&getDeltaMovement().y<-.25)?1:0,.16F);
            focusO=focus;
            focus=Mth.approach(focus,hunting()?1:0,.15F);
        }
    }
    private void face(Vec3 to) {
        setYRot((float)(Mth.atan2(to.z,to.x)*Mth.RAD_TO_DEG)-90);
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
    }
    private final class Escape extends Goal {
        private Vec3 away;
        private int start,ready;
        Escape() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean canUse() {
            if(tickCount<ready||!isAlive()||isLeashed()||isPassenger()||!onGround())return false;
            var danger=getLastHurtByMob();
            if(danger==null||!danger.isAlive()||danger.level()!=level()||tickCount-getLastHurtByMobTimestamp()>40) {
                danger=level().getNearestPlayer(Secretarybird.this,4);
                if(!(danger instanceof Player p)||p.isSpectator()||p.isCreative()||p.isShiftKeyDown())return false;
            }
            away=position().subtract(danger.position()).multiply(1,0,1).normalize();
            if(away.lengthSqr()<.1)away=new Vec3(0,0,1);
            return level().noCollision(Secretarybird.this,getBoundingBox().expandTowards(0,1,0));
        }
        @Override public void start() {
            navigation.stop();
            entityData.set(FLY,true);
            start=tickCount;
            playSound(BigFaunaCall.SECRETARYBIRD_CRY.event(),.29F,1.03F);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return away!=null&&isAlive()&&!isLeashed()&&!isPassenger()&&tickCount-start<80&&(tickCount-start<3||!onGround());
        }
        @Override public void stop() {
            if(away==null)return;
            away=null;
            entityData.set(FLY,false);
            ready=tickCount+80;
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            int age=tickCount-start;
            if(horizontalCollision)away=new Vec3(-away.z,0,away.x);
            face(away);
            double lift=age<11?.32:age<27?.035:-.18;
            setDeltaMovement(away.scale(age<30?.33:.23).add(0,lift,0));
        }
    }
    private final class Stalk extends Goal {
        private int ready,start;
        private GarterSnake snake;
        Stalk() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        private boolean prey(GarterSnake s) {
            return s.isAlive()&&s.level()==level()&&!s.isInWater()&&!s.hasCustomName()&&!s.isLeashed()&&!s.isPassenger()
                    &&!SmallFaunaStock.persistent(s)&&hasLineOfSight(s);
        }
        @Override public boolean canUse() {
            if(tickCount<ready||!isAlive()||!onGround()||isPassenger()||isLeashed()||isInWater())return false;
            ready=tickCount+26;
            double nearest=144;
            snake=null;
            for(var s:level().getEntitiesOfClass(GarterSnake.class,getBoundingBox().inflate(12,3,12),this::prey)) {
                double d=distanceToSqr(s);
                if(d<nearest) {nearest=d;snake=s;}
            }
            return snake!=null;
        }
        @Override public void start() {
            entityData.set(TRACK,true);
            start=tickCount;
            approach();
        }
        private void approach() {
            if(distanceToSqr(snake)>1.2)navigation.moveTo(snake,.86);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            if(snake==null||!isAlive()||isPassenger()||isLeashed()||isInWater()||tickCount-start>160)return false;
            if(stamping()>0)return stamping()<17;
            return distanceToSqr(snake)<225&&prey(snake);
        }
        @Override public void stop() {
            if(snake==null)return;
            ready=tickCount+(stamping()>0?1200+random.nextInt(900):80);
            entityData.set(TRACK,false);
            entityData.set(STAMP,0);
            snake=null;
            navigation.stop();
        }
        private boolean close() {
            return distanceToSqr(snake)<.72&&Math.abs(getY()-snake.getY())<.47&&onGround();
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            if(stamping()==0&&!close()) {
                if(distanceToSqr(snake)<4&&Math.abs(getY()-snake.getY())<.47) {
                    navigation.stop();
                    getMoveControl().setWantedPosition(snake.getX(),snake.getY(),snake.getZ(),.72);
                } else if((tickCount-start)%7==0)approach();
                getLookControl().setLookAt(snake,25,25);
                return;
            }
            navigation.stop();
            if(stamping()==0)face(snake.position().subtract(position()));
            int beat=stamping()+1;
            entityData.set(STAMP,beat);
            if(beat!=6&&beat!=12)return;
            playSound(BigFaunaCall.SECRETARYBIRD_STAMP.event(),.39F,beat==6?1.05F:.92F);
            if(close()&&prey(snake)&&level() instanceof ServerLevel server) {
                // The first tap pins the target. Only the follow-through deals a killing blow.
                if(beat==6)snake.setDeltaMovement(Vec3.ZERO);
                else if(snake.hurtServer(server,damageSources().mobAttack(Secretarybird.this),5)&&!snake.isAlive())heal(2);
            }
        }
    }
}
