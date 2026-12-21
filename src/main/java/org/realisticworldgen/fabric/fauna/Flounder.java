package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.Shoal;
import org.realisticworldgen.fabric.mob.ShoalMember;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;

/** SMALL FAUNA 2.4 (SF-4). The flounder: a flatfish that lies on a sand, gravel, mud or clay bed and, disturbed, glides off low
 *  and settles again.
 *
 *  <ul>
 *  <li><b>DESCEND.</b> Over a deep shelf, a clear column above soft sediment lets it bank down to the bed.</li>
 *  <li><b>SETTLE.</b> On a soft bed ({@link #softBed}) it lies flat: {@link #settle()} runs 0 to {@link #SETTLE_TICKS} (30)
 *      ticks, six BLOCK particles of the bed are puffed on the way ({@link #PUFFS}) and the bed's own place sound is played once
 *      ({@link #settleSound}, the {@code flounder.settle} hook until SF-22). Settled it is {@link #bottomBound()}, so no
 *      gannet, pelican or penguin takes it, and the renderer lowers it {@link #BURIED} (.4) of its thickness into the bed.
 *      It never settles on a hard bed.</li>
 *  <li><b>AMBUSH.</b> {@link SnapPreyGoal} with {@code bottomOnly}: a herring of a FREE shoal (not a bait ball) within 1.2
 *      blocks, from the bed, along the bed. Its own mouth (.45) is in the food web.</li>
 *  <li><b>FLEE.</b> A player, a predator its mind has noticed, or a hurt within {@link #FLEE_RADIUS} (3) makes it glide
 *      {@link #GLIDE_MIN} to {@link #GLIDE_MAX} blocks low over the bed, then resettle. The same glide, slower and unprovoked,
 *      moves it to a new spot every {@link #REST_MIN} to {@link #REST_MAX} ticks.</li>
 *  </ul>
 *
 *  <h2>Cheap by construction</h2>
 *  No wander goal and no path: its motion is arithmetic on its own velocity in {@link #aiStep}, like the blind cave fish. The
 *  threat is asked every {@link #LOOK_EVERY} ticks and only of the level's short player list and of the mind (whose own
 *  sense scan is paced by the mind); the only entity query is the ambush goal's, every 20 ticks inside its reach box.
 *  Stocked flounders are not persistent and never saved ({@link SmallFauna}); a bucketed one is.
 *
 *  <h2>Render contract (2.3 and 2.4)</h2>
 *  {@link #individual()}, {@link #inWater()}, {@link #swim()}, {@link #flee()}, {@link #variant()}, and the three of its own:
 *  {@link #settled()} 0..1, {@link #buried()} 0..{@link #BURIED}, {@link #ripple()} the fin wave phase. All of them are
 *  eased on the client from two synchronised values (the settle counter and the mode). */
public final class Flounder extends AbstractFish implements Mind.Holder, SmallFauna, FoodWeb.BottomBound {
    /** What it is doing: lying, relocating, fleeing, or descending to the local settling range. */
    public enum Mode {REST,GLIDE,FLEE,DESCEND}
    static final EntityDataAccessor<Integer> SETTLE=SynchedEntityData.defineId(Flounder.class,EntityDataSerializers.INT);
    static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(Flounder.class,EntityDataSerializers.BYTE);
    /** Whether the ambush goal is lunging: the one bit the client needs to play the strike (SF-29; the goal runs on the server only). */
    static final EntityDataAccessor<Boolean> STRIKING=SynchedEntityData.defineId(Flounder.class,EntityDataSerializers.BOOLEAN);

