package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.Heights;
import org.realisticworldgen.fabric.bird.BirdBehaviour;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdFlight;
import org.realisticworldgen.fabric.bird.BirdLife;
import org.realisticworldgen.fabric.bird.ForageTrips;
import org.realisticworldgen.fabric.bird.BirdMotion;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.BirdRoutine;
import org.realisticworldgen.fabric.bird.BirdSeason;
import org.realisticworldgen.fabric.bird.Brood;
import org.realisticworldgen.fabric.bird.Courtship;
import org.realisticworldgen.fabric.bird.DefendNestGoal;
import org.realisticworldgen.fabric.bird.LooseFlock;
import org.realisticworldgen.fabric.bird.NestSites;
import org.realisticworldgen.fabric.bird.NestingGoal;
import org.realisticworldgen.fabric.bird.Territory;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.UUID;

/** SMALL FAUNA 2.26 (SF2-32), BIRD NESTS A5 and A7. THE FLAMINGO: a tall pink wader of the natron lakes of the Rift (the LESSER) and the
 *  high salars of the Andes (JAMES'S). It is an {@link AgeableMob} and a {@link BirdBehaviour.Nester} (not a {@code PerchBird}: it
 *  perches on nothing), and it writes its own wading; the rules it applies are the pure ones of {@link FlamingoRules}.
 *
 *  <ul>
 *  <li>WADE ({@link WadeGoal}): in water 0.2 to 1.5 deep; every target is a CLAIMED cell ({@link FlamingoRules#chooseWade}) reached at a
 *      jittered point of it ({@link Spots}); with company it drifts with the others ({@link LooseFlock}, which replaces the old follow-the-
 *      leader goal) while it is in or beside the shallows.</li>
 *  <li>FEED ({@link FeedGoal}): head down and inverted, the bill sweeping side to side, once per {@link FlamingoRules#FEED_EVERY} ticks at a
 *      {@link BrineShrimpSwarm} within {@link FlamingoRules#FEED_REACH}, taking 2 to 4 of its shrimp ({@code BrineShrimpSwarm#taken}); with
 *      no swarm in reach it sweeps the water now and then for show.</li>
 *  <li>REST ({@link RestGoal}): on one leg, the head tucked on the back; at night always, by day 400 to 1600 ticks now and then.</li>
 *  <li>MARCH ({@link MarchGoal}): in the breeding season, with six or more adults within 16, the flock packs within 3 and marches one way
 *      for 100 to 200 ticks with its heads flagging; it is also the {@link Courtship.Display#MARCH} of a pair.</li>
 *  <li>FLUSH ({@link RunUpGoal}): a person within 12 (6 sneaking) or a fright: a run-up of 8 to 12 blocks across the water, then a low
 *      flight of 30 to 60 blocks that lands back on water ({@link BirdFlight}).</li>
 *  <li>SODA HARDY: it is in {@code #realistic_worldgen:soda_hardy}, so the natron and soda water never poisons it.</li>
 *  <li>THE NEST (A5): a dense colony (apart 1) of {@code bird_nest} MOUNDS at the wading water's edge ({@link NestSites#mound}), ONE chalky
 *      egg each; the chicks are grey and PRECOCIAL and walk to a creche (slots round the colony's centroid, {@code Brood.FollowGoal}).
 *      A STOCKED flamingo never nests (the stock tag): the colonies are those of the generated mounds and the birds hatched from them.</li></ul>
 *
 *  Eats: brine shrimp. Eaten by: nothing. Drops: feather 0 to 2.
 *  THE RENDER CONTRACT (2.3, 2.26): {@link #work()}, {@link #feed(float)}, {@link #sweep(float)}, {@link #oneLeg()}, {@link #tuck()},
 *  {@link #flag(float)}, {@link #run()}, {@link #flightPhase()}, {@link #variant()}, {@link #sitting()}, {@code isBaby()}. */
