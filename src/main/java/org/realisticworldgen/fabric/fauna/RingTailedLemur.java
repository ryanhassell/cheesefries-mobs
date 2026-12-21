package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public final class RingTailedLemur extends PathfinderMob implements SmallFauna {
    private static final EntityDataAccessor<Boolean> SUN=SynchedEntityData.defineId(RingTailedLemur.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> SIGNAL=SynchedEntityData.defineId(RingTailedLemur.class,EntityDataSerializers.BOOLEAN);
    private final Alarm alarm=new Alarm();
    private boolean stocked;
    private int nextBask;
    public float sit,sitO,signal,signalO;

    public RingTailedLemur(EntityType<? extends RingTailedLemur> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,12).add(Attributes.MOVEMENT_SPEED,.27);
    }
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean value) {stocked=value;}
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this))super.checkDespawn();}
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(SUN,false);
        data.define(SIGNAL,false);
    }
    public boolean basking() {return entityData.get(SUN);}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.45));
        goalSelector.addGoal(2,new Sunbathe());
        goalSelector.addGoal(3,new Regroup());
        goalSelector.addGoal(4,new WaterAvoidingRandomStrollGoal(this,1,64));
        goalSelector.addGoal(5,new RandomLookAroundGoal(this));
    }

    static boolean morning(long clock) {
        return Math.floorMod(clock,24000L)<5200;
    }
    private boolean sunlight() {
        return level() instanceof ServerLevel s&&morning(s.getDefaultClockTime())&&onGround()
                &&!isInWater()&&!s.isRainingAt(blockPosition())&&s.canSeeSky(blockPosition().above());
    }
    @Override public void aiStep() {
        super.aiStep();
        tickAlarm();
    }
    void tickAlarm() {
        if(level().isClientSide()) {
            sitO=sit;
            sit=Mth.approach(sit,basking()?1:0,basking()?.065F:.13F);
            signalO=signal;
            boolean show=entityData.get(SIGNAL)&&isAlive()&&!isNoAi()&&onGround()&&!isInWater()&&!isPassenger();
            signal=Mth.approach(signal,show?1:0,show?.125F:.1F);
        } else if(alarm.tick())entityData.set(SIGNAL,false);
    }

    // One short tail display within the existing six-second pause. A recipient cannot relay or renew it.
    static final class Alarm {
        private static final int QUIET=120,DISPLAY=40;
        private int remaining;
        boolean active() {return remaining>0;}
        boolean begin() {
            if(active())return false;
            remaining=QUIET;
            return true;
        }
        /** True just on the tick when the tail display ends. */
        boolean tick() {return active()&&--remaining==QUIET-DISPLAY;}
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        boolean hurt=super.hurtServer(level,source,amount);
        if(hurt&&amount>0)warnOfAttack(source);
        return hurt;
    }
    void warnOfAttack(DamageSource source) {
        if(source.getEntity() instanceof LivingEntity attacker&&attacker!=this)warnTroop();
    }
    private boolean receiveAlarm() {
        if(!isAlive()||isNoAi()||!alarm.begin())return false;
        entityData.set(SUN,false);
        entityData.set(SIGNAL,true);
        return true;
    }
    private void warnTroop() {
        if(!receiveAlarm())return;
        for(var neighbour:level().getEntitiesOfClass(RingTailedLemur.class,getBoundingBox().inflate(9)))
            if(neighbour!=this)neighbour.receiveAlarm();
    }
    private boolean startled() {
        if(alarm.active())return true;
        for(Player player:level().players()) {
            if(player.isSpectator()||!player.isAlive()||player.isShiftKeyDown())continue;
            if(distanceToSqr(player)<(player.isSprinting()?36:9)&&hasLineOfSight(player)) {
                // The first lemur to spot the approach alerts neighbours facing the other way.
                warnTroop();
                return true;
            }
        }
        return false;
    }
    private final class Sunbathe extends Goal {
        private int end;
        Sunbathe() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean canUse() {
            return tickCount>8&&tickCount>=nextBask&&!alarm.active()&&sunlight()&&!startled();
        }
        @Override public boolean canContinueToUse() {
            return tickCount<end&&sunlight()&&!startled();
        }
        @Override public void start() {
            getNavigation().stop();
            end=tickCount+260+random.nextInt(280);
            entityData.set(SUN,true);
        }
        @Override public void tick() {
            // Face east. Leave a little variation between members of a group.
            float yaw=Mth.rotLerp(.24F,getYRot(),-90F+(getId()%17)-8);
            setYRot(yaw);
            yBodyRot=yaw;
            yHeadRot=yaw;
        }
        @Override public void stop() {
            entityData.set(SUN,false);
            nextBask=tickCount+180+random.nextInt(140);
        }
    }
    private final class Regroup extends Goal {
        private RingTailedLemur guide;
        private int next,repath,timeout;
        Regroup() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(tickCount<next)return false;
            next=tickCount+35;
            guide=null;
            for(var other:level().getEntitiesOfClass(RingTailedLemur.class,getBoundingBox().inflate(18,6,18))) {
                if(other.getId()>=getId()||!other.isAlive()||!hasLineOfSight(other))continue;
                if(guide==null||other.getId()<guide.getId())guide=other;
            }
            return guide!=null&&distanceToSqr(guide)>49;
        }
        @Override public boolean canContinueToUse() {
            return tickCount<timeout&&guide!=null&&guide.isAlive()&&distanceToSqr(guide)>10&&distanceToSqr(guide)<484;
        }
        @Override public void start() {repath=0;timeout=tickCount+120;}
        @Override public void tick() {
            if(--repath<=0) {repath=7;getNavigation().moveTo(guide,1.19);}
        }
        @Override public void stop() {next=tickCount+35;guide=null;getNavigation().stop();}
    }
}
