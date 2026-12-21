package org.realisticworldgen.fabric.fauna;

import java.util.Comparator;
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
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A solitary hunter listens, taps a forepaw and springs toward the movement in the grass. */
public final class ManedWolf extends PathfinderMob {
    public enum Work { ROAM, STALK, LISTEN, TAP, LEAP, LAND }
    private static final EntityDataAccessor<Integer> WORK=SynchedEntityData.defineId(ManedWolf.class,EntityDataSerializers.INT);
    private static final Work[] ACTIONS=Work.values();
    public float crouch,crouchO,tap,tapO,air,airO,land,landO;
    public ManedWolf(EntityType<? extends ManedWolf> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,19).add(Attributes.MOVEMENT_SPEED,.29);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,0);
    }
    public Work work() {return ACTIONS[entityData.get(WORK)];}
    private void show(Work work) {if(work()!=work)entityData.set(WORK,work.ordinal());}
    @Override protected float getSoundVolume() {return .33F;}
    @Override protected SoundEvent getAmbientSound() {return work()==Work.ROAM?BigFaunaCall.MANED_WOLF_BARK.event():null;}
    @Override public int getAmbientSoundInterval() {return 410;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.MANED_WOLF_GROWL.event();}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.41));
        goalSelector.addGoal(2,new Pounce());
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.91,112));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            crouchO=crouch;tapO=tap;airO=air;landO=land;
            crouch=Mth.approach(crouch,work()==Work.LISTEN||work()==Work.TAP?1:0,.14F);
            tap=Mth.approach(tap,work()==Work.TAP?1:0,.34F);
            air=Mth.approach(air,work()==Work.LEAP?1:0,.23F);
            land=Mth.approach(land,work()==Work.LAND?1:0,.24F);
        }
    }
    private final class Pounce extends Goal {
        GrassMouse mouse;
        int checkAt,until,moveAt,listen,airborne,settle;
        Pounce() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean canUse() {
            if(tickCount<checkAt||!isAlive()||!onGround()||isInWater()||mayBeLeashed()||isPassenger())return false;
            checkAt=tickCount+26;
            mouse=level().getEntitiesOfClass(GrassMouse.class,getBoundingBox().inflate(14,2,14),
                    m->m.exposed()&&m.onGround()&&hasLineOfSight(m)&&distanceToSqr(m)>1.1).stream()
                    .min(Comparator.comparingDouble(m->distanceToSqr(m))).orElse(null);
            return mouse!=null;
        }
        @Override public void start() {
            until=tickCount+160;
            moveAt=listen=airborne=settle=0;
            show(Work.STALK);
        }
        @Override public boolean canContinueToUse() {
            if(mouse==null||!isAlive()||mayBeLeashed()||isInWater()||isPassenger()||tickCount>until)return false;
            if(work()==Work.LAND)return settle<14;
            return work()==Work.LEAP||mouse.exposed()&&mouse.level()==level()&&distanceToSqr(mouse)<256;
        }
        @Override public void stop() {
            if(mouse==null)return;
            navigation.stop();
            checkAt=tickCount+(airborne>0?1200:80);
            show(Work.ROAM);
            mouse=null;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            if(work()==Work.LAND) {settle++;return;}
            if(work()==Work.LEAP) {
                airborne++;
                if(!onGround()||airborne<3)return;
                show(Work.LAND);
                if(mouse.exposed()&&mouse.level()==level()&&distanceToSqr(mouse)<2.25
                        &&hasLineOfSight(mouse)&&level() instanceof ServerLevel server
                        &&mouse.hurtServer(server,damageSources().mobAttack(ManedWolf.this),5)&&!mouse.isAlive()) {
                    heal(3);
                }
                return;
            }
            getLookControl().setLookAt(mouse,34,27);
            if(distanceToSqr(mouse)>16||!hasLineOfSight(mouse)) {
                show(Work.STALK);
                listen=0;
                if(tickCount>=moveAt) {navigation.moveTo(mouse,1.08);moveAt=tickCount+9;}
                return;
            }
            navigation.stop();
            if(!onGround())return;
            if(++listen<24) {show(Work.LISTEN);return;}
            if(listen==24)show(Work.TAP);
            if(listen==27)show(Work.LISTEN);
            if(listen==30) {
                playSound(BigFaunaCall.MANED_WOLF_TAP.event(),.31F,1);
                mouse.flush(position());
            }
            if(listen<34)return;
            Vec3 delta=mouse.position().subtract(position());
            if(Math.abs(delta.y)>1.15||!level().noCollision(ManedWolf.this,
                    getBoundingBox().expandTowards(delta.x,2.45,delta.z))) {
                until=tickCount;
                return;
            }
            show(Work.LEAP);
            until=tickCount+57;
            setDeltaMovement(delta.x/5.82,.56,delta.z/5.82);
            needsSync=true;
        }
    }
}