public final class Flamingo extends AgeableMob implements Mind.Holder,BirdBehaviour.Nester,Brood.Chick,SmallFauna {
    /** What it is doing, for the model. */
    public enum Work {STAND,WADE,FEED,REST,MARCH,RUN,FLY,NEST}
    /** The two kinds: LESSER (deep pink, a dark carmine bill) on natron and soda lakes, JAMES (paler pink, a yellow-based bill, red legs) on salars. */
    public enum Kind {LESSER,JAMES}

    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Flamingo.class,EntityDataSerializers.BYTE);
    /** The sweep, 0 to 100 over {@link FlamingoRules#SWEEP_TICKS}. */
    private static final EntityDataAccessor<Byte> SWEEP=SynchedEntityData.defineId(Flamingo.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> VARIANT=SynchedEntityData.defineId(Flamingo.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> SITTING=SynchedEntityData.defineId(Flamingo.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> FLIGHT=BirdMotion.define(Flamingo.class);

    public static final double MAX_HEALTH=10,MOVEMENT_SPEED=.22;
    /** The wading pace and the march and run paces, as multipliers on the movement speed. */
    public static final double WADE_SPEED=.8,MARCH_SPEED=.9,RUN_SPEED=1.8;
    /** Low and unhurried: the cruise height over the land, the speed and the climb of a tall bird with its neck and legs stretched. */
    public static final double CRUISE_HEIGHT=4,CRUISE_SPEED=.11,CLIMB=.06;

    /** The idle acts of a flamingo standing in the shallows: it preens, stretches a wing and a leg, shakes, looks about and gabbles; it never
     *  hops, bathes, dusts, suns or dozes (the rest is its own state, on one leg). */
    public static final BirdRoutine.Routine ROUTINE=new BirdRoutine.Routine(3,2,1.2,3,0,1.5,0,0,0,0,0);
    /** A dense colony of mounds one block apart (A5), up to 8 within 5 of the first; ONE egg; precocial young; the march is its display. */
    public static final BirdBehaviour.Kind NESTING=new BirdBehaviour.Kind(
            BirdNestBlock.Kind.MOUND,new BirdBehaviour.Colony(true,1,8,5),1,1,240,4800,8000,1,6,BirdEggs.Species.FLAMINGO,false,false,
            NestSites.Finder.MOUND)
            .lived(ROUTINE,Courtship.Display.MARCH,0,BirdBehaviour.Young.PRECOCIAL);

    private final BirdLife life=new BirdLife(getUUID());
    private final BirdFlight wings=new BirdFlight(this,CRUISE_HEIGHT,CRUISE_SPEED,CLIMB);
    private Mind mind;
    private NestingGoal nesting;
    private ForageTrips.TripGoal trips;
    public ForageTrips.TripGoal forageTrip() {return trips;}
    private BlockPos nestAt;
    private boolean stocked;
    private Brood.Pin pin;
    private int crouchTicks,since,feedIn,boutIn;
    /** Where a fright is from: set by the flush check, taken by {@link RunUpGoal}. */
    private Vec3 runFrom;
    /** Client only, eased from the synced values. */
    public float feedO,feed,flagO,flag,legO,leg,tuckO,tuck,sweepO,sweep;
    public final BirdMotion motion=new BirdMotion();
    /** Client pose history only. A direct flight to the nest has no running stroke to carry over. */
    private boolean ranUp;
    public boolean runningStroke() {
        Work state=work();
        return state==Work.RUN||state==Work.FLY&&ranUp&&motion.launch>0&&motion.launch<1;
    }

    public Flamingo(EntityType<? extends Flamingo> type,Level level) {
        super(type,level);
        setPathfindingMalus(PathType.WATER,0);
        feedIn=random.nextInt(FlamingoRules.FEED_EVERY);
        boutIn=random.nextInt(FlamingoRules.BOUT_EVERY_MOST);
    }

    public static AttributeSupplier.Builder createAttributes() {
        // ATTACK_DAMAGE because DefendNestGoal strikes an intruder at the nest (the heron's lesson).
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED)
                .add(Attributes.FLYING_SPEED,.4).add(Attributes.FOLLOW_RANGE,24).add(Attributes.ATTACK_DAMAGE,1.0);
    }
    /** The stock puts it down in the shallows by day; an egg, a command or a hatch may put it anywhere. */
    public static boolean checkSpawnRules(EntityType<Flamingo> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return true;
    }

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.FLAMINGO,random);return mind;}
    @Override protected PathNavigation createNavigation(Level level) {
        var ground=new GroundPathNavigation(this,level);
        ground.setCanOpenDoors(false);ground.setCanFloat(true);
        return ground;
    }

    // ---------------------------------------------------------------- data and the render contract

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.STAND.ordinal());
        data.define(SWEEP,(byte)0);
        data.define(VARIANT,(byte)0);
        data.define(SITTING,false);
        data.define(FLIGHT,(byte)0);
    }
    public Work work() {return Work.values()[Math.clamp(entityData.get(WORK),0,Work.values().length-1)];}
    private void setWork(Work next) {if(work()!=next) entityData.set(WORK,(byte)next.ordinal());}
    public BirdFlight.Phase flightPhase() {return BirdFlight.phase(entityData.get(FLIGHT));}
    public Kind variant() {return Kind.values()[Math.clamp(entityData.get(VARIANT),0,Kind.values().length-1)];}
    public void setVariant(Kind kind) {entityData.set(VARIANT,(byte)kind.ordinal());}
    /** The head down and inverted. */
    public boolean feeding() {return work()==Work.FEED;}
    /** The sweep of the bill, 0 to 100 as 0 to 1 over a feed. */
    public float sweepPhase() {return Math.clamp(entityData.get(SWEEP)/100F,0,1);}
    public float feed(float partial) {return Mth.lerp(partial,feedO,feed);}
    public float sweep(float partial) {return Mth.lerp(partial,sweepO,sweep);}
    /** Resting: one leg up. */
    public boolean oneLeg() {return work()==Work.REST;}
    /** Resting: the head tucked on the back. */
    public boolean tuck() {return work()==Work.REST;}
    /** The head flagging in a march (or a courtship march), 0 to 1, eased. */
    public float flag(float partial) {return Mth.lerp(partial,flagO,flag);}
    public boolean marching() {return work()==Work.MARCH||life.displaying();}
    /** Running across the water to take off. */
    public boolean run() {return work()==Work.RUN;}
    @Override public boolean sitting() {return entityData.get(SITTING);}

    private void ease() {
        feedO=feed;flagO=flag;legO=leg;tuckO=tuck;sweepO=sweep;
        Work state=work();
        if(state!=Work.FLY) ranUp=state==Work.RUN;
        motion.tick(state==Work.FLY,onGround()||isInWater(),flightPhase());
        feed=approach(feed,feeding()?1:0,.12F);
        sweep=feeding()?sweepPhase():0;
        flag=approach(flag,marching()?1:0,.08F);
        leg=approach(leg,oneLeg()?1:0,.05F);
        tuck=approach(tuck,tuck()?1:0,.04F);
    }
    private static float approach(float value,float target,float rate) {return value+Math.clamp(target-value,-rate,rate);}

    // ---------------------------------------------------------------- goals

    @Override protected void registerGoals() {
        nesting=new NestingGoal(this,this);
        goalSelector.addGoal(0,new RunUpGoal());
        goalSelector.addGoal(1,new DefendNestGoal(this,this,NESTING.defend()));
        goalSelector.addGoal(2,nesting);
        goalSelector.addGoal(2,new Brood.FollowGoal(this,true));
        goalSelector.addGoal(3,new Territory.ChaseGoal(this,this));
        goalSelector.addGoal(3,new Courtship.CourtshipGoal(this,this));
        goalSelector.addGoal(3,new MarchGoal());
        goalSelector.addGoal(4,new RestGoal());
        goalSelector.addGoal(5,new FeedGoal());
        trips=new ForageTrips.TripGoal(this,this,pos->FlamingoRules.wadeCell(shoreOf(level()),pos),
                ()->!nestBusy()&&mind().fear()<.2F&&runFrom==null,
                ()->feedIn<=0&&(work()==Work.STAND||work()==Work.WADE),
                this::feeding,
                ()->{life.stopWalk(this);life.releaseClaim(this);});
        goalSelector.addGoal(6,trips);
        goalSelector.addGoal(6,new LooseFlock.FlockGoal(this,this::flocking,2.0));
        goalSelector.addGoal(7,new WadeGoal());
        goalSelector.addGoal(8,new BirdRoutine.RoutineGoal(this,this,()->work()==Work.STAND&&mind().fear()<.2F));
    }
    /** Test seams: builds the goals (the tests' plain level builds none), finds one by class, and says at which priority it was added. */
    void buildGoalsForTest() {if(goalSelector.getAvailableGoals().isEmpty()) registerGoals();}
    Goal goalOf(Class<?> type) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())) return wrapped.getGoal();
        return null;
    }
    int priorityOf(Class<?> type) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())) return wrapped.getPriority();
        return -1;
    }
    /** Test seam: the fright the next flush will run from. */
    Vec3 runFromForTest() {return runFrom;}
    void frightenForTest(Vec3 from) {runFrom=from;}
    void feedInForTest(int ticks) {feedIn=ticks;}

    public static FlamingoRules.Shore shoreOf(LevelReader level) {
        return shoreOf(level,null);
    }
    // The two-block shore test can cross a chunk edge even if the centre was
    // checked by Spots.scan. Only cache answers for one synchronous search.
    private static FlamingoRules.Shore scanShore(LevelReader level,BlockPos centre) {
        return shoreOf(level,new Spots.LoadedColumns(level,centre.getX(),centre.getZ()));
    }
    private static FlamingoRules.Shore shoreOf(LevelReader level,Spots.LoadedColumns columns) {
        return new FlamingoRules.Shore() {
            private boolean loaded(BlockPos p) {
                return columns==null?level.hasChunkAt(p):columns.loaded(p.getX(),p.getZ());
            }
            @Override public boolean water(BlockPos p) {return loaded(p)&&level.getFluidState(p).is(FluidTags.WATER);}
            @Override public boolean solid(BlockPos p) {return loaded(p)&&level.getBlockState(p).isSolid();}
            @Override public boolean free(BlockPos p) {return loaded(p)&&level.getBlockState(p).getCollisionShape(level,p).isEmpty();}
        };
    }
    private boolean inShallows() {
        var feet=blockPosition();
        var bank=scanShore(level(),feet);
        return FlamingoRules.wadeCell(bank,feet)||FlamingoRules.shoreCell(bank,feet);
    }
    /** It drifts with the flock while it is in or beside the shallows, a third of the time (the rest it wades and feeds about on its own). */
    private boolean flocking() {
        return !isBaby()&&!nestBusy()&&!wings.flying()&&((tickCount/400+getId())%3==0)&&inShallows();
    }
    /** Whether the nest has hold of the bird (building, laying, sitting). */
    private boolean nestBusy() {
        if(nesting==null||nestAt==null) return false;
        return switch(nesting.phase()) {case BUILD,LAY,SIT->true;default->false;};
    }
    private java.util.List<Flamingo> adultsNear(double reach) {
        return level().getEntitiesOfClass(Flamingo.class,getBoundingBox().inflate(reach,6,reach),f->f.isAlive()&&!f.isBaby());
    }

    /** A claimed wading cell, reached at a jittered point of it. */
    public final class WadeGoal extends Goal {
        private Spots.Approach walk;
        private BlockPos cell;
        private int dwell,timeout,look;
        public WadeGoal() {setFlags(EnumSet.of(Flag.MOVE));look=random.nextInt(40);}
        @Override public boolean canUse() {
            if(isBaby()||wings.flying()||nestBusy()||--look>0) return false;
            look=20+random.nextInt(40);
            var env=new Spots.LevelEnv(level());
            cell=FlamingoRules.chooseWade(env,scanShore(level(),blockPosition()),Spots.Claims.of(level()),getUUID(),blockPosition(),random,level().getGameTime());
            return cell!=null;
        }
        @Override public boolean canContinueToUse() {return !isBaby()&&!wings.flying()&&(walk!=null||dwell>0);}
        @Override public void start() {
            walk=Spots.approach(Flamingo.this,Spots.jitter(new Spots.LevelEnv(level()),cell,random,.45),WADE_SPEED);
            dwell=0;timeout=600;setWork(Work.WADE);
        }
        @Override public void tick() {
            if(walk!=null) {
                Spots.Claims.of(level()).refresh(cell,FlamingoRules.WADE_KIND,getUUID(),level().getGameTime());
                if(walk.tick()!=Spots.State.MOVING||--timeout<=0) {
                    walk=null;dwell=timeout<=0?0:60+random.nextInt(140);setWork(Work.STAND);
                }
            } else dwell--;
        }
        @Override public void stop() {
            if(cell!=null) Spots.Claims.of(level()).release(cell,FlamingoRules.WADE_KIND,getUUID());
            walk=null;cell=null;
            if(work()==Work.WADE) setWork(Work.STAND);
        }
    }

    /** Head down and inverted, the bill sweeping: at a swarm within reach (taking 2 to 4 shrimp, once per 200 ticks), else now and then for show. */
    public final class FeedGoal extends Goal {
        private BrineShrimpSwarm swarm;
        private BlockPos claimedPrey;
        private BlockPos cell;
        private Spots.Approach walk;
        private int sweepFor,timeout,look,boutLen;
        private boolean cosmetic;
        public FeedGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));look=random.nextInt(40);}
        @Override public boolean canUse() {
            if(isBaby()||wings.flying()||nestBusy()||--look>0) return false;
            look=30+random.nextInt(20);
            if(feedIn<=0) {
                var box=getBoundingBox().inflate(12,3,12);
                var claims=Spots.Claims.of(level());
                long now=level().getGameTime();
                var swarms=level().getEntitiesOfClass(BrineShrimpSwarm.class,box,s->s.isAlive()&&s.takeableBy(Flamingo.this)
                        &&claims.free(s.blockPosition(),org.realisticworldgen.fabric.mob.LooseSpots.PREY,getUUID(),org.realisticworldgen.fabric.mob.LooseSpots.PREY_CAPACITY,now));
                if(!swarms.isEmpty()) {
                    var cells=new ArrayList<BlockPos>();
                    for(var s:swarms) cells.add(s.blockPosition());
                    var picked=Spots.pick(random,cells,c->-Math.sqrt(c.distSqr(blockPosition())),2.5);
                    for(var s:swarms) if(s.blockPosition().equals(picked)) swarm=s;
                    if(swarm!=null) {
                        var env=new Spots.LevelEnv(level());
                        cell=FlamingoRules.feedCell(env,scanShore(level(),swarm.blockPosition()),swarm.blockPosition(),random);
                        if(cell!=null&&claims.claim(swarm.blockPosition(),org.realisticworldgen.fabric.mob.LooseSpots.PREY,getUUID(),
                                org.realisticworldgen.fabric.mob.LooseSpots.PREY_CAPACITY,now)) {
                            claimedPrey=swarm.blockPosition();
                            if(trips!=null) trips.yieldToFeed();
                            cosmetic=false;
                            return true;
                        }
                        swarm=null;cell=null;
                    }
                }
            }
            if((trips==null||!trips.active())&&--boutIn<=0&&inShallows()) {boutIn=FlamingoRules.boutWait(random);cosmetic=true;swarm=null;return true;}
            return false;
        }
        @Override public boolean canContinueToUse() {
            if(isBaby()||wings.flying()) return false;
            return cosmetic?sweepFor<boutLen&&timeout>0:swarm!=null&&swarm.isAlive()&&timeout>0;
        }
        @Override public void start() {
            timeout=400;sweepFor=0;
            if(cosmetic) {boutLen=FlamingoRules.boutTicks(random);timeout=FlamingoRules.BOUT_MOST+5;setWork(Work.FEED);getNavigation().stop();return;}
            walk=Spots.approach(Flamingo.this,Spots.jitter(new Spots.LevelEnv(level()),cell,random,.4),WADE_SPEED);
        }
        @Override public void tick() {
            timeout--;
            if(cosmetic) {
                getNavigation().stop();
                entityData.set(SWEEP,(byte)((sweepFor*100/FlamingoRules.SWEEP_TICKS)%100));
                sweepFor++;
                return;
            }
            getLookControl().setLookAt(swarm,30,30);
            if(sweepFor>0 || distanceTo(swarm)<=FlamingoRules.FEED_REACH) {
                if(sweepFor==0) {getNavigation().stop();walk=null;setWork(Work.FEED);}
                entityData.set(SWEEP,(byte)Math.min(100,sweepFor*100/FlamingoRules.SWEEP_TICKS));
                if(++sweepFor>=FlamingoRules.SWEEP_TICKS) {
                    if(swarm.takeableBy(Flamingo.this)) {
                        int before=swarm.count();
                        swarm.taken(Flamingo.this);
                        if(trips!=null&&swarm.count()<before)trips.fed();
                        playSound(SoundEvents.GENERIC_SPLASH,.2F,1.6F);
                    }
                    feedIn=FlamingoRules.FEED_EVERY;swarm=null;
                }
                return;
            }
            if(walk!=null) walk.tick();
        }
        @Override public void stop() {
            if(claimedPrey!=null) Spots.Claims.of(level()).release(claimedPrey,org.realisticworldgen.fabric.mob.LooseSpots.PREY,getUUID());
            claimedPrey=null;
            swarm=null;cell=null;walk=null;sweepFor=0;
            entityData.set(SWEEP,(byte)0);
            if(work()==Work.FEED) setWork(Work.STAND);
        }
    }

    /** On one leg with the head tucked: at night always, by day 400 to 1600 ticks now and then (looked at every 40 ticks). */
    public final class RestGoal extends Goal {
        private int look,left;
        private boolean night;
        public RestGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));look=random.nextInt(40);}
        @Override public boolean canUse() {
            if(isBaby()||wings.flying()||nestBusy()||--look>0) return false;
            look=40;
            boolean dark=FlamingoRules.night(level().getDefaultClockTime());
            var person=level().getNearestPlayer(Flamingo.this,FlamingoRules.FLUSH);
            if(!FlamingoRules.restNow(dark,random.nextInt(6),person!=null&&!person.isSpectator())) return false;
            if(!inShallows()) return false;
            night=dark;
            left=FlamingoRules.restTicks(random);
            return true;
        }
        @Override public boolean canContinueToUse() {
            if(isBaby()||wings.flying()) return false;
            if(night) return FlamingoRules.night(level().getDefaultClockTime());
            return --left>0;
        }
        @Override public void start() {getNavigation().stop();setWork(Work.REST);}
        @Override public void tick() {
            getNavigation().stop();
            setDeltaMovement(getDeltaMovement().multiply(.2,1,.2));
        }
        @Override public void stop() {if(work()==Work.REST) setWork(Work.STAND);}
    }

    /** The march (A5): six or more adults within 16 in the breeding season; the leader (the lowest id of those it sees) walks one way and the
     *  others hold tight slots about it, heads flagging, with a gabble now and then. Nobody decides alone: the epoch, the start, the length and
     *  the heading are {@link FlamingoRules#march} of the leader's id. */
    public final class MarchGoal extends Goal {
        private int look;
        private Spots.Approach walk;
        private UUID lead;
        private FlamingoRules.March march;
        public MarchGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));look=random.nextInt(40);}
        private boolean wanted() {
            if(isBaby()||wings.flying()||nestBusy()||FlamingoRules.night(level().getDefaultClockTime())) return false;
            var near=adultsNear(FlamingoRules.MARCH_REACH);
            if(!FlamingoRules.displays(near.size(),BirdSeason.breeding(level(),blockPosition()))) return false;
            var members=new ArrayList<LooseFlock.Member>();
            for(var f:near) members.add(new LooseFlock.Member(f.getUUID(),f.position()));
            lead=LooseFlock.leader(getUUID(),position(),members);
            march=FlamingoRules.march(lead,level().getGameTime());
            return march.on();
        }
        @Override public boolean canUse() {
            if(--look>0) return false;
            look=20;
            return wanted();
        }
        @Override public boolean canContinueToUse() {return march!=null&&march.on()&&!isBaby()&&!wings.flying();}
        @Override public void start() {walk=null;setWork(Work.MARCH);}
        @Override public void tick() {
            long now=level().getGameTime();
            if(now%10==0) {
                if(!wanted()) {march=null;return;}
            }
            if(now%20!=0&&walk!=null&&walk.tick()==Spots.State.MOVING) return;
            if(lead.equals(getUUID())) {
                // The leader steps on along the heading, onto a cell the shallows allow.
                var env=new Spots.LevelEnv(level());
                var ahead=blockPosition().offset((int)Math.round(Math.cos(march.heading())*3),0,(int)Math.round(Math.sin(march.heading())*3));
                var bank=scanShore(level(),ahead);
                var cells=Spots.scan(env,ahead,1,2,random,c->FlamingoRules.wadeCell(bank,c),3);
                var cell=Spots.pick(random,cells,c->0,1);
                if(cell==null) {march=null;return;}
                walk=Spots.approach(Flamingo.this,Spots.jitter(env,cell,random,.4),MARCH_SPEED);
                if(now%60==0) gabble();
            } else {
                var leader=level().getEntity(lead);
                if(leader==null) {march=null;return;}
                var kin=new ArrayList<LooseFlock.Member>();
                for(var f:adultsNear(FlamingoRules.MARCH_REACH)) if(!f.getUUID().equals(lead)&&!f.getUUID().equals(getUUID())) kin.add(new LooseFlock.Member(f.getUUID(),f.position()));
                var slot=FlamingoRules.marchSlot(getUUID(),leader.position(),kin,now);
                walk=Spots.approach(Flamingo.this,slot,MARCH_SPEED);
            }
        }
        @Override public void stop() {walk=null;getNavigation().stop();if(work()==Work.MARCH) setWork(Work.STAND);}
    }

    static Vec3 runTarget(LevelReader level,Vec3 feet,Vec3 point,RandomSource random) {
        var env=new Spots.LevelEnv(level);
        var aim=BlockPos.containing(point);
        var bank=scanShore(level,aim);
        var cell=Spots.pick(random,Spots.scan(env,aim,3,3,random,
                c->FlamingoRules.wadeCell(bank,c)||FlamingoRules.shoreCell(bank,c),4),c->0,1);
        // Jitter reads the surface. If even the bare flat is unloaded, arrive
        // here and let the usual takeoff choose a loaded landing.
        if(cell==null&&!env.loaded(aim)) return feet;
        return Spots.jitter(env,cell!=null?cell:aim,random,.4);
    }

    /** The flush: a run-up of 8 to 12 blocks across the water away from the fright, then a low flight of 30 to 60 blocks that lands back on
     *  water. */
    public final class RunUpGoal extends Goal {
        private Spots.Approach walk;
        private Vec3 from;
        private int ticks;
        public RunUpGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean canUse() {return runFrom!=null&&!wings.flying()&&!isBaby();}
        @Override public boolean canContinueToUse() {return walk!=null&&!wings.flying()&&ticks<FlamingoRules.RUN_TICKS;}
        @Override public boolean isInterruptable() {return false;}
        @Override public void start() {
            from=runFrom;runFrom=null;ticks=0;
            setWork(Work.RUN);
            cry("flamingo","honk",.8F,.95F+random.nextFloat()*.1F);
            var point=FlamingoRules.runPoint(position(),from,FlamingoRules.runLength(random.nextDouble()),(random.nextDouble()-.5)*.8);
            var to=runTarget(level(),position(),point,random);
            walk=Spots.approach(Flamingo.this,to,RUN_SPEED);
        }
        @Override public void tick() {
            ticks++;
            if(walk!=null&&(walk.tick()!=Spots.State.MOVING)) liftOff();
            else if(ticks>=FlamingoRules.RUN_TICKS) liftOff();
        }
        @Override public void stop() {walk=null;if(work()==Work.RUN) setWork(Work.STAND);}
        private void liftOff() {
            walk=null;
            var landing=landing(from,FlamingoRules.flightLength(random.nextDouble()));
            if(landing!=null) {
                // A fright during the run belongs to this takeoff. Reassess at the new shore.
                runFrom=null;
                wings.flyTo(landing.cell(),landing.point());
                setWork(Work.FLY);
            }
            ticks=FlamingoRules.RUN_TICKS;
        }
    }
    private record Landing(BlockPos cell,Vec3 point) {}
    private static final double LAND_JITTER=.4;
    private Player disturbance(Vec3 at,double margin) {
        double reach=FlamingoRules.FLUSH+margin;
        return level().getNearestPlayer(at.x,at.y,at.z,Math.nextUp(reach),
                e->e instanceof Player p&&p.isAlive()&&!p.isSpectator()
                        &&FlamingoRules.disturbed(p.distanceToSqr(at),p.isShiftKeyDown(),margin));
    }
    private boolean quiet(BlockPos cell) {
        // Allow for the jittered touchdown point, including a corner of the cell.
        return disturbance(Vec3.atBottomCenterOf(cell),LAND_JITTER*Math.sqrt(2))==null;
    }
    /** Where a flight of about {@code far} blocks away from {@code from} lands: shallows if there are any near the aim (a loaded chunk only;
     *  the flight is shortened by 8 blocks at a time until the aim is loaded), else the aim over open ground. */
    private Landing landing(Vec3 from,double far) {
        double dx=getX()-(from==null?getX()-1:from.x),dz=getZ()-(from==null?getZ():from.z);
        BlockPos aim=FlamingoRules.landingAim(position(),Math.atan2(dz,dx),(random.nextDouble()-.5)*1.1,far,
                p->level().hasChunkAt(p)?p.atY(Heights.free(level(),Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ())):null,
                this::quiet);
        if(aim==null) return null;
        var env=new Spots.LevelEnv(level());
        var bank=scanShore(level(),aim);
        var wet=Spots.pick(random,Spots.scan(env,aim,8,6,random,c->FlamingoRules.wadeCell(bank,c),4),c->0,1,this::quiet);
        var cell=wet!=null?wet:aim;
        return new Landing(cell,Spots.jitter(env,cell,random,LAND_JITTER));
    }
    private void gabble() {cry("flamingo","gabble",.6F,.95F+random.nextFloat()*.1F);}
    /** A mod sound of this animal ({@code mob.<animal>.<part>}, SF2-41b-ii), played at the bird on the server. */
    private void cry(String animal,String part,float volume,float pitch) {
        if(!level().isClientSide()) playSound(org.realisticworldgen.fabric.AtmosphereContent.voice(animal,part),volume,pitch);
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!isLocalInstanceAuthoritative()) return;
        life.tickWalk();
        wings.tick();
        BirdMotion.send(this,FLIGHT,wings);
        if(wings.flying()) {setWork(Work.FLY);return;}
        if(work()==Work.FLY) setWork(Work.STAND);
        if(trips!=null&&trips.active())setWork(trips.travelling()?Work.WADE:Work.STAND);
        if(feedIn>0) feedIn--;
        mind().tick(this);
        if(mind().drowning()) {runFrom=position().add(1,0,0);return;}
        if(++since>=4) {since=0;checkFlush();}
    }
    private void checkFlush() {
        if(isBaby()||nestBusy()||runFrom!=null||run()||wings.flying()) return;
        Player player=disturbance(position(),0);
        Vec3 from=null;
        if(player!=null) from=player.position();
        else if(BirdBehaviour.startled(this,mind())) from=mind().threatAt();
        if(from!=null) runFrom=from;
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()&&!isBaby()&&!wings.flying()&&source.getSourcePosition()!=null) runFrom=source.getSourcePosition();
        return hurt;
    }

    // ---------------------------------------------------------------- the nest and the pair

    @Override public BirdBehaviour.Kind kind() {return NESTING;}
    @Override public BlockPos nest() {return nestAt;}
    @Override public void setNest(BlockPos pos) {nestAt=pos;}
    @Override public void setSitting(boolean sitting) {entityData.set(SITTING,sitting);}
    @Override public boolean carryingFood() {return false;}
    @Override public void gaveFood() {}
    @Override public BirdFlight flight() {return wings;}
    @Override public AgeableMob chick() {return FaunaTwoContent.FLAMINGO.create(level(),EntitySpawnReason.BREEDING);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob partner) {return null;}
    /** A walk of a few blocks, a flight for anything farther or higher; the point is a jittered one near the nest, never its centre. */
    @Override public void goTo(BlockPos pos) {
        if(pos==null||wings.flying()) return;
        double flat=pos.distToCenterSqr(getX(),getY(),getZ());
        if(flat>400||pos.getY()-getY()>3) {wings.flyTo(pos);setWork(Work.FLY);return;}
        if(!life.walking()) life.goNear(this,pos,.8,.4);
    }
    @Override public boolean reached(BlockPos pos) {return pos!=null&&!wings.flying()&&pos.distToCenterSqr(getX(),getY(),getZ())<9;}
    public NestingGoal nestingPhase() {return nesting;}
    @Override public UUID mate() {return life.mate();}
    @Override public void setMate(UUID mate) {life.setMate(mate);}
    @Override public boolean male() {return life.male();}
    @Override public void setMale(boolean male) {life.setMale(male);}
    @Override public boolean needsMate() {return true;}
    @Override public byte act() {return life.act();}
    @Override public int actTicks() {return life.actTicks();}
    @Override public void setAct(byte act,int ticks) {life.setAct(act,ticks);}
    @Override public SoundEvent callSound() {return org.realisticworldgen.fabric.AtmosphereContent.voice("flamingo","gabble");}
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        var out=super.finalizeSpawn(level,difficulty,reason,group);
        life.spawned(this,level,reason);
        // By domain: James's on a salar, the lesser on a natron or soda lake (and anywhere else).
        boolean james=level.getBiome(blockPosition()).is(FaunaBiomes.SALAR);
        if(org.realisticworldgen.fabric.mob.MobSpawns.planet(level)==null)
            james=random.nextInt(4)==0;
        setVariant(james?Kind.JAMES:Kind.LESSER);
        return out;
    }

    // ---- Brood.Chick: precocial, so a chick is never pinned; it follows to the creche
    @Override public Vec3 pinPoint() {return pin==null?null:pin.point();}
    @Override public void setPin(Brood.Pin next) {pin=next;}
    @Override public void beg(boolean begging) {}
    @Override public int crouch() {return crouchTicks;}
    @Override public void setCrouch(int ticks) {crouchTicks=ticks;}
    @Override public boolean precocial() {return true;}

    // ---- SmallFauna: the stock's bookkeeping, as the ptarmigan's
    @Override public boolean stocked() {return stocked;}
    /** A stocked bird carries the stock tag too: NestingGoal then lays no nest (a stocked animal writes no block) and its young inherit it. */
    @Override public void setStocked(boolean stocked) {
        this.stocked=stocked;
        if(stocked) addTag(LandStock.TAG);
    }
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}
    @Override public void checkDespawn() {
        if(stocked&&!SmallFaunaStock.persistent(this)&&level() instanceof ServerLevel server&&server.getNearestPlayer(this,64)==null&&!nestBusy()) {
            discard();
            return;
        }
        super.checkDespawn();
    }
    @Override public boolean removeWhenFarAway(double distance) {return false;}

    // ---------------------------------------------------------------- physics

    private boolean aloft() {return BirdMotion.aloft(this,entityData,FLIGHT,wings);}
    @Override public void travel(Vec3 input) {
        if(aloft()) return;
        super.travel(input);
    }
    @Override protected double getDefaultGravity() {return aloft()?0:.08;}
    /** Never hurt by a fall: a chick least of all, and a flamingo is a flier. */
    @Override public boolean causeFallDamage(double distance,float multiplier,DamageSource source) {return false;}
    @Override public boolean isFlapping() {return aloft();}

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        life.save(output);
        output.putInt("Variant",variant().ordinal());
        if(nestAt!=null) {output.putInt("NestX",nestAt.getX());output.putInt("NestY",nestAt.getY());output.putInt("NestZ",nestAt.getZ());}
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        life.load(input);
        setVariant(Kind.values()[Math.clamp(input.getIntOr("Variant",0),0,Kind.values().length-1)]);
        int y=input.getIntOr("NestY",Integer.MIN_VALUE);
        nestAt=y==Integer.MIN_VALUE?null:new BlockPos(input.getIntOr("NestX",0),y,input.getIntOr("NestZ",0));
        wings.stop();
    }

    // ---------------------------------------------------------------- voices (honk and gabble are SF2-41b-ii's; hurt and death stay vanilla)

    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.FLAMINGO_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.FLAMINGO_DEATH;}
    @Override protected float getSoundVolume() {return .7F;}
    @Override public float getVoicePitch() {return isBaby()?1.4F:.55F+random.nextFloat()*.1F;}
}
