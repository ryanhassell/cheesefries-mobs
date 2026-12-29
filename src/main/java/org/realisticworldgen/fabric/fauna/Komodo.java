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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.BaskGoal;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.WildPrey;
import org.realisticworldgen.planet.PlanetModel;

/** A close warning, one bite, then a slower scent trail. */
public final class Komodo extends PathfinderMob implements ShinyCharm.FreshFieldHost {
    private boolean freshCoat = true;

    @Override public boolean claimFreshCoat() {
        boolean first = freshCoat;
        freshCoat = false;
        return first;
    }

    public static final int WALK=0,GAPE=1,BITE=2,TRACK=3,BASK=4,SNIFF=5;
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
        // A resident without a stored pattern keeps the original chest.
        freshCoat = false;
        super.readAdditionalSaveData(in);
        fullUntil=in.getLongOr("KomodoSatedUntil",0);
    }
    private LivingEntity bitten;
    private MobEffectInstance venom;
    private long expires;
    public float gape,gapeO,snap,snapO,trail,trailO,bask,baskO,sniff,sniffO;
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
        goalSelector.addGoal(3,new MorningBask());
        goalSelector.addGoal(4,new Sniff());
        goalSelector.addGoal(4,new WaterAvoidingRandomStrollGoal(this,.79));
        goalSelector.addGoal(5,new RandomLookAroundGoal(this));
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            gapeO=gape;
            snapO=snap;
            trailO=trail;
            baskO=bask;
            sniffO=sniff;
            gape=Mth.approach(gape,act()==GAPE?1:0,.16F);
            snap=Mth.approach(snap,act()==BITE?1:0,.38F);
            trail=Mth.approach(trail,act()==TRACK?1:0,.11F);
            bask=Mth.approach(bask,act()==BASK&&onGround()&&!isInWater()?1:0,act()==BASK?.045F:.1F);
            sniff=Mth.approach(sniff,act()==SNIFF&&onGround()&&!isInWater()&&!isNoAi()?1:0,.14F);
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
            boolean provoked=idle()&&bitten==null&&tickCount>=next&&level.getDifficulty()!=Difficulty.PEACEFUL;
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
    private boolean idle() {return act()==WALK||act()==BASK||act()==SNIFF;}

    static final BaskGoal.Rules MORNING=new BaskGoal.Rules(s->s.is(Blocks.SAND)||s.is(Blocks.RED_SAND)
            ||s.is(Blocks.GRAVEL)||s.is(Blocks.STONE)||s.is(Blocks.ANDESITE)||s.is(Blocks.GRANITE)
            ||s.is(Blocks.DIORITE)||s.is(Blocks.SANDSTONE)||s.is(Blocks.RED_SANDSTONE),false,500,6000,180,340,0);

    /** Use the same sun and surface rules as the small lizards. This dragon is too large for a
     * .6-block row, so only settle in place, with room for the whole tail to swing. */
    static boolean baskRoom(BaskGoal.Env env,Vec3 feet,boolean turning) {
        var center=BlockPos.containing(feet);
        if(Math.abs(feet.y-center.getY())>.01||!BaskGoal.site(env,MORNING,center.below()))return false;
        double width=turning?2.3:1.0;
        for(var p:BlockPos.betweenClosed(BlockPos.containing(feet.x-2.3,feet.y,feet.z-width),
                BlockPos.containing(feet.x+2.3,feet.y,feet.z+width))) {
            if(!env.passable(p))return false;
            var state=env.state(p);
            if(!state.isAir()&&!state.is(Blocks.SHORT_GRASS))return false;
        }
        // The rotating front claws trace a wider circle than their east-facing footprint.
        double reach=turning?.96:.82;
        for(var p:BlockPos.betweenClosed(BlockPos.containing(feet.x-reach,feet.y-1,feet.z-reach),
                BlockPos.containing(feet.x+reach,feet.y-1,feet.z+reach))) {
            if(!MORNING.surface().test(env.state(p)))return false;
        }
        return true;
    }

    private boolean calm() {
        return isAlive()&&onGround()&&!isInWater()&&!isInLava()&&!isOnFire()&&!isLeashed()
                &&!isPassenger()&&!isVehicle()&&hurtTime==0&&getTarget()==null&&bitten==null&&attacker==null
                &&tickCount>=next&&getDeltaMovement().horizontalDistanceSqr()<.025*.025
                &&(carrion==null||!carrion.carrying())&&getMainHandItem().isEmpty();
    }

    // Only sample food in front of us, clear of the close defensive encounter.
    static boolean scentRange(double dx,double dy,double dz,float yaw) {
        double horizontal=dx*dx+dz*dz;
        if(!(horizontal>=16&&horizontal+dy*dy<=144&&Math.abs(dy)<=2.5))return false;
        float angle=yaw*Mth.DEG_TO_RAD;
        double forward=dz*Mth.cos(angle)-dx*Mth.sin(angle);
        return forward>0&&forward*forward>=.5*horizontal;
    }

    /** Sample the air from where we stand. An offered meal never makes a player prey. */
    final class Sniff extends Goal {
        private int retry,left;
        private Player holder;
        Sniff() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean ready() {
            return !isNoAi()&&level().getGameTime()>=fullUntil&&calm()&&navigation.isDone()&&!getMoveControl().hasWanted();
        }
        private boolean offered(Player p) {
            return p.isAlive()&&p.level()==level()&&!p.isSpectator()&&!p.isCreative()
                    &&scentRange(p.getX()-getX(),p.getY()-getY(),p.getZ()-getZ(),yBodyRot)
                    &&(WildlifeDiet.accepts("komodo_dragon",p.getMainHandItem())
                    ||WildlifeDiet.accepts("komodo_dragon",p.getOffhandItem()));
        }
        private boolean visible(Player p) {
            int x=getBlockX(),z=getBlockZ(),px=p.getBlockX(),pz=p.getBlockZ();
            return level().hasChunksAt(Math.min(x,px),Math.min(z,pz),Math.max(x,px),Math.max(z,pz))&&hasLineOfSight(p);
        }
        @Override public boolean canUse() {
            if(tickCount<retry||act()!=WALK||!ready())return false;
            retry=tickCount+30+random.nextInt(11);
            holder=null;
            for(var p:level().players()) {
                if((holder==null||distanceToSqr(p)<distanceToSqr(holder))&&offered(p)&&visible(p))holder=p;
            }
            return holder!=null;
        }
        @Override public void start() {
            left=40;
            entityData.set(ACT,SNIFF);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return left>0&&holder!=null&&act()==SNIFF&&ready()&&offered(holder);
        }
        @Override public void tick() {
            if(!canContinueToUse()||left%5==0&&!visible(holder)) {stop();return;}
            getLookControl().setLookAt(holder,18,12);
            left--;
        }
        @Override public void stop() {
            if(holder==null)return;
            holder=null;
            if(act()==SNIFF)entityData.set(ACT,WALK);
            retry=tickCount+200+random.nextInt(121);
        }
    }

    final class MorningBask extends Goal {
        private int retry,remaining,turns;
        private Vec3 start;
        MorningBask() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean sunny() {
            var level=level();
            return level.isBrightOutside()&&BaskGoal.sunUp(level.getDefaultClockTime(),level.isRaining(),
                    MORNING.sunFrom(),MORNING.sunTo());
        }
        private boolean occupied() {
            return !level().getEntitiesOfClass(Komodo.class,getBoundingBox().inflate(2.8,.5,.65),
                    other->other!=Komodo.this&&other.isAlive()&&other.act()==BASK).isEmpty();
        }
        @Override public boolean canUse() {
            if(tickCount<retry||(act()!=WALK&&act()!=SNIFF)||!calm()||!navigation.isDone())return false;
            retry=tickCount+60+random.nextInt(41);
            return sunny()&&baskRoom(new BaskGoal.LiveEnv(level()),position(),true)&&!occupied();
        }
        @Override public void start() {
            start=position();
            turns=0;
            remaining=MORNING.minTicks()+random.nextInt(MORNING.maxTicks()-MORNING.minTicks()+1);
            navigation.stop();
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return start!=null&&remaining>0&&turns<32&&idle()&&calm()&&sunny()&&distanceToSqr(start)<.0025;
        }
        @Override public void tick() {
            if(!canContinueToUse()||tickCount%10==0&&!baskRoom(new BaskGoal.LiveEnv(level()),position(),act()!=BASK)) {
                stop();
                return;
            }
            float sun=BaskGoal.sunYaw(level().getDefaultClockTime());
            float yaw=Mth.approachDegrees(getYRot(),sun,7);
            setYRot(yaw);
            setYHeadRot(yaw);
            setYBodyRot(yaw);
            if(Math.abs(Mth.wrapDegrees(sun-yaw))>.5F) {turns++;return;}
            if(act()!=BASK) {
                if(occupied()) {stop();return;}
                entityData.set(ACT,BASK);
            }
            remaining--;
        }
        @Override public void stop() {
            if(start==null)return;
            start=null;
            if(act()==BASK)entityData.set(ACT,WALK);
            retry=tickCount+(remaining<=0?600:120)+random.nextInt(161);
        }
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
            return !idle()&&ready()&&fair(prey)&&distanceToSqr(prey)<(prey instanceof Player?64:4096)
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
