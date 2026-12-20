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
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A local clan shares one short opportunity at a lion's kill. There is no saved or duplicated loot. */
public final class Hyena extends PathfinderMob {
    public enum Work { ROAM, WATCH, RUSH, BITE, FLEE }
    private static final EntityDataAccessor<Integer> WORK=SynchedEntityData.defineId(Hyena.class,EntityDataSerializers.INT);
    private static final Work[] ACTIONS=Work.values();
    private static final class Scraps {
        final Vec3 place;
        final long until;
        int portions;
        Scraps(Vec3 place,long until,int portions) {this.place=place;this.until=until;this.portions=portions;}
    }
    private Scraps meal;
    private Vec3 seat,perch;
    private long fedUntil;
    public float lower,lowerO,ears,earsO,alert,alertO;
    public Hyena(EntityType<? extends Hyena> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,24).add(Attributes.MOVEMENT_SPEED,.32);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,0);
    }
    public Work work() {return ACTIONS[entityData.get(WORK)];}
    private void show(Work work) {if(work()!=work)entityData.set(WORK,work.ordinal());}
    @Override protected float getSoundVolume() {return .36F;}
    @Override protected SoundEvent getAmbientSound() {return work()==Work.ROAM?BigFaunaCall.SPOTTED_HYENA_WHOOP.event():null;}
    @Override public int getAmbientSoundInterval() {return 320;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.SPOTTED_HYENA_GROWL.event();}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.43));
        goalSelector.addGoal(2,new Steal());
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.94,87));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override public void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putLong("FedUntil",fedUntil);
    }
    @Override public void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        fedUntil=in.getLongOr("FedUntil",0);
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            lowerO=lower;
            lower=Mth.approach(lower,work()==Work.BITE?1:0,.14F);
            earsO=ears;
            ears=Mth.approach(ears,work()==Work.FLEE?1:0,.21F);
            alertO=alert;
            alert=Mth.approach(alert,work()==Work.WATCH?1:0,.11F);
        }
    }
    public static void lionKill(ServerLevel level,BlockPos fall) {
        var centre=Vec3.atBottomCenterOf(fall);
        long now=level.getGameTime();
        var clan=level.getEntitiesOfClass(Hyena.class,new AABB(fall).inflate(28,6,28),
                h->h.isAlive()&&!h.isLeashed()&&!h.isPassenger()&&h.fedUntil<=now
                        &&h.distanceToSqr(centre)<28*28&&(h.meal==null||h.meal.until<=now));
        if(clan.isEmpty())return;
        clan.sort(Comparator.comparingDouble(h->h.distanceToSqr(centre)));
        int count=Math.min(5,clan.size());
        var scraps=new Scraps(centre,now+600,Math.min(3,count));
        var caller=clan.getFirst();
        caller.playSound(BigFaunaCall.SPOTTED_HYENA_LAUGH.event(),.41F,.96F);
        double angle=Math.atan2(caller.getZ()-centre.z,caller.getX()-centre.x);
        for(int i=0;i<count;i++) {
            var member=clan.get(i);
            double theta=angle+Math.PI*2*i/count;
            var direction=new Vec3(Math.cos(theta),0,Math.sin(theta));
            member.meal=scraps;
            member.seat=centre.add(direction.scale(1.15));
            member.perch=centre.add(direction.scale(7));
        }
    }
    private final class Steal extends Goal {
        private int chewing,moveAt,runUntil;
        Steal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            return meal!=null&&isAlive()&&!isLeashed()&&!isPassenger()&&level().getGameTime()<meal.until
                    &&meal.portions>0&&fedUntil<=level().getGameTime();
        }
        @Override public boolean canContinueToUse() {return canUse();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {chewing=runUntil=moveAt=0;navigation.stop();}
        @Override public void stop() {navigation.stop();show(Work.ROAM);meal=null;}
        private void headTo(Vec3 spot,double speed) {
            if(tickCount>=moveAt) {
                navigation.moveTo(spot.x,spot.y,spot.z,speed);
                moveAt=tickCount+10;
            }
        }
        private Lion guard() {
            var near=level().getEntitiesOfClass(Lion.class,new AABB(BlockPos.containing(meal.place)).inflate(6,3,6),
                    l->!l.isBaby()&&l.isAlive()&&l.distanceToSqr(meal.place)<36);
            return near.isEmpty()?null:near.getFirst();
        }
        @Override public void tick() {
            // Another member can eat the last portion between selector passes.
            if(!canContinueToUse()||tickCount<runUntil)return;
            var guard=guard();
            var centre=meal.place;
            if(guard!=null) {
                chewing=0;
                if(distanceToSqr(centre)<25||distanceToSqr(guard)<12) {
                    var away=position().subtract(guard.position()).multiply(1,0,1).normalize();
                    if(away.lengthSqr()<.1)away=perch.subtract(centre).normalize();
                    show(Work.FLEE);
                    runUntil=tickCount+22;
                    moveAt=0;
                    headTo(position().add(away.scale(7)),1.57);
                    return;
                }
                show(Work.WATCH);
                getLookControl().setLookAt(guard,35,28);
                if(distanceToSqr(centre)>81) {
                    var near=position().subtract(centre).multiply(1,0,1).normalize();
                    headTo(centre.add(near.scale(7)),1.05);
                } else navigation.stop();
                return;
            }
            getLookControl().setLookAt(centre.x,centre.y+.2,centre.z);
            if(distanceToSqr(centre)>4.41||Math.abs(getY()-centre.y)>.8) {
                chewing=0;
                if(work()!=Work.RUSH)moveAt=0;
                show(Work.RUSH);
                headTo(seat,1.36);
                if(navigation.isDone()&&distanceToSqr(centre)<10)
                    getMoveControl().setWantedPosition(centre.x,centre.y,centre.z,.9);
                return;
            }
            navigation.stop();
            show(Work.BITE);
            if(++chewing==32) {
                meal.portions--;
                heal(4);
                fedUntil=level().getGameTime()+12000;
            }
        }
    }
}
