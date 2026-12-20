package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.mob.BaskGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.StrikeGoal;
import org.realisticworldgen.fabric.season.FaunaClimate;

import java.util.EnumSet;
import java.util.function.Predicate;

/** SMALL FAUNA 2.8 (SF2-14). The COMMON GARTER SNAKE of pond edges and wet meadows: it basks coiled on warm stones and logs by
 *  the water, slithers by lateral undulation, swims with its head up, flicks its tongue, and HUNTS the small things of the shore
 *  (an earthworm or a newt on land, a minnow or a newt in the water). It is harmless: picked up (hurt) it thrashes and leaves a
 *  musk cloud, and that is all (no venom, no effect on anyone).
 *
 *  <ul>
 *  <li>BASK ({@link BaskGoal}): on stone, a log or gravel, coiled loosely ({@link #coil()}); only within
 *      {@link #WATER_REACH} of water.</li>
 *  <li>SLITHER: a stroll to a loose point of the shore ({@link Spots}: a scan with a random start, a softmax pick, a claim and a
 *      jittered point, so they never all go to one block), at {@link #SPEED_LAND} on land and {@link #SPEED_SWIM} swimming at the
 *      surface. {@link #wave()} is the undulation phase, advanced by the distance moved.</li>
 *  <li>HUNT: on land {@link StrikeGoal} (aim, lunge, cooldown 1200 to 2400) takes an earthworm or a newt; in the water
 *      {@link SnapPreyGoal} takes a minnow or a newt. The food web decides what: the ONE hunter that takes a newt or an eft
 *      (it is resistant to their toxin, {@link FoodWeb#edibleFor}). It refuses a dart frog or a pebble toad.</li>
 *  <li>TONGUE: a flick every {@link #TONGUE_MIN} to {@link #TONGUE_MAX} ticks.</li>
 *  <li>FLEE ({@link FleeGoal}): a player within {@link #FRIGHT} blocks (sneaking {@link #FRIGHT_SNEAK}) sends it to the water or
 *      under a leaf block, a point each snake chooses for itself.</li>
 *  <li>DORMANT: a stocked snake leaves quietly when the week turns cold ({@link #leaves}); the stock row does not place one under
 *      {@link #ACTIVE_FROM} C.</li>
 *  </ul>
 *  Eaten by: the heron, in water. Drops: nothing. Voices: none of its own (vanilla's hurt, splash and step).
 *
 *  THE RENDER CONTRACT (2.3 and 2.8): {@link #individual()}, {@link #inWater()}, {@link #swim()}, {@link #flee()}, {@link #variant()}
 *  (0), {@link #wave()} (0..1 the undulation phase), {@link #coil()} (0..1), {@link #tongue()} (0..1 through a flick),
 *  {@link #thrash()} (0..1 through the thrash) and {@link #strike()} (0 rest, .5 aimed, 1 lunge). */
