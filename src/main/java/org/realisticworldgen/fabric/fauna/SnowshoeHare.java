package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.PowderSnowLayerBlock;
import org.realisticworldgen.fabric.SnowloggedVegetationBlock;
import org.realisticworldgen.fabric.mob.GrazeGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.RestGoal;
import org.realisticworldgen.fabric.mob.Senses;
import org.realisticworldgen.fabric.mob.Trees;
import org.realisticworldgen.fabric.mob.WaryGoal;
import org.realisticworldgen.fabric.season.FaunaClimate;
import org.realisticworldgen.fabric.season.SeasonRules;
import org.realisticworldgen.fabric.season.Seasons;
import org.realisticworldgen.planet.Year;
import org.realisticworldgen.planet.season.SeasonCoat;

/** MORE FAUNA MF-B6 (design/more-fauna/snowshoe_hare.md 4 to 6). THE SNOWSHOE HARE: Lepus americanus, the boreal hare. It is small
 *  (about a rabbit), long in the hind foot, and it trusts its coat.
 *
 *  <ul>
 *  <li>COAT: three discrete coats on {@link SeasonCoat} (SUMMER brown, MOULT patchy, WINTER white), read every {@link #COAT_EVERY}
 *      ticks per hare as the ptarmigan's is; a cell that never freezes keeps SUMMER all year. {@link #coat()} makes it a
 *      {@link CoatCamo.Wearer}, so a hunter built without knowing this class (the lynx) filters it by {@link CoatCamo#spotRange}.</li>
 *  <li>FREEZE then BOLT: {@link WaryGoal} on {@link Mind.Style#FREEZE}: it watches, goes flat, and bolts when the threat is on it.
 *      WATCH begins with one THUMP. While it bolts it JINKS: a sideways push that swaps side every 8 to 14 ticks
 *      ({@link #jinkSide}). It walks on powder snow (the vanilla {@code powder_snow_walkable_mobs} tag).</li>
 *  <li>FORM and SLEEP: by day it lies up in a form ({@link RestGoal}, claimed {@code LooseSpots.BED}); it grazes in summer and browses
 *      saplings and bushes in winter, or nibbles exposed birch and spruce bark. No vegetation changes.</li>
 *  <li>FOX PREY: {@link HareHuntGoal} (one line in the fox mixin) sets the vanilla fox on a hare it can pick out.</li></ul>
 *
 *  Never attacks. No breeding (no food): leverets come from spawns, in summer. Contract for the install card: {@link State},
 *  {@link #state()}, {@link #coat()}, {@link #jink()}, {@link #individual()}, {@link #isBaby()}. */
