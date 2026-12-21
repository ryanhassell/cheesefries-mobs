package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RiverFlow;
import org.realisticworldgen.fabric.mob.FishRheotaxisGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;

/** SMALL FAUNA 2.13 (SF-13). THE SCULPIN: a big-headed, flat bottom fish of cold rocky streams with fan-like pectoral fins, 7 texels
 *  long and a hitbox of .35 x .2. It lives on the bed and never swims midwater.
 *
 *  <ul>
 *  <li><b>HOP.</b> Still for 40 to 200 ticks with the pectorals spread flat ({@link #fins()}), then one skip of 0.5 to 1.5 blocks
 *      along the bed in {@link SculpinRules#HOP_TICKS} ticks, then still again. It is never more than a block over the bed under it
 *      ({@link SculpinRules#MAX_ABOVE_BED}); a hop is a low arc of {@link SculpinRules#HOP_LIFT}.</li>
 *  <li><b>REFUGE.</b> By day it prefers a bed cell with a stone, cobble or gravel block standing up beside it
 *      ({@link SculpinRules#cover}): in one it stays (it hops only to another covered cell), out of one it hops towards the nearest.
 *      A submerged stone shelf with a sheltered back takes priority. In slack water it turns to watch the opening.
 *      By night it hops where it likes.</li>
 *  <li><b>RHEOTAXIS.</b> In a river current, holding still, it turns its nose upstream (one read of the river every
 *      {@link FishRheotaxisGoal#RECHECK} ticks).</li>
 *  <li><b>AMBUSH.</b> {@link SnapPreyGoal} with {@code bottomOnly}: a shrimp swarm that comes within its reach, from the bed, along
 *      the bed. What it may eat is the food web's row ({@code FoodWeb}: the shrimp swarm), nothing else.</li>
 *  <li><b>FLEE.</b> From an otter, a trout, an eel, a heron, a bear or a hand it darts {@link SculpinRules#FLEE_FOR} ticks along
 *      the bed, away, and never out of the water.</li>
 *  </ul>
 *
 *  <h2>Cheap by construction</h2>
 *  No wander goal and no path: its motion is arithmetic on its own velocity in {@link #serverStep}, like the catfish and the blind
 *  cave fish. The block reads of a tick are the bed under it and one cell ahead; the hop decision (eight headings, every 48 ticks at
 *  the soonest) reads a few dozen blocks. The only entity query is the ambush goal's, every 20 ticks inside its reach box.
 *
 *  <h2>Render contract (2.3 and 2.13)</h2>
 *  {@link #individual()}, {@link #inWater()}, {@link #swim()} (1 while it hops), {@link #flee()}, {@link #variant()}, and the two of
 *  its own: {@link #hop()} (0..1 through a hop) and {@link #fins()} (0..1 pectoral spread, flat when still). All eased on the client
 *  from the synchronised mode and hop counter. */
public final class Sculpin extends AbstractFish implements Mind.Holder,SmallFauna {
    /** What it is doing: sitting, skipping, or darting away. */
    public enum Mode {HOLD,HOP,FLEE}
    static final EntityDataAccessor<Integer> HOP_TICK=SynchedEntityData.defineId(Sculpin.class,EntityDataSerializers.INT);
    static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(Sculpin.class,EntityDataSerializers.BYTE);

    public static final double MAX_HEALTH=4D;
    public static final float WIDTH=SculpinRules.WIDTH,HEIGHT=SculpinRules.HEIGHT;
    /** Its snap: reach in blocks and the rest after a lunge or a meal, in ticks (2.0.4). */
    public static final double SNAP_REACH=1.2D;
    public static final int SNAP_MIN=1200,SNAP_MAX=2400;
    /** How far ahead (ticks of travel) the bed is read to lift it over a step (a half block at a fifth a tick takes three, and the body is a third of a block wide). */
    public static final int LOOK_AHEAD=4;

