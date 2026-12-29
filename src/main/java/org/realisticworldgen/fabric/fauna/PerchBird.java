package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdBehaviour;
import org.realisticworldgen.fabric.bird.BirdFlight;
import org.realisticworldgen.fabric.bird.BirdMotion;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;
import org.realisticworldgen.fabric.bird.Brood;
import org.realisticworldgen.fabric.bird.DefendNestGoal;
import org.realisticworldgen.fabric.bird.NestingGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.EnumSet;
import java.util.UUID;

/** SF2-7 (A3). THE SMALL PERCHING BIRD, once, for robin, kingfisher, hummingbird, canyon wren, burrowing owl and
 *  ptarmigan. An abstract {@link AgeableMob} on {@link BirdFlight} (no vanilla flying move control) that is a
 *  {@link Mind.Holder} and a {@link BirdBehaviour.Nester}: it runs the existing {@link NestingGoal} and
 *  {@link DefendNestGoal}, never breeds by itself ({@link #getBreedOffspring} is null; the nest is the only way), and
 *  saves its nest, mate and nesting phase.
 *
 *  What a card adds is a profile, a nest {@link BirdBehaviour.Kind}, a chick, the perch kinds it likes, its flush
 *  distance, which acts it does and how much, and its own goals (worm pull, plunge, flower visit...). What it does NOT
 *  write is the dwelling, the hopping, the flying, the perch search or the flush:
 *  <ul>
 *  <li>SETTLED on a perch for a jittered while, doing small ACTS (peck, preen, bob, sing...) the model reads;</li>
 *  <li>then a new perch from {@link PerchFinder} (a scan at most every 40 ticks, claimed, the point jittered): a short
 *      hop on foot through {@link Spots#approach}, or a flight on {@link BirdFlight};</li>
 *  <li>FLUSH when a player is inside {@link #flushDistance()} ({@link Flush}) or its {@link Mind} is startled: away
 *      through {@link BirdBehaviour#away} and {@link Spots#jitter};</li>
 *  <li>HOVER ({@link #hoverAt}): the bird holds a point by {@link Hover}'s small corrections and the model reads
 *      {@link #hover(float)};</li>
 *  <li>WALL mode (the wren): a bird on a wall face is held there without gravity and hops along it.</li></ul>
 *
 *  Pieces the bird-nest program (bn/main) adds later plug into {@link #routineTick} and {@link #nestBusy}:
 *  {@code BirdRoutine}, {@code ForageTrips}, {@code Courtship}, {@code Territory}, {@code Brood}, {@code LooseFlock}.
 *  They are not on this branch, so this class names none of them.
 *
 *  The render contract (read on either side): {@link #flightPhase}, {@link #motion}, {@link #hover}, {@link #perched},
 *  {@link #peck}, {@link #perchAct}, {@link #actTicks}, {@link #display}, {@link #beg}, {@link #crouch}, {@link #baby} and
 *  {@link #wallFace}. */
public abstract class PerchBird extends AgeableMob implements Mind.Holder,BirdBehaviour.Nester,Brood.Chick {
    /** The small things a bird does on a perch or the ground; the model draws one of them at a time. */
    public enum Act {
        NONE(0),PECK(12),PREEN(40),BOB(16),SING(50),STRETCH(20),DUST(60),DRINK(24);
        public final int ticks;
        Act(int ticks) {this.ticks=ticks;}
    }
    private enum Stance {SETTLED,WALKING,FLYING}

