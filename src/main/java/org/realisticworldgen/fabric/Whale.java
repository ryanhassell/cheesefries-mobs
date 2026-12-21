package org.realisticworldgen.fabric;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.mob.BlowGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.RideParentGoal;
import org.realisticworldgen.fabric.mob.WhaleRouteGoal;

/** R319. The great whale, and the thing it leaves when it dies.
 *
 *  <h2>What a player gets from it (R302)</h2>
 *  R319 answers this itself and the answer is unusual: "Whaling is not a use: what a player gets from a whale is the
 *  sight of it, and what its fall grows." So this animal has NO DROPS AT ALL -- its loot table is empty, and that is a
 *  deliberate statement rather than an omission. What it gives instead is two things a player can actually have: the
 *  SPOUT, which is visible from further away than anything else this mod draws and which means open ocean holds
 *  something; and the WHALE FALL, which is a place on the deep floor that grows food, scavengers and a bone field
 *  (see {@link WhaleFallBlocks}).
 *
 *  <h2>The animal</h2>
 *  <ul>
 *  <li>It crosses the ocean in unhurried arcs, along the roads of {@link WhaleRouteGoal} -- cold feeding water in the
 *      summer half of its own hemisphere's year, warm calving water in the winter half.</li>
 *  <li>It DIVES DEEP and comes up to BLOW ({@link BlowGoal}), several puffs in a row, then sounds again. The rhythm is
 *      slow on purpose: {@link #DOWN} ticks under and about {@link #UP} up, so a player who sees one spout has time to
 *      turn the boat before the next.</li>
 *  <li>It ROLLS -- a slow turn onto one side with a flipper out of the water -- and it BREACHES, which is the whole
 *      animal leaving the sea. Both happen independently of players: R319 asks for "rolling, breaching
 *      now and then", and a breach that only ever happened when a player was near would read as a trick.</li>
 *  </ul>
 *
 *  <h2>It is not a fight</h2>
 *  Fourteen blocks of animal with a two-hundred-point health pool would be a boss if anything made it one, so nothing
 *  does: it has no attack, no target goal and no anger. It is pushable and it pushes, which is the only way its size is
 *  ever felt, and a player who attacks one succeeds eventually and gets nothing for it but a whale fall, several
 *  hundred blocks down, that they will have to go and find.
 *
 *  <h2>Cheap</h2>
 *  The route samples the sea every few seconds. The breath has one box query per dive,
 *  and the spout is client-side particles near a player. */
public final class Whale extends Cetacean implements Mind.Holder,BlowGoal.Rises,RideParentGoal.Young {
    /** Everything the animal can be caught doing, which is also the list of animation states R334 asks for. */
    public enum Work {CRUISE,SOUND,RISE,BLOW,ROLL,BREACH,LUNGE,BUBBLES}
    private final WhaleBubbleCurtain curtain=new WhaleBubbleCurtain();
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Whale.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(Whale.class,EntityDataSerializers.BYTE);
    /** R378. How many breaths it has blown, counted and sent, so the client puts the spout up on the tick of the breath
     *  rather than guessing a rhythm -- the same counter {@link SeaOtter} keeps for its blows. */
    private static final EntityDataAccessor<Byte> BREATHS=SynchedEntityData.defineId(Whale.class,EntityDataSerializers.BYTE);

