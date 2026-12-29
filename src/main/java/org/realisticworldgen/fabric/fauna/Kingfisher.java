package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.tags.FluidTags;
import org.realisticworldgen.fabric.AtmosphereContent;
import org.realisticworldgen.fabric.bird.BirdBehaviour;
import org.realisticworldgen.fabric.bird.BirdBurrowBlock;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdLife;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.BirdRoutine;
import org.realisticworldgen.fabric.bird.Brood;
import org.realisticworldgen.fabric.bird.Courtship;
import org.realisticworldgen.fabric.bird.NestSites;
import org.realisticworldgen.fabric.bird.NestingGoal;
import org.realisticworldgen.fabric.bird.Territory;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.UUID;

/** SMALL FAUNA 2.9 (SF2-15; BIRD NESTS A5). THE KINGFISHER: the common kingfisher of clear slow rivers and lakes. It perches 1 to 4
 *  blocks over water, bobs its head, watches the water below, and dives head first for a small fish that fits its mouth (.3: a
 *  minnow or a sculpin), one dive in three missing; it flies back to its perch, beats the fish on it three times and swallows it
 *  head first. With no perch in reach it HOVERS 2 to 4 blocks over the water before the plunge. It flies low and fast, whistling.
 *
 *  It is a {@link PerchBird}, so the perching, the hopping, the flying, the flush and the nest goals are the shared ones. What is
 *  its own is {@link #fishTick} (a state machine driven from {@link #aiStep}, because the nest goal holds the move flag for the
 *  whole breeding season and a parent still has to fish for its young), the burrow, and the chick:
 *  <ul>
 *  <li>BURROW (BIRD NESTS A5): it digs and uses a {@code bird_burrow} block in a vertical earth bank over water
 *      ({@link NestSites.Finder#BANK_BURROW}, under {@code mobGriefing}), lays 4 white eggs there, and sitting is being IN the
 *      burrow: invisible, no collision, a sound-only presence for 200 to 600 ticks, then out at the mouth for a while, then in
 *      again. {@link Territory} 24 along the water; {@link Courtship} FEED (the male offers a fish to the hen).</li>
 *  <li>CHICK: a baby kingfisher is pinned at its burrow mouth by its own nestling goal until it can fly,
 *      begs when a parent is within 8 and crouches when something comes near.</li>
 *  <li>A predator that gets full: {@link PlungeRules#fishes} (its belly, or young to feed). Every target goes through
 *      {@link Spots} (claimed and jittered): a fish cell is picked and claimed, the splash point is a jittered point of it.</li></ul>
 *
 *  Render contract (2.9): {@link #bob}, {@link #plunge} (0..1), {@link #beat} (0..1), {@link #carrying} (the fish prop on),
 *  {@link #hover} (from {@link PerchBird}), and from {@link PerchBird} {@link #flightPhase}, {@link #perchAct}, {@link #baby}. */
public final class Kingfisher extends PerchBird implements SmallFauna {
    /** The fishing machine's stage. */
    private enum Fish {IDLE,GO,HOVER,DIVE,RETURN,BEAT}