    /** Ticks from afloat to flat (30), the share of its thickness the renderer sinks it into the bed (.4), the sand puffs
     *  on the way down (6) and on the way up (3). */
    public static final int SETTLE_TICKS=30,PUFFS=6,LIFT_PUFFS=3;
    public static final float BURIED=.4F;
    /** Ticks the strike animation runs on the client from the moment the ambush starts: cock up, lunge, fall flat (SF-29). */
    public static final int STRIKE_TICKS=FlounderStrike.TICKS;
    /** How close a player or a predator may come before it goes, and how often (ticks) that is asked. */
    public static final double FLEE_RADIUS=3.0D;
    public static final int LOOK_EVERY=10;
    /** A glide is this many blocks long; its speed (blocks a tick) for a move and for a flight; the height it keeps over the bed. */
    public static final int GLIDE_MIN=4,GLIDE_MAX=6;
    public static final double GLIDE_SPEED=.07D,FLEE_SPEED=.14D,HOVER=.12D;
    /** The most settle counts it loses a tick once it lifts off. */
    public static final int UNSETTLE_STEP=3;
    /** How near the bed (blocks) it must be to lie down on it. */
    public static final double SETTLE_GAP=.3D;
    /** How long it lies before it moves to a new spot (ticks), and how long it stays where there is nothing soft to lie on. */
    public static final int REST_MIN=600,REST_MAX=2400,NO_BED_REST=200;
    /** A glide that ends over a hard bed goes on for this many blocks, at most {@link #EXTEND_MAX} times. */
    public static final int EXTEND_BLOCKS=3,EXTEND_MAX=3;
    /** Its ambush: the reach (blocks) and the rest after a meal. */
    public static final double AMBUSH_REACH=1.2D;
    public static final int AMBUSH_REST_MIN=1200,AMBUSH_REST_MAX=2400;
    /** The mouth of the flounder (FoodWeb) is .45 and a herring is .4 wide. */

