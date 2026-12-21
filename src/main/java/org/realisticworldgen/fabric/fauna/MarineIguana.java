package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RedSeaweedBlock;
import org.realisticworldgen.fabric.RiverOtter;
import org.realisticworldgen.fabric.mob.BaskGoal;
import org.realisticworldgen.fabric.mob.BreathGoal;
import org.realisticworldgen.fabric.mob.DiveForageGoal;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.SwimControl;
import org.realisticworldgen.fabric.mob.TakeToWaterGoal;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.WaryGoal;

import java.util.UUID;

/** BIG FAUNA BF-B10 (1.11, 2.5). THE MARINE IGUANA: a squat black lizard that basks in a heap on dark stone by the sea, dives at midday to
 *  graze the weed on the bottom, and comes back cold to bask again.
 *
 *  <h2>What it does</h2>
 *  <ul>
 *  <li>BASKS ({@link IguanaBaskGoal}): by day, fed, it lies flat on basalt, blackstone, tuff, obsidian or stone, one iguana to a block
 *      ({@link IguanaBaskGoal#CLAIM}, capacity 1) so a heap touches and never shares. After a dive it is cold and lies twice as long.</li>
 *  <li>GRAZES ({@link DiveForageGoal}, {@link BreathGoal}): hungry at midday ({@link #forages}) it goes to the water, down to seagrass,
 *      kelp or seaweed in reach, clings and grazes, and is up again in 20 to 40 seconds. The floor and the weed are left as they were:
 *      it takes a bite and the mind is fed, no block changes. Two iguanas at most work one floor cell ({@link #FLOOR_CLAIM}).</li>
 *  <li>FREEZES and SLIPS INTO THE WATER (the mind's {@code FREEZE} style, {@link Minds#TO_WATER}): a person within about a dozen blocks
 *      is watched with a freeze, then close up it slides into the sea.</li>
 *  <li>SNEEZES: a basking iguana near a player now and then sneezes a puff of salt (a client particle, entity event
 *      {@link #SNEEZE_EVENT}).</li>
 *  <li>SEXES: a male is the type's median (1.0 m), a female {@link #FEMALE_SCALE} of that; a hatchling is its own small box. The sex is
 *      decided at spawn and at birth, the scale applied when it is grown.</li>
 *  </ul>
 *  The render contract is {@link #work()}, {@link #male()}, {@link #individual()} and the hatchling flag; the client reads them in
 *  {@code MarineIguanaRenderState}. */
