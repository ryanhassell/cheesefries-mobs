package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.DifficultyInstance;
import org.realisticworldgen.fabric.fauna.RareCoat;
import org.realisticworldgen.fabric.mob.GnawTreeGoal;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.WorksGoal;
import org.realisticworldgen.planet.Year;

/** R301. THE BEAVER: the animal that changes the world, which is the requirement and not a description of it.
 *
 *  R301 is the most ambitious animal in this mod and the reason is one clause: "It does what a beaver does, AND THE
 *  WORLD MUST CHANGE BECAUSE OF IT." Everything a beaver is asked for is a block operation on real terrain --
 *
 *  <ul>
 *  <li>FELLING, over several passes, leaving a waisted trunk, a pointed stump and a litter of chips, and dropping the
 *      tree toward the water where it lies as logs ({@link GnawTreeGoal});</li>
 *  <li>HAULING those logs to the works and building with them ({@link WorksGoal});</li>
 *  <li>DAMMING a channel narrow and shallow enough to hold ({@link BeaverWorks}, {@link BeaverDamBlock});</li>
 *  <li>THE POND, which is REAL TERRAIN: water laid block by block over the flat ground behind the dam, drowning the
 *      trees standing in it and leaving them bare ({@link BeaverPond});</li>
 *  <li>THE LODGE, with its doorway under the water, and the BRANCH RAFT beside it for the winter;</li>
 *  <li>REPAIRING the dam when it is broken, including by a player -- which is the same question as building it;</li>
 *  <li>and ABANDONING it when the wood round it runs out, after which the dam fails, the pond drains, and a flat wet
 *      BEAVER MEADOW of rich soil is left behind.</li>
 *  </ul>
 *
 *  <h2>The animal's own day, which is why a colony works "over days"</h2>
 *  A beaver is crepuscular: it works at dusk, through the night and into the dawn, and lies up in the lodge through
 *  the day ({@link #working}). That is not flavour -- it is what stretches a colony's building over several in-game
 *  days rather than one afternoon, so a player who finds a stream with beavers on it and comes back tomorrow sees the
 *  valley further along, which is what R301 means by "a player watches the valley change".
 *
 *  <h2>What it is worth (R302), and it is not its pelt</h2>
 *  The USE a beaver carries is the thing it makes. A pond is fresh water, deep water and a fish-holding pool put
 *  wherever the colony decided, high in a dry valley if that is where the stream is; and a beaver meadow, once the
 *  pond has drained, is the richest flat ground in a wood -- {@link net.minecraft.world.level.block.Blocks#DIRT} across the whole
 *  basin, cleared of trees, level, with the bare timber still standing in it. A player who finds a colony has found a
 *  water source and a farm that an animal is in the middle of building for them.
 *
 *  And they can AIM IT. {@link StreamLife#CASTOREUM} is the scent a beaver marks its own territory with, and a player
 *  who puts some on a bank tells the colony that this is their stream: the next site they choose is there. That is a
 *  real use of a real thing the animal makes, it costs the player a walk rather than a kill, and it turns the most
 *  ambitious animal in the mod into a tool.
 *
 *  <h2>The lodge keeps them, as a hive keeps bees</h2>
 *  From play: "beaver dams should behave like beehives". A colony lives IN its lodge ({@link BeaverLodgeBlockEntity}):
 *  a beaver goes home by day, between loads when it has been hauling, and at a run when it is frightened
 *  ({@link org.realisticworldgen.fabric.mob.HomeGoal}), and is taken out of the world while it is in; it comes out into
 *  the water beside the lodge when its hours come round and the bank is clear. A beaver with no lodge, or one whose lodge
 *  is full, lies up on the bank ({@link org.realisticworldgen.fabric.mob.RestGoal}). What the colony brings home fills the
 *  lodge's vent with peeled sticks and scent, and a player harvests that with shears ({@link BeaverLodgeVentBlock}). */