public final class SnowshoeHare extends Animal implements Mind.Holder,MobBehaviour.Busy,MobBehaviour.Keeps,MobBehaviour.Alarmable,
        CoatCamo.Wearer,ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    /** What the render contract shows (page 9). The order is the synced byte. */
    public enum State {IDLE,HOP,BOLT,WATCH,THUMP,FREEZE,GRAZE,BROWSE,FORM,SLEEP}

    private static final EntityDataAccessor<Byte> SKIN=SkinStates.define(SnowshoeHare.class);
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(SnowshoeHare.class,EntityDataSerializers.BYTE);
    /** 0 straight, 1 jinking one way, 2 the other. */
    private static final EntityDataAccessor<Byte> JINK=SynchedEntityData.defineId(SnowshoeHare.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DOING=SynchedEntityData.defineId(SnowshoeHare.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(SnowshoeHare.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> THUMP_START=SynchedEntityData.defineId(SnowshoeHare.class,EntityDataSerializers.LONG);

    // ---------------------------------------------------------------- the numbers

    public static final double HEALTH=3,SPEED=.26;
    /** The bolt is this much faster than the walk: a little over a fox's chase (.3 x 1.2), which the jink gives back. */
    public static final double RUN=1.5;
    /** The coat is read this often per hare. */
    public static final int COAT_EVERY=1200;
    /** One thump is two beats over this many ticks, and a hare thumps at most once per {@link #THUMP_GAP}. */
    public static final int THUMP_TICKS=8,THUMP_GAP=100;
    /** The sideways push of a jink per tick (a steady lateral speed of about .26 against a .39 bolt: 30 to 35 degrees off the line). */
    public static final double JINK_PUSH=.12;
    /** The jink swaps side every this many ticks (8 to 14, a hare's own, from its identity). */
    public static final int JINK_LEAST=8,JINK_MOST=14;
    /** A leveret is born into one spawn in this many (a group of 1 to 2 then has one about a third of the time). */
    public static final int LEVERET_ONE_IN=5;
    /** A leveret's body is this much of an adult's. */
    public static final float LEVERET_SCALE=.5F;
    private static final EntityDimensions LEVERET=EntityDimensions.scalable(.25F*LEVERET_SCALE,.3F*LEVERET_SCALE).withEyeHeight(.26F*LEVERET_SCALE);
    /** It lies up in a form while the sun is high (a share of the day, 0 sunrise); dusk, night and dawn are its. */
    public static final float FORM_FROM=.12F,FORM_UNTIL=.45F;
    /** A form lasts this long; a hare lies up again this long after it gets up. */
    public static final int FORM_LENGTH=1800,FORM_BETWEEN=400;
    /** After this much of a rest it is asleep and not only down (the phase of the rest, 0 to 1). */
    public static final float SLEEP_FROM=.35F;
    /** How far from a trunk it may be put down (cover). */
    public static final int COVER=8;

    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.SNOWSHOE_HARE,random);return mind;}
    private WaryGoal wary;
    private BlockPos form;
    private boolean alarm;
    private boolean browsing;
    private NibbleBark bark;
    private final HareAlarm warning=new HareAlarm();

    public SnowshoeHare(EntityType<? extends SnowshoeHare> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,HEALTH)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.FOLLOW_RANGE,18)
                .add(Attributes.SAFE_FALL_DISTANCE,4.0);
    }

    // ---------------------------------------------------------------- goals

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        WildCompanions.register(this,goalSelector);
        Minds.wire(this,mind(),goalSelector);
        // A patient hand can approach, but a real predator still takes priority.
        goalSelector.addGoal(0,new TemptGoal(this,1.03,stack->WildCompanions.likes(this,stack),false) {
            @Override public boolean canUse() {
                var threat=mind().threat();
                return hurtTime==0&&!isOnFire()&&!isInWater()&&!isInLava()&&!isPassenger()
                        &&(threat==null||threat instanceof Player)&&super.canUse()
                        &&player!=null&&!player.isSprinting()&&hasLineOfSight(player);
            }
        });
        // WATCH, FREEZE, BOLT in one goal; `Escape` null: it simply runs away.
        wary=new WaryGoal(this,mind(),RUN,null);
        goalSelector.addGoal(1,wary);
        goalSelector.addGoal(3,new RestGoal(this,this,this,.9,this::formNow,this::disturbed,()->FORM_LENGTH,FORM_BETWEEN));
        goalSelector.addGoal(4,new GrazeGoal(this,this,.8,this::wantsToGraze,this::worth,this::grazed));
        goalSelector.addGoal(5,bark=new NibbleBark());
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.8));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        SkinStates.init(data,SKIN);
        data.define(STATE,(byte)State.IDLE.ordinal());
        data.define(JINK,(byte)0);
        data.define(DOING,(byte)MobBehaviour.Doing.IDLE.ordinal());
        data.define(PHASE,(byte)0);
        data.define(THUMP_START,-1L);
    }
    /** A wild hare: no food, no breeding. */
    @Override public boolean isFood(ItemStack stack) {return false;}

    // ---------------------------------------------------------------- the coat

    /** The coat it wears (a discrete skin state; the renderer swaps the whole skin). */
    @Override public SeasonCoat.Coat coat() {return SkinStates.get(entityData,SKIN,SeasonCoat.Coat.values());}
    /** The coat for a local phase, the cell's coldest daily mean and a hare's identity bits: the rabbit's rule with a moult band.
     *  A cell whose coldest daily mean is not below freezing is SUMMER all year. */
    public static SeasonCoat.Coat coatNow(double localPhase,double coldestDailyMeanC,long identityBits) {
        return SeasonCoat.coatFor(localPhase,coldestDailyMeanC,identityBits);
    }
    private void readCoat() {
        var next=SeasonCoat.Coat.SUMMER;
        if(level() instanceof ServerLevel server&&Seasons.serviceEnabled()&&SeasonRules.effectsEnabled(server.getServer())) {
            var model=MobSpawns.planet(server);
            if(model!=null) {
                var air=FaunaClimate.at(server,blockPosition());
                next=coatNow(air.localPhase(),FaunaClimate.coldestDailyMean(server,model,blockPosition()),getUUID().getLeastSignificantBits());
            }
        }
        SkinStates.set(entityData,SKIN,next,SeasonCoat.Coat.values());
    }
    /** Whether the coat is read this tick: the hare's first ticks (a stocked hare must not wear the default skin for a minute) and then
     *  every {@link #COAT_EVERY}. */
    public static boolean coatDue(int tickCount,int id) {return tickCount<=1||(tickCount+id)%COAT_EVERY==1;}
    /** Test seam: wears a coat without reading the climate. */
    void wearCoat(SeasonCoat.Coat coat) {SkinStates.set(entityData,SKIN,coat,SeasonCoat.Coat.values());}

    /** Read the visible cover in this column, including generated and weather-owned snow. */
    public static boolean onSnow(LevelReader level,BlockPos feet) {
        return level.hasChunkAt(feet)&&(snowCover(level.getBlockState(feet))||snowCover(level.getBlockState(feet.below())));
    }
    private static boolean snowCover(BlockState state) {
        return state.getBlock() instanceof SnowLayerBlock||state.is(Blocks.SNOW_BLOCK)||state.is(Blocks.POWDER_SNOW)
                ||PowderSnowLayerBlock.isLayer(state)||SnowloggedVegetationBlock.localSnowLayers(state)>0;
    }
    public boolean onSnow() {return onSnow(level(),blockPosition());}
    /** Whether it is moving enough for a hunter to pick it out by the movement: a speed above a stroll's floor. */
    public static boolean movingAt(double horizontalSpeedSqr) {return horizontalSpeedSqr>.0036;}
    public boolean moving() {return movingAt(getDeltaMovement().horizontalDistanceSqr());}

    // ---------------------------------------------------------------- the hours, the diet, the form

    /** It lies up in a form while the sun is high (pure, on the share of the day, 0 sunrise). */
    public static boolean formHour(float withinDay) {return withinDay>=FORM_FROM&&withinDay<FORM_UNTIL;}
    private boolean formNow() {
        return !isBaby()&&mind().fear()<.3F&&formHour(Year.withinDay(level().getDefaultClockTime()));
    }
    private boolean disturbed() {return mind().fear()>=.3F||alarm||getLastHurtByMob()!=null;}
    private boolean wantsToGraze() {
        return !WildCompanions.bonded(this)&&!WildCompanions.eating(this)
                &&!formHour(Year.withinDay(level().getDefaultClockTime()))&&mind().hunger()>.3F&&!alarm;
    }
    /** What a patch is worth: grass, fern and flowers in a summer coat; saplings, sweet berry bush and dead bush in a winter one (a
     *  moulting hare takes either). Pure. */
    public static int worth(boolean winterDiet,boolean summerDiet,BlockState state) {
        boolean greens=state.is(Blocks.FERN)||state.is(Blocks.LARGE_FERN)||state.is(Blocks.TALL_GRASS)||state.is(Blocks.SHORT_GRASS)
                ||state.is(BlockTags.FLOWERS);
        if(winterDiet&&twigs(state)) return 3;
        if(greens&&summerDiet) return state.is(BlockTags.FLOWERS)||state.is(Blocks.FERN)?3:2;
        if(summerDiet&&(state.is(Blocks.GRASS_BLOCK)||state.is(Blocks.MOSS_BLOCK))) return 1;
        return 0;
    }
    private int worth(BlockState state) {
        var coat=coat();
        return worth(coat!=SeasonCoat.Coat.SUMMER,coat!=SeasonCoat.Coat.WINTER,state);
    }
    private void grazed(int worth) {mind().ate(blockPosition(),.12F*Math.max(1,worth));}
    private static boolean twigs(BlockState state) {
        return state.getBlock() instanceof net.minecraft.world.level.block.SaplingBlock
                ||state.is(Blocks.SWEET_BERRY_BUSH)||state.is(Blocks.DEAD_BUSH);
    }
    /** Standing plants may be nibbled in place even where a player cannot replace them. */
    public static boolean standingFood(BlockState plant) {
        return twigs(plant)||plant.is(BlockTags.FLOWERS)&&!plant.is(Blocks.WITHER_ROSE);
    }
    static boolean upright(SeasonCoat.Coat coat,BlockState plant) {
        return coat!=SeasonCoat.Coat.SUMMER&&twigs(plant);
    }
    /** The actual bite determines the pose even while the hare is still turning toward the plant. */
    public boolean grazePlant(BlockState plant) {
        browsing=upright(coat(),plant);
        return browsing;
    }

    /** A solid trunk is never a standable graze patch. Take a small winter bite from its exposed side. */
    static boolean barkFace(LevelReader level,BlockPos feet,Direction toward) {
        if(!toward.getAxis().isHorizontal()) return false;
        var log=feet.relative(toward);
        if(!level.hasChunkAt(log)||!level.hasChunkAt(feet)) return false;
        var bark=level.getBlockState(log);
        if(!(bark.is(Blocks.BIRCH_LOG)||bark.is(Blocks.SPRUCE_LOG))
                ||bark.getValue(RotatedPillarBlock.AXIS)!=Direction.Axis.Y||level.getBlockState(log.above())!=bark
                ||!soil(level.getBlockState(log.below()))) return false;
        var floor=level.getBlockState(feet.below());
        var air=level.getBlockState(feet);
        return (soil(floor)||floor.is(Blocks.SNOW_BLOCK))&&(air.isAir()||air.is(Blocks.SNOW))
                &&level.getBlockState(feet.above()).isAir();
    }
    private static boolean soil(BlockState s) {
        return s.is(Blocks.DIRT)||s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.PODZOL)||s.is(Blocks.COARSE_DIRT)||s.is(Blocks.MOSS_BLOCK);
    }

    final class NibbleBark extends Goal {
        // The upright muzzle reaches 3.5 model pixels. Leave clearance for the turn and the jaw.
        private static final double NEAREST=.245,FARTHEST=.28;
        private Direction toward;
        private BlockPos feet;
        private int next,elapsed,chewing;
        NibbleBark() {setFlags(java.util.EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean ready() {
            return !isBaby()&&coat()==SeasonCoat.Coat.WINTER&&canStamp()&&!mayBeLeashed()&&!isOnFire()
                    &&!isVehicle()&&hasPose(Pose.STANDING)&&!isSleeping()
                    &&doing()!=MobBehaviour.Doing.REST&&doing()!=MobBehaviour.Doing.SLEEP
                    &&!isInLove()&&wantsToGraze()&&mind().fear()<.2F&&(wary==null||wary.stage()==null);
        }
        private double barkGap() {
            return .5+(feet.getX()+.5-getX())*toward.getStepX()+(feet.getZ()+.5-getZ())*toward.getStepZ();
        }
        private boolean aligned() {
            return Math.abs((feet.getX()+.5-getX())*toward.getStepZ()+(feet.getZ()+.5-getZ())*toward.getStepX())<.28;
        }
        @Override public boolean canUse() {
            if(level().isClientSide()||tickCount<next) return false;
            next=tickCount+50;
            if(!ready()||moving()) return false;
            feet=blockPosition();
            for(var dir:Direction.Plane.HORIZONTAL) {
                toward=dir;
                if(barkGap()>=NEAREST&&aligned()&&barkFace(level(),feet,dir)) return true;
            }
            toward=null;
            return false;
        }
        @Override public void start() {
            elapsed=chewing=0;
            getNavigation().stop();
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return toward!=null&&elapsed<80&&ready()&&feet.equals(blockPosition())&&aligned()&&barkGap()>=NEAREST
                    &&(chewing==0||barkGap()<=FARTHEST&&!moving())&&barkFace(level(),feet,toward);
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            elapsed++;
            float yaw=toward.toYRot();
            float facing=Mth.approachDegrees(getYRot(),yaw,30);
            setYRot(facing);setYHeadRot(facing);setYBodyRot(facing);
            if(Math.abs(Mth.wrapDegrees(facing-yaw))>1) return;
            // A short step within the same cell, slowing before the nose reaches the bark.
            double gap=barkGap();
            if(gap>FARTHEST) {
                getMoveControl().setWantedPosition(getX()+(gap-.25)*toward.getStepX(),getY(),
                        getZ()+(gap-.25)*toward.getStepZ(),gap>.5?.64:.315);
                return;
            }
            if(getDeltaMovement().horizontalDistanceSqr()>.0001) return;
            if(++chewing==1) {setDoing(MobBehaviour.Doing.GRAZE);browsing=true;}
            if((chewing==12||chewing==32)&&level() instanceof ServerLevel server) {
                var fleck=new BlockParticleOption(ParticleTypes.BLOCK,server.getBlockState(feet.relative(toward)));
                server.sendParticles(fleck,getX()+(gap-.04)*toward.getStepX(),getY()+.21,
                        getZ()+(gap-.04)*toward.getStepZ(),2,.015,.015,.015,.006);
            }
            if(chewing==40) {
                grazed(1);
                next=tickCount+1200;
                stop();
            }
        }
        @Override public void stop() {
            if(toward==null) return;
            if(browsing) setDoing(MobBehaviour.Doing.IDLE);
            next=Math.max(next,tickCount+120);
            toward=null;
        }
    }
    @Override public BlockPos kept() {return form;}
    @Override public void keep(BlockPos pos) {form=pos;if(pos!=null) mind().shelterAt(pos);}

    // ---------------------------------------------------------------- what the goals set and the model reads

    @Override public void setDoing(MobBehaviour.Doing doing) {
        browsing=false; // including the head-down drift between patches
        if(entityData.get(DOING)!=(byte)doing.ordinal()) entityData.set(DOING,(byte)doing.ordinal());
    }
    @Override public MobBehaviour.Doing doing() {
        return MobBehaviour.Doing.values()[Math.clamp(entityData.get(DOING),0,MobBehaviour.Doing.values().length-1)];
    }
    @Override public void setDoingPhase(float phase) {
        byte v=(byte)Math.clamp((int)(phase*100),0,100);
        if(entityData.get(PHASE)!=v) entityData.set(PHASE,v);
    }
    public float phase() {return entityData.get(PHASE)/100F;}
    @Override public void setAlarm(boolean alarmed) {alarm=alarmed;}
    @Override public boolean alarmed() {return alarm;}
    /** Per-animal asymmetry in 0..1 (the common render field). */
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    /** The synced render state (page 9). */
    public State state() {return State.values()[Math.clamp(entityData.get(STATE),0,State.values().length-1)];}
    /** -1, 0 or 1: which way the body leans into a jink. */
    public int jink() {return switch(entityData.get(JINK)) {case 1->-1;case 2->1;default->0;};}

    /** The render state from what the hare is doing, pure. A thump in progress, then the wary stage (FLEE and BUNCH are the bolt),
     *  then a rest, then a graze (BROWSE when it is on a sapling or bush), then a hop or standing. */
    public static State stateFor(WaryGoal.Stage stage,int thump,MobBehaviour.Doing doing,float restPhase,boolean browsing,boolean moving) {
        if(thump>0) return State.THUMP;
        if(stage!=null) return switch(stage) {case WATCH->State.WATCH;case FREEZE->State.FREEZE;case FLEE,BUNCH->State.BOLT;};
        if(doing==MobBehaviour.Doing.REST) return restPhase>=SLEEP_FROM?State.SLEEP:State.FORM;
        if(doing==MobBehaviour.Doing.GRAZE) return browsing?State.BROWSE:State.GRAZE;
        return moving?State.HOP:State.IDLE;
    }

    // ---------------------------------------------------------------- the jink

    /** The period of a hare's jink: 8 to 14 ticks, its own (pure on its individual number 0..1). */
    public static int jinkPeriod(float individual) {
        return Math.clamp(JINK_LEAST+(int)(individual*(JINK_MOST-JINK_LEAST+1)),JINK_LEAST,JINK_MOST);
    }
    /** Which side the bolt pushes on this tick of the bolt: +1 then -1 then +1, each run {@link #jinkPeriod} ticks. Over a whole
     *  number of pairs of runs it sums to zero. */
    public static int jinkSide(int boltTick,float individual) {
        return (boltTick/jinkPeriod(individual))%2==0?1:-1;
    }
    private int boltTicks;

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) snowKick();
        else serverTick();
    }

    /** Start time travels with the state, so a tracker joining on the second beat sees just that beat. */
    public float thumpTicks(float partial) {
        long start=entityData.get(THUMP_START);
        return start<0?THUMP_TICKS:Math.clamp(level().getGameTime()-start+partial,0F,(float)THUMP_TICKS);
    }

    private boolean canStamp() {
        return isAlive()&&!isNoAi()&&onGround()&&!isPassenger()&&!isInWater()&&!isInLava()&&hurtTime==0;
    }

    /** A pair of loose snow crumbs at the striking foot. Only watching clients create them. */
    void snowKick() {
        if(state()!=State.THUMP||!canStamp()) return;
        long start=entityData.get(THUMP_START);
        if(start<0||!HareAlarm.impact(level().getGameTime()-start)) return;
        var foot=HareAlarm.foot(position(),yBodyRot);
        var at=BlockPos.containing(foot);
        if(!level().isLoaded(at)||!onSnow(level(),at)) return;
        var snow=new BlockParticleOption(ParticleTypes.BLOCK,Blocks.SNOW_BLOCK.defaultBlockState());
        for(int side=-1;side<=1;side+=2)
            level().addParticle(snow,foot.x,foot.y,foot.z,side*.035,.07,-side*.025);
    }

    private WaryGoal.Stage reaction() {
        var stage=wary==null?null:wary.stage();
        if(stage!=WaryGoal.Stage.FREEZE) return stage;
        var m=mind();
        return HareAlarm.reaction(stage,m.threatDistance(this),m.flightFrom(this,m.threat()),m.profile.wary(),m.fear(),m.how());
    }

    private boolean warningNow(WaryGoal.Stage stage) {
        long now=level().getGameTime();
        var m=mind();
        var threat=m.threat();
        boolean ready=stage==WaryGoal.Stage.WATCH&&canStamp()&&threat!=null&&threat.level()==level()
                &&!threat.isSpectator()&&!(threat instanceof Player player&&player.isCreative())
                &&m.threatAt()!=null&&m.how()!=Senses.Sense.TOLD&&m.how()!=Senses.Sense.NONE;
        if(warning.begin(now,stage,m.how(),ready)) {
            entityData.set(THUMP_START,now);
            FaunaVoice.say(this,"snowshoe_hare","thump",1F);
        }
        long start=entityData.get(THUMP_START);
        if(start<0) return false;
        if(!ready||now<start||now-start>=THUMP_TICKS) {
            entityData.set(THUMP_START,-1L);
            return false;
        }
        // The shared alarm normally starts only at high fear. The first tap warns kin earlier, once.
        if(now-start==HareAlarm.FIRST) {
            double reach=m.profile.wary();
            for(var e:level().getEntities(this,getBoundingBox().inflate(reach),e->e instanceof SnowshoeHare))
                if(e instanceof SnowshoeHare other&&other!=this&&other.isAlive()&&!other.isNoAi()
                        &&distanceToSqr(other)<=reach*reach&&other.mind().fear()<.7F&&other.mind().threat()==null)
                    other.mind().told(threat,m.threatAt());
        }
        return true;
    }

    /** The server's own work for one tick: the coat, the thump, the jink and the render state. */
    void serverTick() {
        if(bark!=null&&isNoAi()) bark.stop();
        if(coatDue(tickCount,getId())) readCoat();
        // A last running-only wary tick must not push a resting pet sideways.
        var stage=WildCompanions.bonded(this)||WildCompanions.eating(this)?null:reaction();
        int thump=warningNow(stage)?1:0;
        boolean bolting=stage==WaryGoal.Stage.FLEE;
        byte jink=0;
        if(bolting) {
            int side=jinkSide(boltTicks++,individual());
            jink=(byte)(side>0?2:1);
            if(onGround()) jinkPush(side);
        } else boltTicks=0;
        if(entityData.get(JINK)!=jink) entityData.set(JINK,jink);
        var next=stateFor(stage,thump,doing(),phase(),browsing,moving());
        if(entityData.get(STATE)!=(byte)next.ordinal()) entityData.set(STATE,(byte)next.ordinal());
    }
    /** A small sideways push across the line it is running on. */
    private void jinkPush(int side) {
        var d=getDeltaMovement();
        double len=Math.hypot(d.x,d.z);
        if(len<.05) return;
        setDeltaMovement(d.add(-d.z/len*JINK_PUSH*side,0,d.x/len*JINK_PUSH*side));
    }

    // ---------------------------------------------------------------- the leveret

    /** Whether a spawn is a leveret: in a summer coat only, one spawn in {@link #LEVERET_ONE_IN}. {@code roll} is a draw in 0..ONE_IN-1. */
    public static boolean leveretBorn(SeasonCoat.Coat coat,int roll) {return coat==SeasonCoat.Coat.SUMMER&&roll==0;}
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        if(group==null) group=new AgeableMob.AgeableMobGroupData(0F);
        var out=super.finalizeSpawn(level,difficulty,reason,group);
        readCoat();
        boolean wildSpawn=reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.CHUNK_GENERATION||reason==EntitySpawnReason.SPAWNER;
        if(wildSpawn&&!isBaby()&&leveretBorn(coat(),level.getRandom().nextInt(LEVERET_ONE_IN))) setAge(-24000);
        return out;
    }
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?LEVERET:super.getDefaultDimensions(pose);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var young=SnowshoeHareContent.SNOWSHOE_HARE.create(level,EntitySpawnReason.BREEDING);
        if(young!=null) young.setBaby(true);
        return young;
    }

    // ---------------------------------------------------------------- hurting, voices (hooks until MF-V2)

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()) setAlarm(true);
        return hurt;
    }
    /** MF-V2 voices (snowshoe_hare.md 8): hares are mostly silent. The thump is the hind-foot alarm; the scream is hurt or caught only, at most
     *  once per hare per {@link #SCREAM_GAP} ticks; the grunt is a doe's, rare, at dusk; the leveret has its own squeak and never a pitch-up. */
    public SoundEvent thumpSound() {return FaunaVoice.of("snowshoe_hare","thump");}
    /** A hare screams at most once a minute. */
    public static final int SCREAM_GAP=1200;
    private long screamAt=-SCREAM_GAP;
    /** Whether a scream is due: a minute has passed since the last. Pure. */
    public static boolean screamDue(long now,long last) {return now-last>=SCREAM_GAP;}
    /** A doe, from the UUID (the hare has no sex of its own to the render contract; half the hares are does). */
    public static boolean doe(java.util.UUID id) {return (id.getLeastSignificantBits()&1L)==0L;}
    /** Whether a hare may grunt now: a grown doe at dusk (the share of the day), and then only one roll in eight. Pure on the roll. */
    public static boolean gruntNow(boolean baby,boolean doe,float withinDay,int roll) {
        return !baby&&doe&&withinDay>=.50F&&withinDay<.58F&&roll==0;
    }
    @Override protected SoundEvent getHurtSound(DamageSource source) {
        if(isBaby()) return FaunaVoice.of("snowshoe_hare","leveret.squeak");
        if(!screamDue(tickCount,screamAt)) return null;
        screamAt=tickCount;
        return FaunaVoice.of("snowshoe_hare","scream");
    }
    @Override protected SoundEvent getDeathSound() {
        return FaunaVoice.of("snowshoe_hare",isBaby()?"leveret.squeak":"scream");
    }
    @Override protected SoundEvent getAmbientSound() {
        if(isBaby()) return random.nextInt(4)==0?FaunaVoice.of("snowshoe_hare","leveret.squeak"):null;
        return gruntNow(false,doe(getUUID()),Year.withinDay(level().getDefaultClockTime()),random.nextInt(8))
                ?FaunaVoice.of("snowshoe_hare","grunt"):null;
    }

    // ---------------------------------------------------------------- where it lives

    /** The spawn rule on its parts, pure: the sable's boreal column rule, solid ground (snow counts), and a trunk within {@link #COVER}. */
    public static boolean spawnAllowed(boolean hareColumn,boolean trunkNear) {return hareColumn&&trunkNear;}
    public static boolean checkSpawnRules(EntityType<SnowshoeHare> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND||reason==EntitySpawnReason.SPAWNER) return true;
        var planet=MobSpawns.planet(level);
        if(planet==null||!SnowshoeHareContent.hareWoodColumn(planet,pos.getX(),pos.getZ())) return false;
        if(!level.getBlockState(pos).isAir()||!level.getBlockState(pos.below()).isSolid()) return false;
        // At chunk generation the spawn step may read only its own chunk; in play, the whole ring (the sable's rule).
        boolean trunk=Trees.trunkNear(level,pos,COVER,6,level instanceof net.minecraft.server.level.WorldGenRegion)!=null;
        return spawnAllowed(true,trunk);
    }

    // ---------------------------------------------------------------- saving

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        mind().save(output);
        if(form!=null) {output.putInt("FormX",form.getX());output.putInt("FormY",form.getY());output.putInt("FormZ",form.getZ());}
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        freshCoat=false;
        super.readAdditionalSaveData(input);
        mind().load(input);
        form=input.getInt("FormY").isPresent()?new BlockPos(input.getIntOr("FormX",0),input.getIntOr("FormY",0),input.getIntOr("FormZ",0)):null;
        alarm=false;
    }
}
