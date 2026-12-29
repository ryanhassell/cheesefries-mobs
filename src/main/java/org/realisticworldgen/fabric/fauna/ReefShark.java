package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.animal.AgeableWaterCreature;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import java.util.EnumSet;
import org.realisticworldgen.fabric.mob.BaitFeedGoal;
import org.realisticworldgen.fabric.mob.ChumGoal;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.PatrolWaterGoal;
import org.realisticworldgen.fabric.mob.PreyFright;
import org.realisticworldgen.fabric.mob.ReefStrikeGoal;
import org.realisticworldgen.fabric.mob.Shoal;
import org.realisticworldgen.fabric.mob.SwimControl;
import org.realisticworldgen.fabric.mob.Tell;

/** MORE FAUNA MF-B13 (design/more-fauna/reef_shark.md). THE BLACKTIP REEF SHARK: the reef's top predator, and it never attacks a
 *  player.
 *
 *  <p>It patrols its home reef ({@link PatrolWaterGoal}, fin out in the shallows), joins a warm cod bait ball by itself
 *  ({@link SatedBaitFeed}), comes to raw fish dropped in the water ({@link ChumGoal}) and takes reef fish after a visible
 *  10-tick tell ({@link ReefStrikeGoal}). Reef fish within 2.5 blocks are shoved away every 20 ticks ({@link PreyFright}), so prey
 *  reacts with no mixin. It is sated for minutes after a meal (a pup never strikes), bolts when hit, and flops towards water when
 *  stranded. It has no melee goal and {@link #canAttack} refuses a player outright. Pups (a stocked shark placed in water 4 deep
 *  or less is one time in two) are an {@link AgeableMob}'s babies, with a box of their own.
 *
 *  <p>The render contract is {@link Act} with {@link #act()}, {@link #beat()}, {@link #tellTicks()} and {@code isBaby()}; the
 *  server writes them into synced data every few ticks, the client only reads. */
