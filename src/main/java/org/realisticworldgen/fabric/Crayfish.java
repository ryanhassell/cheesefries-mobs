package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Bucketable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.FleeToWaterGoal;
import org.realisticworldgen.fabric.mob.HoldGroundGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.BedRefugeGoal;
import org.realisticworldgen.fabric.mob.SwimControl;
import org.realisticworldgen.fabric.mob.TailFlipGoal;

import java.util.EnumSet;
import java.util.function.Predicate;

/** CRAYFISH 2.1. A freshwater crayfish of the stream, river, lake and pond bed, in six colour forms.
 *
 *  A night animal. By day it goes under a stone, a log or a root and sits there ({@link BedRefugeGoal}); with none near it
 *  digs into the soft bed; at dusk it comes out and walks the bed slowly, FORWARD, stopping every few seconds to pick at
 *  the bottom. Threatened in the water it does the one thing a crayfish does that nothing else here does: a tail flip
 *  ({@link TailFlipGoal}), thrown BACKWARD about three blocks, claws still towards the threat, three times and then it is
 *  spent. Out of flips, on land, or hidden with the threat in front, it rears up and shows its claws
 *  ({@link HoldGroundGoal}); a PLAYER who stays within pinching distance of that is pinched, once ({@link #mayPinch}).
 *  It starts nothing and never harms anything else.
 *
 *  THE RENDER CONTRACT is the public floats below (each with an {@code ...O} previous value, eased on the client the way
 *  {@link Crab} and {@link HermitCrab} do) and the getters {@link #variant()}, {@link #backing()}, {@link #working()} and
 *  {@link #phase()}: the renderer copies exactly these into its render state.
 *
 *  It WALKS the bed in the water on vanilla ground navigation with water costing nothing, as the giant isopod does: it
 *  never floats, nothing in the water pushes it except the mod's own river current ({@link CrayfishContent}), and the
 *  water's drag on the walk is the isopod's -- lightened for a moment after a flip so the flip carries it its three blocks. */