    private boolean stocked;
    private Mind mind;
    /** Ticks of stillness left, ticks into the hop (0: not hopping), ticks of flight left. */
    private int holdLeft,hopTick,fleeing;
    private double hopX,hopZ,fleeX=1,fleeZ,upstreamYaw,fleeBed=Double.NaN;
    private SculpinLedge ledge;
    private boolean river;
    private int riverCheck;
    /** Where the river's push is read (a test hands its own; the world reads the river model). */
    java.util.function.BiFunction<Level,BlockPos,Vec3> flowSource=RiverFlow::velocity;
    /** True while the ambush is lunging: nothing else moves it. */
    private boolean lunging;
    /** Hops made (a test counts them) and the river reads made (a test counts those too). */
    public int hops,riverReads;
    /** Client only, eased with the previous tick's value: the render contract. */
    public float hop,hopO,fins,finsO,swim,swimO,flee,fleeO;

    public Sculpin(EntityType<? extends Sculpin> type,Level level) {
        super(type,level);
        // not every sculpin of a stock hops on the same tick
        holdLeft=SculpinRules.holdTicks(random)/2;
        riverCheck=random.nextInt(FishRheotaxisGoal.RECHECK);
    }
    /** Test hook: makes this sculpin's every random choice (its UUID, its first hold, its river read, each hop) a function of {@code seed}. */
    void seed(long seed) {
        random.setSeed(seed);
        setUUID(new java.util.UUID(seed*0x9E3779B97F4A7C15L,seed^0x5DEECE66DL));
        holdLeft=SculpinRules.holdTicks(random)/2;
        riverCheck=random.nextInt(FishRheotaxisGoal.RECHECK);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return AbstractFish.createAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH);
    }

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.SCULPIN,random);return mind;}
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** MISC removes beyond 128 blocks; a stocked body keeps WATER_AMBIENT's 64 (ABUNDANCE 2.5). */
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    /** A stocked sculpin is never written to a chunk (it despawns behind the player like a fish); a bucketed or named one is. */
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}

    /** The ambush goal: a snap that also tells the body not to move on its own while it lunges. */
    private final class Ambush extends SnapPreyGoal {
        Ambush(Sculpin mob) {super(mob,e->true,SNAP_REACH,SNAP_MIN,SNAP_MAX,true);}
        @Override public void start() {lunging=true;super.start();}
        @Override public void stop() {lunging=false;super.stop();}
    }
    /** No wander, no panic, no avoid goal: everything but the ambush is arithmetic in {@link #serverStep}. */
    @Override protected void registerGoals() {
        goalSelector.addGoal(1,new Ambush(this));
    }
    /** Its goals (a test counts them and finds the ambush). */
    java.util.Set<WrappedGoal> goals() {return goalSelector.getAvailableGoals();}

    // ---------------------------------------------------------------- bucket, sounds

    @Override public ItemStack getBucketItemStack() {return new ItemStack(SculpinContent.BUCKET_OF_SCULPIN);}
    @Override protected SoundEvent getFlopSound() {return WildlifeSounds.SCULPIN_FLOP;}
    @Override protected SoundEvent getSwimSound() {return WildlifeSounds.SCULPIN_SWIM;}
    @Override protected SoundEvent getAmbientSound() {return null;}
    /** Silent except vanilla's flop and splash (2.0.7): the hurt and death calls are the cod's. */
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.SCULPIN_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.SCULPIN_DEATH;}
    @Override public int getMaxSpawnClusterSize() {return 2;}

    /** Where a sculpin may be PLACED outside the stock: an egg, a command, a bucket anywhere in water; the stock has its own
     *  rules (the table row) and the vanilla spawner never rolls for it (no biome lists it). */
    public static boolean checkSpawnRules(EntityType<Sculpin> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    // ---------------------------------------------------------------- state (synchronised)

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(HOP_TICK,0);
        data.define(MODE,(byte)Mode.HOLD.ordinal());
    }
    public Mode mode() {return Mode.values()[Math.clamp(entityData.get(MODE),(byte)0,(byte)(Mode.values().length-1))];}
    private void setMode(Mode mode) {if(mode()!=mode) entityData.set(MODE,(byte)mode.ordinal());}
    /** Ticks into the current hop or dart, 0 when sitting. */
    public int hopTicks() {return entityData.get(HOP_TICK);}
    private void setHopTicks(int ticks) {if(ticks!=hopTicks()) entityData.set(HOP_TICK,ticks);}
    /** Ticks of stillness left before the next hop (a test reads it). */
    int holdLeft() {return holdLeft;}
    boolean river() {return river;}
    double upstreamYaw() {return upstreamYaw;}

    // ---------------------------------------------------------------- the render contract (2.3, 2.13)

    /** 0..1 from the UUID, for asymmetry. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFFL)/65535F;}
    public boolean inWater() {return isInWater();}
    public int variant() {return 0;}
    public float hop() {return hop;}
    public float hop(float partial) {return Mth.lerp(partial,hopO,hop);}
    /** The pectorals' spread: 1 flat while it sits, folded while it skips. */
    public float fins() {return fins;}
    public float fins(float partial) {return Mth.lerp(partial,finsO,fins);}
    public float swim() {return swim;}
    public float flee() {return flee;}

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        serverStep();
    }
    private void leaveLedge() {
        ledge=null;
        if(hopTick>0) {
            hopTick=0;
            holdLeft=SculpinRules.HOLD_MIN;
            setMode(Mode.HOLD);
            setHopTicks(0);
        }
    }

    /** What a sculpin does each server tick after vanilla's own step. Package-private so a test drives it on the plain test level,
     *  which is no {@code ServerLevel} and so cannot run {@code Mob.serverAiStep}. */
    void serverStep() {
        if(!isInWater()) {
            if(ledge!=null) leaveLedge();
            return;
        }
        mind().tick(this);
        if(ledge!=null) {
            boolean day=SculpinRules.day(level().getDefaultClockTime());
            boolean check=hopTick>0||riverCheck<=1;
            if(lunging||!SculpinLedge.calm(day,hurtTime,mind().fear())||!ledge.onCourse(position(),hopTick)
                    ||(check&&!ledge.intact(level()))) leaveLedge();
        }
        if(lunging) return;
        if(fleeing==0&&mind().fear()>=.8F&&mind().threatAt() instanceof Vec3 at) {
            double dx=getX()-at.x,dz=getZ()-at.z,d=Math.sqrt(dx*dx+dz*dz);
            if(d<mind().flightFrom(this,mind().threat())*1.2) {
                if(d<1e-3) {dx=fleeX;dz=fleeZ;d=1;}
                startFlee(dx/d,dz/d);
            }
        }
        if(fleeing>0) {fleeStep();return;}
        if(hopTick>0) {hopStep();return;}
        holdStep();
    }

    /** Starts a dart along the unit vector (dx, dz): what the mind's fear does, and a test does without a mind. */
    void startFlee(double dx,double dz) {
        ledge=null;
        fleeX=dx;fleeZ=dz;
        fleeing=SculpinRules.FLEE_FOR;hopTick=0;
    }

    /** SITTING: still over the bed, pectorals spread, nose upstream; a hop when the hold runs out. */
    private void holdStep() {
        setMode(Mode.HOLD);
        setHopTicks(0);
        double bed=SculpinRules.bedUnder(level(),getX(),getY(),getZ());
        // it stops where the hop landed (the hop was checked to its end, a slide beyond it was not)
        drive(0,0,want(bed));
        faceUpstream();
        if(--holdLeft>0) return;
        ledge=null;
        if(!startHop(bed)) holdLeft=SculpinRules.holdTicks(random);
    }

    /** One tick of a hop: along the heading at hop length over {@link SculpinRules#HOP_TICKS}, a low arc over the bed. {@code hopTick}
     *  counts 1..HOP_TICKS, one per tick, so a hop is exactly that many ticks and covers exactly its length. */
    private void hopStep() {
        int t=hopTick;
        setMode(Mode.HOP);
        setHopTicks(t);
        double x=getX(),z=getZ(),vx=hopX/SculpinRules.HOP_TICKS,vz=hopZ/SculpinRules.HOP_TICKS;
        double bed=stepBed(x,z,vx,vz,Math.min(LOOK_AHEAD,SculpinRules.HOP_TICKS-t));
        drive(vx,vz,want(bed)+SculpinRules.arc(t,SculpinRules.HOP_LIFT));
        faceAlong(vx,vz);
        if(t>=SculpinRules.HOP_TICKS) {
            hopTick=0;
            holdLeft=SculpinRules.holdTicks(random);
        } else hopTick=t+1;
    }

    /** A dart away from a threat, along the bed, never into a shore and never over a bed more than a quarter block off the one
     *  it started on: a tick whose next position fails that holds it where it is. */
    private void fleeStep() {
        int t=SculpinRules.FLEE_FOR-fleeing;
        if(t==0) fleeBed=SculpinRules.bedUnder(level(),getX(),getY(),getZ());
        fleeing--;
        setMode(Mode.FLEE);
        setHopTicks(t+1);
        double ease=Math.max(.3,fleeing/(double)SculpinRules.FLEE_FOR),vx=fleeX*SculpinRules.FLEE_SPEED*ease,vz=fleeZ*SculpinRules.FLEE_SPEED*ease;
        boolean wet=!Double.isNaN(fleeBed)&&SculpinRules.canSitAt(level(),getX()+vx*LOOK_AHEAD,getY(),getZ()+vz*LOOK_AHEAD,fleeBed,SculpinRules.FLEE_BAND)
                &&SculpinRules.canSitAt(level(),getX()+vx,getY(),getZ()+vz,fleeBed,SculpinRules.FLEE_BAND);
        if(!wet) {vx=0;vz=0;}
        double bed=stepBed(getX(),getZ(),vx,vz,LOOK_AHEAD);
        double lift=SculpinRules.FLEE_LIFT*Math.sin(Math.PI*Math.clamp((t+1)/(double)SculpinRules.FLEE_FOR,0,1));
        drive(vx,vz,want(bed)+lift);
        faceAlong(fleeX,fleeZ);
        if(fleeing==0) holdLeft=SculpinRules.holdTicks(random);
    }

    /** Decides the next hop (a heading and a length that lands on water over a bed) and starts it; false when no heading is open
     *  or, in its refuge by day, none leads to another. 8 headings, 2 bed reads each, plus the cover look. */
    private boolean startHop(double bedHere) {
        if(Double.isNaN(bedHere)) return false;
        double x=getX(),z=getZ();
        boolean day=SculpinRules.day(level().getDefaultClockTime());
        var cell=BlockPos.containing(x,bedHere+.1,z);
        // A low shelf takes precedence over simply sitting beside a stone. Use the normal hop,
        // then turn back towards the stream as the pectorals unfold on the bed.
        if(SculpinLedge.calm(day,hurtTime,mind().fear())) {
            ledge=SculpinLedge.find(level(),position(),bedHere);
            if(ledge!=null) {
                hopX=ledge.seat().getX()+.5-x;
                hopZ=ledge.seat().getZ()+.5-z;
                hopTick=1;hops++;
                return true;
            }
        }
        boolean covered=day&&SculpinRules.cover(level(),cell);
        double toward=day&&!covered?SculpinRules.towardCover(level(),cell):Double.NaN;
        double start=random.nextDouble()*Math.PI*2;
        double bestHeading=Double.NaN,bestLength=0,bestScore=-1;
        for(int i=0;i<SculpinRules.HEADINGS;i++) {
            double heading=start+i*Math.PI*2/SculpinRules.HEADINGS,length=SculpinRules.hopLength(random);
            if(!SculpinRules.canHop(level(),x,getY(),z,bedHere,heading,length)) continue;
            double score=1;
            if(day) {
                double ex=x+Math.cos(heading)*length,ez=z+Math.sin(heading)*length;
                double endBed=SculpinRules.bedTop(level(),ex,getY(),ez);
                boolean endCover=SculpinRules.cover(level(),BlockPos.containing(ex,endBed+.1,ez));
                if(endCover) score=3;
                else if(covered) continue;                       // in its refuge it leaves for nothing but another
                else if(!Double.isNaN(toward)) score=1+Math.cos(heading-toward)*.9;    // towards the nearest stone
            }
            if(score>bestScore) {bestScore=score;bestHeading=heading;bestLength=length;}
        }
        if(Double.isNaN(bestHeading)) return false;
        hopX=Math.cos(bestHeading)*bestLength;hopZ=Math.sin(bestHeading)*bestLength;
        hopTick=1;hops++;
        return true;
    }

    /** The bed this tick's height follows: the bed here and the bed {@code steps} ticks ahead (never past the end of a hop), the higher (it lifts over a
     *  step before it reaches it, and keeps its height until it has passed a drop). NaN with no bed in reach. */
    private double stepBed(double x,double z,double vx,double vz,int steps) {
        double here=SculpinRules.bedUnder(level(),x,getY(),z),ahead=SculpinRules.bedUnder(level(),x+vx*steps,getY(),z+vz*steps);
        return Double.isNaN(here)?ahead:Double.isNaN(ahead)?here:Math.max(here,ahead);
    }
    /** Sets this tick's velocity: the horizontal as given, the vertical eased to {@code wantY} and then CAPPED so that after the
     *  move it is no more than {@link SculpinRules#CAP} over the bed at its new position. The cap is the law of the bed, enforced
     *  by construction: whatever the arc, a ledge or a push asked for, it never rises past it (it drops at once). */
    private void drive(double vx,double vz,double wantY) {
        double vy=SculpinRules.vertical(wantY,getY());
        double next=SculpinRules.bedTop(level(),getX()+vx,getY(),getZ()+vz);
        if(!Double.isNaN(next)) vy=Math.min(vy,next+SculpinRules.CAP-getY());
        setDeltaMovement(vx,vy,vz);
    }
    /** The height it wants over a bed whose top is {@code bed}; with no bed in reach it sinks. */
    private double want(double bed) {return Double.isNaN(bed)?getY()-1:bed+SculpinRules.HOVER;}

    /** Rheotaxis: holding still in a current it turns its nose upstream. One river read every RECHECK ticks. */
    private void faceUpstream() {
        if(--riverCheck<=0) {
            riverCheck=FishRheotaxisGoal.RECHECK;
            riverReads++;
            Vec3 u=flowSource.apply(level(),blockPosition());
            river=u!=null&&Math.hypot(u.x,u.z)>=FishRheotaxisGoal.MIN_CURRENT;
            if(river) upstreamYaw=FishRheotaxisGoal.upstreamYaw(u.x,u.z);
        }
        if(!river&&ledge==null) return;
        float yaw=river?Mth.rotLerp(.12F,getYRot(),(float)upstreamYaw):ledge.faceOpening(getYRot());
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
    }
    private void faceAlong(double dx,double dz) {
        if(dx*dx+dz*dz<1e-8) return;
        float yaw=(float)(Mth.atan2(dz,dx)*Mth.RAD_TO_DEG)-90;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
    }

    /** The client eases the contract rather than switching it, so the fins spread and fold instead of snapping. */
    private void ease() {
        hopO=hop;finsO=fins;swimO=swim;fleeO=flee;
        var mode=mode();
        hop=mode==Mode.HOLD?0F:Math.clamp(hopTicks()/(float)SculpinRules.HOP_TICKS,0F,1F);
        fins=SculpinRules.fins(fins,mode==Mode.HOLD);
        swim=Math.clamp(swim+Math.clamp((mode==Mode.HOLD?0F:1F)-swim,-.2F,.2F),0,1);
        flee=Math.clamp(flee+Math.clamp((mode==Mode.FLEE?1F:0F)-flee,-.3F,.3F),0,1);
    }
}