public final class ReefShark extends AgeableWaterCreature implements Mind.Holder,SmallFauna,ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;
    private boolean stocked;
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean value) {stocked=value;}
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this)||hasCustomName()||isLeashed())&&super.shouldBeSaved();
    }
    @Override public void checkDespawn() {
        if(!stocked||hasCustomName()||isLeashed()||!SmallFaunaStock.farGone(this))super.checkDespawn();
    }

    /** What it is doing, for the model (reef_shark.md 9). */
    public enum Act {CRUISE,GLIDE,SHALLOWS,TELL,STRIKE,SHAKE,BOLT,STRANDED}
    private static final EntityDataAccessor<Byte> ACT=SynchedEntityData.defineId(ReefShark.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> BEAT=SynchedEntityData.defineId(ReefShark.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> TELL=SynchedEntityData.defineId(ReefShark.class,EntityDataSerializers.INT);

    /** The hitbox: .6 x .35, a pup .25 x .2 (Z3's floor), in blocks. */
    public static final float WIDTH=.6F,HEIGHT=.35F,PUP_WIDTH=.25F,PUP_HEIGHT=.2F;
    /** Health, the top speed in open water (blocks a tick; about 1.0 a second at a modifier of one, 2.5 bolting), the movement
     *  speed attribute that top speed is expressed against. */
    public static final double HEALTH=14,TOP=.05,SPEED=.5;
    /** How far prey is shoved from it, in blocks beyond the box; and how often (ticks). */
    public static final double FRIGHT_GROW=2.5;
    public static final int FRIGHT_EVERY=20,ACT_EVERY=5,SHAKE_TICKS=10;
    /** Sated after a bait ball (five fish). */
    public static final int BALL_SATED=3600;
    /** The shallows: water this deep or less is where the fin shows and where pups stay. */
    public static final int SHALLOW=3,NURSERY=4;

    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.REEF_SHARK,random);return mind;}

    private ReefStrikeGoal strike;
    private long satedUntil,shakeUntil;
    private boolean striking;
    private static final EntityDataAccessor<Byte> GLANCE=SynchedEntityData.defineId(ReefShark.class,EntityDataSerializers.BYTE);
    private float glanceO,glance;

    private void glanceSide(byte side) {
        if(entityData.get(GLANCE)!=side) entityData.set(GLANCE,side);
    }
    public float glance(float partial) {
        return hurtTime>0||!isInWater()||isPassenger()||isVehicle()||isNoAi()?0:net.minecraft.util.Mth.lerp(partial,glanceO,glance);
    }

    public ReefShark(EntityType<? extends ReefShark> type,Level level) {
        super(type,level);
        moveControl=new SwimControl<>(this,85,12,SwimControl.factor(TOP,SPEED),.1F);
        lookControl=new SwimControl.Look(this,12);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,HEALTH)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.FOLLOW_RANGE,16);
    }

    // ---------------------------------------------------------------- the goals

    /** A bait-ball feed that a sated shark does not join, and that sates it for {@link #BALL_SATED} after five fish. */
    public static final class SatedBaitFeed extends BaitFeedGoal {
        private final ReefShark shark;
        SatedBaitFeed(ReefShark shark) {super(shark,FoodWeb.REEF_SHARK,1.4,false);this.shark=shark;}
        @Override public boolean canUse() {return !shark.isBaby()&&!shark.sated()&&super.canUse();}
        @Override public void stop() {
            boolean full=fed()>=FILL;
            super.stop();
            if(full) shark.sate(BALL_SATED);
        }
    }

    /** The patrol of one age: goals are registered before the age is known, so the adult's and the pup's patrols are both
     *  registered and each runs only for its age. A pup keeps to the small home it was put down at (the nursery flats). */
    public static final class GatedPatrol extends Goal {
        private final ReefShark shark;private final boolean pup;private final PatrolWaterGoal inner;
        private final ReefSharkGlance look;
        GatedPatrol(ReefShark shark,boolean pup) {
            look=pup?null:new ReefSharkGlance();
            this.shark=shark;this.pup=pup;
            var settings=patrol(pup);
            inner=new PatrolWaterGoal(shark,settings,null,pup?
                    (cell,height)->ReefNursery.point(shark.level(),settings,cell,height):null);
            setFlags(EnumSet.of(Flag.MOVE));
        }
        /** Pure: whether the patrol made for {@code pup} runs for a shark that {@code baby} says is one. */
        public static boolean runsFor(boolean pup,boolean baby) {return pup==baby;}
        @Override public boolean canUse() {return runsFor(pup,shark.isBaby())&&inner.canUse();}
        @Override public boolean canContinueToUse() {return runsFor(pup,shark.isBaby())&&inner.canContinueToUse();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {inner.start();}
        @Override public void stop() {
            if(look!=null) {
                look.stop();
                shark.glanceSide((byte)0);
            }
            inner.stop();
        }
        @Override public void tick() {
            inner.tick();
            if(look!=null)shark.glanceSide(look.tick(shark,inner.run()));
        }
    }

    /** The shark's patrol: a home area of 24 blocks, legs 6 to 20, 1 to 3 above the bed (the fin out in 3 or less), and one leg
     *  in four a slow pass 4 to 6 from a swimmer. A pup keeps a smaller home. */
    public static PatrolWaterGoal.Patrol patrol(boolean pup) {
        return PatrolWaterGoal.Patrol.of(LooseSpots.PATROL,LooseSpots.PATROL_CAPACITY,pup?10:24)
                .legs(6,20,1,3).curious(16,4,1,100);
    }
    @Override protected void registerGoals() {
        strike=new ReefStrikeGoal(this);
        goalSelector.addGoal(1,new SatedBaitFeed(this));
        goalSelector.addGoal(2,strike);
        goalSelector.addGoal(3,new ChumGoal(this,1.2));
        goalSelector.addGoal(4,new GatedPatrol(this,false));
        goalSelector.addGoal(4,new GatedPatrol(this,true));
    }
    @Override protected PathNavigation createNavigation(Level level) {return new WaterBoundPathNavigation(this,level);}
    public ReefStrikeGoal strikeGoal() {return strike;}

    // ---------------------------------------------------------------- state

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACT,(byte)Act.CRUISE.ordinal());
        builder.define(BEAT,(byte)50);
        builder.define(TELL,0);
        builder.define(GLANCE,(byte)0);
    }
    /** Sated until this game tick. */
    public boolean sated() {return level().getGameTime()<satedUntil;}
    public void sate(int ticks) {satedUntil=Math.max(satedUntil,level().getGameTime()+ticks);}
    public long satedUntil() {return satedUntil;}
    /** The strike goals report: the synced tell counter ({@link Tell#sync}) and whether the lunge is running. */
    public void strikeState(int tellSync,boolean lunging) {
        if(entityData.get(TELL)!=tellSync) entityData.set(TELL,tellSync);
        // MF-V3: a fin rush breaking the surface, only as a strike starts in water 3 deep or less.
        if(lunging&&!striking&&splashNow(false,true,isInWater()?MobSpawns.waterDepth(level(),blockPosition(),SPLASH_DEPTH+1):Integer.MAX_VALUE))
            FaunaVoice.say(this,"reef_shark","splash",1F);
        striking=lunging;
    }
    /** MF-V3 (reef_shark.md 8): the splash is for a strike that starts in water at most this deep. */
    public static final int SPLASH_DEPTH=3;
    /** Pure: the splash sounds on the tick the lunge begins, and only in water {@link #SPLASH_DEPTH} deep or less. */
    public static boolean splashNow(boolean wasLunging,boolean lunging,int waterDepth) {
        return lunging&&!wasLunging&&waterDepth<=SPLASH_DEPTH;
    }
    /** A take: the head shake, the mind's meal, and the strike's wet snap. {@code fish} is null for a chum mouthful. */
    public void tookFish(LivingEntity fish) {
        shakeUntil=level().getGameTime()+SHAKE_TICKS;
        mind().ate(blockPosition());
        FaunaVoice.say(this,"reef_shark","strike",1F);   // MF-V3
    }
    public Act act() {return Act.values()[Math.floorMod(entityData.get(ACT),Act.values().length)];}
    /** The tail beat rate, 0 to 1. */
    public float beat() {return entityData.get(BEAT)/100F;}
    /** The synced tell counter: 0, or 1 + ticks of the tell shown. */
    public int tellTicks() {return entityData.get(TELL);}

    /** Pure: the act from its facts. Stranded beats all; a hit shark bolts; then the tell, the lunge, the shake; then the pace. */
    public static Act actOf(boolean inWater,boolean hurtLately,boolean telling,boolean lunging,boolean shaking,boolean shallows,double speed) {
        if(!inWater) return Act.STRANDED;
        if(hurtLately) return Act.BOLT;
        if(telling) return Act.TELL;
        if(lunging) return Act.STRIKE;
        if(shaking) return Act.SHAKE;
        if(shallows) return Act.SHALLOWS;
        return speed<.012?Act.GLIDE:Act.CRUISE;
    }
    /** Pure: the tail beat of each act, 0 to 1 (never zero: a shark must keep swimming). */
    public static float beatOf(Act act) {
        return switch(act) {
            case GLIDE->.2F;case CRUISE->.5F;case SHALLOWS->.45F;case SHAKE->.6F;case TELL,STRIKE,BOLT,STRANDED->1F;
        };
    }
    private void publishAct() {
        long now=level().getGameTime();
        boolean hurt=getLastHurtByMob()!=null&&tickCount-getLastHurtByMobTimestamp()<=40;
        int depth=MobSpawns.waterDepth(level(),blockPosition(),SHALLOW+1);
        var act=actOf(isInWater(),hurt,Tell.winding(entityData.get(TELL)),striking,now<shakeUntil,isInWater()&&depth<=SHALLOW,getDeltaMovement().horizontalDistance());
        if(entityData.get(ACT)!=(byte)act.ordinal()) entityData.set(ACT,(byte)act.ordinal());
        byte beat=(byte)Math.round(beatOf(act)*100);
        if(entityData.get(BEAT)!=beat) entityData.set(BEAT,beat);
    }

    // ---------------------------------------------------------------- every tick it lives

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            glanceO=glance;
            glance=net.minecraft.util.Mth.approach(glance,entityData.get(GLANCE),.125F);
            return;
        }
        if(tickCount%ACT_EVERY==0) publishAct();
        if(tickCount%FRIGHT_EVERY==0&&isInWater()) {
            PreyFright.scan(this,FRIGHT_GROW,fish->FoodWeb.takesVanilla(FoodWeb.REEF_SHARK,FoodWeb.id(fish)),Shoal.FLEE);
        }
        if(tickCount%20==0) mind().tick(this);
        if(!isInWater()&&onGround()&&!isPassenger()&&tickCount%10==0) flopHome();
    }
    /** Search only the loaded part of the 13 by 13 bank, in the original tie order. */
    private void flopHome() {
        var here=blockPosition();
        int west=(here.getX()-6)>>4,north=(here.getZ()-6)>>4;
        int east=(here.getX()+6)>>4,south=(here.getZ()+6)>>4;
        var chunks=new LevelChunk[4];
        for(int x=west;x<=east;x++) for(int z=north;z<=south;z++)
            chunks[2*(x-west)+z-north]=level().getChunkSource().getChunkNow(x,z);
        Vec3 way=null;
        int best=Integer.MAX_VALUE;
        var at=new BlockPos.MutableBlockPos();
        for(int dx=-6;dx<=6;dx++) for(int dz=-6;dz<=6;dz++) {
            int d=dx*dx+dz*dz;
            if(d==0||d>=best) continue; // The support under the shark gives no horizontal escape.
            at.set(here.getX()+dx,here.getY()-1,here.getZ()+dz);
            var chunk=chunks[2*((at.getX()>>4)-west)+(at.getZ()>>4)-north];
            if(chunk==null||!level().isInValidBounds(at)) continue;
            var state=chunk.getBlockState(at);
            if(!state.getFluidState().is(FluidTags.WATER)||!state.getCollisionShape(EmptyBlockGetter.INSTANCE,at).isEmpty()) continue;
            var above=at.above();
            if(!chunk.getBlockState(above).getCollisionShape(EmptyBlockGetter.INSTANCE,above).isEmpty()) continue;
            best=d;
            way=new Vec3(dx,0,dz);
        }
        Vec3 v=way==null?new Vec3((random.nextFloat()-.5F)*.3,0,(random.nextFloat()-.5F)*.3):way.normalize().scale(.18);
        setDeltaMovement(v.x,.3,v.z);
        var flop=FaunaVoice.of("reef_shark","flop");   // MF-V3: the stranded flop is its own event over vanilla's cod flop
        playSound(flop!=null?flop:SoundEvents.COD_FLOP,.4F,1F);
    }
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        moveRelative(getSpeed(),input);
        move(MoverType.SELF,getDeltaMovement());
        setDeltaMovement(getDeltaMovement().scale(.9));
    }
    @Override public boolean canBreatheUnderwater() {return true;}
    /** It never attacks a player, on any difficulty. */
    @Override public boolean canAttack(LivingEntity target) {return !(target instanceof Player)&&super.canAttack(target);}
    @Override public boolean isPushable() {return true;}
    @Override public boolean canBeLeashed() {return false;}

    // ---------------------------------------------------------------- spawning

    /** A spawn egg always passes; otherwise the warm reef water ({@link ReefSharkContent#inReefSharkWater}). */
    public static boolean checkSpawnRules(EntityType<ReefShark> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return ReefSharkContent.inReefSharkWater(level,pos);
    }
    /** Pure: whether a stocked shark placed where the water is {@code depth} deep is a pup: one time in two where 4 or less. */
    public static boolean pupHere(EntitySpawnReason reason,int depth,boolean coin) {
        return reason==EntitySpawnReason.NATURAL&&depth<=NURSERY&&coin;
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        // Vanilla's baby roll is off (a pup is only ever in the nursery shallows); the nursery rule below is ours.
        if(pupHere(reason,MobSpawns.waterDepth(level,blockPosition(),NURSERY+1),random.nextBoolean())) setAge(-24000);
        return super.finalizeSpawn(level,difficulty,reason,group!=null?group:new AgeableMob.AgeableMobGroupData(false));
    }
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {return null;}
    @Override public boolean canBreed() {return false;}
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {
        return isBaby()?EntityDimensions.scalable(PUP_WIDTH,PUP_HEIGHT).withEyeHeight(.12F):super.getDefaultDimensions(pose);
    }

    // ---------------------------------------------------------------- sounds and saving

    @Override protected SoundEvent getHurtSound(DamageSource source) {return FaunaVoice.of("reef_shark","hurt");}
    @Override protected SoundEvent getDeathSound() {return FaunaVoice.of("reef_shark","death");}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        mind().save(output);
    }
    @Override public boolean claimFreshCoat() {
        boolean first=freshCoat;
        freshCoat=false;
        return first;
    }

    @Override public void readAdditionalSaveData(ValueInput input) {
        // Older sharks may have only their original UUID-based appearance.
        freshCoat=false;
        super.readAdditionalSaveData(input);
        mind().load(input);
    }
}
