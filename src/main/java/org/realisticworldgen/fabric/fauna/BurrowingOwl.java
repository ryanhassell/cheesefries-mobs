package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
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
import org.realisticworldgen.fabric.bird.Nests;
import org.realisticworldgen.fabric.bird.Territory;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.UUID;

/** SMALL FAUNA 2.11 (SF2-18; BIRD NESTS A5, A7). THE BURROWING OWL: a small long-legged owl of open grassland and desert that lives in
 *  burrows in loose colonies. It stands guard on the spoil lip of its burrow by day, bobs its head at an intruder and chatters, ducks
 *  into the burrow when a person comes within 5, flies low, HOVERS 3 to 4 blocks over a lizard or an earthworm and DROPS on it.
 *
 *  It is a {@link PerchBird}, so the perching, the hopping, the flying, the flush and the nest goals are the shared ones. What is its
 *  own is {@link #taskTick} (a state machine driven from {@link #aiStep}, because the nest goal holds the move flag for the whole
 *  breeding season and a parent still has to hunt for its young), the guard on the mound and the burrow:
 *  <ul>
 *  <li>BURROW (A5): a {@code bird_burrow} block facing UP, found with {@link NestSites.Finder#GROUND_BURROW} (open dirt or sand on
 *      solid ground, never against water), 2 to 4 to a colony, 6 to 12 apart and claimed, with the spoil lip, dug under the same
 *      {@code mobGriefing} rule as the kingfisher's bank burrow ({@code Nests.fresh}); an abandoned burrow is reused; 4 white eggs.
 *      Sitting is being IN the burrow: invisible, no collision, a sound-only presence.</li>
 *  <li>CHICK: a baby owl is pinned just inside the mouth by the shared {@link Brood.NestlingGoal}, bobs while it begs and crouches when
 *      something comes near.</li>
 *  <li>HOVER-DROP ({@link HoverDropRules}): a scan every 20 ticks in a 12 x 6 x 12 box for a lizard or an earthworm the food web lists
 *      and that fits the mouth (.35); the prey cell is picked and CLAIMED ({@link Spots}), the hold point is a jittered point over it.
 *      A lizard with its tail whole sheds it at the first strike: the owl takes the tail sprite and the lizard runs
 *      ({@link HoverDropRules#strike}).</li>
 *  <li>GUARD: with a burrow near, it goes back to a jittered standing point on its mound (at most two owls to a mound), bobs and chatters
 *      when a person is within 12, and ducks in at 5.</li></ul>
 *  Day and dusk active. Eats: lizard, lizard tail, earthworm (the food web row). Eaten by: nothing. Drops: none.
 *
 *  Render contract (2.11): {@link #bob} (0..1, a deep head-bob), {@link #hover} (from {@link PerchBird}), {@link #drop} (0..1) and
 *  {@link #inBurrow()}, and from {@link PerchBird} {@link #flightPhase}, {@link #perchAct}, {@link #baby}, {@link #crouching}. */
public final class BurrowingOwl extends PerchBird implements SmallFauna, ShinyCharm.FreshFieldHost {
    /** The hunt and guard machine's stage. */
    private enum Task {IDLE,GO,HOVER,DROP,RETURN,HOME,GUARD}

