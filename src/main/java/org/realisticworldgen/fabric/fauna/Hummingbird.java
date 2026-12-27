package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;
import org.realisticworldgen.fabric.bird.BirdBehaviour;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.BirdRoutine;
import org.realisticworldgen.fabric.bird.Brood;
import org.realisticworldgen.fabric.bird.Courtship;
import org.realisticworldgen.fabric.bird.ForageTrips;
import org.realisticworldgen.fabric.bird.NestSites;
import org.realisticworldgen.fabric.bird.NestingGoal;
import org.realisticworldgen.fabric.bird.Territory;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.season.FaunaClimate;

import java.util.EnumSet;
import java.util.function.Predicate;

public final class Hummingbird extends PerchBird implements SmallFauna {
    /** 2.10: nests in a vacant tree hollow (the woven bed), alone, TWO eggs, a bed built over two beats, a short sitting and brood
     *  because the nest clock is the block's; the patch it chases a rival off is six; the young are altricial (they beg in the cavity). */
    public static final BirdBehaviour.Kind NESTING=new BirdBehaviour.Kind(
            BirdNestBlock.Kind.HOLLOW,BirdBehaviour.ALONE,2,2,240,3600,6000,2,3,BirdEggs.Species.HUMMINGBIRD,false,
            false,NestSites.Finder.VACANT_HOLLOW)
            .lived(BirdRoutine.Routine.GENERIC,Courtship.Display.FLIGHT,6,BirdBehaviour.Young.ALTRICIAL);

    /** The week temperature (C) under which it is dormant: no stock, and a stocked one goes. */
    public static final double ACTIVE_FROM=10;
    /** A player this close puts it up; a torpid one is let nearer. */
    public static final double FLUSH=5,FLUSH_TORPID=2.5;
    public static final double CRUISE_HEIGHT=3,CRUISE_SPEED=.2,CLIMB=.1;
    /** A stocked one that is cold goes only with nobody this close. */
    public static final double WATCH=24;