public final class GarterSnake extends PathfinderMob implements Mind.Holder,SmallFauna,BaskGoal.Basker,MobBehaviour.Prey,StrikeGoal.Striker {
    private static final EntityDataAccessor<Byte> COIL=SynchedEntityData.defineId(GarterSnake.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> TONGUE=SynchedEntityData.defineId(GarterSnake.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> THRASH=SynchedEntityData.defineId(GarterSnake.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> STRIKE=SynchedEntityData.defineId(GarterSnake.class,EntityDataSerializers.BYTE);

    // ---------------------------------------------------------------- the numbers of section 2.8
    public static final double MAX_HEALTH=4,MOVEMENT_SPEED=.16;
    /** Speed modifiers: slithering on land, swimming at the surface, and a run for cover. */
    public static final double SPEED_LAND=.7,SPEED_SWIM=.5,SPEED_FLEE=1.4;
    /** A player this near sends it to cover; a SNEAKING player is let nearer. */
    public static final double FRIGHT=4,FRIGHT_SNEAK=2.5;
    /** How long a fright is remembered once the thing is out of sight, and how long it holds still under cover (min, spread). */
    public static final int THREAT_MEMORY=20,HOLD_MIN=40,HOLD_SPREAD=81,FLEE_GIVE_UP=160;
    /** The tongue: a flick every this many ticks (rolled), lasting {@link #TONGUE_TICKS}. */
    public static final int TONGUE_MIN=20,TONGUE_MAX=60,TONGUE_TICKS=8;
    /** Picked up (hurt) it thrashes this long and leaves {@link #MUSK_PUFFS} vanilla SNEEZE particles. No new particle. */
    public static final int THRASH_TICKS=20,MUSK_PUFFS=4;
    /** The week temperature (C) under which it is dormant: no stock, and a stocked one leaves. */
    public static final double ACTIVE_FROM=8;
    /** It basks and is stocked only this close to water (blocks). */
    public static final int WATER_REACH=8;
    /** The undulation advance per block moved: one wavelength of the body (20 units) is 1.25 blocks on land, 17 units in the water. */
    public static final float WAVE_PER_BLOCK_LAND=.8F,WAVE_PER_BLOCK_SWIM=.94F;
    /** Ticks between the checks the goals make, and the cover search (blocks across, up and down). */
    public static final int SENSE_EVERY=10,COVER_R=8,COVER_DY=2;
    /** Claim kinds on {@link Spots.Claims} (the snake's own: cover cells hold 2, shore points 1). */
    public static final byte CLAIM_COVER=41,CLAIM_SHORE=42;
    /** What a snake basks on: the lizard's rocks and gravel, and a log. A stand-in the tests may swap. */
    public static Predicate<BlockState> basking=s->s.is(SmallFaunaContent.BASKING_ROCK)||s.is(BlockTags.LOGS);
    /** What sends it to cover: a player who is not a spectator, and what takes small things on the ground. */
    public static final Predicate<Entity> THREATS=e->e instanceof Player p&&!p.isSpectator()||Minds.SMALL_HUNTERS.test(e);

    private boolean stocked,baskOn;
    private Mind mind;
    private float wave,waveO;
    private int nextTongue,tongueLeft,thrashLeft,nextWater;
    private boolean waterNear;
    private Entity threat;
    private long threatAt=Long.MIN_VALUE;

    public GarterSnake(EntityType<? extends GarterSnake> type,Level level) {
        super(type,level);
        getNavigation().setCanFloat(true);
        setPathfindingMalus(PathType.WATER,0F);
        setPathfindingMalus(PathType.WATER_BORDER,0F);
        nextTongue=rollTongue(random);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED)
                .add(Attributes.FOLLOW_RANGE,12);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.GARTER_SNAKE,random);return mind;}
    @Override public boolean canBreatheUnderwater() {return false;}

    // ---------------------------------------------------------------- the pure rules (the tests read these)

    /** The speed modifier of a slither: swimming at the surface is slower than on land. */
    public static double speedFor(boolean inWater) {return inWater?SPEED_SWIM:SPEED_LAND;}
    /** Whether a player at {@code distance} frightens it (a sneaking one is let nearer). Inclusive at the edge. */
    public static boolean frightened(double distance,boolean sneaking) {return distance<=(sneaking?FRIGHT_SNEAK:FRIGHT);}
    /** The next tongue flick, in [{@link #TONGUE_MIN}, {@link #TONGUE_MAX}] ticks. */
    public static int rollTongue(RandomSource random) {return TONGUE_MIN+random.nextInt(TONGUE_MAX-TONGUE_MIN+1);}
    /** 0..1 through a flick of {@code left} ticks to go (out and back in: a triangle). */
    public static float tongueAt(int left) {
        if(left<=0) return 0F;
        float t=1F-(float)left/TONGUE_TICKS;
        return 1F-Math.abs(2F*t-1F);
    }
    /** The undulation phase after moving {@code moved} blocks. */
    public static float advanceWave(float wave,double moved,boolean swimming) {
        return Mth.positiveModulo(wave+(float)moved*(swimming?WAVE_PER_BLOCK_SWIM:WAVE_PER_BLOCK_LAND),1F);
    }
    /** Whether a stocked snake goes home: the week has turned cold (with Dormancy's dead band), nobody is near, and it was not
     *  asked to stay (a name tag). */
    public static boolean leaves(boolean stocked,boolean persistent,double tWeek,boolean playerNear) {
        return stocked&&!persistent&&!playerNear&&Dormancy.goHome(tWeek,ACTIVE_FROM);
    }
    /** A stocked snake that nobody is near goes at once, beyond 64 blocks. */
    public static boolean goesWhenFar(boolean stocked,boolean persistent,boolean playerWithin64) {return stocked&&!persistent&&!playerWithin64;}
    /** What a thrash does to whoever picked it up: nothing. The snake is harmless (2.8). */
    public static final boolean VENOMOUS=false;

    // ---------------------------------------------------------------- synced state

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(COIL,(byte)0);
        data.define(TONGUE,(byte)0);
        data.define(THRASH,(byte)0);
        data.define(STRIKE,(byte)0);
    }
    private static byte pct(float v) {return (byte)Math.clamp(Math.round(v*100F),0,100);}
    private void sync(EntityDataAccessor<Byte> key,float value) {
        byte b=pct(value);
        if(entityData.get(key)!=b) entityData.set(key,b);
    }