    private boolean stocked;
    private final FlounderDescent descent=new FlounderDescent();
    private float dive,diveO;
    public float dive(float partial) {return Mth.lerp(partial,diveO,dive);}
    private int restLeft,glideLeft,extensions,turns;
    private double headingX=1,headingZ;
    /** True while the ambush goal is lunging: nothing else moves it. */
    private boolean lunging;
    /** Sand puffs made so far (a test counts them; the world also sends the particles). */
    public int puffs;
    /** Client only: eased copies of the render contract, now and last tick. */
    public float settled,settledO,swim,swimO,flee,fleeO,ripple,rippleO,strike,strikeO;
    /** Client only: where the strike animation is (0 not striking, 1..{@link #STRIKE_TICKS}) and the flag last tick. */
    private int strikeTicks;
    private boolean wasStriking;

    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.FLOUNDER,random);return mind;}

    public Flounder(EntityType<? extends Flounder> type,Level level) {
        super(type,level);
        double angle=random.nextDouble()*Math.PI*2;
        headingX=Math.cos(angle);headingZ=Math.sin(angle);
        restLeft=REST_MIN+random.nextInt(REST_MAX-REST_MIN+1);
    }

    public static AttributeSupplier.Builder createAttributes() {return AbstractFish.createAttributes();}

    /** The ambush goal: a snap that also tells the body not to move on its own while it lunges. */
    private final class Ambush extends SnapPreyGoal {
        Ambush(Flounder mob) {super(mob,Flounder::ambushable,AMBUSH_REACH,AMBUSH_REST_MIN,AMBUSH_REST_MAX,true);}
        @Override public void start() {lunge(true);super.start();}
        @Override public void stop() {lunge(false);super.stop();}
    }
    /** No wander, no panic, no avoid goal: everything but the ambush is arithmetic in {@link #aiStep}. */
    @Override protected void registerGoals() {
        goalSelector.addGoal(1,new Ambush(this));
    }

    /** The ambush goal tells the body it is lunging (nothing else moves it then). */
    void lunge(boolean lunging) {
        this.lunging=lunging;
        if(entityData.get(STRIKING)!=lunging) entityData.set(STRIKING,lunging);
    }
    boolean lunging() {return lunging;}
    /** Its goals (a test counts them and finds the ambush). */
    java.util.Set<net.minecraft.world.entity.ai.goal.WrappedGoal> goals() {return goalSelector.getAvailableGoals();}

    // ---------------------------------------------------------------- pure rules (the tests read these)

    // Reading a bed must not initialize Worldgen's block registrations.
    private static final TagKey<Block> GRAVELS=TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"gravels"));

    /** The beds it lies on: sand, mud, clay, gravel (the mod's gravels too). */
    public static boolean softBed(BlockState bed) {
        return bed.is(Blocks.SAND)||bed.is(Blocks.RED_SAND)||bed.is(Blocks.MUD)||bed.is(Blocks.CLAY)||bed.is(Blocks.GRAVEL)
                ||bed.is(BlockTags.SAND)||bed.is(GRAVELS);
    }
    /** What it ambushes: a herring that is not part of a bait ball (a herring in a free shoal, or alone, is fair), or a shrimp
     *  swarm. Nothing else, whatever the food web lists for it. */
    public static boolean ambushable(LivingEntity prey) {
        boolean ball=prey instanceof ShoalMember member&&inBall(member.realisticWorldgen$shoal());
        return ambushable(FoodWeb.id(prey),ball);
    }
    /** The same, pure, by type id. */
    public static boolean ambushable(String preyId,boolean inBaitBall) {
        if(FoodWeb.SHRIMP.equals(preyId)) return true;
        return FoodWeb.HERRING.equals(preyId)&&!inBaitBall;
    }
    static boolean inBall(Shoal shoal) {return shoal!=null&&shoal.state()==Shoal.State.BALL;}
    /** Whether a thing at this distance sends it off: a player or a predator inside the radius. */
    public static boolean threatens(double distance) {return distance<=FLEE_RADIUS;}
    /** The ticks a glide of {@code blocks} takes at {@code speed}. */
    public static int glideTicks(double blocks,double speed) {return (int)Math.ceil(blocks/speed);}
    /** The settle counter one tick on: up while it lies on a soft bed near the bed, down fast once it is up. */
    public static int settleStep(int settle,boolean lying) {
        return lying?Math.min(SETTLE_TICKS,settle+1):Math.max(0,settle-UNSETTLE_STEP);
    }
    /** Whether a settle count is a puff tick (six in thirty). */
    public static boolean puffTick(int settle) {return settle>0&&settle%(SETTLE_TICKS/PUFFS)==0;}
    /** The sand hush of settling ({@code flounder.settle}), whatever the bed is. */
    protected SoundEvent settleSound(BlockState bed) {return org.realisticworldgen.fabric.AtmosphereContent.voice("flounder","settle");}

    // ---------------------------------------------------------------- state (synchronised)

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(SETTLE,0);
        data.define(MODE,(byte)Mode.REST.ordinal());
        data.define(STRIKING,false);
    }
    /** 0 afloat to {@link #SETTLE_TICKS} flat. */
    public int settle() {return entityData.get(SETTLE);}
    private void setSettle(int settle) {if(settle!=settle()) entityData.set(SETTLE,settle);}
    public Mode mode() {return Mode.values()[Math.clamp(entityData.get(MODE),(byte)0,(byte)(Mode.values().length-1))];}
    private void setMode(Mode mode) {if(mode()!=mode) entityData.set(MODE,(byte)mode.ordinal());}
    /** Fully flat: out of the reach of a diving or scooping bird. */
    @Override public boolean bottomBound() {return settle()>=SETTLE_TICKS;}
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** MISC removes beyond 128 blocks; a stocked body keeps WATER_AMBIENT's 64 (ABUNDANCE 2.5). */
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}
    public boolean gliding() {return mode()!=Mode.REST;}

    // ---------------------------------------------------------------- the render contract (2.3, 2.4)

    /** 0..1 from the UUID, for asymmetry. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFFL)/65535F;}
    public boolean inWater() {return isInWater();}
    public int variant() {return 0;}
    public float settled() {return settled;}
    public float settled(float partial) {return Mth.lerp(partial,settledO,settled);}
    /** How deep the renderer sinks it into the bed, as a share of its thickness: 0 afloat to {@link #BURIED}. */
    public float buried() {return BURIED*settled;}
    public float buried(float partial) {return BURIED*settled(partial);}
    public float swim() {return swim;}
    public float flee() {return flee;}
    /** The fin wave phase: a slow breath when it lies, quick when it glides. */
    public float ripple() {return ripple;}
    public float ripple(float partial) {return Mth.lerp(partial,rippleO,ripple);}
    /** 0..1 through one strike (the render contract's {@code strike}): 0 while it is not striking. */
    public float strike(float partial) {return Mth.lerp(partial,strikeO,strike);}

    // ---------------------------------------------------------------- items, sounds, spawning

    @Override public ItemStack getBucketItemStack() {return new ItemStack(SmallFaunaContent.BUCKET_OF_FLOUNDER);}
    @Override protected SoundEvent getFlopSound() {return WildlifeSounds.FLOUNDER_FLOP;}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getSwimSound() {return SoundEvents.FISH_SWIM;}
    @Override public int getMaxSpawnClusterSize() {return 1;}

    /** Water over a soft bed; an egg or a bucket may put it anywhere. */
    public static boolean checkSpawnRules(EntityType<Flounder> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.BUCKET) return true;
        if(!level.getFluidState(pos).is(FluidTags.WATER)) return false;
        var m=pos.mutable();
        for(int i=0;i<64&&level.getFluidState(m).is(FluidTags.WATER);i++) m.move(Direction.DOWN);
        return softBed(level.getBlockState(m));
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        serverStep();
    }
    /** What a flounder does each server tick after vanilla's own step: read the threat, then lie or glide. Package-private so a
     *  test drives it on the plain test level, which is no {@code ServerLevel} and so cannot run {@code Mob.serverAiStep}. */
    void serverStep() {
        if(!isInWater()) {stopDescent();return;}
        mind().tick(this);
        if(lunging) {stopDescent();return;}
        if(mode()!=Mode.FLEE&&(tickCount+getId())%LOOK_EVERY==0) {
            var threat=threatAt();
            if(threat!=null) flee(threat);
        }
        switch(mode()) {
            case REST,DESCEND -> rest();
            case GLIDE,FLEE -> glide();
        }
    }

    private void stopDescent() {
        descent.cancel();
        if(entityData.get(MODE)==Mode.DESCEND.ordinal())setMode(Mode.REST);
    }

    /** Where what sends it off is: a player inside the radius, the thing the mind has noticed inside the radius, or what hurt it. */
    private Vec3 threatAt() {
        var player=level().getNearestPlayer(getX(),getY(),getZ(),FLEE_RADIUS,EntitySelector.NO_CREATIVE_OR_SPECTATOR);
        if(player!=null) return player.position();
        var mind=mind();
        if(mind.threat()!=null&&mind.threatAt() instanceof Vec3 at&&threatens(Math.sqrt(distanceToSqr(at)))) return at;
        var hurter=getLastHurtByMob();
        if(hurtTime>0&&hurter!=null) return hurter.position();
        return null;
    }

    /** The first collidable block under it within four, or null. */
    private BlockPos bedPos() {
        var m=blockPosition().mutable();
        for(int i=0;i<=4;i++) {
            var state=level().getBlockState(m);
            if(!state.getCollisionShape(level(),m).isEmpty()) return m.immutable();
            m.move(Direction.DOWN);
        }
        return null;
    }
    private double bedTop(BlockPos bed) {
        return bed.getY()+level().getBlockState(bed).getCollisionShape(level(),bed).max(Direction.Axis.Y);
    }

    /** Lying, or on its way down to lie: only on a soft bed. */
    private void rest() {
        var bed=bedPos();
        var v=getDeltaMovement();
        if(bed==null) {
            var down=descent.step(level(),position(),v,tickCount+getId(),
                    isAlive()&&!isNoAi()&&!isPassenger()&&!isVehicle()&&getScale()==1&&hurtTime==0
                    &&!horizontalCollision&&!verticalCollision&&getTarget()==null);
            if(down!=null) {
                setSettle(settleStep(settle(),false));
                if(entityData.get(MODE)!=Mode.DESCEND.ordinal()) {
                    // Waiting for the first scan may have shortened the rest
                    // to the hard-bed timeout. Give a landing its usual rest.
                    restLeft=REST_MIN+random.nextInt(REST_MAX-REST_MIN+1);
                    setMode(Mode.DESCEND);
                }
                setDeltaMovement(down);
                return;
            }
        }
        stopDescent();
        if(bed==null||!softBed(level().getBlockState(bed))) {
            // nothing here to lie on: float level over whatever it is, and move on soon
            setSettle(settleStep(settle(),false));
            if(restLeft>NO_BED_REST) restLeft=NO_BED_REST;
            setDeltaMovement(v.x*.8,v.y*.8+hover(bed),v.z*.8);
            if(--restLeft<=0) relocate();
            return;
        }
        double gap=getY()-bedTop(bed);
        if(gap>SETTLE_GAP) {
            // sink to the bed first
            setSettle(settleStep(settle(),false));
            setDeltaMovement(v.x*.8,-.04,v.z*.8);
            return;
        }
        int before=settle();
        setSettle(settleStep(before,true));
        if(settle()>before) {
            if(before==0) playSound(settleSound(level().getBlockState(bed)),.25F,1.2F);
            if(puffTick(settle())) puff(level().getBlockState(bed),1);
        }
        setDeltaMovement(v.x*.5,Math.min(v.y,0)-.02,v.z*.5);
        if(bottomBound()&&--restLeft<=0) relocate();
    }

    /** Moving to a new spot on its own: a short glide, no hurry. */
    private void relocate() {
        double angle=random.nextDouble()*Math.PI*2;
        headingX=Math.cos(angle);headingZ=Math.sin(angle);
        beginGlide(Mode.GLIDE,GLIDE_MIN+random.nextInt(GLIDE_MAX-GLIDE_MIN+1),GLIDE_SPEED);
    }
    /** Away from {@code from}, quickly, 4 to 6 blocks. */
    void flee(Vec3 from) {
        double dx=getX()-from.x,dz=getZ()-from.z,d=Math.sqrt(dx*dx+dz*dz);
        if(d<1e-3) {double a=random.nextDouble()*Math.PI*2;dx=Math.cos(a);dz=Math.sin(a);d=1;}
        // a little off straight, so two fleeing from one thing do not go in one line
        double a=Math.atan2(dz,dx)+(random.nextDouble()-.5)*.8;
        headingX=Math.cos(a);headingZ=Math.sin(a);
        if(settle()>0) {var bed=bedPos();if(bed!=null) puff(level().getBlockState(bed),LIFT_PUFFS);}
        beginGlide(Mode.FLEE,GLIDE_MIN+random.nextInt(GLIDE_MAX-GLIDE_MIN+1),FLEE_SPEED);
    }
    private void beginGlide(Mode mode,int blocks,double speed) {
        descent.cancel();
        setMode(mode);
        glideLeft=glideTicks(blocks,speed);
        extensions=0;turns=0;
    }

    /** Keeps it a hand's width over the bed: the vertical velocity that reaches the hover height. */
    private double hover(BlockPos bed) {
        if(bed==null) return 0;
        return Math.clamp((bedTop(bed)+HOVER-getY())*.35,-.06,.06);
    }

    /** Low over the bed, along the heading, 4 to 6 blocks (more over a hard bed), then it lies down again. */
    private void glide() {
        double speed=mode()==Mode.FLEE?FLEE_SPEED:GLIDE_SPEED;
        setSettle(settleStep(settle(),false));
        if((tickCount+getId())%3==0&&blockedAhead()) turn();
        var bed=bedPos();
        setDeltaMovement(headingX*speed,hover(bed),headingZ*speed);
        faceHeading();
        if(--glideLeft>0) return;
        boolean soft=bed!=null&&softBed(level().getBlockState(bed));
        if(!soft&&extensions<EXTEND_MAX) {
            extensions++;
            turn();
            glideLeft=glideTicks(EXTEND_BLOCKS,speed);
            return;
        }
        setMode(Mode.REST);
        restLeft=REST_MIN+random.nextInt(REST_MAX-REST_MIN+1);
        extensions=0;
    }
    /** Open water ahead, at its own height, a block on. */
    private boolean blockedAhead() {
        if(horizontalCollision) return true;
        var ahead=BlockPos.containing(getX()+headingX,getY()+.1,getZ()+headingZ);
        return !level().hasChunkAt(ahead)||!level().getFluidState(ahead).is(FluidTags.WATER);
    }
    /** Turns a quarter to a half turn away; a glide that cannot find a way out ends. */
    private void turn() {
        double a=Math.atan2(headingZ,headingX)+(random.nextBoolean()?1:-1)*(Math.PI/2+random.nextDouble()*Math.PI/2);
        headingX=Math.cos(a);headingZ=Math.sin(a);
        if(++turns>6) glideLeft=0;
    }
    private void faceHeading() {
        float yaw=(float)(Mth.atan2(headingZ,headingX)*(180/Math.PI))-90;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
    }
    private void puff(BlockState bed,int count) {
        puffs+=count;
        if(level() instanceof ServerLevel server)
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,bed),getX(),getY()+.05,getZ(),count,.25,.02,.1,.01);
    }

    /** The client eases the contract rather than switching it, so it lies down and gets up instead of snapping. */
    private void ease() {
        settledO=settled;swimO=swim;fleeO=flee;rippleO=ripple;
        settled=Math.clamp(settle()/(float)SETTLE_TICKS,0,1);
        var mode=mode();
        diveO=dive;
        dive=mode==Mode.DESCEND?Math.min(1,dive+.08F):Math.max(0,dive-.12F);
        float drive=mode==Mode.REST?0F:mode==Mode.DESCEND?.55F:1F;
        swim=Math.clamp(swim+Math.clamp(drive-swim,-.1F,.1F),0,1);
        flee=Math.clamp(flee+Math.clamp((mode==Mode.FLEE?1F:0F)-flee,-.3F,.3F),0,1);
        ripple+=.12F+.9F*swim;
        boolean striking=entityData.get(STRIKING);
        strikeO=strike;
        strikeTicks=FlounderStrike.next(strikeTicks,striking&&!wasStriking);
        wasStriking=striking;
        strike=FlounderStrike.of(strikeTicks);
        // the counter resets to rest: do not interpolate the whole strike backwards across the reset
        if(strikeTicks==0) strikeO=0;
    }
}
