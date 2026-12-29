package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;
import org.realisticworldgen.fabric.season.Seasons;
import org.realisticworldgen.planet.season.SeasonCalendar.Part;
import org.realisticworldgen.planet.season.SeasonCalendar.Season;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/** SMALL FAUNA 2.8 (SF-8). The BLUEGILL: a deep-bodied sunfish of warm ponds with a dark "ear" flap. In late spring and
 *  summer the males sweep round nests in sand or gravel with their tails, side by side in colonies, and chase off intruders.
 *
 *  <h2>What it does</h2>
 *  <ul>
 *  <li><b>Males and females</b> ({@link #male}, 60 % of bluegills, decided by the original UUID and retained in buckets).
 *      Females wander as any fish; both sexes {@link SnapPreyGoal snap} at shrimp and the
 *      smallest minnows.</li>
 *  <li><b>Nests</b> ({@link #nestingSeason}: late spring or summer, by the local year phase; males only): a male takes a nest
 *      spot in water {@link #NEST_DEPTH_MIN} to {@link #NEST_DEPTH_MAX} deep over sand or gravel. Spots lie on a lattice
 *      {@link #NEST_SPACING} blocks apart, one male to a spot, so neighbours form a colony ({@link #nestsApart}). The spot is a
 *      saved position and particles only: <b>no block is ever changed</b>. Out of season, or when the bed is no longer a
 *      sand or gravel bed in water of that depth, the nest is dropped.</li>
 *  <li><b>Fans</b> its nest ({@link #fanBursts}): at the nest, a tail sweep every {@link #FAN_EVERY} ticks with
 *      {@link #FAN_PARTICLES} block particles of the bed at the bed ({@link #fan} is the sweep phase for the look).</li>
 *  <li><b>Guards</b> it: any other fish or shrimp swarm within {@link #GUARD_RANGE} of the nest is darted at and chased off
 *      {@link #CHASE_DISTANCE} blocks, never harmed; a player within {@link #PLAYER_RANGE} gets one brief dart at the hand
 *      and then the male retreats to the nest ({@link #guard} is 0 to 1 for the look). It never damages, kills, or
 *      removes anything.</li>
 *  </ul>
 *
 *  <h2>Bounded by construction</h2>
 *  The only entity queries are at most one box per {@link #LOOK} ticks, only while a male holds a nest in season: the guard's
 *  (a box {@link #GUARD_RANGE} round the nest) and the nest search's (one box round the fish for the nests a candidate could clash with). Every other read is a handful of block reads. A stocked bluegill is never
 *  saved and despawns like any fish ({@link SmallFauna}); a bucketed one stays.
 *
 *  <h2>The render contract (2.3 + 2.8)</h2>
 *  {@link #individual}, {@link #inWater()} (vanilla), {@link #swim}, {@link #flee}, {@link #variant} (0), {@link #male}
 *  (the male is the one with the bright breast), {@link #fan} (0..1 sweep phase) and {@link #guard} (0..1, eased). The
 *  temporary renderer draws vanilla's cod model; the look reads these. */
