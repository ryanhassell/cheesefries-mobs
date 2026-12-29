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
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import java.util.UUID;
import org.realisticworldgen.fabric.bird.BirdBehaviour;
import org.realisticworldgen.fabric.bird.BirdLife;
import org.realisticworldgen.fabric.bird.BirdRoutine;
import org.realisticworldgen.fabric.bird.Brood;
import org.realisticworldgen.fabric.bird.Courtship;
import org.realisticworldgen.fabric.bird.Territory;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdFlight;
import org.realisticworldgen.fabric.bird.BirdMotion;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.BirdSeason;
import org.realisticworldgen.fabric.bird.DefendNestGoal;
import org.realisticworldgen.fabric.bird.BirdHomes;
import org.realisticworldgen.fabric.bird.NestingGoal;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Cling;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.wood.Hollows;
import org.realisticworldgen.fabric.wood.LitterBlock;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;
import org.realisticworldgen.fabric.wood.Wood;
import org.realisticworldgen.fabric.wood.WoodlandContent;

/** R307. The woodpecker of the dead wood: a small upright bird clinging to the bark on a stiff tail, drumming.
 *
 *  <h2>What it is FOR (R302)</h2>
 *  It is the animal that MAKES PLACES. Every spring it cuts a fresh nest hole in a dead or dying trunk and every summer it
 *  leaves it, so a wood with woodpeckers in it fills with hollows year on year -- and those hollows are where R306's
 *  squirrels den and cache and where a player finds what the wood's animals have hidden (R303). And it is the animal that
 *  POINTS: its drum carries across a valley, and it drums on DEAD wood, so a player who walks towards the sound finds the
 *  snags, the holes in them and the chips at their feet before ever seeing the bird. It leaves bare patches on the bark
 *  and a litter of chips under the tree it works, so the tree says what it has been doing when the bird has gone.
 *
 *  <h2>On the bark</h2>
 *  It does almost nothing on the ground. It FLIES to a trunk (the shared {@link BirdFlight}: up, across, and down onto the
 *  bark), CLINGS there ({@link Cling}) upright with its tail braced, and HITCHES up the trunk in short hops with its head
 *  turning between them. On a trunk it does three pieces of work, each of which has its own animation, its own sound and
 *  its own mark on the world:
 *  <ul>
 *  <li>DRUMS: rolls of strikes too fast to count, a pause, another roll -- mostly in the breeding season, and far more on a
 *      dead trunk than a live one, because dead wood rings. The sound is heard sixty blocks off.</li>
 *  <li>CHISELS: slower, heavier pecks at one spot for grubs. When it is done the bark there is GONE -- the log is stripped --
 *      a litter of chips lies at the foot, and the bird has a grub, which is what it eats and what it feeds its young.</li>
 *  <li>BORES: its nest hole, through the bird framework's own nesting (R336). The hole is a {@link TreeHollowBlock} and its
 *      three build stages are the bore, the cavity and the bed of chips, and every stage throws chips down the tree.</li>
 *  </ul>
 *
 *  <h2>The nest is the hollow</h2>
 *  Nothing about nesting is written here. {@link NestingGoal} sites, builds, lays, sits, hatches and broods exactly as it
 *  does for the heron; the only differences are the {@link BirdNestBlock.Kind#HOLLOW} this bird declares and the one
 *  answer that makes a woodpecker a woodpecker: {@link #reusesNests()} is false. A sitting bird is IN the hole, with only
 *  its head in the opening, and its chicks are in there with it until they fledge, begging at the hole when a parent
 *  comes back with a grub. */
