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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.DiveForageGoal;
import org.realisticworldgen.fabric.mob.FleeToWaterGoal;
import org.realisticworldgen.fabric.mob.GroomGoal;
import org.realisticworldgen.fabric.mob.HaulOutGoal;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.RaftGoal;
import org.realisticworldgen.fabric.mob.RefugeGoal;
import org.realisticworldgen.fabric.mob.ReturnToWaterGoal;
import org.realisticworldgen.fabric.mob.RideParentGoal;
import org.realisticworldgen.fabric.mob.SwimControl;
import org.realisticworldgen.fabric.mob.SwimMotion;
import org.realisticworldgen.planet.KelpForests;
import org.realisticworldgen.planet.SeaOtterRafts;

import java.util.UUID;

/** R296, FOURTH PASS. THE SEA OTTER OF THE KELP FORESTS, rebuilt as an animal driven by goals.
 *
 *  Reported from play: "sea otter is very bad it needs to be completely redone ... give them all behaviors too." The
 *  third pass was one private state machine on a water animal that could not have young; this is an {@link Animal}
 *  whose life is the shared goals of {@code fabric.mob} and a few of its own:
 *  <ul>
 *  <li>IT RAFTS ({@link RaftGoal}): at rest it drifts on its back with its kin, keeping a little space round itself and
 *      paddling back in when it has drifted out. Two resting adults may also settle side by side and reach
 *      for one another with their inside paws ({@link SeaOtterRaftGoal}).</li>
 *  <li>IT DIVES FOR FOOD ({@link DiveForageGoal}) when it is hungry: down to a floor worth working, where the floor says
 *      what it gets -- an URCHIN off the rock (the block comes away, and the bare rock it leaves may take kelp), a CLAM out
 *      of sand or gravel, a CRAB from under a stone, or a real crab that is down there -- and a flat STONE the first time it
 *      works a stony floor without one, which it keeps from then on in the loose skin under its arm.</li>
 *  <li>IT EATS ON ITS BACK ({@link SeaOtterGoals.Eat}): a clam is cracked against the stone laid on its chest, blow after
 *      blow, then eaten; an urchin or a crab is eaten out of its paws. The empty shell goes to the floor under the raft.</li>
 *  <li>IT GROOMS ({@link GroomGoal}): rubs its face, rolls right over in the water, works the fur of its chest.</li>
 *  <li>IT SLEEPS WRAPPED IN KELP ({@link SeaOtterGoals.KelpSleep}): at night it finds a stipe, rolls itself into the frond
 *      and sleeps moored there; with no kelp in reach it sleeps unwrapped and the current takes it.</li>
 *  <li>IT FEARS ORCAS ({@link RefugeGoal}): one that sees an orca warns the raft and they make for the shallows or a rock,
 *      and wait there until it has gone.</li>
 *  <li>A MOTHER CARRIES HER PUP ON HER CHEST ({@link RideParentGoal}): the pup rides her while she floats, grooms and
 *      sleeps; when she dives she leaves it floating -- moored in the kelp if there is kelp near -- and it climbs back on
 *      when she is up and has eaten.</li>
 *  <li>IT HAULS OUT onto a rock by day to rest ({@link HaulOutGoal}), wrings its coat out as it leaves the water, and goes
 *      back when it is done ({@link ReturnToWaterGoal}).</li>
 *  </ul>
 *  In the water it swims by {@link SwimControl} and floats by its own hold on the surface; ashore it walks, humping.
 *
 *  WHAT A CLIENT NEEDS IS SENT: what it is doing ({@link Act}), how far through it, what it holds, whether it has its
 *  stone, whether it is wrapped, and each blow. Everything the model draws is eased from those on the client, in
 *  {@link Look}, which is built with the animal on both sides -- nothing made in {@code registerGoals} is read there. */