public final class Beaver extends Animal implements MobBehaviour.Busy,MobBehaviour.Keeps,WorksGoal.Works,
        org.realisticworldgen.fabric.mob.HomeGoal.Housed {
    // ---------------------------------------------------------------- what the client is told

    private static final EntityDataAccessor<Byte> DOING=SynchedEntityData.defineId(Beaver.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(Beaver.class,EntityDataSerializers.BYTE);
    /** Whether it has a log on its back. The model draws it, and it is the single clearest read a player gets on what
     *  a colony is doing from across a valley. */
    private static final EntityDataAccessor<Boolean> CARRYING=SynchedEntityData.defineId(Beaver.class,EntityDataSerializers.BOOLEAN);
    /** R378. Tail slaps, counted and sent. {@code DOING} goes to {@code THREAT} on a slap, but a working beaver's goal
     *  takes it straight back to {@code IDLE} on its next tick, which can be before the client has been told at all;
     *  a count cannot be taken back, so the splash goes up on every slap the server made and on no other tick. */
    private static final EntityDataAccessor<Byte> SLAPS=SynchedEntityData.defineId(Beaver.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> MEAL=SynchedEntityData.defineId(Beaver.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> MEAL_YAW=SynchedEntityData.defineId(Beaver.class,EntityDataSerializers.FLOAT);
    private BrowseGoal browse;
    private final BeaverWatch otters=new BeaverWatch();

    // ---------------------------------------------------------------- the numbers

    /** The hours a beaver works: dusk through the night to dawn. {@link Year#withinDay} runs 0 at dawn, .25 at noon,
     *  .5 at dusk and .75 at midnight, so work is everything outside the middle of the day. */
    public static final float WORK_FROM=.42F,WORK_TO=.96F;
    /** A tail slap: how far it carries, and how long the colony stays alarmed after one. R301 does not ask for it in
     *  words, but a beaver that saw a player and did nothing would be a rodent, and the slap is the one thing every
     *  person who has seen a beaver has seen it do. */
    public static final double SLAP_HEARD=24;
    public static final int ALARMED_FOR=200;
    /** How far a player has to be for the colony to go back to work. RL-19b: a walking player sets a beaver off at
     *  {@code SHY} (it was 8), a sprinting one at {@code SHY_SPRINT}, and a sneaking one only inside {@code SHY_SNEAK}. */
    public static final double SHY=5,SHY_SPRINT=10,SHY_SNEAK=3;
    /** RL-19b. How near this player has to be to set a beaver's tail off. Sneaking wins over sprinting (a sneaking player
     *  does not sprint), and is never beyond {@link #SHY_SNEAK}. Pure. */
    public static double shyRange(boolean sprinting,boolean sneaking) {
        return sneaking?SHY_SNEAK:sprinting?SHY_SPRINT:SHY;
    }

    private BeaverWorks.Site site;
    private BlockPos tree,felling,lodge,home,bed;
    private int crest=Integer.MIN_VALUE,crestAt,pondAt,woodAt,wood=99,alarmed;
    /** Logs put into the works since it was last home, and the tick it last came out: a beaver that has hauled
     *  {@link #HAUL_BEFORE_REST} goes home for a rest, and one that has been out a while brings wood in with it. */
    private int hauled,outSince;
    /** Set on the tick it goes into its lodge, just before it leaves the world: gone home, not vanished. */
    private boolean housed;
    /** Logs a beaver puts in before it goes home to eat and rest, and how long out counts as bringing wood home. */
    public static final int HAUL_BEFORE_REST=2,OUTING=2400;
    /** Client only: the eased pieces, so nothing switches on. */
    public float work,workO,haul,haulO,slap,slapO;

    public Beaver(EntityType<? extends Beaver> type,Level level) {
        super(type,level);
        // A beaver swims as well as it walks and had better not drown in its own pond.
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER,0);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER_BORDER,0);
        // R349: vanilla's walk on land and a real swim in the water (SwimControl).
        moveControl=org.realisticworldgen.fabric.mob.SwimControl.amphibious(this,85,10,
                org.realisticworldgen.fabric.mob.SwimControl.factor(SWIM_TOP,.19));
    }
    /** R349. Its top speed in the water, blocks a tick at a goal's speed of one: slow on land and a good deal quicker
     *  swimming, which is the animal. */
    public static final double SWIM_TOP=.17;

    public static AttributeSupplier.Builder createAttributes() {
        // Heavy for its size and slow on land, which is the animal: a beaver ashore is a thing that would rather be in
        // the water, and the speed is what makes a player able to watch one work.
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,14.0)
                .add(Attributes.MOVEMENT_SPEED,.19)
                .add(Attributes.ATTACK_DAMAGE,2.0)
                .add(Attributes.FOLLOW_RANGE,20)
                .add(Attributes.STEP_HEIGHT,1.0);
    }

    // ---------------------------------------------------------------- the goal list

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.4));
        // Home, as a bee goes home: by day, between loads, and at a run when frightened.
        goalSelector.addGoal(1,new org.realisticworldgen.fabric.mob.HomeGoal(this,this,this,1.0,1.5));
        // The two halves of the working life, in the order a colony needs them: wood in hand goes into the works
        // first, and a beaver with nothing to carry goes and cuts more.
        goalSelector.addGoal(2,new WorksGoal(this,this,this,1.0));
        // RL-19b: a daytime peek out of the lodge, to the raft or the dam, to sit and eat a stick.
        goalSelector.addGoal(2,new PeekGoal());
        // RL-21: the bark comes off a trunk before it is carried; ahead of felling, so a colony strips what lies before it cuts more.
        goalSelector.addGoal(3,new org.realisticworldgen.fabric.mob.StripLogGoal(this,this,1.0,this::wantsWood,this::colonyKeys,()->felling));
        goalSelector.addGoal(3,new GnawTreeGoal(this,this,kept(()->tree,p->tree=p),1.0,this::wants,p->felling=p,this::colonyKey));
        // No lodge, or no room in it: lie up on the bank through the day.
        goalSelector.addGoal(5,new org.realisticworldgen.fabric.mob.RestGoal(this,this,kept(()->bed,p->bed=p),.8,
                ()->!outHours(level())&&!roomAtHome(),()->alarmed>0,()->1200+random.nextInt(1200),200));
        goalSelector.addGoal(5,browse=new BrowseGoal());
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.7));
        goalSelector.addGoal(7,new LookAtPlayerGoal(this,Player.class,7F));
        goalSelector.addGoal(8,new RandomLookAroundGoal(this));
    }
    private static MobBehaviour.Keeps kept(java.util.function.Supplier<BlockPos> get,java.util.function.Consumer<BlockPos> set) {
        return new MobBehaviour.Keeps() {
            @Override public BlockPos kept() {return get.get();}
            @Override public void keep(BlockPos pos) {set.accept(pos);}
        };
    }
    @Override public BlockPos kept() {return tree;}
    @Override public void keep(BlockPos pos) {tree=pos;}

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DOING,(byte)MobBehaviour.Doing.IDLE.ordinal());
        data.define(PHASE,(byte)0);
        data.define(CARRYING,false);
        data.define(SLAPS,(byte)0);
        data.define(MEAL,-1L);
        data.define(MEAL_YAW,0F);
    }
    @Override public MobBehaviour.Doing doing() {
        return MobBehaviour.Doing.values()[Math.clamp(entityData.get(DOING),(byte)0,
                (byte)(MobBehaviour.Doing.values().length-1))];
    }
    @Override public void setDoing(MobBehaviour.Doing doing) {if(doing()!=doing) entityData.set(DOING,(byte)doing.ordinal());}
    @Override public void setDoingPhase(float phase) {entityData.set(PHASE,(byte)Math.clamp((int)(phase*100),0,100));}
    public float phase() {return Math.clamp(entityData.get(PHASE)/100F,0,1);}
    @Override public boolean carrying() {return entityData.get(CARRYING);}
    @Override public void carry(boolean carrying) {entityData.set(CARRYING,carrying);}
    /** How lately it slapped its tail, 1 on the tick and falling away: the client draws the slap and the ring. */
    public int alarmed() {return alarmed;}
    /** R378. The slap count. It wraps; only its CHANGING means anything. */
    public byte slaps() {return entityData.get(SLAPS);}
    public float mealTime(float partial) {
        return BeaverMeal.time(entityData.get(MEAL),level().getGameTime(),partial);
    }
    public float mealYaw() {return entityData.get(MEAL_YAW);}
    private void share(long start,float yaw) {
        entityData.set(MEAL_YAW,yaw);
        entityData.set(MEAL,start);
    }

    // ---------------------------------------------------------------- the colony's memory

    @Override public BeaverWorks.Site site() {return site;}
    /** RL-10: a beaver that lives in a lodge a player put down from an item never founds a colony. */
    private boolean tenant;
    @Override public boolean mayFoundColony() {return !tenant;}
    /** Set by the lodge each time the beaver comes out: whether the lodge it lives in was put down by a player. */
    public void tenant(boolean tenant) {this.tenant=tenant;}
    public boolean tenant() {return tenant;}
    @Override public void keepSite(BeaverWorks.Site site) {this.site=site;crest=Integer.MIN_VALUE;}
    @Override public BlockPos felling() {return felling;}
    @Override public void keepFelling(BlockPos pos) {felling=pos;}
    @Override public BlockPos lodge() {return lodge;}
    @Override public void keepLodge(BlockPos pos) {lodge=pos;}

    /** R302. A PLAYER HAS SPOKEN FOR A STRETCH OF WATER ({@link CastoreumItem}). The colony gives up the site it
     *  had and looks again from the mark -- which is all a scent mark ever does, and all it is allowed to do: if
     *  there is no channel near the mark that a dam would hold, the search finds nothing and the beavers go back to
     *  cutting wood where they were. */
    public void markedAt(BlockPos pos) {
        var found=BeaverWorks.findSite(level(),pos,WorksGoal.SITE_RANGE);
        if(found==null) return;
        site=found;lodge=null;crest=Integer.MIN_VALUE;
    }

    /** THE CREST, cached. It is asked every tick by the works goal and answered by reading four blocks, so it is read
     *  once a second and remembered -- which is also what makes a player's breach take effect within a second rather
     *  than instantly, and that is the right way round: the colony has to notice. */
    @Override public int crest() {
        if(site==null) return Integer.MIN_VALUE;
        if(crest==Integer.MIN_VALUE||tickCount-crestAt>20) {
            crest=BeaverWorks.crest(level(),site);
            crestAt=tickCount;
        }
        return crest;
    }

    /** Whether the colony still wants wood: while there is anything left to build, and while there is wood to build
     *  it with. A colony with a finished dam, a finished lodge and a full raft stops cutting, which is what keeps one
     *  from clearing a wood it does not need -- and is why a wood only runs out where a colony has really used it. */
    private boolean wants() {
        if(!working()) return false;
        // The forestry rules and caps (RIVER-LIFE 3.11): rule off, mob_griefing off, or the day's trees already felled.
        if(!BeaverForestry.mayCut((ServerLevel)level(),colonyKey())) return false;
        return wantsWood();
    }
    /** Whether anything is left to build, in working hours: wants() without the felling caps, which are a cap on TREES
     *  and must not stop the stripping and hauling of a trunk already down (RL-21). */
    private boolean wantsWood() {
        if(carrying()||!working()) return false;
        if(site==null) return true;
        return crest()<site.keystone().getY()+BeaverPond.RAISE_MOST
                ||lodge==null||!BeaverWorks.lodgeDone(level(),site,lodge,crest());
    }
    /** Every ledger key this colony's trunks may be listed under: its dam keystone, and the regions it and its last
     *  felling stand in (the same keys WorksGoal reads). */
    private long[] colonyKeys() {
        long here=BeaverForestry.wanderKey(blockPosition());
        long there=felling==null?here:BeaverForestry.wanderKey(felling);
        return site==null?new long[]{here,there}:new long[]{site.keystone().asLong(),here,there};
    }
    /** This colony's key in the forestry ledger: the dam keystone, or a region key while the beaver has no dam. */
    private long colonyKey() {
        return site!=null?site.keystone().asLong():BeaverForestry.wanderKey(blockPosition());
    }
    /** R301's own hours. A beaver works dusk to dawn and lies up by day; a colony's dam therefore goes up over several
     *  in-game days rather than one afternoon. Alarm stops work outright: a beaver that has just slapped its tail is
     *  not carrying logs about. */
    @Override public boolean working() {
        if(alarmed>0) return false;
        return outHours(level())&&(site==null||areaReady(site.keystone(),BeaverPond.DAM_WIDE)
                &&(lodge==null||homeReady(lodge)));
    }
    /** A beaver's hours, dusk to dawn, whatever it is doing: the lodge lets its colony out in them and keeps it in outside
     *  them. */
    public static boolean outHours(Level level) {
        float at=Year.withinDay(level.getDefaultClockTime());
        return at>=WORK_FROM&&at<=WORK_TO;
    }

    // ---------------------------------------------------------------- the lodge, as a hive

    /** A saved colony may be far from its beaver. Don't request terrain to check it. */
    private boolean areaReady(BlockPos at,int margin) {
        var chunks=level().getChunkSource();
        int x1=(at.getX()+margin)>>4,z1=(at.getZ()+margin)>>4;
        for(int x=(at.getX()-margin)>>4;x<=x1;x++)
            for(int z=(at.getZ()-margin)>>4;z<=z1;z++)
                if(chunks.getChunkNow(x,z)==null) return false;
        return true;
    }

    /** The mouth is up to three columns out and its water is one more beyond it. */
    @Override public boolean homeReady(BlockPos vent) {return areaReady(vent,4);}

    /** The lodge's vent, where the colony lives; found from the lodge's floor when it is not known, the vent being the
     *  top of the lodge's middle column. */
    @Override public BlockPos home() {
        if(home!=null&&!areaReady(home,0)) return null;
        if(home!=null&&level().getBlockState(home).getBlock() instanceof BeaverLodgeVentBlock) return home;
        home=null;
        if(lodge==null||!areaReady(lodge,0)) return null;
        for(int up=1;up<=BeaverPond.RAISE_MOST+BeaverPond.DAM_DEEP+6;up++) {
            var at=lodge.above(up);
            if(level().getBlockState(at).getBlock() instanceof BeaverLodgeVentBlock) return home=at;
        }
        return null;
    }
    /** Home by day, between loads, and when frightened. A log in its mouth goes into the works first at night; by day it
     *  goes into the lodge with it, as the colony's food. (The first version kept a beaver out while it was carrying, and
     *  one holding a log with nothing left to build held it all day on the bank: the smoke found it at noon, outside.) */
    @Override public boolean homing() {
        if(alarmed>0) return true;
        if(peekAt!=null) return false;      // out on a peek: home when it is over
        if(!outHours(level())) return true;
        return !carrying()&&hauled>=HAUL_BEFORE_REST;
    }
    @Override public boolean hurried() {return alarmed>0;}
    @Override public boolean housed() {return housed;}
    private boolean roomAtHome() {
        var at=home();
        return at!=null&&homeReady(at)&&level().getBlockEntity(at) instanceof BeaverLodgeBlockEntity lodge&&lodge.room();
    }
    /** Whether it brings wood in with it: it has hauled, or been out long enough to have fed and carried branches. */
    public boolean bringsHome() {return hauled>0||carrying()||tickCount-outSince>=OUTING;}
    /** It goes in: the lodge is now its home, the log it had is the colony's food, and it is out of the world. */
    public void goneHome(BlockPos vent) {home=vent;hauled=0;housed=true;carry(false);}
    /** It comes out of its lodge into the water beside it: that lodge is its home, and a beaver the world was made with
     *  learns its colony's dam from the planet as one put down near it would ({@link #adopt}). Its age runs on while it
     *  was in, as a bee's does. */
    public void cameOut(ServerLevel level,BlockPos vent,int ticksIn) {
        home=vent;housed=false;hauled=0;outSince=0;alarmed=0;
        if(lodge==null) {
            // The lodge's floor: the bed under its middle column, which is water to the crest three under the vent.
            var at=vent.below(3);
            for(int down=0;down<BeaverPond.RAISE_MOST+BeaverPond.DAM_DEEP+4&&BeaverPond.drownable(level.getBlockState(at));down++) at=at.below();
            lodge=at;
        }
        if(site==null) adopt(level);
        if(!isAgeLocked()) {
            int age=getAge();
            if(age<0) setAge(Math.min(0,age+ticksIn));else if(age>0) setAge(Math.max(0,age-ticksIn));
        }
    }
    // ---------------------------------------------------------------- the lodge's traffic (RL-19b)

    /** The ten ticks of the way out through a mouth: set by the lodge, spent in {@link #aiStep}. */
    private int exitTicks;
    private BeaverLodgeBlockEntity.ExitSounds surfacing;
    void shareSplash(BeaverLodgeBlockEntity.ExitSounds batch) {
        if(exitTicks>0)surfacing=batch;
    }
    private Direction exitOut=Direction.NORTH;
    private BlockPos exitFrom=BlockPos.ZERO;
    /** The peek: where it is going and for how long it sits there, -1 while it is still on its way. */
    private BeaverPeek peekAt;
    private int peekLeft=-1,peekWalking,peekFor=1;
    /** Ticks it sits eating a stick at the end of a peek: 200 to 400. Pure. */
    public static int peekSit(RandomSource random) {return 200+random.nextInt(201);}

    /** The lodge has put this beaver in a mouth: it pushes out for {@link BeaverLodgeBlockEntity#EXIT_TICKS} ticks. */
    public void leaving(Direction out) {
        surfacing=null;
        exitOut=out;exitTicks=BeaverLodgeBlockEntity.EXIT_TICKS;exitFrom=blockPosition();
    }
    /** One tick of the push: out at .15 and up at .06, bubbles on the way, and a splash where it surfaces two blocks out. */
    private void exitStep() {
        exitTicks--;
        setDeltaMovement(exitOut.getStepX()*.15,.06,exitOut.getStepZ()*.15);
        if(!(level() instanceof ServerLevel server)) return;
        if(exitTicks%3==0) server.sendParticles(net.minecraft.core.particles.ParticleTypes.BUBBLE,getX(),getY()+.4,getZ(),2,.12,.12,.12,.02);
        if(exitTicks==0) {
            var at=BeaverLodgeBlockEntity.splashAt(exitFrom,exitOut);
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.SPLASH,at.getX()+.5,getY()+.5,at.getZ()+.5,8,.3,.1,.3,.1);
            // Claim the sound at the surface, in case the first animal out never reaches it.
            if(surfacing==null||surfacing.first(at))
                server.playSound(null,at,net.minecraft.sounds.SoundEvents.PLAYER_SPLASH,SoundSource.NEUTRAL,.3F,1.4F);
            surfacing=null;
        }
    }
    /** Sent out of the lodge on a peek: picks the raft beside the lodge, else the water just above the dam. Returns
     *  whether there is anywhere to go (if not it is simply out, and goes home by its own thinking). */
    public boolean peek(ServerLevel level,BlockPos vent) {
        if(lodge==null||!lodge.atY(vent.getY()).closerThan(vent,4))return false;
        int y=vent.getY()-3;
        var dam=site==null?null:site.keystone().relative(site.toward()).atY(y);
        var upstream=BeaverWorks.inDam(site,lodge)?site.toward():null;
        peekAt=BeaverPeek.choose(lodge.atY(y),upstream,dam,pos->BeaverPeek.probe(level,pos));
        peekLeft=-1;peekWalking=0;peekFor=1;
        return peeking();
    }
    public boolean peeking() {return peekAt!=null;}

    static boolean bankFood(BlockState state) {
        return state.is(Blocks.SUGAR_CANE)||state.is(Blocks.LILY_PAD)||state.is(Blocks.SEAGRASS);
    }

    static boolean withinBite(BlockPos feet,BlockPos food) {
        return food!=null&&feet.getY()==food.getY()&&feet.distManhattan(food)==1;
    }

    private boolean steadyAtBank() {
        return isAlive()&&!isNoAi()&&onGround()&&!isInWater()&&!isInLava()&&hurtTime==0
                &&getScale()==1&&getNavigation().isDone()&&getDeltaMovement().horizontalDistanceSqr()<.0004
                &&getMainHandItem().isEmpty()&&getOffhandItem().isEmpty();
    }

    /** A short browse within reach of the bank. No path, harvest, drops or changes to the colony's supply. */
    private final class BrowseGoal extends net.minecraft.world.entity.ai.goal.Goal {
        private BlockPos food;
        private BlockState plant;
        private int checkAt,elapsed;
        private BeaverMeal offer;
        private Beaver giver;
        private long nextTaste;
        private boolean shared;

        BrowseGoal() {setFlags(java.util.EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean available() {
            return !housed&&!peeking()&&exitTicks==0&&!carrying()&&!homing()
                    &&!isPassenger()&&!isVehicle()&&!isLeashed()&&!isInLove()&&!isOnFire()&&!isUnderWater();
        }

        private boolean canTaste(Beaver adult) {
            return isBaby()&&BeaverMeal.pose(true,doing())&&steadyAtBank()&&available()
                    &&!adult.isBaby()&&BeaverMeal.pose(false,adult.doing())&&adult.steadyAtBank()
                    &&BeaverMeal.sameFamily(site==null?null:site.keystone(),adult.site==null?null:adult.site.keystone(),
                            lodge,adult.lodge)&&hasLineOfSight(adult);
        }

        /** Only the actual bank meal can offer a bite. Tree cutting, lodge
         * peeks and carrying a construction log use some of the same poses. */
        private void offerBite(ServerLevel level) {
            if(!steadyAtBank())return;
            long now=level.getGameTime();
            BrowseGoal closest=null;
            BeaverMeal bite=null;
            double best=3;
            for(var young:level.getEntitiesOfClass(Beaver.class,getBoundingBox().inflate(1.7),Beaver::isBaby)) {
                var goal=young.browse;
                double d=distanceToSqr(young);
                if(goal==null||d>=best||now<goal.nextTaste||goal.offer!=null&&goal.offer.fresh(now)
                        ||!BeaverMeal.inReach(position(),young.position())||!goal.canTaste(Beaver.this))continue;
                var meal=new BeaverMeal(getUUID(),now,position(),young.position());
                if(Math.abs(Mth.wrapDegrees(meal.bearing(false)-yBodyRot))>105
                        ||Math.abs(Mth.wrapDegrees(meal.bearing(true)-young.yBodyRot))>105
                        ||!meal.clear(this::openBank))continue;
                closest=goal;
                bite=meal;
                best=d;
            }
            if(closest!=null)closest.offer=bite;
        }

        private boolean openBank(BlockPos cell) {
            return level().isLoaded(cell)&&level().getBlockState(cell).getCollisionShape(level(),cell).isEmpty()
                    &&level().getFluidState(cell).isEmpty();
        }

        private boolean together(Beaver adult) {
            return adult.level()==level()&&adult.browse!=null&&adult.browse.feeding()
                    &&offer.stillHere(adult.position(),position())&&canTaste(adult)
                    &&offer.clear(this::openBank);
        }

        @Override public boolean canUse() {
            if(!(level() instanceof ServerLevel level))return false;
            if(isBaby()) {
                if(offer==null)return false;
                if(!offer.fresh(level.getGameTime())) {offer=null;return false;}
                return level.getEntity(offer.adult()) instanceof Beaver adult&&together(adult);
            }
            if(tickCount<checkAt) return false;
            checkAt=tickCount+80;
            if(!available()) return false;
            for(var side:Direction.Plane.HORIZONTAL) {
                var at=blockPosition().relative(side);
                if(!level().isLoaded(at)) continue;
                var state=level().getBlockState(at);
                if(bankFood(state)) {food=at;plant=state;return true;}
            }
            return false;
        }
        private boolean feeding() {
            return !isBaby()&&elapsed<40&&available()&&withinBite(blockPosition(),food)
                    &&level().isLoaded(food)&&level().getBlockState(food)==plant;
        }
        @Override public boolean canContinueToUse() {
            if(giver==null)return feeding();
            float time=mealTime(0);
            return time>=0&&giver.mealTime(0)==time&&together(giver);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            if(isBaby()) {
                var level=(ServerLevel)level();
                if(!(level.getEntity(offer.adult()) instanceof Beaver adult))return;
                giver=adult;
                long now=level.getGameTime();
                nextTaste=now+BeaverMeal.COOLDOWN;
                share(now,offer.bearing(true));
                adult.share(now,offer.bearing(false));
                return;
            }
            shared=false;
            checkAt=tickCount+1200;
            elapsed=0;
            getNavigation().stop();
            // The gnaw pose works for a nibble. Keep its phase still so it doesn't throw wood chips.
            setDoingPhase(0);
            setDoing(MobBehaviour.Doing.GNAW);
        }
        @Override public void tick() {
            if(!canContinueToUse()) {
                if(giver!=null)stop();
                else elapsed=40;
                return;
            }
            if(giver!=null) {
                if(mealTime(0)==BeaverMeal.PASS&&!giver.browse.shared&&level() instanceof ServerLevel server) {
                    // Redirect the second pair of plant flecks into the kit's bite.
                    giver.browse.shared=true;
                    var fleck=new BlockParticleOption(ParticleTypes.BLOCK,giver.browse.plant);
                    var from=offer.mouth(false);
                    var to=offer.mouth(true);
                    server.sendParticles(fleck,from.x,from.y,from.z,1,.01,.01,.01,.005);
                    server.sendParticles(fleck,to.x,to.y,to.z,1,.01,.01,.01,.005);
                }
                return;
            }
            getLookControl().setLookAt(food.getX()+.5,food.getY()+.2,food.getZ()+.5);
            elapsed++;
            if((elapsed==BeaverMeal.FIRST||elapsed==30&&!shared)&&level() instanceof ServerLevel server) {
                var mouth=getEyePosition().add(getLookAngle().scale(.5));
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,plant),
                        mouth.x,mouth.y-.06,mouth.z,2,.05,.03,.05,.01);
                if(elapsed==BeaverMeal.FIRST)offerBite(server);
            }
        }
        @Override public void stop() {
            entityData.set(MEAL,-1L);
            offer=null;
            if(giver!=null) {
                giver.entityData.set(MEAL,-1L);
                giver=null;
                return;
            }
            food=null;plant=null;
            if(doing()==MobBehaviour.Doing.GNAW) setDoing(MobBehaviour.Doing.IDLE);
        }
    }

    /** A resident on a short errand at the mooring. BROWSE uses the seated
     * gnaw pose without broadcasting the tree-cutting chip effects. */
    private final class PeekGoal extends net.minecraft.world.entity.ai.goal.Goal {
        PeekGoal() {setFlags(java.util.EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            if(peekAt==null||level().isClientSide()||exitTicks>0)return false;
            if(!available()||!peekAt.ready(level(),blockPosition()))peekAt=null;
            return peeking();
        }
        private boolean available() {
            return peekAt!=null&&alarmed==0&&isAlive()&&!isNoAi()&&!housed&&!carrying()&&!isPassenger()&&!isVehicle()
                    &&!isLeashed()&&!isOnFire()&&hurtTime==0&&getMainHandItem().isEmpty()&&getOffhandItem().isEmpty();
        }
        @Override public boolean canContinueToUse() {return available();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        private void swim() {
            var at=peekAt.at();
            getNavigation().moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,1.0);
        }
        @Override public void start() {swim();}
        @Override public void stop() {
            peekAt=null;
            if(doing()==MobBehaviour.Doing.BROWSE) {
                setDoing(MobBehaviour.Doing.IDLE);
                setDoingPhase(0);
            }
            getNavigation().stop();
        }
        @Override public void tick() {
            if(!available()) {stop();return;}
            var at=peekAt.at();
            if(peekLeft<0) {
                if(++peekWalking>600) {stop();return;}
                if(peekAt.close(position())&&!isUnderWater()) {
                    if(!peekAt.canNibble(level(),position(),getEyePosition(),false,0)) {stop();return;}
                    peekLeft=peekSit(getRandom());peekFor=peekLeft;getNavigation().stop();
                } else if(peekWalking%20==0) {
                    if(!peekAt.ready(level(),blockPosition())) {stop();return;}
                    if(getNavigation().isDone())swim();
                }
                return;
            }
            if(!peekAt.canNibble(level(),position(),getEyePosition(),isUnderWater(),peekFor-peekLeft+1)) {
                stop();return;
            }
            getLookControl().setLookAt(at.getX()+.5,at.getY()+.8,at.getZ()+.5);
            setDeltaMovement(getDeltaMovement().multiply(.2,1,.2));
            setDoing(MobBehaviour.Doing.BROWSE);
            setDoingPhase(1F-peekLeft/(float)peekFor);
            if(--peekLeft<=0)peekAt=null;
        }
    }

    /** Frightened: a lodge flushed or broken over its head. It slaps as it goes, and heads for home. */
    public void alarm() {alarm(true);}
    void alarm(boolean audible) {
        alarmed=ALARMED_FOR;
        setDoing(MobBehaviour.Doing.THREAT);
        entityData.set(SLAPS,(byte)(entityData.get(SLAPS)+1));
        float pitch=.95F+random.nextFloat()*.1F; // Keep each resident's random sequence.
        if(audible)level().playSound(null,blockPosition(),AtmosphereContent.voice("beaver","slap"),SoundSource.NEUTRAL,.65F,pitch);
    }
    /** WorksGoal: one more log into the works. */
    @Override public void delivered() {hauled++;}

    // ---------------------------------------------------------------- the pond, and the end of the colony

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!isLocalInstanceAuthoritative()) return;
        if(alarmed>0) alarmed--;
        if(exitTicks>0) exitStep();
        slapAt();
        if(alarmed>0&&peeking())peekAt=null;
        if(site==null) return;
        var server=(ServerLevel)level();
        // THE POND RISES. One whole layer of water every STEP_EVERY ticks, so a player on the bank watches it come up
        // a block at a time rather than finding it already there -- and never a column at a time, which is water
        // standing beside air. It runs whether or not the beaver is building, because the water behind a
        // finished course is not waiting for anybody.
        // ONE STEP A COLONY, not one a beaver: every animal of the colony asks, and only the first to ask in a step gets
        // it, so a pond fills at the rate the census reports whether a pair or a family of five is living on it.
        if(tickCount-pondAt>=BeaverPond.STEP_EVERY) {
            pondAt=tickCount;
            int to=areaReady(site.keystone(),BeaverPond.DAM_WIDE)?crest():Integer.MIN_VALUE;
            if(to>Integer.MIN_VALUE&&to>=site.keystone().getY()&&BeaverPond.due(site.keystone(),server.getGameTime())) {
                var plan=BeaverPond.plan(server,site.keystone(),site.toward(),site.shape(),to);
                // A pond that has stopped rising is full: the one moment its film of duckweed is seeded (RL-11).
                if(BeaverPond.fill(server,plan)==0) BeaverPond.seedDuckweed(server,plan,site.keystone());
            }
        }
        // AND THE WOOD RUNS OUT. Counted about every two minutes, on a lattice; when the circle round the colony is
        // down to a handful of standing trees the dam is marked failing and the colony's work is over.
        if(tickCount-woodAt>=BeaverWorks.COUNT_EVERY) {
            woodAt=tickCount;
            // The count can condemn the dam. Wait for the whole survey before making that decision.
            if(!areaReady(site.keystone(),BeaverWorks.WOOD_RANGE)) return;
            wood=BeaverWorks.woodLeft(server,site.keystone());
            // A stump older than 72,000 ticks grows its sapling back, on this same count (RIVER-LIFE 3.11).
            BeaverForestry.regrow(server,site.keystone().asLong());
            // And a colony that has felled its lifetime sixty has had its wood, as one with no wood left.
            if(wood<BeaverWorks.WOOD_GONE||BeaverForestry.exhausted(server,site.keystone().asLong())) {
                BeaverWorks.abandon(server,site);
                site=null;lodge=null;crest=Integer.MIN_VALUE;
            }
        }
    }

    /** THE TAIL SLAP. A player inside {@link #SHY} blocks of a working beaver gets the crack of a tail on water, every
     *  beaver in earshot dives and stops work, and the valley goes quiet -- which is the thing anybody who has been
     *  near beavers remembers, and is also a fair warning that a player is about to lose a night's building. */
    private void slapAt() {
        if(alarmed>0) return;
        // RL-19b: how near depends on the player's gait (walking 5, sprinting 10, sneaking 3).
        Player player=null;
        for(var p:level().players()) {
            if(p.isSpectator()) continue;
            double reach=shyRange(p.isSprinting(),p.isShiftKeyDown());
            if(distanceToSqr(p)<=reach*reach) {player=p;break;}
        }
        // RL-33. A visible river otter earns the existing tail animation only, never the player sound.
        if(player==null&&(exitTicks>0||!otters.visitor(this))) return;
        alarmed=ALARMED_FOR;
        setDoing(MobBehaviour.Doing.THREAT);
        entityData.set(SLAPS,(byte)(entityData.get(SLAPS)+1));
        if(player!=null) level().playSound(null,blockPosition(),AtmosphereContent.voice("beaver","slap"),SoundSource.NEUTRAL,.65F,
                .95F+random.nextFloat()*.1F);
        for(var other:level().getEntitiesOfClass(Beaver.class,getBoundingBox().inflate(SLAP_HEARD))) {
            other.alarmed=Math.max(other.alarmed,ALARMED_FOR);
            if(player==null) other.otters.heard();
        }
    }

    /** The client's eased state: nothing in this animal switches on. */
    private byte lastSlap;
    private int swing;
    // Transient client pose. Seed at the observed endpoint when tracking starts in the pond.
    private float stroke=-1,strokeO;
    private boolean bank,bankO;
    public float stroke(float partial) {
        return stroke<0?(isInWater()?1:0):Mth.lerp(partial,strokeO,stroke);
    }
    public float bank(float partial) {
        return stroke<0?(isInWater()?0:1):Mth.lerp(partial,bankO?1F:0F,bank?1F:0F);
    }
    private void ease() {
        boolean dry=!isInWater();
        float target=dry?0:1;
        bankO=stroke<0?dry:bank;
        bank=dry;
        strokeO=stroke<0?target:stroke;
        stroke=Mth.approach(strokeO,target,.25F);
        workO=work;haulO=haul;slapO=slap;
        var doing=doing();
        float wantWork=doing==MobBehaviour.Doing.GNAW||doing==MobBehaviour.Doing.BUILD
                ||doing==MobBehaviour.Doing.BROWSE?1:0;
        float wantHaul=carrying()?1:0;
        // A warning can last longer than the stroke. Always return the paddle to the surface.
        if(slaps()!=lastSlap) {
            lastSlap=slaps();
            if(tickCount>1)swing=7;
        }
        work+=(wantWork-work)*.20F;
        haul+=(wantHaul-haul)*.16F;
        slap=switch(swing) {
            case 7 -> .52F;
            case 6 -> .88F;
            case 5 -> 1F;
            case 4 -> .76F;
            case 3 -> .24F;
            case 2 -> -.10F;
            default -> 0;
        };
        if(swing>0)swing--;
    }

    // ---------------------------------------------------------------- the rest of an animal

    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var kit=StreamLife.BEAVER.create(level,EntitySpawnReason.BREEDING);
        // A kit is born into its parents' colony, which is what makes a colony a colony rather than two animals.
        if(kit!=null&&other instanceof Beaver mate) {kit.site=site!=null?site:mate.site;kit.tenant=tenant||mate.tenant;}
        return kit;
    }
    @Override public boolean isFood(net.minecraft.world.item.ItemStack stack) {
        return stack.is(net.minecraft.world.item.Items.STICK)||stack.is(net.minecraft.tags.ItemTags.LOGS);
    }
    /** A beaver put down near a colony the world started with belongs to it: it adopts that dam as its own site and that
     *  lodge as its own, so it keeps a pond the player can find with {@code /planet locate beaver_dam} rather than
     *  starting another one beside it. */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,
                                                  EntitySpawnReason reason,SpawnGroupData data) {
        if(site==null) adopt(level);
        return super.finalizeSpawn(level,difficulty,reason,data);
    }
    /** The colony the world started with nearest this beaver, within {@link #ADOPT}: its dam, and its lodge and the vent
     *  on it if it has one. */
    private void adopt(ServerLevelAccessor level) {
        var planet=MobSpawns.planet(level);
        var colony=planet==null?null:org.realisticworldgen.planet.BeaverColonies.of(planet).nearest(getBlockX(),getBlockZ(),ADOPT);
        if(colony==null) return;
        site=new BeaverWorks.Site(new BlockPos(colony.keyX,colony.keyY,colony.keyZ),
                Direction.getNearest(colony.towardX,0,colony.towardZ,Direction.NORTH),colony.shape);
        if(colony.hasLodge()) {
            if(lodge==null) lodge=new BlockPos(colony.lodgeX,colony.lodgeY,colony.lodgeZ);
            if(home==null) home=new BlockPos(colony.lodgeX,colony.crest+3,colony.lodgeZ);
        }
        crest=Integer.MIN_VALUE;
    }
    /** How far from a colony's dam a beaver put down still belongs to it, in blocks. */
    public static final int ADOPT=48;

    /** R398. Its own voice, which is a soft nasal whine and not the fox's it borrowed. */
    /** R349. A BEAVER SWIMS. Under vanilla's water travel, two hundredths of push scaled down by a land speed of .19, it made two
     *  thousandths of a block a tick when sent anywhere on water, measured in the smoke: an animal that lives in its
     *  pond could not cross it.
     *  The dolphin's travel ({@link org.realisticworldgen.fabric.mob.SwimControl#swim}) with vanilla's own small
     *  weight in water, which its float answers. */
    @Override protected void travelInWater(net.minecraft.world.phys.Vec3 input,double gravity,boolean falling,double oldY) {
        org.realisticworldgen.fabric.mob.SwimControl.swim(this,input,.005);
    }
    @Override protected SoundEvent getAmbientSound() {return AtmosphereContent.voice("beaver","hum");}
    @Override protected SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {return AtmosphereContent.voice("beaver","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("beaver","death");}
    @Override public int getAmbientSoundInterval() {return 340;}
    @Override protected float getSoundVolume() {return .48F;}

    /** R202, R301. The colony's country: a wooded valley with a SMALL STREAM in it, from boreal forest to temperate
     *  broadleaf -- read from the planet model rather than from a biome name, for the reason every rule in
     *  {@link MobSpawns} gives. */
    public static boolean checkSpawnRules(EntityType<Beaver> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        if(!level.getBlockState(pos.below()).isSolid()) return false;
        return MobSpawns.inBeaverValley(level,pos);
    }

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if(site!=null) {
            output.putInt("DamX",site.keystone().getX());
            output.putInt("DamY",site.keystone().getY());
            output.putInt("DamZ",site.keystone().getZ());
            output.putInt("DamToward",site.toward().get2DDataValue());
            output.putInt("DamShape",site.shape());
        }
        if(lodge!=null) {
            output.putInt("LodgeX",lodge.getX());output.putInt("LodgeY",lodge.getY());output.putInt("LodgeZ",lodge.getZ());
        }
        if(felling!=null) {
            output.putInt("CutX",felling.getX());output.putInt("CutY",felling.getY());output.putInt("CutZ",felling.getZ());
        }
        if(home!=null) {
            output.putInt("HomeX",home.getX());output.putInt("HomeY",home.getY());output.putInt("HomeZ",home.getZ());
        }
        output.putInt("Hauled",hauled);
        if(tenant) output.putBoolean("Tenant",true);
        output.putBoolean("Carrying",carrying());
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        // Only the lodge writes this flag. Ordinary saves and legacy residents keep their own ID.
        var id=getUUID();
        boolean piebald=RareCoat.present(id);
        boolean stored=input.getBooleanOr(BeaverLodgeBlockEntity.LODGED_PIEBALD,piebald);
        if(stored!=piebald) setUUID(RareCoat.forRelease(id,stored));
        int x=input.getIntOr("DamX",Integer.MIN_VALUE);
        if(x==Integer.MIN_VALUE) site=null;
        else {
            // A dam saved before the arch has no shape: it gets the seeded default of its keystone (BV-2).
            var key=new BlockPos(x,input.getIntOr("DamY",0),input.getIntOr("DamZ",0));
            site=new BeaverWorks.Site(key,Direction.from2DDataValue(input.getIntOr("DamToward",0)),
                    input.getIntOr("DamShape",BeaverPond.defaultShape(key)));
        }
        int lx=input.getIntOr("LodgeX",Integer.MIN_VALUE);
        lodge=lx==Integer.MIN_VALUE?null:new BlockPos(lx,input.getIntOr("LodgeY",0),input.getIntOr("LodgeZ",0));
        int cx=input.getIntOr("CutX",Integer.MIN_VALUE);
        felling=cx==Integer.MIN_VALUE?null:new BlockPos(cx,input.getIntOr("CutY",0),input.getIntOr("CutZ",0));
        int hx=input.getIntOr("HomeX",Integer.MIN_VALUE);
        home=hx==Integer.MIN_VALUE?null:new BlockPos(hx,input.getIntOr("HomeY",0),input.getIntOr("HomeZ",0));
        hauled=input.getIntOr("Hauled",0);
        tenant=input.getBooleanOr("Tenant",false);
        carry(input.getBooleanOr("Carrying",false));
        crest=Integer.MIN_VALUE;tree=null;alarmed=0;
    }
}