public final class Woodpecker extends AgeableMob implements Mind.Holder,BirdBehaviour.Nester,Brood.Chick {
    /** The whole of the animal. */
    public enum Work {PERCH,FLY,CLING,HITCH,DRUM,CHISEL,BORE,HOLE}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Woodpecker.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(Woodpecker.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> SITTING=SynchedEntityData.defineId(Woodpecker.class,EntityDataSerializers.BOOLEAN);
    /** R433. Where its body is held, sent: on the bark (1) or in its hole (2). The server holds it there; a client that
     *  did not know gave it gravity, a push and a wall to suffocate in. */
    private static final EntityDataAccessor<Byte> HELD=SynchedEntityData.defineId(Woodpecker.class,EntityDataSerializers.BYTE);
    /** Whether a grub is held in its bill, which is drawn: a player watching a nest sees the parent come in with food. */
    private static final EntityDataAccessor<Boolean> GRUB=SynchedEntityData.defineId(Woodpecker.class,EntityDataSerializers.BOOLEAN);

    /** Half its width, which is how far off the bark its middle is held. */
    public static final double HALF=.18;
    /** The flight: a woodpecker's is short, low, and between trees. */
    public static final double CRUISE_HEIGHT=2.5,CRUISE_SPEED=.105,CLIMB=.065;
    /** A HITCH: a hop up the bark this far, in this many ticks, and a pause of this long either side. */
    public static final double HITCH_UP=.30;
    public static final int HITCH_TICKS=4,HITCH_PAUSE=12,HITCH_PAUSE_SPREAD=26;
    /** A DRUM: one roll lasts this long -- it is the length of the synthesised roll, so the head and the sound agree -- and a
     *  bout is a few rolls with a listening pause between them. */
    public static final int ROLL_TICKS=13,ROLLS_LEAST=3,ROLLS_SPREAD=4,ROLL_GAP=34,ROLL_GAP_SPREAD=46;
    /** How far a drum carries, as a volume: a variable-range sound reaches sixteen blocks a unit. */
    public static final float DRUM_VOLUME=4F;
    /** A CHISEL: this long at one spot, a peck every this many ticks. */
    public static final int CHISEL_TICKS=90,PECK_EVERY=9;
    /** How long it stays on one tree before it moves on, and a belly lasts. */
    public static final int STAY=500,STAY_SPREAD=700,FED=2600;

    /** R336, R307. A HOLLOW, alone -- a woodpecker holds a territory and never nests in company -- three or four white
     *  eggs, a hole cut over three stages, and a chick that is fed a long while in the dark before it flies. It does not
     *  fetch: it is the tree it builds with. */
    public static final BirdBehaviour.Kind NESTING=new BirdBehaviour.Kind(
            BirdNestBlock.Kind.HOLLOW,BirdBehaviour.ALONE,3,4,280,4200,9000,4,9,BirdEggs.Species.WOODPECKER,false,
            true,org.realisticworldgen.fabric.bird.NestSites.Finder.BORE)
            // BN-12: it drums to a mate (DRUM), holds a territory of sixteen round its hole, and its young are NESTLINGS.
            .lived(BirdRoutine.Routine.GENERIC,Courtship.Display.DRUM,16,BirdBehaviour.Young.ALTRICIAL);

    private Work work=Work.PERCH;
    private int timer,fed,stay,rolls,gap,hopTimer;
    /** BN-12. The pair, the sex and the act ({@link BirdLife}), and a nestling's pin on its hole ({@link Brood.Chick}). */
    private final BirdLife life=new BirdLife(getUUID());
    private Brood.Pin pin;
    private int crouchTicks;
    // In HOLE only, a negative phase means stay quiet behind the lip. phase() already
    // clamps this to zero for old renderers and for the ambient begging call.
    private static final byte HIDE=-1;
    public float retreatO,retreat;
    /** Whether the chisel under way is a sap well being drilled rather than bark being stripped for grubs. */
    private boolean drill;
    private double hopFrom;
    private BlockPos nestAt,holeAt;
    private NestingGoal nesting;
    private final BirdFlight wings=new BirdFlight(this,CRUISE_HEIGHT,CRUISE_SPEED,CLIMB);
    private final Cling cling=new Cling(this,HALF);
    /** Where it is flying to cling, and which face: set when it takes off, used when it lands. */
    private BlockPos landOn;
    private Direction landFace;
    /** Client only, eased: how far it is on the bark, flying, drumming, pecking, how far into a hole, how braced the tail
     *  is, the wingbeat and the strike cycle. */
    public float clingO,clung,flyO,fly,drumO,drum,peckO,peck,holeO,hole,beatO,beat,strikeO,strike,hopO,hop,grubO,grub;
    /** R430. Client only: the take-off (off the bark or a branch), the climb and the landing, eased from the synced
     *  flight phase. */
    public final BirdMotion motion=new BirdMotion();
    /** R430. The flight's phase, sent: BirdFlight only runs on the server, and the model draws the take-off. */
    private static final EntityDataAccessor<Byte> FLIGHT=BirdMotion.define(Woodpecker.class);

    /** R433. What it knows, wants and fears ({@link Mind}), ticked from its own AI on the server; nothing the client
     *  draws reads it. */
    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.WOODPECKER,random);return mind;}
    public Woodpecker(EntityType<? extends Woodpecker> type,Level level) {
        super(type,level);
        fed=random.nextInt(FED);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,6.0).add(Attributes.MOVEMENT_SPEED,.2)
                .add(Attributes.FOLLOW_RANGE,24).add(Attributes.ATTACK_DAMAGE,1.0);
    }
    @Override protected void registerGoals() {
        nesting=new NestingGoal(this,this);
        // What it drives off its hole: a player, and a squirrel -- the animal that would take its eggs and its hole.
        goalSelector.addGoal(0,new Brood.NestlingGoal(this));
        goalSelector.addGoal(1,new DefendNestGoal(this,this,NESTING.defend()));
        goalSelector.addGoal(2,nesting);
        // BN-12: a bird with a hole chases another of its kind off it (sixteen blocks), and an unpaired male drums to a hen.
        goalSelector.addGoal(3,new Territory.ChaseGoal(this,this,v->aloftTo(BlockPos.containing(v))));
        goalSelector.addGoal(4,new Courtship.CourtshipGoal(this,this,this::flyBeside));
    }
    /** Up off the bark or the ground and across to a point: the woodpecker's only way to be anywhere. */
    private void aloftTo(BlockPos to) {
        if(isBaby()||holeAt!=null) return;
        cling.release();
        wings.flyTo(to);landOn=null;
        setWork(Work.FLY);
    }
    /** The way a woodpecker gets beside a mate or a rival: on the wing, to a point, never a walk. */
    private Spots.Approach flyBeside(Vec3 point) {
        var self=this;
        return Spots.approach(new Spots.Mover() {
            @Override public Vec3 position() {return self.position();}
            @Override public boolean navigationDone() {return !self.wings.flying();}
            @Override public void pathTo(BlockPos block,double speed) {self.aloftTo(block.above());}
            @Override public void stopPath() {}
            @Override public void steerTo(Vec3 p,double speed) {if(!self.wings.flying()) self.aloftTo(BlockPos.containing(p));}
        },point,1.0);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.PERCH.ordinal());
        data.define(PHASE,(byte)0);
        data.define(SITTING,false);
        data.define(FLIGHT,(byte)0);
        data.define(GRUB,false);
        data.define(HELD,(byte)0);
    }
    public Work working() {return Work.values()[Math.clamp(entityData.get(WORK),(byte)0,(byte)(Work.values().length-1))];}
    public float phase() {return Math.clamp(entityData.get(PHASE)/100F,0,1);}
    public boolean hasGrub() {return entityData.get(GRUB);}
    private void setWork(Work next) {
        if(work!=next||working()!=next) entityData.set(WORK,(byte)next.ordinal());
        if(work!=next) {timer=0;entityData.set(PHASE,(byte)0);}
        work=next;
    }
    private void setPhase(int now,int of) {entityData.set(PHASE,(byte)Math.clamp(now*100/Math.max(1,of),0,100));}

    /** R202, R307. Dead wood: a wood the model says is old and rotten enough to be hollow. */
    public static boolean checkSpawnRules(EntityType<Woodpecker> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,net.minecraft.util.RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return MobSpawns.inDeadWood(level,pos);
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!isLocalInstanceAuthoritative()) return;
        byte held=(byte)((cling.on()?1:0)|(holeAt!=null||pin!=null?2:0));
        if(entityData.get(HELD)!=held) entityData.set(HELD,held);
        if(fed>0) fed--;
        // BN-12: a nestling is PINNED in its hole by Brood.NestlingGoal until it can fly; the goal holds it, begs and crouches.
        if(isBaby()&&pin!=null) return;
        wings.tick();
        BirdMotion.send(this,FLIGHT,wings);
        if(wings.flying()) {cling.release();setWork(Work.FLY);return;}
        if(wings.arrived()) landed();
        if(holeAt!=null) {inHole();return;}
        if(getTarget()!=null&&nestAt!=null&&tickCount%40==0) harry(getTarget());
        // R433: on the bark it goes ROUND the trunk from what it has noticed, the way a squirrel does, and keeps the tree
        // between them; only when the thing comes on does it go, to another trunk.
        mind().tick(this);
        if(!nestBusy()) {
            if(BirdBehaviour.startled(this,mind())) {
                cling.release();
                var trunk=Hollows.workTrunk(level(),BirdBehaviour.away(this,mind().threatAt(),14,0),random,false);
                if(trunk!=null&&trunk.distSqr(blockPosition())>36) flyToTrunk(trunk,Hollows.openFace(level(),trunk));
                else {wings.flyTo(BirdBehaviour.away(this,mind().threatAt(),18,4));landOn=null;setWork(Work.FLY);}
                return;
            }
            if(cling.on()&&!cling.turning()&&mind().fear()>=.4F&&mind().threatAt()!=null&&tickCount%10==0) {
                // The face of the trunk looking away from it.
                var at=mind().threatAt();
                var trunk=cling.trunk();
                var away=Direction.getApproximateNearest(trunk.getX()+.5-at.x,0,trunk.getZ()+.5-at.z);
                if(away.getAxis().isHorizontal()&&away!=cling.face()) cling.turnTo(level(),away);
            }
        }
        if(nestBusy()) atNest();
        else switch(work) {
            case FLY,PERCH->perching();
            case CLING->clinging();
            case HITCH->hitching();
            case DRUM->drumming();
            case CHISEL->chiseling();
            case BORE->setWork(Work.CLING);
            case HOLE->setWork(Work.PERCH);
        }
        if(cling.on()) {
            if(!cling.holds(level(),cling.y())&&!cling.turning()) {cling.release();setWork(Work.PERCH);}
            else cling.hold();
        }
    }

    /** Whether the nest has hold of the bird: building, laying and sitting keep it at the hole, and so does coming back
     *  with a grub for the young. */
    private boolean nestBusy() {
        if(nesting==null||nestAt==null) return false;
        return switch(nesting.phase()) {
            case BUILD,LAY,SIT->true;
            case BROOD->hasGrub();
            default->false;
        };
    }
    /** At the nest, the work shows: hammering at the hole while it is being cut, and clinging at its mouth otherwise. The
     *  goal moves it and builds the block; this only says what it looks like. */
    private void atNest() {
        if(!reached(nestAt)) {
            if(cling.on()&&!cling.onColumn(nestAt)&&timer++>60) {timer=0;goTo(nestAt);}
            else if(!cling.on()&&work!=Work.FLY&&timer++>40) {timer=0;goTo(nestAt);}
            else if(cling.on()&&cling.onColumn(nestAt)) hitchTowards(cling.feetAt(nestAt));
            return;
        }
        if(nesting.phase()==NestingGoal.Phase.BUILD) {
            setWork(Work.BORE);
            setPhase(++timer%24,24);
            if(timer%6==0) chips(nestAt,3);
        } else if(work!=Work.CLING) setWork(Work.CLING);
    }

    // ---------------------------------------------------------------- off the bark

    /** On the ground or on a branch, which is never for long: it looks for a trunk and goes to it. */
    private void perching() {
        setWork(Work.PERCH);
        if(++timer<20+random.nextInt(30)) return;
        timer=0;
        // A bird that needs food for its young, or is hungry, wants DEAD wood: that is where the grubs are.
        boolean wantDying=random.nextFloat()<.8F||fed<=0;
        var trunk=Hollows.workTrunk(level(),blockPosition(),random,wantDying);
        if(trunk==null) {
            wings.flyTo(blockPosition().offset(random.nextInt(25)-12,3+random.nextInt(4),random.nextInt(25)-12));
            landOn=null;
            return;
        }
        flyToTrunk(trunk,Hollows.openFace(level(),trunk));
    }
    private void flyToTrunk(BlockPos trunk,Direction face) {
        if(face==null) return;
        landOn=trunk;landFace=face;
        wings.flyTo(trunk.relative(face));
        setWork(Work.FLY);
    }
    /** Down onto the bark it was flying for, if it is still bark; otherwise it simply perches. */
    private void landed() {
        if(landOn!=null&&landFace!=null) {
            cling.attach(landOn,landFace,cling.feetAt(landOn));
            if(cling.holds(level(),cling.y())) {
                stay=STAY+random.nextInt(STAY_SPREAD);
                setWork(Work.CLING);
                playSound(AtmosphereContent.voice("woodpecker","call"),.7F,.95F+random.nextFloat()*.15F);
                landOn=null;
                return;
            }
            cling.release();
        }
        landOn=null;
        setWork(Work.PERCH);
    }

    // ---------------------------------------------------------------- on the bark

    /** CLINGING: still, tail braced, head turning -- and then the next piece of work. */
    private void clinging() {
        stay--;
        if(++timer<HITCH_PAUSE+random.nextInt(HITCH_PAUSE_SPREAD)) return;
        timer=0;
        if(stay<=0) {leave();return;}
        var trunk=cling.trunk();
        boolean dying=Hollows.dying(level(),trunk);
        boolean breeding=BirdSeason.nesting(level(),trunk);
        float roll=random.nextFloat();
        // BN-12: a courting bird drums (the display), on whatever trunk it is on.
        if(life.displaying()) {setWork(Work.DRUM);rolls=ROLLS_LEAST+random.nextInt(ROLLS_SPREAD+1);gap=0;return;}
        // Drumming is a DEAD-WOOD sound: a live trunk is damp and dull and a woodpecker knows the difference.
        if(dying&&roll<(breeding?.34F:.12F)) {setWork(Work.DRUM);rolls=ROLLS_LEAST+random.nextInt(ROLLS_SPREAD+1);gap=0;return;}
        // LIVE WOOD in the growing season: a row of sap wells drilled through the bark, and a drink from a running
        // one -- which the sugar glider and anything else that eats sugar comes to as well (R401).
        var season=BirdSeason.season(level(),trunk);
        boolean growing=season==BirdSeason.Season.SPRING||season==BirdSeason.Season.SUMMER;
        if(!dying&&growing&&roll<.45F&&barkHere()) {
            var at=trunk.relative(cling.face());
            if(level().getBlockState(at).getBlock() instanceof org.realisticworldgen.fabric.wood.SapWellBlock) {
                if(LandStock.stocked(this)||org.realisticworldgen.fabric.wood.SapWellBlock.drink(level(),at)) fed=FED; // AB-2b: a stocked bird drinks without draining the well
                setWork(Work.CLING);
            } else {drill=true;setWork(Work.CHISEL);}
            return;
        }
        // Food, when it wants it or has young to feed.
        boolean wantsFood=fed<=FED/3||nesting!=null&&nesting.phase()==NestingGoal.Phase.BROOD&&!hasGrub();
        if(roll<(wantsFood?.75F:.45F)&&barkHere()) {setWork(Work.CHISEL);return;}
        setWork(Work.HITCH);
        hopFrom=cling.y();hopTimer=0;
    }
    private boolean barkHere() {return Wood.of(level().getBlockState(cling.trunk()))!=null;}
    /** HITCHING: a quick hop up the bark. At the top of the bark it goes round to another face or leaves. */
    private void hitching() {
        if(++hopTimer<=HITCH_TICKS) {
            double target=hopFrom+HITCH_UP*hopTimer/HITCH_TICKS;
            if(!cling.climb(level(),target-cling.y())) {
                // The bark has run out above it, or something is in the way: round the trunk, or off it.
                var side=random.nextBoolean()?cling.face().getClockWise():cling.face().getCounterClockWise();
                if(!cling.turnTo(level(),side)) leave();
                setWork(Work.CLING);
                return;
            }
            setPhase(hopTimer,HITCH_TICKS);
            return;
        }
        setWork(Work.CLING);
    }
    /** Hitch towards a height on the same trunk: up by hops, or down by backing (a woodpecker descends tail first). */
    private void hitchTowards(double feet) {
        double d=feet-cling.y();
        if(Math.abs(d)<.08) return;
        cling.climb(level(),Math.clamp(d,-.08,.08));
        setWork(Work.HITCH);
        setPhase(tickCount%HITCH_TICKS,HITCH_TICKS);
    }
    /** THE DRUM. Rolls and listening pauses; the head is a blur through a roll and still through a pause. */
    private void drumming() {
        if(gap>0) {
            gap--;
            setPhase(0,1);
            return;
        }
        timer++;
        setPhase(timer,ROLL_TICKS);
        if(timer==1) {
            // A resonant dead trunk rings lower and longer than a living one, and the pitch says which.
            float pitch=.94F+random.nextFloat()*.12F;
            playSound(AtmosphereContent.voice("woodpecker","drum"),DRUM_VOLUME,pitch);
            chips(cling.trunk(),1);
        }
        if(timer<ROLL_TICKS) return;
        timer=0;
        if(--rolls<=0) {setWork(Work.CLING);return;}
        gap=ROLL_GAP+random.nextInt(ROLL_GAP_SPREAD);
    }
    /** CHISELING for grubs. When it is done the bark is gone from that part of the trunk, the chips are at its foot, and the
     *  bird has eaten -- or, with young in a hole, holds the grub for them. */
    private void chiseling() {
        timer++;
        setPhase(timer%PECK_EVERY,PECK_EVERY);
        if(timer%PECK_EVERY==1) {
            playSound(AtmosphereContent.voice("woodpecker","tap"),.55F,.9F+random.nextFloat()*.25F);
            chips(cling.trunk(),2);
        }
        if(timer<CHISEL_TICKS) return;
        var trunk=cling.trunk();
        if(!level().hasChunkAt(trunk)) {drill=false;setWork(Work.CLING);return;}
        boolean wild=!LandStock.stocked(this)&&Hollows.mayBore(level())&&BirdHomes.wildTrunk(level(),trunk);
        if(drill) {
            // A SAP WELL, not a strip: the bark stays on and a row of holes runs through it, and the tree bleeds.
            drill=false;
            var at=trunk.relative(cling.face());
            if(wild&&level() instanceof ServerLevel server&&server.hasChunkAt(at)&&server.getBlockState(at).isAir()&&Wood.of(server.getBlockState(trunk))!=null)
                server.setBlock(at,org.realisticworldgen.fabric.wood.WoodlandContent.SAP_WELL.defaultBlockState()
                        .setValue(org.realisticworldgen.fabric.wood.SapWellBlock.FACING,cling.face()),3);
            setWork(Work.CLING);
            return;
        }
        var state=level().getBlockState(trunk);
        var wood=Wood.of(state);
        if(wild&&wood!=null&&wood.strips()&&!Wood.bare(state)&&level() instanceof ServerLevel server) {
            // The bark comes away where it worked: the log is stripped, as an axe would strip it, keeping its axis.
            server.setBlock(trunk,wood.stripped().defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS,
                    state.getValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS)),3);
        }
        if(wild&&level() instanceof ServerLevel server) {
            var foot=LitterBlock.foot(server,trunk.relative(cling.face()));
            if(foot!=null&&server.getBlockState(foot).isAir()&&random.nextInt(3)==0) WoodChipsBlock.lay(server,foot); // AB-2b
        }
        boolean young=nesting!=null&&nesting.phase()==NestingGoal.Phase.BROOD;
        if(young&&!hasGrub()) entityData.set(GRUB,true);
        else fed=FED+random.nextInt(FED/2);
        setWork(Work.CLING);
    }
    /** Off this tree and on to another. */
    private void leave() {
        cling.release();
        timer=0;
        var trunk=Hollows.workTrunk(level(),blockPosition(),random,random.nextFloat()<.75F);
        if(trunk!=null&&!cling.onColumn(trunk)) flyToTrunk(trunk,Hollows.openFace(level(),trunk));
        else {
            wings.flyTo(blockPosition().offset(random.nextInt(21)-10,2,random.nextInt(21)-10));
            setWork(Work.FLY);
        }
    }
    /** The bark's own particles, thrown off the trunk at the bird's bill. */
    private void chips(BlockPos trunk,int count) {
        if(!(level() instanceof ServerLevel server)) return;
        var state=server.getBlockState(trunk);
        if(state.isAir()) return;
        var at=position().add(0,getBbHeight()*.7,0);
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,state),at.x,at.y,at.z,count,.06,.06,.06,.04);
    }

    // ---------------------------------------------------------------- in a hole

    /** IN THE HOLE: held in the cavity with its head at the opening, facing out, for as long as it sits. */
    private void inHole() {
        // Older saves can retain a hole after the nest was forgotten. Exit on the first
        // authoritative step, when the bark can be checked without loading a chunk.
        if(!holeAt.equals(nestAt)||!level().hasChunkAt(holeAt)) {setSitting(false);return;}
        var state=level().getBlockState(holeAt);
        if(!(state.getBlock() instanceof TreeHollowBlock)) {holeAt=null;setSitting(false);setWork(Work.PERCH);return;}
        setWork(Work.HOLE);
        var facing=state.getValue(TreeHollowBlock.FACING);
        var mouth=TreeHollowBlock.mouth(holeAt,state);
        double y=holeAt.getY()+TreeHollowBlock.floor(state);
        setPos(mouth.x-facing.getStepX()*.30,y,mouth.z-facing.getStepZ()*.30);
        setDeltaMovement(Vec3.ZERO);
        float yaw=facing.toYRot();
        setYRot(yaw);yBodyRot=yaw;
    }

    // ---------------------------------------------------------------- BN-12: the nestling (Brood.Chick)

    /** A CHICK stays in the hole it hatched in until it can fly: {@link Brood.NestlingGoal} pins it (folded from the old
     *  nestling code) and the begging phase is what the model reads. */
    @Override public Vec3 pinPoint() {return pin==null?null:pin.point();}
    @Override public void setPin(Brood.Pin next) {
        if(pin!=null||next!=null)setPhase(0,1);
        pin=next;
        crouchTicks=0;
        if(next!=null)setWork(Work.HOLE);
        else if(work==Work.HOLE&&holeAt==null)setWork(Work.PERCH);
    }
    @Override public void beg(boolean begging) {
        if(isBaby()&&pin!=null&&crouchTicks==0)setPhase(begging?100:0,100);
    }
    @Override public int crouch() {return crouchTicks;}
    @Override public void setCrouch(int ticks) {
        if(pin==null||!isBaby())return;
        // The existing nestling goal refreshes the alarm and decrements it every step.
        // Only sync the edges. Wait for a fresh parent check before reopening the bill.
        if((ticks>0)!=(crouchTicks>0))entityData.set(PHASE,ticks>0?HIDE:(byte)0);
        crouchTicks=ticks;
    }

    // ---------------------------------------------------------------- defending

    /** A woodpecker cannot fight on the ground. It flies at the intruder, over its head, calling, and back to its tree. */
    private void harry(LivingEntity intruder) {
        // This extra pass can run between the nest goal's target checks.
        if(!isAlive()||!intruder.isAlive()||intruder.level()!=level()
                ||!nestAt.closerToCenterThan(intruder.position(),NESTING.defend())||!hasLineOfSight(intruder)) return;
        if(holeAt!=null) {holeAt=null;setSitting(false);}
        cling.release();
        playSound(AtmosphereContent.voice("woodpecker","alarm"),1F,1F+random.nextFloat()*.1F);
        wings.flyTo(BlockPos.containing(intruder.getX(),intruder.getY()+intruder.getBbHeight()+1.2,intruder.getZ()));
        landOn=null;
        setWork(Work.FLY);
        if(distanceToSqr(intruder)<5&&level() instanceof ServerLevel server) doHurtTarget(server,intruder);
    }

    // ---------------------------------------------------------------- R336: the nest

    @Override public BirdBehaviour.Kind kind() {return NESTING;}
    @Override public BlockPos nest() {return nestAt;}
    @Override public void setNest(BlockPos pos) {
        if(holeAt!=null&&!holeAt.equals(pos)) setSitting(false);
        nestAt=pos;
    }
    @Override public boolean sitting() {return entityData.get(SITTING);}
    /** SITTING IS BEING IN THE HOLE. Down into it to sit, and out onto the bark at its mouth when it stops. */
    @Override public void setSitting(boolean down) {
        if(down==sitting()) return;
        entityData.set(SITTING,down);
        if(down&&nestAt!=null&&level().getBlockState(nestAt).getBlock() instanceof TreeHollowBlock) {
            cling.release();holeAt=nestAt;
        } else if(!down&&holeAt!=null) {
            var at=holeAt;holeAt=null;
            var state=level().hasChunkAt(at)?level().getBlockState(at):null;
            if(state!=null&&state.getBlock() instanceof TreeHollowBlock) {
                cling.attach(at,state.getValue(TreeHollowBlock.FACING),cling.feetAt(at));
                setWork(Work.CLING);
            } else setWork(Work.PERCH);
        }
    }
    @Override public boolean carryingFood() {return hasGrub();}
    @Override public void gaveFood() {entityData.set(GRUB,false);}
    @Override public BirdFlight flight() {return wings;}
    @Override public AgeableMob chick() {return WoodlandLife.WOODPECKER.create(level(),EntitySpawnReason.BREEDING);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob partner) {
        var child=chick();
        LandStock.inherit(this,partner,child);
        return child;
    }
    @Override public boolean reusesNests() {return false;}
    @Override public UUID mate() {return life.mate();}
    @Override public void setMate(UUID mate) {life.setMate(mate);}
    @Override public boolean male() {return life.male();}
    @Override public void setMale(boolean male) {life.setMale(male);}
    /** It lays only with a mate alive within 64 (D3). */
    @Override public boolean needsMate() {return true;}
    @Override public byte act() {return life.act();}
    @Override public int actTicks() {return life.actTicks();}
    @Override public void setAct(byte act,int ticks) {life.setAct(act,ticks);}
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData group) {
        var out=super.finalizeSpawn(level,difficulty,reason,group);
        life.spawned(this,level,reason);
        return out;
    }
    /** To the nest: round or up its own trunk if it is already on it, and otherwise flown to and landed on beside the
     *  hole, facing the way the hole does -- or the way the hole WILL face, which the wood decides the same way twice. */
    @Override public void goTo(BlockPos pos) {
        if(pos==null||wings.flying()||!level().hasChunkAt(pos)) return;
        var state=level().getBlockState(pos);
        var face=state.getBlock() instanceof TreeHollowBlock?state.getValue(TreeHollowBlock.FACING):Hollows.openFace(level(),pos);
        if(face==null) {aloftTo(pos);return;}
        if(cling.onColumn(pos)) {
            if(cling.face()!=face) {cling.turnTo(level(),face);return;}
            hitchTowards(cling.feetAt(pos));
            return;
        }
        holeAt=null;
        flyToTrunk(pos,face);
    }
    @Override public boolean reached(BlockPos pos) {
        if(pos==null||!level().hasChunkAt(pos)) return false;
        if(pos.equals(holeAt)) return true;
        if(wings.flying()||!cling.onColumn(pos)||cling.turning()) return false;
        var state=level().getBlockState(pos);
        var face=state.getBlock() instanceof TreeHollowBlock?state.getValue(TreeHollowBlock.FACING):Hollows.openFace(level(),pos);
        return cling.face()==face&&Math.abs(cling.y()-cling.feetAt(pos))<.35;
    }
    public NestingGoal nestingPhase() {return nesting;}

    // ---------------------------------------------------------------- the client's easing

    private void ease() {
        clingO=clung;flyO=fly;drumO=drum;peckO=peck;holeO=hole;beatO=beat;strikeO=strike;hopO=hop;grubO=grub;
        var state=working();
        boolean onBark=state==Work.CLING||state==Work.HITCH||state==Work.DRUM||state==Work.CHISEL||state==Work.BORE;
        clung=approach(clung,onBark?1:0,.18F);
        fly=approach(fly,state==Work.FLY?1:0,.16F);
        hole=approach(hole,state==Work.HOLE?1:0,.2F);
        retreatO=retreat;
        boolean hide=state==Work.HOLE&&isBaby()&&entityData.get(PHASE)==HIDE;
        retreat=approach(retreat,hide?1:0,hide?.34F:.10F);
        drum=approach(drum,state==Work.DRUM&&phase()>0?1:0,.5F);
        peck=approach(peck,state==Work.CHISEL||state==Work.BORE?1:0,.25F);
        hop=state==Work.HITCH?phase():approach(hop,0,.3F);
        grub=approach(grub,hasGrub()?1:0,.2F);
        // The strike: a drum roll is fifteen or more strikes a second, which at twenty frames is a blur, and the model
        // draws the blur as the head a hair off the bark at a fast flicker. A chisel is a real stroke, a peck a beat.
        if(drum>.05F) strike=(strike+.45F)%1;
        else if(state==Work.CHISEL||state==Work.BORE) strike=phase();
        else strike=approach(strike,0,.2F);
        // Bounding flight: bursts of beats with the wings shut between them, which is a woodpecker's flight and nobody
        // else's in this mod.
        if(fly>.02F) beat=(beat+.075F)%1;
        motion.tick(state==Work.FLY,onGround()||clung>.5F,BirdFlight.phase(entityData.get(FLIGHT)));
    }
    private static float approach(float value,float target,float rate) {
        return Math.clamp(value+Math.clamp(target-value,-rate,rate),Math.min(value,target),Math.max(value,target));
    }

    // ---------------------------------------------------------------- physics and the rest

    /** R433. On the bark, and in its hole, answered on either side: the server's own state there, what it sent here. */
    private boolean onBark() {return level().isClientSide()?(entityData.get(HELD)&1)!=0:cling.on();}
    private boolean inHoleNow() {return level().isClientSide()?(entityData.get(HELD)&2)!=0:holeAt!=null||pin!=null;}
    @Override public void travel(Vec3 input) {
        if(onBark()||inHoleNow()) return;
        super.travel(input);
    }
    @Override protected double getDefaultGravity() {return BirdMotion.aloft(this,entityData,FLIGHT,wings)||onBark()||inHoleNow()?0:.08;}
    /** Nothing here takes a fall: a chick is Brood.fallSafe and a woodpecker is a flier. */
    @Override public boolean causeFallDamage(double distance,float multiplier,DamageSource source) {
        return BirdLife.hurtsOnFall(this,true)&&super.causeFallDamage(distance,multiplier,source);
    }
    @Override public boolean isPushable() {return !onBark()&&!inHoleNow();}
    /** In a hole its head is in the opening's air, and on the bark its body is beside the tree: it is never in a wall. */
    @Override public boolean isInWall() {return !inHoleNow()&&!onBark()&&super.isInWall();}
    @Override public boolean removeWhenFarAway(double distance) {return false;}

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()&&!isBaby()) {
            if(holeAt!=null) {holeAt=null;entityData.set(SITTING,false);}
            cling.release();
            var away=position().add(position().subtract(source.getSourcePosition()==null?position():source.getSourcePosition())
                    .normalize().scale(10));
            wings.flyTo(BlockPos.containing(away.x,getY()+4,away.z));
            landOn=null;
        }
        return hurt;
    }
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Fed",fed);
        output.putBoolean("Grub",hasGrub());
        put(output,"Nest",nestAt);
        put(output,"Hole",holeAt);
        life.save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        fed=input.getIntOr("Fed",FED);
        entityData.set(GRUB,input.getBooleanOr("Grub",false));
        nestAt=get(input,"Nest");
        holeAt=get(input,"Hole");
        // A resumed goal can cancel before it reaches SIT. Restore the matching flag now.
        entityData.set(SITTING,holeAt!=null);
        life.load(input);
        // A live goal still owns its pin on an in-place reload. Freshly loaded birds
        // acquire one through NestlingGoal as usual. Neither inherits the alarm.
        crouchTicks=0;
        if(pin!=null)setPhase(0,1);
        cling.release();
        setWork(holeAt!=null||pin!=null?Work.HOLE:Work.PERCH);
    }
    static void put(ValueOutput output,String key,BlockPos pos) {
        if(pos==null) return;
        output.putInt(key+"X",pos.getX());output.putInt(key+"Y",pos.getY());output.putInt(key+"Z",pos.getZ());
    }
    static BlockPos get(ValueInput input,String key) {
        int y=input.getIntOr(key+"Y",Integer.MIN_VALUE);
        return y==Integer.MIN_VALUE?null:new BlockPos(input.getIntOr(key+"X",0),y,input.getIntOr(key+"Z",0));
    }

    @Override protected SoundEvent getAmbientSound() {
        // In a hole it is quiet; a chick in one is not, but it is the begging that is heard, and it only begs for a parent.
        if(holeAt!=null||pin!=null) return isBaby()&&phase()>.5F?AtmosphereContent.voice("woodpecker","beg"):null;
        return AtmosphereContent.voice("woodpecker","call");
    }
    @Override public int getAmbientSoundInterval() {return 220;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return AtmosphereContent.voice("woodpecker","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("woodpecker","death");}
    @Override protected void playStepSound(BlockPos pos,BlockState state) {}
    @Override protected float getSoundVolume() {return .6F;}
    @Override public float getVoicePitch() {return isBaby()?1.45F:.95F+random.nextFloat()*.12F;}
    @Override public boolean isFlapping() {return BirdMotion.aloft(this,entityData,FLIGHT,wings);}
    @Override protected Entity.MovementEmission getMovementEmission() {return Entity.MovementEmission.EVENTS;}
}