public final class SeaOtter extends Animal implements MobBehaviour.Busy,MobBehaviour.Keeps,RideParentGoal.Carrier,
        RideParentGoal.Young,DiveForageGoal.Forager<SeaOtter.Prey>,RefugeGoal.Warned {
    /** What it is doing, as the client draws it. New values go on the END: the value is synced as an ordinal. */
    public enum Act {FLOAT,DIVE,FORAGE,RISE,CRACK,EAT,GROOM,WRAP,SLEEP,HAUL,SHAKE,ALARM}
    /** What it can bring up. New values go on the END: the value is synced as an ordinal. STARFISH and OCTOPUS (SF2-40) are
     *  eaten from the paws as an urchin is ({@link #drawn}): the model is frozen. */
    public enum Prey {
        NONE,CLAM,URCHIN,CRAB,STARFISH,OCTOPUS;
        /** The prop the frozen model draws for this prey, as an ordinal of the first four: an urchin for a starfish or an octopus. */
        public int drawn() {return this==STARFISH||this==OCTOPUS?URCHIN.ordinal():ordinal();}
    }
    /** How far, in blocks, from the floor block a starfish or octopus is still the floor's meal (SF2-40). */
    public static final double FLOOR_REACH=1.5;

    private static final EntityDataAccessor<Byte> ACT=SynchedEntityData.defineId(SeaOtter.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(SeaOtter.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PREY=SynchedEntityData.defineId(SeaOtter.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> STONE=SynchedEntityData.defineId(SeaOtter.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> WRAPPED=SynchedEntityData.defineId(SeaOtter.class,EntityDataSerializers.BOOLEAN);
    /** Counts up one a blow, so a client sees the blow land on the tick the knock is heard. */
    private static final EntityDataAccessor<Byte> BLOWS=SynchedEntityData.defineId(SeaOtter.class,EntityDataSerializers.BYTE);

    /** Append after existing accessors to retain the established sync layout. */
    private static final EntityDataAccessor<Byte> RAFT_SIDE=SynchedEntityData.defineId(SeaOtter.class,EntityDataSerializers.BYTE);

    /** Ticks a full belly lasts, and the spread between one otter's meal and the next so a raft does not dive as one. An
     *  otter eats a quarter of its weight a day: it is hungry most of the time it is awake. */
    public static final int FED=700,FED_SPREAD=500;
    /** Blocks out and down a dive looks for a floor worth working, the tries it makes, and ticks at the floor. */
    public static final double LOOK=7;
    public static final int LOOK_TRIES=5,DEEPEST=26,WORK_TICKS=40;
    /** Ticks of one blow to the next, and the blows one shell takes; ticks it eats for, by what it caught. */
    public static final int BLOW_EVERY=11,BLOWS_MIN=4,BLOWS_MAX=7,EAT_OPENED=45,EAT_URCHIN=90,EAT_CRAB=80,EAT_BITTEN=110;
    /** One shell in this many goes on the shoreward side, which walks the litter up the slope into wading water. */
    public static final int ASHORE=3;
    /** Ticks of wringing its coat out when it hauls out, and of winding the frond on. */
    public static final int SHAKE_TICKS=26,WRAP_TICKS=50;
    /** The most ticks it may hold prey whatever else happens -- the watchdog behind the rule that only the eating states
     *  hold anything. Reported from play once: a shell sat on the chest permanently. */
    public static final int CARRY_MAX=500;
    /** Blocks out it looks for kelp to sleep in, and to leave its pup moored in. */
    public static final int KELP_LOOK=8,PUP_KELP=4;
    /** How far under the surface its box floor rides when it floats: the waterline four texels up the model. */
    public static final double FLOAT_SINK=.25;
    /** Its top speed in the water at a goal's speed of one, blocks a tick (SwimControl): a steady paddle. */
    public static final double SWIM_TOP=.12,SPEED=.18;

    private Act work=Act.FLOAT;
    private int fed,carryFor,shakeTicks,blows;
    private int handMealUntil;
    SeaOtterRaftGoal raft;
    private boolean wasWet=true;
    private BlockPos haulSpot,stipe;
    private int pupLandingTicks;
    private UUID parent;
    private Entity warned;
    private int warnedUntil;
    /** Server only, and read only on the server: the haul-out goal, so the animal can say it is lying on its rock. */
    private HaulOutGoal haul;
    /** Both sides, built with the animal: what the model draws, eased. */
    private final Look look=new Look();

    @Override public boolean checkSpawnObstruction(net.minecraft.world.level.LevelReader level) {
        return org.realisticworldgen.fabric.mob.WaterSpawn.fits(this,level);
    }

    public SeaOtter(EntityType<? extends SeaOtter> type,Level level) {
        super(type,level);
        fed=FED/3+random.nextInt(FED_SPREAD);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER,0);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER_BORDER,0);
        moveControl=SwimControl.amphibious(this,60,10,SwimControl.factor(SWIM_TOP,SPEED));
        lookControl=new SwimControl.Look(this,10);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,14.0)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.FOLLOW_RANGE,20)
                .add(Attributes.STEP_HEIGHT,1.0);
    }
    @Override protected PathNavigation createNavigation(Level level) {return new AmphibiousPathNavigation(this,level);}

    @Override protected void registerGoals() {
        goalSelector.addGoal(1,new RefugeGoal(this,this,1.6,20,2,16,120,
                e->e instanceof Orca||e==getLastHurtByMob()&&tickCount-getLastHurtByMobTimestamp()<200));
        goalSelector.addGoal(2,new RideParentGoal(this,1.2,16));
        goalSelector.addGoal(2,new FleeToWaterGoal(this,1.3,6,12));
        goalSelector.addGoal(3,new BreedGoal(this,1.0));
        goalSelector.addGoal(4,new SeaOtterGoals.Eat(this));
        goalSelector.addGoal(5,new SeaOtterGoals.KelpSleep(this));
        goalSelector.addGoal(6,new DiveForageGoal<>(this,this,1.3,LOOK,LOOK_TRIES,DEEPEST,WORK_TICKS));
        haul=new HaulOutGoal(this,1.0,12,900,500) {
            @Override protected boolean wantsToHaulOut() {
                return level().isBrightOutside()&&!isBaby()&&fed>FED/2&&getPassengers().isEmpty();
            }
        };
        goalSelector.addGoal(7,haul);
        goalSelector.addGoal(7,new ReturnToWaterGoal(this,1.0,16,()->haul.hauledOut()));
        goalSelector.addGoal(8,new GroomGoal(this,this,70,140,420,this::canGroom) {
            // A pup boarding or leaving mustn't turn a stroke into a mid-roll, or vice versa.
            private Entity rider;
            @Override public void start() {rider=getFirstPassenger();super.start();}
            @Override public boolean canContinueToUse() {return rider==getFirstPassenger()&&super.canContinueToUse();}
            @Override public void stop() {rider=null;super.stop();}
        });
        raft=new SeaOtterRaftGoal(this);
        goalSelector.addGoal(9,raft);
        goalSelector.addGoal(10,new RaftGoal(this,.8,16,3,1.6,40,
                m->m instanceof SeaOtter o&&!o.isPassenger()&&!o.raft.paired()&&o.warnedOf()==null
                        &&o.prey()==Prey.NONE&&(o.work==Act.FLOAT||o.work==Act.GROOM)));
        goalSelector.addGoal(11,new RandomLookAroundGoal(this));
    }

    private boolean canGroom() {
        if(!isInWater()||isPassenger()||(work!=Act.FLOAT&&work!=Act.GROOM)||prey()!=Prey.NONE) return false;
        if(!(getFirstPassenger() instanceof SeaOtter pup)) return true;
        return !isBaby()&&pup.isBaby()&&getScale()==1&&pup.getScale()==1
                &&!hungry()&&!isInLove()&&pup.work==Act.FLOAT
                &&calm()&&pup.calm()&&pup.prey()==Prey.NONE;
    }
    private boolean calm() {
        return isAlive()&&!isNoAi()&&!isLeashed()&&!wrapped()&&hurtTime==0&&warnedOf()==null&&getTarget()==null;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(ACT,(byte)Act.FLOAT.ordinal());
        data.define(PHASE,(byte)0);
        data.define(PREY,(byte)0);
        data.define(STONE,false);
        data.define(WRAPPED,false);
        data.define(BLOWS,(byte)0);
        data.define(RAFT_SIDE,(byte)0);
    }

    // ---------------------------------------------------------------- what the client reads

    public Act act() {return Act.values()[Math.clamp(entityData.get(ACT),(byte)0,(byte)(Act.values().length-1))];}
    public float phase() {return Math.clamp(entityData.get(PHASE)/100F,0,1);}
    public Prey prey() {return Prey.values()[Math.clamp(entityData.get(PREY),(byte)0,(byte)(Prey.values().length-1))];}
    public boolean hasStone() {return entityData.get(STONE);}
    public boolean wrapped() {return entityData.get(WRAPPED);}
    public byte blows() {return entityData.get(BLOWS);}
    public Look look() {return look;}
    // Only a server-side Mob registers goals. The client just receives the paw direction.
    private void leaveRaft() {if(raft!=null) raft.release();}
    /** Lateral direction to a resting partner, in the body frame. */
    public int raftSide() {return entityData.get(RAFT_SIDE);}
    void raftSide(int side) {
        if(raftSide()!=side) entityData.set(RAFT_SIDE,(byte)side);
    }

    /** The states in which an otter holds what it caught, and the only ones: between taking it off the floor and letting
     *  the empty go. Holding prey is a PROPERTY OF THE STATE, so no path can strand a shell on the chest. */
    public static boolean carries(Act act) {return act==Act.RISE||act==Act.CRACK||act==Act.EAT;}
    /** The states it lies on its back in, in the water. */
    public static boolean onItsBack(Act act) {
        return act==Act.FLOAT||act==Act.CRACK||act==Act.EAT||act==Act.GROOM||act==Act.WRAP||act==Act.SLEEP;
    }

    /** The one place the work changes, and therefore the one place a held thing is let go. */
    void setWork(Act next) {
        if(next!=Act.FLOAT) {handMealUntil=0;leaveRaft();}
        work=next;
        if(!carries(next)) setPrey(Prey.NONE);
        publish();
    }
    Act work() {return work;}
    private void publish() {
        Act shown=shakeTicks>0?Act.SHAKE:!isInWater()&&onGround()&&haul!=null&&haul.hauledOut()?Act.HAUL:work;
        if(act()!=shown) entityData.set(ACT,(byte)shown.ordinal());
    }
    void setPrey(Prey prey) {
        if(prey!=Prey.NONE) leaveRaft();
        if(prey()!=prey) entityData.set(PREY,(byte)prey.ordinal());
        carryFor=prey==Prey.NONE?0:CARRY_MAX;
    }
    void setWrapped(boolean wrapped) {if(wrapped()!=wrapped) entityData.set(WRAPPED,wrapped);}
    void blow() {
        blows++;
        entityData.set(BLOWS,(byte)((blows()+1)&0x7F));
        playSound(AtmosphereContent.voice("otter","knock"),.5F,1.1F+random.nextFloat()*.3F);
    }
    int blowsStruck() {return blows;}
    void resetBlows() {blows=0;}
    /** Its belly filled, the meal done. */
    void fed() {fed=FED+random.nextInt(FED_SPREAD);}
    /** For the world smoke (SeaOtterSmoke): how many ticks until it is hungry, and a stone of its own. */
    void hunger(int ticks) {fed=ticks;}
    void giveStone() {entityData.set(STONE,true);}

    // ---------------------------------------------------------------- the shared goals' vocabulary

    @Override public void setDoing(MobBehaviour.Doing doing) {
        switch(doing) {
            case GROOM->setWork(Act.GROOM);
            case ALARM->setWork(Act.ALARM);
            case SLEEP->setWork(Act.SLEEP);
            default->{if(work==Act.GROOM||work==Act.ALARM) setWork(Act.FLOAT);}
        }
    }
    @Override public MobBehaviour.Doing doing() {
        return switch(act()) {
            case GROOM->MobBehaviour.Doing.GROOM;
            case ALARM->MobBehaviour.Doing.ALARM;
            case SLEEP,WRAP->MobBehaviour.Doing.SLEEP;
            case CRACK,EAT->MobBehaviour.Doing.BROWSE;
            case DIVE,FORAGE,RISE->MobBehaviour.Doing.FISH;
            default->MobBehaviour.Doing.IDLE;
        };
    }
    @Override public void setDoingPhase(float phase) {
        byte b=(byte)Math.clamp((int)(phase*100),0,100);
        if(entityData.get(PHASE)!=b) entityData.set(PHASE,b);
    }
    @Override public BlockPos kept() {return haulSpot;}
    @Override public void keep(BlockPos pos) {haulSpot=pos;}

    // ---------------------------------------------------------------- the dive (DiveForageGoal)

    @Override public boolean hungry() {return fed<=0&&!isBaby()&&prey()==Prey.NONE;}
    /** What the floor gives it. An urchin on the rock first -- it is what a sea otter mostly eats and what keeps a forest
     *  a forest; sand, gravel and mud hold clams; any other rock hides a crab or a mussel under it. */
    @Override public Prey prey(ServerLevel level,BlockPos floor) {
        var state=level.getBlockState(floor);
        if(state.is(KelpForestContent.SEA_URCHIN)) return level.getGameRules().get(GameRules.MOB_GRIEFING)?Prey.URCHIN:null;
        // SF2-40: a starfish or an octopus on the floor is a better meal than whatever the floor is made of.
        var meal=floorMeal(level,floor);
        if(meal!=null) return mealPrey(meal);
        if(state.is(BlockTags.SAND)||state.is(Blocks.GRAVEL)||state.is(Blocks.MUD)||state.is(Blocks.CLAY)) return Prey.CLAM;
        if(state.is(BlockTags.BASE_STONE_OVERWORLD)||state.is(Blocks.COBBLESTONE)||state.is(Blocks.MOSSY_COBBLESTONE)
                ||state.is(Blocks.TUFF)||state.is(Blocks.BASALT)||state.is(Blocks.SMOOTH_BASALT))
            return random.nextInt(3)==0?Prey.CRAB:Prey.CLAM;
        return null;
    }
    /** Taking it. The urchin block leaves the world and one time in three the bare rock it grazed takes kelp -- "where
     *  otters live the urchins are few and the kelp stands tall", as two block changes. A real crab down there is taken.
     *  And the first stony floor it works without a stone gives it one, which it keeps. */
    /** The starfish or octopus within {@link #FLOOR_REACH} of the floor block that the food web lets a sea otter take (a kept
     *  one, named or persistent, is never taken), the nearest to the block; null for none. */
    public Entity floorMeal(Level level,BlockPos floor) {
        var box=new net.minecraft.world.phys.AABB(floor).inflate(FLOOR_REACH);
        Entity best=null;double closest=Double.MAX_VALUE;
        double cx=floor.getX()+.5,cy=floor.getY()+.5,cz=floor.getZ()+.5;
        for(var e:level.getEntities(this,box,e->e.isAlive()&&isMeal(e))) {
            double d=e.distanceToSqr(cx,cy,cz);
            if(d<closest) {closest=d;best=e;}
        }
        return best;
    }
    private boolean isMeal(Entity e) {
        if(!(e instanceof org.realisticworldgen.fabric.fauna.Starfish||e instanceof org.realisticworldgen.fabric.fauna.Octopus)) return false;
        if(e instanceof org.realisticworldgen.fabric.fauna.Starfish star&&!star.takeableBy(this)) return false;
        return org.realisticworldgen.fabric.fauna.FoodWeb.allows(this,e);
    }
    /** The pure half of the floor's choice: which prey a meal on the floor is. */
    public static Prey mealPrey(Entity meal) {return meal instanceof org.realisticworldgen.fabric.fauna.Octopus?Prey.OCTOPUS:Prey.STARFISH;}
    /** Taking a starfish or an octopus off the floor. The meal is read again now: in the working seconds a starfish may have been taken
     *  from the wall, an octopus may have jetted off (it frightens at a sea otter within 6), and then the otter comes up with empty
     *  paws. A taken meal is discarded (no drop), eaten from the paws as an urchin, and counted by the food web. */
    public void takeMeal(Level level,BlockPos floor,Prey prey) {
        var meal=floorMeal(level,floor);
        if(meal==null||mealPrey(meal)!=prey||meal.isPassenger()||distanceToSqr(meal)>2.5*2.5||!hasLineOfSight(meal)) {
            setWork(Act.RISE);setPrey(Prey.NONE);return;
        }
        if(meal instanceof org.realisticworldgen.fabric.fauna.Starfish star) star.taken(this);else meal.discard();
        org.realisticworldgen.fabric.fauna.FoodWeb.ate(this,meal);
        setWork(Act.RISE);
        setPrey(prey);
        playSound(AtmosphereContent.voice("otter","squeak"),.4F,1.4F);
    }
    static boolean harvestUrchin(boolean griefing,boolean present,java.util.function.BooleanSupplier remove) {
        return griefing&&present&&remove.getAsBoolean();
    }
    @Override public void take(ServerLevel level,BlockPos floor,Prey prey) {
        if(prey==Prey.STARFISH||prey==Prey.OCTOPUS) {takeMeal(level,floor,prey);return;}
        if(prey==Prey.URCHIN) {
            if(!harvestUrchin(level.getGameRules().get(GameRules.MOB_GRIEFING),
                    level.getBlockState(floor).is(KelpForestContent.SEA_URCHIN),()->level.destroyBlock(floor,false))) {
                setWork(Act.RISE);setPrey(Prey.NONE);return;
            }
            var kelp=Blocks.KELP.defaultBlockState();
            if(random.nextInt(3)==0&&level.getBlockState(floor).is(Blocks.WATER)
                    &&level.getFluidState(floor).isSourceOfType(Fluids.WATER)&&kelp.canSurvive(level,floor))
                level.setBlock(floor,kelp,3);
        }
        if(prey==Prey.CRAB) {
            var crabs=level.getEntities(this,getBoundingBox().inflate(2.5),e->e instanceof Crab crab
                    &&crab.isAlive()&&crab.isInWater()&&!crab.hasCustomName()&&!crab.isPersistenceRequired()
                    &&!crab.isPassenger()&&!crab.isLeashed()&&distanceToSqr(crab)<=2.5*2.5&&hasLineOfSight(crab));
            if(!crabs.isEmpty()) crabs.getFirst().discard();
        }
        var ground=level.getBlockState(prey==Prey.URCHIN?floor.below():floor);
        if(!hasStone()&&(ground.is(BlockTags.BASE_STONE_OVERWORLD)||ground.is(Blocks.GRAVEL)||ground.is(Blocks.COBBLESTONE)))
            entityData.set(STONE,true);
        setWork(Act.RISE);
        setPrey(prey);
        playSound(AtmosphereContent.voice("otter","squeak"),.4F,1.4F);
    }
    @Override public void stage(DiveForageGoal.Stage stage) {
        switch(stage) {
            case DOWN->{leavePup();setWork(Act.DIVE);}
            case WORK->setWork(Act.FORAGE);
            case UP->{if(work!=Act.RISE) setWork(Act.RISE);}
            // Up with something: it stays holding it until it has eaten it. Up with nothing: it floats.
            case NONE->{if(work==Act.DIVE||work==Act.FORAGE||work==Act.RISE&&prey()==Prey.NONE) setWork(Act.FLOAT);}
        }
    }
    /** A mother does not dive with her pup: she lets it go at the surface, moored in the kelp if there is kelp near. */
    private void leavePup() {
        if(!(getFirstPassenger() instanceof SeaOtter pup)) return;
        ejectPassengers();
        pup.moor(findKelp(PUP_KELP));
        // Dismount puts the pup above the mother's box. Allow it to fall back into the water.
        if(pup.stipe!=null) pup.pupLandingTicks=6;
    }

    // ---------------------------------------------------------------- the surface, the kelp and the float

    /** THE TOP OF THE WATER THE OTTER IS IN, world y: walked up from its own block while there is water, the top block's
     *  own fluid height. Not the sea level, which is only ever right in the open ocean. */
    @Override public double surface() {
        double top=SwimControl.surfaceAbove(this,4);
        return Double.isNaN(top)?getY()+FLOAT_SINK:top;
    }
    /** The NEAREST stipe of kelp near the surface within {@code reach} blocks, or null: rings out from the otter, each
     *  column read down only through the top few blocks of water. Asked once, when it settles to sleep or leaves its pup,
     *  so a few hundred block reads at most, and in a real forest the first ring or two answer it. (A handful of random
     *  columns, which is what this was, missed the kelp at the thin edge of a forest nine nights in ten: measured in the
     *  sea otter smoke, where not one of a raft wrapped itself.) */
    BlockPos findKelp(int reach) {
        return findKelp(level(),blockPosition(),surface(),reach);
    }
    static BlockPos findKelp(LevelReader level,BlockPos origin,double top,int reach) {
        var cursor=new BlockPos.MutableBlockPos();
        int cx=origin.getX(),cz=origin.getZ();
        for(int r=0;r<=reach;r++) {
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                // Check once per column, before the first read, even when detaching a pup.
                if(!level.hasChunkAt(cursor.set(cx+dx,origin.getY(),cz+dz))) continue;
                // A server ticket can be visible before the full chunk is ready.
                if(level instanceof ServerLevel server
                        &&server.getChunkSource().getChunkNow(cursor.getX()>>4,cursor.getZ()>>4)==null) continue;
                for(int y=Mth.floor(top)-1;y>top-6;y--) {
                    var state=level.getBlockState(cursor.setY(y));
                    if(state.is(Blocks.KELP)||state.is(Blocks.KELP_PLANT)) return cursor.immutable();
                    if(!state.getFluidState().is(FluidTags.WATER)) break;
                }
            }
        }
        return null;
    }
    /** Moored to a stipe: held there against the current. Null lets it drift. */
    void moor(BlockPos at) {if(at!=null) leaveRaft();pupLandingTicks=0;stipe=at;setWrapped(at!=null);}
    BlockPos moored() {return stipe;}
    /** Whether it holds itself at the surface: everything but going down and working the floor. */
    private boolean holdsSurface() {return work!=Act.DIVE&&work!=Act.FORAGE;}

    /** R349's swim, and the float. A sea otter is lighter than the water -- the air in its fur is what keeps it alive --
     *  so while it is not diving it rides at the top of the water, its box floor {@link #FLOAT_SINK} under the surface,
     *  which puts its back in the water and its chest, head and hind feet out of it. */
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        SwimControl.swim(this,input,0);
        if(!holdsSurface()) return;
        double target=surface()-FLOAT_SINK*(isBaby()?.5:1);
        var v=getDeltaMovement();
        setDeltaMovement(v.x,v.y*.5+Math.clamp((target-getY())*.3,-.08,.08),v.z);
    }
    @Override public boolean canBreatheUnderwater() {return true;}

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {look.tick(this);return;}
        if(!isLocalInstanceAuthoritative()) return;
        if(fed>0) fed--;
        // The watchdog: whatever else has happened, nothing is held for ever.
        if(prey()!=Prey.NONE&&--carryFor<=0) setPrey(Prey.NONE);
        boolean wet=isInWater();
        if(wasWet&&!wet&&onGround()&&!isPassenger()) {
            shakeTicks=SHAKE_TICKS;
            playSound(AtmosphereContent.voice("otter","squeak"),.4F,.9F+random.nextFloat()*.2F);
        }
        wasWet=wet||isPassenger();
        if(shakeTicks>0) {shakeTicks--;setDeltaMovement(getDeltaMovement().multiply(.4,1,.4));}
        if(!wet&&(work==Act.SLEEP||work==Act.WRAP||work==Act.GROOM)) setWork(Act.FLOAT);
        if(stipe!=null) holdAtStipe();
        // A pup on a sleeping mother's chest sleeps too, and wakes when she does.
        if(isBaby()) {
            boolean dozing=getVehicle() instanceof SeaOtter mother&&mother.work==Act.SLEEP;
            if(dozing&&work==Act.FLOAT) setWork(Act.SLEEP);
            else if(!dozing&&work==Act.SLEEP&&isPassenger()) setWork(Act.FLOAT);
        }
        publish();
    }
    /** Moored: drawn back to the stipe and held there against the current. A pup is moored only while its mother is
     *  away; the moment she will carry it again it lets go and goes to her. */
    private void holdAtStipe() {
        if(pupLandingTicks>0) {
            if(!isInWater()&&isBaby()&&!isPassenger()&&!onGround()) {pupLandingTicks--;return;}
            pupLandingTicks=0;
        }
        if(!isInWater()||isPassenger()) {moor(null);return;}
        if(isBaby()&&(tickCount+getId())%20==0) {
            var mother=parent==null?null:((ServerLevel)level()).getEntity(parent);
            if(mother==null||mother instanceof SeaOtter m&&m.willCarry(this)) {moor(null);return;}
        }
        double dx=stipe.getX()+.5-getX(),dz=stipe.getZ()+.5-getZ();
        if(dx*dx+dz*dz>64) {moor(null);return;}
        var v=getDeltaMovement();
        setDeltaMovement((v.x+dx*.02)*.7,v.y,(v.z+dz*.02)*.7);
    }

    // ---------------------------------------------------------------- the pup on the chest

    @Override public boolean willCarry(LivingEntity young) {
        if(isBaby()||!young.isBaby()||!isInWater()||prey()!=Prey.NONE) return false;
        return work==Act.FLOAT||work==Act.GROOM||work==Act.SLEEP||work==Act.WRAP||work==Act.ALARM;
    }
    @Override public UUID parent() {return parent;}
    @Override public void setParent(UUID parent) {this.parent=parent;}
    /** A mother is never steered by the pup on her chest. */
    @Override public LivingEntity getControllingPassenger() {return null;}
    @Override protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().isEmpty()&&passenger instanceof SeaOtter pup&&pup.isBaby()&&!isBaby();
    }
    /** ON HER CHEST: over the middle of it, at the height of the chest as she floats on her back. GOLD PASS: no longer 3 forward --
     *  the pup has a real round head eight across and its mother a neck four long, and 3 forward laid its head in her chin. */
    @Override protected Vec3 getPassengerAttachmentPoint(Entity passenger,EntityDimensions dimensions,float scale) {
        boolean backUp=isInWater()&&onItsBack(act());
        double up=(backUp?7.4:isInWater()?7.0:9.0)/16*scale,forward=(backUp?0.0:1.0)/16*scale;
        return new Vec3(0,up,forward).yRot(-getYRot()*Mth.DEG_TO_RAD);
    }
    @Override protected void positionRider(Entity passenger,Entity.MoveFunction move) {
        super.positionRider(passenger,move);
        passenger.setYRot(getYRot());
        if(passenger instanceof LivingEntity living) {living.yBodyRot=yBodyRot;living.yHeadRot=yBodyRot;}
    }
    /** A mother that despawns takes her pup with her rather than leaving it riding nothing. */
    @Override public void checkDespawn() {
        super.checkDespawn();
        if(isRemoved()) for(var passenger:getPassengers()) passenger.discard();
    }

    // ---------------------------------------------------------------- the orca (RefugeGoal)

    @Override public void warn(Entity threat) {leaveRaft();warned=threat;warnedUntil=tickCount+100;}
    @Override public Entity warnedOf() {return tickCount<warnedUntil?warned:null;}

    // ---------------------------------------------------------------- eating, and what is left

    /** The empty shell. It goes to the floor under the otter, or one in {@link #ASHORE} a few blocks toward the shallower
     *  side, and it gathers: a shell laid on shells adds to them, so a raft that has fed all day leaves a bed of them. */
    void dropShell() {
        if(!(level() instanceof ServerLevel server)||!server.getGameRules().get(GameRules.MOB_GRIEFING)) return;
        int x=Mth.floor(getX()),z=Mth.floor(getZ());
        if(random.nextInt(ASHORE)==0) {
            int[] best=null;double high=Double.NEGATIVE_INFINITY;
            for(int k=0;k<2;k++) {
                double angle=random.nextDouble()*Math.PI*2;
                int px=x+(int)Math.round(Math.cos(angle)*6),pz=z+(int)Math.round(Math.sin(angle)*6);
                int y=bedAt(px,pz);
                if(y>high) {high=y;best=new int[]{px,pz,y};}
            }
            if(best!=null) {x=best[0];z=best[1];}
        }
        int y=bedAt(x,z);
        if(y==Integer.MIN_VALUE) return;
        var pos=new BlockPos(x,y,z);
        var state=level().getBlockState(pos);
        if(state.is(SeaOtterContent.SEA_SHELLS)) {
            int shells=state.getValue(SeaShellsBlock.SHELLS);
            if(shells<SeaShellsBlock.MAX) server.setBlock(pos,state.setValue(SeaShellsBlock.SHELLS,shells+1),3);
            return;
        }
        if(!shellSpace(state)) return;
        // Waterlogged in STANDING water only: in a running block it would make a source where the water ran.
        var shells=SeaShellsBlock.laid(1,state.getFluidState().isSourceOfType(Fluids.WATER),random);
        if(shells.canSurvive(level(),pos)) server.setBlock(pos,shells,3);
    }
    static boolean shellSpace(BlockState state) {
        return state.isAir()||state.is(Blocks.WATER)&&state.getFluidState().isSourceOfType(Fluids.WATER);
    }
    /** The first free block over the bed under a column, walked down from the otter, or none within a dive of it. */
    private int bedAt(int x,int z) {
        var cursor=new BlockPos.MutableBlockPos();
        if(!level().isLoaded(cursor.set(x,getBlockY(),z))) return Integer.MIN_VALUE;
        for(int y=Mth.floor(getY());y>getY()-DEEPEST;y--) {
            var state=level().getBlockState(cursor.set(x,y,z));
            if(state.is(SeaOtterContent.SEA_SHELLS)) return y;
            if(!state.isAir()&&!state.getFluidState().is(FluidTags.WATER)&&state.isFaceSturdy(level(),cursor,Direction.UP)) return y+1;
        }
        return Integer.MIN_VALUE;
    }

    // ---------------------------------------------------------------- spawning and young

    /** R202. The coarse gate is the kelp forest biome's spawner list; the fine one is the depth, because a forest in forty
     *  metres of water is a forest no otter can work ({@link SeaOtterRafts}). With no planet behind the world the depth is
     *  read from the level, so an otter from a spawn egg in a vanilla ocean still behaves. */
    public static boolean checkSpawnRules(EntityType<SeaOtter> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        int sea=level.getSeaLevel();
        if(pos.getY()>sea||pos.getY()<sea-3) return false;
        if(!level.getFluidState(pos).is(FluidTags.WATER)) return false;
        var planet=PlanetWater.model(level);
        if(planet==null) return true;
        var sample=planet.column(pos.getX(),pos.getZ());
        return SeaOtterRafts.raft(KelpForests.of(planet),sample,planet.config.seaLevel(),pos.getX(),pos.getZ());
    }
    /** One raft mother in three comes with her pup already on her chest. Only for the spawns that add an animal WITH its
     *  passengers -- the natural spawner and the spawn egg -- so the pup is never made and then lost. */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                  SpawnGroupData data) {
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        if(!isBaby()&&(reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.SPAWN_ITEM_USE)&&random.nextInt(3)==0) {
            var pup=SeaOtterMob.SEA_OTTER.create(level.getLevel(),reason);
            if(pup!=null) {
                pup.setBaby(true);
                pup.snapTo(getX(),getY()+.4,getZ(),getYRot(),0);
                pup.setParent(getUUID());
                pup.startRiding(this,true,false);
            }
        }
        return out;
    }
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var pup=SeaOtterMob.SEA_OTTER.create(level,EntitySpawnReason.BREEDING);
        if(pup!=null) pup.setParent(getUUID());
        return pup;
    }
    /** A normal adult feed can show the same urchin the otter brings up from a dive.
     * Vanilla alone uses the item and starts courtship. Sneak-feeding keeps its own handler. */
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        boolean offer=level() instanceof ServerLevel&&!player.isSecondaryUseActive()&&!player.isSpectator()
                &&getAge()==0&&!isInLove()&&!stack.isEmpty()&&stack.is(KelpForestContent.SEA_URCHIN.asItem())
                &&work==Act.FLOAT&&prey()==Prey.NONE&&handMealSafe();
        var result=super.mobInteract(player,hand);
        if(offer&&result.consumesAction()&&isInLove())handMealUntil=tickCount+6;
        return result;
    }

    boolean handMealSafe() {
        return calm()&&!isBaby()&&!isPassenger()&&!isVehicle()&&!isOnFire()&&shakeTicks==0&&isInWater()
                &&SeaOtterGoals.Eat.openSurface(level(),blockPosition(),getY());
    }
    static boolean pendingHandMeal(int tick,int until,Act act,Prey held,boolean courting) {
        return tick<until&&act==Act.FLOAT&&held==Prey.NONE&&courting;
    }
    boolean handMealReady() {
        if(handMealUntil==0)return false;
        if(pendingHandMeal(tickCount,handMealUntil,work,prey(),isInLove())&&handMealSafe())return true;
        handMealUntil=0;
        return false;
    }

    @Override public boolean isFood(ItemStack stack) {
        return stack.is(Items.COD)||stack.is(Items.SALMON)||stack.is(KelpForestContent.SEA_URCHIN.asItem());
    }

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt) {handMealUntil=0;leaveRaft();}
        if(hurt&&isAlive()&&(work==Act.SLEEP||work==Act.WRAP)) {moor(null);setWork(Act.FLOAT);}
        return hurt;
    }

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Fed",fed);
        output.putBoolean("Stone",hasStone());
        if(parent!=null) output.putString("Parent",parent.toString());
        if(haulSpot!=null) {output.putInt("HaulX",haulSpot.getX());output.putInt("HaulY",haulSpot.getY());output.putInt("HaulZ",haulSpot.getZ());}
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        handMealUntil=0;
        fed=input.getIntOr("Fed",FED/2);
        entityData.set(STONE,input.getBooleanOr("Stone",false));
        var id=input.getStringOr("Parent","");
        try {parent=id.isEmpty()?null:UUID.fromString(id);} catch(IllegalArgumentException bad) {parent=null;}
        int hx=input.getIntOr("HaulX",Integer.MIN_VALUE);
        haulSpot=hx==Integer.MIN_VALUE?null:new BlockPos(hx,input.getIntOr("HaulY",0),input.getIntOr("HaulZ",0));
        leaveRaft();
        // Nothing is resumed mid-dive or mid-meal: a loaded otter starts again at the surface with its paws empty.
        setWork(Act.FLOAT);
    }

    /** R398. Silent on vanilla's ambient timer: AnimalVoices says its idle voice. Hurt, death and the knock of a shell stay
     *  here, where they happen. */
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return AtmosphereContent.voice("otter","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("otter","death");}
    @Override protected float getSoundVolume() {return .5F;}
    @Override protected Entity.MovementEmission getMovementEmission() {return Entity.MovementEmission.EVENTS;}

    // ---------------------------------------------------------------- what the model draws, eased on the client

    /** Everything the model draws, eased a tick at a time on the client from what the server sent, so any state
     *  cross-fades into any other. Built with the animal, so it exists on both sides. */
    public static final class Look {
        /** How it is moving: its effort, its stroke's phase, its pitch and its turn (R432). */
        public final SwimMotion swim=new SwimMotion(8,.12F,.05F,.30F);
        public float back=1,backO=1,land,landO,forage,forageO,groom,groomO,crack,crackO,eat,eatO,wrapping,wrappingO,
                sleep,sleepO,wrap,wrapO,alarm,alarmO,haul,haulO,shake,shakeO,stoneOut,stoneOutO,strike,strikeO,phase,phaseO;
        private float raftSide,raftSideO,pupCare,pupCareO;
        private float rollPhase,rollPhaseO;
        public static final float ROLL_START=.34F,ROLL_END=.66F;
        private byte seenBlows;
        private boolean seen;

        void tick(SeaOtter o) {
            backO=back;landO=land;forageO=forage;groomO=groom;crackO=crack;eatO=eat;wrappingO=wrapping;sleepO=sleep;
            wrapO=wrap;alarmO=alarm;haulO=haul;shakeO=shake;stoneOutO=stoneOut;strikeO=strike;phaseO=phase;
            raftSideO=raftSide;
            raftSide=approach(raftSide,o.raftSide(),.1F);
            swim.tick(o);
            var act=o.act();
            boolean riding=o.getVehicle() instanceof SeaOtter;
            boolean carrying=o.getFirstPassenger() instanceof SeaOtter;
            boolean wet=o.isInWater()&&!riding;
            // On its back unless it is diving, working the floor, on watch, or going somewhere fast -- and a mother with
            // her pup aboard stays on her back whatever she is doing, because the pup is on her chest.
            boolean fast=swim.effort>.62F&&act==Act.FLOAT;
            boolean wantBack=wet&&(onItsBack(act)&&!fast||carrying&&act==Act.ALARM);
            back=approach(back,wantBack?1:0,.06F);
            land=approach(land,!wet&&!riding?1:0,.1F);
            forage=approach(forage,act==Act.FORAGE?1:0,.08F);
            // Both renderers read the carrier's clock. A carried pup never starts its own groom.
            pupCareO=pupCare;
            boolean tending=act==Act.GROOM&&!o.isNoAi()&&o.hurtTime==0
                    &&o.getFirstPassenger() instanceof SeaOtter pup&&!pup.isNoAi()
                    &&pup.isBaby()&&pup.isAlive()&&pup.hurtTime==0&&pup.act()==Act.FLOAT;
            pupCare=approach(pupCare,tending?1:0,.12F);
            boolean solo=act==Act.GROOM&&!carrying&&pupCareO==0;
            groom=approach(groom,solo?1:0,.08F);
            crack=approach(crack,act==Act.CRACK?1:0,.08F);
            eat=approach(eat,act==Act.EAT?1:0,.08F);
            sleep=approach(sleep,act==Act.SLEEP?1:0,.03F);
            wrap=approach(wrap,o.wrapped()?1:0,.05F);
            alarm=approach(alarm,act==Act.ALARM?1:0,.1F);
            haul=approach(haul,act==Act.HAUL?1:0,.05F);
            shake=act==Act.SHAKE?approach(shake,1,.25F):approach(shake,0,.08F);
            stoneOut=approach(stoneOut,act==Act.CRACK?1:0,.07F);
            // The frond is wound on by rolling over twice while WRAP runs; asleep the count stays wound, and when it wakes
            // the count goes back to nothing in one step -- two whole turns, so the pose does not move.
            if(act==Act.WRAP) wrapping=Math.max(wrapping,o.phase());
            else if(act!=Act.SLEEP) {wrapping=0;wrappingO=0;}
            // Grooming's own phase comes from the server; eased a little so the bout's roll never steps.
            // If a quiet bout ends early, ease out from the current stroke before resetting its clock.
            float want=pupCare>0&&act==Act.FLOAT?phase:o.phase();
            phase=Math.abs(want-phase)>.3F?want:phase+(want-phase)*.5F;
            if(!seen&&solo)rollPhase=phase; // First sight can be halfway through a bout.
            tickRoll(solo,carrying||riding);
            byte now=o.blows();
            if(seen&&now!=seenBlows) strike=1;
            else strike=Math.max(0,strike-.11F);
            seenBlows=now;seen=true;
        }
        private static float approach(float from,float to,float rate) {return from+Math.clamp(to-from,-rate,rate);}
        // The two ends of the solo turn have the same orientation. Never interpolate a
        // finished turn back through its middle when GroomGoal resets the shared phase.
        void tickRoll(boolean solo,boolean mounted) {
            // The model masks this turn while riding or carrying. Never resume it on dismount.
            if(mounted){rollPhase=rollPhaseO=0;return;}
            float goal=solo?phase:0;
            // The next GROOM can arrive before the previous one has settled, even
            // with no intervening FLOAT sample. Finish the nearer side first.
            if(goal<=ROLL_START&&rollPhase>=.5F&&rollPhase<ROLL_END)goal=ROLL_END;
            if((rollPhase>=ROLL_END&&goal<=ROLL_START)||(rollPhase<=ROLL_START&&goal>=ROLL_END))rollPhase=goal;
            rollPhaseO=rollPhase;
            // Settle at the fastest normal rate. Let a forward update catch up by
            // two such steps when several synced hundredths arrive together.
            rollPhase=approach(rollPhase,goal,solo&&phase>rollPhase?.04F:.02F);
        }
        public float rollPhase(float p) {return Mth.lerp(p,rollPhaseO,rollPhase);}
        public float raftSide(float p) {return Mth.lerp(p,raftSideO,raftSide);}
        public float back(float p) {return Mth.lerp(p,backO,back);}
        public float land(float p) {return Mth.lerp(p,landO,land);}
        public float forage(float p) {return Mth.lerp(p,forageO,forage);}
        public float pupCare(float p) {return Mth.lerp(p,pupCareO,pupCare);}
        public float groom(float p) {return Mth.lerp(p,groomO,groom);}
        public float crack(float p) {return Mth.lerp(p,crackO,crack);}
        public float eat(float p) {return Mth.lerp(p,eatO,eat);}
        public float wrapping(float p) {return Mth.lerp(p,wrappingO,wrapping);}
        public float sleep(float p) {return Mth.lerp(p,sleepO,sleep);}
        public float wrap(float p) {return Mth.lerp(p,wrapO,wrap);}
        public float alarm(float p) {return Mth.lerp(p,alarmO,alarm);}
        public float haul(float p) {return Mth.lerp(p,haulO,haul);}
        public float shake(float p) {return Mth.lerp(p,shakeO,shake);}
        public float stoneOut(float p) {return Mth.lerp(p,stoneOutO,stoneOut);}
        public float strike(float p) {return Mth.lerp(p,strikeO,strike);}
        public float phase(float p) {return Mth.lerp(p,phaseO,phase);}
    }
}