    private static final EntityDataAccessor<Byte> PLUNGE=SynchedEntityData.defineId(Kingfisher.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> BEAT=SynchedEntityData.defineId(Kingfisher.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> IN_BURROW=SynchedEntityData.defineId(Kingfisher.class,EntityDataSerializers.BOOLEAN);
    /** SF2-52: the sex, synced so the client draws the female's orange lower bill (the server keeps it in {@link BirdLife}). */
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(Kingfisher.class,EntityDataSerializers.BOOLEAN);

    /** A low, fast, straight flight along the water (2.9): height above the ground, speed, climb. */
    public static final double CRUISE_HEIGHT=1.6,CRUISE_SPEED=.15,CLIMB=.07;
    /** It is shy: a person this close flushes it (half when sneaking). */
    public static final double FLUSH=8;
    /** A stocked kingfisher that nobody is near goes at once, beyond this many blocks. */
    public static final double FAR=64;
    public static final float MAX_HEALTH=4F;

    /** BIRD NESTS A5 and 2.2: a BURROW dug in a vertical earth bank over water, alone, four white eggs, a territory of 24 along the
     *  water, the male's FEED display, altricial chicks pinned in the burrow. The routine weights are its idle day: it preens, looks
     *  and calls a good deal, sits in the sun, dozes at noon, swaps perches; it never hops about on the ground, dust-bathes or
     *  wades (it bathes by plunging). */
    public static final BirdBehaviour.Kind NESTING=new BirdBehaviour.Kind(
            BirdNestBlock.Kind.BURROW,BirdBehaviour.ALONE,4,4,280,4200,9000,4,6,BirdEggs.Species.KINGFISHER,false,false,
            NestSites.Finder.BANK_BURROW)
            .lived(new BirdRoutine.Routine(3,1.2,1,4,0,1.5,0,0,1.2,1.5,2),Courtship.Display.FEED,24,BirdBehaviour.Young.ALTRICIAL);

    private boolean stocked;
    private final BirdLife life=new BirdLife(getUUID());
    private Fish fish=Fish.IDLE;
    private float belly;
    private int fishTicks,dive,nextScan,nextHover,bobIn,stayLeft,outLeft,perchFailed;
    private LivingEntity quarry;
    private BlockPos quarryCell,hoverCell;
    private Vec3 splash,returnPoint;
    private BlockPos returnCell;
    private float lastWorth=.2F;
    private Brood.Pin pin;
    private BlockPos chickBank;
    private int crouchTicks,nestlingBeat;

    /** Client only, eased from the synced values. */
    public float plungeO,plunge,beatO,beat;

    public Kingfisher(EntityType<? extends Kingfisher> type,Level level) {
        super(type,level,CRUISE_HEIGHT,CRUISE_SPEED,CLIMB);
        belly=.35F+random.nextFloat()*.5F;
        nextScan=random.nextInt(PlungeRules.SCAN_EVERY);
        bobIn=PlungeRules.bobDelay(random);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PerchBird.createAttributes(MAX_HEALTH,.2);
    }
    public static boolean checkSpawnRules(EntityType<Kingfisher> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return true;
    }

    // ---------------------------------------------------------------- what the shared perch bird asks of a species

    @Override protected Mind.Profile profile() {return Minds.KINGFISHER;}
    @Override protected EnumSet<PerchFinder.Kind> perchKinds() {
        return EnumSet.of(PerchFinder.Kind.BRANCH,PerchFinder.Kind.LOG_TOP,PerchFinder.Kind.POST,PerchFinder.Kind.ROCK_TOP,PerchFinder.Kind.LEAF);
    }
    @Override protected double flushDistance() {return FLUSH;}
    /** It preens and stretches on a perch; it does not peck, sing, dust or drink there, and the bob is its own scheduled one. */
    @Override protected int actWeight(Act act) {
        return switch(act) {case PREEN->2;case STRETCH->1;default->0;};
    }
    /** A perch 1 to 4 over water (2 or 3 best); one with no water in reach is disliked. */
    @Override protected double perchWeight(PerchFinder.Perch perch) {
        return PlungeRules.perchScore(heightAboveWater(level(),perch.support()));
    }
    @Override protected int dwellTicks() {return 100+random.nextInt(260);}

    /** Blocks between the perch's standing place and the water in the best of the 3 x 3 columns about it (0 means water beside it
     *  at the same level), or -1 when there is no water within 5 below. */
    public static int heightAboveWater(Level level,BlockPos support) {
        int best=-1;
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
            for(int k=0;k<=PlungeRules.PERCH_MOST+1;k++) {
                var cell=support.offset(dx,-k,dz);
                if(level.getFluidState(cell).is(FluidTags.WATER)) {
                    if(best<0||PlungeRules.perchScore(k)>PlungeRules.perchScore(best)) best=k;
                    break;
                }
                if(!level.getBlockState(cell).isAir()&&k>0&&!level.getBlockState(cell).getCollisionShape(level,cell).isEmpty()&&(dx!=0||dz!=0)) break;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- data and the render contract

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(PLUNGE,(byte)0);
        data.define(BEAT,(byte)0);
        data.define(IN_BURROW,false);
        data.define(MALE,false);
    }
    /** 0..1: a head-bob on the perch (the perch bird's BOB act). */
    public float bob(float partial) {
        return perchAct()==Act.BOB?Math.clamp((actTicks()+partial)/Act.BOB.ticks,0F,1F):0F;
    }
    /** 0..1: how far into the dive (an ease-in; 0 when it is not diving). */
    public float plunge(float partial) {return Mth.lerp(partial,plungeO,plunge);}
    /** 0..1: the phase of one head swing while it beats the fish on the perch. */
    public float beat(float partial) {
        return Math.abs(beat-beatO)>.5F?beat:Mth.lerp(partial,beatO,beat);
    }
    /** The fish prop is on the bill. */
    public boolean carrying() {return carryingFood();}
    public boolean inBurrow() {return entityData.get(IN_BURROW);}

    // ---------------------------------------------------------------- goals

    @Override protected void registerBirdGoals() {
        goalSelector.addGoal(0,new NestlingGoal());
        goalSelector.addGoal(3,new Territory.ChaseGoal(this,this,v->flight().flyTo(BlockPos.containing(v))));
        goalSelector.addGoal(4,new Courtship.CourtshipGoal(this,this,v->Spots.approach(this,v,WALK)));
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        // Stop the old route before the shared bird tick can steer back to it after transport.
        // A reloaded catch enters RETURN with no route so it can be eaten where the bird is.
        if((fish==Fish.GO||fish==Fish.HOVER||fish==Fish.DIVE||fish==Fish.RETURN)
                &&returnPoint!=null&&level() instanceof ServerLevel server
                &&(isPassenger()||distanceToSqr(returnPoint)>24*24)) cancelDive(server);
        super.aiStep();
        if(level().isClientSide()) {
            plungeO=plunge;beatO=beat;
            plunge=entityData.get(PLUNGE)/100F;
            beat=entityData.get(BEAT)/100F;
            return;
        }
        if(!isLocalInstanceAuthoritative()||!isAlive()) return;
        if(isBaby()) {nestlingTick();return;}
        belly=PlungeRules.digest(belly);
        if(inBurrow()||outLeft>0) burrowTick();
        else fishTick();
        if(fish==Fish.IDLE&&!inBurrow()&&--bobIn<=0) {
            bobIn=PlungeRules.bobDelay(random);
            if(onGround()&&perchAct()==Act.NONE) setAct(Act.BOB);
        }
        if(flight().flying()&&tickCount%34==0&&random.nextInt(3)==0) whistle();
        // The male's FEED display (Courtship) is drawn through the perch bird's display value.
        setDisplay(life.displaying()?1F:0F);
    }

    /** While fishing the perch goal must not run (it would walk the bird to an old perch point), and neither may the flush check
     *  (the bird checks its own); in its burrow nothing else moves it. */
    @Override protected boolean nestBusy() {return super.nestBusy()||fish!=Fish.IDLE||inBurrow();}

    private boolean feedingYoung() {
        var goal=nestingPhase();
        return goal!=null&&nest()!=null&&goal.phase()==NestingGoal.Phase.BROOD&&!carryingFood();
    }
    private boolean brooding() {
        var goal=nestingPhase();
        return goal!=null&&nest()!=null&&goal.phase()==NestingGoal.Phase.BROOD;
    }

    // ---------------------------------------------------------------- fishing

    private void fishTick() {
        if(!(level() instanceof ServerLevel server)) return;
        switch(fish) {
            case IDLE->idle(server);
            case GO->go(server);
            case HOVER->hovering(server);
            case DIVE->diving(server);
            case RETURN->returning(server);
            case BEAT->beating(server);
        }
    }

    private static boolean day(Level level) {return Math.floorMod(level.getDefaultClockTime(),24000L)<12500L;}

    /** WATCH: once per scan, look in the box below for a fish that fits; or, with no perch in reach, go and hover over the water. */
    private void idle(ServerLevel server) {
        // The catch is saved but the flight and beating timers are transient.
        if(carryingFood()) {
            if(!super.nestBusy()) {fish=Fish.RETURN;fishTicks=0;}
            return;
        }
        if(tickCount<nextScan||flight().flying()||!onGround()||super.nestBusy()||isInWater()) return;
        nextScan=tickCount+PlungeRules.SCAN_EVERY;
        if(!day(server)||!PlungeRules.fishes(belly,feedingYoung())) return;
        var box=PlungeRules.scanBox(position());
        var cells=new ArrayList<BlockPos>();
        var byCell=new HashMap<BlockPos,LivingEntity>();
        int seen=0;
        for(var e:server.getEntitiesOfClass(LivingEntity.class,box,e->e!=this&&e.isAlive())) {
            if(++seen>8) break;
            if(!fishable(server,e)) continue;
            var cell=e.blockPosition();
            if(byCell.putIfAbsent(cell,e)==null) cells.add(cell);
        }
        if(!cells.isEmpty()) {
            var got=PlungeRules.pickFish(random,cells,Spots.Claims.of(server),getUUID(),server.getGameTime());
            if(got!=null) {startDive(server,got,byCell.get(got),false);return;}
        }
        if(tickCount>=nextHover&&!perchInReach(server)) {
            nextHover=tickCount+PlungeRules.HOVER_LOOK_EVERY;
            goHover(server);
        }
    }

    /** Whether the entity is a fish it may dive for: the food web lists it, it fits the mouth, edible for it, in the top two layers. */
    private boolean fishable(ServerLevel server,LivingEntity e) {
        if(!e.isAlive()||e.level()!=server||e.isPassenger()||!e.isInWater()) return false;
        String h=FoodWeb.id(this),p=FoodWeb.id(e);
        if(!PlungeRules.fishable(h,p,e.getScale(),FoodWeb.edible(e),true,plungeDepth(server,e.blockPosition()))) return false;
        if(FoodWeb.discards(h)&&FoodWeb.kept(e)) return false;
        return !(e instanceof MobBehaviour.Prey held)||held.takeableBy(this);
    }

    /** Depth accessible from above, checked both on selection and on contact. A wet
     *  root or a solid cap can separate a fish from a bird within striking distance. */
    static int plungeDepth(LevelReader level,BlockPos cell) {
        if(!level.hasChunkAt(cell)) return 0;
        for(int depth=0;depth<=PlungeRules.DEPTH_MOST;depth++) {
            var at=cell.above(depth);
            var state=level.getBlockState(at);
            if(state.isCollisionShapeFullBlock(level,at)) return 0;
            if(!state.getFluidState().is(FluidTags.WATER)) return depth;
        }
        return 0;
    }
    /** The y of the water's surface over a cell. */
    static double surfaceY(Level level,BlockPos cell) {
        var top=cell;
        while(level.getFluidState(top.above()).is(FluidTags.WATER)) top=top.above();
        return top.getY()+Math.max(.5F,level.getFluidState(top).getHeight(level,top));
    }

    private boolean perchInReach(ServerLevel server) {
        var site=new PerchFinder.LevelSite(server);
        var kinds=perchKinds();
        return !Spots.scan(site,blockPosition(),PerchFinder.BOX_R,PerchFinder.BOX_DY,random,c->{
            var k=site.kind(c);
            return k!=null&&kinds.contains(k)&&PlungeRules.perchHeightOk(heightAboveWater(server,c));
        },1).isEmpty();
    }

    private void startDive(ServerLevel server,BlockPos cell,LivingEntity target,boolean fromHover) {
        quarry=target;quarryCell=cell;
        splash=PlungeRules.splashPoint(cell,surfaceY(server,cell),random);
        if(!fromHover) {returnCell=blockPosition();returnPoint=position();}
        dive=PlungeRules.diveTicks(random);
        fishTicks=0;
        fish=Fish.DIVE;
        endHover();
        faceTo(splash);
    }

    private void faceTo(Vec3 point) {
        double dx=point.x-getX(),dz=point.z-getZ();
        if(dx*dx+dz*dz<1e-4) return;
        float yaw=(float)(Mth.atan2(dz,dx)*Mth.RAD_TO_DEG)-90F;
        setYRot(yaw);yBodyRot=yaw;setYHeadRot(yaw);
    }

    private void diving(ServerLevel server) {
        fishTicks++;
        var step=PlungeRules.diveStep(position(),splash,dive-fishTicks+1);
        // The scan is four blocks deep. Abort an unreachable dive before the splash or the catch, even on the final tick.
        if(distanceToSqr(splash)>6*6||step.lengthSqr()>1.5*1.5||quarryCell==null||!server.isLoaded(quarryCell)) {
            cancelDive(server);
            return;
        }
        setDeltaMovement(step);
        faceTo(splash);
        setSynced(PLUNGE,Math.max(1,Math.round(PlungeRules.plungeAt(fishTicks,dive)*100)));
        if(fishTicks<dive) return;
        // During the dive a fish can be named, picked up or left on dry ground.
        boolean reach=quarry!=null&&PlungeRules.inReach(quarry.position(),splash)&&fishable(server,quarry);
        boolean hit=PlungeRules.resolve(reach,PlungeRules.misses(random));
        server.sendParticles(ParticleTypes.SPLASH,splash.x,splash.y,splash.z,12,.18,.04,.18,.1);
        playSound(plungeSound(),.5F,1.3F+random.nextFloat()*.2F);
        if(hit) take(quarry);
        if(quarryCell!=null) Spots.Claims.of(server).release(quarryCell,PlungeRules.CLAIM,getUUID());
        quarry=null;quarryCell=null;
        setSynced(PLUNGE,0);
        setDeltaMovement(Vec3.ZERO);
        fish=Fish.RETURN;fishTicks=0;
        flight().flyTo(returnCell==null?blockPosition():returnCell,returnPoint);
    }

    /** The take: reported to the food web, then the prey takes itself (it decides) or is gone. The fish is held in the bill. */
    private void take(Entity prey) {
        lastWorth=FoodWeb.worth(this,prey);
        FoodWeb.ate(this,prey);
        if(prey instanceof MobBehaviour.Prey eaten) eaten.taken(this);
        else prey.discard();
        setCarrying(true);
    }

    private void returning(ServerLevel server) {
        fishTicks++;
        if(flight().flying()&&fishTicks<400) return;
        flight().stop();
        // A parent with young at the burrow takes the fish to them (the nest goal does that); it does not beat it.
        if(carryingFood()&&brooding()) {finishFishing(PlungeRules.SCAN_EVERY*2);return;}
        if(carryingFood()) {fish=Fish.BEAT;fishTicks=0;return;}
        finishFishing(PlungeRules.SCAN_EVERY*2+random.nextInt(60));
    }

    /** BEAT: three head swings on the perch, then the swallow, head first. */
    private void beating(ServerLevel server) {
        if(frightened(server)) {swallow();return;}
        int swing=fishTicks/PlungeRules.BEAT_SWING_TICKS;
        if(fishTicks%PlungeRules.BEAT_SWING_TICKS==0&&fishTicks>0) playSound(SoundEvents.BAMBOO.hitSound().orElseThrow().value(),.3F,1.6F);
        setSynced(BEAT,Math.round(PlungeRules.beatAt(fishTicks)*100));
        fishTicks++;
        if(!PlungeRules.beatOver(fishTicks)||swing<PlungeRules.BEAT_SWINGS-1) return;
        swallow();
    }
    private void swallow() {
        setSynced(BEAT,0);
        if(carryingFood()) {
            gaveFood();
            belly=PlungeRules.ate(belly,lastWorth);
            playSound(SoundEvents.GENERIC_EAT.value(),.3F,1.7F);
        }
        finishFishing(PlungeRules.SCAN_EVERY*3);
    }
    private void finishFishing(int wait) {
        fish=Fish.IDLE;fishTicks=0;nextScan=tickCount+wait;
        setSynced(PLUNGE,0);setSynced(BEAT,0);
        endHover();
    }

    private void setSynced(EntityDataAccessor<Byte> key,int value) {
        byte v=(byte)Math.clamp(value,0,100);
        if(entityData.get(key)!=v) entityData.set(key,v);
    }

    /** Fright while the bird holds still (not mid-dive): the flush it would have had from the perch goal. */
    private boolean frightened(ServerLevel server) {
        if(tickCount%4!=0) return false;
        Player player=server.getNearestPlayer(this,flushDistance());
        Vec3 from=null;
        if(player!=null&&!player.isSpectator()&&Flush.should(player.distanceTo(this),player.isShiftKeyDown(),flushDistance())) from=player.position();
        else if(BirdBehaviour.startled(this,mind())) from=mind().threatAt();
        if(from==null) return false;
        releaseQuarry(server);
        fish=Fish.IDLE;fishTicks=0;nextScan=tickCount+PlungeRules.SCAN_EVERY*5;
        setSynced(PLUNGE,0);setSynced(BEAT,0);
        flushFrom(from);
        return true;
    }
    private void cancelDive(ServerLevel server) {
        flight().stop();
        releaseQuarry(server);
        releaseHover(server,false);
        splash=returnPoint=null;
        returnCell=null;
        finishFishing(PlungeRules.SCAN_EVERY*3);
    }
    private void releaseQuarry(ServerLevel server) {
        if(quarryCell!=null) Spots.Claims.of(server).release(quarryCell,PlungeRules.CLAIM,getUUID());
        quarry=null;quarryCell=null;
    }

    // ---------------------------------------------------------------- hover: no perch in reach

    /** A water cell within 6, shallow, with air above, picked and claimed: fly to 2 to 4 above it. */
    private void goHover(ServerLevel server) {
        var env=new Spots.LevelEnv(server);
        var cells=Spots.scan(env,blockPosition(),6,3,random,
                c->server.getFluidState(c).is(FluidTags.WATER)&&server.getBlockState(c.above()).isAir(),4);
        var got=Spots.pick(random,cells,c->0,1.0,c->Spots.Claims.of(server).free(c,PlungeRules.CLAIM,getUUID(),1,server.getGameTime()));
        if(got==null) return;
        returnCell=blockPosition();returnPoint=position();
        hoverCell=got;
        Spots.Claims.of(server).claim(got,PlungeRules.CLAIM,getUUID(),1,server.getGameTime());
        flight().flyTo(got.above(PlungeRules.hoverUp(random)));
        fish=Fish.GO;fishTicks=0;
    }
    private void go(ServerLevel server) {
        fishTicks++;
        if(frightened(server)) {releaseHover(server);return;}
        if(flight().flying()&&fishTicks<300) return;
        if(hoverCell==null) {finishFishing(100);return;}
        flight().stop();
        double y=surfaceY(server,hoverCell)+PlungeRules.hoverUp(random);
        hoverAt(new Vec3(hoverCell.getX()+.5+(random.nextDouble()-.5)*.5,y,hoverCell.getZ()+.5+(random.nextDouble()-.5)*.5));
        fish=Fish.HOVER;fishTicks=0;dive=PlungeRules.hoverHold(random);
    }
    private void hovering(ServerLevel server) {
        fishTicks++;
        if(frightened(server)) {releaseHover(server);return;}
        if(fishTicks%5==0) {
            var cells=new ArrayList<BlockPos>();
            var byCell=new HashMap<BlockPos,LivingEntity>();
            for(var e:server.getEntitiesOfClass(LivingEntity.class,PlungeRules.scanBox(position()),e->e!=this&&e.isAlive())) {
                if(byCell.size()>=8) break;
                if(fishable(server,e)&&byCell.putIfAbsent(e.blockPosition(),e)==null) cells.add(e.blockPosition());
            }
            var got=cells.isEmpty()?null:PlungeRules.pickFish(random,cells,Spots.Claims.of(server),getUUID(),server.getGameTime());
            if(got!=null) {releaseHover(server,false);startDive(server,got,byCell.get(got),true);return;}
        }
        if(fishTicks>=dive) {
            releaseHover(server);
        }
    }
    /** Gives the hover up and flies back to where it started. */
    private void releaseHover(ServerLevel server) {releaseHover(server,true);}
    private void releaseHover(ServerLevel server,boolean home) {
        if(hoverCell!=null) Spots.Claims.of(server).release(hoverCell,PlungeRules.CLAIM,getUUID());
        hoverCell=null;
        endHover();
        if(home&&returnCell!=null&&fish!=Fish.IDLE) {
            fish=Fish.RETURN;fishTicks=0;
            flight().flyTo(returnCell,returnPoint);
        }
    }

    // ---------------------------------------------------------------- the burrow

    private Direction burrowFacing() {
        var facing=opening(nest());
        return facing!=null&&facing.getAxis().isHorizontal()?facing:null;
    }
    private Direction opening(BlockPos nest) {
        if(nest==null||!level().hasChunkAt(nest)) return null;
        var state=level().getBlockState(nest);
        if(!(state.getBlock() instanceof BirdBurrowBlock)
                ||state.getValue(BirdBurrowBlock.SPECIES)!=BirdEggs.Species.KINGFISHER) return null;
        return state.getValue(BirdBurrowBlock.FACING);
    }
    /** SITTING IS BEING IN THE BURROW: invisible, no collision, silent but for its calls; out at the mouth between stays. */
    @Override public void setSitting(boolean down) {
        super.setSitting(down);
        if(level().isClientSide()) return;
        if(down&&!inBurrow()&&outLeft<=0) enterBurrow();
        else if(!down&&inBurrow()) leaveBurrow(false);
    }
    private void enterBurrow() {
        var facing=burrowFacing();
        if(facing==null) return;
        var mouth=nest().relative(facing);
        flight().stop();
        endHover();
        entityData.set(IN_BURROW,true);
        setInvisible(true);
        noPhysics=true;
        setDeltaMovement(Vec3.ZERO);
        setPos(mouth.getX()+.5,mouth.getY(),mouth.getZ()+.5);
        stayLeft=PlungeRules.burrowStay(random);
    }
    /** @param stayOut whether it is the stay running out (it flies out for a while and goes back in), else it was sent out. */
    private void leaveBurrow(boolean stayOut) {
        entityData.set(IN_BURROW,false);
        setInvisible(false);
        noPhysics=false;
        // Out at the mouth between stays it hangs in the air there (the mouth is over a drop to the water); sent out for good it falls.
        outLeft=stayOut?PlungeRules.burrowOut(random):0;
    }
    private void burrowTick() {
        if(outLeft>0) {
            setDeltaMovement(Vec3.ZERO);
            outLeft--;
            return;
        }
        setDeltaMovement(Vec3.ZERO);
        if(!sitting()||burrowFacing()==null) {leaveBurrow(false);return;}
        if(--stayLeft<=0) leaveBurrow(true);
    }
    @Override public boolean isPickable() {return !inBurrow()&&super.isPickable();}
    @Override public boolean isPushable() {return !inBurrow()&&pin==null&&super.isPushable();}
    @Override public boolean isInWall() {return !inBurrow()&&pin==null&&super.isInWall();}

    // ---------------------------------------------------------------- the chick (pinned in the burrow, begs, crouches)

    /** The pinned point, or null when it is free. */
    public Vec3 pinPoint() {return pin==null?null:pin.point();}
    public int crouchTicks() {return crouchTicks;}

    private void nestlingTick() {
        if(pin==null) return;
        // The block or the bird can move between full goal-selector passes.
        if(!stillAtMouth()) {releaseChick();return;}
        setDeltaMovement(Vec3.ZERO);
        var at=Brood.hold(position(),pin.point());
        if(position().distanceTo(pin.point())>Brood.TOLERANCE) setPos(at.x,at.y,at.z);
        setYRot(pin.yaw());yBodyRot=pin.yaw();setYHeadRot(pin.yaw());
        if(tickCount%10==0) {
            var parents=level().getEntitiesOfClass(Kingfisher.class,getBoundingBox().inflate(Brood.BEG_RADIUS),m->m!=this&&m.isAlive()&&!m.isBaby());
            setBeg(!parents.isEmpty());
            var danger=level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(Brood.ALARM_RADIUS),
                    e->e!=this&&BirdBehaviour.intruder(this).test(e));
            if(!danger.isEmpty()) {crouchTicks=Brood.CROUCH_TICKS;setCrouch(true);}
        }
        if(crouchTicks>0&&--crouchTicks==0) setCrouch(false);
    }

    private boolean nestlingFree() {
        return isAlive()&&isBaby()&&Brood.pinned(getAge())&&!isPassenger()&&!mayBeLeashed();
    }
    private boolean openMouth(BlockPos mouth) {
        return level().hasChunkAt(mouth)&&level().getBlockState(mouth).isAir();
    }
    private boolean stillAtMouth() {
        if(pin==null||!nestlingFree()) return false;
        var mouth=BlockPos.containing(pin.point());
        if(!blockPosition().equals(mouth)&&!blockPosition().equals(chickBank)) return false;
        var face=opening(chickBank);
        return face!=null&&chickBank.relative(face).equals(mouth)&&openMouth(mouth);
    }
    private void releaseChick() {
        pin=null;chickBank=null;setBeg(false);setCrouch(false);crouchTicks=0;
    }

    /** BirdBurrowBlock.chickSpot puts the chick outside the bank, in the cell the opening faces. */
    private final class NestlingGoal extends Goal {
        private int beat;
        NestlingGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        private int rank() {return (int)Math.floorMod(getUUID().getLeastSignificantBits(),4L);}
        private boolean settle(BlockPos bank) {
            var face=opening(bank);
            if(face==null) return false;
            var mouth=bank.relative(face);
            // Also rescue a crowded hatch or old save inside this bank, never reach through its back.
            if((!blockPosition().equals(mouth)&&!blockPosition().equals(bank))||!openMouth(mouth)) return false;
            var seat=Brood.pin(BirdNestBlock.Kind.BURROW,bank,face,null,0,rank());
            // The bank is solid. Keep the rank offsets, with the centre .40 into the air cell.
            pin=face==Direction.UP?seat:new Brood.Pin(seat.point().relative(face,.60),seat.yaw());
            chickBank=bank;
            return true;
        }
        @Override public boolean canUse() {
            if(!nestlingFree()||--beat>0) return false;
            beat=10;
            var here=blockPosition();
            if(settle(here)||settle(here.below())) return true;
            for(var side:Direction.Plane.HORIZONTAL) if(settle(here.relative(side))) return true;
            return false;
        }
        @Override public boolean canContinueToUse() {return stillAtMouth();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {getNavigation().stop();}
        @Override public void tick() {getNavigation().stop();}
        @Override public void stop() {releaseChick();}
    }
    // Vanilla saves NoGravity, but the burrow stay and the pause at its mouth end on unload.
    @Override protected double getDefaultGravity() {return pin!=null||inBurrow()||outLeft>0?0:super.getDefaultGravity();}
    @Override public void travel(Vec3 input) {
        if(pin!=null||inBurrow()) return;
        super.travel(input);
    }

    // ---------------------------------------------------------------- sounds (hooks; the voices come with SF2-41a)

    /** The mod's {@code mob.kingfisher.<part>} sound, or {@code fallback} while SF2-41a has not registered it. */
    static SoundEvent voice(String part,SoundEvent fallback) {
        try {return AtmosphereContent.voice("kingfisher",part);}
        catch(IllegalArgumentException notYet) {return fallback;}
    }
    static SoundEvent whistleSound() {return AtmosphereContent.voice("kingfisher","whistle");}
    static SoundEvent plungeSound() {return AtmosphereContent.voice("kingfisher","plunge");}
    /** HOOK ({@code kingfisher.whistle}): the shrill "tee" of a fast, low flight. */
    private void whistle() {
        playSound(whistleSound(),.5F,.96F+random.nextFloat()*.08F);
    }
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.KINGFISHER_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.KINGFISHER_DEATH;}
    @Override public SoundEvent callSound() {return whistleSound();}

    // ---------------------------------------------------------------- the nest contract (BIRD NESTS)

    @Override public BirdBehaviour.Kind kind() {return NESTING;}
    @Override public AgeableMob chick() {return FaunaTwoContent.KINGFISHER.create(level(),EntitySpawnReason.BREEDING);}
    @Override public boolean reusesNests() {return true;}
    @Override public UUID mate() {return life.mate();}
    @Override public void setMate(UUID mate) {life.setMate(mate);}
    @Override public boolean male() {return level().isClientSide()?entityData.get(MALE):life.male();}
    @Override public void setMale(boolean male) {life.setMale(male);entityData.set(MALE,male);}
    /** It lays only with a mate alive within 64 (D3). */
    @Override public boolean needsMate() {return true;}
    @Override public byte act() {return life.act();}
    @Override public void setAct(byte act,int ticks) {life.setAct(act,ticks);}
    /** Its mate has taken over the sitting: it is out and hungry (it fishes for the sitter). */
    @Override public void relieved() {belly=Math.min(belly,.3F);}
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        var out=super.finalizeSpawn(level,difficulty,reason,group);
        life.spawned(this,level,reason);
        entityData.set(MALE,life.male());
        return out;
    }

    // ---------------------------------------------------------------- stocked, saved, despawned

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    /** A stocked kingfisher that nobody is near goes at once, beyond {@link #FAR} blocks. */
    public static boolean goesWhenFar(boolean stocked,boolean persistent,boolean playerWithin64) {return stocked&&!persistent&&!playerWithin64;}
    @Override public void checkDespawn() {
        if(level() instanceof ServerLevel server&&goesWhenFar(stocked,SmallFaunaStock.persistent(this),server.getNearestPlayer(this,FAR)!=null)) {
            discard();
            return;
        }
        super.checkDespawn();
    }

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        if(inBurrow()&&!source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        return super.hurtServer(level,source,damage);
    }

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if(carryingFood()) output.putFloat("CatchWorth",lastWorth);
        life.save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        lastWorth=input.getFloatOr("CatchWorth",.2F);
        life.load(input);
        entityData.set(MALE,life.male());
    }
}
