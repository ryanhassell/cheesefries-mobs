package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.DuckweedBlock;
import org.realisticworldgen.fabric.RiverOtter;
import org.realisticworldgen.fabric.mob.BaskGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.ReturnToWaterGoal;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.function.Predicate;

/** SMALL FAUNA 2.19 (SF-19). The painted turtle: a small pond turtle with a smooth dark shell edged in red, yellow stripes on the
 *  head and red ones on the legs. On a sunny day, rows of them lie out on logs and rocks at the water's edge, legs and necks
 *  stretched; when something comes near the nearest one slides off into the water with a plop and the rest follow one by one;
 *  they dive to the bed and come up again a few minutes later; and they forage on the bottom.
 *
 *  It is its OWN class (vanilla's {@code Turtle} brings beach eggs and a home beach this animal does not have), a
 *  {@link PathfinderMob} on {@link AmphibiousPathNavigation}. What it does, by goal priority:
 *  <ol>
 *  <li><b>Slide off</b> ({@link SlideOffGoal}). {@link #watch} looks for a person or a hunter every {@link #WATCH_EVERY} ticks, only
 *      while it is out of the water, and only in the one box of {@link #ALARM_REACH} (a person who sneaks is only a threat
 *      inside {@link #ALARM_REACH_SNEAK}). The turtle that sees one sets a CASCADE going ({@link #alarm}): of the baskers within
 *      {@link #CASCADE_REACH} the one nearest the threat goes at once and the rest follow in order of distance from it, each
 *      {@link #GAP_MIN} to {@link #GAP_MAX} ticks after the one before ({@link #cascadeDelays}). A turtle that is not yet
 *      due keeps basking. The slide is a push toward the nearest open water, with the plop hook ({@link #plopVoice}).</li>
 *  <li><b>Dive</b> ({@link DiveGoal}). In the water after a slide it goes down to the bed and stays within a hand of it, then
 *      {@link #DIVE_MIN} to {@link #DIVE_MAX} ticks after the slide it rises to the surface again.</li>
 *  <li><b>Snap</b> at a shrimp swarm the food web lists ({@link SnapPreyGoal}, bed only).</li>
 *  <li><b>Bask</b> (the shared {@link BaskGoal}, SF-3). On a sunny day it hauls out on a block of the {@code turtle_bask} tag at
 *      the water's edge, in a row with the others, {@link BaskGoal#SPACING} apart along the log, facing the sun.</li>
 *  <li><b>Return</b> to the water if it is ashore and not basking; <b>nibble</b> duckweed (cosmetic: the block is never
 *      removed or changed); <b>paddle</b> about in the water.</li>
 *  </ol>
 *  It eats nothing but shrimp and is eaten by nothing in the mod ({@link FoodWeb}). It carries no item and drops none.
 *
 *  Bounded like every stocked small animal: stocked, not persistent, never saved unless a name tag asked it to stay
 *  ({@link SmallFauna}). Costs: one box scan per {@link #WATCH_EVERY} ticks while ashore and none in the water; the cascade's
 *  own scan once per alarm. The duckweed look samples {@link #NIBBLE_SAMPLES} blocks once per {@link #NIBBLE_EVERY} ticks.
 *  On a miss it may reach for a lily pad at the surface or tug seagrass at its beak on the bed.
 *
 *  Render contract (2.3 and 2.19): {@link #individual}, {@link #inWater}, {@link #swim}, {@link #flee}, {@link #variant}, and
 *  the public eased floats {@link #bask} (0..1 legs out), {@link #neck} (0..1 neck stretched), {@link #slide} (0..1 through the
 *  slide), each with its previous value ({@link #baskO} ...) for the renderer to interpolate. */
