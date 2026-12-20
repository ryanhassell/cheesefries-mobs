package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.CallGoal;
import org.realisticworldgen.fabric.mob.FleeToRefugeGoal;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.HaulOutGoal;
import org.realisticworldgen.fabric.mob.HeapGoal;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.RootSeabedGoal;
import org.realisticworldgen.fabric.mob.SparGoal;
import org.realisticworldgen.fabric.mob.TakeToWaterGoal;
import org.realisticworldgen.fabric.season.Seasons;

import java.util.UUID;

/** R363. The walrus of the arctic coasts and the pack ice.
 *
 *  THE ANIMAL IS TWO ANIMALS AND R363 SAYS SO IN ITS LAST LINE: "dangerous to crowd in the water, indifferent on
 *  land." On the shingle it is a sack of blubber that will not get up for anybody; in the water it is two tons with
 *  half-metre tusks, and something that closes inside {@link #CROWD} blocks of one is on the tusks.
 *
 *  <h2>A day, measured</h2>
 *  Reported from play: "horrible models and textures", and for every animal, "give them all behaviors too". Measured on
 *  a dedicated server first ({@link BehaviourSmoke}, {@code -Psmoke=walrus_time}), the old walrus had no day at all:
 *  every animal put down ashore stayed hauled out for the whole of every watch (100%, four blocks walked) and every
 *  animal put down in the water swam there for the whole of it and rooted the bottom one tick in a hundred, because
 *  nothing ever sent a walrus back to sea and the rooting waited for a belly that took minutes to empty. A calf lay in
 *  the heap SHOVING for 98% of a watch. Now it has a cycle, driven by its belly ({@link #fed}):
 *  <ul>
 *  <li>HUNGRY, it TAKES TO THE WATER ({@link TakeToWaterGoal}), dives and ROOTS the bottom for clams, working its own
 *      herd's furrows first -- the ones the world starts with ({@code /planet locate walrus_furrows}) and the ones it
 *      ploughs itself, which deepen where they are worked again ({@link RootSeabedGoal}).</li>
 *  <li>FULL, it HAULS OUT -- beside the herd if a herd is ashore, so a beach fills up as a heap rather than a
 *      scatter ({@link HaulOutGoal}) -- levering itself over the lip on its tusks, and lies in the HEAP
 *      ({@link HeapGoal}), which argues now and then rather than always.</li>
 *  <li>A BULL BELLOWS, most in the winter rut, and ashore the bulls SPAR, reared on their fore flippers and jabbing
 *      down with the tusks ({@link CallGoal}, {@link SparGoal}).</li>
 *  <li>IT IS WARY: a polar bear on the beach sends the whole herd stampeding for the water, and an orca in the water
 *      sends it out onto the shore or the ice ({@link FleeToRefugeGoal}).</li>
 *  <li>A CALF keeps to its mother ({@link FollowMotherGoal}).</li>
 *  </ul>
 *
 *  <h2>The furrows and the tusks</h2>
 *  {@link RootSeabedGoal} ploughs a real {@link SeabedFurrowsBlock} and one furrow in {@link #SHELLS_EVERY} leaves
 *  the shells of what was eaten (the sea otter's own {@link SeaShellsBlock}). The tusks lever it out of the water and
 *  argue; they are not a drop. */