    private static final EntityDataAccessor<Byte> SIP=SynchedEntityData.defineId(Hummingbird.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> FLUFF=SynchedEntityData.defineId(Hummingbird.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(Hummingbird.class,EntityDataSerializers.BOOLEAN);

    private final FlowerVisit.Memory memory=new FlowerVisit.Memory();
    private boolean stocked,cold;
    private byte courtAct;
    private int courtTicks,chaseUntil;
    private long restUntil;
    private VisitGoal visit;
    /** Client only, eased. */
    public float sipO,sip;

    public Hummingbird(EntityType<? extends Hummingbird> type,Level level) {
        super(type,level,CRUISE_HEIGHT,CRUISE_SPEED,CLIMB);
        entityData.set(MALE,(getUUID().getLeastSignificantBits()&1L)==0);
    }

    public static AttributeSupplier.Builder createAttributes() {return PerchBird.createAttributes(3.0,.2);}

    /** The stock puts it down by flowers; an egg or a command may put it anywhere. */
    public static boolean checkSpawnRules(EntityType<Hummingbird> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          net.minecraft.util.RandomSource random) {
        return true;
    }

    // ---------------------------------------------------------------- what the perching bird asks of a species

    @Override protected Mind.Profile profile() {return Minds.HUMMINGBIRD;}
    @Override protected EnumSet<PerchFinder.Kind> perchKinds() {return EnumSet.of(PerchFinder.Kind.LEAF,PerchFinder.Kind.BRANCH,PerchFinder.Kind.POST);}
    @Override protected double flushDistance() {return fluff()?FLUSH_TORPID:FLUSH;}
    /** The acts it does and does not do: it preens and stretches and bobs; it never dust-bathes, pecks the ground or sings; and a
     *  torpid bird does nothing. */
    @Override protected int actWeight(Act act) {
        if(fluff()) return 0;
        return switch(act) {case PREEN->3;case STRETCH->1;case BOB->1;default->0;};
    }
    /** On a perch for a short while by day, and at night until dawn: torpor. */
    @Override protected int dwellTicks() {
        long clock=level().getDefaultClockTime();
        if(FlowerVisit.night(clock)) return FlowerVisit.untilDawn(clock)+random.nextInt(400);
        return 40+random.nextInt(120);
    }
    @Override public BirdBehaviour.Kind kind() {return NESTING;}

    // ---------------------------------------------------------------- goals

    @Override protected void registerBirdGoals() {
        visit=new VisitGoal();
        // A chick hatched in its hollow is pinned there, begs and crouches until it can fly (BN-12).
        goalSelector.addGoal(0,new Brood.NestlingGoal(this));
        // The flower round outranks the perch (3) and the nest while the nest has no hold of the bird (its own gate).
        goalSelector.addGoal(1,visit);
        goalSelector.addGoal(3,new Territory.ChaseGoal(this,this,v->{chaseUntil=tickCount+12;hoverAt(v,.28);},Hummingbird::chipSound));
        goalSelector.addGoal(2,new Courtship.CourtshipGoal(this,this,this::flyBeside));
    }

    /** How it gets beside its partner: flown or walked by {@link #goTo}, then the last of it steered. */
    private Spots.Approach flyBeside(Vec3 point) {
        return Spots.approach(new Spots.Mover() {
            @Override public Vec3 position() {return Hummingbird.this.position();}
            @Override public boolean navigationDone() {return !flying();}
            @Override public void pathTo(BlockPos block,double speed) {goTo(block);}
            @Override public void stopPath() {}
            @Override public void steerTo(Vec3 p,double speed) {getMoveControl().setWantedPosition(p.x,p.y,p.z,speed);}
        },point,1.0);
    }

    private boolean chasing() {return tickCount<chaseUntil;}

    // ---------------------------------------------------------------- the voices (2.0.6, SF2-41a)

    /** HOOK ({@code hummingbird.hum}): the wings, on arrival at a flower. */
    static net.minecraft.sounds.SoundEvent humSound() {return org.realisticworldgen.fabric.AtmosphereContent.voice("hummingbird","hum");}
    /** HOOK ({@code hummingbird.chip}): the ticks of a chase off its patch. */
    static net.minecraft.sounds.SoundEvent chipSound() {return org.realisticworldgen.fabric.AtmosphereContent.voice("hummingbird","chip");}

    /** Mob's constructor builds goals only on a ServerLevel; the tests' plain level is not one, so they ask for the goals here. */
    void buildGoalsForTest() {registerGoals();}
    boolean visitsAt(int priority) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(wrapped.getGoal()==visit&&wrapped.getPriority()==priority) return true;
        return false;
    }
    boolean hasGoal(Class<?> type,int priority) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())&&wrapped.getPriority()==priority) return true;
        return false;
    }

    /** The nest has hold of it: building, laying, sitting, bringing food, or searching with a site already chosen. */
    private boolean nestHolds() {
        if(nestBusy()) return true;
        var ng=nestingPhase();
        return ng!=null&&nest()!=null&&ng.phase()==NestingGoal.Phase.SITE;
    }

    @Override protected void routineTick() {
        long clock=level().getDefaultClockTime();
        boolean torpid=FlowerVisit.torpid(clock,perched(),hovering());
        if(torpid!=fluff()) entityData.set(FLUFF,torpid);
        if(hoverPoint()!=null&&!chasing()&&(visit==null||!visit.running)) {endHover();perchSoon();}
        setDisplay(courtAct>BirdRoutine.Act.values().length?1F:0F);
        if(courtTicks>0&&--courtTicks==0) courtAct=0;
        if(stocked&&(tickCount+getId())%200==0&&level() instanceof ServerLevel server) {
            cold=Dormancy.goHome(FaunaClimate.at(server,blockPosition()).tWeek(),ACTIVE_FROM);
        }
    }

    // Player gardens join an existing bird's round without changing the wild stock or nest rules.
    static Block gardenFlower(FlowerPotBlock pot) {
        var plant=pot.getPotted();
        return plant==Blocks.DANDELION||plant==Blocks.POPPY||plant==Blocks.BLUE_ORCHID||plant==Blocks.ALLIUM
                ||plant==Blocks.AZURE_BLUET||plant==Blocks.RED_TULIP||plant==Blocks.ORANGE_TULIP
                ||plant==Blocks.WHITE_TULIP||plant==Blocks.PINK_TULIP||plant==Blocks.OXEYE_DAISY
                ||plant==Blocks.CORNFLOWER?plant:null;
    }
    private boolean openPot(ServerLevel level,BlockPos pos) {
        // A window box behind glass must not draw a bird into the wall.
        var head=Vec3.atBottomCenterOf(pos).add(0,.7,0);
        return distanceToSqr(head)<=144&&level.getBlockState(pos.above()).isAir()
                &&level.hasChunksAt(Mth.floor(Math.min(getX(),head.x)-1e-5),Mth.floor(Math.min(getZ(),head.z)-1e-5),
                        Mth.floor(Math.max(getX(),head.x)+1e-5),Mth.floor(Math.max(getZ(),head.z)+1e-5))
                &&level.clip(new ClipContext(getEyePosition(),head,
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS;
    }

    /** One bout of flower visits: dart to a bloom flower, hover and sip, dart to the next, then a rest. */
    private final class VisitGoal extends Goal {
        private enum Phase {DART,HOVER}
        private int think=random.nextInt(FlowerVisit.SCAN_EVERY),ticks,hoverFor,bout,done,look;
        private Phase phase=Phase.DART;
        // A good patch can draw the bird back after a rest, even while its last six flowers are off limits.
        private final ForageTrips patches=new ForageTrips();
        private BlockPos flower;
        private FlowerPotBlock pot;
        private Vec3 point;
        private boolean over;
        boolean running;

        VisitGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}

        @Override public boolean canUse() {
            if(level().isClientSide()||!(level() instanceof ServerLevel server)||!isAlive()||isBaby()||isPassenger()) return false;
            if(tickCount<restUntil||--think>0) return false;
            think=FlowerVisit.SCAN_EVERY;
            if(night()||flying()||nestHolds()||chasing()||cold||mind().fear()>.3F) return false;
            return choose(server,blockPosition(),FlowerVisit.SCAN_R,patches.choose(random));
        }
        private boolean night() {return FlowerVisit.night(level().getDefaultClockTime());}
        private boolean choose(ServerLevel server,BlockPos from,int r,Spots.Area patch) {
            var source=FlowerVisit.source(server,from);
            Predicate<BlockPos> bloom=cell->{
                var state=server.getBlockState(cell);
                if(!(state.getBlock() instanceof FlowerPotBlock container))return source.bloom(state,cell);
                var plant=gardenFlower(container);
                return plant!=null&&source.bloom(plant.defaultBlockState(),cell)&&openPot(server,cell);
            };
            var env=new Spots.LevelEnv(server);
            var claims=Spots.Claims.of(server);
            long now=server.getGameTime();
            // Only the first dart after rest gets a preference. Keep FlowerVisit's single loaded scan,
            // distance cost and claims. A familiar patch offsets up to one search radius of travel.
            var found=patch==null
                    ?FlowerVisit.choose(env,claims,getUUID(),from,r,FlowerVisit.SCAN_DY,random,bloom,memory,now)
                    :Spots.choose(env,claims,FlowerVisit.CLAIM,1,getUUID(),from,r,FlowerVisit.SCAN_DY,random,
                            cell->!memory.seen(cell,now)&&bloom.test(cell),
                            cell->((patch.contains(Vec3.atCenterOf(cell))?r:0)
                                    -Math.hypot(from.getX()-cell.getX(),from.getZ()-cell.getZ()))/4.0,1.0,now);
            if(found==null) return false;
            flower=found;
            pot=server.getBlockState(found).getBlock() instanceof FlowerPotBlock container?container:null;
            point=FlowerVisit.hoverPoint(found,random);
            if(pot!=null)point=point.add(0,.25,0);
            return true;
        }
        private boolean available(ServerLevel server) {
            if(!server.hasChunkAt(flower))return false;
            var state=server.getBlockState(flower);
            if(pot==null)return FlowerVisit.isFlower(state);
            if(!state.is(pot))return false;
            boolean arriving=phase==Phase.DART&&position().distanceToSqr(point)<.2;
            boolean finishing=phase==Phase.HOVER&&ticks+1>=hoverFor;
            if((phase==Phase.DART||ticks%5==0||finishing)&&!openPot(server,flower))return false;
            return !arriving&&!finishing||FlowerVisit.source(server,flower).bloom(pot.getPotted().defaultBlockState(),flower);
        }
        @Override public boolean canContinueToUse() {
            return running&&!over&&flower!=null&&isAlive()&&!isBaby()&&!isPassenger()&&!flying()
                    &&!night()&&!nestHolds()&&!cold&&mind().fear()<=.6F;
        }
        @Override public void start() {
            running=true;over=false;done=0;bout=FlowerVisit.BOUT_LEAST+random.nextInt(FlowerVisit.BOUT_MOST-FlowerVisit.BOUT_LEAST+1);
            go();
        }
        private void go() {phase=Phase.DART;ticks=0;hoverAt(point,FlowerVisit.DART);}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void tick() {
            // An every-tick goal is ticked on odd ticks without canContinueToUse (Mob.serverAiStep), so the tick after
            // next() ends the bout (flower null, over set) still lands here before stop(): it crashed the game on 2026-10-27.
            if(!running||over||flower==null) return;
            var server=(ServerLevel)level();
            if(!canContinueToUse()||!available(server)
                    ||phase==Phase.HOVER&&position().distanceToSqr(point)>1) {stop();return;}
            ticks++;
            // The final sip can feed the brood. Check ownership again before taking it.
            if((ticks%20==0||phase==Phase.HOVER&&ticks>=hoverFor)
                    &&!Spots.Claims.of(server).refresh(flower,FlowerVisit.CLAIM,getUUID(),server.getGameTime())) {
                stop();return;
            }
            getLookControl().setLookAt(flower.getX()+.5,flower.getY()+(pot==null?.3:.55),flower.getZ()+.5);
            if(++look>=4) {
                look=0;
                var player=server.getNearestPlayer(Hummingbird.this,flushDistance());
                if(player!=null&&!player.isSpectator()&&Flush.should(player.distanceTo(Hummingbird.this),player.isShiftKeyDown(),flushDistance())) {
                    flushFrom(player.position());
                    over=true;
                    return;
                }
            }
            if(phase==Phase.DART) {
                if(position().distanceToSqr(point)<.2) {
                    phase=Phase.HOVER;ticks=0;
                    hoverFor=FlowerVisit.HOVER_LEAST+random.nextInt(FlowerVisit.HOVER_MOST-FlowerVisit.HOVER_LEAST+1);
                    hoverAt(point);
                    // hummingbird.hum: the wings, one second, on arrival at the flower (server side only)
                    if(!level().isClientSide()) playSound(humSound(),pot==null?.25F:.12F,1.0F+random.nextFloat()*.1F);
                } else if(ticks>FlowerVisit.GIVE_UP) next(server);
            } else {
                entityData.set(SIP,(byte)Math.round((.5F+.5F*Mth.sin(ticks*.6F))*100));
                if(ticks>=hoverFor) next(server);
            }
        }
        /** The flower is done with: remembered, let go, and the next within four, or the bout is over. */
        private void next(ServerLevel server) {
            long now=server.getGameTime();
            patches.visited(random,Vec3.atCenterOf(flower),phase==Phase.HOVER);
            memory.add(flower,now);
            Spots.Claims.of(server).release(flower,FlowerVisit.CLAIM,getUUID());
            if(phase==Phase.HOVER&&nestingPhase()!=null&&nestingPhase().phase()==NestingGoal.Phase.BROOD&&nest()!=null) setCarrying(true);
            entityData.set(SIP,(byte)0);
            var from=flower;
            flower=null;
            if(++done>=bout||!choose(server,from,FlowerVisit.NEXT_R,null)) {over=true;return;}
            go();
        }
        @Override public void stop() {
            if(!running&&flower==null) return;
            running=false;over=true;
            if(flower!=null&&level() instanceof ServerLevel server) {
                Spots.Claims.of(server).release(flower,FlowerVisit.CLAIM,getUUID());
                memory.add(flower,server.getGameTime());
            }
            flower=null;point=null;pot=null;
            entityData.set(SIP,(byte)0);
            if(!chasing()) endHover();
            restUntil=tickCount+FlowerVisit.REST_LEAST+random.nextInt(FlowerVisit.REST_MOST-FlowerVisit.REST_LEAST+1);
            perchSoon();
        }
    }

    // Chunk unload calls setRemoved directly, without a final goal-selector tick.
    @Override public void onRemoval(RemovalReason reason) {
        if(visit!=null)visit.stop();
        super.onRemoval(reason);
    }

    // ---------------------------------------------------------------- the render contract

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(SIP,(byte)0);
        data.define(FLUFF,false);
        data.define(MALE,true);
    }
    /** 0..1: how far into a sip (the bill and head dip at the flower). */
    public float sip(float partial) {return Mth.lerp(partial,sipO,sip);}
    /** Torpid: fluffed and still on its perch. */
    public boolean fluff() {return entityData.get(FLUFF);}
    /** The male's throat flashes when he faces the viewer: a skin row swap. */
    public boolean gorget() {return entityData.get(MALE);}

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {sipO=sip;sip=entityData.get(SIP)/100F;return;}
        // The entrance can be several blocks off the ground. Hold it with the same flight
        // controls as a flower visit. routineTick releases the hover when the nest lets go.
        if(nestBusy()&&!flying()&&nest()!=null&&level().hasChunkAt(nest())
                &&level().getBlockState(nest()).getBlock() instanceof TreeHollowBlock) {
            var at=homePoint(nest());
            if(at!=null&&position().distanceToSqr(at)<.70) hoverAt(at);
            else endHover();
        }
    }

    // ---------------------------------------------------------------- the nest and the pair

    @Override public AgeableMob chick() {return FaunaTwoContent.HUMMINGBIRD.create(level(),EntitySpawnReason.BREEDING);}
    @Override public boolean male() {return entityData.get(MALE);}
    @Override public void setMale(boolean male) {entityData.set(MALE,male);}
    /** It lays only with a mate alive within 64 (D3). */
    @Override public boolean needsMate() {return true;}
    @Override public byte act() {return courtAct;}
    @Override public void setAct(byte act,int ticks) {courtAct=act;courtTicks=Math.max(0,ticks);}
    /** Visiting a player home must not promote temporary stock to permanent residents. */
    @Override public void setNest(BlockPos pos) {
        super.setNest(pos);
        if(pos!=null&&!stocked) setPersistenceRequired();
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        var out=super.finalizeSpawn(level,difficulty,reason,group);
        if(!isBaby()) entityData.set(MALE,Courtship.sexAtSpawn(level,this,reason));
        return out;
    }

    // ---------------------------------------------------------------- stocked, saved, gone

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}
    /** A stocked one nobody asked to stay despawns behind a player; a cold week sends it off with nobody within {@link #WATCH}. */
    @Override public boolean removeWhenFarAway(double distance) {
        return stocked?!SmallFaunaStock.persistent(this):super.removeWhenFarAway(distance);
    }
    @Override public void checkDespawn() {
        if(cold&&stocked&&!SmallFaunaStock.persistent(this)&&level() instanceof ServerLevel server&&server.getNearestPlayer(this,WATCH)==null) {
            discard();
            return;
        }
        super.checkDespawn();
    }

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Male",male());
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        entityData.set(MALE,input.getBooleanOr("Male",male()));
    }
}
