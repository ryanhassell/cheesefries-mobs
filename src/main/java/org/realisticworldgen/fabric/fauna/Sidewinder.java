package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.StrikeGoal;

import java.util.EnumSet;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** SMALL FAUNA 2.29 (SF2-35). The SIDEWINDER, the horned rattlesnake of the sand dunes: it moves by sidewinding (the body held at
 *  60 degrees to the way it travels, lifted in loops so only two points touch the hot sand), leaves rows of J-shaped tracks
 *  (client only, {@code TrackDecals}), BURIES itself coiled at the foot of a dune flank or beside a dead bush by day with only the
 *  eyes and horns showing, ambushes lizards that come within a stride of it, and RATTLES at anyone who comes near.
 *
 *  <ul>
 *  <li>SIDEWIND: it wanders the dune sand at dusk and night ({@link SidewindGoal}, a loose point each time through {@link Spots})
 *      at {@link #SPEED_WIND}. {@link #wind()} is the gait phase, advanced by the distance moved on both sides.</li>
 *  <li>BURY ({@link BuryGoal}): by day it goes to the foot of a dune flank or the side of a dead bush, a cell of its own picking, coils
 *      there and sinks to {@link #BURIED_DEPTH}. No block changes: the renderer lowers the drawing ({@link SidewinderPose}). At dusk
 *      it comes up. Removing the last bit of cover flushes it in a small puff of sand.</li>
 *  <li>AMBUSH: {@link StrikeGoal} (the garter snake's, 2.8) on a lizard within {@link #AMBUSH_RANGE} of it, buried or not.</li>
 *  <li>RATTLE ({@link #RATTLE_TICKS} ticks): a player within {@link #RATTLE_RANGE} makes it raise the tail and rattle. Only AFTER the
 *      rattle may it strike: a player who is still within {@link #BITE_RANGE} when the rattle ends, or who hits it after it has
 *      rattled (and a hit before one makes it rattle first), gets ONE defensive strike. The strike poisons (Poison I for
 *      {@link #POISON_TICKS}) once per {@link #POISON_REST} ticks per player; then it sidewinds away ({@link AwayGoal}).</li>
 *  </ul>
 *  Eats: lizard (the food web). Eaten by: nothing. Drops: nothing. Voices: {@code sidewinder.rattle} and {@code sidewinder.hiss} are
 *  SF2-41b-i's ({@link #rattleVoice}, {@link #hissVoice}).
 *
 *  THE RENDER CONTRACT (2.3 and 2.29): {@link #individual()}, {@link #inWater()}, {@link #swim()}, {@link #flee()}, {@link #variant()}
 *  (0), {@link #wind()} (0..1 gait phase), {@link #buried()} (0..{@link #BURIED_DEPTH}), {@link #coil()} (0..1),
 *  {@link #rattle()} (0..1) and {@link #strike()} (0 rest, .5 aimed, 1 lunge). */
public final class Sidewinder extends PathfinderMob implements Mind.Holder,SmallFauna,StrikeGoal.Striker, ShinyCharm.LocalHost {
    private boolean restoredLocalCoat;
    @Override public boolean restoredLocalCoat() { return restoredLocalCoat; }

    private static final EntityDataAccessor<Byte> BURIED=SynchedEntityData.defineId(Sidewinder.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> COIL=SynchedEntityData.defineId(Sidewinder.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> RATTLE=SynchedEntityData.defineId(Sidewinder.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> STRIKE=SynchedEntityData.defineId(Sidewinder.class,EntityDataSerializers.BYTE);

    // ---------------------------------------------------------------- the numbers of section 2.29
    public static final double MAX_HEALTH=6,MOVEMENT_SPEED=.2;
    /** Speed modifiers: sidewinding at dusk and night, and the run away after a strike. */
    public static final double SPEED_WIND=.35,SPEED_AWAY=.6;
    /** How deep it lies buried by day: only the head and horns show. */
    public static final float BURIED_DEPTH=.7F;
    /** A buried or resting snake ambushes a lizard this near. */
    public static final double AMBUSH_RANGE=1.5;
    /** A player this near makes it rattle; the rattle lasts this long; after it, this near is struck. */
    public static final double RATTLE_RANGE=3,BITE_RANGE=1.2;
    public static final int RATTLE_TICKS=40;
    /** Poison I for this long, once per this many ticks per player. */
    public static final int POISON_TICKS=60,POISON_REST=200;
    /** A hit this soon after a rattle began is answered with the strike. */
    public static final int RATTLE_MEMORY=400;
    /** The rest between rattles at a player who stays, and the run away after a strike. */
    public static final int RATTLE_REST=100,AWAY_TICKS=120;
    /** Ticks between looks for a player (staggered per snake) and between looks for a bury site. */
    public static final int SENSE_EVERY=5,BURY_EVERY=40;
    /** Gait: the phase gained per block moved (a loop of the body is a bit over a block). */
    public static final float WIND_PER_BLOCK=.9F;
    /** The coil and the sinking ease in over about this many ticks. */
    public static final int EASE_TICKS=20;
    /** Claim kinds on {@link Spots.Claims} (the snake's own, one snake a cell). */
    public static final byte CLAIM_BURY=85,CLAIM_DUNE=86;
    /** The defensive strike's lunge: three ticks (the strike goal's own). */
    public static final int BITE_TICKS=3;

    /** Who was last poisoned and when (game time), so a player is poisoned once per {@link #POISON_REST} whatever snake it was. */
    private static final Map<UUID,Long> POISONED=new ConcurrentHashMap<>();

    private boolean stocked;
    private BlockPos hide;
    private int checkHide;
    private Mind mind;
    private float wind,windO;
    private int rattleLeft,biteLeft,strikes;
    private long rattledAt=Long.MIN_VALUE,nextRattle,awayUntil=Long.MIN_VALUE,nextBury;
    private Player biter;
    private Vec3 awayFrom;
    private boolean dayForTest,hasDayForTest;

    public Sidewinder(EntityType<? extends Sidewinder> type,Level level) {
        super(type,level);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED)
                .add(Attributes.FOLLOW_RANGE,12);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.SIDEWINDER,random);return mind;}

    // ---------------------------------------------------------------- the pure rules (the tests read these)

    /** Whether a player at {@code distance} makes it rattle. Inclusive at the edge. */
    public static boolean rattlesAt(double distance) {return distance<=RATTLE_RANGE;}
    /** Whether a player at {@code distance} when the rattle ends is struck. Inclusive at the edge. */
    public static boolean strikesAt(double distance) {return distance<=BITE_RANGE;}
    /** Whether a strike may poison: this player was not poisoned in the last {@link #POISON_REST} ticks ({@code last} is the game time
     *  of the previous one, or null for never). */
    public static boolean poisonDue(Long last,long now) {return last==null||now<last||now-last>=POISON_REST;}
    /** The gait phase after moving {@code moved} blocks. */
    public static float advanceWind(float wind,double moved) {return Mth.positiveModulo(wind+(float)moved*WIND_PER_BLOCK,1F);}
    /** Whether it lies buried at this clock: by day (not dusk, not night). The same window the stock row uses, reversed. */
    public static boolean buriedHours(long clock) {return !FaunaTwoRows.Gate.twilightOrNight(clock);}
    /** The depth easing toward {@code to} by one tick's step. */
    public static float ease(float from,float to) {
        float step=BURIED_DEPTH/EASE_TICKS;
        return from<to?Math.min(to,from+step):Math.max(to,from-step);
    }
    private static final Identifier GYPSUM_SAND=Identifier.fromNamespaceAndPath("realistic_worldgen","gypsum_sand");
    /** What a day snake buries in: sand, red sand or gypsum sand (the dune surfaces). */
    public static boolean sandy(BlockState state) {
        return state.is(Blocks.SAND)||state.is(Blocks.RED_SAND)||state.is(BlockTags.SAND)
                ||GYPSUM_SAND.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }
    private static boolean solidAt(LevelReader level,BlockPos at) {return !level.getBlockState(at).getCollisionShape(level,at).isEmpty();}
    /** A free cell with dune sand under it: where it may go at all. */
    public static boolean dune(LevelReader level,BlockPos cell) {
        if(!level.hasChunkAt(cell)||!level.getFluidState(cell).isEmpty()||solidAt(level,cell)) return false;
        var below=cell.below();
        var floor=level.getBlockState(below);
        return sandy(floor)&&floor.isFaceSturdy(level,below,Direction.UP)&&!solidAt(level,cell.above());
    }
    /** A missing chunk is not evidence that a player dug out the shelter. */
    enum Cover {SHELTERED,EXPOSED,UNKNOWN}
    static Cover cover(LevelReader level,BlockPos cell,boolean bushes,boolean slopes) {
        if(!level.hasChunkAt(cell)) return Cover.UNKNOWN;
        if(bushes&&level.getBlockState(cell).is(Blocks.DEAD_BUSH)) return Cover.SHELTERED;
        var result=Cover.EXPOSED;
        for(var side:Direction.Plane.HORIZONTAL) {
            var n=cell.relative(side);
            if(!level.hasChunkAt(n)) {result=Cover.UNKNOWN;continue;}
            var state=level.getBlockState(n);
            if(bushes&&state.is(Blocks.DEAD_BUSH)) return Cover.SHELTERED;
            if(slopes&&sandy(state)&&!state.getCollisionShape(level,n).isEmpty()) return Cover.SHELTERED;
        }
        return result;
    }
    /** The foot of a dune flank: a wall of sand rising beside it. */
    public static boolean flank(LevelReader level,BlockPos cell) {
        return cover(level,cell,false,true)==Cover.SHELTERED;
    }
    /** Beside a dead bush: the bush in the cell or in a cell next to it. */
    public static boolean besideDeadBush(LevelReader level,BlockPos cell) {
        return cover(level,cell,true,false)==Cover.SHELTERED;
    }
    /** A cell it may bury in by day: dune sand at the foot of a flank or beside a dead bush (2.29). */
    public static boolean burySite(LevelReader level,BlockPos cell) {
        return dune(level,cell)&&cover(level,cell,true,true)==Cover.SHELTERED;
    }
    /** TEST HOOK: forget who has been poisoned. */
    public static void forgetPoisoned() {POISONED.clear();}
    /** The last poisoning of a player (game time), or null. */
    public static Long lastPoisoned(UUID player) {return POISONED.get(player);}

    // ---------------------------------------------------------------- synced state

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(BURIED,(byte)0);
        data.define(COIL,(byte)0);
        data.define(RATTLE,(byte)0);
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
    /** The hand it sidewinds to: +1 or -1, from the UUID. */
    public int side() {return (getUUID().hashCode()&1)==0?1:-1;}
    public boolean inWater() {return isInWater();}
    /** 0..1: how fast it is moving now. */
    public float swim() {return Math.clamp((float)getDeltaMovement().horizontalDistance()/.1F,0F,1F);}
    /** 0..1: the run away after a strike. */
    public float flee() {return awayUntil>tickCount?1F:0F;}
    public int variant() {return 0;}
    /** 0..1: the gait phase (advanced by the distance moved, on both sides). */
    public float wind() {return wind;}
    public float windO() {return windO;}
    /** 0..{@link #BURIED_DEPTH}: sunk into the sand, only the head and horns showing at the full. */
    public float buried() {return entityData.get(BURIED)/100F;}
    /** 0..1: closed into a ring. */
    public float coil() {return entityData.get(COIL)/100F;}
    /** 0..1: the tail up and rattling. */
    public float rattle() {return entityData.get(RATTLE)/100F;}
    /** 0 at rest, .5 aimed, 1 through a lunge (a lizard or a defensive strike). */
    public float strike() {return entityData.get(STRIKE)/100F;}
    @Override public void strike(float amount) {if(biteLeft<=0) sync(STRIKE,amount);}
    public boolean burrowed() {return hide!=null;}
    public int rattleLeft() {return rattleLeft;}
    public int strikes() {return strikes;}
    public long awayUntil() {return awayUntil;}

    // ---------------------------------------------------------------- the clock

    /** It is the day hours (it lies buried). Read from the level clock; a test may fix it. */
    public boolean daytime() {
        if(hasDayForTest) return dayForTest;
        return buriedHours(level().getDefaultClockTime());
    }
    void fixDay(boolean day) {hasDayForTest=true;dayForTest=day;}

    // ---------------------------------------------------------------- goals

    @Override protected void registerGoals() {
        Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new RattleGoal());
        goalSelector.addGoal(2,new AwayGoal());
        goalSelector.addGoal(3,new AmbushGoal());
        goalSelector.addGoal(4,new BuryGoal());
        goalSelector.addGoal(5,new SidewindGoal());
        goalSelector.addGoal(6,new RandomLookAroundGoal(this));
    }
    /** Mob's constructor builds goals only on a ServerLevel; the tests' plain level is not one, so they ask for the goals here. */
    void buildGoalsForTest() {registerGoals();}
    Goal goalOf(Class<?> type) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())) return wrapped.getGoal();
        return null;
    }
    private Spots.Env env() {return new Spots.LevelEnv(level());}

    /** The ambush: the strike goal (aim, lunge, cooldown) on a lizard within {@link #AMBUSH_RANGE}. It does not rattle at a lizard. */
    public final class AmbushGoal extends StrikeGoal {
        public AmbushGoal() {super(Sidewinder.this,Sidewinder.this,e->Math.sqrt(Sidewinder.this.distanceToSqr(e))<=AMBUSH_RANGE);}
        @Override public boolean canUse() {return rattleLeft<=0&&awayUntil<=tickCount&&super.canUse();}
    }

    /** Stands still with the tail up while it rattles, facing the player it rattles at. */
    public final class RattleGoal extends Goal {
        public RattleGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {return rattleLeft>0;}
        @Override public boolean canContinueToUse() {return rattleLeft>0;}
        @Override public void start() {getNavigation().stop();}
        @Override public void tick() {
            getNavigation().stop();
            if(biter!=null&&biter.isAlive()) getLookControl().setLookAt(biter,60,30);
        }
    }

    /** After a strike: a loose point away from the biter, at {@link #SPEED_AWAY}. */
    public final class AwayGoal extends Goal {
        private Spots.Approach approach;
        public AwayGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {return awayUntil>tickCount&&awayFrom!=null&&!isPassenger()&&rattleLeft<=0;}
        @Override public boolean canContinueToUse() {return awayUntil>tickCount&&approach!=null&&approach.state()==Spots.State.MOVING;}
        @Override public void start() {
            Vec3 away=DefaultRandomPos.getPosAway(Sidewinder.this,10,3,awayFrom);
            if(away==null) {approach=null;return;}
            approach=Spots.approach(Sidewinder.this,away,SPEED_AWAY);
        }
        @Override public void tick() {if(approach!=null) approach.tick();}
        @Override public void stop() {getNavigation().stop();approach=null;}
    }

    private boolean grounded() {
        return isAlive()&&onGround()&&!isInWater()&&!isPassenger()&&getLeashData()==null;
    }
    private void settle(BlockPos site) {
        if(grounded()&&site.equals(blockPosition())&&Spots.Claims.of(level()).claim(site,CLAIM_BURY,getUUID(),1,level().getGameTime())) {
            hide=site;
            checkHide=tickCount+10;
        }
    }
    private void surface() {
        if(hide!=null) Spots.Claims.of(level()).release(hide,CLAIM_BURY,getUUID());
        hide=null;
    }
    /** Rattling can interrupt the movement goal while the snake is still under cover. */
    private void checkCover(long now) {
        if(!daytime()||!grounded()||!hide.equals(blockPosition())) {surface();return;}
        if(tickCount<checkHide) return;
        checkHide=tickCount+10;
        if(!Spots.Claims.of(level()).refresh(hide,CLAIM_BURY,getUUID(),now)||!dune(level(),hide)) {surface();return;}
        var shelter=cover(level(),hide,true,true);
        if(shelter==Cover.SHELTERED) return;
        if(shelter==Cover.EXPOSED&&buried()>0&&level() instanceof ServerLevel server) {
            var sand=server.getBlockState(hide.below());
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,sand),getX(),getY()+.05,getZ(),5,.18,.03,.18,.025);
        }
        surface();
    }

    /** By day: to the foot of a dune flank or the side of a dead bush, a cell of its own picking (one snake a cell), and bury there. */
    public final class BuryGoal extends Goal {
        private BlockPos cell;private Spots.Approach approach;
        public BuryGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(!grounded()||rattleLeft>0||awayUntil>tickCount||!daytime()) return false;
            if(tickCount<nextBury) return false;
            nextBury=tickCount+BURY_EVERY;
            return true;
        }
        @Override public boolean canContinueToUse() {
            return daytime()&&awayUntil<=tickCount&&rattleLeft<=0&&!isPassenger()&&getLeashData()==null
                    &&(burrowed()||approach!=null&&approach.state()==Spots.State.MOVING);
        }
        @Override public void start() {
            approach=null;
            if(burrowed()) return;
            if(burySite(level(),blockPosition())) {settle(blockPosition());return;}
            cell=Spots.choose(env(),Spots.Claims.of(level()),CLAIM_BURY,1,getUUID(),blockPosition(),10,3,random,
                    c->burySite(level(),c),c->-Math.sqrt(c.distSqr(blockPosition()))*.2,1.5,level().getGameTime());
            if(cell==null) return;
            var point=Spots.jitter(env(),cell,random,.3);
            if(point==null) point=Vec3.atBottomCenterOf(cell);
            approach=Spots.approach(Sidewinder.this,point,SPEED_WIND);
        }
        @Override public void tick() {
            if(burrowed()) {getNavigation().stop();return;}
            if(approach==null) return;
            if(!level().hasChunkAt(cell)) {approach=null;return;}
            if(approach.tick()==Spots.State.ARRIVED) {
                approach=null;
                if(burySite(level(),cell)) settle(cell);
            }
        }
        @Override public void stop() {
            getNavigation().stop();approach=null;
            if(cell!=null&&!cell.equals(hide)) Spots.Claims.of(level()).release(cell,CLAIM_BURY,getUUID());
            cell=null;
            if(!daytime()||awayUntil>tickCount) surface();
        }
        public BlockPos cell() {return cell;}
    }

    /** At dusk and night: a loose point on the dune, each time a different one, at {@link #SPEED_WIND}. */
    public final class SidewindGoal extends Goal {
        private int next=40;private BlockPos cell;private Spots.Approach approach;
        public SidewindGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(tickCount<next||isPassenger()||burrowed()||daytime()||rattleLeft>0) return false;
            next=tickCount+60+random.nextInt(100);
            cell=Spots.choose(env(),Spots.Claims.of(level()),CLAIM_DUNE,1,getUUID(),blockPosition(),7,2,random,
                    c->dune(level(),c),c->0.0,1.5,level().getGameTime());
            if(cell==null) return false;
            var point=Spots.jitter(env(),cell,random,.4);
            if(point==null) point=Vec3.atBottomCenterOf(cell);
            approach=Spots.approach(Sidewinder.this,point,SPEED_WIND);
            return true;
        }
        @Override public boolean canContinueToUse() {return approach!=null&&approach.state()==Spots.State.MOVING&&rattleLeft<=0;}
        @Override public void tick() {if(approach!=null) approach.tick();}
        @Override public void stop() {
            getNavigation().stop();approach=null;
            if(cell!=null) {Spots.Claims.of(level()).release(cell,CLAIM_DUNE,getUUID());cell=null;}
        }
        public BlockPos cell() {return cell;}
    }

    // ---------------------------------------------------------------- one tick of its own

    @Override public void aiStep() {
        super.aiStep();
        stepWind();
        if(level().isClientSide()) return;
        tickOwn();
    }
    /** The gait follows the distance moved since last tick, the same on both sides, so nothing about it is synced. */
    public void stepWind() {
        windO=wind;
        double dx=getX()-xo,dz=getZ()-zo;
        wind=advanceWind(wind,Math.sqrt(dx*dx+dz*dz));
    }
    /** The server half of a tick, public so the tests (which have no ServerLevel to run vanilla's {@code aiStep} in) drive it. */
    public void tickOwn() {
        long now=level().getGameTime();
        // The rattle: look for a player every few ticks (staggered per snake); one within 3 makes it rattle for 40 ticks.
        if(rattleLeft>0) {
            rattleLeft--;
            if(rattleLeft==0) afterRattle(now);
        } else if((tickCount+getId())%SENSE_EVERY==0&&now>=nextRattle) {
            var near=nearestPlayer(RATTLE_RANGE);
            if(near!=null&&rattlesAt(Math.sqrt(distanceToSqr(near)))) startRattle(near,now);
        }
        sync(RATTLE,rattleLeft>0?1F:0F);
        // The defensive lunge: three ticks toward the one struck, then the strike rests.
        if(biteLeft>0) {
            biteLeft--;
            if(biter!=null) {
                var v=StrikeGoal.lungeVelocity(position(),biter.position());
                setDeltaMovement(v.x,getDeltaMovement().y,v.z);
            }
            sync(STRIKE,biteLeft>0?1F:0F);
        }
        // Buried by day, up at dusk: the sinking and the coil ease over twenty ticks.
        if(burrowed()) checkCover(now);
        float depth=buried(),to=burrowed()?BURIED_DEPTH:0F;
        if(depth!=to) sync(BURIED,ease(depth,to));
        float c=coil(),coilTo=burrowed()?1F:0F;
        if(c!=coilTo) sync(COIL,c<coilTo?Math.min(coilTo,c+.1F):Math.max(coilTo,c-.1F));
    }
    private Player nearestPlayer(double reach) {
        Player best=null;double bestD=reach*reach;
        for(Player p:level().players()) {
            if(p.isSpectator()||!p.isAlive()) continue;
            double d=distanceToSqr(p);
            if(d<=bestD) {bestD=d;best=p;}
        }
        return best;
    }

    /** Raises the tail and rattles at {@code at} for {@link #RATTLE_TICKS} ticks. No strike has come before this. */
    public void startRattle(Player at,long now) {
        rattleLeft=RATTLE_TICKS;
        rattledAt=now;
        biter=at;
        nextRattle=now+RATTLE_TICKS+RATTLE_REST;
        level().playSound(null,getX(),getY(),getZ(),rattleVoice(),SoundSource.HOSTILE,.5F,.95F+random.nextFloat()*.1F);
    }
    /** The rattle has run its forty ticks: a player still within {@link #BITE_RANGE} is struck; otherwise it rests and may rattle
     *  again after {@link #RATTLE_REST} ticks if the player stays. */
    private void afterRattle(long now) {
        var near=nearestPlayer(BITE_RANGE);
        if(near!=null&&strikesAt(Math.sqrt(distanceToSqr(near)))) defensiveStrike(near,now);
    }
    /** The one defensive strike. Never before a rattle began. It poisons once per {@link #POISON_REST} ticks per player, then the
     *  snake sidewinds away. Returns whether the player was poisoned. */
    public boolean defensiveStrike(Player at,long now) {
        if(rattledAt==Long.MIN_VALUE) return false;
        strikes++;
        biter=at;
        biteLeft=BITE_TICKS;
        sync(STRIKE,1F);
        level().playSound(null,getX(),getY(),getZ(),hissVoice(),SoundSource.HOSTILE,.5F,.95F+random.nextFloat()*.1F);
        awayFrom=at.position();
        awayUntil=tickCount+AWAY_TICKS;
        surface();
        rattleLeft=0;
        boolean hurt=false;
        if(!at.isCreative()&&!at.isSpectator()&&poisonDue(POISONED.get(at.getUUID()),now)) {
            at.addEffect(new MobEffectInstance(MobEffects.POISON,POISON_TICKS,0));
            POISONED.put(at.getUUID(),now);
            if(POISONED.size()>256) POISONED.values().removeIf(t->now-t>POISON_REST*4L);
            hurt=true;
        }
        return hurt;
    }

    // ---------------------------------------------------------------- hit: answered with the strike once it has rattled

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&source.getEntity() instanceof Player player&&isAlive()) answered(player,level.getGameTime());
        return hurt;
    }
    /** A player hit it: if it has rattled in the last {@link #RATTLE_MEMORY} ticks it strikes at once; if it has not, it rattles first
     *  (the strike comes after the rattle, or never). */
    public void answered(Player player,long now) {
        if(rattledAt!=Long.MIN_VALUE&&now-rattledAt<=RATTLE_MEMORY) defensiveStrike(player,now);
        else if(rattleLeft<=0) startRattle(player,now);
    }

    // ---------------------------------------------------------------- where it lives

    /** The stock puts it down on dune sand; an egg or a command may put it anywhere. */
    public static boolean checkSpawnRules(EntityType<Sidewinder> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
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
    /** A stocked snake that nobody is near goes at once, beyond 64 blocks. */
    public static boolean goesWhenFar(boolean stocked,boolean persistent,boolean playerWithin64) {return stocked&&!persistent&&!playerWithin64;}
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

    // ---------------------------------------------------------------- the voices (2.0.6): the rattle and the hiss are SF2-41b-i's

    /** HOOK ({@code sidewinder.rattle}): dry keeled scales rubbed together, for the forty ticks of the warning. */
    protected SoundEvent rattleVoice() {return org.realisticworldgen.fabric.AtmosphereContent.voice("sidewinder","rattle");}
    /** HOOK ({@code sidewinder.hiss}): the strike's hiss, also its hurt. */
    protected SoundEvent hissVoice() {return org.realisticworldgen.fabric.AtmosphereContent.voice("sidewinder","hiss");}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return hissVoice();}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.SIDEWINDER_DEATH;}
    @Override protected float getSoundVolume() {return .4F;}

    // ---------------------------------------------------------------- saved

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        mind().save(output);
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        restoredLocalCoat = true;
        super.readAdditionalSaveData(input);
        mind().load(input);
    }
}
