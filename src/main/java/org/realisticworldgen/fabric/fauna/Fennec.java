package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import org.realisticworldgen.fabric.Heights;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.EnumSet;
import java.util.UUID;
import java.util.function.IntBinaryOperator;
import java.util.function.Predicate;

/** SMALL FAUNA 2.28 (SF2-34). The FENNEC, Vulpes zerda: the smallest fox, cream, of the Sahara's sand seas, with ears that shed heat
 *  and hear prey under the sand. It IS a vanilla {@link Fox} (prefer vanilla, D3): sleeping, stalking, pouncing, fleeing, rabbit and
 *  chicken hunting and breeding are vanilla's, kept whole, and so is {@code PlanetFoxMixin}'s {@code ScavengeGoal} (the fennec comes
 *  in to a kill too) and the {@code instanceof Fox} fear of squirrels. What is its own:
 *  <ul>
 *  <li>TYPE: attributes (speed {@value #MOVEMENT_SPEED}, health {@value #MAX_HEALTH}), a renderer, a stock row and a spawn egg;
 *      {@link #getBreedOffspring} returns a fennec (a fennec and a fox cannot mate at all: {@code Animal.canMate} wants the same
 *      class); the vanilla variant field is forced RED ({@link #getVariant}) and the renderer ignores it.</li>
 *  <li>DEN: a {@link BurrowMouth} decal on a dune flank within {@value #DEN_REACH} of where it was put down ({@link #denSite}: a
 *      sand top, open sky, a rise of 1 to 3 within 3 blocks on a side, which is "any sand slope 1 in 3" and is INFERENCE for the lee
 *      side of the wind). The den is kept in the save. By DAY it walks to a loose point at the mouth ({@link DenGoal}: the
 *      {@link Spots} jitter, so two fennecs never stand on one point) and sleeps there half sunk ({@link #atDen()}: the render offset
 *      is {@value #SINK}). Vanilla's own sleep wants a roof overhead ({@code hasShelter}), which an open dune never has, so the den
 *      sleep is the fennec's own flag, read through {@link #isSleeping}; everything vanilla keys on that (it cannot move, the pose,
 *      the sleep skin) then follows.</li>
 *  <li>DIG ({@link DigGoal}): at night every {@value #DIG_MIN} to {@value #DIG_MAX} ticks it walks to a loose sand spot, puts its head
 *      down ({@link #dig()}) and throws sand (vanilla block-break particles). Cosmetic: no block is changed, nothing is found. (The
 *      shared {@code DigForageGoal} turns DIRT into churned earth and takes a {@code Busy}, so it cannot be the sand dig.)</li>
 *  <li>EARS: {@link #ears()} follows a nearby player. At a dune den the sleeper lifts an ear toward the loudest approach
 *      before waking. Crouching quietens the approach, including when there is more than one visitor.</li>
 *  <li>FOOD: a lizard is an extra target of the vanilla target goals ({@link LizardTargetGoal}, the food web's row), then it is sated
 *      for {@value #SATED_MIN} to {@value #SATED_MAX} ticks. Vanilla's rabbit and chicken hunting is unchanged. A kept lizard (name
 *      tag, persistence) is never a target ({@code FoodWeb.allowsFor}).</li>
 * </ul>
 *  Eaten by: nothing. Drops: none (no loot table). Voices: vanilla fox's, and {@link #chitterSound} (SF2-41b-i) beside them.
 *
 *  THE RENDER CONTRACT (2.28): vanilla {@code FoxRenderState} plus {@link #ears()}, {@link #dig()} and {@link #atDen()}. */