public final class MarineIguana extends Animal implements Mind.Holder,BreathGoal.Diver,IguanaBaskGoal.Basker,DiveForageGoal.Forager<BlockPos> {
    /** Every state the server decides (walk and trot are read from the speed on the client). */
    public enum Work {IDLE,BASK,SWIM,CLING_GRAZE,SNEEZE,FREEZE}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(MarineIguana.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(MarineIguana.class,EntityDataSerializers.BOOLEAN);

    /** Hitbox (1.0, Z3 low body): .45 x .2, a hatchling .35 of it. */
    public static final float WIDE=.45F,TALL=.2F,EYES=.15F,HATCHLING=.35F;
    public static final double HEALTH=8,SPEED=.20,SWIM_TOP=.24;
    /** The male is the median (1.0 m); the female is smaller. */
    public static final double MALE_SCALE=1.0,FEMALE_SCALE=.85,MALES=.5;
    /** The air it carries (a dive of 20 to 40 s is well inside it) and refills. */
    public static final int MAX_AIR=1800,AIR_REFILL=40;

    // ---- the day: the midday dive and the bask around it
    /** The midday window in day ticks (0 sunrise, 6000 noon): 4500 to 8500. */
    public static final int FORAGE_FROM_TICK=4500,FORAGE_TO_TICK=8500;
    /** The hunger (0 to 1) from which it dives at midday. */
    public static final float FORAGE_HUNGER=.35F;
    /** Its sun: day ticks it will lie out in (the lizard's own, {@code BaskGoal.Rules.lizard}). */
    public static final int SUN_FROM=500,SUN_TO=11500;
    /** A bask lasts 30 to 90 s; after a dive, being cold, twice as long. */
    public static final int BASK_MIN=600,BASK_MAX=1800,COLD_FACTOR=2;
    // ---- the dive
    /** The ticks it works the weed, rolled per iguana (the dive as a whole, down and up, comes to 20 to 40 s) and the budget the breath
     *  goal brings it up by (20 s to 40 s). */
    public static final int WORK_MIN=340,WORK_MAX=700,DIVE_MIN=400,DIVE_MAX=800;
    /** How far out, how many columns and how deep the dive looks for weed. */
    public static final double LOOK=6;
    public static final int TRIES=4,DEEPEST=7;
    /** A bite is this share of a meal. */
    public static final float BITE=.45F;
    /** BF claim kind of the floor cell it grazes (BfClaimKindsTests lists it) and how many may graze one cell. */
    public static final byte FLOOR_CLAIM=81;
    public static final int FLOOR_CAPACITY=2;
    // ---- the sneeze
    /** Entity event for the salt puff, how long the sneeze state shows, how near a player must be, and the wait between two sneezes. */
    public static final byte SNEEZE_EVENT=101;
    public static final int SNEEZE_TICKS=14,SNEEZE_PLAYER=14,SNEEZE_WAIT_MIN=160,SNEEZE_WAIT_MAX=420;
    /** The longest a stop in the sun runs between two looks for a player, ticks. */
    public static final int LOOK_EVERY=20;

    private Mind mind;
    private IguanaBaskGoal bask;
    private DiveForageGoal<BlockPos> dive;
    private boolean basking,diving,breathing,chilled,dived;
    private int underSince,diveBudget,sneezeLeft,sneezeWait,playerLook,pendingAt;
    private BlockPos pendingFloor;
    /** The tick (of {@link #tickCount}) the sneeze event reached this side: the render's clock for the head toss, which the 14-tick Work state alone cannot give. */
    private int sneezeFrom=-1000;

    public MarineIguana(EntityType<? extends MarineIguana> type,Level level) {
        super(type,level);
        // A scuttle on land and a real swim in the water.
        moveControl=SwimControl.amphibious(this,85,12,SwimControl.factor(SWIM_TOP,SPEED));
        lookControl=new SwimControl.Look(this,10);
        setPathfindingMalus(PathType.WATER,0F);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,HEALTH)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.FOLLOW_RANGE,16);
    }
    @Override protected PathNavigation createNavigation(Level level) {return new AmphibiousPathNavigation(this,level);}

    /** The goal of this type the animal runs, or null (a seam for tests and the behaviour harness; the selector itself is protected). */
    @SuppressWarnings("unchecked")
    public <G extends Goal> G goal(Class<G> type) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())) return (G)wrapped.getGoal();
        return null;
    }
    /** How many goals it runs, the mind's included (a test holds the card's ceiling of ten of its own). */
    public int goalCount() {return goalSelector.getAvailableGoals().size();}

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.MARINE_IGUANA,random);return mind;}

    /** Nine goals of its own beside the mind's three: breath, the fright (freeze, then the sea), the dive to the weed, the bask, the way back to
     *  the sea, a stroll on the rock, a swim and a look round. */
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new BreathGoal(this,this,1.0));
        Minds.wire(this,mind(),goalSelector).wary(1,1.3,Minds.TO_WATER);
        // Rolled here, not in the constructor: a Mob registers its goals from inside super(), before this class's fields are set.
        dive=new Graze();
        goalSelector.addGoal(3,dive);
        bask=new IguanaBaskGoal(this,this,1.0,12,this::wantsBask,this::baskLength);
        goalSelector.addGoal(4,bask);
        goalSelector.addGoal(5,new TakeToWaterGoal(this,1.0,this::wantsSea));
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.7,.01F));
        goalSelector.addGoal(7,new RandomSwimmingGoal(this,.8,60) {
            @Override public boolean canUse() {return isInWater()&&!wantsSea()&&super.canUse();}
        });
        goalSelector.addGoal(8,new RandomLookAroundGoal(this));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)0);
        data.define(MALE,false);
    }

    // ---------------------------------------------------------------- the render contract

    public Work work() {
        int i=entityData.get(WORK);
        return Work.values()[Math.clamp(i,0,Work.values().length-1)];
    }
    /** 0 to 1 through the sneeze's {@link #SNEEZE_TICKS} (the partial tick eased in), 0 when none runs: what the model's head toss reads. */
    public float sneezeProgress(float partialTicks) {
        float done=tickCount-sneezeFrom+Math.max(0F,Math.min(1F,partialTicks));
        return done<0F||done>=SNEEZE_TICKS?0F:done/SNEEZE_TICKS;
    }
    /** Whether it is a male (the breeding male is a skin: red and teal in season). */
    public boolean male() {return entityData.get(MALE);}
    /** A hatchling. */
    public boolean hatchling() {return isBaby();}
    /** 0 to 1 from the UUID: puts the head bob, the blink and the tail wave out of step with the next iguana. */
    public float individual() {return individual(getUUID());}
    /** The unique id's individual, for a test that wants it without a level. */
    public static float individual(UUID id) {return (id.getLeastSignificantBits()&0xFFFF)/65535F;}

    // ---------------------------------------------------------------- the day (pure cores below)

    /** Pure: whether the clock is in the midday window. */
    public static boolean forageTime(long clock) {
        long t=Math.floorMod(clock,24000L);
        return t>=FORAGE_FROM_TICK&&t<FORAGE_TO_TICK;
    }
    /** Pure: whether it dives at this clock and this hunger. */
    public static boolean forages(long clock,float hunger) {return forageTime(clock)&&hunger>=FORAGE_HUNGER;}
    /** Pure: the ticks it works the weed, one roll per iguana. */
    public static int workTicks(RandomSource random) {return WORK_MIN+random.nextInt(WORK_MAX-WORK_MIN+1);}
    /** Pure: the budget the breath goal brings a dive up by. */
    public static int diveBudget(RandomSource random) {return DIVE_MIN+random.nextInt(DIVE_MAX-DIVE_MIN+1);}
    /** Pure: how long a bask lasts, cold or not. */
    public static int baskLength(RandomSource random,boolean cold) {
        return (BASK_MIN+random.nextInt(BASK_MAX-BASK_MIN+1))*(cold?COLD_FACTOR:1);
    }
    /** Pure: the scale of a grown iguana of this sex; a hatchling is 1 (its hitbox is the small one). */
    public static double buildScale(boolean male,boolean hatchling) {return hatchling?1:male?MALE_SCALE:FEMALE_SCALE;}
    /** Pure: weed an iguana grazes: seagrass, kelp, or the mod's red seaweed. */
    public static boolean algae(BlockState state) {
        return state.is(Blocks.SEAGRASS)||state.is(Blocks.TALL_SEAGRASS)||state.is(Blocks.KELP)||state.is(Blocks.KELP_PLANT)
                ||state.getBlock() instanceof RedSeaweedBlock;
    }

    private boolean midday() {return forages(level().getDefaultClockTime(),mind().hunger());}
    boolean wantsSea() {return !level().isClientSide()&&midday();}
    boolean wantsBask() {
        var level=level();
        if(!BaskGoal.sunUp(level.getDefaultClockTime(),level.isRainingAt(blockPosition()),SUN_FROM,SUN_TO)) return false;
        return !midday();
    }
    int baskLength() {
        int ticks=baskLength(random,chilled);
        chilled=false;
        return ticks;
    }

    // ---------------------------------------------------------------- the bask

    @Override public void bask(boolean on) {basking=on;}
    /** Whether it is lying out on the stone. */
    public boolean basking() {return basking;}
    /** Whether its next bask is the long one of a body that has been in the water. */
    public boolean chilled() {return chilled;}

    // ---------------------------------------------------------------- the dive and the breath

    @Override public int underSince() {return diving?underSince:-1;}
    @Override public int diveBudget() {return diveBudget;}
    @Override public boolean hunting() {return false;}
    @Override public void holdSurface(boolean hold) {breathing=hold;}
    @Override public int getMaxAirSupply() {return MAX_AIR;}
    @Override protected int increaseAirSupply(int air) {return Math.min(getMaxAirSupply(),air+AIR_REFILL);}
    @Override public boolean canBreatheUnderwater() {return false;}
    /** The otter's swim (neutral under water, a surface hold only while it breathes). */
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        SwimControl.swimUnderRoof(this,input,0);
        if(!breathing) return;
        double top=SwimControl.surfaceAbove(this,RiverOtter.SURFACE_REACH);
        if(Double.isNaN(top)) return;
        var v=getDeltaMovement();
        setDeltaMovement(v.x,RiverOtter.holdVelocity(v.y,getY(),RiverOtter.holdTarget(top,getEyeHeight())),v.z);
    }

    /** Approach with the ordinary swim. Fold out the legs only once the feet actually reach the weed. */
    private final class Graze extends DiveForageGoal<BlockPos> {
        private int worked;
        Graze() {super(MarineIguana.this,MarineIguana.this,.9,LOOK,TRIES,DEEPEST,workTicks(random));}
        @Override public void start() {worked=0;super.start();}
        @Override public void tick() {
            if((stage()==Stage.DOWN||stage()==Stage.WORK)&&!canGraze()) {
                surfaceEmpty();
                releaseFloor();
            }
            super.tick();
            if(stage()!=Stage.WORK) return;
            if(worked++%20==0&&!keepPatch(pendingFloor)) {
                getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);
                surfaceEmpty();
                releaseFloor();
                return;
            }
            var grip=IguanaForage.grip(pendingFloor,position(),getDeltaMovement());
            if(grip==null) return;
            getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);
            setDeltaMovement(grip);
        }
    }
    private boolean canGraze() {
        return isAlive()&&isInWater()&&!isPassenger()&&!breathing&&hurtTime==0&&!isInLove();
    }
    private boolean keepPatch(BlockPos floor) {
        return floor!=null&&floor.equals(pendingFloor)&&IguanaForage.keep(level(),floor,
                Spots.Claims.of(level()),getUUID(),level().getGameTime());
    }

    // DiveForageGoal.Forager: weed on the bottom; the floor and the weed are left as they were.
    @Override public boolean hungry() {return midday()&&canGraze();}
    /** The weed on this floor, or null for none or for a floor two iguanas already work. Holds the claim of the cell it offers until the
     *  dive is over (a call that offers a cell the dive then does not take lets the last one go first). */
    @Override public BlockPos prey(ServerLevel level,BlockPos floor) {return offer(level,floor);}
    /** {@link #prey} on any level (a test calls it on the plain one). */
    BlockPos offer(Level level,BlockPos floor) {
        var plant=floor.above();
        if(!IguanaForage.rooted(level,floor)) return null;
        var claims=Spots.Claims.of(level);
        long now=level.getGameTime();
        if(pendingFloor!=null&&!pendingFloor.equals(floor)) claims.release(pendingFloor,FLOOR_CLAIM,getUUID());
        if(!claims.claim(floor,FLOOR_CLAIM,getUUID(),FLOOR_CAPACITY,now)) {pendingFloor=null;return null;}
        pendingFloor=floor.immutable();pendingAt=tickCount;
        return plant.immutable();
    }
    /** A bite: the mind is fed. No block is touched (the weed grows and the floor stays). */
    @Override public void take(ServerLevel level,BlockPos floor,BlockPos plant) {
        if(canGraze()&&floor.above().equals(plant)&&IguanaForage.planted(floor,position(),getDeltaMovement())&&keepPatch(floor))
            mind().ate(plant,BITE);
    }
    @Override public void stage(DiveForageGoal.Stage stage) {
        if(stage==DiveForageGoal.Stage.DOWN) dived=true;
        if(stage!=DiveForageGoal.Stage.NONE) return;
        releaseFloor();
        // A dive that was made ends cold: the next bask is a long one.
        if(dived) chilled=true;
        dived=false;
    }
    private void releaseFloor() {
        if(pendingFloor!=null) Spots.Claims.of(level()).release(pendingFloor,FLOOR_CLAIM,getUUID());
        pendingFloor=null;
    }
    @Override public double surface() {
        double top=SwimControl.surfaceAbove(this,8);
        return Double.isNaN(top)?getY()+1:top;
    }
    /** Where the dive has got to. */
    public DiveForageGoal.Stage diveStage() {return dive==null?DiveForageGoal.Stage.NONE:dive.stage();}

    // ---------------------------------------------------------------- the tick

    /** A dive starts the tick the eyes go under; it rolls its budget then. */
    void trackDive() {
        if(isUnderWater()) {
            if(!diving) {diving=true;underSince=tickCount;diveBudget=diveBudget(random);}
        } else diving=false;
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        trackDive();
        if(pendingFloor!=null) {
            if(diveStage()!=DiveForageGoal.Stage.WORK&&tickCount%20==0)
                Spots.Claims.of(level()).refresh(pendingFloor,FLOOR_CLAIM,getUUID(),level().getGameTime());
            // An offer the dive did not take frees itself a moment after it was made.
            if(diveStage()==DiveForageGoal.Stage.NONE&&tickCount-pendingAt>5) releaseFloor();
        }
        sneeze();
        Work next=decide();
        if(next==Work.FREEZE&&work()!=next&&!isUnderWater())BigFaunaCall.MARINE_IGUANA_HISS.say(this);
        entityData.set(WORK,(byte)next.ordinal());
    }
    /** A basking iguana near a player sneezes now and then: a salt puff (the event), shown for {@link #SNEEZE_TICKS}. Looks for a player at
     *  most every {@link #LOOK_EVERY} ticks and only while it lies out. */
    void sneeze() {
        if(sneezeLeft>0) {sneezeLeft--;return;}
        if(!basking) return;
        if(sneezeWait>0) {sneezeWait--;return;}
        if(--playerLook>0) return;
        playerLook=LOOK_EVERY;
        if(level().getNearestPlayer(this,SNEEZE_PLAYER)==null) return;
        sneezeLeft=SNEEZE_TICKS;
        sneezeWait=SNEEZE_WAIT_MIN+random.nextInt(SNEEZE_WAIT_MAX-SNEEZE_WAIT_MIN+1);
        level().broadcastEntityEvent(this,SNEEZE_EVENT);
        BigFaunaCall.MARINE_IGUANA_SNEEZE.say(this);
    }
    @Override public void handleEntityEvent(byte event) {
        if(event!=SNEEZE_EVENT) {super.handleEntityEvent(event);return;}
        sneezeFrom=tickCount;
        // The puff of salt at the nose, thrown ahead of it.
        double yaw=Math.toRadians(yBodyRot);
        double dx=-Math.sin(yaw),dz=Math.cos(yaw);
        for(int i=0;i<6;i++)
            level().addParticle(ParticleTypes.POOF,getX()+dx*.3,getY()+TALL*.8,getZ()+dz*.3,
                    dx*.05+(random.nextDouble()-.5)*.03,.02+random.nextDouble()*.02,dz*.05+(random.nextDouble()-.5)*.03);
    }
    /** The state the model draws, decided in one place so two can never both be true. */
    Work decide() {
        if(sneezeLeft>0) return Work.SNEEZE;
        if(freezing()) return Work.FREEZE;
        if(diveStage()==DiveForageGoal.Stage.WORK&&IguanaForage.planted(pendingFloor,position(),getDeltaMovement())) return Work.CLING_GRAZE;
        if(basking) return Work.BASK;
        if(isInWater()) return Work.SWIM;
        return Work.IDLE;
    }
    /** The fright goal is in its freeze stage: still, watching, before it slips into the water. */
    private boolean freezing() {
        for(var wrapped:goalSelector.getAvailableGoals())
            if(wrapped.getGoal() instanceof WaryGoal wary&&wrapped.isRunning()&&wary.stage()==WaryGoal.Stage.FREEZE) return true;
        return false;
    }

    // ---------------------------------------------------------------- spawning, breeding, dying

    /** R202. The coast rule ({@link MarineIguanaContent#lavaShoreColumn}): a dark warm shore with weed in reach. */
    public static boolean checkSpawnRules(EntityType<MarineIguana> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return MarineIguanaContent.onLavaShore(level,pos);
    }
    /** Decides the sex of a grown spawn (a hatchling's is decided when it is born and applied when it grows). */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                  SpawnGroupData data) {
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        entityData.set(MALE,random.nextDouble()<MALES);
        applyBuild();
        return out;
    }
    private void applyBuild() {
        var scale=getAttribute(Attributes.SCALE);
        if(scale!=null) scale.setBaseValue(buildScale(male(),isBaby()));
    }
    @Override protected void ageBoundaryReached() {
        super.ageBoundaryReached();
        if(!isBaby()) applyBuild();
    }
    @Override public boolean isFood(ItemStack stack) {
        return stack.is(Items.SEAGRASS)||stack.is(Items.KELP)||stack.is(Items.DRIED_KELP);
    }
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=MarineIguanaContent.MARINE_IGUANA.create(level,EntitySpawnReason.BREEDING);
        if(child!=null) child.entityData.set(MALE,random.nextBoolean());
        LandStock.inherit(this,other,child);
        return child;
    }
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Male",male());
        output.putBoolean("Chilled",chilled);
        mind().save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        entityData.set(MALE,input.getBooleanOr("Male",false));
        chilled=input.getBooleanOr("Chilled",false);
        mind().load(input);
        applyBuild();
    }

    @Override public boolean removeWhenFarAway(double distance) {return false;}
    @Override public boolean isPushable() {return isInWater();}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected boolean canAddPassenger(Entity passenger) {return false;}
    private static final EntityDimensions HATCHLING_BOX=EntityDimensions.scalable(WIDE*HATCHLING,TALL*HATCHLING).withEyeHeight(EYES*HATCHLING);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?HATCHLING_BOX:super.getDefaultDimensions(pose);}
}