    // ---------------------------------------------------------------- the render contract

    /** 0..1 from the UUID, for asymmetry. */
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    public boolean inWater() {return isInWater();}
    /** 0..1: how fast it is moving now. */
    public float swim() {return Math.clamp((float)getDeltaMovement().horizontalDistance()/.12F,0F,1F);}
    /** 0..1: the run for cover (the common burst). */
    public float flee() {return threat()!=null||fleeing?1F:0F;}
    public int variant() {return 0;}
    /** 0..1: the undulation phase (advanced by the distance moved, on both sides). */
    public float wave() {return wave;}
    public float waveO() {return waveO;}
    /** 0..1: loosely coiled while basking. */
    public float coil() {return entityData.get(COIL)/100F;}
    /** 0..1: through a flick of the tongue. */
    public float tongue() {return entityData.get(TONGUE)/100F;}
    /** 0..1: through the thrash of being picked up. */
    public float thrash() {return entityData.get(THRASH)/100F;}
    /** 0 at rest, .5 aimed, 1 through the lunge. */
    public float strike() {return entityData.get(STRIKE)/100F;}
    @Override public void strike(float amount) {sync(STRIKE,amount);}
    @Override public void bask(boolean on) {baskOn=on;}
    @Override public boolean disturbed() {return threat()!=null;}
    private boolean fleeing;

    // ---------------------------------------------------------------- what it senses

    /** It has noticed something to flee from (the senses call this; a test may too). Remembered for {@link #THREAT_MEMORY}. */
    public void startled(Entity by) {
        threat=by;
        threatAt=level().getGameTime();
    }
    public Entity threat() {
        if(threat==null||!threat.isAlive()) return null;
        return level().getGameTime()-threatAt<=THREAT_MEMORY?threat:null;
    }
    private Entity sense() {
        var found=MobBehaviour.feared(this,FRIGHT,THREATS);
        if(found instanceof Player player&&!frightened(Math.sqrt(distanceToSqr(player)),player.isShiftKeyDown())) return null;
        return found;
    }

    // ---------------------------------------------------------------- goals