    private static final EntityDataAccessor<Byte> DROP=SynchedEntityData.defineId(BurrowingOwl.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> IN_BURROW=SynchedEntityData.defineId(BurrowingOwl.class,EntityDataSerializers.BOOLEAN);

    /** Low flight over open ground (height above the ground, speed, climb). */
    public static final double CRUISE_HEIGHT=1.2,CRUISE_SPEED=.13,CLIMB=.06;
    /** A person this close puts a loose owl up (half when sneaking); on its mound it ducks into the burrow at 5 instead. */
    public static final double FLUSH=6;
    /** A stocked owl that nobody is near goes at once, beyond this many blocks. */
    public static final double FAR=64;
    public static final float MAX_HEALTH=6F;
    /** The most entities one scan looks at. */
    public static final int MOST_SEEN=12;

    /** BIRD NESTS A5 and 2.11: a BURROW in level ground facing UP, found with GROUND_BURROW; a colony of 2 to 4 burrows 6 to 12 apart
     *  (joining a grove up to {@link NestSites#COLONY_FAR} minus a block of rounding from the first burrow); four white eggs; the bow
     *  display; a territory of 8 round the burrow; altricial chicks pinned in the mouth. The routine weights are its idle day: it looks
     *  about a great deal, preens, sits in the sun and dozes; it never bathes in water. */
    public static final BirdBehaviour.Kind NESTING=new BirdBehaviour.Kind(
            BirdNestBlock.Kind.BURROW,new BirdBehaviour.Colony(true,NestSites.COLONY_NEAR,NestSites.COLONY_MOST,NestSites.COLONY_FAR-1),
            4,4,280,4200,9000,4,6,BirdEggs.Species.BURROWING_OWL,false,false,NestSites.Finder.GROUND_BURROW)
            .lived(new BirdRoutine.Routine(2,1,1,4,1.5,2,0,1,1.5,1.5,1),Courtship.Display.BOW,8,BirdBehaviour.Young.ALTRICIAL);

    private boolean freshCoat=true;
    private boolean stocked;
    private final BirdLife life=new BirdLife(getUUID());
    private Task task=Task.IDLE;
    private float belly;
    private int taskTicks,nextThink,holdFor,dropFor,guardFor,bobIn,stayLeft,outLeft,homeLook,guardAfter,babyBob;
    private boolean ducking,walkingHome;
    private Entity prey;
    private BlockPos preyCell,returnCell,homeCache,standAt;
    /** The exact hole used for this stay, retained briefly for the lookout on emergence. */
    private BlockPos entrance;
    private BlockPos dustAt;
    private int dustAfter;
    private Vec3 holdOffset=Vec3.ZERO,landing,returnPoint,homePoint;
    private Spots.Approach homeApproach;
    private float lastWorth=.1F;

    /** Client only, eased from the synced value. */
    public float dropO,drop;

    public BurrowingOwl(EntityType<? extends BurrowingOwl> type,Level level) {
        super(type,level,CRUISE_HEIGHT,CRUISE_SPEED,CLIMB);
        belly=.3F+random.nextFloat()*.5F;
        nextThink=random.nextInt(HoverDropRules.SCAN_EVERY);
        bobIn=HoverDropRules.bobDelay(random);
    }

    public static AttributeSupplier.Builder createAttributes() {return PerchBird.createAttributes(MAX_HEALTH,.2);}
    /** The stock puts it down on open ground; an egg, a command or a hatch may put it anywhere. */
    public static boolean checkSpawnRules(EntityType<BurrowingOwl> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return true;
    }

    // ---------------------------------------------------------------- what the shared perch bird asks of a species

    @Override protected Mind.Profile profile() {return Minds.BURROWING_OWL;}
    /** A fence post, a rock top, a log: what an owl stands on besides its mound. */
    @Override protected EnumSet<PerchFinder.Kind> perchKinds() {
        return EnumSet.of(PerchFinder.Kind.POST,PerchFinder.Kind.ROCK_TOP,PerchFinder.Kind.LOG_TOP);
    }
    @Override protected double flushDistance() {return FLUSH;}
    /** It preens, stretches, scratches the ground, dust-bathes and bobs; it never sings from a perch or drinks from one. */
    @Override protected int actWeight(Act act) {
        return switch(act) {
            case PREEN->2;
            case STRETCH,PECK,BOB->1;
            case DUST->tickCount>=dustAfter&&canDust()&&dryPatch(blockPosition())?1:0;
            default->0;
        };
    }
    @Override protected int dwellTicks() {return 200+random.nextInt(400);}

    /** BN-11 / SF2-18. A bird already standing on dry, loose soil can bathe there.
     * A post, the nest block and a grassy mound are still good lookouts. */
    private boolean dryPatch(BlockPos at) {
        return looseSoil(level(),at)&&!level().isRainingAt(at);
    }
    static boolean looseSoil(LevelReader level,BlockPos at) {
        if(!level.hasChunkAt(at)||!level.getBlockState(at).isAir()) return false;
        var soil=level.getBlockState(at.below());
        return soil.is(Blocks.SAND)||soil.is(Blocks.RED_SAND)||soil.is(Blocks.DIRT)||soil.is(Blocks.COARSE_DIRT);
    }
    private boolean canDust() {
        return task==Task.IDLE&&outLeft==0&&!nestBusy()&&!brooding()&&!life.displaying()
                &&freeToPose()&&onGround()&&hoverPoint()==null&&getTarget()==null&&mind().fear()<.25F
                &&getNavigation().isDone()&&getDeltaMovement().horizontalDistanceSqr()<.0004
                &&HoverDropRules.active(level().getDefaultClockTime());
    }
    @Override protected void setAct(Act act) {
        super.setAct(act);
        dustAt=act==Act.DUST?blockPosition():null;
        if(dustAt!=null) dustAfter=tickCount+400;
    }
    /** The perch clock can pause while another goal takes over. Do not
     * resume the old bath when the hunt, guard or alarm ends. */
    void dustStep() {
        if(dustAt==null) return;
        if(perchAct()!=Act.DUST) {dustAt=null;return;}
        int age=actTicks();
        if(age>=Act.DUST.ticks||!dustAt.equals(blockPosition())||!canDust()
                ||!level().hasChunkAt(dustAt)||age%8==0&&!dryPatch(dustAt)) setAct(Act.NONE);
    }

    // ---------------------------------------------------------------- data and the render contract

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DROP,(byte)0);
        data.define(IN_BURROW,false);
    }
    /** 0..1: a deep head-bob (the perch bird's BOB act). */
    public float bob(float partial) {
        return perchAct()==Act.BOB?Math.clamp((actTicks()+partial)/Act.BOB.ticks,0F,1F):0F;
    }
    /** 0..1: how far into the drop (an ease-in; 0 when it is not dropping). */
    public float drop(float partial) {return Mth.lerp(partial,dropO,drop);}
    public boolean inBurrow() {return entityData.get(IN_BURROW);}
    /** The task name, for the tests and the pictures. */
    String taskName() {return task.name();}

    // ---------------------------------------------------------------- goals

    @Override protected void registerBirdGoals() {
        // A chick hatched in its burrow is pinned in the mouth, begs, bobs and crouches until it can fly (BN-12).
        goalSelector.addGoal(0,new Brood.NestlingGoal(this));
        goalSelector.addGoal(3,new Territory.ChaseGoal(this,this,v->flight().flyTo(BlockPos.containing(v)),this::chatterVoice));
        goalSelector.addGoal(4,new Courtship.CourtshipGoal(this,this,v->Spots.approach(this,v,WALK)));
    }
    /** A chick bobs while it begs (the shared nestling goal asks now and then). */
    @Override public void bob() {
        if(isBaby()&&perchAct()==Act.NONE) {setAct(Act.BOB);babyBob=0;}
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        // Stop the old route before the shared bird tick can steer back to it after transport.
        if((task==Task.GO||task==Task.HOVER||task==Task.DROP||task==Task.RETURN)
                &&returnPoint!=null&&level() instanceof ServerLevel server
                &&(isPassenger()||distanceToSqr(returnPoint)>24*24)) cancelHunt(server);
        if(task==Task.HOME&&(isPassenger()||isVehicle())&&level() instanceof ServerLevel server) {
            flight().stop();
            getNavigation().stop();
            abort(server);
        }
        super.aiStep();
        if(level().isClientSide()) {
            dropO=drop;
            drop=entityData.get(DROP)/100F;
            return;
        }
        if(!isLocalInstanceAuthoritative()||!isAlive()) return;
        if(dustAt!=null&&(isBaby()||inBurrow()||outLeft>0)) dustStep();
        if(isBaby()) {
            if(perchAct()==Act.BOB&&++babyBob>=Act.BOB.ticks) {setAct(Act.NONE);babyBob=0;}
            return;
        }
        belly=HoverDropRules.digest(belly);
        if(inBurrow()||outLeft>0) {burrowTick();return;}
        if(level() instanceof ServerLevel server) taskTick(server);
        dustStep();
        setDisplay(life.displaying()?1F:0F);
    }

    /** While a task holds it the perch goal must not run, and neither may the flush check (the bird checks its own). */
    @Override protected boolean nestBusy() {return super.nestBusy()||task!=Task.IDLE||inBurrow();}

    private boolean feedingYoung() {
        var goal=nestingPhase();
        return goal!=null&&nest()!=null&&goal.phase()==NestingGoal.Phase.BROOD&&!carryingFood();
    }
    private boolean brooding() {
        var goal=nestingPhase();
        return goal!=null&&nest()!=null&&goal.phase()==NestingGoal.Phase.BROOD;
    }

    private void taskTick(ServerLevel server) {
        // The nest has hold of it again (building, laying, sitting): the task is dropped.
        if(task!=Task.IDLE&&task!=Task.RETURN&&super.nestBusy()) {abort(server);return;}
        switch(task) {
            case IDLE->idle(server);
            case GO->go(server);
            case HOVER->hovering(server);
            case DROP->dropping(server);
            case RETURN->returning(server);
            case HOME->homing(server);
            case GUARD->guarding(server);
        }
    }

    // ---------------------------------------------------------------- idle: look for prey, or go back to the mound

    private void idle(ServerLevel server) {
        // A saved catch outlives the brood goal. Keep it for the young only while the nest needs it.
        if(carryingFood()) {
            if(!super.nestBusy()) {gaveFood();swallow();}
            return;
        }
        if(tickCount<nextThink||isPassenger()||isVehicle()||flying()||!onGround()||super.nestBusy()||isInWater()) return;
        nextThink=tickCount+HoverDropRules.SCAN_EVERY;
        if(!HoverDropRules.active(server.getDefaultClockTime())) return;
        if(HoverDropRules.hunts(belly,feedingYoung())&&huntScan(server)) return;
        var home=home(server);
        if(home==null||tickCount<guardAfter) return;
        double dx=home.getX()+.5-getX(),dz=home.getZ()+.5-getZ();
        boolean near=dx*dx+dz*dz<=HoverDropRules.HOME_NEAR*HoverDropRules.HOME_NEAR;
        if(near||random.nextInt(3)==0) startHome(server,home);
    }

    /** Whether a thing is prey it may take now: listed for it, fits the mouth, edible, not a kept animal, and it agrees. A lizard is
     *  prey with its tail whole (the strike sheds it); the tag decides who may hunt it. */
    boolean preyOk(Entity e) {
        if(e==this||e instanceof Player||!e.isAlive()||e.level()!=level()||e.isPassenger()||e.isInWater()) return false;
        String h=FoodWeb.id(this),p=FoodWeb.id(e);
        if(!FoodWeb.allowsFor(h,e)) return false;
        if(e instanceof Lizard) return FaunaTags.eats(FoodWeb.LIZARD,this);
        return e instanceof MobBehaviour.Prey held&&held.takeableBy(this)&&FoodWeb.eats(h,p);
    }

    private boolean huntScan(ServerLevel server) {
        var cells=new ArrayList<BlockPos>();
        var byCell=new HashMap<BlockPos,Entity>();
        int seen=0;
        for(var e:server.getEntities(this,HoverDropRules.scanBox(position()),x->x.isAlive()&&!x.isPassenger())) {
            if(++seen>MOST_SEEN) break;
            if(!preyOk(e)) continue;
            var cell=e.blockPosition();
            if(byCell.putIfAbsent(cell,e)==null) cells.add(cell);
        }
        if(cells.isEmpty()) return false;
        var got=HoverDropRules.pickPrey(random,cells,Spots.Claims.of(server),getUUID(),server.getGameTime());
        if(got==null) return false;
        startHunt(byCell.get(got),got);
        return true;
    }

    private void startHunt(Entity target,BlockPos cell) {
        prey=target;preyCell=cell;
        returnCell=blockPosition();returnPoint=position();
        holdFor=HoverDropRules.hoverHold(random);
        holdOffset=new Vec3((random.nextDouble()-.5)*.6,HoverDropRules.hoverUp(random),(random.nextDouble()-.5)*.6);
        flight().flyTo(BlockPos.containing(holdPoint()));
        tookOff();
        task=Task.GO;taskTicks=0;
    }
    /** A jittered point {@code up} blocks over the prey. */
    private Vec3 holdPoint() {return prey.position().add(holdOffset);}

    private boolean preyGone() {
        return prey==null||!preyOk(prey);
    }

    private void go(ServerLevel server) {
        taskTicks++;
        if(frightened(server)||preyGone()) {abort(server);return;}
        if(flying()&&taskTicks<300) return;
        flight().stop();
        hoverAt(holdPoint());
        task=Task.HOVER;taskTicks=0;
    }
    private void hovering(ServerLevel server) {
        taskTicks++;
        if(frightened(server)||preyGone()) {abort(server);return;}
        getLookControl().setLookAt(prey,60,30);
        if(taskTicks%5==0) hoverAt(holdPoint());
        if(taskTicks<holdFor) return;
        endHover();
        landing=prey.position();
        dropFor=HoverDropRules.dropTicks(random);
        task=Task.DROP;taskTicks=0;
    }
    private void dropping(ServerLevel server) {
        taskTicks++;
        var step=HoverDropRules.dropStep(position(),landing,dropFor-taskTicks+1);
        // A normal drop starts 3-4 blocks up and takes at least six ticks. Never make up a teleport in one step.
        if(distanceToSqr(landing)>6*6||step.lengthSqr()>1.5*1.5||!server.isLoaded(BlockPos.containing(landing))) {
            cancelHunt(server);
            return;
        }
        setDeltaMovement(step);
        faceTo(landing);
        setDropSynced(Math.max(1,Math.round(HoverDropRules.dropAt(taskTicks,dropFor)*100)));
        if(taskTicks<dropFor) return;
        strikeAtLanding(server,prey,landing);
        releasePrey(server);
        setDropSynced(0);
        setDeltaMovement(Vec3.ZERO);
        task=Task.RETURN;taskTicks=0;
        flight().flyTo(returnCell==null?blockPosition():returnCell,returnPoint);
    }

    /** The take: reported to the food web, then the prey takes itself (it decides) or is gone. A lizard sheds its tail first. */
    void strikeAtLanding(ServerLevel server,Entity victim,Vec3 at) {
        if(victim==null||!preyOk(victim)||!HoverDropRules.inReach(victim.position(),at)) return;
        if(victim instanceof Lizard lizard) {
            var tail=new LizardTail[1];
            var how=HoverDropRules.strike(lizard,server.damageSources().mobAttack(this),(x,y,z)->{
                tail[0]=LizardTail.drop(server,x,y,z);
                return tail[0]!=null;
            });
            switch(how) {
                case LIZARD->eat(lizard);
                case TAIL->{if(tail[0]!=null&&tail[0].takeableBy(this)) eat(tail[0]);}
                case MISS->{}
            }
            return;
        }
        eat(victim);
    }
    private void eat(Entity food) {
        lastWorth=FoodWeb.worth(this,food);
        FoodWeb.ate(this,food);
        if(food instanceof MobBehaviour.Prey eaten) eaten.taken(this);
        else food.discard();
        // With young in the burrow the meal goes to them; else it is swallowed on the spot.
        if(brooding()) setCarrying(true);
        else swallow();
    }
    private void swallow() {
        belly=HoverDropRules.ate(belly,lastWorth);
        playSound(SoundEvents.GENERIC_EAT.value(),.3F,1.5F);
    }

    private void returning(ServerLevel server) {
        taskTicks++;
        if(flying()&&taskTicks<400) return;
        flight().stop();
        finish(HoverDropRules.SCAN_EVERY*2+random.nextInt(60));
    }

    private void setDropSynced(int value) {
        byte v=(byte)Math.clamp(value,0,100);
        if(entityData.get(DROP)!=v) entityData.set(DROP,v);
    }
    private void faceTo(Vec3 point) {
        double dx=point.x-getX(),dz=point.z-getZ();
        if(dx*dx+dz*dz<1e-4) return;
        float yaw=(float)(Mth.atan2(dz,dx)*Mth.RAD_TO_DEG)-90F;
        setYRot(yaw);yBodyRot=yaw;setYHeadRot(yaw);
    }

    private void cancelHunt(ServerLevel server) {
        flight().stop();
        releasePrey(server);
        landing=returnPoint=null;
        returnCell=null;
        finish(HoverDropRules.SCAN_EVERY*3);
    }
    private void releasePrey(ServerLevel server) {
        if(preyCell!=null) Spots.Claims.of(server).release(preyCell,HoverDropRules.CLAIM_PREY,getUUID());
        prey=null;preyCell=null;
    }
    private void finish(int wait) {
        task=Task.IDLE;taskTicks=0;nextThink=tickCount+wait;
        homeApproach=null;
        setDropSynced(0);
        endHover();
        perchSoon();
    }
    /** Gives up whatever it was doing (a fright, a hurt, the nest taking hold). */
    private void abort(ServerLevel server) {
        releasePrey(server);
        releaseStand(server);
        finish(HoverDropRules.SCAN_EVERY*3);
    }
    private void releaseStand(ServerLevel server) {
        if(standAt!=null) Spots.Claims.of(server).release(standAt,HoverDropRules.CLAIM_STAND,getUUID());
        standAt=null;
        homePoint=null;
        homeApproach=null;
    }

    /** Fright while the bird holds a task: the flush it would have had from the perch goal (its own bird-check, as the kingfisher's). */
    private boolean frightened(ServerLevel server) {
        if(tickCount%4!=0) return false;
        Player player=server.getNearestPlayer(this,flushDistance());
        Vec3 from=null;
        if(player!=null&&!player.isSpectator()&&Flush.should(player.distanceTo(this),player.isShiftKeyDown(),flushDistance())) from=player.position();
        else if(BirdBehaviour.startled(this,mind())) from=mind().threatAt();
        if(from==null) return false;
        abort(server);
        flushFrom(from);
        return true;
    }

    // ---------------------------------------------------------------- the mound: go home, stand guard, bob, duck

    /** Its burrow: the nest block when it has one, else an owl's burrow (one facing UP) found within {@link HoverDropRules#HOME_LOOK},
     *  looked for at most every 400 ticks. Null when there is none. */
    private BlockPos home(Level server) {
        var nest=nest();
        if(nest!=null&&!server.hasChunkAt(nest)) return null;
        if(nest!=null&&ownBurrow(server.getBlockState(nest))) return nest;
        if(homeCache!=null&&(!server.hasChunkAt(homeCache)||!ownBurrow(server.getBlockState(homeCache)))) homeCache=null;
        if(homeCache==null&&tickCount>=homeLook) {
            homeLook=tickCount+400;
            // Nests.near reads the entire search square without checking its chunk boundaries.
            var from=blockPosition();
            int r=HoverDropRules.HOME_LOOK;
            if(!server.hasChunksAt(from.getX()-r,from.getZ()-r,from.getX()+r,from.getZ()+r)) return null;
            for(var p:Nests.near(server,from,r,BirdNestBlock.Kind.BURROW,4)) {
                if(ownBurrow(server.getBlockState(p))) {homeCache=p;break;}
            }
        }
        return homeCache;
    }
    /** Whether a block is an owl's burrow: a {@code bird_burrow} facing UP that an owl dug. */
    public static boolean ownBurrow(BlockState state) {
        return state.getBlock() instanceof BirdBurrowBlock&&state.getValue(BirdBurrowBlock.FACING)==Direction.UP
                &&state.getValue(BirdBurrowBlock.SPECIES)==BirdEggs.Species.BURROWING_OWL;
    }

    private void startHome(ServerLevel server,BlockPos home) {
        var point=HoverDropRules.standPoint(new Spots.LevelEnv(server),Spots.Claims.of(server),home,getUUID(),random,server.getGameTime());
        if(point==null) {guardAfter=tickCount+300;return;}
        standAt=home.immutable();
        homePoint=point;
        double dx=point.x-getX(),dz=point.z-getZ();
        walkingHome=dx*dx+dz*dz<=PerchBird.HOP_REACH*PerchBird.HOP_REACH;
        if(walkingHome) homeApproach=Spots.approach(this,point,WALK);
        else {flight().flyTo(BlockPos.containing(point.x,home.getY()+1,point.z));tookOff();}
        task=Task.HOME;taskTicks=0;
    }
    private void homing(ServerLevel server) {
        taskTicks++;
        if(frightened(server)) return;
        if(flying()) {
            if(taskTicks>=400) {flight().stop();abort(server);}
            return;
        }
        if(!walkingHome) {
            // The flight is over: walk the last of it to the jittered point.
            walkingHome=true;
            homeApproach=Spots.approach(this,homePoint,WALK);
        }
        var state=homeApproach==null?Spots.State.GAVE_UP:homeApproach.tick();
        if(state==Spots.State.MOVING&&taskTicks<600) return;
        // A stopped path can still be on the wrong side of a wall. Guard only the mound we reached.
        if(state!=Spots.State.ARRIVED||!standAt.equals(home(server))) {
            getNavigation().stop();
            abort(server);
            return;
        }
        homeApproach=null;
        guardFor=HoverDropRules.guardFor(random);
        task=Task.GUARD;taskTicks=0;
    }

    private void guarding(ServerLevel server) {
        if(isPassenger()||isVehicle()||!Spots.arrived(this,homePoint,Spots.NEAR)) {abort(server);return;}
        taskTicks++;
        getNavigation().stop();
        Player player=tickCount%4==0?server.getNearestPlayer(this,HoverDropRules.BOB_NEAR):null;
        if(player!=null&&!player.isSpectator()) {
            getLookControl().setLookAt(player,60,30);
            double d=player.distanceTo(this);
            if(d<=HoverDropRules.DUCK_NEAR) {
                if(standAt.equals(home(server))&&enterBurrow(server,standAt,true)) return;
                abort(server);
                flushFrom(player.position());
                return;
            }
            if(--bobIn<=0) {
                bobIn=HoverDropRules.bobDelay(random);
                if(perchAct()==Act.NONE) setAct(Act.BOB);
                playSound(chatterVoice(),.4F,1.0F+random.nextFloat()*.2F);
            }
        } else if(tickCount%4==0&&BirdBehaviour.startled(this,mind())) {
            var from=mind().threatAt();
            abort(server);
            flushFrom(from);
            return;
        }
        // The soft coo at dusk, now and then.
        if(HoverDropRules.dusk(server.getDefaultClockTime())&&taskTicks%200==0&&random.nextInt(3)==0) playSound(cooVoice(),.4F,1.0F);
        if(taskTicks>=guardFor) {
            releaseStand(server);
            finish(HoverDropRules.SCAN_EVERY*4+random.nextInt(200));
            guardAfter=tickCount+400+random.nextInt(600);
        }
    }

    // ---------------------------------------------------------------- the burrow: in, out

    /** SITTING IS BEING IN THE BURROW: invisible, no collision, silent but for its calls. */
    @Override public void setSitting(boolean down) {
        super.setSitting(down);
        if(!(level() instanceof ServerLevel server)) return;
        if(down&&!inBurrow()&&outLeft<=0) enterBurrow(server,nest(),false);
        else if(!down&&inBurrow()&&!ducking) leaveBurrow(false);
    }
    private boolean enterBurrow(ServerLevel server,BlockPos b,boolean duck) {
        if(b==null||isPassenger()||isVehicle()||flying()||!server.hasChunkAt(b)||!ownBurrow(server.getBlockState(b))) return false;
        // The jittered stand can be 1.4 blocks off on each axis, plus the final walk tolerance.
        var mouth=Vec3.atBottomCenterOf(b.above());
        if(!Spots.arrived(this,mouth,2.25)||!server.getFluidState(b.above()).isEmpty()) return false;
        var route=getBoundingBox().expandTowards(mouth.subtract(position()));
        var area=route.inflate(1.01);
        if(!server.hasChunksAt(BlockPos.containing(area.getMinPosition()),BlockPos.containing(area.getMaxPosition()))
                ||!server.noBlockCollision(this,route)) return false;
        releaseStand(server);
        task=Task.IDLE;taskTicks=0;
        flight().stop();
        endHover();
        if(duck&&perchAct()==Act.BOB) setAct(Act.NONE);
        entrance=b.immutable();
        ducking=duck;
        entityData.set(IN_BURROW,true);
        setInvisible(true);
        noPhysics=true;
        setDeltaMovement(Vec3.ZERO);
        setPos(mouth);
        stayLeft=HoverDropRules.burrowStay(random);
        return true;
    }
    /** @param stayOut whether it is the stay running out (it is out at the mouth for a while), else it was sent out. */
    private void leaveBurrow(boolean stayOut) {
        boolean lookout=emergeWithBob(stayOut,ducking,perchAct());
        entityData.set(IN_BURROW,false);
        setInvisible(false);
        noPhysics=false;
        ducking=false;
        outLeft=stayOut?HoverDropRules.burrowOut(random):0;
        if(stayOut) guardAfter=tickCount+300+random.nextInt(300);
        // After hiding from a visitor, check the open mouth with one quiet head-bob sequence.
        if(lookout&&canLookOut()) {
            setAct(Act.BOB);
            if(level() instanceof ServerLevel server&&atEntrance(server,entrance,blockPosition())) {
                var spoil=BurrowSpoil.sample(server,entrance,Direction.UP);
                if(spoil!=null)spoil.scatter(server,4);
            }
        }
        else entrance=null;
    }
    static boolean emergeWithBob(boolean stayOut,boolean ducking,Act previous) {
        return stayOut&&ducking&&(previous==Act.NONE||previous==Act.BOB);
    }
    static boolean atEntrance(LevelReader level,BlockPos entrance,BlockPos feet) {
        return entrance!=null&&entrance.above().equals(feet)&&level.hasChunkAt(entrance)
                &&ownBurrow(level.getBlockState(entrance));
    }
    private boolean canLookOut() {
        return freeToPose()&&level().getBlockState(blockPosition()).isAir();
    }
    private boolean freeToPose() {
        return isAlive()&&!isBaby()&&!crouching()&&!isPassenger()&&!isVehicle()&&getLeashData()==null
                &&!isNoAi()&&!isInWater()&&!isOnFire()&&!flying()&&!carryingFood()&&hurtTime==0;
    }
    private void burrowTick() {
        setDeltaMovement(Vec3.ZERO);
        if(outLeft>0) {
            outLeft--;
            if(entrance!=null) {
                if(perchAct()!=Act.BOB) entrance=null;
                else if(actTicks()>=Act.BOB.ticks||!atEntrance(level(),entrance,blockPosition())||!canLookOut()) {
                    setAct(Act.NONE);
                    entrance=null;
                }
            }
            return;
        }
        if(!(sitting()||ducking)||!atEntrance(level(),entrance,blockPosition())) {leaveBurrow(false);return;}
        // The visitor hide ends on its timer. Sitters use their existing even-tick check.
        if(--stayLeft<=0&&(ducking||tickCount%2==0)) leaveBurrow(true);
    }
    // The burrow stay ends on unload. Do not set vanilla's persistent NoGravity flag.
    @Override protected double getDefaultGravity() {return inBurrow()?0:super.getDefaultGravity();}
    @Override public boolean isPickable() {return !inBurrow()&&super.isPickable();}
    @Override public boolean isPushable() {return !inBurrow()&&super.isPushable();}
    @Override public boolean isInWall() {return !inBurrow()&&super.isInWall();}

    // ---------------------------------------------------------------- sounds (SF2-41b-ii's coo and chatter; hurt and death stay vanilla)

    /** HOOK ({@code burrowing_owl.coo}): the soft dusk coo. */
    protected SoundEvent cooVoice() {return org.realisticworldgen.fabric.AtmosphereContent.voice("burrowing_owl","coo");}
    /** HOOK ({@code burrowing_owl.chatter}): the chatter at an intruder. */
    protected SoundEvent chatterVoice() {return org.realisticworldgen.fabric.AtmosphereContent.voice("burrowing_owl","chatter");}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.BURROWING_OWL_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.BURROWING_OWL_DEATH;}
    @Override public SoundEvent callSound() {return cooVoice();}

    // ---------------------------------------------------------------- the nest contract (BIRD NESTS)

    @Override public BirdBehaviour.Kind kind() {return NESTING;}
    /** The stocked owl's chick is stock too (ABUNDANCE 2.3): no lasting young. Done on the field, since {@code LandStock.TAG} would stop {@link NestingGoal}. */
    @Override public AgeableMob chick() {
        var chick=FaunaTwoContent.BURROWING_OWL.create(level(),EntitySpawnReason.BREEDING);
        if(chick!=null) chick.setStocked(stocked);
        return chick;
    }
    /** Abandoned burrows are reused (as real owls do). */
    @Override public boolean reusesNests() {return true;}
    @Override public UUID mate() {return life.mate();}
    @Override public void setMate(UUID mate) {life.setMate(mate);}
    @Override public boolean male() {return life.male();}
    @Override public void setMale(boolean male) {life.setMale(male);}
    /** It lays only with a mate alive within 64 (D3). */
    @Override public boolean needsMate() {return true;}
    @Override public byte act() {return life.act();}
    @Override public void setAct(byte act,int ticks) {life.setAct(act,ticks);}
    /** Its mate has taken over the sitting: it is out and hungry. */
    @Override public void relieved() {belly=Math.min(belly,.3F);}
    /** A wild bird with a nest is kept (saved). A stocked one is not: it still digs, so the player sees burrows, but it goes like the rest of the stock
     *  (ABUNDANCE revision 2, no stocked body outlives the stock); the burrow stays behind for another pair to reuse. */
    @Override public void setNest(BlockPos pos) {
        super.setNest(pos);
        if(pos!=null&&!stocked) setPersistenceRequired();
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        var out=super.finalizeSpawn(level,difficulty,reason,group);
        life.spawned(this,level,reason);
        return out;
    }

    // ---------------------------------------------------------------- stocked, saved, despawned

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    /** A stocked owl that nobody is near goes at once, beyond {@link #FAR} blocks. */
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
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()&&task!=Task.IDLE) abort(level);
        return hurt;
    }

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if(carryingFood()) output.putFloat("CatchWorth",lastWorth);
        life.save(output);
    }
    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    @Override public void readAdditionalSaveData(ValueInput input) {
        // This also closes the draw for a resident saved before white spotting existed.
        freshCoat=false;
        super.readAdditionalSaveData(input);
        lastWorth=input.getFloatOr("CatchWorth",.1F);
        life.load(input);
    }
}