public final class PaintedTurtle extends PathfinderMob implements Mind.Holder,SmallFauna,BaskGoal.Basker {
    /** What it is doing, synced as a byte. */
    public enum Work {IDLE,BASK,SLIDE,DIVE,FORAGE}

    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(PaintedTurtle.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(PaintedTurtle.class,EntityDataSerializers.BYTE);

    // ---------------------------------------------------------------- the numbers of 2.19
    public static final double MAX_HEALTH=6,MOVEMENT_SPEED=.14;
    /** How often it looks for a threat (ticks), how far (blocks), and how far when the person sneaks. */
    public static final int WATCH_EVERY=20,ALARM_REACH=8,ALARM_REACH_SNEAK=4;
    /** The cascade: baskers within this of the one that saw the threat go too, this many ticks apart (inclusive). */
    public static final int CASCADE_REACH=4,GAP_MIN=5,GAP_MAX=12;
    /** After a slide: how long until it comes up (ticks, inclusive), and the longest it will try to slide. */
    public static final int DIVE_MIN=200,DIVE_MAX=400,SLIDE_TRIES=80;
    /** The slide's push (blocks per tick), the reach of the search for the water it slides into, and ticks of the slide animation. */
    public static final double SLIDE_PUSH=.13;
    public static final int SLIDE_REACH=5,SLIDE_TICKS=10;
    /** The speed (blocks per tick) it rises to the surface at after a dive. */
    public static final double RISE=.06;
    /** Nibbling duckweed: a look every this many ticks, this many random samples of the water round it, how long it nibbles. */
    public static final int NIBBLE_EVERY=160,NIBBLE_SAMPLES=24,NIBBLE_TICKS=60,NIBBLE_REACH=6;
    /** How far a basking turtle looks (blocks) for a person to be alarmed by, as a box. */
    public static final double BOX_UP=2;

    /** What it hauls out on: the {@code turtle_bask} tag. A seam only so a test (whose registries carry vanilla's tags but not the mod's)
     *  can name logs; nothing else writes it. */
    static Predicate<net.minecraft.world.level.block.state.BlockState> baskSurface=s->s.is(SmallFaunaContent.TURTLE_BASK);

    private boolean stocked;
    /** The game tick at which it must slide off, or -1. Server only. */
    private long slideAt=-1;
    /** The game tick at which a dive ends (it then rises), or -1 for no dive. Server only. */
    private long submergeUntil=-1;
    /** Times it has come back up from a dive (a test reads it). */
    private int resurfaced;
    private Mind mind;
    /** Client only, the render contract, eased, with the previous value. */
    public float bask,baskO,neck,neckO,slide,slideO,swimE,swimEO,tug,tugO;

    @Override public boolean checkSpawnObstruction(net.minecraft.world.level.LevelReader level) {
        return org.realisticworldgen.fabric.mob.WaterSpawn.fits(this,level);
    }

    public PaintedTurtle(EntityType<? extends PaintedTurtle> type,Level level) {
        super(type,level);
        setPathfindingMalus(PathType.WATER,0F);
        setPathfindingMalus(PathType.DOOR_IRON_CLOSED,-1F);
        setPathfindingMalus(PathType.DOOR_WOOD_CLOSED,-1F);
        setPathfindingMalus(PathType.DOOR_OPEN,-1F);
        moveControl=new Paddle(this);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED)
                .add(Attributes.STEP_HEIGHT,1.0);
    }
    @Override protected PathNavigation createNavigation(Level level) {return new AmphibiousPathNavigation(this,level);}
    /** It breathes for minutes at a time, as a turtle does: no choking goal, no drowning. */
    @Override public boolean canBreatheUnderwater() {return true;}
    /** Nothing in the water pushes it but the mod's own river current ({@code RiverEntityCurrent}, coupling .05). */
    @Override public boolean isPushedByFluid() {return false;}

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.PAINTED_TURTLE,random);return mind;}

    @Override protected void registerGoals() {
        Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(1,new SlideOffGoal());
        goalSelector.addGoal(2,new DiveGoal());
        goalSelector.addGoal(3,new SnapPreyGoal(this,e->true,1.2,1200,2400,true));
        goalSelector.addGoal(4,new BaskGoal(this,this,BaskGoal.Rules.turtle(s->baskSurface.test(s))));
        goalSelector.addGoal(5,new ReturnToWaterGoal(this,1.0,16,()->false));
        goalSelector.addGoal(6,new NibbleGoal());
        goalSelector.addGoal(7,new PaddleGoal());
        goalSelector.addGoal(8,new RandomLookAroundGoal(this));
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.IDLE.ordinal());
        data.define(PHASE,(byte)0);
    }

    // ---------------------------------------------------------------- stocked, saved

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** A stocked turtle is never written to a chunk unless something asked it to stay (a name tag). */
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }

    /** The stock places it; a spawn egg and a command may put it in any water (or on land: it walks to the water). */
    public static boolean checkSpawnRules(EntityType<PaintedTurtle> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND) return true;
        return level.getFluidState(pos).is(FluidTags.WATER);
    }
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData group) {
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        return super.finalizeSpawn(level,difficulty,reason,group);
    }

    // ---------------------------------------------------------------- what the goals set and the model reads

    public Work working() {return Work.values()[Math.clamp(entityData.get(WORK),0,Work.values().length-1)];}
    /** 0 to 100 through the slide. During FORAGE, 1 and 2 mark the two seagrass tugs. */
    public int phase() {return entityData.get(PHASE);}
    private void work(Work w) {if(w!=working()) entityData.set(WORK,(byte)w.ordinal());}
    private void setPhase(int p) {if(p!=phase()) entityData.set(PHASE,(byte)Math.clamp(p,0,100));}

    /** {@link BaskGoal.Basker}: lying out on its log, legs out and neck stretched. */
    @Override public void bask(boolean on) {
        var w=working();
        if(on) {if(w==Work.IDLE) work(Work.BASK);}
        else if(w==Work.BASK) work(Work.IDLE);
    }
    /** The basking goal gives its spot up when this turtle's own slide is due. */
    @Override public boolean disturbed() {return working()==Work.SLIDE||slideDue();}

    /** The slide is due: it has been scheduled and its time has come. */
    public boolean slideDue() {return slideAt>=0&&level().getGameTime()>=slideAt;}
    /** The game tick it is due to slide, or -1. */
    public long slideAt() {return slideAt;}
    public long submergeUntil() {return submergeUntil;}
    public int resurfaced() {return resurfaced;}

    // ---------------------------------------------------------------- the render contract (2.3, 2.19)

    /** 0..1 from the UUID, for asymmetry. */
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    public boolean inWater() {return isInWater();}
    /** 0..1: the swim cycle's speed. */
    public float swim() {return isInWater()?Math.clamp((float)getDeltaMovement().horizontalDistance()/.08F,0F,1F):0F;}
    /** 0..1: 1 through the slide off the log. */
    public float flee() {return working()==Work.SLIDE?1F:0F;}
    public int variant() {return 0;}

    // ---------------------------------------------------------------- pure rules (the tests)

    /** Whether something at {@code distance} alarms a basker: a person who sneaks only within {@link #ALARM_REACH_SNEAK}, a
     *  person who does not, or a hunter, within {@link #ALARM_REACH}. */
    public static boolean alarms(boolean player,boolean sneaking,double distance) {
        return distance<=(player&&sneaking?ALARM_REACH_SNEAK:ALARM_REACH);
    }
    /** The ticks after the alarm at which each of {@code n} baskers slides, in the order they go: the first at once, each
     *  next {@link #GAP_MIN} to {@link #GAP_MAX} after the one before. */
    public static int[] cascadeDelays(int n,RandomSource random) {
        var out=new int[Math.max(0,n)];
        for(int i=1;i<out.length;i++) out[i]=out[i-1]+GAP_MIN+random.nextInt(GAP_MAX-GAP_MIN+1);
        return out;
    }
    /** How many ticks before the end of its dive a turtle must start up to be at the surface at the end: {@code blocks} of water to rise
     *  through at {@link #RISE} a tick (never negative). */
    public static int riseLead(double blocks) {return (int)Math.ceil(Math.max(0,blocks)/RISE);}
    /** The ticks of a dive, in [{@link #DIVE_MIN}, {@link #DIVE_MAX}]. */
    public static int diveTicks(RandomSource random) {return DIVE_MIN+random.nextInt(DIVE_MAX-DIVE_MIN+1);}

    /** What frightens a basking turtle: a person who is not a spectator, the otter and the small hunters. */
    public static final Predicate<Entity> THREATS=e->e instanceof Player p&&!p.isSpectator()||e instanceof RiverOtter||Minds.SMALL_HUNTERS.test(e);

    /** The nearest water a slide can go into: a water block whose column is open to the air (not the water under the log), within
     *  {@link #SLIDE_REACH} blocks across and four down, one up; null for none. */
    public static BlockPos openWater(LevelReader level,BlockPos from) {
        var cursor=new BlockPos.MutableBlockPos();
        BlockPos best=null;double closest=Double.MAX_VALUE;
        for(int dx=-SLIDE_REACH;dx<=SLIDE_REACH;dx++) for(int dz=-SLIDE_REACH;dz<=SLIDE_REACH;dz++) for(int dy=-4;dy<=1;dy++) {
            cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
            if(dy==-4&&!level.hasChunkAt(cursor)) break;
            double flat=dx*dx+dz*dz;
            double d=flat+Math.abs(dy)*.25;
            if(d>=closest||!openColumn(level,cursor)) continue;
            closest=d;best=cursor.immutable();
        }
        return best;
    }
    /** Caller has checked the chunk. Waterlogged solids can block the entry or the route to the surface. */
    private static boolean openColumn(LevelReader level,BlockPos at) {
        if(!level.getFluidState(at).is(FluidTags.WATER)) return false;
        var up=at.mutable();
        for(int i=0;i<=24;i++,up.move(0,1,0)) {
            if(!level.getBlockState(up).getCollisionShape(level,up).isEmpty()) return false;
            var fluid=level.getFluidState(up);
            if(!fluid.is(FluidTags.WATER)) return fluid.isEmpty();
        }
        return false;
    }
    /** The y a turtle stands at on the bed under {@code from} (the bottom of the lowest water block in the column), or
     *  {@code from}'s own y when it is not in water. */
    public static double bedY(LevelReader level,BlockPos from) {
        var cursor=from.mutable();
        int y=from.getY();
        for(int i=0;i<40&&level.getFluidState(cursor.setY(y)).is(FluidTags.WATER);i++) y--;
        return y+1;
    }
    /** The y of the water's surface over {@code from} (the top of the highest water block in the column). */
    public static double surfaceY(LevelReader level,BlockPos from) {
        var cursor=from.mutable();
        int y=from.getY();
        for(int i=0;i<40&&level.getFluidState(cursor.setY(y+1)).is(FluidTags.WATER);i++) y++;
        return y+.88;
    }

    // ---------------------------------------------------------------- the day

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        behave();
    }
    /** The server half of a tick apart from vanilla's: the threat look, every {@link #WATCH_EVERY} ticks, only while it is out of
     *  the water, not already going, and not diving. Public so the tests, which have no ServerLevel, can drive it. */
    public void behave() {
        if((tickCount+getId())%WATCH_EVERY!=0) return;
        if(!cascadeable()) return;
        watch();
    }
    /** It could be told to slide: alive, out of the water (or lying on its log), not already scheduled, sliding or diving. */
    public boolean cascadeable() {
        if(!isAlive()||slideAt>=0) return false;
        var w=working();
        if(w==Work.SLIDE||w==Work.DIVE) return false;
        return w==Work.BASK||!isInWater();
    }
    /** One look at the people and hunters round it: ONE box of {@link #ALARM_REACH}, the only entity query of the animal. */
    public void watch() {
        var box=getBoundingBox().inflate(ALARM_REACH,BOX_UP,ALARM_REACH);
        Entity threat=null;double nearest=Double.MAX_VALUE;
        for(var other:level().getEntitiesOfClass(LivingEntity.class,box,e->e!=this&&e.isAlive()&&THREATS.test(e))) {
            double d=Math.sqrt(distanceToSqr(other));
            if(!alarms(other instanceof Player,other.isShiftKeyDown(),d)||d>=nearest) continue;
            nearest=d;threat=other;
        }
        if(threat!=null) alarm(threat.position());
    }
    /** Starts the cascade round this turtle for a threat at {@code from}: of the turtles within {@link #CASCADE_REACH} that
     *  can slide, the one nearest the threat goes now and the others after it in order of distance from it. Returns how many
     *  were scheduled. */
    public int alarm(Vec3 from) {
        long now=level().getGameTime();
        var group=new ArrayList<PaintedTurtle>();
        if(cascadeable()) group.add(this);
        for(var other:level().getEntitiesOfClass(PaintedTurtle.class,getBoundingBox().inflate(CASCADE_REACH,BOX_UP,CASCADE_REACH),
                t->t!=this&&t.cascadeable())) group.add(other);
        if(group.isEmpty()) return 0;
        var first=group.stream().min(Comparator.comparingDouble(t->t.position().distanceToSqr(from))).orElseThrow();
        group.remove(first);
        group.sort(Comparator.comparingDouble(t->t.distanceToSqr(first)));
        group.add(0,first);
        var delays=cascadeDelays(group.size(),random);
        for(int i=0;i<group.size();i++) group.get(i).slideAt=now+delays[i];
        return group.size();
    }

    /** The slide's plop, once per turtle off its log: the voice is {@code turtle.plop}. */
    protected SoundEvent plopVoice() {return org.realisticworldgen.fabric.AtmosphereContent.voice("turtle","plop");}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.PAINTED_TURTLE_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.PAINTED_TURTLE_DEATH;}
    /** No ambient sound: no loops, no idle noise. */
    @Override protected SoundEvent getAmbientSound() {return null;}

    private void plop() {
        var sound=plopVoice();
        if(sound!=null&&!level().isClientSide()) playSound(sound,.5F,.9F+random.nextFloat()*.4F);
        if(level() instanceof ServerLevel server) server.sendParticles(ParticleTypes.SPLASH,getX(),getY()+.1,getZ(),6,.2,.05,.2,.05);
    }
    private void beginDive() {
        work(Work.DIVE);setPhase(0);
        submergeUntil=level().getGameTime()+diveTicks(random);
    }

    /** The client eases every part of the render contract, so nothing the model draws snaps. */
    private void ease() {
        baskO=bask;neckO=neck;slideO=slide;swimEO=swimE;
        swimE=approach(swimE,isInWater()?1:0,.1F);   // SF-28: the swim pose eases in and out of the water
        var w=working();
        bask=approach(bask,w==Work.BASK?1:0,.06F);
        tugO=tug;
        tug=TurtleMeadow.ease(tug,w,phase());
        neck=approach(neck,w==Work.BASK?1:w==Work.FORAGE?.5F:0,.08F);
        slide=w==Work.SLIDE?phase()/100F:approach(slide,0,.2F);
    }
    private static float approach(float value,float target,float rate) {return value+Math.clamp(target-value,-rate,rate);}

    // ---------------------------------------------------------------- the swim

    /** Neutral in the water with a very slight sink, so a turtle at rest settles on the bed and the goals that want it up or
     *  down just set the vertical motion. */
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        moveRelative(.1F,input);
        move(MoverType.SELF,getDeltaMovement());
        var v=getDeltaMovement().scale(.9);
        setDeltaMovement(v.x,v.y-.004,v.z);
    }

    /** The turtle's own move control: forward by the speed the navigation asks, a little up or down toward a wanted point. */
    private static final class Paddle extends MoveControl<PaintedTurtle> {
        Paddle(PaintedTurtle turtle) {super(turtle);}
        @Override public void tick() {
            if(mob.isInWater()) mob.setDeltaMovement(mob.getDeltaMovement().add(0,.004,0));
            else if(mob.onGround()) mob.setSpeed(Math.max(mob.getSpeed()/2F,.06F));
            if(operation==Operation.MOVE_TO&&!mob.getNavigation().isDone()) {
                double dx=wantedX-mob.getX(),dy=wantedY-mob.getY(),dz=wantedZ-mob.getZ();
                double d=Math.sqrt(dx*dx+dy*dy+dz*dz);
                if(d<1e-5) {mob.setSpeed(0F);return;}
                dy/=d;
                float yaw=(float)(Mth.atan2(dz,dx)*57.2957763671875)-90F;
                mob.setYRot(rotlerp(mob.getYRot(),yaw,90F));
                mob.yBodyRot=mob.getYRot();
                float speed=(float)(speedModifier*mob.getAttributeValue(Attributes.MOVEMENT_SPEED));
                mob.setSpeed(Mth.lerp(.125F,mob.getSpeed(),speed));
                mob.setDeltaMovement(mob.getDeltaMovement().add(0,mob.getSpeed()*dy*.1,0));
            } else mob.setSpeed(0F);
        }
    }

    // ---------------------------------------------------------------- the goals only this animal has

    /** Off the log into the water, when this turtle's turn in the cascade has come. */
    private final class SlideOffGoal extends Goal {
        private BlockPos water;
        private int tries;
        SlideOffGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.JUMP,Flag.LOOK));}
        @Override public boolean canUse() {return isAlive()&&!isPassenger()&&slideDue();}
        @Override public boolean canContinueToUse() {
            return working()==Work.SLIDE&&water!=null&&isAlive()&&!isPassenger()&&!isInWater()&&tries<SLIDE_TRIES
                    &&blockPosition().distSqr(water)<=2*SLIDE_REACH*SLIDE_REACH+16
                    &&level().hasChunkAt(water)&&openColumn(level(),water);
        }
        @Override public void start() {
            slideAt=-1;tries=0;
            plop();
            if(isInWater()) {water=null;beginDive();return;}
            water=openWater(level(),blockPosition());
            if(water==null) {work(Work.IDLE);return;}
            work(Work.SLIDE);setPhase(0);
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            tries++;
            setPhase(Math.min(100,tries*100/SLIDE_TICKS));
            double dx=water.getX()+.5-getX(),dz=water.getZ()+.5-getZ();
            double flat=Math.sqrt(dx*dx+dz*dz);
            var v=getDeltaMovement();
            if(flat>.05) setDeltaMovement(dx/flat*SLIDE_PUSH,v.y,dz/flat*SLIDE_PUSH);
            float yaw=(float)(Mth.atan2(dz,dx)*57.2957763671875)-90F;
            setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        }
        @Override public void stop() {
            water=null;
            if(working()==Work.SLIDE) {
                if(isAlive()&&!isPassenger()&&isInWater()) beginDive();
                else {work(Work.IDLE);setPhase(0);}
            }
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
    }

    /** Down to the bed, there until the dive is over, then up to the surface. */
    private final class DiveGoal extends Goal {
        private boolean rising;
        private double bed,top;
        private int look;
        DiveGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {return isAlive()&&submergeUntil>=0&&isInWater();}
        @Override public boolean canContinueToUse() {return isAlive()&&submergeUntil>=0&&(isInWater()||rising);}
        @Override public void start() {rising=false;look=0;measure();getNavigation().stop();}
        private void measure() {bed=bedY(level(),blockPosition())+.02;top=surfaceY(level(),blockPosition());}
        @Override public void tick() {
            // requiresUpdateEveryTick: a dive that ended last tick must not run once more (no stray rise impulse).
            if(submergeUntil<0) return;
            if(look++>=20) {look=0;measure();}
            long now=level().getGameTime();
            var v=getDeltaMovement();
            // The dive ends with the turtle back at the surface at its time: it starts up early enough to get there.
            if(!rising&&now>=submergeUntil-riseLead(top-getY())) rising=true;
            if(rising) {
                setDeltaMovement(v.x*.8,RISE,v.z*.8);
                if(getY()+getBbHeight()>=top-.05) {
                    submergeUntil=-1;rising=false;resurfaced++;
                    work(Work.IDLE);setPhase(0);
                }
            } else {
                double dy=Math.clamp((bed-getY())*.2,-.07,.07);
                setDeltaMovement(v.x*.8,dy,v.z*.8);
            }
        }
        @Override public void stop() {
            if(submergeUntil>=0&&!isInWater()) {submergeUntil=-1;if(working()==Work.DIVE) work(Work.IDLE);}
            rising=false;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
    }

    /** Try duckweed, then a lily pad, then seagrass at the beak. Leave all three intact. */
    private final class NibbleGoal extends Goal {
        private BlockPos weed,tuft;
        private TurtleLilyPad pad;
        private int nibbling;
        private int left;
        private long next;
        NibbleGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            if(!isAlive()||isPassenger()||!isInWater()||working()!=Work.IDLE||submergeUntil>=0) return false;
            long now=level().getGameTime();
            if(now<next) return false;
            next=now+NIBBLE_EVERY+random.nextInt(NIBBLE_EVERY);
            weed=look();
            pad=weed==null&&calmAtPad()?TurtleLilyPad.ahead(level(),position(),getYRot(),getDeltaMovement()):null;
            tuft=weed==null&&pad==null&&calmOnBed()?TurtleMeadow.contact(level(),position(),yBodyRot,getDeltaMovement()):null;
            return weed!=null||pad!=null||tuft!=null;
        }
        private boolean calmOnBed() {
            return calmAtPad()&&isUnderWater()&&!isLeashed()&&!isNoAi()&&getScale()==1
                    &&getLastHurtByMob()==null&&mind().threat()==null;
        }
        private boolean calmAtPad() {
            return TurtleLilyPad.calm(working(),hurtTime,mind().fear(),slideAt,submergeUntil)&&!isVehicle();
        }
        /** A few random samples of the water round it, the first duckweed block found. */
        private BlockPos look() {
            var cursor=new BlockPos.MutableBlockPos();
            for(int i=0;i<NIBBLE_SAMPLES;i++) {
                cursor.set(blockPosition().getX()+random.nextInt(2*NIBBLE_REACH+1)-NIBBLE_REACH,blockPosition().getY()+random.nextInt(5)-1,
                        blockPosition().getZ()+random.nextInt(2*NIBBLE_REACH+1)-NIBBLE_REACH);
                if(level().hasChunkAt(cursor)&&level().getBlockState(cursor).getBlock() instanceof DuckweedBlock) return cursor.immutable();
            }
            return null;
        }
        @Override public boolean canContinueToUse() {
            if(tuft!=null)return left>0&&isAlive()&&!isPassenger()&&isInWater()&&calmOnBed();
            if(pad!=null) return left>0&&isAlive()&&!isPassenger()&&isInWater()&&calmAtPad()
                    &&pad.inReach(position(),getDeltaMovement())&&(nibbling<0||pad.atRim(position()));
            return weed!=null&&isAlive()&&!isPassenger()&&isInWater()&&left>0&&working()!=Work.SLIDE
                    &&blockPosition().distSqr(weed)<=2*NIBBLE_REACH*NIBBLE_REACH+9
                    &&level().hasChunkAt(weed)&&level().getBlockState(weed).getBlock() instanceof DuckweedBlock;
        }
        @Override public void start() {
            if(tuft!=null) {
                getNavigation().stop();
                left=TurtleMeadow.DURATION;
                return;
            }
            if(pad!=null) {
                getNavigation().stop();
                left=NIBBLE_TICKS;
                nibbling=-1;
                return;
            }
            left=NIBBLE_TICKS+(int)Math.round(Math.sqrt(distanceToSqr(weed.getX()+.5,weed.getY(),weed.getZ()+.5)))*10;
            getNavigation().moveTo(weed.getX()+.5,weed.getY()-.4,weed.getZ()+.5,.8);
        }
        @Override public void tick() {
            if(!canContinueToUse()||(pad!=null&&!pad.intact(level()))) {stop();return;}
            if(tuft!=null) {
                if(!tuft.equals(TurtleMeadow.contact(level(),position(),yBodyRot,getDeltaMovement()))) {stop();return;}
                work(Work.FORAGE);
                setPhase(TurtleMeadow.phase(TurtleMeadow.DURATION-left));
                left--;
                return;
            }
            left--;
            if(pad!=null) {
                float yaw=pad.turn(getYRot());
                setYRot(yaw);
                yHeadRot=yBodyRot=yaw;
                if(nibbling<0&&pad.ready(position(),yaw)) nibbling=0;
                boolean reach=TurtleLilyPad.reaching(nibbling);
                setDeltaMovement(pad.paddle(position(),getDeltaMovement(),reach));
                work(reach?Work.FORAGE:Work.IDLE);
                if(nibbling>=0&&++nibbling>=TurtleLilyPad.DURATION) left=0;
                return;
            }
            double d=distanceToSqr(weed.getX()+.5,weed.getY()-.4,weed.getZ()+.5);
            if(d>1.6) {if(tickCount%20==0) getNavigation().moveTo(weed.getX()+.5,weed.getY()-.4,weed.getZ()+.5,.8);return;}
            getNavigation().stop();
            work(Work.FORAGE);
            getLookControl().setLookAt(weed.getX()+.5,weed.getY(),weed.getZ()+.5);
            if(tickCount%20==0&&level() instanceof ServerLevel server)
                server.sendParticles(ParticleTypes.BUBBLE,weed.getX()+.5,weed.getY()-.1,weed.getZ()+.5,2,.1,.05,.1,.01);
        }
        @Override public void stop() {
            if(tuft!=null&&working()==Work.FORAGE)setPhase(0);
            weed=null;pad=null;tuft=null;left=0;
            getNavigation().stop();
            if(working()==Work.FORAGE) work(Work.IDLE);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
    }

    /** A slow paddle about the pond: a point of open water within a few blocks, now and then. */
    private final class PaddleGoal extends Goal {
        private BlockPos target;
        private int next;
        PaddleGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(!isAlive()||isPassenger()||!isInWater()||submergeUntil>=0||tickCount<next) return false;
            next=tickCount+40+random.nextInt(80);
            target=pick(level(),blockPosition(),random);
            return target!=null;
        }
        @Override public boolean canContinueToUse() {
            return target!=null&&isAlive()&&!isPassenger()&&isInWater()&&!getNavigation().isDone()
                    &&blockPosition().distSqr(target)<=6*6+6*6+2*2&&paddleRoom(level(),target);
        }
        @Override public void start() {getNavigation().moveTo(target.getX()+.5,target.getY()+.2,target.getZ()+.5,.7);}
        @Override public void stop() {target=null;getNavigation().stop();}
    }
    /** A water point to paddle to: within 6 across and 2 up or down, with water over it (never the dry bank). Null for none. */
    public static BlockPos pick(LevelReader level,BlockPos from,RandomSource random) {
        for(int i=0;i<6;i++) {
            var at=from.offset(random.nextInt(13)-6,random.nextInt(5)-2,random.nextInt(13)-6);
            if(paddleRoom(level,at)) return at;
        }
        return null;
    }
    private static boolean paddleRoom(LevelReader level,BlockPos at) {
        if(!level.hasChunkAt(at)) return false;
        var above=at.above();
        return level.getFluidState(at).is(FluidTags.WATER)&&level.getFluidState(above).is(FluidTags.WATER)
                &&level.getBlockState(at).getCollisionShape(level,at).isEmpty()
                &&level.getBlockState(above).getCollisionShape(level,above).isEmpty();
    }

    // ---------------------------------------------------------------- saving

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        mind().save(output);
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        mind().load(input);
    }
}
