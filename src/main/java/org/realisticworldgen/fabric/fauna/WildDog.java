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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Nearby hunters share a short-lived chase. Either outcome ends with a reunion. */
public final class WildDog extends PathfinderMob implements ShinyCharm.LocalHost {
    private boolean restoredLocalCoat;
    @Override public boolean restoredLocalCoat() { return restoredLocalCoat; }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        restoredLocalCoat = true;
        super.readAdditionalSaveData(input);
    }

    public enum Work { ROAM, FLANK, CHASE, RALLY, GREET }
    private static final EntityDataAccessor<Integer> WORK=SynchedEntityData.defineId(WildDog.class,EntityDataSerializers.INT);
    private static final Work[] ACTIONS=Work.values();
    private static final class Hunt {
        Springbok quarry;
        final Vec3 centre,side;
        final long start;
        final int[] pack;
        WildDogRally rally;
        Hunt(Springbok animal,Vec3 from,long now,int size) {
            pack=new int[size];
            quarry=animal;
            centre=animal.position();
            Vec3 aim=centre.subtract(from).multiply(1,0,1).normalize();
            side=new Vec3(-aim.z,0,aim.x);
            start=now;
        }
        void finish(Vec3 spot,long now) {
            if(rally==null) {
                rally=new WildDogRally(spot,now);
                quarry=null;
            }
        }
    }
    private Hunt hunt;
    private double flank;
    private long nextHunt,nextScan;
    public float sprint,sprintO,greet,greetO;
    public WildDog(EntityType<? extends WildDog> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,18).add(Attributes.MOVEMENT_SPEED,.32);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,0);
    }
    public Work work() {return ACTIONS[entityData.get(WORK)];}
    private void show(Work work) {if(work()!=work)entityData.set(WORK,work.ordinal());}
    @Override protected float getSoundVolume() {return .29F;}
    @Override protected SoundEvent getAmbientSound() {return work()==Work.ROAM?BigFaunaCall.AFRICAN_WILD_DOG_HOO.event():null;}
    @Override public int getAmbientSoundInterval() {return 500;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.AFRICAN_WILD_DOG_YIP.event();}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.43));
        goalSelector.addGoal(2,new Chase());
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.9,92));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            sprintO=sprint;
            sprint=Mth.approach(sprint,work()==Work.CHASE||work()==Work.FLANK?1:0,.17F);
            greetO=greet;
            greet=Mth.approach(greet,work()==Work.GREET?1:0,.16F);
        }
    }
    static boolean wild(Springbok s) {
        return s.isAlive()&&!s.isBaby()&&!s.hasCustomName()&&!s.isLeashed()&&!s.isPassenger()
                &&!s.isInWater()&&!s.isPersistenceRequired()&&!s.isInLove();
    }
    private boolean ready() {
        return isAlive()&&!isLeashed()&&!isPassenger()&&!isInWater()&&!isNoAi();
    }
    private boolean canRally() {
        return ready()&&!mayBeLeashed()&&!isVehicle()&&!isOnFire()&&hurtTime==0;
    }
    private void recruit(long now) {
        nextScan=now+40+random.nextInt(31);
        var target=level().getEntitiesOfClass(Springbok.class,getBoundingBox().inflate(19,4,19),
                s->wild(s)&&distanceToSqr(s)>16&&hasLineOfSight(s)).stream()
                .min(Comparator.comparingDouble(s->distanceToSqr(s))).orElse(null);
        if(target==null)return;
        var dogs=level().getEntitiesOfClass(WildDog.class,getBoundingBox().inflate(12,4,12),
                d->d.ready()&&d.hunt==null&&d.nextHunt<=now&&d.hasLineOfSight(target));
        if(dogs.size()<2)return;
        int n=Math.min(6,dogs.size());
        var group=new Hunt(target,position(),now,n);
        dogs.sort(Comparator.comparingDouble(d->d.position().dot(group.side)));
        for(int i=0;i<n;i++) {
            WildDog dog=dogs.get(i);
            group.pack[i]=dog.getId();
            dog.hunt=group;
            dog.flank=i<n/2?-3.6-i:3.6+i-n/2;
            dog.nextHunt=now+6000;
        }
    }
    private final class Chase extends Goal {
        int moveAt,biteAt;
        Chase() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            long now=level().getGameTime();
            if(hunt!=null&&now>hunt.start+310)hunt=null;
            if(!ready())return false;
            if(hunt==null&&nextHunt<=now&&nextScan<=now)recruit(now);
            return hunt!=null;
        }
        @Override public boolean canContinueToUse() {
            return ready()&&hunt!=null&&(hunt.rally==null||level().getGameTime()<hunt.rally.end);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {moveAt=biteAt=0;navigation.stop();}
        @Override public void stop() {navigation.stop();show(Work.ROAM);hunt=null;}
        private void run(Vec3 spot,double speed) {
            if(tickCount<moveAt)return;
            navigation.moveTo(spot.x,spot.y,spot.z,speed);
            moveAt=tickCount+7;
        }
        private boolean loadedTo(Vec3 point) {
            var line=new AABB(position(),point).inflate(1e-6);
            return level().hasChunksAt(BlockPos.containing(line.getMinPosition()),BlockPos.containing(line.getMaxPosition()));
        }
        // Resolve at most five other recruits. An ID reused after unloading cannot inherit the hunt.
        private WildDog partner(WildDogRally rally) {
            WildDog best=null;
            double score=Double.POSITIVE_INFINITY;
            for(int id:hunt.pack) {
                if(id==getId()||!(level().getEntity(id) instanceof WildDog d)||d.hunt!=hunt||d.level()!=level()
                        ||!d.canRally()||d.work()==Work.ROAM||!d.onGround()||d.isInvisible())continue;
                double rank=rally.rank(position(),d.position());
                if(rank>=score)continue;
                if(!loadedTo(d.position())||!hasLineOfSight(d))continue;
                score=rank;
                best=d;
            }
            return best;
        }
        private void regroup(WildDogRally rally,long now) {
            var here=rally.spot;
            if(!canRally()||now>=rally.end
                    ||distanceToSqr(here)>32*32||!loadedTo(here)) {
                stop();
                return;
            }
            // Drop the last chase path immediately, even inside its seven-tick repath interval.
            if(work()!=Work.RALLY&&work()!=Work.GREET) {
                navigation.stop();
                moveAt=0;
            }
            if(!rally.arrived(position())) {
                show(Work.RALLY);
                getLookControl().setLookAt(here.x,here.y+.75,here.z);
                run(here,1.3);
                return;
            }
            navigation.stop();
            WildDog mate=onGround()&&!isInvisible()?partner(rally):null;
            if(mate!=null)getLookControl().setLookAt(mate,35,22);
            if(mate==null||!rally.arrived(mate.position())) {
                show(Work.RALLY);
                return;
            }
            show(Work.GREET);
            if(rally.call(now))playSound(BigFaunaCall.AFRICAN_WILD_DOG_TWITTER.event(),.31F,1);
        }
        @Override public void tick() {
            if(hunt==null)return;
            long now=level().getGameTime();
            Springbok animal=hunt.quarry;
            long age=now-hunt.start;
            if(hunt.rally==null&&(age>=160||animal.level()!=level()||!wild(animal)||distanceToSqr(animal)>32*32))
                hunt.finish(position(),now);
            if(hunt.rally!=null) {
                regroup(hunt.rally,now);
                return;
            }
            getLookControl().setLookAt(animal,35,25);
            if(age<35) {
                show(Work.FLANK);
                run(hunt.centre.add(hunt.side.scale(flank)),1.32);
                return;
            }
            show(Work.CHASE);
            run(animal.position(),1.52);
            if(tickCount>=biteAt&&distanceToSqr(animal)<2.3&&hasLineOfSight(animal)
                    &&level() instanceof ServerLevel server) {
                biteAt=tickCount+22;
                if(animal.hurtServer(server,damageSources().mobAttack(WildDog.this),5)) {
                    heal(1);
                    if(!animal.isAlive())hunt.finish(position(),now);
                }
            }
        }
    }
}