    // Transient tracked entity ID. Never write family animation to the save.
    private static final EntityDataAccessor<Integer> STROKE_GUIDE=SynchedEntityData.defineId(Whale.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> LEFT_ROLL=SynchedEntityData.defineId(Whale.class,EntityDataSerializers.BOOLEAN);
    private WhaleReply reply;
    public boolean leftRoll() {return entityData.get(LEFT_ROLL);}
    final WhaleCalfStroke strokes=new WhaleCalfStroke();
    private long motionTick=Long.MIN_VALUE;

    /** What one has. The health is large because the animal is, and for no other reason: nothing in this mod attacks it
     *  and there is nothing to win by killing it. It is slow -- R319's word is "unhurried" -- and a great whale's
     *  cruising speed really is a walking pace. */
    public static final double STAND=120,SWIM_SPEED=.85;
    /** The breath, in ticks. Fifty seconds down and about eight up, with {@link #BLOWS} puffs in those eight: the
     *  slowest clock of any animal in the mod, and the reason a spout is worth steering toward. */
    public static final int DOWN=1000,RISE_TICKS=90,UP=170,BLOWS=4;
    /** How often it rolls and how long a roll lasts, and the same for a breach. Both are rare: a player who sees a
     *  breach should have been watching for a while. */
    public static final int ROLL_EVERY=1100,ROLL_TICKS=110;
    public static final int BREACH_EVERY=3400,BREACH_TICKS=60;
    /** How hard a breach throws the animal. A rorqual clears the water with about two thirds of its body. R432: the
     *  model now TURNS UP ABOUT ITS TAIL as it pitches (WhaleModel keeps its lowest point on the floor of its box), so
     *  sixty degrees of pitch alone carries the head nine blocks up, and the fall back is the model swinging down onto
     *  its side about the same tail; the throw only has to bring the box two and a half blocks nearer the surface, and it
     *  must not take the box OUT, because nothing in the water brings it down again. At 1.15 it threw the whole box two
     *  blocks clear of the sea and the whole animal after it -- a whale in the air with nothing in the water. */
    public static final double BREACH_LIFT=.25;
    /** How long a whale lives before it dies of nothing at all, in ticks: at least one of the world's own years
     *  ({@link org.realisticworldgen.fabric.bird.BirdSeason#YEAR}) and up to half as long again. A world that has run
     *  for a while therefore has whale falls in it that no player caused, which is half of what makes a fall findable
     *  (the other half is {@link org.realisticworldgen.planet.WhaleFalls}, which sites them at worldgen).
     *
     *  REJECTED: a lifespan of eight in-game days with a fresh random draw EVERY TICK. Drawing every tick makes the
     *  death happen at the first tick the draw comes up short -- almost as soon as the age passes the floor -- so a
     *  whale a player had just found would roll over and sink within a couple of play sessions. The lifespan is now
     *  drawn once, kept, and saved, and a whale is one year's migration at the least. */
    public static final long OLD_AGE=org.realisticworldgen.fabric.bird.BirdSeason.YEAR,OLD_AGE_SPREAD=OLD_AGE/2;

    private BlowGoal breath;
    private WhaleRouteGoal route;
    final WhaleCalfPace rejoin=new WhaleCalfPace();
    // WildlifeCourtship supplies the actual parent's UUID on birth. The calf
    // swims under its own power and never mounts or steers the adult.
    private UUID escort;
    @Override public UUID parent() {return escort;}
    @Override public void setParent(UUID id) {escort=id;}
    boolean displaying() {return rollFor>0||breachFor>0;}
    /** SF2-40: what the lunge works when no baitball is worth it: a patch of krill (3+ swarms within 8). */
    public static final org.realisticworldgen.fabric.mob.LungeGoal.Finder KRILL_QUARRY=org.realisticworldgen.fabric.fauna.KrillQuarry::find;
    /** R349. The lunge through a baitball. */
    private org.realisticworldgen.fabric.mob.LungeGoal lunge;
    private int rollIn,rollFor,breachIn,breachFor;
    /** Ticks lived, and ticks this one will live. A spawned whale starts somewhere in its first year, so a world's
     *  whales do not all come to the end of their lives on the same day. */
    private long livedTicks,lifespan;
    /** Client only, eased: how far up it is, how far through a roll, how far through a breach, and how far into a
     *  lunge -- nose up and jaws wide -- and how swollen its throat is with what it took. */
    public float up,upO,roll,rollO,leap,leapO,lunging,lungingO,gulp,gulpO;
    /** R432. Client only: how it is really moving -- the turn it banks into, the effort its stroke follows, the stroke's
     *  own phase and its pitch. A hard turn is four degrees a tick; working speed is .15 of a block a tick, its cruise;
     *  the tail beats once in fourteen seconds at rest and once in seventy-four ticks at full effort -- under four
     *  seconds, a humpback's beat. */
    public final org.realisticworldgen.fabric.mob.SwimMotion motion=Swim.motion();
    /** Its swim's numbers on their own, so the studio can pose the stroke without loading the entity class. */
    public static final class Swim {
        private Swim() {}
        public static org.realisticworldgen.fabric.mob.SwimMotion motion() {
            return new org.realisticworldgen.fabric.mob.SwimMotion(4F,.15F,.022F,.085F);
        }
    }
    /** R432. How far under the surface the top of its box is held while it is up, in blocks (see {@link BlowGoal}). */
    public static final double SURFACED=.6;

    /** R433. What it knows, wants and fears ({@link Mind}): made on first asking, because the goals that read it are
     *  built inside the Mob constructor, before this class's own fields are. Server-side only in use. */
    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.WHALE,random);return mind;}
    public Whale(EntityType<? extends Whale> type,Level level) {
        super(type,level);
        // R349: a swim that goes where a goal sends it, path or no path (see SwimControl).
        moveControl=new org.realisticworldgen.fabric.mob.SwimControl<>(this,60,8,.02F,.1F);
        // R432: vanilla's swimming look control levels the pitch this control sets (see SwimControl.Look).
        lookControl=new org.realisticworldgen.fabric.mob.SwimControl.Look(this,8);
        rollIn=random.nextInt(ROLL_EVERY);
        breachIn=random.nextInt(BREACH_EVERY);
        lifespan=OLD_AGE+(long)(random.nextDouble()*OLD_AGE_SPREAD);
        livedTicks=(long)(random.nextDouble()*OLD_AGE);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,STAND)
                .add(Attributes.MOVEMENT_SPEED,SWIM_SPEED)
                .add(Attributes.FOLLOW_RANGE,32);
    }
    @Override protected PathNavigation createNavigation(Level level) {return new WaterBoundPathNavigation(this,level);}
    @Override protected void registerGoals() {
        // THE BREATH FIRST. An animal that has to come up for air and is forty metres down has one priority, and a
        // goal under the wandering would lose that argument at the worst moment -- the same reasoning the narwhal's
        // hole goal is placed by, for the same reason.
        breath=new BlowGoal(this,1.0,DOWN,RISE_TICKS,UP,BLOWS,SURFACED,
                ordinal->{
                    if(ordinal<0) {spout();return;}
                    setWork(switch(BlowGoal.Breath.values()[ordinal]) {
                        case DOWN->Work.SOUND;case RISING->Work.RISE;
                        case BLOWING->Work.BLOW;case SOUNDING->Work.SOUND;},0);
                },
                AtmosphereContent.voice("whale","blow"));
        goalSelector.addGoal(0,breath);
        // SF2-40: with no ball worth a lunge it works a patch of krill (3+ swarms within 8) the same way, taking 1-2 whole swarms.
        // R349. A BALL OUTRANKS THE ROAD. A rorqual on its way anywhere that hears a baitball goes to it, and nothing
        // but its breath takes it off one.
        lunge=new org.realisticworldgen.fabric.mob.LungeGoal(this,1.0,phase->{
            if(phase==org.realisticworldgen.fabric.mob.LungeGoal.Phase.NONE&&working()==Work.LUNGE) setWork(Work.CRUISE,0);
        },AtmosphereContent.voice("whale","breach"),KRILL_QUARRY);
        goalSelector.addGoal(1,lunge);
        // R433: a mind, and the one thing it moves off from: orcas it hears coming.
        Minds.wire(this,mind(),goalSelector).wary(1,1.2,Minds.AWAY_IN_WATER);
        route=new WhaleRouteGoal(this,()->rejoin.speed(this));
        goalSelector.addGoal(2,new WhaleCalfGoal(this));
        goalSelector.addGoal(3,route);
        goalSelector.addGoal(6,new RandomSwimmingGoal(this,1.0,40));
    }
    @Override public BlowGoal blowGoal() {return breath;}
    /** Whether it is on its way to the cold end of its road, for the studio and for anything that wants to say so. */
    public boolean feeding() {return route!=null&&route.feeding();}

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.CRUISE.ordinal());
        data.define(PHASE,(byte)0);
        data.define(BREATHS,(byte)0);
        data.define(STROKE_GUIDE,-1);
        data.define(LEFT_ROLL,false);
    }
    public Work working() {return Work.values()[Math.clamp(entityData.get(WORK),(byte)0,(byte)(Work.values().length-1))];}
    public float phase() {return entityData.get(PHASE)/100F;}
    /** The breath count. It wraps; only its CHANGING means anything. */
    public byte blows() {return entityData.get(BREATHS);}
    private void setWork(Work next,float phase) {
        if(working()!=next) entityData.set(WORK,(byte)next.ordinal());
        byte hundredths=(byte)Math.clamp(Math.round(phase*100),0,100);
        if(entityData.get(PHASE)!=hundredths) entityData.set(PHASE,hundredths);
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        serverStep();
        int guide=isBaby()&&isAlive()&&working()==Work.CRUISE&&!displaying()?strokes.guide(tickCount):-1;
        if(entityData.get(STROKE_GUIDE)!=guide)entityData.set(STROKE_GUIDE,guide);
    }

    private void serverStep() {
        // OLD AGE. A whale that has never met a player dies eventually and leaves a fall, which is the only way a
        // world that is being played in keeps making them. One decrement a tick and one comparison.
        if(++livedTicks>lifespan) {hurt(damageSources().starve(),getMaxHealth()*2);return;}
        float bubbles=curtain.tick(this,breachFor>0||rollFor>0);
        if(reply!=null&&!reply.waiting(level().getGameTime(),bubbles<0&&canReply()))reply=null;
        // R349. The lunge: the phase is the model's, and the jaw closes on the tick it swallowed.
        if(lunge!=null&&(lunge.phase()==org.realisticworldgen.fabric.mob.LungeGoal.Phase.LUNGE
                ||lunge.phase()==org.realisticworldgen.fabric.mob.LungeGoal.Phase.SETTLE)) {
            breachFor=rollFor=0;
            boolean up=lunge.phase()==org.realisticworldgen.fabric.mob.LungeGoal.Phase.LUNGE;
            setWork(Work.LUNGE,up?(lunge.gulped()?.5F+.2F*lunge.progress():.45F*lunge.progress()):.7F+.3F*lunge.progress());
            return;
        }
        // A display cannot hide a new breath or resume halfway through after a lunge.
        if(breath.breath()!=BlowGoal.Breath.DOWN||!isInWater()) breachFor=rollFor=0;
        // Neither display can outrank alarm, the approach under a fish ball or
        // a breath already due. The client eases out of the pose it actually saw.
        if(displaying()&&!readyToDisplay()) {
            breachFor=rollFor=0;
            setWork(Work.CRUISE,0);
            return;
        }
        if(breachFor>0) {
            setWork(Work.BREACH,1-breachFor/(float)BREACH_TICKS);
            if(--breachFor==0) setWork(Work.CRUISE,0);
            return;
        }
        if(rollFor>0) {
            setWork(Work.ROLL,1-rollFor/(float)ROLL_TICKS);
            if(--rollFor==0) setWork(Work.CRUISE,0);
            return;
        }
        // R432. THE BREATH IS A SEQUENCE and the model is told where in it the animal is: the rise, each blow and the roll
        // over the back that follows it, and the dive with the flukes coming clear. The work follows the breath every
        // tick, so nothing that ended while it was up can leave it drawn as cruising.
        if(breath!=null&&breath.breath()!=BlowGoal.Breath.DOWN) {
            setWork(switch(breath.breath()) {
                case RISING->Work.RISE;case BLOWING->Work.BLOW;default->Work.SOUND;},breath.progress());
            return;
        }
        // A clear patch of surface can bring the next roll forward, never add a second one.
        if(!isInWater()||isNoAi()) {setWork(Work.CRUISE,0);return;}
        if(--breachIn<=0) {
            breachIn=BREACH_EVERY+random.nextInt(BREACH_EVERY);
            if(readyToDisplay()&&canBreach()) {
                breachFor=BREACH_TICKS;
                reply=null;
                inviteRoll();
                setDeltaMovement(getDeltaMovement().add(getLookAngle().x*.35,BREACH_LIFT,getLookAngle().z*.35));
                playSound(AtmosphereContent.voice("whale","breach"),3F,.9F+random.nextFloat()*.2F);
                return;
            }
        }
        // Recheck after the delay. A turn may have put the splash on the
        // other side. An obstructed reply leaves the ordinary timer intact.
        boolean invited=reply!=null,answer=false,left=false;
        if(invited&&level().getGameTime()==reply.due()) {
            answer=WhaleReply.open(level(),reply.splash(),position(),getDeltaMovement(),yBodyRot);
            left=answer&&WhaleReply.left(reply.splash().subtract(position()),yBodyRot);
            reply=null;
        }
        if(--rollIn<=0||answer||(!invited&&earlySurfaceRoll())) {
            rollIn=ROLL_EVERY+random.nextInt(ROLL_EVERY);
            if(readyToDisplay()) {
                // Keep the side through the client's interrupted-pose release.
                entityData.set(LEFT_ROLL,left);
                rollFor=ROLL_TICKS;
                return;
            }
        }
        if(bubbles>=0) setWork(Work.BUBBLES,bubbles);
        else setWork(Work.CRUISE,(float)Math.min(1,getDeltaMovement().length()*5));
    }

    private boolean earlySurfaceRoll() {
        return surfaceWindow(rollIn)&&!isBaby()&&getScale()==1&&working()==Work.CRUISE
                &&readyToDisplay()&&surfaceLane(level(),position(),getDeltaMovement(),yBodyRot);
    }

    // Seven chances at most per normal interval. An invited roll starts at
    // 32..55 ticks, so a neighbour's reply always keeps its own timing.
    static boolean surfaceWindow(int remaining) {
        return remaining>=60&&remaining<=180&&remaining%20==0;
    }

    static boolean surfaceLane(LevelReader sea,Vec3 feet,Vec3 drift,float yaw) {
        return surfaceLane(sea,feet,drift,yaw,false);
    }

    static boolean surfaceLane(LevelReader sea,Vec3 feet,Vec3 drift,float yaw,boolean left) {
        var forward=Vec3.directionFromRotation(0,yaw);
        double speed=drift.dot(forward);
        if(speed<.035||speed>.16||Math.abs(drift.y)>.012
                ||Math.abs(drift.x*forward.z-drift.z*forward.x)>.035)return false;
        // The raised paddle trails a little behind the shoulder and reaches
        // three to four blocks out. Sample its path without directing the swim.
        var side=new Vec3(-forward.z,0,forward.x).scale(left?-1:1);
        var here=BlockPos.containing(feet.add(0,3.6,0));
        var peak=BlockPos.containing(feet.add(drift.scale(50)).add(side.scale(3.2)).subtract(forward)).atY(here.getY());
        var end=BlockPos.containing(feet.add(drift.scale(80)).add(side.scale(3.8)).subtract(forward)).atY(here.getY());
        if(!sea.hasChunkAt(here)||!sea.hasChunkAt(peak)||!sea.hasChunkAt(end))return false;
        return openPaddle(sea,here)&&openPaddle(sea,peak)&&openPaddle(sea,end);
    }

    private static boolean openPaddle(LevelReader sea,BlockPos cap) {
        for(int i=0;i<4;i++) {
            var state=sea.getBlockState(cap.below(i));
            if(!state.is(Blocks.WATER)||!state.getFluidState().isSource())return false;
        }
        for(int i=1;i<=3;i++)if(!sea.getBlockState(cap.above(i)).isAir())return false;
        return sea.canSeeSky(cap.above());
    }

    private boolean readyToDisplay() {
        return rollAllowed(isAlive()&&isInWater()&&!isNoAi()&&!isPassenger()&&!isVehicle(),
                hurtTime,getLastHurtByMob()!=null||getTarget()!=null||mind().threat()!=null,mind().fear(),
                breath.canUse(),lunge.phase());
    }

    static boolean rollAllowed(boolean free,int hurt,boolean danger,float fear,boolean due,
                               org.realisticworldgen.fabric.mob.LungeGoal.Phase feeding) {
        return free&&hurt==0&&!danger&&fear<.3F&&!due&&feeding==org.realisticworldgen.fabric.mob.LungeGoal.Phase.NONE;
    }

    /** A pocket under ice reads as a surface to a fluid-only test. Require open
     * water under the shoulders and room above for the raised head and back. */
    boolean canBreach() {
        var pos=new BlockPos.MutableBlockPos();
        for(int dx=-2;dx<=2;dx++) for(int dz=-2;dz<=2;dz++) {
            int x=getBlockX()+dx,z=getBlockZ()+dz;
            if(!level().hasChunk(x>>4,z>>4)) return false;
            for(int h=4;h<=12;h++) {
                pos.set(x,getBlockY()+h,z);
                if(h<7&&level().getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER)) continue;
                if(h==4||!level().getBlockState(pos).isAir()) return false;
            }
        }
        return true;
    }

    private boolean canReply() {
        return WhaleReply.candidate(isBaby(),getScale(),displaying()||working()!=Work.CRUISE)&&readyToDisplay();
    }

    /** One cruising neighbour can answer a breach with a delayed pectoral display.
     * This advances the existing roll timer. Feeding, breathing and escape take priority.
     * A roll never calls back, even in a tightly packed pod. */
    private void inviteRoll() {
        Whale nearest=null;
        double range=WhaleReply.RANGE*WhaleReply.RANGE;
        for(var other:level().getEntitiesOfClass(Whale.class,getBoundingBox().inflate(WhaleReply.RANGE))) {
            if(other==this||other.reply!=null||other.rollIn<=BREACH_TICKS)continue;
            double d=distanceToSqr(other);
            if(d<range&&other.canReply()&&WhaleReply.open(level(),position(),other.position(),
                    other.getDeltaMovement(),other.yBodyRot)) {
                nearest=other;
                range=d;
            }
        }
        if(nearest!=null)nearest.reply=new WhaleReply(position(),level().getGameTime()+32+random.nextInt(24));
    }

    /** THE SPOUT, on the tick a breath is taken. R319: "a visible spout that can be seen from far off."
     *
     *  The server only COUNTS the breath; the client draws it ({@code WhaleThrows}, R378). It used to send fifty-two
     *  particles itself, and that could never have been seen from far off: a server sends an ordinary particle to
     *  players within thirty-two blocks and no further, and the client drops one past thirty-two blocks of its camera
     *  anyway. A count is a byte to every player tracking the animal -- sixteen chunks for this one -- and the spout is
     *  then drawn in the client's own budget, at the water's own surface, out to where the whale can be seen at all. */
    private void spout() {
        if(!(level() instanceof ServerLevel)) return;
        entityData.set(BREATHS,(byte)(entityData.get(BREATHS)+1));
    }

    private final WhaleDisplay display=new WhaleDisplay();
    public WhaleDisplay.Release release(float partialTick) {
        return display.release(working(),partialTick);
    }

    /** Interpolate within one activity. Each activity owns its own clock. */
    public float visualPhase(float partialTick) {
        return display.phase(working(),phase(),partialTick);
    }

    private boolean steady() {
        return isAlive()&&isInWater()&&working()==Work.CRUISE&&hurtTime==0
                &&up<=.01F&&leap<=.01F&&roll<=.01F&&lunging<=.01F;
    }

    private void ease() {
        motion.tick(this);
        motionTick=level().getGameTime();
        int guide=entityData.get(STROKE_GUIDE);
        if(guide!=-1&&isBaby()&&steady()&&level().getEntity(guide) instanceof Whale adult
                &&!adult.isBaby()&&adult.steady()&&distanceToSqr(adult)<12*12
                &&(adult.motionTick==motionTick||adult.motionTick==motionTick-1))
            strokes.match(motion,getUUID(),adult.motion,adult.getUUID(),(int)(motionTick-adult.motionTick));
        else strokes.release(motion);
        upO=up;rollO=roll;leapO=leap;lungingO=lunging;gulpO=gulp;
        var work=working();
        // R349. Into a lunge fast -- it is a burst -- and out of it slowly as the animal settles; the throat fills on
        // the swallow and empties over several seconds, which is a rorqual straining the water back out.
        boolean lungingNow=work==Work.LUNGE;
        float p=phase();
        lunging=Math.clamp(lunging+Math.clamp((lungingNow&&p<.85F?1:0)-lunging,-.035F,.14F),0,1);
        gulp=Math.clamp(gulp+Math.clamp((lungingNow&&p>=.5F?1:0)-gulp,-.012F,.2F),0,1);
        float rising=work==Work.BLOW?1:work==Work.RISE?.6F:0;
        up=Math.clamp(up+Math.clamp(rising-up,-.03F,.03F),0,1);
        float rolling=work==Work.ROLL?1:0;
        roll=Math.clamp(roll+Math.clamp(rolling-roll,-.03F,.03F),0,1);
        display.tick(work,p,roll);
        float leaping=work==Work.BREACH?1:0;
        leap=Math.clamp(leap+Math.clamp(leaping-leap,-.12F,.12F),0,1);
    }

    // ---------------------------------------------------------------- spawning and dying

    /** R202, R319. Open ocean deep enough to swim ({@link MobSpawns#inWhaleWater}): the road, not a habitat band. A
     *  whale is the one animal in this mod that is MEANT to be almost anywhere at sea, because crossing the sea is what
     *  it does; what the rule refuses is the shelf, the sound and the lagoon. */
    public static boolean checkSpawnRules(EntityType<Whale> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return MobSpawns.inWhaleWater(level,pos);
    }
    /** THE FALL. Everything else about this animal is a picture; this is the part that stays in the world: its body
     *  sinks to the floor under where it died ({@link WhaleFallBlocks#sink}). R311 briefly took this over, so that one
     *  death event answered for a land carcass, a fish and a whale alike; with the carcass gone the whale sinks its own
     *  fall again, which is where it was and where it belongs. */
    @Override public void die(DamageSource source) {
        if(level() instanceof ServerLevel server&&!isRemoved()&&!dead)
            WhaleFallBlocks.sink(server,blockPosition(),isBaby());
        super.die(source);
    }
    /** R349. SWIMMING AS A SWIMMER. {@code LivingEntity}'s own water travel gives any mob a fixed two hundredths of a
     *  block a tick of push, whatever its speed -- the pace of a zombie wading -- so a whale crossed the sea at two
     *  blocks a second whatever its attributes said. This is the dolphin's travel: the push is the speed the move control
     *  asked for ({@link org.realisticworldgen.fabric.mob.SwimControl}), the water takes a tenth of it back each tick,
     *  and nothing sinks it, because it is not a fish. */
    @Override protected void travelInWater(net.minecraft.world.phys.Vec3 input,double gravity,boolean falling,double oldY) {
        moveRelative(getSpeed(),input);
        move(net.minecraft.world.entity.MoverType.SELF,getDeltaMovement());
        setDeltaMovement(getDeltaMovement().scale(.9));
    }
    @Override public boolean canBreatheUnderwater() {return true;}
    /** A whale lives for years and is never tidied away -- except one a baitball drew in from over the horizon
     *  (R349), once it is not at a ball any more: it goes back where it came from. */
    @Override public boolean removeWhenFarAway(double distance) {
        return entityTags().contains(Baitballs.DRAWN)&&(lunge==null||lunge.shoal()==null);
    }
    /** The lunge's own state, for a report. */
    public org.realisticworldgen.fabric.mob.LungeGoal lungeGoal() {return lunge;}
    @Override public boolean isPushable() {return true;}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected SoundEvent getAmbientSound() {return AtmosphereContent.voice("whale","song");}
    /** R398. Its own cry, not its breath: a whale that answered a harpoon with an ordinary blow said nothing a player
     *  could tell from breathing. */
    @Override protected SoundEvent getHurtSound(DamageSource source) {return AtmosphereContent.voice("whale","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("whale","death");}
    @Override protected float getSoundVolume() {return 2.4F;}
    @Override public int getAmbientSoundInterval() {return 340;}
    @Override protected void ageBoundaryReached() {
        super.ageBoundaryReached();
        // The constructor picks a random lifetime for wild adults only.
        if(isBaby()) livedTicks=0;
        else escort=null;
    }

    /** A calf is about half the animal and swims beside its mother. */
    private static final EntityDimensions CALF=EntityDimensions.scalable(1.8F,1.8F).withEyeHeight(1.3F);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {
        return isBaby()?CALF:super.getDefaultDimensions(pose);
    }
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if(isBaby()&&escort!=null) output.store("WhaleParent",UUIDUtil.CODEC,escort);
        output.putLong("WhaleAge",livedTicks);
        output.putLong("Lifespan",lifespan);
        mind().save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        // Before calves used vanilla Age, this species stored its lifetime there.
        // Preserve that long counter without turning old adults into resting parents.
        boolean legacy=input.getLong("WhaleAge").isEmpty()&&input.getLong("Lifespan").isPresent();
        if(legacy&&getAge()>0) setAge(0);
        livedTicks=legacy&&!isBaby()?Math.max(0,input.getLongOr("Age",0L)):input.getLongOr("WhaleAge",0L);
        lifespan=input.getLongOr("Lifespan",OLD_AGE+OLD_AGE_SPREAD/2);
        escort=isBaby()?input.read("WhaleParent",UUIDUtil.CODEC).orElse(null):null;
        mind().load(input);
        reply=null;
        rollFor=0;breachFor=0;
    }
}