public final class Bluegill extends AbstractFish implements SmallFauna, ShinyCharm.FreshFieldHost {
    private boolean freshCoat = true;
    // The default natural route and optional pond stock both finalize as wild fish.
    // A missing reason, spawn egg or command still gets the original fin draw.
    private EntitySpawnReason finOrigin;

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                                   EntitySpawnReason reason, SpawnGroupData group) {
        var data = super.finalizeSpawn(level, difficulty, reason, group);
        if (freshCoat && finOrigin == null) finOrigin = reason;
        return data;
    }

    EntitySpawnReason finOrigin() {
        return fromBucket() ? EntitySpawnReason.BUCKET : finOrigin;
    }

    @Override public boolean claimFreshCoat() {
        boolean fresh = freshCoat && !fromBucket();
        freshCoat = false;
        return fresh;
    }

    /** Share of bluegills that are males, in percent. */
    public static final int MALE_PERCENT=60;
    /** Nest rules: spots this many blocks apart on a lattice; water this deep (blocks above the bed); how far from itself a male looks for a spot. */
    public static final int NEST_SPACING=2,NEST_DEPTH_MIN=1,NEST_DEPTH_MAX=3,NEST_REACH=4;
    /** Candidate spots examined in one look, and the cells a bed search walks down. */
    public static final int NEST_TRIES=9,BED_SCAN=6;
    /** The one cadence of every entity query and season read, in ticks. */
    public static final int LOOK=20;
    /** A tail sweep every this many ticks; one lasts this many; it throws this many block particles. */
    public static final int FAN_EVERY=40,SWEEP_TICKS=12,FAN_PARTICLES=3;
    /** At the nest: within this distance of its centre. */
    public static final double AT_NEST=1.5D;
    /** Guarding: an intruder fish or swarm within this of the nest, a player within this of the nest. */
    public static final double GUARD_RANGE=2.0D,PLAYER_RANGE=3.0D;
    /** An intruder is pushed this far over this many ticks; a dart lasts this many; a player is darted at once per this many. */
    public static final double CHASE_DISTANCE=2.0D;
    public static final int CHASE_TICKS=8,LUNGE_TICKS=6,PLAYER_COOLDOWN=100;
    /** The reach of its snap at a shrimp or a small minnow (blocks) and the cooldown between meals (ticks). */
    public static final double SNAP_REACH=1.5D;
    public static final int SNAP_COOLDOWN_MIN=1200,SNAP_COOLDOWN_MAX=2400;
    /** The year phase from which the nesting season lasts to the end of summer (the third of spring that is LATE starts here). */
    public static final float NEST_FROM=1F/6F,NEST_TO=.5F;

    private static final EntityDataAccessor<Boolean> FANNING=SynchedEntityData.defineId(Bluegill.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> GUARDING=SynchedEntityData.defineId(Bluegill.class,EntityDataSerializers.BOOLEAN);
    // Release gives a fish a new UUID. Zero keeps the natural roll, 1 and -1 preserve a captured male or female.
    private static final EntityDataAccessor<Byte> CAPTURED_SEX=SynchedEntityData.defineId(Bluegill.class,EntityDataSerializers.BYTE);

    private boolean stocked;
    /** The saved nest spot (the water cell just above the bed), or null. */
    private BlockPos nest;
    private boolean season;
    private Entity lungeTarget,chased;
    private boolean tending;
    private BluegillFeint feint;
    private int lunge,chaseTicks,playerCooldown;
    private Vec3 chaseVelocity=Vec3.ZERO,chaseCentre;
    /** How many tail sweeps threw their particles (a test reads it; the world never does). */
    private int sweeps,darts;
    /** Client only: the eased guard and the flee burst, now and last tick. */
    public float guard,guardO,flee,fanShow,fanShowO;

    public Bluegill(EntityType<? extends Bluegill> type,Level level) {super(type,level);}

    public static AttributeSupplier.Builder createAttributes() {return AbstractFish.createAttributes();}

    // ---------------------------------------------------------------- the pure rules (the tests read these)

    /** Whether a UUID is a male: 60 in 100, from bits the vanilla random UUID spreads evenly. */
    public static boolean maleOf(UUID uuid) {return Math.floorMod(uuid.getLeastSignificantBits()>>>8,100L)<MALE_PERCENT;}
    /** Whether a year phase (0 at the turn of the northern spring) is late spring or summer, the nesting season. */
    public static boolean nestingSeason(float phase) {
        Season season=Season.ofPhase(phase);
        return season==Season.SUMMER||(season==Season.SPRING&&Part.ofPhase(Season.SPRING,phase)==Part.LATE);
    }
    /** The nest lattice: a block coordinate snapped to the even cell it lies in. */
    public static int cell(int coordinate) {return Math.floorDiv(coordinate,NEST_SPACING)*NEST_SPACING;}
    /** Whether two nests are far enough apart (the larger horizontal gap at least {@link #NEST_SPACING}). */
    public static boolean nestsApart(BlockPos a,BlockPos b) {
        return Math.max(Math.abs(a.getX()-b.getX()),Math.abs(a.getZ()-b.getZ()))>=NEST_SPACING;
    }
    /** Whether a bed can hold a nest: water {@code depth} blocks deep (1 to 3) over sand or gravel. */
    public static boolean siteOk(int depth,boolean sandOrGravelBed) {
        return sandOrGravelBed&&depth>=NEST_DEPTH_MIN&&depth<=NEST_DEPTH_MAX;
    }
    public static boolean sandOrGravel(BlockState bed) {return bed.is(BlockTags.SAND)||bed.is(Blocks.GRAVEL);}
    /** The block particles one tail sweep throws at this tick: {@link #FAN_PARTICLES} on the sweep's first tick, none between. */
    public static int fanBursts(long tick) {return Math.floorMod(tick,(long)FAN_EVERY)==0?FAN_PARTICLES:0;}
    /** The sweep phase, 0 to 1 over the {@link #SWEEP_TICKS} that follow a burst; 0 when not fanning or between sweeps. */
    public static float fanPhase(long tick,boolean fanning) {
        if(!fanning) return 0F;
        int into=(int)Math.floorMod(tick,(long)FAN_EVERY);
        return into<SWEEP_TICKS?(into+1F)/SWEEP_TICKS:0F;
    }
    /** {@link #fanPhase} at a fractional tick (a render frame between two ticks). */
    public static float fanPhaseAt(float tick,boolean fanning) {
        if(!fanning) return 0F;
        float into=((tick%FAN_EVERY)+FAN_EVERY)%FAN_EVERY;
        return into<SWEEP_TICKS?Math.min(1F,(into+1F)/SWEEP_TICKS):0F;
    }
    /** What a guard chases off: another kind of fish, or a shrimp swarm. Never another bluegill. */
    public static boolean isIntruder(boolean fish,boolean bluegill,boolean swarm) {return swarm||(fish&&!bluegill);}
    /** The per tick velocity that drives an intruder {@link #CHASE_DISTANCE} blocks away from the nest over {@link #CHASE_TICKS}
     *  ticks, flat along the water; an intruder on the nest's centre is sent along +x. */
    public static Vec3 chaseVelocity(Vec3 nestCentre,Vec3 intruder) {
        double dx=intruder.x-nestCentre.x,dz=intruder.z-nestCentre.z,length=Math.sqrt(dx*dx+dz*dz);
        double per=CHASE_DISTANCE/CHASE_TICKS;
        if(length<1e-6) return new Vec3(per,0,0);
        return new Vec3(dx/length*per,0,dz/length*per);
    }
    /** Whether a male holds station at, or goes to, a nest this tick. */
    public static boolean wantsNest(boolean male,boolean inSeason,boolean hasNest,boolean inWater) {return male&&inSeason&&hasNest&&inWater;}

    // ---------------------------------------------------------------- the animal

    @Override protected void registerGoals() {
        super.registerGoals();
        // A snap at a shrimp swarm or a small minnow it passes (the food web and the goal's strict rule decide what).
        goalSelector.addGoal(1,new SnapPreyGoal(this,e->true,SNAP_REACH,SNAP_COOLDOWN_MIN,SNAP_COOLDOWN_MAX,false));
        // A guard must be able to stay by the nest when the player approaches within eight blocks.
        Goal avoid=null;
        for(var entry:goalSelector.getAvailableGoals())
            if(entry.getGoal() instanceof AvoidEntityGoal<?> &&entry.getPriority()==2) {avoid=entry.getGoal();break;}
        BluegillFeint.order(goalSelector,new NestGoal(this),avoid);
    }

    /** A male with a nest goes to it and holds station there (instead of the aimless swim). */
    static final class NestGoal extends Goal {
        private final Bluegill fish;
        NestGoal(Bluegill fish) {this.fish=fish;setFlags(EnumSet.of(Goal.Flag.MOVE));}
        @Override public boolean canUse() {
            return fish.holdsNest()&&fish.freeToGuard();
        }
        @Override public boolean canContinueToUse() {return canUse();}
        @Override public void start() {fish.tending=true;}
        @Override public void stop() {fish.tending=false;fish.cancelFeint();}
        @Override public void tick() {
            if(fish.nest==null||fish.lunge>0) return;
            Vec3 at=centre(fish.nest);
            if(fish.position().distanceTo(at)>.6D) fish.getMoveControl().setWantedPosition(at.x,at.y,at.z,.8D);
        }
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(FANNING,false);
        data.define(GUARDING,false);
        data.define(CAPTURED_SEX,(byte)0);
    }

    @Override public void saveToBucketTag(ItemStack stack) {
        super.saveToBucketTag(stack);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA,stack,tag->tag.putBoolean("Male",male()));
    }
    @Override public void loadFromBucketTag(CompoundTag tag) {
        // Release creates a new UUID. Even an unmarked old bucket must close the draw.
        freshCoat = false;
        super.loadFromBucketTag(tag);
        tag.getBoolean("Male").ifPresent(male->entityData.set(CAPTURED_SEX,(byte)(male?1:-1)));
    }
    @Override public ItemStack getBucketItemStack() {return new ItemStack(SmallFaunaContent.BUCKET_OF_BLUEGILL);}
    @Override protected SoundEvent getFlopSound() {return WildlifeSounds.BLUEGILL_FLOP;}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.BLUEGILL_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.BLUEGILL_DEATH;}

    /** Where it may be put by an egg, a bucket or a command anywhere; by the world, only in water (the stock decides where). */
    public static boolean checkSpawnRules(EntityType<Bluegill> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND||reason==EntitySpawnReason.BUCKET) return true;
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    // ---------------------------------------------------------------- SmallFauna and the save

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** MISC removes beyond 128 blocks; a stocked body keeps WATER_AMBIENT's 64 (ABUNDANCE 2.5). */
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    /** A stocked bluegill is never written to a chunk unless a bucket or a name tag asked it to stay. */
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if(entityData.get(CAPTURED_SEX)!=0) output.putByte("CapturedSex",entityData.get(CAPTURED_SEX));
        if(nest!=null) {
            output.putInt("NestX",nest.getX());output.putInt("NestY",nest.getY());output.putInt("NestZ",nest.getZ());
        }
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        // Older residents have no saved fin decision and keep the original fins.
        freshCoat = false;
        super.readAdditionalSaveData(input);
        entityData.set(CAPTURED_SEX,input.getByteOr("CapturedSex",(byte)0));
        int x=input.getIntOr("NestX",Integer.MIN_VALUE);
        nest=x==Integer.MIN_VALUE?null:new BlockPos(x,input.getIntOr("NestY",0),input.getIntOr("NestZ",0));
    }

    // ---------------------------------------------------------------- the render contract

    /** A stable 0..1 from the UUID, for asymmetry (the ear flap, the bars). */
    public float individual() {return (float)((getUUID().getLeastSignificantBits()>>>8)&0xFF)/255F;}
    /** One native body. The fin marking is independent of sex and pose. */
    public int variant() {return 0;}
    public boolean male() {
        byte captured=entityData.get(CAPTURED_SEX);
        return captured==0?maleOf(getUUID()):captured>0;
    }
    /** 0..1: how fast it is swimming now (a client estimate from how far it moved last tick). */
    public float swim() {
        double dx=getX()-xo,dz=getZ()-zo;
        return Math.clamp((float)Math.sqrt(dx*dx+dz*dz)*8F,0F,1F);
    }
    /** The tail sweep phase, 0..1 (from the clock and the synced flag, the same on both sides). */
    public float fan() {return fanPhase(tickCount+stagger(),entityData.get(FANNING));}
    /** The same sweep phase at a fraction of a tick (the renderer draws between ticks); 0 when not fanning or between sweeps. */
    public float fan(float partial) {return fanPhaseAt(tickCount+stagger()+partial,entityData.get(FANNING));}
    /** The nest-fanning posture, 0..1, eased on the client: the nose goes down over the bed and comes up again. */
    public float fanning() {return level().isClientSide()?fanShow:(entityData.get(FANNING)?1F:0F);}
    /** Guarding, 0..1 (eased on the client). */
    public float guard() {return level().isClientSide()?guard:(guarding()?1F:0F);}
    public float flee() {return level().isClientSide()?flee:(hurtTime>0?1F:0F);}
    public boolean guarding() {return lunge>0||chaseTicks>0;}
    public BlockPos nest() {return nest;}
    /** Whether a male holds a nest now (the goal's test). */
    public boolean holdsNest() {return wantsNest(male(),season,nest!=null,isInWater())&&nestLoaded();}
    private boolean nestLoaded() {
        // The fish's chunk is already ticking. Check a remote nest before steering or fanning.
        return ChunkPos.pack(blockPosition())==ChunkPos.pack(nest)||level().hasChunkAt(nest);
    }
    /** Tail sweeps that threw their particles (tests). */
    public int sweeps() {return sweeps;}
    /** Darts at an intruder or a player so far (tests). */
    public int darts() {return darts;}

    /** A per-fish offset of its looks and sweeps (from the UUID, the same on both sides; an entity id may not exist yet), so a colony does not all sweep and look on one tick. */
    private int stagger() {return (int)((getUUID().getLeastSignificantBits()>>>16)&0xFFFFL);}

    private static Vec3 centre(BlockPos pos) {return new Vec3(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5);}

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!isLocalInstanceAuthoritative()) return;
        nestStep();
    }

    /** The server half of {@link #aiStep}: the season, the nest, the fan and the guard, one tick. Public so a test can drive it on
     *  a plain level (which cannot run a mob's whole server step). */
    public void nestStep() {
        long phase=tickCount+stagger();
        nestStep(phase,phase%LOOK==0?nestingSeason(Seasons.localPhase(level(),blockPosition())):season);
    }

    // Allow a pond test to advance the local nesting clock without changing the world's season.
    void nestStep(long phase,boolean inSeason) {
        season=inSeason;
        if(playerCooldown>0) playerCooldown--;
        // A local chase can finish even if the nest goes away.
        driveChase();
        if(!male()||!season) {
            nest=null;cancelDart();
            setFlags(false,false);
            return;
        }
        if(!isInWater()) {cancelDart();setFlags(false,false);return;}
        if(nest!=null&&!nestLoaded()) {
            // Pause visits, including a pending intruder dart, without erasing the nest.
            cancelDart();
            setFlags(false,false);
            return;
        }
        if(phase%LOOK==0) {
            if(nest!=null&&!siteStillOk(nest)) nest=null;
            if(nest==null) nest=findNest();
        }
        if(nest==null) {cancelDart();setFlags(false,false);return;}
        Vec3 at=centre(nest);
        if(lunge>0) driveLunge(at);
        else if(phase%LOOK==0) guardLook(at);
        boolean near=position().distanceTo(at)<=AT_NEST;
        boolean fanning=near&&lunge==0;
        if(fanning&&fanBursts(phase)>0) sweep();
        setFlags(fanning,guarding());
    }

    private void setFlags(boolean fanning,boolean guarding) {
        if(entityData.get(FANNING)!=fanning) entityData.set(FANNING,fanning);
        if(entityData.get(GUARDING)!=guarding) entityData.set(GUARDING,guarding);
    }

    // ---- the nest

    /** Whether the cell above the bed under {@code nest} is still a nest site: water of the right depth over sand or gravel. */
    private boolean siteStillOk(BlockPos spot) {
        var level=level();
        if(!level.getFluidState(spot).is(FluidTags.WATER)) return false;
        return siteOk(depthAbove(level,spot),sandOrGravel(level.getBlockState(spot.below())));
    }

    /** Water cells from {@code spot} up to the surface (at most {@link #NEST_DEPTH_MAX} + 1 are counted). */
    private static int depthAbove(LevelReader level,BlockPos spot) {
        int depth=0;
        var cursor=spot.mutable();
        while(depth<=NEST_DEPTH_MAX&&level.getFluidState(cursor).is(FluidTags.WATER)) {depth++;cursor.move(0,1,0);}
        return depth;
    }

    /** The nearest free nest spot on the lattice round this fish, or null: at most {@link #NEST_TRIES} candidate cells, nearest
     *  first, each needing the right water over the right bed and no other male's nest within {@link #NEST_SPACING}. */
    private BlockPos findNest() {
        int baseX=cell(blockPosition().getX()),baseZ=cell(blockPosition().getZ());
        int steps=NEST_REACH/NEST_SPACING;
        List<BlockPos> sites=new java.util.ArrayList<>();
        for(int i=-steps;i<=steps;i++) for(int j=-steps;j<=steps;j++) {
            BlockPos spot=bedSpot(level(),baseX+i*NEST_SPACING,blockPosition().getY(),baseZ+j*NEST_SPACING);
            if(spot!=null) sites.add(spot);
        }
        if(sites.isEmpty()) return null;
        sites.sort((a,b)->Double.compare(position().distanceToSqr(centre(a)),position().distanceToSqr(centre(b))));
        // ONE box query for every nest a candidate could clash with: a holder took its spot from within NEST_REACH of it and swims
        // toward it, so every holder that matters is within the reach, the spacing and the approach of this fish.
        List<BlockPos> held=new java.util.ArrayList<>();
        for(Bluegill other:level().getEntitiesOfClass(Bluegill.class,getBoundingBox().inflate(NEST_REACH+2*NEST_SPACING+AT_NEST),
                b->b!=this&&b.nest!=null)) held.add(other.nest);
        int asked=0;
        for(BlockPos spot:sites) {
            if(asked++>=NEST_TRIES) break;
            boolean taken=false;
            for(BlockPos nest:held) if(!nestsApart(nest,spot)) {taken=true;break;}
            if(!taken) return spot;
        }
        return null;
    }

    /** The nest cell above the bed in this column near this fish's height, or null if the column is not a nest site. */
    static BlockPos bedSpot(LevelReader level,int x,int y,int z) {
        if(!level.hasChunk(x>>4,z>>4))return null;
        var cursor=new BlockPos.MutableBlockPos(x,y+1,z);
        // Above the surface the walk starts through air (a shelf a block shallower than the fish's own water).
        for(int i=0;i<2&&level.getBlockState(cursor).isAir();i++) cursor.move(0,-1,0);
        // Walk down through water to the first non-water cell: the bed is that one, the spot the water cell above it.
        for(int i=0;i<BED_SCAN+1;i++) {
            if(!level.getFluidState(cursor).is(FluidTags.WATER)) {
                BlockPos spot=cursor.above();
                if(!level.getFluidState(spot).is(FluidTags.WATER)) return null;
                return siteOk(depthAbove(level,spot),sandOrGravel(level.getBlockState(cursor)))?spot.immutable():null;
            }
            cursor.move(0,-1,0);
        }
        return null;
    }

    /** One tail sweep: block particles of the bed at the bed (the server sends them; a plain test level has no server). */
    private void sweep() {
        sweeps++;
        if(!(level() instanceof ServerLevel server)) return;
        BlockState bed=server.getBlockState(nest.below());
        if(bed.isAir()) return;
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,bed),nest.getX()+.5,nest.getY()+.1,nest.getZ()+.5,
                FAN_PARTICLES,.25,.05,.25,.05);
    }

    // ---- the guard

    private boolean freeToGuard() {
        return isAlive()&&hurtTime==0&&!isOnFire()&&!isPassenger()&&!isVehicle()&&!mayBeLeashed()&&!isNoAi();
    }

    // Check both ends against the original nest, including when a teleport moved them together.
    private boolean localIntruder(Entity other,Vec3 at,double reach) {
        double dart=GUARD_RANGE+SnapPreyGoal.SLACK;
        return other!=null&&other.level()==level()&&other.isAlive()&&!other.isRemoved()
                &&!other.isPassenger()&&!other.isVehicle()&&other.distanceToSqr(at)<=reach*reach
                &&freeToGuard()&&isInWater()&&distanceToSqr(at)<=dart*dart;
    }

    /** The 20 tick look round the nest: one box for an intruder fish or swarm, one player read. */
    private void guardLook(Vec3 at) {
        AABB box=new AABB(at,at).inflate(GUARD_RANGE);
        List<Entity> intruders=level().getEntities(this,box,e->isIntruder(e instanceof AbstractFish,e instanceof Bluegill,e instanceof Swarm)
                &&localIntruder(e,at,GUARD_RANGE));
        if(!intruders.isEmpty()&&chaseTicks==0) {
            Entity nearest=intruders.get(0);
            for(Entity e:intruders) if(e.distanceToSqr(at)<nearest.distanceToSqr(at)) nearest=e;
            startLunge(nearest);
            return;
        }
        if(playerCooldown==0&&tending&&hurtTime==0&&chaseTicks==0&&getBbWidth()<=.41F&&getBbHeight()<=.36F) {
            var player=level().getNearestPlayer(at.x,at.y,at.z,PLAYER_RANGE,EntitySelector.NO_SPECTATORS);
            if(player==null||!player.isAlive()) return;
            feint=BluegillFeint.plan(level(),position(),at,player.getRopeHoldPosition(1F));
            if(feint==null||!feint.clearFor(player,position())) {feint=null;return;}
            startLunge(player);
            lunge=BluegillFeint.TICKS;
            playerCooldown=PLAYER_COOLDOWN;
        }
    }

    private void startLunge(Entity target) {lungeTarget=target;lunge=LUNGE_TICKS;darts++;}

    private void cancelDart() {feint=null;lungeTarget=null;lunge=0;}

    private void cancelFeint() {
        if(feint!=null) cancelDart();
    }

    /** A player is never passed to the intruder chase. Give up the MOVE slot to panic or food. */
    private void driveLunge(Vec3 at) {
        Entity target=lungeTarget;
        if(feint!=null) {
            if(!tending||hurtTime>0||isOnFire()||isNoAi()||isPassenger()||isVehicle()||mayBeLeashed()
                    ||horizontalCollision||!feint.loaded(level())
                    ||(target instanceof Player rider&&!feint.clearFor(rider,position()))
                    ||!feint.home().equals(at)||position().distanceToSqr(at)>AT_NEST*AT_NEST) {
                cancelFeint();
                return;
            }
            if(!(target instanceof Player player)||!player.isAlive()||player.isSpectator()||player.level()!=level()
                    ||player.distanceToSqr(at)>PLAYER_RANGE*PLAYER_RANGE) lunge=Math.min(lunge,LUNGE_TICKS);
            float yaw=feint.turn(getYRot(),position(),lunge);
            setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
            setDeltaMovement(feint.velocity(position(),lunge));
            if(--lunge==0) cancelFeint();
            return;
        }
        if(target instanceof Player||!localIntruder(target,at,GUARD_RANGE)) {cancelDart();return;}
        var middle=target.position().add(0,target.getBbHeight()*.5,0);
        setDeltaMovement(SnapPreyGoal.lungeVelocity(position(),middle,false));
        if(--lunge==0) {
            chased=target;chaseTicks=CHASE_TICKS;chaseCentre=at;chaseVelocity=chaseVelocity(at,target.position());
            lungeTarget=null;
        }
    }

    /** The push of a chased intruder away from the nest: {@link #CHASE_DISTANCE} blocks in all, a velocity only (no damage). */
    private void driveChase() {
        if(chaseTicks<=0) return;
        // A fish can cross the nest without leaving the chase radius. Never drive it back in.
        if(localIntruder(chased,chaseCentre,GUARD_RANGE+CHASE_DISTANCE)
                &&chased.position().subtract(chaseCentre).dot(chaseVelocity)>=0) {
            chased.setDeltaMovement(chaseVelocity);
            if(--chaseTicks>0) return;
        }
        chaseTicks=0;chased=null;chaseCentre=null;
    }

    /** The client eases the guard so the dart reads as a dart, and the flee burst after a hit. */
    private void ease() {
        guardO=guard;fanShowO=fanShow;
        fanShow=Math.clamp(fanShow+Math.clamp((entityData.get(FANNING)?1F:0F)-fanShow,-.1F,.15F),0F,1F);
        float want=entityData.get(GUARDING)?1F:0F;
        guard=Math.clamp(guard+Math.clamp(want-guard,-.15F,.5F),0F,1F);
        flee=Math.clamp(flee+Math.clamp((hurtTime>0?1F:0F)-flee,-.1F,.4F),0F,1F);
    }
}