public final class Crayfish extends PathfinderMob implements Mind.Holder,MobBehaviour.Displays,MobBehaviour.Burrower,
        MobBehaviour.Keeps,MobBehaviour.Prey,TailFlipGoal.Flipper,BedRefugeGoal.Hider,Bucketable {
    /** What the animal is doing, synced as a byte, in the order the client's states read it. */
    public enum Work {IDLE,FORAGE,HIDE,DIG,FLIP,DISPLAY,PINCH,EAT,BACK}

    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Crayfish.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(Crayfish.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> VARIANT=SynchedEntityData.defineId(Crayfish.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> BURROW=SynchedEntityData.defineId(Crayfish.class,EntityDataSerializers.FLOAT);

    // ---------------------------------------------------------------- the numbers of section 2.1
    public static final double MAX_HEALTH=3,MOVEMENT_SPEED=.14,ATTACK_DAMAGE=1;
    /** A threat this close triggers a flip; a sneaking player gets nearer. */
    public static final double FRIGHT=3.0,FRIGHT_SNEAK=1.5;
    public static final int FLIP_TICKS=8,FLIP_REST=25,FLIPS_MOST=3,SPENT=80;
    public static final double FLIP_PUSH=.55,FLIP_LIFT=.12;
    public static final TailFlipGoal.Params FLIP=new TailFlipGoal.Params(FRIGHT,FRIGHT_SNEAK,FLIP_TICKS,FLIP_PUSH,FLIP_LIFT,
            FLIP_REST,FLIPS_MOST,SPENT);
    /** Pinch only when cornered. */
    public static final double CORNERED=1.4;
    public static final int PINCH_AFTER=30,PINCH_REST=60,PINCH_TICKS=8,DISPLAY_HOLD=70;
    public static final float PINCH_DAMAGE=1.0F;
    public static final int REFUGE_LOOK=8,REFUGE_EVERY=200;
    /** ABUNDANCE 2.1. A hunter's chase makes it run for cover for this many ticks (10 s). */
    public static final int ALARM=200;
    /** Dug in to at least this deep (a block fraction; the dig is {@link BedRefugeGoal#DIG_DEPTH} .6) counts as hidden. */
    public static final float DUG=.5F;
    /** The chance it pinches a hunter off at the take: exposed, and when it is displaying or spent (cornered). */
    public static final float RESIST=.35F,RESIST_CORNERED=.6F;
    public static final int DRY_MOST=2400,DRY_HURT_EVERY=40;
    public static final int WATER_REACH=12;
    /** Bait (2.7): how far a night crayfish smells a dropped fish, how long it eats, how long it rests after, how many
     *  share one bait, and how long two that meet there show claws (kept under {@link #PINCH_AFTER}: a display for food
     *  never pinches anyone). */
    public static final int BAIT_LOOK=8,BAIT_EAT=100,BAIT_REST=600,BAIT_SEATS=4,BAIT_DISPLAY=24,BAIT_SCAN=60,BAIT_REPATH=10;
    /** Horizontal drag of the walk, and of the water for the few ticks after a flip (lighter, so a flip carries). */
    static final double WALK_DRAG=SwimControl.FLOOR_DRAG,GLIDE_DRAG=.80;
    static final int GLIDE_TICKS=FLIP_TICKS+6;

    private BlockPos kept;
    private int glide,displayTicks,sincePinch=PINCH_REST,pinchLeft,dry;
    /** ABUNDANCE 2.1 A: until this tickCount it is hunted and runs for cover (not saved: an alarm is ten seconds). */
    private int alarmUntil;
    private boolean displaying;
    /** CF-6: taken in a bucket and poured out again. Such an animal never despawns (a name tag does the same). */
    private boolean fromBucket;
    // Only new top-ups are temporary. Existing saves, bucket releases and spawn eggs start unmarked.
    private boolean stocked;
    void markStocked() {stocked=true;}
    public boolean stocked() {return stocked;}
    @Override public boolean shouldBeSaved() {
        return (!stocked||hasCustomName()||isPersistenceRequired()||requiresCustomPersistence()||isLeashed())&&super.shouldBeSaved();
    }
    private TailFlipGoal flip;
    private Mind mind;
    /** Client only, the render contract: each eased, with its previous value. */
    /** Client-local clock from the existing WORK transition. Bait still uses its own eating pose. */
    public int rakeTicksO,rakeTicks;
    public float flip01,flipO,display,displayO,hide,hideO,burrow,burrowO,forage,forageO,pinch,pinchO;

    /** What it knows, wants and fears: made on first asking, because the goals that read it are built inside the Mob
     *  constructor, before this class's own fields are. */
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.CRAYFISH,random);return mind;}

    @Override public boolean checkSpawnObstruction(net.minecraft.world.level.LevelReader level) {
        return org.realisticworldgen.fabric.mob.WaterSpawn.fits(this,level);
    }

    public Crayfish(EntityType<? extends Crayfish> type,Level level) {
        super(type,level);
        // It WALKS the bed: water costs it nothing to path through and it never floats.
        setPathfindingMalus(PathType.WATER,0);
        setPathfindingMalus(PathType.WATER_BORDER,0);
        getNavigation().setCanFloat(false);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED)
                .add(Attributes.ATTACK_DAMAGE,ATTACK_DAMAGE);
    }
    @Override public boolean canBreatheUnderwater() {return true;}
    /** Nothing in the water pushes it but the mod's own river current (a coupling registered in {@link CrayfishContent}). */
    @Override public boolean isPushedByFluid() {return false;}

    // ---------------------------------------------------------------- who it flees, and its goals

    /** What a crayfish flips away from: a player who is not a spectator or in creative, the river otter, the heron, and
     *  what takes small things on the ground. The predicate is the goal's own, so no other animal's fear set changes. */
    public static final Predicate<Entity> THREATS=e->e instanceof Player p&&!p.isSpectator()&&!p.isCreative()
            ||e instanceof RiverOtter||e instanceof Heron||Minds.SMALL_HUNTERS.test(e);

    @Override protected void registerGoals() {
        Minds.wire(this,mind(),goalSelector);
        flip=new TailFlipGoal(this,FLIP,THREATS);
        goalSelector.addGoal(1,flip);
        goalSelector.addGoal(2,new HoldGroundGoal(this,CORNERED,DISPLAY_HOLD,this::couldFlip,THREATS));
        goalSelector.addGoal(3,new FleeToWaterGoal(this,1.3,FRIGHT*2,WATER_REACH,THREATS));
        goalSelector.addGoal(4,new ToWaterGoal());
        goalSelector.addGoal(5,new BedRefugeGoal(this,.9,REFUGE_LOOK,REFUGE_EVERY));
        goalSelector.addGoal(5,new BaitGoal());
        goalSelector.addGoal(6,new ForageBoutGoal());
        goalSelector.addGoal(7,new BedStrollGoal());
        goalSelector.addGoal(8,new RandomLookAroundGoal(this));
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.IDLE.ordinal());
        data.define(PHASE,(byte)0);
        data.define(VARIANT,CrayfishVariant.OLIVE.id());
        data.define(BURROW,0F);
    }

    // ---------------------------------------------------------------- what the goals set and the model reads

    public Work working() {return Work.values()[Math.clamp(entityData.get(WORK),0,Work.values().length-1)];}
    /** 0 to 100 through the current piece of work (a flip). */
    public int phase() {return entityData.get(PHASE);}
    public CrayfishVariant variant() {return CrayfishVariant.byId(entityData.get(VARIANT));}
    public void setVariant(CrayfishVariant variant) {entityData.set(VARIANT,variant.id());}
    /** Going tail first: in a BACK, which includes the last 1.5 blocks into a refuge. */
    public boolean backing() {return working()==Work.BACK;}

    private void work(Work w) {if(w!=working()) entityData.set(WORK,(byte)w.ordinal());}
    private void workDone(Work... ended) {
        var now=working();
        for(var w:ended) if(w==now) {work(Work.IDLE);setPhase(0);return;}
    }
    private void setPhase(int p) {if(p!=phase()) entityData.set(PHASE,(byte)p);}

    @Override public void setFlipping(boolean on,float progress) {
        if(on) {
            if(working()!=Work.FLIP) {
                glide=GLIDE_TICKS;
                var sound=flipSound();
                if(sound!=null) playSound(sound,.3F,1F+random.nextFloat()*.3F);
            }
            work(Work.FLIP);setPhase(Math.round(Math.clamp(progress,0F,1F)*100));
        } else workDone(Work.FLIP);
    }
    @Override public boolean tucked() {var w=working();return w==Work.HIDE||w==Work.DIG;}
    @Override public void setHiding(BedRefugeGoal.Hiding hiding) {
        var w=working();
        // A display or a flip is a stronger statement than sitting still: the refuge goal never overwrites one.
        if(w==Work.FLIP||w==Work.DISPLAY||w==Work.PINCH) return;
        switch(hiding) {
            case BACK -> work(Work.BACK);
            case HIDE -> work(Work.HIDE);
            case DIG -> work(Work.DIG);
            case NONE -> workDone(Work.BACK,Work.HIDE,Work.DIG);
        }
    }
    @Override public boolean upAndAbout() {
        return upAndAbout(alarmed(),variant()==CrayfishVariant.GHOST||mind().awake(this)>.5);
    }
    /** Whether it is up and about, pure: never while alarmed (a hunted crayfish runs for cover, whatever the hour). */
    public static boolean upAndAbout(boolean alarmed,boolean awakeOrGhost) {return !alarmed&&awakeOrGhost;}
    /** Whether a hunter's alarm is still on at {@code tick}, pure. */
    public static boolean alarmed(int tick,int alarmUntil) {return tick<alarmUntil;}
    private boolean alarmed() {return alarmed(tickCount,alarmUntil);}
    @Override public boolean urgent() {return alarmed();}
    /** A hunter has started a chase on it: alarmed for {@link #ALARM} ticks. */
    @Override public void hunted(PathfinderMob hunter) {alarmUntil=tickCount+ALARM;}
    @Override public Predicate<BlockState> refuge() {return state->state.is(CrayfishContent.REFUGE);}

    /** The claws-up display, said as it starts (once per display, a transition and not a state). */
    @Override public void setDisplaying(boolean show) {
        if(show&&!displaying) {
            displaying=true;
            var w=working();
            if(w!=Work.FLIP) work(Work.DISPLAY);
            var sound=clickSound();
            if(sound!=null&&!level().isClientSide()) playSound(sound,.3F,1.8F);
        } else if(!show&&displaying) {
            displaying=false;displayTicks=0;
            workDone(Work.DISPLAY,Work.PINCH);
        }
    }
    @Override public boolean displaying() {return displaying;}
    @Override public void setBurrowing(float amount) {
        if(Math.abs(entityData.get(BURROW)-amount)>.01F) entityData.set(BURROW,amount);
    }
    @Override public float burrowed() {return entityData.get(BURROW);}
    /** The soft beds a crayfish digs into: mud, clay, dirt, sand and gravel. */
    @Override public boolean canBurrowInto(BlockState state) {return CrayfishContent.diggable(state);}
    @Override public BlockPos kept() {return kept;}
    @Override public void keep(BlockPos pos) {kept=pos;}

    /** Whether flipping is an answer: in the water, not spent, and not tucked away. */
    public boolean couldFlip() {return isInWater()&&!tucked()&&(flip==null||!flip.spent());}

    /** The pinch rule, pure: only a PLAYER, never in Peaceful, never while the animal could flip instead, only inside
     *  {@link #CORNERED}, only after {@link #PINCH_AFTER} ticks of displaying at it, and {@link #PINCH_REST} apart. */
    public static boolean mayPinch(boolean player,boolean peaceful,boolean couldFlip,double distance,int displayedFor,int sincePinch) {
        return player&&!peaceful&&!couldFlip&&distance<=CORNERED&&displayedFor>=PINCH_AFTER&&sincePinch>=PINCH_REST;
    }

    // ---------------------------------------------------------------- Prey (2.6)

    @Override public boolean takeableBy(PathfinderMob hunter) {
        return takeable(isAlive(),isPassenger(),hidden(working(),burrowed()))
                &&!(hunter instanceof MobBehaviour.Picky picky&&picky.refuses(this));
    }
    /** The take rule, pure: alive, not already carried off, and not hidden (a hidden one is out of reach). */
    public static boolean takeable(boolean alive,boolean passenger,boolean hidden) {return alive&&!passenger&&!hidden;}
    /** Hidden, pure: sitting in a refuge (HIDE), or dug in to at least {@link #DUG} of a block (a finished dig is .6). */
    public static boolean hidden(Work work,float burrowed) {return work==Work.HIDE||burrowed>=DUG;}

    /** Whether it can fight a hunter off at all, pure: in the water, not hidden, and awake or alarmed. */
    public static boolean exposed(boolean inWater,boolean hidden,boolean awakeOrGhost,boolean alarmed) {
        return inWater&&!hidden&&(awakeOrGhost||alarmed);
    }
    /** The fight-off rule, pure: exposed, and the roll under {@link #RESIST} (or {@link #RESIST_CORNERED} when it is
     *  displaying or spent, because it cannot run). */
    public static boolean resists(boolean exposed,boolean displayingOrSpent,float roll) {
        return exposed&&roll<(displayingOrSpent?RESIST_CORNERED:RESIST);
    }
    /** At the take: it pinches the hunter off. Hurts it (the 1 point of {@link #ATTACK_DAMAGE}), shows the PINCH, clicks,
     *  and is free to flip away at once. Server only; Peaceful does not gate it (mob against mob). */
    @Override public boolean resists(PathfinderMob hunter) {
        if(!(level() instanceof ServerLevel server)) return false;
        boolean awakeOrGhost=variant()==CrayfishVariant.GHOST||mind().awake(this)>.5;
        boolean exposed=exposed(isInWater(),hidden(working(),burrowed()),awakeOrGhost,alarmed());
        if(!resists(exposed,displaying||flip!=null&&flip.spent(),random.nextFloat())) return false;
        doHurtTarget(server,hunter);
        pinchLeft=PINCH_TICKS;sincePinch=0;
        work(Work.PINCH);
        var sound=clickSound();
        if(sound!=null) playSound(sound,.3F,1.8F);
        if(flip!=null) flip.budget().free(tickCount);
        return true;
    }
    @Override public net.minecraft.world.item.Item shellBits() {return CrayfishContent.RAW_CRAYFISH;}
    @Override public float worth() {return .20F;}

    // ---------------------------------------------------------------- the walk and the day

    /** The walk along the bed: the isopod's push and weight, with a lighter drag for the few ticks after a flip. */
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        moveRelative((float)SwimControl.FLOOR_GRIP,input);
        move(net.minecraft.world.entity.MoverType.SELF,getDeltaMovement());
        var v=getDeltaMovement();
        double up=horizontalCollision?.12:v.y*.8-SwimControl.FLOOR_WEIGHT;
        double drag=glide>0?GLIDE_DRAG:WALK_DRAG;
        setDeltaMovement(v.x*drag,up,v.z*drag);
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(glide>0) glide--;
        // Out of water two minutes, then it dries.
        if(isInWater()) dry=0;
        else if(++dry>DRY_MOST&&dry%DRY_HURT_EVERY==0&&level() instanceof ServerLevel server) hurtServer(server,damageSources().dryOut(),1F);
        // The pinch.
        sincePinch++;
        if(pinchLeft>0) {
            if(--pinchLeft==0) work(displaying?Work.DISPLAY:Work.IDLE);
        } else if(working()==Work.DISPLAY&&++displayTicks>=PINCH_AFTER&&level() instanceof ServerLevel server) {
            Player target=server.getNearestPlayer(this,CORNERED);
            if(target!=null&&!target.isSpectator()&&!target.isCreative()
                    &&mayPinch(true,server.getDifficulty()==Difficulty.PEACEFUL,couldFlip(),target.distanceTo(this),displayTicks,sincePinch)) {
                doHurtTarget(server,target);
                pinchLeft=PINCH_TICKS;sincePinch=0;
                work(Work.PINCH);
            }
        }
    }
    /** The client eases every part of the render contract, so nothing the model draws snaps. */
    private void ease() {
        flipO=flip01;displayO=display;hideO=hide;burrowO=burrow;forageO=forage;pinchO=pinch;
        var w=working();
        flip01=w==Work.FLIP?phase()/100F:approach(flip01,0,.2F);
        display=approach(display,w==Work.DISPLAY||w==Work.PINCH?1:0,.14F);
        hide=approach(hide,w==Work.HIDE||w==Work.DIG?1:0,.08F);
        burrow=approach(burrow,burrowed(),.06F);
        forage=approach(forage,w==Work.FORAGE||w==Work.EAT?1:0,.12F);
        rakeTicksO=rakeTicks;
        if(w==Work.FORAGE) rakeTicks=Math.min(CrayfishRake.LENGTH,rakeTicks+1);
        else if(forage==0||w==Work.EAT) rakeTicks=0;
        pinch=approach(pinch,w==Work.PINCH?1:0,.5F);
    }
    private static float approach(float value,float target,float rate) {return value+Math.clamp(target-value,-rate,rate);}

    // ---------------------------------------------------------------- the small goals only this animal has

    /** The bait rule, pure: a bait has room while fewer than {@link #BAIT_SEATS} crayfish are already eating at it. */
    public static boolean seatFree(int eatingAtIt) {return eatingAtIt<BAIT_SEATS;}

    // A claw display temporarily replaces Work.EAT without giving up the feeding spot.
    private boolean atBait;

    /** 2.7, how a player gathers them. At night a crayfish within {@link #BAIT_LOOK} of an item in the bait tag lying in
     *  water walks to it and eats for {@link #BAIT_EAT} ticks; then the stack shrinks by one and that crayfish rests
     *  {@link #BAIT_REST}. Up to {@link #BAIT_SEATS} gather at one bait; two at it may show claws at each other. */
    private final class BaitGoal extends Goal {
        private ItemEntity bait;
        private int next=100,eating,giveUp,displayLeft,repath;
        BaitGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private int eatingAt(ItemEntity item) {
            return level().getEntitiesOfClass(Crayfish.class,item.getBoundingBox().inflate(1.5,1,1.5),
                    c->c!=Crayfish.this&&c.isAlive()&&c.atBait).size();
        }
        private boolean inReach() {
            return Math.abs(bait.getY()-getY())<=1&&Math.hypot(bait.getX()-getX(),bait.getZ()-getZ())<=.8;
        }
        @Override public boolean canUse() {
            if(tickCount<next||!isInWater()||!upAndAbout()||working()!=Work.IDLE||level().isClientSide()) return false;
            next=tickCount+BAIT_SCAN;
            bait=level().getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(BAIT_LOOK,2,BAIT_LOOK),
                    e->e.isAlive()&&e.isInWater()&&e.getItem().is(CrayfishContent.BAIT)&&seatFree(eatingAt(e)))
                    .stream().min(java.util.Comparator.comparingDouble(e->e.distanceToSqr(Crayfish.this))).orElse(null);
            return bait!=null;
        }
        @Override public boolean canContinueToUse() {
            return giveUp>0&&isAlive()&&bait!=null&&bait.isAlive()&&bait.level()==level()&&bait.isInWater()
                    &&bait.getItem().is(CrayfishContent.BAIT)&&isInWater()&&upAndAbout()&&(eating==0||inReach());
        }
        @Override public void start() {
            eating=0;displayLeft=0;giveUp=300;repath=BAIT_REPATH;
            getNavigation().moveTo(bait.getX(),bait.getY(),bait.getZ(),.8);
        }
        @Override public void tick() {
            if(!canContinueToUse()) return;
            giveUp--;
            getLookControl().setLookAt(bait);
            if(eating==0) {
                if(!inReach()) {
                    // Re-path at most every BAIT_REPATH ticks: a bait floating over a deep bed or behind an obstacle gives a
                    // path that ends at once, and A* every tick for 300 ticks is the cost this timer removes.
                    if(--repath<=0&&getNavigation().isDone()) {
                        repath=BAIT_REPATH;
                        getNavigation().moveTo(bait.getX(),bait.getY(),bait.getZ(),.8);
                    }
                    return;
                }
                if(!seatFree(eatingAt(bait))) {giveUp=0;return;}
                getNavigation().stop();atBait=true;work(Work.EAT);
            }
            eating++;
            if(eating%25==0) {
                var crunch=crunchSound();
                if(crunch!=null) playSound(crunch,.2F,1.6F+random.nextFloat()*.3F);
            }
            // Two that meet at the bait show claws at each other for a moment.
            if(displayLeft>0) {
                if(--displayLeft==0) {setDisplaying(false);work(Work.EAT);}
            } else if(eating%10==0&&random.nextInt(8)==0&&!level().getEntitiesOfClass(Crayfish.class,
                    getBoundingBox().inflate(.9),c->c!=Crayfish.this&&c.working()==Work.EAT).isEmpty()) {
                displayLeft=BAIT_DISPLAY;setDisplaying(true);
            }
            if(eating>=BAIT_EAT) {
                if(bait.hasPickUpDelay()) {giveUp=0;return;}
                var stack=bait.getItem();
                if(stack.getCount()==1) bait.discard();
                else bait.setItem(stack.copyWithCount(stack.getCount()-1));
                next=tickCount+BAIT_REST;
                bait=null;
            }
        }
        @Override public void stop() {
            atBait=false;
            if(displaying) setDisplaying(false);
            workDone(Work.EAT);
            if(next<tickCount+BAIT_SCAN) next=tickCount+BAIT_SCAN+(eating>0?0:100);
            bait=null;eating=0;displayLeft=0;giveUp=0;
            getNavigation().stop();
        }
    }
    /** Night: every three to six seconds it stops and picks at the bed for 40 ticks, claws to the mouth in turn. */
    private final class ForageBoutGoal extends Goal {
        private final CrayfishRake rake=new CrayfishRake();
        ForageBoutGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        private boolean settled() {
            return onGround()&&isInWater()&&!isPassenger()&&isAlive()&&hurtTime==0&&upAndAbout();
        }
        @Override public boolean canUse() {return rake.ready(tickCount)&&settled()&&working()==Work.IDLE;}
        @Override public boolean canContinueToUse() {return rake.active()&&settled()&&working()==Work.FORAGE;}
        @Override public void start() {
            rake.begin(tickCount,random.nextInt(61));
            getNavigation().stop();
            work(Work.FORAGE);
        }
        @Override public void tick() {
            // The selector can tick running goals between its continuation checks.
            boolean proceed=canContinueToUse();
            int side=rake.stroke(proceed);
            if(!proceed) workDone(Work.FORAGE);
            if(side==0||!(level() instanceof ServerLevel server)) return;
            Vec3 point=CrayfishRake.contact(position(),yBodyRot,side);
            var bed=CrayfishRake.bed(server,point,Crayfish.this::canBurrowInto);
            if(bed!=null) {
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,bed),
                        point.x,point.y,point.z,2,.03,.01,.03,.012);
            }
        }
        @Override public void stop() {rake.cancel();workDone(Work.FORAGE);}
    }
    /** Night: a slow walk to a cell of the bed a few blocks off (a random water position in mid-column is no destination
     *  for a walker). */
    private final class BedStrollGoal extends Goal {
        private int next;
        BedStrollGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(!isInWater()||!upAndAbout()||tickCount<next||working()!=Work.IDLE) return false;
            next=tickCount+30+random.nextInt(60);
            for(int tries=0;tries<6;tries++) {
                int x=blockPosition().getX()+random.nextInt(13)-6,z=blockPosition().getZ()+random.nextInt(13)-6;
                for(int dy=2;dy>=-3;dy--) {
                    var pos=new BlockPos(x,blockPosition().getY()+dy,z);
                    if(BedRefugeGoal.bedCell(level(),pos)&&getNavigation().moveTo(x+.5,pos.getY(),z+.5,.6)) return true;
                }
            }
            return false;
        }
        @Override public boolean canContinueToUse() {return !getNavigation().isDone()&&upAndAbout();}
        @Override public void stop() {getNavigation().stop();}
    }
    /** On land with no one near it still goes for water; it dries out in two minutes. */
    private final class ToWaterGoal extends Goal {
        private BlockPos water;private int next;
        ToWaterGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(isInWater()||!onGround()||tickCount<next) return false;
            next=tickCount+MobBehaviour.SEARCH_EVERY;
            water=MobBehaviour.nearestWater(level(),blockPosition(),WATER_REACH,2,1);
            return water!=null;
        }
        @Override public boolean canContinueToUse() {return water!=null&&!isInWater()&&!getNavigation().isDone();}
        @Override public void start() {getNavigation().moveTo(water.getX()+.5,water.getY(),water.getZ()+.5,1.0);}
        @Override public void stop() {water=null;}
    }

    // ---------------------------------------------------------------- where it lives

    /** 2.3.1. Where a crayfish may be PLACED: a spawn egg, a command and a bucket anywhere; everything else (the stock)
     *  in {@link MobSpawns#inCrayfishWater} -- water over a bed of the {@code crayfish_beds} tag, slower than a rapid, in a
     *  column the model passes -- or still fresh cave water over a solid bed (the GHOST form). */
    public static boolean checkSpawnRules(EntityType<Crayfish> type,LevelAccessor level,EntitySpawnReason reason,
            BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND||reason==EntitySpawnReason.BUCKET) return true;
        return MobSpawns.inCrayfishWater(level,pos)||MobSpawns.inCrayfishCaveWater(level,pos);
    }
    /** The colour is rolled once, from the habitat at the spot ({@link MobSpawns#crayfishHabitatAt}: the model's, CAVE in
     *  cave water), unless it was already set (a bucket carries its own). */
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData group) {
        if(reason!=EntitySpawnReason.BUCKET) {
            var habitat=MobSpawns.crayfishHabitatAt(level,blockPosition());
            // Vanilla rivers can run underground, but have no planet column to classify cave water.
            if(MobSpawns.planet(level)==null&&!level.canSeeSkyFromBelowWater(blockPosition())
                    &&getY()<level.getSeaLevel()-5) habitat=CrayfishVariant.Habitat.CAVE;
            setVariant(CrayfishVariant.pick(habitat,random));
        }
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        return super.finalizeSpawn(level,difficulty,reason,group);
    }

    // ---------------------------------------------------------------- the bucket (CRAYFISH 2.7)

    @Override public boolean fromBucket() {return fromBucket;}
    @Override public void setFromBucket(boolean value) {fromBucket=value;}
    /** One that was bucketed is the player's and stays (2.7): the same rule a fish in a bucket follows. */
    @Override public boolean requiresCustomPersistence() {return fromBucket||super.requiresCustomPersistence();}

    /** ABUNDANCE 2.5: the nearest player farther than this removes it at once (WATER_AMBIENT's old distance; MISC's own is 128). */
    public static final int FAR_GONE=64;
    /** Whether a player at squared distance {@code distSq} is far enough for the crayfish to go at once: beyond {@link #FAR_GONE}. */
    public static boolean farGone(double distSq) {return distSq>(double)FAR_GONE*FAR_GONE;}
    /** MISC removes beyond 128 blocks; a crayfish keeps the 64 it had as WATER_AMBIENT, so left-behind crayfish do not linger
     *  over four times the area. A persistent one (named, bucketed) is untouched, as is the random 32-block band: both are
     *  {@code Mob.checkDespawn}'s own. */
    @Override public void checkDespawn() {
        if(!level().isClientSide()&&!isPersistenceRequired()&&!requiresCustomPersistence()) {
            var player=level().getNearestPlayer(this,-1.0);
            if(player!=null) {
                double distSq=player.distanceToSqr(this);
                if(farGone(distSq)&&removeWhenFarAway(distSq)) {discard();return;}
            }
        }
        super.checkDespawn();
    }
    /** A water bucket picks it up (the bucket check comes first, so feeding and the rest of {@code mobInteract} are as before). */
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        return Bucketable.bucketMobPickup(player,hand,this).orElse(super.mobInteract(player,hand));
    }
    @Override public void saveToBucketTag(ItemStack stack) {
        Bucketable.saveDefaultDataToBucketTag(this,stack);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA,stack,tag->writeVariant(tag,variant()));
    }
    @Override public void loadFromBucketTag(CompoundTag tag) {
        Bucketable.loadDefaultDataFromBucketTag(this,tag);
        setVariant(readVariant(tag));
    }
    /** The bucket's one extra field, by NAME like the save (an enum reorder cannot recolour a bucket). */
    static void writeVariant(CompoundTag tag,CrayfishVariant variant) {tag.putString("Variant",variant.name());}
    static CrayfishVariant readVariant(CompoundTag tag) {return CrayfishVariant.byName(tag.getStringOr("Variant","OLIVE"));}
    @Override public ItemStack getBucketItemStack() {return new ItemStack(CrayfishContent.BUCKET_OF_CRAYFISH);}
    @Override public SoundEvent getPickupSound() {return SoundEvents.BUCKET_FILL_FISH;}

    // ---------------------------------------------------------------- the voices (CRAYFISH 2.9): quiet, from transitions

    /** Claws up, once per display. */
    protected SoundEvent clickSound() {return AtmosphereContent.voice("crayfish","click");}
    /** A small water snap per flip. */
    protected SoundEvent flipSound() {return AtmosphereContent.voice("crayfish","flip");}
    /** Chitin ticks on gravel, ON LAND only (the override below skips it in water). */
    protected SoundEvent stepSound() {return AtmosphereContent.voice("crayfish","step");}
    /** The otter eating one (and a crayfish at its bait). */
    @Override public SoundEvent crunchSound() {return AtmosphereContent.voice("crayfish","crunch");}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return AtmosphereContent.voice("crayfish","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("crayfish","death");}
    /** No ambient sound: no loops, no idle noise. */
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected float getSoundVolume() {return .3F;}
    @Override public float getVoicePitch() {return super.getVoicePitch()*1.8F;}
    @Override protected void playStepSound(BlockPos pos,BlockState state) {
        var sound=stepSound();
        if(sound!=null&&!isInWater()) playSound(sound,.08F,1F+random.nextFloat()*.3F);
    }

    // ---------------------------------------------------------------- saving

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putString("Variant",variant().name());
        output.putBoolean("FromBucket",fromBucket);
        mind().save(output);
        if(kept!=null) {output.putInt("RefugeX",kept.getX());output.putInt("RefugeY",kept.getY());output.putInt("RefugeZ",kept.getZ());}
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setVariant(CrayfishVariant.byName(input.getStringOr("Variant","OLIVE")));
        fromBucket=input.getBooleanOr("FromBucket",false);
        mind().load(input);
        if(input.getIntOr("RefugeY",Integer.MIN_VALUE)!=Integer.MIN_VALUE)
            kept=new BlockPos(input.getIntOr("RefugeX",0),input.getIntOr("RefugeY",0),input.getIntOr("RefugeZ",0));
    }
}