    private static final EntityDataAccessor<Byte> FLIGHT=BirdMotion.define(PerchBird.class);
    private static final EntityDataAccessor<Byte> HOVER=SynchedEntityData.defineId(PerchBird.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> PERCHED=SynchedEntityData.defineId(PerchBird.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> PECK=SynchedEntityData.defineId(PerchBird.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> ACT=SynchedEntityData.defineId(PerchBird.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> ACT_TICKS=SynchedEntityData.defineId(PerchBird.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> DISPLAY=SynchedEntityData.defineId(PerchBird.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> BEG=SynchedEntityData.defineId(PerchBird.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CROUCH=SynchedEntityData.defineId(PerchBird.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> SITTING=SynchedEntityData.defineId(PerchBird.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CARRY=SynchedEntityData.defineId(PerchBird.class,EntityDataSerializers.BOOLEAN);
    /** 0 = not on a wall, else 1 + the horizontal data value of the face the bird looks at the wall through. */
    private static final EntityDataAccessor<Byte> WALL=SynchedEntityData.defineId(PerchBird.class,EntityDataSerializers.BYTE);

    /** Walking speed multiplier for a hop on foot, and the shortest and longest it sits on a perch (ticks). */
    public static final double WALK=.9;
    public static final int DWELL_LEAST=60,DWELL_SPREAD=140;
    /** A hop on foot is for a perch this close and no more than this much higher; anything else is flown. */
    public static final double HOP_REACH=3.5,HOP_UP=.6;
    /** The default flush distance of a bird that does not set its own. */
    public static final double FLUSH_DEFAULT=7;

    private final BirdFlight wings;
    private Mind mind;
    private PerchFinder finder;
    private PerchFinder.Perch target;
    private Spots.Approach approach;
    private Stance stance=Stance.SETTLED;
    private int dwell=20,actLeft,since;
    private Vec3 hoverPoint;
    private final double hoverPhase;
    private BlockPos nestAt,wallSupport;
    private UUID mate;
    private NestingGoal nesting;
    private PerchGoal perchGoal;
    private int savedPhase;
    private boolean wildAmbient;
    /** BN-12 (Brood.Chick): where a nestling is pinned, and its alarm crouch in ticks. */
    private Brood.Pin pin;
    private int crouchTicks;
    /** The fastest a hover steers (blocks a tick): {@link Hover#MAX_SPEED}, more while a bird darts between points. */
    private double hoverMax=Hover.MAX_SPEED;

    /** Client only, eased from the synced values. */
    public float hoverO,hover,peckO,peck;
    public final BirdMotion motion=new BirdMotion();

    protected PerchBird(EntityType<? extends PerchBird> type,Level level,double cruiseHeight,double cruiseSpeed,double climb) {
        super(type,level);
        wings=new BirdFlight(this,cruiseHeight,cruiseSpeed,climb);
        hoverPhase=random.nextDouble()*Math.PI*2;
    }

    public static AttributeSupplier.Builder createAttributes(double health,double speed) {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,health).add(Attributes.MOVEMENT_SPEED,speed)
                .add(Attributes.FOLLOW_RANGE,24).add(Attributes.ATTACK_DAMAGE,1.0);
    }

    // ---------------------------------------------------------------- what a card supplies

    /** The species' mind (see {@code Minds}). */
    protected abstract Mind.Profile profile();
    /** Which perches it uses. */
    protected abstract EnumSet<PerchFinder.Kind> perchKinds();
    /** A player within this many blocks (half when sneaking) flushes it. */
    protected double flushDistance() {return FLUSH_DEFAULT;}
    /** Relative weight of an act (the acts it does and does not do: the hummingbird never dust-bathes). */
    protected int actWeight(Act act) {
        return switch(act) {case PECK->3;case PREEN->2;case BOB->2;default->0;};
    }
    /** A species' liking for a perch (added to the score): height, kind, near water. */
    protected double perchWeight(PerchFinder.Perch perch) {return 0;}
    /** Ticks it sits on a perch before it looks for another. */
    protected int dwellTicks() {return DWELL_LEAST+random.nextInt(DWELL_SPREAD);}
    /** Where the nest-program's routine, forage trips and territory plug in: called every tick on the server while the
     *  bird is not busy at its nest and not flying. */
    protected void routineTick() {}
    /** The goals this bird holds, for a test (the tests' plain level builds none). */
    java.util.List<Goal> goalsForTest() {
        if(goalSelector.getAvailableGoals().isEmpty()) registerGoals();
        var out=new java.util.ArrayList<Goal>();
        for(var wrapped:goalSelector.getAvailableGoals()) out.add(wrapped.getGoal());
        return out;
    }
    /** A bird has gone up from a perch or the ground (the kingfisher's whistle). */
    protected void tookOff() {}
    /** A bird was flushed by a player or a fright (the ptarmigan's whirr). */
    protected void flushed() {}
    /** A mod sound of this animal, or {@code fallback} while the soundscape task (SF2-41a) has not registered it. */
    protected static net.minecraft.sounds.SoundEvent voice(String animal,String part,net.minecraft.sounds.SoundEvent fallback) {
        try {return org.realisticworldgen.fabric.AtmosphereContent.voice(animal,part);}
        catch(IllegalArgumentException notYet) {return fallback;}
    }
    /** Plays a voice at the bird (server side). */
    protected void cry(String animal,String part,net.minecraft.sounds.SoundEvent fallback,float volume,float pitch) {
        var sound=voice(animal,part,fallback);
        if(sound!=null&&level() instanceof ServerLevel server) {
            playSound(sound,volume,pitch);
            if(!isSilent()&&volume>0)Lyrebird.heard(server,blockPosition(),sound);
        }
    }
    /** A card's own goals (worm pull, plunge, flower visit, wall hop...), added at priority 4 and below. */
    protected void registerBirdGoals() {}

    @Override public Mind mind() {if(mind==null) mind=new Mind(profile(),random);return mind;}

    // ---------------------------------------------------------------- goals and data

    protected boolean buildsNest() {return true;}

    @Override protected void registerGoals() {
        perchGoal=new PerchGoal();
        if(buildsNest()) {
            nesting=new NestingGoal(this,this);
            if(kind().species()!=BirdEggs.Species.CANARY)
                goalSelector.addGoal(1,new DefendNestGoal(this,this,kind().defend()));
            goalSelector.addGoal(2,nesting);
        }
        goalSelector.addGoal(3,perchGoal);
        registerBirdGoals();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(FLIGHT,(byte)0);
        data.define(HOVER,(byte)0);
        data.define(PERCHED,false);
        data.define(PECK,(byte)0);
        data.define(ACT,(byte)0);
        data.define(ACT_TICKS,0);
        data.define(DISPLAY,(byte)0);
        data.define(BEG,false);
        data.define(CROUCH,false);
        data.define(SITTING,false);
        data.define(CARRY,false);
        data.define(WALL,(byte)0);
    }

    // ---------------------------------------------------------------- the render contract

    public BirdFlight.Phase flightPhase() {return BirdFlight.phase(entityData.get(FLIGHT));}
    /** 0..1: how far into a hover. */
    public float hover(float partial) {return Mth.lerp(partial,hoverO,hover);}
    public boolean perched() {return entityData.get(PERCHED);}
    /** 0..1: a peck's phase. */
    public float peck(float partial) {return Mth.lerp(partial,peckO,peck);}
    /** The perching act (BN-11's {@link BirdBehaviour.Nester#act} is the byte code of the shared routine; this is the perch bird's own). */
    public Act perchAct() {return Act.values()[Math.clamp(entityData.get(ACT),0,Act.values().length-1)];}
    /** Ticks into the current act. */
    public int actTicks() {return entityData.get(ACT_TICKS);}
    /** 0..1: a courtship display. */
    public float display() {return Math.clamp(entityData.get(DISPLAY)/100F,0,1);}
    public boolean beg() {return entityData.get(BEG);}
    public boolean crouching() {return entityData.get(CROUCH)||sitting();}
    // ---- Brood.Chick: a nestling pinned in its hollow or burrow until it can fly (BN-12)
    @Override public Vec3 pinPoint() {return pin==null?null:pin.point();}
    @Override public void setPin(Brood.Pin next) {pin=next;}
    @Override public void beg(boolean begging) {entityData.set(BEG,begging);}
    /** Alarm crouch ticks left ({@link Brood.Chick}); the hen's or the sitter's crouch is {@link #crouching()}. */
    @Override public int crouch() {return crouchTicks;}
    @Override public void setCrouch(int ticks) {crouchTicks=ticks;if(ticks>0) entityData.set(CROUCH,true);else if(!sitting()) entityData.set(CROUCH,false);}
    /** Drawn at vanilla baby scale with the head scaled up. */
    public boolean baby() {return isBaby();}
    /** The horizontal direction the bird looks into the wall through, or null when it is not on a wall. */
    public Direction wallFace() {
        int w=entityData.get(WALL);
        return w<=0?null:Direction.from2DDataValue((w-1)&3);
    }
    public boolean onWall() {return entityData.get(WALL)>0;}
    public boolean hovering() {return entityData.get(HOVER)>0;}

    protected void setAct(Act act) {
        entityData.set(ACT,(byte)act.ordinal());
        entityData.set(ACT_TICKS,0);
        actLeft=act.ticks;
    }
    protected void setDisplay(float v) {entityData.set(DISPLAY,(byte)Math.clamp(Math.round(v*100),0,100));}
    protected void setBeg(boolean beg) {entityData.set(BEG,beg);}
    protected void setCrouch(boolean crouch) {entityData.set(CROUCH,crouch);}
    protected void setCarrying(boolean carrying) {entityData.set(CARRY,carrying);}
    /** Drive the peck value (0..1) from a card's own goal. */
    protected void setPeck(float phase) {entityData.set(PECK,(byte)Math.clamp(Math.round(phase*100),0,100));}

    // ---------------------------------------------------------------- hover

    /** Hold {@code point} in the air until {@link #endHover}. */
    public void hoverAt(Vec3 point) {hoverPoint=point;hoverMax=Hover.MAX_SPEED;}
    /** The same, flying to the point at up to {@code maxSpeed} blocks a tick (a dart between flowers). */
    public void hoverAt(Vec3 point,double maxSpeed) {hoverPoint=point;hoverMax=maxSpeed;}
    public void endHover() {hoverPoint=null;hoverMax=Hover.MAX_SPEED;}
    /** A card's goal has let go of the bird: look for a perch within a few ticks rather than after the rest of the old dwell. */
    protected void perchSoon() {dwell=Math.min(dwell,5);}
    protected boolean flying() {return wings.flying();}
    public Vec3 hoverPoint() {return hoverPoint;}

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        if(!level().isClientSide()&&isLocalInstanceAuthoritative()&&hoverPoint!=null&&!wings.flying()&&wallSupport==null) {
            setDeltaMovement(Hover.steer(position(),getDeltaMovement(),Hover.bobbed(hoverPoint,tickCount,hoverPhase),Hover.GAIN,hoverMax));
        }
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!isLocalInstanceAuthoritative()) return;
        wings.tick();
        BirdMotion.send(this,FLIGHT,wings);
        byte h=(byte)(hoverPoint!=null&&!wings.flying()?100:0);
        if(entityData.get(HOVER)!=h) entityData.set(HOVER,h);
        mind().tick(this);
        // the flush check runs whatever goal holds the bird (a stroll, a freeze, a worm pull), not only while it perches
        if(++since>=4) {since=0;if(checkFlush()) return;}
        if(wallSupport!=null&&tickCount%10==0&&level().getBlockState(wallSupport).isAir()) releaseWall();
        if(wallSupport!=null) setDeltaMovement(Vec3.ZERO);
        if(!wings.flying()&&!nestBusy()) routineTick();
        if(entityData.get(ACT)!=0) entityData.set(ACT_TICKS,entityData.get(ACT_TICKS)+1);
    }

    private void ease() {
        hoverO=hover;peckO=peck;
        hover=Hover.ease(hover,hovering());
        peck=Math.clamp(entityData.get(PECK)/100F,0,1);
        motion.tick(flightPhase()!=BirdFlight.Phase.GROUNDED,onGround()||perched(),flightPhase());
    }

    /** Whether the nest has hold of the bird (building, laying, sitting, or bringing food to chicks). */
    protected boolean nestBusy() {
        if(nesting==null||nestAt==null) return false;
        return switch(nesting.phase()) {
            case BUILD,LAY,SIT->true;
            case BROOD->carryingFood();
            default->false;
        };
    }

    // ---------------------------------------------------------------- the perch goal

    /** Sits, acts, looks for another perch, hops or flies to it, and flushes. The only goal here that moves a bird that
     *  has no nest to see to. */
    private final class PerchGoal extends Goal {
        PerchGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {return !isBaby()&&!nestBusy();}
        @Override public boolean canContinueToUse() {return canUse();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void stop() {
            if(finder!=null) finder.release();
            target=null;approach=null;stance=Stance.SETTLED;
        }
        @Override public void tick() {perchTick();}
    }

    private PerchFinder finder() {
        if(finder==null) finder=new PerchFinder(perchKinds(),Spots.Claims.of(level()),getUUID());
        return finder;
    }

    private void perchTick() {
        long now=level().getGameTime();
        if(wings.flying()) {stance=Stance.FLYING;return;}
        if(stance==Stance.FLYING) {
            stance=Stance.SETTLED;
            if(target!=null) arriveAt(target);
            else dwell=5+random.nextInt(15);
            return;
        }
        if(stance==Stance.WALKING) {
            var state=approach==null?Spots.State.GAVE_UP:approach.tick();
            if(state!=Spots.State.MOVING) {stance=Stance.SETTLED;settle();}
            return;
        }
        if(hoverPoint!=null) return;
        if(now%100==0) finder().refresh(now);
        if(actLeft>0) {
            if(--actLeft==0) {entityData.set(ACT,(byte)0);}
            return;
        }
        if(--dwell>0) {
            if(random.nextInt(40)==0) startAct();
            return;
        }
        var perch=finder().find(new PerchFinder.LevelSite(level()),blockPosition(),random,now,this::perchWeight);
        if(perch==null) {dwell=10+random.nextInt(30);return;}
        go(perch);
    }

    private void startAct() {
        int total=0;
        for(var a:Act.values()) if(a!=Act.NONE) total+=Math.max(0,actWeight(a));
        if(total<=0) return;
        int roll=random.nextInt(total);
        for(var a:Act.values()) {
            if(a==Act.NONE) continue;
            roll-=Math.max(0,actWeight(a));
            if(roll<0) {setAct(a);return;}
        }
    }

    private void go(PerchFinder.Perch perch) {
        releaseWall();
        entityData.set(PERCHED,false);
        target=perch;
        var p=perch.point();
        double dx=p.x-getX(),dz=p.z-getZ(),dy=p.y-getY();
        if(perch.kind()!=PerchFinder.Kind.WALL&&Math.sqrt(dx*dx+dz*dz)<=HOP_REACH&&dy<=HOP_UP&&dy>=-3&&onGround()) {
            approach=Spots.approach(this,p,WALK);
            stance=Stance.WALKING;
        } else {
            wings.flyTo(BlockPos.containing(p.x,perch.support().getY()+1,p.z));
            tookOff();
            stance=Stance.FLYING;
        }
    }

    /** The flight ended: walk the last of it to the jittered point, or take hold of the wall. */
    private void arriveAt(PerchFinder.Perch perch) {
        if(perch.kind()==PerchFinder.Kind.WALL) {
            if(!new PerchFinder.LevelSite(level()).canGrip(perch,getBoundingBox(),wings.arrived())) {
                finder().release();
                target=null;
                dwell=5;
                return;
            }
            holdWall(perch);settle();return;
        }
        approach=Spots.approach(this,perch.point(),WALK);
        stance=Stance.WALKING;
    }

    private void settle() {
        entityData.set(PERCHED,true);
        dwell=dwellTicks();
    }

    // ---------------------------------------------------------------- the wall

    private void holdWall(PerchFinder.Perch perch) {
        wallSupport=perch.support();
        var face=perch.face();
        entityData.set(WALL,(byte)(1+face.getOpposite().get2DDataValue()));
        setDeltaMovement(Vec3.ZERO);
        setPos(perch.point().x,perch.point().y-getBbHeight()*.5,perch.point().z);
        setYRot(face.getOpposite().toYRot());setYHeadRot(getYRot());yBodyRot=getYRot();
    }
    private void releaseWall() {
        wallSupport=null;
        if(entityData.get(WALL)!=0) entityData.set(WALL,(byte)0);
    }

    // ---------------------------------------------------------------- flush

    /** A companion may wait for a hand feeding instead of taking alarm at the visitor. */
    protected boolean calmAround(Player visitor) {return false;}
    protected final void companionPerch(boolean settled) {entityData.set(PERCHED,settled);}

    private boolean checkFlush() {
        if(isBaby()||nestBusy()) return false;
        Player player=level().getNearestPlayer(this,flushDistance());
        if(calmAround(player)) return false;
        Vec3 from=null;
        if(player!=null&&!player.isSpectator()&&Flush.should(player.distanceTo(this),player.isShiftKeyDown(),flushDistance())) from=player.position();
        else if(BirdBehaviour.startled(this,mind())) from=mind().threatAt();
        if(from==null) return false;
        flushFrom(from);
        return true;
    }

    /** Up and away: {@link BirdBehaviour#away} picks the side, {@link Spots#jitter} the point. */
    protected void flushFrom(Vec3 from) {
        finder().release();
        releaseWall();
        hoverPoint=null;
        entityData.set(PERCHED,false);
        entityData.set(ACT,(byte)0);actLeft=0;
        var cell=BirdBehaviour.away(this,from,14,3);
        var p=Spots.jitter(new PerchFinder.LevelSite(level()),cell,random,1.5,null);
        target=null;approach=null;
        boolean wasFlying=wings.flying();
        wings.flyTo(BlockPos.containing(p));
        if(!wasFlying) {tookOff();flushed();}
        stance=Stance.FLYING;
        dwell=0;
    }

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()&&!isBaby()&&source.getSourcePosition()!=null) flushFrom(source.getSourcePosition());
        return hurt;
    }

    // ---------------------------------------------------------------- the nest

    @Override public BlockPos nest() {return nestAt;}
    @Override public void setNest(BlockPos pos) {nestAt=pos;savedPhase=0;}
    @Override public boolean sitting() {return entityData.get(SITTING);}
    @Override public void setSitting(boolean sitting) {entityData.set(SITTING,sitting);entityData.set(CROUCH,sitting);}
    @Override public boolean carryingFood() {return entityData.get(CARRY);}
    @Override public void gaveFood() {entityData.set(CARRY,false);}
    @Override public BirdFlight flight() {return wings;}
    /** Use the lip of an offered cavity or the surface of a cup, even at very short range.
     * A walking path to the trunk or to the floor beneath a hedge is not an arrival. */
    protected final Vec3 homePoint(BlockPos pos) {
        if(pos==null||!level().hasChunkAt(pos)||!kind().species().cupNester()) return null;
        var state=level().getBlockState(pos);
        if(state.getBlock() instanceof TreeHollowBlock&&kind().species().inHollow()) {
            var side=state.getValue(TreeHollowBlock.FACING);
            if(!level().hasChunkAt(pos.relative(side))||!level().getBlockState(pos.relative(side)).isAir()) return null;
            var mouth=TreeHollowBlock.mouth(pos,state);
            return new Vec3(mouth.x+side.getStepX()*.35,pos.getY()+TreeHollowBlock.floor(state),mouth.z+side.getStepZ()*.35);
        }
        if(state.getBlock() instanceof BirdNestBlock&&state.getValue(BirdNestBlock.KIND)==BirdNestBlock.Kind.CUP
                ||state.isAir()&&pos.equals(nestAt)&&level().getBlockState(pos.below()).is(net.minecraft.tags.BlockTags.LEAVES))
            return Vec3.atBottomCenterOf(pos).add((getId()&1)==0?.09:-.09,.03,0);
        return null;
    }
    @Override public void goTo(BlockPos pos) {
        if(pos==null||wings.flying()||!level().hasChunkAt(pos)) return;
        releaseWall();
        var point=homePoint(pos);
        if(point!=null) {
            if(!level().hasChunkAt(BlockPos.containing(point))) return;
            entityData.set(PERCHED,false);stance=Stance.FLYING;target=null;
            wings.flyTo(BlockPos.containing(point),point);
            return;
        }
        if(pos.distSqr(blockPosition())<=16) {
            // a path that stops within a block of it (BirdTargetLintTests: never a block-centre target)
            var path=getNavigation().createPath(pos,1);
            if(path!=null) getNavigation().moveTo(path,WALK);
        }
        else {entityData.set(PERCHED,false);wings.flyTo(pos);stance=Stance.FLYING;target=null;}
    }
    @Override public boolean reached(BlockPos pos) {
        if(pos==null||wings.flying()||!level().hasChunkAt(pos)) return false;
        var point=homePoint(pos);
        if(point!=null) return position().distanceToSqr(point)<.70;
        double dx=pos.getX()+.5-getX(),dz=pos.getZ()+.5-getZ();
        return dx*dx+dz*dz<=4&&Math.abs(pos.getY()-getY())<=3;
    }
    public UUID mate() {return mate;}
    public void setMate(UUID mate) {this.mate=mate;}
    public NestingGoal nestingPhase() {return nesting;}
    /** The nesting phase ordinal the bird was saved in (the nest program reads it to resume). */
    public int savedPhase() {return savedPhase;}
    public boolean savedBrood() {
        return nesting!=null&&nestAt!=null&&savedPhase==NestingGoal.Phase.BROOD.ordinal()&&kind().species().cupNester();
    }
    /** Same resume hint as a save during SIT when the home chunk unloads first. */
    public void rememberIncubation() {savedPhase=NestingGoal.Phase.SIT.ordinal();}

    /** The nest is the only way to breed. */
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob partner) {return null;}

    // ---------------------------------------------------------------- physics and the rest

    @Override public void travel(Vec3 input) {
        if(onWall()||pin!=null) return;
        if(hovering()) {
            if(isLocalInstanceAuthoritative()) move(MoverType.SELF,getDeltaMovement());
            return;
        }
        super.travel(input);
    }
    @Override protected double getDefaultGravity() {
        return pin!=null||BirdMotion.aloft(this,entityData,FLIGHT,wings)||onWall()||hovering()?0:.08;
    }
    /** Never hurt by a fall, a chick least of all (the nest program's Brood.fallSafe agrees). */
    @Override public boolean causeFallDamage(double distance,float multiplier,DamageSource source) {return false;}
    @Override public boolean isPushable() {return !onWall()&&pin==null;}
    @Override public boolean isInWall() {return !onWall()&&pin==null&&super.isInWall();}
    void setWildAmbient(boolean wild) {wildAmbient=wild;}

    /** Let Mob.checkDespawn apply its own distance and idle rolls only to unattached wild adults. */
    @Override public boolean removeWhenFarAway(double distance) {
        return wildAmbient&&this instanceof SmallFauna small&&!small.stocked()
                &&level() instanceof ServerLevel server&&!VanillaWildlife.custom(server)
                &&!SmallFaunaStock.persistent(this)&&!hasCustomName()&&!mayBeLeashed()&&!isVehicle()&&!isNoAi()
                &&getAge()==0&&pin==null&&mate()==null&&nest()==null&&!sitting()&&!carryingFood()&&!nestBusy();
    }
    @Override public boolean isFlapping() {return BirdMotion.aloft(this,entityData,FLIGHT,wings)||hovering();}

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if(nestAt!=null) {output.putInt("NestX",nestAt.getX());output.putInt("NestY",nestAt.getY());output.putInt("NestZ",nestAt.getZ());}
        if(mate!=null) {output.putLong("MateHi",mate.getMostSignificantBits());output.putLong("MateLo",mate.getLeastSignificantBits());}
        // A second save can precede the first site check. setNest clears this hint on claim or release.
        boolean pending=nestAt!=null&&(savedPhase==NestingGoal.Phase.SIT.ordinal()||savedBrood());
        int phase=nesting==null||pending?savedPhase:nesting.phase().ordinal();
        output.putInt("NestPhase",phase);
        if(nesting!=null&&phase==NestingGoal.Phase.BROOD.ordinal()&&kind().species().cupNester())
            nesting.saveBrood(output);
        output.putBoolean("Carry",carryingFood());
        if(wildAmbient) output.putBoolean("WildAmbient",true);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        int y=input.getIntOr("NestY",Integer.MIN_VALUE);
        nestAt=y==Integer.MIN_VALUE?null:new BlockPos(input.getIntOr("NestX",0),y,input.getIntOr("NestZ",0));
        long hi=input.getLongOr("MateHi",0),lo=input.getLongOr("MateLo",0);
        mate=(hi|lo)==0?null:new UUID(hi,lo);
        savedPhase=input.getIntOr("NestPhase",0);
        if(savedBrood()) nesting.loadBrood(input);
        entityData.set(CARRY,input.getBooleanOr("Carry",false));
        // A pre-existing save does not identify player-placed birds. Keep every unmarked one.
        wildAmbient=input.getBooleanOr("WildAmbient",false);
    }
}