    @Override protected void registerGoals() {
        Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new FleeGoal());
        goalSelector.addGoal(2,new StrikeGoal(this,this,e->true));
        goalSelector.addGoal(3,new SnapPreyGoal(this,e->true,1.0,StrikeGoal.COOLDOWN_MIN,StrikeGoal.COOLDOWN_MAX,false) {
            @Override public boolean canUse() {return isInWater()&&super.canUse();}
        });
        goalSelector.addGoal(4,new BaskGoal(this,this,new BaskGoal.Rules(s->basking.test(s),false,500,11500,600,2400,SPEED_LAND)) {
            @Override public boolean canUse() {return nearWater()&&super.canUse();}
        });
        goalSelector.addGoal(5,new SlitherGoal());
        goalSelector.addGoal(6,new RandomLookAroundGoal(this));
    }
    /** Mob's constructor builds goals only on a ServerLevel; the tests' plain level is not one, so they ask for the goals here. */
    void buildGoalsForTest() {registerGoals();}
    private static String nameOf(Goal goal) {
        var type=goal.getClass();
        return (type.isAnonymousClass()?type.getSuperclass():type).getSimpleName();
    }
    java.util.List<String> goalNames() {
        var out=new java.util.ArrayList<String>();
        for(var wrapped:goalSelector.getAvailableGoals()) out.add(nameOf(wrapped.getGoal()));
        return out;
    }
    Goal goalNamed(String simpleName) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(nameOf(wrapped.getGoal()).equals(simpleName)) return wrapped.getGoal();
        return null;
    }
    Goal goalOf(Class<?> type) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())) return wrapped.getGoal();
        return null;
    }

    /** Whether water lies within {@link #WATER_REACH}: read at most every 100 ticks (a bounded shell search). */
    boolean nearWater() {
        if(tickCount>=nextWater) {
            nextWater=tickCount+100;
            waterNear=isInWater()||MobBehaviour.nearestWater(level(),blockPosition(),WATER_REACH,2,1)!=null;
        }
        return waterNear;
    }

    private Spots.Env env() {return new Spots.LevelEnv(level());}

    /** A cell a frightened snake may go to: the surface of the water, or ground with a leaf block over it. */
    static boolean cover(LevelReader level,BlockPos cell) {
        if(level.getFluidState(cell).is(FluidTags.WATER)) return !level.getFluidState(cell.above()).is(FluidTags.WATER);
        if(!level.getBlockState(cell).getCollisionShape(level,cell).isEmpty()||!level.getFluidState(cell).isEmpty()) return false;
        if(!level.getBlockState(cell.below()).isFaceSturdy(level,cell.below(),net.minecraft.core.Direction.UP)) return false;
        return level.getBlockState(cell.above()).is(BlockTags.LEAVES)||level.getBlockState(cell.above(2)).is(BlockTags.LEAVES);
    }
    /** A dry cell to slither to, beside the shore: ground to stand on, room to be. */
    static boolean shore(LevelReader level,BlockPos cell) {
        if(!level.getFluidState(cell).isEmpty()||!level.getBlockState(cell).getCollisionShape(level,cell).isEmpty()) return false;
        var below=cell.below();
        return level.getBlockState(below).isFaceSturdy(level,below,net.minecraft.core.Direction.UP)&&level.getFluidState(below).isEmpty();
    }

    /** A threat within reach: it goes to the water or under a leaf block, at a cell of its own picking, and holds there. */
    public final class FleeGoal extends Goal {
        private BlockPos cell;private Spots.Approach approach;private int trip,hold;private Vec3 from;
        public FleeGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {return !isPassenger()&&threat()!=null;}
        @Override public boolean canContinueToUse() {return hold>0||approach!=null&&trip<FLEE_GIVE_UP;}
        @Override public void start() {
            trip=0;hold=0;approach=null;fleeing=true;
            var at=threat().position();
            from=at;
            cell=Spots.choose(env(),Spots.Claims.of(level()),CLAIM_COVER,2,getUUID(),blockPosition(),COVER_R,COVER_DY,random,
                    c->cover(level(),c),
                    c->Math.sqrt(c.distToCenterSqr(at.x,at.y,at.z))-.3*Math.sqrt(c.distSqr(blockPosition())),2.0,level().getGameTime());
            if(cell!=null) {
                var point=Spots.jitter(env(),cell,random,.35);
                if(point==null) point=Vec3.atBottomCenterOf(cell);
                approach=Spots.approach(GarterSnake.this,point,SPEED_FLEE);
                return;
            }
            // No water or leaf cover near: a short run straight away from it, holding where it ends.
            Vec3 away=DefaultRandomPos.getPosAway(GarterSnake.this,6,2,at);
            if(away!=null) approach=Spots.approach(GarterSnake.this,away,SPEED_FLEE);
            else hold=HOLD_MIN+random.nextInt(HOLD_SPREAD);
        }
        @Override public void tick() {
            if(hold>0) {hold--;getNavigation().stop();return;}
            trip++;
            if(approach!=null&&approach.tick()!=Spots.State.MOVING) {
                approach=null;
                hold=HOLD_MIN+random.nextInt(HOLD_SPREAD);
            }
        }
        @Override public void stop() {
            getNavigation().stop();approach=null;fleeing=false;hold=0;
            if(cell!=null) {Spots.Claims.of(level()).release(cell,CLAIM_COVER,getUUID());cell=null;}
            threat=null;
        }
        public BlockPos cell() {return cell;}
        public int hold() {return hold;}
    }

    /** Wanders the shore: a loose point near the water's edge each time (never one block for all), on land at {@link #SPEED_LAND},
     *  and swimming at the surface at {@link #SPEED_SWIM}. */
    public final class SlitherGoal extends Goal {
        private int next=40;private BlockPos cell;private Spots.Approach approach;
        public SlitherGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(tickCount<next||isPassenger()) return false;
            next=tickCount+60+random.nextInt(100);
            boolean swimming=isInWater();
            cell=Spots.choose(env(),Spots.Claims.of(level()),CLAIM_SHORE,1,getUUID(),blockPosition(),6,2,random,
                    c->swimming?cover(level(),c)&&level().getFluidState(c).is(FluidTags.WATER):shore(level(),c),
                    c->0.0,1.5,level().getGameTime());
            if(cell==null) return false;
            var point=Spots.jitter(env(),cell,random,.4);
            if(point==null) point=Vec3.atBottomCenterOf(cell);
            approach=Spots.approach(GarterSnake.this,point,speedFor(swimming));
            return true;
        }
        @Override public boolean canContinueToUse() {return approach!=null&&approach.state()==Spots.State.MOVING;}
        @Override public void tick() {if(approach!=null) approach.tick();}
        @Override public void stop() {
            getNavigation().stop();approach=null;
            if(cell!=null) {Spots.Claims.of(level()).release(cell,CLAIM_SHORE,getUUID());cell=null;}
        }
        public BlockPos cell() {return cell;}
    }

    // ---------------------------------------------------------------- one tick of its own

    @Override public void aiStep() {
        super.aiStep();
        stepWave();
        if(level().isClientSide()) return;
        tickOwn();
    }
    /** The undulation follows the distance moved since last tick, the same on both sides, so nothing about it is synced. */
    public void stepWave() {
        waveO=wave;
        double dx=getX()-xo,dz=getZ()-zo;
        wave=advanceWave(wave,Math.sqrt(dx*dx+dz*dz),isInWater());
    }
    /** The server half of a tick, public so the tests (which have no ServerLevel to run vanilla's {@code aiStep} in) drive it. */
    public void tickOwn() {
        if((tickCount+getId())%SENSE_EVERY==0) {
            var seen=sense();
            if(seen!=null) startled(seen);
        }
        // The coil eases in and out over ten ticks.
        float c=coil(),to=baskOn?1F:0F;
        if(c!=to) sync(COIL,c<to?Math.min(to,c+.1F):Math.max(to,c-.1F));
        // The tongue: a flick every 20 to 60 ticks.
        if(tongueLeft>0) {tongueLeft--;sync(TONGUE,tongueAt(tongueLeft));}
        else if(tickCount>=nextTongue) {tongueLeft=TONGUE_TICKS;nextTongue=tickCount+rollTongue(random);}
        // The thrash runs out.
        if(thrashLeft>0) {thrashLeft--;sync(THRASH,(float)thrashLeft/THRASH_TICKS);}
        // A stocked snake goes home when the week turns cold: one look every 200 ticks (a cell read, cached per cell).
        if((tickCount+getId())%200==0&&level() instanceof ServerLevel server&&stocked) {
            double week=FaunaClimate.at(server,blockPosition()).tWeek();
            if(leaves(stocked,SmallFaunaStock.persistent(this),week,server.getNearestPlayer(this,24)!=null)) discard();
        }
    }

    // ---------------------------------------------------------------- picked up: the thrash and the musk (no venom)

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt) thrashed(level);
        return hurt;
    }
    /** It thrashes for {@link #THRASH_TICKS} and leaves a musk cloud of {@link #MUSK_PUFFS} vanilla SNEEZE particles (no new
     *  particle). It gives the attacker nothing: no effect, no damage. */
    public void thrashed(Level level) {
        thrashLeft=THRASH_TICKS;
        sync(THRASH,1F);
        if(level instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.SNEEZE,getX(),getY()+.1,getZ(),MUSK_PUFFS,.15,.05,.15,.01);
        }
    }
    public int thrashLeft() {return thrashLeft;}

    // ---------------------------------------------------------------- Prey (2.0.3): the heron takes it in water

    @Override public boolean takeableBy(PathfinderMob hunter) {return isAlive()&&!isPassenger();}
    @Override public float worth() {return FoodWeb.worth(FoodWeb.HERON,FoodWeb.GARTER_SNAKE);}

    // ---------------------------------------------------------------- where it lives

    /** The stock puts it down on dry ground by the pond; an egg or a command may put it anywhere. */
    public static boolean checkSpawnRules(EntityType<GarterSnake> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return true;
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        return super.finalizeSpawn(level,difficulty,reason,group);
    }

    // ---------------------------------------------------------------- stocked, saved, despawned

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    @Override public void checkDespawn() {
        if(level() instanceof ServerLevel server&&goesWhenFar(stocked,SmallFaunaStock.persistent(this),server.getNearestPlayer(this,64)!=null)) {
            discard();
            return;
        }
        super.checkDespawn();
    }
    @Override public boolean causeFallDamage(double distance,float multiplier,DamageSource source) {return distance>6&&super.causeFallDamage(distance,multiplier,source);}

    // ---------------------------------------------------------------- the voices (2.0.6): silent but for vanilla's splash and step

    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.GARTER_SNAKE_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.GARTER_SNAKE_DEATH;}
    @Override protected float getSoundVolume() {return .4F;}

    // ---------------------------------------------------------------- saved

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        mind().save(output);
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        mind().load(input);
    }
}