public final class Walrus extends Animal implements MobBehaviour.Keeps,MobBehaviour.Activity,FleeToRefugeGoal.Herd,
        SparGoal.Sparrer {
    /** The whole of the animal. New values go on the END: it is synced as an ordinal. */
    public enum Work {HAUL,SHOVE,SWIM,DIVE,ROOT,LEVER,THREAT,BELLOW,SPAR,FLEE}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Walrus.class,EntityDataSerializers.BYTE);
    /** 0 to 100 through whatever it is doing, so work that has to land on the same tick on both sides does. */
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(Walrus.class,EntityDataSerializers.BYTE);

    // Which side a sheltering partner is on. Work and phase still describe the haul-out.
    private static final EntityDataAccessor<Byte> SHELTER=SynchedEntityData.defineId(Walrus.class,EntityDataSerializers.BYTE);

    public static final double STAND=40,KNOCKBACK=.9,SPEED=.13,SWIM_SPEED=1.05,TUSKS=7;
    /** R349. Its top speed in open water, blocks a tick at a goal's speed of one. */
    public static final double SWIM_TOP=.18;
    /** How close something may come to a walrus IN THE WATER before it is on the tusks, and how long it stays on
     *  them. On land this number is never read. */
    public static final double CROWD=4.0;
    public static final int CHARGE_FOR=80;
    public static final double CHASE_REACH=9;
    /** THE BELLY, in ticks of food: full at {@link #FED}, hungry under {@link #HUNGRY_AT}, and it forages until it is
     *  over {@link #FULL_AT}. A furrow's clams are worth {@link #CLAMS}. Emptying at a tick a tick ashore, a full walrus
     *  lies up for about three minutes before it goes back to sea. */
    public static final int FED=6000,HUNGRY_AT=1400,FULL_AT=5000,CLAMS=700;
    /** One furrow in this many leaves the shells of what came out of it. */
    public static final int SHELLS_EVERY=3;
    /** How close a heap lies -- LESS than the animal is wide -- and how far one will walk to join one. */
    public static final double PACK=1.15,HEAP_LOOK=14;
    public static final int HEAP_LOUD=3,GRUMBLE_EVERY=420;
    /** The lift a tusk gives, and how long the heave lasts. */
    public static final double LEVER_UP=.42;
    public static final int LEVER_TICKS=26;
    /** How far a walrus hauled out notices a polar bear, and one in the water an orca. */
    public static final double BEAR_SEEN=14,ORCA_SEEN=22;

    private Work work=Work.SWIM;
    private int fed,charging,levering,search,shoveFor,herdLook,argueIn,arguing,wary;
    private boolean foraging;
    private int grumbleIn;
    private BlockPos kept;
    private UUID mother;
    private Walrus motherSeen;
    private int motherLook,ashoreTicks;
    private Entity startledBy;
    private PathfinderMob challenger;
    private float sparPhase=-1,bellowPhase=-1;
    private boolean fleeing;
    private HeapGoal heap;
    private WalrusShelter shelter;
    private float lean,leanO;
    private RootSeabedGoal rooting;
    /** Client only, eased: out of the water and settled, a heave, a shove, a bellow and a spar. */
    public float hauled,hauledO,lever,leverO,shove,shoveO,bellow,bellowO,spar,sparO;

    public Walrus(EntityType<? extends Walrus> type,Level level) {
        super(type,level);
        fed=FED/2+random.nextInt(FED/2);
        grumbleIn=random.nextInt(GRUMBLE_EVERY);
        argueIn=200+random.nextInt(600);
        moveControl=org.realisticworldgen.fabric.mob.SwimControl.amphibious(this,85,12,
                org.realisticworldgen.fabric.mob.SwimControl.factor(SWIM_TOP,SPEED));
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER,0);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,STAND)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.KNOCKBACK_RESISTANCE,KNOCKBACK)
                .add(Attributes.ATTACK_DAMAGE,TUSKS)
                .add(Attributes.FOLLOW_RANGE,20);
    }
    @Override protected PathNavigation createNavigation(Level level) {
        return new AmphibiousPathNavigation(this,level);
    }

    @Override protected void registerGoals() {
        // WARY FIRST: a bear on the beach, an orca in the water.
        goalSelector.addGoal(0,new FleeToRefugeGoal(this,Walrus::landHunter,BEAR_SEEN,Walrus::seaHunter,ORCA_SEEN,1.5,
                on->fleeing=on));
        goalSelector.addGoal(1,new MeleeAttackGoal(this,1.4,true));
        goalSelector.addGoal(2,new FollowMotherGoal(this,this::motherOf,6,2.5,1.0,1.3));
        // HUNGRY: to sea, and down to the bed. A calf goes where its mother goes.
        goalSelector.addGoal(3,new TakeToWaterGoal(this,1.0,this::wantsTheSea));
        rooting=new RootSeabedGoal(this,1.0,()->foraging&&!isBaby(),Walrus::softFloor,
                ()->WorldgenContent.SEABED_FURROWS.defaultBlockState()
                        .setValue(SeabedFurrowsBlock.FURROWS,1)
                        .setValue(SeabedFurrowsBlock.WATERLOGGED,true),
                this::plough,phase->setWork(phase>0?Work.ROOT:Work.DIVE,phase),
                AtmosphereContent.voice("walrus","root")).preferring(state->state.is(WorldgenContent.SEABED_FURROWS))
                .avoiding(state->state.is(Blocks.MAGMA_BLOCK)||state.is(net.minecraft.tags.BlockTags.FIRE)
                        ||state.is(Blocks.LAVA));
        goalSelector.addGoal(4,rooting);
        // FULL: out, beside the herd. R366's own goal; this animal only says WHEN.
        goalSelector.addGoal(5,new HaulOutGoal(this,1.0,16,900,20) {
            @Override protected boolean wantsToHaulOut() {return wantsTheShore();}
        });
        // The bulls' business: a bellow, and a spar.
        goalSelector.addGoal(6,new SparGoal(this,8,1.0,2000,()->!foraging&&!isInWater()&&random.nextInt(2)==0,
                p->sparPhase=p,SoundEvents.BONE_BLOCK.hitSound().orElseThrow().value()));
        goalSelector.addGoal(6,new CallGoal(this,this::wantsToBellow,70,1400,16,
                AtmosphereContent.voice("walrus","bellow"),1.4F,p->bellowPhase=p));
        shelter=new WalrusShelter(this);
        goalSelector.addGoal(6,shelter);
        // Give a calf one goal-selection pass to choose a flank before the heap
        // turns its mother toward it. Either member can be the first to tick.
        heap=new HeapGoal(this,1.0,HEAP_LOOK,PACK,()->settled()&&shelter.mayHeap()
                &&(isBaby()||bull()||ashoreTicks>=3),Walrus::heft,
                AtmosphereContent.voice("walrus","grumble"),()->arguing>0);
        goalSelector.addGoal(7,heap);
        goalSelector.addGoal(8,new RandomSwimmingGoal(this,.8,60) {
            @Override public boolean canUse() {return isInWater()&&super.canUse();}
        });
        goalSelector.addGoal(9,new RandomLookAroundGoal(this));
    }
    /** What a walrus ashore runs from: a polar bear. */
    private static boolean landHunter(Entity e) {return e instanceof net.minecraft.world.entity.animal.polarbear.PolarBear;}
    /** What a walrus in the water gets out for: an orca. */
    private static boolean seaHunter(Entity e) {return e instanceof Orca;}
    /** Whether it wants to be at sea: hungry -- or, for a calf, wherever its mother is. */
    private boolean wantsTheSea() {
        if(isBaby()) {var mum=motherOf();return mum!=null&&mum.isInWater();}
        return foraging;
    }
    private boolean wantsTheShore() {
        if(wary>0&&!(startledBy instanceof Orca)) return false;
        if(isBaby()) {var mum=motherOf();return mum!=null&&!mum.isInWater();}
        return !foraging;
    }
    /** The rut is winter: that is when a bull sings in the water. */
    private boolean rut() {return rutAt(Seasons.localPhase(level(),blockPosition()));}
    /** The rut on a local year phase: the winter, from .75 round the turn to .05. */
    static boolean rutAt(float phase) {return phase>=.75F||phase<.05F;}
    /** A bull, grown and fed, bellows: in the rut in the water off the herd, and ashore at any time -- oftener in the
     *  rut, since a bull's call is about the cows. */
    private boolean wantsToBellow() {
        if(!bull()||foraging||fleeing) return false;
        boolean rut=rut();
        if(isInWater()) return rut||random.nextInt(4)==0;
        return onGround()&&(rut||random.nextInt(2)==0);
    }
    /** Half the grown animals are bulls, fixed by the animal's own UUID. */
    public boolean bull() {return !isBaby()&&(getUUID().getLeastSignificantBits()&1)==0;}

    public static boolean softFloor(BlockState state) {
        return state.is(Blocks.SAND)||state.is(Blocks.CLAY)||state.is(Blocks.DIRT)
                ||state.is(Blocks.COARSE_DIRT)||state.is(Blocks.MUD);
    }
    /** How hard one animal shoves another in the heap: its own bulk, a bull more, a calf least. */
    private static double heft(LivingEntity animal) {
        double w=(animal.isBaby()?.35:1)*(animal instanceof Walrus walrus?.7+walrus.getHealth()/Math.max(1,walrus.getMaxHealth())*.3:1);
        return animal instanceof Walrus walrus&&walrus.bull()?w*1.3:w;
    }
    private boolean settled() {return !isInWater()&&onGround();}

    /** One finished furrow: fed from it, the furrow deepened where the herd has worked it before, and one in three
     *  leaves the empty shells lying in the trench. */
    private void plough(BlockPos at,int made) {
        fed=Math.min(FED,fed+CLAMS);
        if(fed>=FULL_AT) foraging=false;
        if(LandStock.stocked(this)) return; // AB-2b: a stocked walrus leaves no furrow or shells
        if(!(level() instanceof ServerLevel server)) return;
        var over=at.above();
        var furrow=server.getBlockState(over);
        if(!furrow.is(WorldgenContent.SEABED_FURROWS)) return;
        int deep=furrow.getValue(SeabedFurrowsBlock.FURROWS);
        if(random.nextInt(SHELLS_EVERY)!=0) {
            if(deep<SeabedFurrowsBlock.MAX) server.setBlock(over,furrow.setValue(SeabedFurrowsBlock.FURROWS,deep+1),3);
            return;
        }
        server.setBlock(over,SeaShellsBlock.laid(1+random.nextInt(2),furrow.getValue(SeabedFurrowsBlock.WATERLOGGED),random),3);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.SWIM.ordinal());
        data.define(PHASE,(byte)0);
        data.define(SHELTER,(byte)0);
    }
    public Work working() {return Work.values()[Math.clamp(entityData.get(WORK),(byte)0,(byte)(Work.values().length-1))];}
    public float phase() {return entityData.get(PHASE)/100F;}
    private void setWork(Work next,float phase) {
        if(working()!=next) entityData.set(WORK,(byte)next.ordinal());
        work=next;
        byte hundredths=(byte)Math.clamp(Math.round(phase*100),0,100);
        if(entityData.get(PHASE)!=hundredths) entityData.set(PHASE,hundredths);
    }
    @Override public BlockPos kept() {return kept;}
    @Override public void keep(BlockPos pos) {kept=pos;}
    /** Startled: and it stays off the shore it was frightened off for half a minute after, rather than hauling
     *  straight back out beside the bear. */
    @Override public void startle(Entity threat) {
        startledBy=threat;
        if(threat!=null) {wary=600;shelter.release();}
    }
    @Override public Entity startled() {return startledBy;}
    @Override public boolean willSpar() {return bull()&&!foraging&&!fleeing&&getTarget()==null&&!isInWater();}
    @Override public void challenge(PathfinderMob by) {challenger=by;}
    @Override public PathfinderMob challenger() {return challenger;}

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(fed>0) fed-=isInWater()?2:1;
        if(wary>0) wary--;
        // OFF A HOT FLOOR. Measured on the harness: walruses rooting a bed with a vent of magma in it sat on the magma
        // and died of it, three in a watch. A walrus that finds itself on one kicks up and away from it.
        if(tickCount%5==0&&level().getBlockState(getBlockPosBelowThatAffectsMyMovement()).is(Blocks.MAGMA_BLOCK)) {
            float away=random.nextFloat()*Mth.TWO_PI;
            setDeltaMovement(getDeltaMovement().add(Mth.cos(away)*.12,isInWater()?.10:.05,Mth.sin(away)*.12));
        }
        if(fed<HUNGRY_AT) foraging=true;
        if(fed>=FULL_AT) foraging=false;
        ashoreTicks=settled()?Math.min(3,ashoreTicks+1):0;
        if(shelter.paired()) shelter.checkPair();
        // THE ONE SENTENCE THE ANIMAL IS BUILT ROUND: in the water, anything that crowds it is on the tusks; on land,
        // the same thing walks past unmolested.
        if(isInWater()) crowded();
        else if(getTarget()!=null) {setTarget(null);charging=0;}
        if(charging>0) {
            var at=getTarget();
            if(at==null||!at.isAlive()||at.distanceToSqr(this)>CHASE_REACH*CHASE_REACH||!isInWater()) {
                setTarget(null);charging=0;
            } else if(--charging==0) setTarget(null);
        }
        if(levering>0) heave();
        // The heap argues in bouts, not all the time.
        if(arguing>0) arguing--;
        else if(--argueIn<=0) {arguing=40+random.nextInt(70);argueIn=500+random.nextInt(900);}
        if(isInWater()&&!foraging&&--herdLook<=0) {herdLook=80;joinTheHerd();}
        if(working()!=Work.ROOT||rooting==null||!rooting.rooting()) tell();
    }
    /** Full and in the water: its haul-out is the waterline beside the herd, if a herd is ashore within reach. */
    private void joinTheHerd() {
        Walrus near=null;double best=40*40;
        for(var other:level().getEntitiesOfClass(Walrus.class,getBoundingBox().inflate(40),w->w!=this&&!w.isInWater()&&w.onGround())) {
            double d=other.distanceToSqr(this);
            if(d<best) {best=d;near=other;}
        }
        if(near==null) return;
        var from=near.blockPosition();
        var cursor=new BlockPos.MutableBlockPos();
        for(int r=1;r<=6;r++) for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
            if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
            for(int dy=-2;dy<=1;dy++) {
                cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                if(!level().getBlockState(cursor).isAir()||!level().getBlockState(cursor.below()).isSolidRender()) continue;
                for(var side:Direction.Plane.HORIZONTAL)
                    if(level().getFluidState(cursor.relative(side)).is(FluidTags.WATER)) {kept=cursor.immutable();return;}
            }
        }
    }
    private void crowded() {
        if(charging>0||--search>0) return;
        search=MobBehaviour.SEARCH_EVERY;
        var near=MobBehaviour.nearest(this,CROWD,Walrus::crowder);
        if(!(near instanceof LivingEntity living)) return;
        setTarget(living);
        charging=CHARGE_FOR;
        setWork(Work.THREAT,1);
        playSound(AtmosphereContent.voice("walrus","bellow"),1.2F,.7F+random.nextFloat()*.15F);
    }
    public static boolean crowder(Entity entity) {
        if(entity instanceof Walrus) return false;
        if(entity instanceof Player player) return !player.isSpectator()&&!player.isCreative();
        return entity instanceof net.minecraft.world.entity.Mob mob&&mob.getTarget()!=null;
    }

    /** THE TUSKS AS A LADDER: at an edge of ice or shingle with its haul-out above it, a real upward impulse. */
    private void heave() {
        levering--;
        double share=levering/(double)LEVER_TICKS;
        setDeltaMovement(getDeltaMovement().add(0,LEVER_UP*share*.25,0));
        var facing=Vec3.directionFromRotation(0,getYRot()).scale(.055*share);
        setDeltaMovement(getDeltaMovement().add(facing.x,0,facing.z));
        setWork(Work.LEVER,1-(float)share);
    }
    private boolean atALip() {
        if(!isInWater()||getNavigation().isDone()) return false;
        var ahead=blockPosition().relative(getDirection());
        var lip=ahead.above();
        var level=level();
        boolean ice=level.getBlockState(ahead).is(BlockTags.ICE);
        return (ice||level.getBlockState(ahead).isSolid())&&level.getBlockState(lip).isAir();
    }

    /** What the client draws, decided in one place so two states can never both be true. */
    private void tell() {
        if(getTarget()!=null) {setWork(Work.THREAT,1);return;}
        if(levering>0) return;
        // THE HEAVE is said on the tick the lever STARTS, going ashore -- to lie up, or away from an orca.
        if(isInWater()&&(!foraging||fleeing)&&levering==0&&atALip()) {
            levering=LEVER_TICKS;
            playSound(AtmosphereContent.voice("walrus","heave"),1.1F,.90F+random.nextFloat()*.14F);
            return;
        }
        if(fleeing) {setWork(Work.FLEE,1);return;}
        if(sparPhase>=0) {setWork(Work.SPAR,sparPhase);return;}
        if(bellowPhase>=0) {setWork(Work.BELLOW,bellowPhase);return;}
        if(isInWater()) {
            boolean down=getDeltaMovement().y<-.02;
            setWork(down?Work.DIVE:Work.SWIM,(float)Math.min(1,getDeltaMovement().horizontalDistance()*6));
            return;
        }
        if(--grumbleIn<=0) {
            grumbleIn=GRUMBLE_EVERY+random.nextInt(GRUMBLE_EVERY/2);
            if(level().getEntitiesOfClass(Walrus.class,getBoundingBox().inflate(HEAP_LOOK),w->w!=this&&!w.isInWater()).size()>=HEAP_LOUD)
                playSound(AtmosphereContent.voice("walrus","heap"),1.1F,.95F+random.nextFloat()*.1F);
        }
        if(heap!=null&&heap.shoving()) {shoveFor=10;setWork(Work.SHOVE,1);return;}
        if(shoveFor>0) {shoveFor--;setWork(Work.SHOVE,shoveFor/10F);return;}
        setWork(Work.HAUL,heap!=null&&heap.heaped()?1:0);
    }
    public float divePose,divePoseO,rootPose,rootPoseO,threatPose,threatPoseO;

    private static float approach(float old,boolean active,float rate) {
        return Math.clamp(old+(active?rate:-rate),0,1);
    }

    private void ease() {
        leanO=lean;
        int side=working()==Work.HAUL?entityData.get(SHELTER):0;
        lean=Mth.approach(lean,side,side==0?.12F:.04F);
        divePoseO=divePose;
        rootPoseO=rootPose;
        threatPoseO=threatPose;
        divePose=approach(divePose,working()==Work.DIVE,.07F);
        rootPose=approach(rootPose,working()==Work.ROOT,.07F);
        threatPose=approach(threatPose,working()==Work.THREAT,.09F);
        hauledO=hauled;leverO=lever;shoveO=shove;bellowO=bellow;sparO=spar;
        var w=working();
        boolean dry=!isInWater();
        float out=w==Work.HAUL||w==Work.SHOVE||w==Work.SPAR||(w==Work.BELLOW||w==Work.FLEE)&&dry?1:0;
        hauled=Math.clamp(hauled+Math.clamp(out-hauled,-.05F,.05F),0,1);
        lever=Math.clamp(lever+Math.clamp((w==Work.LEVER?1:0)-lever,-.12F,.12F),0,1);
        shove=Math.clamp(shove+Math.clamp((w==Work.SHOVE?1:0)-shove,-.09F,.09F),0,1);
        bellow=Math.clamp(bellow+Math.clamp((w==Work.BELLOW?1:0)-bellow,-.08F,.08F),0,1);
        spar=Math.clamp(spar+Math.clamp((w==Work.SPAR?1:0)-spar,-.10F,.10F),0,1);
    }

    /** What the behaviour harness hears it doing, where the synced work does not say: which goal is walking it. */
    @Override public String activity() {
        if(level().isClientSide()) return null;
        var w=working();
        if(w!=Work.HAUL&&w!=Work.SWIM) return null;
        for(WrappedGoal goal:goalSelector.getAvailableGoals()) {
            if(!goal.isRunning()) continue;
            var inner=goal.getGoal();
            if(inner instanceof TakeToWaterGoal) return "to the water";
            if(inner instanceof HaulOutGoal haul) return haul.hauledOut()?"lie up":"haul out";
            if(inner instanceof FollowMotherGoal) return "follow";
            if(inner instanceof RootSeabedGoal) return "dive (to the bed)";
        }
        if(shelter.paired()) return sheltering()?"sheltering":isBaby()?"approach flank":"waiting for calf";
        if(w==Work.HAUL) return heap!=null&&heap.heaped()?"heap":"lie up";
        return null;
    }

    WalrusShelter shelter() {return shelter;}
    void leanTo(int side) {entityData.set(SHELTER,(byte)side);}
    boolean sheltering() {return entityData.get(SHELTER)!=0;}
    public float shelterLean(float partial) {return Mth.lerp(partial,leanO,lean);}
    boolean canRestWithFamily() {
        return settled()&&isAlive()&&!isNoAi()&&!isPassenger()&&!isVehicle()&&!isOnFire()
                &&!bull()&&!isInLove()&&(isBaby()||!foraging)&&!fleeing&&wary==0
                &&getTarget()==null&&hurtTime==0&&getLastHurtByMob()==null
                &&levering==0&&shoveFor==0&&sparPhase<0&&bellowPhase<0&&getScale()==1;
    }
    @Override public void onRemoval(RemovalReason reason) {
        if(shelter!=null) shelter.release();
        super.onRemoval(reason);
    }

    // ---------------------------------------------------------------- the family

    /** A calf's mother, if it has one alive and near, else the nearest grown walrus: a calf is never alone. */
    Walrus motherOf() {
        if(!isBaby()) return null;
        if(motherSeen!=null&&motherSeen.isAlive()&&!motherSeen.isRemoved()) return motherSeen;
        if(--motherLook>0||!(level() instanceof ServerLevel server)) return null;
        motherLook=20;
        if(mother!=null&&server.getEntity(mother) instanceof Walrus cow) return motherSeen=cow;
        Walrus near=null;double best=24*24;
        for(var other:level().getEntitiesOfClass(Walrus.class,getBoundingBox().inflate(24),w->!w.isBaby())) {
            double d=other.distanceToSqr(this);
            if(d<best) {best=d;near=other;}
        }
        if(near!=null) mother=near.getUUID();
        return motherSeen=near;
    }
    @Override protected void ageBoundaryReached() {
        super.ageBoundaryReached();
        if(!isBaby()) {
            if(shelter!=null) shelter.release();
            mother=null;motherSeen=null;
        }
    }

    // ---------------------------------------------------------------- spawning, breeding, dying

    public static boolean checkSpawnRules(EntityType<Walrus> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return MobSpawns.onWalrusCoast(level,pos);
    }

    /** A natural cow can reserve the next successful herd placement for her calf. The reservation
     *  ends with this pack, including when no more positions are usable. */
    private static final class Herd extends AgeableMobGroupData {
        Walrus cow;
        Herd() {super(false);}
    }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,
                                                  EntitySpawnReason reason,SpawnGroupData data) {
        boolean natural=reason==EntitySpawnReason.NATURAL;
        boolean stock=natural&&LandStock.stocked(this);
        if(natural&&!stock&&data==null) data=new Herd();
        var result=super.finalizeSpawn(level,difficulty,reason,data);
        if(!natural||isBaby()) return result;
        if(!stock) {
            if(result instanceof Herd herd) {
                var cow=herd.cow;
                herd.cow=null;
                if(cow!=null&&cow!=this&&cow.isAlive()&&cow.level()==level()) {
                    setBaby(true);
                    mother=cow.getUUID();motherSeen=cow;
                } else if(!bull()&&random.nextInt(4)==0) herd.cow=this;
            }
            return result;
        }
        // LandStock separately checks room for its dependents after the planned adults land.
        if(!bull()&&random.nextInt(4)==0) {
            var calf=PackIceLife.WALRUS.create(level.getLevel(),EntitySpawnReason.NATURAL);
            if(calf!=null) {
                calf.setBaby(true);
                calf.snapTo(getX()+.8,getY(),getZ()+.4,getYRot(),0);
                calf.mother=getUUID();calf.motherSeen=this;
                LandStock.inherit(this,null,calf);
                LandStock.deferYoung(this,calf);
            }
        }
        return result;
    }
    @Override public boolean isFood(ItemStack stack) {return stack.is(net.minecraft.world.item.Items.COD);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=PackIceLife.WALRUS.create(level,EntitySpawnReason.BREEDING);
        LandStock.inherit(this,other,child);
        return child;
    }

    /** Hurting one IN THE WATER puts you on its tusks; hurting one ashore makes it bellow and nothing else. */
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt) shelter.release();
        // Burnt by the floor: up and off it at once, hard.
        if(hurt&&source.is(net.minecraft.world.damagesource.DamageTypes.HOT_FLOOR)) {
            float away=random.nextFloat()*Mth.TWO_PI;
            setDeltaMovement(Mth.cos(away)*.35,.45,Mth.sin(away)*.35);
            getNavigation().stop();
        }
        if(hurt&&isAlive()&&isInWater()&&source.getEntity() instanceof LivingEntity living&&charging<=0) {
            setTarget(living);charging=CHARGE_FOR;
        }
        return hurt;
    }

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Fed",fed);
        output.putBoolean("Foraging",foraging);
        if(kept!=null) {
            output.putInt("HaulX",kept.getX());output.putInt("HaulY",kept.getY());output.putInt("HaulZ",kept.getZ());
        }
        if(mother!=null) output.putString("Mother",mother.toString());
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        fed=input.getIntOr("Fed",FED/2);
        foraging=input.getBooleanOr("Foraging",false);
        charging=0;levering=0;grumbleIn=random.nextInt(GRUMBLE_EVERY);
        int x=input.getIntOr("HaulX",Integer.MIN_VALUE);
        kept=x==Integer.MIN_VALUE?null:new BlockPos(x,input.getIntOr("HaulY",0),input.getIntOr("HaulZ",0));
        String mum=input.getStringOr("Mother","");
        try {mother=mum.isEmpty()?null:UUID.fromString(mum);} catch(IllegalArgumentException bad) {mother=null;}
    }

    @Override protected SoundEvent getAmbientSound() {return AtmosphereContent.voice("walrus","grumble");}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return AtmosphereContent.voice("walrus","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("walrus","death");}
    @Override protected float getSoundVolume() {return .9F;}
    @Override public int getAmbientSoundInterval() {return 220;}
    @Override public float getVoicePitch() {return (isBaby()?1.5F:bull()?.9F:1.05F)*(.95F+random.nextFloat()*.1F);}
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        org.realisticworldgen.fabric.mob.SwimControl.swim(this,input,.005);
    }
    @Override public boolean canBreatheUnderwater() {return true;}
    @Override public boolean removeWhenFarAway(double distance) {return false;}
    @Override public boolean isPushable() {return isInWater()||sparPhase>=0;}
    @Override public boolean canBeLeashed() {return false;}
    private static final EntityDimensions CALF=EntityDimensions.scalable(.9F,.7F).withEyeHeight(.55F);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {
        return isBaby()?CALF:super.getDefaultDimensions(pose);
    }
    /** Whether it is lying packed against another right now. A client reads what the server told it: HAUL at a phase
     *  of 1 exactly when the goal is heaped, and a shove only ever happens inside the heap. */
    public boolean heaped() {
        if(level().isClientSide()) {var work=working();return work==Work.SHOVE||work==Work.HAUL&&phase()>=.5F;}
        return heap!=null&&heap.heaped();
    }
}
