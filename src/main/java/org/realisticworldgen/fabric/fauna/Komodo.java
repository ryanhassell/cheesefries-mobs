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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.mob.ScavengeGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.WildPrey;
import org.realisticworldgen.planet.PlanetModel;

/** A close warning, one bite, then a slower scent trail. */
public final class Komodo extends PathfinderMob {
    public static final int WALK=0,GAPE=1,BITE=2,TRACK=3;
    private static final EntityDataAccessor<Integer> ACT=SynchedEntityData.defineId(Komodo.class,EntityDataSerializers.INT);
    private int next;
    private Player attacker;
    private ScavengeGoal carrion;
    private long fullUntil;
    @Override public void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putLong("KomodoSatedUntil",fullUntil);
    }
    @Override public void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        fullUntil=in.getLongOr("KomodoSatedUntil",0);
    }
    private LivingEntity bitten;
    private MobEffectInstance venom;
    private long expires;
    public float gape,gapeO,snap,snapO,trail,trailO;
    public Komodo(EntityType<? extends Komodo> type,Level level) {super(type,level);}
    public static boolean habitat(PlanetModel p,int x,int z) {
        return MobSpawns.onBareShore(p,x,z)&&CrocodileContent.warmBand(MobSpawns.thermal(p,x,z))
                &&MobSpawns.wetness(p,x,z)<=MobSpawns.SUN_WETTEST;
    }
    static boolean ground(LevelAccessor level,BlockPos pos) {
        var p=MobSpawns.planet(level);
        return p!=null&&habitat(p,pos.getX(),pos.getZ())&&level.getBlockState(pos).isAir()
                &&level.getBlockState(pos.below()).isSolid();
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,31).add(Attributes.MOVEMENT_SPEED,.245)
                .add(Attributes.ATTACK_DAMAGE,3);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(ACT,WALK);
    }
    public int act() {return entityData.get(ACT);}
    @Override protected float getSoundVolume() {return .18F;}
    @Override public int getAmbientSoundInterval() {return 467;}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.KOMODO_DRAGON_RASP.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.KOMODO_DRAGON_WARNING.event();}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new Hunt());
        carrion=new ScavengeGoal(this,.9,24,false,()->level().getGameTime()>=fullUntil,
                ()->fullUntil=level().getGameTime()+48000);
        goalSelector.addGoal(2,carrion);
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.79));
        goalSelector.addGoal(4,new RandomLookAroundGoal(this));
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            gapeO=gape;
            snapO=snap;
            trailO=trail;
            gape=Mth.approach(gape,act()==GAPE?1:0,.16F);
            snap=Mth.approach(snap,act()==BITE?1:0,.38F);
            trail=Mth.approach(trail,act()==TRACK?1:0,.11F);
        } else if(bitten!=null) {
            if(level().getDifficulty()==Difficulty.PEACEFUL)breakOff();
            else if(!ours())forget();
        }
    }
    private boolean ours() {
        return bitten!=null&&bitten.isAlive()&&bitten.level()==level()&&venom!=null
                &&bitten.getEffect(MobEffects.POISON)==venom&&venom.getAmplifier()==(bitten instanceof Player?0:1)
                &&!venom.isInfiniteDuration()&&venom.getDuration()<=expires-level().getGameTime()+1;
    }
    private void forget() {
        bitten=null;
        venom=null;
    }
    private void breakOff() {
        if(ours())bitten.removeEffect(MobEffects.POISON);
        forget();
        entityData.set(ACT,WALK);
        next=tickCount+240;
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        boolean hurt=super.hurtServer(level,source,amount);
        if(hurt) {
            boolean provoked=act()==WALK&&bitten==null&&tickCount>=next&&level.getDifficulty()!=Difficulty.PEACEFUL;
            breakOff();
            if(provoked&&source.getEntity() instanceof Player p&&fair(p)&&distanceToSqr(p)<64) {
                attacker=p;
                next=tickCount;
            }
        }
        return hurt;
    }
    private boolean fair(LivingEntity e) {
        if(e==null||!e.isAlive()||e.level()!=level()||e.isPassenger()||e.isVehicle()||isAlliedTo(e))return false;
        if(e instanceof Player p)return !p.isCreative()&&!p.isSpectator();
        var id=FoodWeb.id(e);
        return WildPrey.ok(e)&&!(e instanceof Mob a&&a.isPersistenceRequired())
                &&(id.equals(FoodWeb.RABBIT)||id.equals(FoodWeb.MEERKAT)||id.equals(FoodWeb.WILDEBEEST)&&e.isBaby());
    }
    private final class Hunt extends Goal {
        LivingEntity prey;
        int age,warning,scan;
        Hunt() {setFlags(EnumSet.of(Flag.LOOK,Flag.MOVE));}
        private boolean ready() {
            return !isInWater()&&!isLeashed()&&!isVehicle()&&!isPassenger()&&level().getDifficulty()!=Difficulty.PEACEFUL;
        }
        @Override public boolean canUse() {
            if(!ready()||tickCount<next||bitten!=null)return false;
            warning=20;
            if(attacker!=null) {
                prey=attacker;
                attacker=null;
                return fair(prey)&&distanceToSqr(prey)<64&&hasLineOfSight(prey);
            }
            if(tickCount<scan)return false;
            scan=tickCount+12;
            if(carrion.carrying()) {
                prey=level().getNearestPlayer(Komodo.this,2);
                warning=40;
                return fair(prey)&&hasLineOfSight(prey);
            }
            if(level().getGameTime()<fullUntil)return false;
            warning=28;
            prey=level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(3.5,1,3.5),
                    e->!(e instanceof Player)&&fair(e)&&distanceToSqr(e)<12.25&&hasLineOfSight(e)).stream()
                    .min(Comparator.comparingDouble(Komodo.this::distanceToSqr)).orElse(null);
            return prey!=null;
        }
        @Override public void start() {
            age=0;
            navigation.stop();
            entityData.set(ACT,GAPE);
            playSound(BigFaunaCall.KOMODO_DRAGON_WARNING.event(),.24F,1);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return act()!=WALK&&ready()&&fair(prey)&&distanceToSqr(prey)<(prey instanceof Player?64:4096)
                    &&age<(prey instanceof Player?100:2400)&&(age<warning+8||!(prey instanceof Player)&&ours());
        }
        @Override public void tick() {
            if(!canContinueToUse())return;
            getLookControl().setLookAt(prey,36,27);
            age++;
            if(age<warning) {
                if(warning!=40&&age>12&&distanceToSqr(prey)>2)navigation.moveTo(prey,1.18);
            } else if(age==warning) {
                navigation.stop();
                entityData.set(ACT,BITE);
                playSound(BigFaunaCall.KOMODO_DRAGON_SNAP.event(),.21F,.96F);
                if(distanceToSqr(prey)>4||!hasLineOfSight(prey))return;
                if(doHurtTarget((ServerLevel)level(),prey)&&prey.isAlive()&&!prey.hasEffect(MobEffects.POISON)) {
                    boolean person=prey instanceof Player;
                    var effect=new MobEffectInstance(MobEffects.POISON,person?200:600,person?0:1);
                    if(!person)prey.addEffect(new MobEffectInstance(MobEffects.SLOWNESS,600,0),Komodo.this);
                    if(prey.addEffect(effect,Komodo.this)) {
                        venom=effect;
                        expires=level().getGameTime()+effect.getDuration();
                        bitten=prey;
                    }
                }
            } else if(age>=warning+8&&!(prey instanceof Player)&&ours()) {
                entityData.set(ACT,TRACK);
                if(distanceToSqr(prey)<4)navigation.stop();
                else if(age%(distanceToSqr(prey)<256?20:40)==0)navigation.moveTo(prey,.85);
            }
        }
        @Override public void stop() {
            prey=null;
            navigation.stop();
            next=tickCount+240;
            entityData.set(ACT,WALK);
        }
    }
}