public final class Fennec extends Fox implements SmallFauna {
    private static final EntityDataAccessor<Boolean> AT_DEN=SynchedEntityData.defineId(Fennec.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> DIG=SynchedEntityData.defineId(Fennec.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> EARS=SynchedEntityData.defineId(Fennec.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> DEN_ALERT=SynchedEntityData.defineId(Fennec.class,EntityDataSerializers.BOOLEAN);

    // ---------------------------------------------------------------- the numbers of section 2.28
    public static final double MAX_HEALTH=8,MOVEMENT_SPEED=.32;
    /** The den is looked for within this many blocks of where the fennec stands. */
    public static final int DEN_REACH=24;
    /** The share of columns a fennec considers for a den: one in this many (see {@link #sampled}). */
    public static final int DEN_THIN=16;
    /** No other den mouth within this many blocks of a new den. */
    public static final int DEN_APART=3;
    /** A dune flank: the surface rises by at least {@link #MIN_RISE} and at most {@link #MAX_RISE} within {@link #RISE_RUN} blocks. */
    public static final int RISE_RUN=3,MIN_RISE=1,MAX_RISE=3;
    /** How far the sleeper is sunk into the sand (a render offset, blocks). */
    public static final double SINK=.3;
    /** Within this of the den (horizontally) it is at the den. */
    public static final double ARRIVE=1.6;
    /** The dig: every {@code DIG_MIN..DIG_MAX} ticks at night, {@code DIG_TICKS} long, within {@code DIG_RANGE} blocks. */
    public static final int DIG_MIN=400,DIG_MAX=1200,DIG_TICKS=40,DIG_RANGE=10;
    /** The ears follow a player within this many blocks. */
    public static final double EARS_RANGE=12;
    /** A player this near wakes a sleeper at the den (sneaking: nearer). */
    public static final double WAKE=5,WAKE_SNEAK=2.5;
    /** A sleeper starts listening at nine blocks, or half that for a crouching visitor. */
    static final double NOTICE=9;
    /** After a lizard it is not hungry for this many ticks. */
    public static final int SATED_MIN=2400,SATED_MAX=4800;
    /** Claim kinds on {@link Spots.Claims}: a den cell holds one fennec; a dig spot holds one. */
    public static final byte CLAIM_DEN=51,CLAIM_DIG=52;
    /** How often the ears, the wake rule and the decal are looked at. */
    public static final int EARS_EVERY=10,MOUTH_EVERY=100;
    /** The wait before the next den search when none was found. */
    public static final int NO_DEN_WAIT=600;

    private boolean stocked,ready;
    private BlockPos den;
    private BurrowMouth mouth;
    private int nextDenTry,nextDig,digLeft,nextDenSearch;
    private long fedUntil=Long.MIN_VALUE,denWakeUntil=Long.MIN_VALUE;
    private float leftO,left,rightO,right;

    public Fennec(EntityType<? extends Fennec> type,Level level) {
        super(type,level);
        nextDig=rollDig(random);
        ready=true;
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Fox.createAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED);
    }

    // ---------------------------------------------------------------- the pure rules (the tests read these)

    /** Whether a rise of {@code rise} blocks over {@link #RISE_RUN} is a dune flank. */
    public static boolean flankRise(int rise) {return rise>=MIN_RISE&&rise<=MAX_RISE;}
    /** Whether a column whose surface is {@code here} has a flank: one of the four surfaces {@link #RISE_RUN} blocks away
     *  (north, east, south, west; {@link Integer#MIN_VALUE} for one not loaded) rises 1 to 3. */
    public static boolean isFlank(int here,int north,int east,int south,int west) {
        for(int ahead:new int[]{north,east,south,west}) if(ahead!=Integer.MIN_VALUE&&flankRise(ahead-here)) return true;
        return false;
    }
    /** {@link #isFlank(int,int,int,int,int)} over a surface-height function (x, z to y, or {@link Integer#MIN_VALUE}). */
    public static boolean flankAt(IntBinaryOperator surface,int x,int z) {
        int here=surface.applyAsInt(x,z);
        if(here==Integer.MIN_VALUE) return false;
        return isFlank(here,surface.applyAsInt(x,z-RISE_RUN),surface.applyAsInt(x+RISE_RUN,z),surface.applyAsInt(x,z+RISE_RUN),surface.applyAsInt(x-RISE_RUN,z));
    }
    /** Sand, red sand or gypsum sand: what a dune is made of. */
    public static boolean sandTop(BlockState state) {
        return state.is(Blocks.SAND)||state.is(Blocks.RED_SAND)||state.is(org.realisticworldgen.fabric.WorldgenContent.GYPSUM_SAND);
    }
    /** A den cell, pure over what it reads: sand under it, open air in it and above, and a flank. */
    public static boolean denSite(boolean sandBelow,boolean openHere,boolean openAbove,boolean flank) {return sandBelow&&openHere&&openAbove&&flank;}
    /** The wait to the next dig, in [{@link #DIG_MIN}, {@link #DIG_MAX}] ticks. */
    public static int rollDig(RandomSource random) {return DIG_MIN+random.nextInt(DIG_MAX-DIG_MIN+1);}
    /** How long a lizard keeps it from the next, in [{@link #SATED_MIN}, {@link #SATED_MAX}] ticks. */
    public static int rollSated(RandomSource random) {return SATED_MIN+random.nextInt(SATED_MAX-SATED_MIN+1);}
    /** The head-down amount through a dig of {@code left} ticks to go: eases down in 8, holds, eases up in 8 (0 at rest). */
    public static float digAt(int left) {
        if(left<=0||left>DIG_TICKS) return 0F;
        int done=DIG_TICKS-left;
        return Math.clamp(Math.min(done+1,left)/8F,0F,1F);
    }
    /** Where the ears point: -1 (hard left) to 1 (hard right) from the body yaw to a sound at {@code dx,dz}; 90 degrees is the full swivel. */
    public static float earsFor(float bodyYaw,double dx,double dz) {
        float toSound=(float)(Mth.atan2(dz,dx)*Mth.RAD_TO_DEG)-90F;
        return Math.clamp(Mth.wrapDegrees(toSound-bodyYaw)/90F,-1F,1F);
    }
    /** Whether a sleeper at the den wakes: dusk has come, it has a target or was hurt, it is in water, or a player is near. */
    public static boolean wakesAtDen(boolean day,boolean hasTarget,boolean inWater,boolean hurt,double playerDistance,boolean sneaking) {
        return !day||hasTarget||inWater||hurt||playerDistance<=(sneaking?WAKE_SNEAK:WAKE);
    }
    /** Whether it goes to its den now: the day, nothing to hunt, nobody near (a sneaking player is let nearer). */
    public static boolean goesToDen(boolean day,boolean hasTarget,boolean baby,double playerDistance,boolean sneaking) {
        return day&&!hasTarget&&!baby&&playerDistance>(sneaking?WAKE_SNEAK:WAKE);
    }
    /** Whether it hunts a lizard now: it is not sated, not asleep at the den and not a kit. */
    public static boolean hungryForLizard(long now,long fedUntil,boolean atDen,boolean baby) {return now>=fedUntil&&!atDen&&!baby;}
    /** A fennec stocked and far from every player goes at once, beyond 64 blocks (the garter snake's rule). */
    public static boolean goesWhenFar(boolean stocked,boolean persistent,boolean playerWithin64) {return stocked&&!persistent&&!playerWithin64;}

    /** The place the stock may rest a den: scans the {@link #DEN_REACH} ring for sites and claims one for {@code who} (capacity 1),
     *  so a crowd of fennecs put down together keep different dens. */
    public static BlockPos chooseDen(Spots.Env env,Spots.Claims claims,UUID who,BlockPos from,RandomSource random,Predicate<BlockPos> site,long now) {
        return Spots.choose(env,claims,CLAIM_DEN,1,who,from,DEN_REACH,2,random,c->sampled(who,c.getX(),c.getZ())&&site.test(c),c->0.0,1.5,now);
    }
    /** Every {@value #DEN_THIN}th column, a different set for each fennec (a hash of its id and the column): the ring scan stops at its
     *  first eight hits, so without this a crowd would put its eight dens in the one ring round the start and the dens would crowd
     *  one flank; with it they are a few blocks apart. It also spares the expensive tests the other columns. */
    public static boolean sampled(UUID who,int x,int z) {
        int h=who.hashCode()*0x9E3779B1^x*73856093^z*19349663;
        h^=h>>>15;h*=0x2C1B3C6D;h^=h>>>12;
        return Math.floorMod(h,DEN_THIN)==0;
    }

    // ---------------------------------------------------------------- synced state

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(AT_DEN,false);
        data.define(DIG,(byte)0);
        data.define(EARS,(byte)0);
        data.define(DEN_ALERT,false);
    }
    private void sync(EntityDataAccessor<Byte> key,float value,float scale,int low) {
        byte b=(byte)Math.clamp(Math.round(value*scale),low,100);
        if(entityData.get(key)!=b) entityData.set(key,b);
    }

    // ---------------------------------------------------------------- the render contract

    /** 0..1 from the UUID, for asymmetry. */
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    public int variant() {return 0;}
    /** -1..1 from left to right. A den sleeper weights the distance by how quietly the player approaches. */
    public float ears() {return entityData.get(EARS)/100F;}
    public boolean listeningAtDen() {return atDen()&&entityData.get(DEN_ALERT);}
    public float denLeft(float partial) {return Mth.lerp(partial,leftO,left);}
    public float denRight(float partial) {return Mth.lerp(partial,rightO,right);}
    void easeDenEars() {
        leftO=left;
        rightO=right;
        boolean alert=listeningAtDen();
        float side=alert?ears():0;
        left=Mth.approach(left,alert?.66F-.34F*side:0F,.12F-.05F*side);
        right=Mth.approach(right,alert?.66F+.34F*side:0F,.12F+.05F*side);
    }
    /** 0..1: the head down in the sand through a dig. */
    public float dig() {return entityData.get(DIG)/100F;}
    /** Asleep at its den mouth, half sunk. */
    public boolean atDen() {return entityData.get(AT_DEN);}

    /** The vanilla variant field is forced RED and the renderer ignores it. */
    @Override public Fox.Variant getVariant() {return Fox.Variant.RED;}
    /** Vanilla's sleep wants a roof ({@code hasShelter}); the den sleep is the fennec's own flag, and everything that reads
     *  {@code isSleeping()} (cannot move, the pose, the skin) follows it. {@code ready} guards the super constructors, which ask
     *  before the synced data exists. */
    @Override public boolean isSleeping() {return super.isSleeping()||ready&&entityData.get(AT_DEN);}

    // ---------------------------------------------------------------- breeding: a fennec, never a fox

    @Override public Fennec getBreedOffspring(ServerLevel level,AgeableMob partner) {
        return FennecContent.FENNEC.create(level,EntitySpawnReason.BREEDING);
    }

    // ---------------------------------------------------------------- goals

    @Override protected void registerGoals() {
        super.registerGoals();
        // After vanilla's: the fox's sleep (7) and melee (7) keep their places; the den and the dig come under them.
        goalSelector.addGoal(8,new DenGoal());
        goalSelector.addGoal(9,new DigGoal());
        targetSelector.addGoal(5,new LizardTargetGoal());
    }
    java.util.List<String> goalNames() {
        var out=new java.util.ArrayList<String>();
        for(var wrapped:goalSelector.getAvailableGoals()) {
            var type=wrapped.getGoal().getClass();
            out.add((type.isAnonymousClass()?type.getSuperclass():type).getSimpleName());
        }
        return out;
    }
    java.util.List<String> targetGoalNames() {
        var out=new java.util.ArrayList<String>();
        for(var wrapped:targetSelector.getAvailableGoals()) out.add(wrapped.getGoal().getClass().getSimpleName());
        return out;
    }
    <T extends Goal> T goalOf(Class<T> type) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())) return type.cast(wrapped.getGoal());
        for(var wrapped:targetSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())) return type.cast(wrapped.getGoal());
        return null;
    }

    /** TEST SEAM: forces day (false) or night (true); null reads the level's clock, the stock row's own {@code Rules.NIGHT}. */
    Boolean nightOverride;
    /** Night by the stock's rule (the clock the row that puts it down reads), so a fennec is out when the row says night. */
    boolean night() {return nightOverride!=null?nightOverride:SmallFaunaStock.Rules.night(level().getDefaultClockTime());}

    /** TEST SEAM: the world as the spot finder sees it (a shell level has no chunk source to ask {@code hasChunkAt}); null reads the level. */
    Spots.Env envOverride;
    private Spots.Env env() {return envOverride!=null?envOverride:new Spots.LevelEnv(level());}
    /** One pass in place of separate nearest-player queries. A quiet visitor cannot mask a louder one. */
    private Player denVisitor(Iterable<? extends Player> visitors) {
        Player heard=null;
        double best=NOTICE*NOTICE;
        for(var visitor:visitors) {
            if(!visitor.isAlive()||visitor.isSpectator()) continue;
            double scale=visitor.isShiftKeyDown()?WAKE/WAKE_SNEAK:1;
            double score=distanceToSqr(visitor)*scale*scale;
            if(score<best) {best=score;heard=visitor;}
        }
        return heard;
    }
    private double distance(Player visitor) {
        return visitor==null?Double.MAX_VALUE:Math.sqrt(distanceToSqr(visitor));
    }
    private boolean canSettle() {
        var visitor=denVisitor(level().players());
        return goesToDen(!night(),getTarget()!=null,isBaby(),distance(visitor),visitor!=null&&visitor.isShiftKeyDown());
    }
    private boolean restingOnSand() {
        return den!=null&&denDistance()<=ARRIVE&&Math.abs(getY()-den.getY())<1
                &&isAlive()&&!isBaby()&&!isNoAi()&&onGround()&&!isOnFire()&&!isPassenger()&&!isVehicle()
                &&level().hasChunkAt(den)&&level().getBlockState(den.below()).getBlock() instanceof SandBlock
                &&level().getFluidState(den).isEmpty()&&level().getBlockState(den).getCollisionShape(level(),den).isEmpty();
    }

    // ---------------------------------------------------------------- the den

    public BlockPos den() {return den;}
    /** Sets the den (a test, or the search). */
    public void setDen(BlockPos den) {this.den=den;mouth=null;}
    public BurrowMouth mouth() {return mouth;}

    /** A cell this fennec may dig its den at: sand under it, air in it and above, open sky, a flank, and no other den mouth within {@value #DEN_APART}. */
    public static boolean denSite(LevelReader level,BlockPos cell) {
        if(!level.hasChunkAt(cell)) return false;
        boolean sand=sandTop(level.getBlockState(cell.below()));
        if(!sand) return false;
        boolean open=level.getBlockState(cell).getCollisionShape(level,cell).isEmpty()&&level.getFluidState(cell).isEmpty();
        boolean above=level.getBlockState(cell.above()).getCollisionShape(level,cell.above()).isEmpty();
        if(!denSite(sand,open,above,open&&level.canSeeSky(cell)&&flankAt((x,z)->surface(level,cell,x,z),cell.getX(),cell.getZ()))) return false;
        return !(level instanceof Level real)||real.getEntitiesOfClass(BurrowMouth.class,new AABB(cell).inflate(DEN_APART)).isEmpty();
    }
    /** The surface height at a column (the cell above the top block), or {@link Integer#MIN_VALUE} when its chunk is not loaded. */
    private static int surface(LevelReader level,BlockPos near,int x,int z) {
        if(!level.hasChunkAt(new BlockPos(x,near.getY(),z))) return Integer.MIN_VALUE;
        return Heights.free(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
    }

    /** Finds and keeps a den: one scan, at most every {@value #NO_DEN_WAIT} ticks when none is found. */
    BlockPos findDen() {
        var level=level();
        var found=chooseDen(env(),Spots.Claims.of(level),getUUID(),blockPosition(),random,c->denSite(level,c),level.getGameTime());
        if(found!=null) Spots.Claims.of(level).release(found,CLAIM_DEN,getUUID());
        return found;
    }
    /** Puts the decal on the den if there is none (the decal is not saved; a reloaded den gets a new one). Cheap: once per
     *  {@value #MOUTH_EVERY} ticks. */
    void ensureMouth() {
        if(den==null||!(level() instanceof ServerLevel server)) return;
        if(mouth!=null&&!mouth.isRemoved()) return;
        mouth=null;
        for(var m:server.getEntitiesOfClass(BurrowMouth.class,new AABB(den).inflate(1.5))) {
            if(getUUID().equals(m.owner())) {mouth=m;return;}
        }
        var made=FlatSpriteContent.BURROW_MOUTH.create(server,EntitySpawnReason.TRIGGERED);
        if(made==null) return;
        made.bind(getUUID(),den.below(),Direction.UP);
        server.addFreshEntity(made);
        mouth=made;
    }
    /** Horizontal distance to the den centre. */
    public double denDistance() {
        if(den==null) return Double.MAX_VALUE;
        double dx=getX()-(den.getX()+.5),dz=getZ()-(den.getZ()+.5);
        return Math.sqrt(dx*dx+dz*dz);
    }
    /** Lies down at the den mouth. */
    public void sleepAtDen() {
        setSitting(false);setIsCrouching(false);setIsInterested(false);setJumping(false);
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        entityData.set(AT_DEN,true);
    }
    /** Gets up from the den. */
    public void wakeFromDen() {
        if(!entityData.get(AT_DEN)) return;
        entityData.set(DEN_ALERT,false);
        entityData.set(AT_DEN,false);
        denWakeUntil=level().getGameTime()+200;
    }

    /** HOOK ({@code fennec.chitter}): the quick rising yips it says to itself, at the start of a dig and after a lizard. It keeps the
     *  vanilla fox's voices (hurt, death, sleep, aggro) beside it. */
    public static net.minecraft.sounds.SoundEvent chitterSound() {return org.realisticworldgen.fabric.AtmosphereContent.voice("fennec","chitter");}
    private void chitter() {
        if(!level().isClientSide()) level().playSound(null,getX(),getY(),getZ(),chitterSound(),net.minecraft.sounds.SoundSource.NEUTRAL,.5F,.95F+random.nextFloat()*.1F);
    }

    /** By day: to the den mouth (a loose point on it, never its centre), and to sleep there. */
    public final class DenGoal extends Goal {
        private Spots.Approach approach;
        public DenGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(level().isClientSide()||isSleeping()||isPassenger()) return false;
            if(tickCount<nextDenTry||level().getGameTime()<denWakeUntil) return false;
            nextDenTry=tickCount+20+random.nextInt(20);
            if(!canSettle()) return false;
            if(den==null) {
                if(tickCount<nextDenSearch) return false;
                den=findDen();
                if(den==null) {nextDenSearch=tickCount+NO_DEN_WAIT;return false;}
            }
            ensureMouth();
            if(denDistance()<=ARRIVE) {sleepAtDen();return false;}
            var point=Spots.jitter(env(),den.below(),random,.45);
            approach=Spots.approach(Fennec.this,new Vec3(point.x,getY(),point.z),1.0);
            return true;
        }
        @Override public boolean canContinueToUse() {
            return approach!=null&&approach.state()==Spots.State.MOVING&&!night()&&getTarget()==null;
        }
        @Override public void tick() {
            if(approach!=null&&approach.tick()==Spots.State.ARRIVED&&canSettle()) sleepAtDen();
        }
        @Override public void stop() {getNavigation().stop();approach=null;}
        public Spots.Approach approach() {return approach;}
    }

    /** At night, every 400 to 1200 ticks: to a loose sand spot, head down, sand flying. Nothing is changed or found. */
    public final class DigGoal extends Goal {
        private BlockPos cell;private Spots.Approach approach;
        public DigGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            if(level().isClientSide()||isSleeping()||isBaby()||isPassenger()||getTarget()!=null||isSitting()) return false;
            if(!night()||tickCount<nextDig) return false;
            nextDig=tickCount+rollDig(random);
            var level=level();
            cell=Spots.choose(env(),Spots.Claims.of(level),CLAIM_DIG,1,getUUID(),blockPosition(),DIG_RANGE,2,random,
                    c->sandTop(level.getBlockState(c.below()))&&level.getBlockState(c).getCollisionShape(level,c).isEmpty(),
                    c->0.0,1.5,level.getGameTime());
            if(cell==null) return false;
            var point=Spots.jitter(env(),cell,random,.4);
            approach=Spots.approach(Fennec.this,point,1.0);
            digLeft=0;
            return true;
        }
        @Override public boolean canContinueToUse() {
            return cell!=null&&getTarget()==null&&!!night()&&(digLeft>0||approach!=null&&approach.state()==Spots.State.MOVING);
        }
        @Override public void tick() {
            if(digLeft==0) {
                if(approach!=null&&approach.tick()==Spots.State.ARRIVED) {digLeft=DIG_TICKS;approach=null;getNavigation().stop();chitter();}
                else if(approach!=null&&approach.state()==Spots.State.GAVE_UP) cell=null;
                return;
            }
            digLeft--;
            getLookControl().setLookAt(cell.getX()+.5,cell.getY(),cell.getZ()+.5);
            sync(DIG,digAt(digLeft),100F,0);
            // The sand flies the whole time, not at the end: a hole that appeared would be a block change.
            if(digLeft%7==0&&level() instanceof ServerLevel server) server.levelEvent(2001,cell.below(),Block.getId(server.getBlockState(cell.below())));
        }
        @Override public void stop() {
            getNavigation().stop();approach=null;digLeft=0;sync(DIG,0F,100F,0);
            if(cell!=null) {Spots.Claims.of(level()).release(cell,CLAIM_DIG,getUUID());cell=null;}
        }
        public BlockPos cell() {return cell;}
        public int digLeft() {return digLeft;}
    }

    /** A lizard is one more thing the vanilla target goals go for: the food web's row, unless sated. */
    public final class LizardTargetGoal extends NearestAttackableTargetGoal<Lizard> {
        public LizardTargetGoal() {super(Fennec.this,Lizard.class,10,true,false,(e,l)->FoodWeb.allowsFor(FoodWeb.FENNEC,e));}
        @Override public boolean canUse() {
            return hungryForLizard(level().getGameTime(),fedUntil,atDen(),isBaby())&&super.canUse();
        }
        @Override public boolean canContinueToUse() {return hungryForLizard(level().getGameTime(),fedUntil,atDen(),isBaby())&&super.canContinueToUse();}
    }

    /** The bite that kills a lizard feeds it: the food web counts the meal and the fennec is sated for a while. */
    @Override public boolean doHurtTarget(ServerLevel level,Entity target) {
        boolean hit=super.doHurtTarget(level,target);
        if(hit&&target instanceof Lizard lizard&&lizard.isDeadOrDying()) ate(lizard);
        return hit;
    }
    /** A lizard has been eaten. */
    public void ate(Entity prey) {
        FoodWeb.ate(this,prey);
        fedUntil=level().getGameTime()+rollSated(random);
        setTarget(null);
        chitter();
    }
    public boolean sated() {return level().getGameTime()<fedUntil;}

    // ---------------------------------------------------------------- one tick of its own

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) easeDenEars();
        else tickOwn();
    }
    private void pointEars(Player visitor) {
        sync(EARS,visitor==null?0F:earsFor(yBodyRot,visitor.getX()-getX(),visitor.getZ()-getZ()),100F,-100);
    }
    void listenAtDen(Iterable<? extends Player> visitors) {
        var visitor=denVisitor(visitors);
        pointEars(visitor);
        if(wakesAtDen(!night(),getTarget()!=null,isInWater(),hurtTime>0,distance(visitor),visitor!=null&&visitor.isShiftKeyDown()))
            wakeFromDen();
        else entityData.set(DEN_ALERT,visitor!=null&&restingOnSand());
    }
    /** The server half of a tick, public so the tests (which have no ServerLevel to run vanilla's {@code aiStep} in) drive it. */
    public void tickOwn() {
        int phase=tickCount+getId();
        if(phase%EARS_EVERY==0) {
            if(atDen()) listenAtDen(level().players());
            else pointEars(level().getNearestPlayer(this,EARS_RANGE));
        }
        if(phase%MOUTH_EVERY==0) ensureMouth();
    }
    @Override public void setTarget(LivingEntity target) {
        super.setTarget(target);
        if(target!=null&&entityData!=null&&ready) wakeFromDen();
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt) wakeFromDen();
        return hurt;
    }

    // ---------------------------------------------------------------- where it lives

    /** The stock puts it down on dune sand; an egg or a command may put it anywhere. */
    public static boolean checkSpawnRules(EntityType<Fennec> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return true;
    }

    // ---------------------------------------------------------------- stocked, saved, despawned

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    /** A vanilla {@code Animal} never despawns; a stocked fennec does, like a fish. */
    @Override public boolean removeWhenFarAway(double distanceSquared) {return stocked&&!SmallFaunaStock.persistent(this);}
    @Override public void checkDespawn() {
        if(level() instanceof ServerLevel server&&goesWhenFar(stocked,SmallFaunaStock.persistent(this),server.getNearestPlayer(this,64)!=null)) {
            discard();
            return;
        }
        super.checkDespawn();
    }

    // ---------------------------------------------------------------- saved

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if(den!=null) {output.putInt("DenX",den.getX());output.putInt("DenY",den.getY());output.putInt("DenZ",den.getZ());}
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        if(input.getIntOr("DenY",Integer.MIN_VALUE)!=Integer.MIN_VALUE)
            den=new BlockPos(input.getIntOr("DenX",0),input.getIntOr("DenY",0),input.getIntOr("DenZ",0));
    }

    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {
        return WildlifeSounds.FENNEC_HURT;
    }
    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() {return WildlifeSounds.FENNEC_DEATH;}
}
