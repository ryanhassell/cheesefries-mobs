package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import org.realisticworldgen.fabric.Crayfish;
import org.realisticworldgen.fabric.RiverFlow;
import org.realisticworldgen.fabric.RiverOtter;
import org.realisticworldgen.fabric.fauna.FoodWeb;

import java.util.EnumSet;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** R365, R302, R335. CHASING A FISH DOWN AND EATING IT ON A ROCK. (CRAYFISH 2.6: and a crayfish, the same way.)
 *
 *  R365: the otter "hunts fish by chasing them down, eats them on a rock or a log". Both halves are behaviours and
 *  both are visible, which is the point:
 *
 *  <h2>Chasing down, not striking</h2>
 *  A heron strikes and a bear swipes; an otter RUNS A FISH DOWN, under the water, for as long as it takes. So this
 *  goal has no ambush and no reach -- it swims at the fish, the fish flees, and the otter is simply faster in the
 *  water than the fish is. The chase is the show. It also DRIVES the fish, which is the interaction R302 asks a player to be
 *  able to exploit: a shoal pushed out of the deep by a family of otters comes into the shallows, where
 *  anything standing in them can take one.
 *
 *  <h2>The catch in the jaws (OTTER-SWIM 2.4)</h2>
 *  On the take the REAL raw item ({@link OtterPrey#item}) goes into the otter's main hand -- the held-meat layer draws it
 *  in the jaws -- and the prey is removed with no loot (no doubled meal). It drops only if the otter is killed carrying it.
 *  An interrupted otter keeps it and finishes it when calm again.
 *
 *  <h2>Eating it</h2>
 *  Small prey (crayfish, tropical fish, cod) is eaten treading water, at the surface. A salmon is carried to a PERCH -- a
 *  stone or a log at the water's edge, clear of the water, which it keeps coming back to -- or failing that to a dry bank
 *  block, or failing that the surface, and eaten there. A perch with a heap of scales and bones on it is a thing a player
 *  finds on a river bank and reads correctly. */
public final class ChaseFishGoal extends Goal {
    /** How far it will start a chase from, how long it will keep one up, and how often it looks. */
    public static final int RANGE=14,CHASE_MOST=200,THINK_EVERY=20;
    /** How close it has to get to take the fish. */
    public static final double TAKE=1.1;
    /** How far it will carry a fish to a perch, and the longest it will try to get there before it eats where it is. */
    public static final int PERCH_RANGE=10,HAUL_MOST=600;
    /** The longest it waits to get its eyes out of the water before it eats anyway. */
    public static final int RISE_MOST=100;
    /** ABUNDANCE 2.1 C. How long a Picky hunter stays off a kind of prey after one pinched it, and how long ANY hunter
     *  refuses the one entity that pinched it (so a hunter that is not Picky does not re-pick it at the next think). */
    public static final int SHY_AFTER_PINCH=600,QUARRY_REST=200;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final MobBehaviour.Keeps keeps;
    private final double speed;
    private final BooleanSupplier hungry,calm;
    private final Consumer<Boolean> surface;
    private final Took took;
    private LivingEntity quarry;
    private final OtterCurrent current;
    private final BeaverRefuge refuge;
    private BlockPos perch;
    /** BIRDS-NESTS 2.7 (BN-6): the claim on the perch (or bank block) it eats at, and the walk to a jittered point over it. */
    private byte perchKind=LooseSpots.PERCH;
    private Spots.Approach perchWalk;
    private int think,chase,eat,haul,rise;
    /** Whether it has the catch in its jaws and is on the way to eating it (the main hand holds the REAL item). */
    private boolean carrying;
    /** Whether the goal is running (set in start and stop). */
    private boolean running;
    /** Eaten treading water (small prey, or no perch could be reached) rather than on a bank. */
    private boolean atSurface;
    private ItemStack meal=ItemStack.EMPTY;
    private OtterProvision offer;
    private int mealTicks;

    private boolean dependent() {
        return mob instanceof RiverOtter otter&&RiverOtter.dependent(otter.getAge());
    }

    private void endOffer() {
        if(offer!=null) {offer.cancel(mob.getMoveControl(),mob.position());offer=null;}
    }
    /** The last quarry that pinched this hunter off it, and until when it is refused (not saved). */
    private java.util.UUID pinchedBy;
    private int pinchedUntil;

    /** OTTER-SWIM 2.4. Told at every take, with the hunter and the prey that is about to be removed; null in play. The
     *  world smoke registers it to count kills (a discarded prey never reaches AFTER_DEATH). */
    public static volatile BiConsumer<LivingEntity,LivingEntity> TAKEN;

    public ChaseFishGoal(PathfinderMob mob,MobBehaviour.Busy busy,MobBehaviour.Keeps keeps,double speed,
                         BooleanSupplier hungry,Took took) {
        this(mob,busy,keeps,speed,hungry,()->true,wanted->{},took);
    }
    /** {@code calm}: whether it may carry on with a catch it already holds (not frightened). {@code surface}: asked to hold
     *  at the top of the water while it eats there (the hunter's {@code setSurfaceWanted}). */
    public ChaseFishGoal(PathfinderMob mob,MobBehaviour.Busy busy,MobBehaviour.Keeps keeps,double speed,
                         BooleanSupplier hungry,BooleanSupplier calm,Consumer<Boolean> surface,Took took) {
        this.mob=mob;this.busy=busy;this.keeps=keeps;this.speed=speed;this.hungry=hungry;this.calm=calm;
        this.surface=surface;this.took=took;
        current=mob instanceof RiverOtter?new OtterCurrent(RiverFlow::velocity):null;
        refuge=current==null?null:new BeaverRefuge(new BeaverRefuge.Loaded(mob));
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }

    private boolean surfacing;
    /** Asks the hunter to hold at the top of the water, only when that changes (other goals may want the same flag). */
    private void wantSurface(boolean wanted) {
        if(surfacing==wanted) return;
        surfacing=wanted;
        surface.accept(wanted);
    }

    /** Whether the mob has a catch in its jaws. */
    private boolean holdsMeal() {return OtterPrey.isMeal(mob.getMainHandItem());}

    static boolean sameMeal(ItemStack hand,ItemStack serving) {
        return !hand.isEmpty()&&!serving.isEmpty()&&ItemStack.isSameItemSameComponents(hand,serving);
    }

    /** Take one serving from the current slot, never the whole stack or a replacement. */
    static boolean swallow(ItemStack hand,ItemStack serving,Consumer<ItemStack> replace) {
        if(!sameMeal(hand,serving)) return false;
        replace.accept(hand.getCount()==1?ItemStack.EMPTY:hand.copyWithCount(hand.getCount()-1));
        return true;
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()) return false;
        // OTTER-SWIM 2.4: an otter with a catch in its mouth finishes it (after a fright, after a load), hungry or not.
        if(holdsMeal()) return calm.getAsBoolean();
        if(dependent()||!mob.getMainHandItem().isEmpty()) return false;
        if(!hungry.getAsBoolean()) return false;
        if(--think>0) return false;
        think=THINK_EVERY;
        quarry=nearestQuarry();
        return quarry!=null;
    }
    @Override public boolean canContinueToUse() {
        if(carrying) return calm.getAsBoolean()&&sameMeal(mob.getMainHandItem(),meal);
        return quarry!=null&&keepChasing(available(quarry),chase,quarry instanceof MobBehaviour.Prey prey?prey:null,mob,refused(quarry));
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        chase=0;eat=0;haul=0;rise=0;carrying=false;atSurface=false;running=true;
        busy.setDoing(MobBehaviour.Doing.CHASE);
        if(holdsMeal()) beginMeal((ServerLevel)mob.level());
        // ABUNDANCE 2.1 A: the quarry is told it is hunted, at no search cost (the quarry was picked in canUse).
        else if(quarry instanceof MobBehaviour.Prey prey) prey.hunted(mob);
    }
    @Override public void stop() {
        // The catch STAYS in the mouth: an otter flees with its meal, and finishes it when it is calm again.
        endPursuit();endOffer();
        carrying=false;running=false;chase=0;eat=0;haul=0;rise=0;meal=ItemStack.EMPTY;
        releasePerch();
        wantSurface(false);
        busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);mob.getNavigation().stop();
    }
    private void endPursuit() {
        if(current!=null) current.cancel(mob.getMoveControl(),mob.position());
        quarry=null;
    }
    /** Whether it has a fish in its mouth. */
    public boolean carrying() {return carrying;}
    /** OTTER-SWIM 2.2. Whether a chase is on and nothing is caught yet: a diver's dive may run on while this is true. */
    public boolean hunting() {return running&&!carrying&&quarry!=null;}

    @Override public void tick() {
        var level=(ServerLevel)mob.level();
        if(carrying) {
            if(!canContinueToUse()) {
                endOffer();carrying=false;quarry=null;
                releasePerch();wantSurface(false);
                return;
            }
            meal(level);return;
        }
        if(quarry==null) return;
        // requiresUpdateEveryTick: on an odd tick the continue check is skipped, so a quarry that died or was taken by
        // another hunter since is dropped here and never taken twice.
        if(!available(quarry)||!mob.getMainHandItem().isEmpty()) {endPursuit();return;}
        // RL-33. Either swimmer entering the refuge ends the pursuit. Meals already carried bypass this.
        if(refuge!=null&&refuge.interrupt(level.getGameTime(),mob.position(),quarry.position(),TAKE)) {
            mob.getNavigation().stop();
            mob.getMoveControl().setWantedPosition(mob.getX(),mob.getY(),mob.getZ(),0);
            endPursuit();return;
        }
        // RL-25. A fish can leave the lee between selection and contact. Recheck even on odd AI ticks.
        boolean fishing=current!=null&&quarry instanceof AbstractFish;
        double strength=fishing?RiverFlow.strength(level):0;
        if(fishing&&(quarry.level()!=level||!current.allows(level,quarry.position(),strength))) {
            mob.getNavigation().stop();
            endPursuit();return;
        }
        chase++;
        busy.setDoing(MobBehaviour.Doing.CHASE);
        busy.setDoingPhase(Math.min(1,chase/(float)CHASE_MOST));
        // The chase itself: steered through the move control, which pitches the body and drives it (OTTER-SWIM 2.4); the
        // raw shove it was could not make the control swim, which answered by clearing its inputs. On land, a path.
        if(mob.isInWater()) {
            mob.getNavigation().stop();
            if(fishing) current.steer(mob.getMoveControl(),level,mob.getBoundingBox(),quarry.position(),
                    strength,chase,mob.getDeltaMovement().horizontalDistanceSqr(),speed);
            else mob.getMoveControl().setWantedPosition(quarry.getX(),quarry.getY()+.2,quarry.getZ(),speed);
        } else {
            if(fishing) current.cancel(mob.getMoveControl(),mob.position());
            MobBehaviour.face(mob,quarry);
            if(mob.getNavigation().isDone()) mob.getNavigation().moveTo(quarry,speed);
        }
        if(mob.distanceToSqr(quarry)>TAKE*TAKE) return;
        // The target may have been caught, protected or separated from the otter during the chase.
        if(!eligible(quarry)||!mob.hasLineOfSight(quarry)) {endPursuit();return;}
        // Taken: the REAL item goes into the jaws (it drops only if the otter dies carrying it), and the prey is removed
        // with no loot, fish and crayfish alike -- the old kill dropped its own cod as well, doubling the meal.
        // ABUNDANCE 2.1 C: an awake, exposed crayfish may pinch the hunter instead: the chase ends, the hunter stays off
        // that kind for a while (Picky) and off that one animal for QUARRY_REST ticks (every hunter).
        if(quarry instanceof MobBehaviour.Prey prey&&prey.resists(mob)) {
            if(mob instanceof MobBehaviour.Picky picky) picky.shy(quarry,SHY_AFTER_PINCH);
            pinchedBy=quarry.getUUID();pinchedUntil=mob.tickCount+QUARRY_REST;
            endPursuit();return;
        }
        ItemStack catches=OtterPrey.item(quarry);
        if(catches.isEmpty()) {endPursuit();return;}
        mob.setItemSlot(EquipmentSlot.MAINHAND,catches);
        mob.setGuaranteedDrop(EquipmentSlot.MAINHAND);
        if(mob instanceof RiverOtter parent&&(quarry instanceof AbstractFish&&OtterProvision.fish(catches)
                ||quarry instanceof Crayfish&&OtterPrey.crunchesLikeCrayfish(catches))) {
            var pup=parent.pupForMeal();
            if(pup!=null&&parent.distanceToSqr(pup)<=PERCH_RANGE*PERCH_RANGE)
                offer=new OtterProvision(catches,pup.getUUID(),pup.blockPosition());
        }
        var told=TAKEN;
        if(told!=null) told.accept(mob,quarry);
        if(quarry instanceof MobBehaviour.Prey prey) prey.taken(mob);
        else quarry.discard();
        level.playSound(null,mob.blockPosition(),SoundEvents.PLAYER_SPLASH,SoundSource.NEUTRAL,.8F,1.4F);
        endPursuit();
        beginMeal(level);
    }

    /** Decides where the catch is eaten: small prey treading water, a salmon on the kept perch, or failing that on a
     *  dry bank block, or failing that at the surface. */
    private void beginMeal(ServerLevel level) {
        carrying=true;eat=0;haul=0;rise=0;
        meal=mob.getMainHandItem().copyWithCount(1);
        boolean supplied=dependent()&&OtterProvision.fish(meal);
        mealTicks=supplied?OtterProvision.EAT:OtterPrey.eatTicks(meal);
        atSurface=supplied||OtterPrey.eatsAtSurface(meal);
        releasePerch();
        if(!atSurface) {
            // The kept perch is the one it comes back to, if it is still a perch and nobody else is on it; else a free one
            // near (chosen loosely and claimed), else a free bank block, else the surface.
            var claims=Spots.Claims.of(level);
            var kept=keeps.kept();
            perchKind=LooseSpots.PERCH;
            if(kept!=null&&isPerch(level,kept)&&claims.claim(kept,LooseSpots.PERCH,mob.getUUID(),LooseSpots.PERCH_CAPACITY,level.getGameTime())) perch=kept;
            else {
                perch=findPerch();
                if(perch!=null) keeps.keep(perch);
                else {perch=findBank();perchKind=LooseSpots.BANK;}
            }
            if(perch==null) atSurface=true;
            else perchWalk=Spots.approach(mob,Spots.jitter(new Spots.LevelEnv(level),perch.above(),mob.getRandom(),.3),speed);
        }
    }

    /** Lets go of the perch it held (the claim and the walk). */
    private void releasePerch() {
        if(perch!=null) Spots.Claims.of(mob.level()).release(perch,perchKind,mob.getUUID());
        perch=null;perchWalk=null;
    }

    /** Carrying it to where it eats, and eating it. */
    private void meal(ServerLevel level) {
        if(!atSurface&&perch!=null&&!mob.blockPosition().closerThan(perch.above(),2)) {
            wantSurface(false);
            busy.setDoing(MobBehaviour.Doing.HAUL);
            if(++haul>HAUL_MOST) {atSurface=true;releasePerch();return;}   // cannot get there: it eats where it is
            mob.getLookControl().setLookAt(perch.getX()+.5,perch.getY()+1,perch.getZ()+.5);
            if(haul%20==0) Spots.Claims.of(level).refresh(perch,perchKind,mob.getUUID(),level.getGameTime());
            if(perchWalk!=null) perchWalk.tick();
            return;
        }
        // At the top of the water to eat: the eyes out first.
        wantSurface(atSurface&&mob.isInWater());
        if(atSurface&&mob.isInWater()&&mob.isUnderWater()&&rise<RISE_MOST) {
            // First ascent with a bottom catch is normal. Diving again ends a surface delivery.
            if(offer!=null&&offer.approachingCrayfish()) endOffer();
            rise++;
            busy.setDoing(MobBehaviour.Doing.HAUL);
            mob.getMoveControl().setWantedPosition(mob.getX(),mob.getY()+1.5,mob.getZ(),speed);
            return;
        }
        mob.getNavigation().stop();
        if(offer!=null) {
            var result=offer.offer((RiverOtter)mob,meal,atSurface);
            if(result==OtterProvision.Result.APPROACH) {
                busy.setDoing(MobBehaviour.Doing.HAUL);
                return;
            }
            endOffer();
            if(result==OtterProvision.Result.GIVEN) {
                carrying=false;
                wantSurface(false);
                releasePerch();
                busy.setDoing(MobBehaviour.Doing.IDLE);
                busy.setDoingPhase(0);
                return;
            }
        }
        int total=mealTicks;
        busy.setDoing(MobBehaviour.Doing.BROWSE);
        busy.setDoingPhase(Math.min(1,eat/(float)total));
        if(eat%OtterPrey.CHEW_EVERY==0) Meat.chew(level,mob,meal,OtterPrey.crunchesLikeCrayfish(meal)
                ?org.realisticworldgen.fabric.AtmosphereContent.voice("crayfish","crunch"):null);
        if(++eat<total) return;
        if(swallow(mob.getMainHandItem(),meal,left->mob.setItemSlot(EquipmentSlot.MAINHAND,left))) {
            Meat.swallowed(mob,meal);
            took.ate(meal,OtterPrey.worth(meal));
        }
        wantSurface(false);
        carrying=false;
        releasePerch();
    }

    /** A perch: a stone or a log at the water's edge, dry on top, with water beside it -- which is exactly the picture
     *  R365 asks for and is one shell walk rather than a list of block types. */
    private boolean isPerch(LevelReader level,BlockPos at) {
        var state=level.getBlockState(at);
        boolean rock=state.is(BlockTags.BASE_STONE_OVERWORLD)||state.is(net.minecraft.world.level.block.Blocks.COBBLESTONE)
                ||state.is(net.minecraft.world.level.block.Blocks.MOSSY_COBBLESTONE)
                ||state.is(net.minecraft.world.level.block.Blocks.GRAVEL);
        if(!rock&&!state.is(BlockTags.LOGS)) return false;
        if(!level.getBlockState(at.above()).isAir()) return false;
        for(var way:Direction.Plane.HORIZONTAL)
            if(level.getFluidState(at.relative(way)).is(FluidTags.WATER)) return true;
        return false;
    }

    private BlockPos findPerch() {return scan(false);}
    /** A dry bank block within reach with water beside it: where a salmon is eaten when there is no rock or log. */
    private BlockPos findBank() {return scan(true);}

    private BlockPos scan(boolean bank) {
        var level=mob.level();
        // BIRDS-NESTS 2.7 (BN-6): up to eight candidates by a ring scan from a random start, one by softmax over the distance,
        // claimed (one animal to a perch, two to a bank block). Was the first hit of a fixed ring.
        // Same scan, claim capacity and temperature as LooseSpots.nearby. Prefer a seat by the pup.
        var from=mob.blockPosition();
        return Spots.choose(new Spots.LevelEnv(level),Spots.Claims.of(level),bank?LooseSpots.BANK:LooseSpots.PERCH,
                bank?LooseSpots.BANK_CAPACITY:LooseSpots.PERCH_CAPACITY,mob.getUUID(),from,PERCH_RANGE,3,mob.getRandom(),
                c->c.getY()>=mob.getBlockY()-2&&(bank?isBank(level,c):isPerch(level,c)),
                c->offer==null?-Math.sqrt(c.distSqr(from)):offer.score(c,from),LooseSpots.NEAR_TEMP,level.getGameTime());
    }

    /** A bank block: open air to stand in, solid ground under it, water beside it at its own level or one below. */
    private static boolean isBank(LevelReader level,BlockPos at) {
        if(!level.getFluidState(at).isEmpty()||!level.getBlockState(at).isAir()) return false;
        if(!level.getBlockState(at.above()).isAir()) return false;
        if(!level.getBlockState(at.below()).isFaceSturdy(level,at.below(),Direction.UP)) return false;
        for(var way:Direction.Plane.HORIZONTAL) {
            var side=at.relative(way);
            if(level.getFluidState(side).is(FluidTags.WATER)||level.getFluidState(side.below()).is(FluidTags.WATER)) return true;
        }
        return false;
    }

    /** RL-25. Score only the original eligible set. Lock the choice until pursuit ends. */
    private LivingEntity nearestQuarry() {
        // Survey only after the first eligible prey, never once per fish in a shoal.
        if(refuge==null) {
            Entity best=MobBehaviour.nearest(mob,RANGE,this::eligible);
            return best instanceof LivingEntity living?living:null;
        }
        refuge.beginSearch();
        var level=mob.level();
        long now=level.getGameTime();
        var pool=new OtterPool<LivingEntity>(level,now,mob.blockPosition());
        for(var e:level.getEntities(mob,mob.getBoundingBox().inflate(RANGE),this::eligible)) {
            double distance=e.distanceToSqr(mob);
            if(distance>=RANGE*RANGE||!refuge.allows(now,mob.position(),e.position())) continue;
            pool.consider((LivingEntity)e,distance,e.blockPosition(),OtterPool.motion(e));
        }
        // Only a preference that changes the winner needs a sight check. Never chase through a bank for a bonus.
        return pool.pick(fish->OtterPool.loaded(level,mob.blockPosition(),fish.blockPosition())
                &&mob.hasLineOfSight(fish));
    }
    // A released crayfish is Bucketable too. Recheck protection even if it changed during pursuit.
    private boolean available(LivingEntity target) {
        return target.isAlive()&&target.level()==mob.level()&&!target.isPassenger()&&!FoodWeb.kept(target)
                &&(!(target instanceof Crayfish shell)||!shell.mayBeLeashed()&&!shell.isVehicle());
    }
    private boolean eligible(Entity entity) {
        return entity instanceof LivingEntity living&&available(living)
                // SMALL FAUNA 2.0.3: the food web decides for the new small animals (listed, fits the mouth, edible);
                // anything it does not know is as it always was.
                &&FoodWeb.allows(mob,living)
                &&isQuarry(entity instanceof AbstractFish,entity instanceof AbstractFish fish&&fish.isInWater()&&QUARRY.test(mob,fish)
                                &&(current==null||current.allows(mob.level(),fish.position(),RiverFlow.strength(mob.level()))),
                        entity instanceof MobBehaviour.Prey prey?prey:null,mob,refused(entity),pinchedRecently(entity));
    }

    /** WHAT IS QUARRY, pure: a fish is quarry when it is fair ({@link #QUARRY}, in the water) -- exactly as before -- and
     *  anything else is quarry only when it is a {@link MobBehaviour.Prey} that is takeable by this hunter (a crayfish
     *  fully burrowed is not). */
    public static boolean isQuarry(boolean fish,boolean fishFair,MobBehaviour.Prey prey,PathfinderMob hunter) {
        return isQuarry(fish,fishFair,prey,hunter,false,false);
    }
    /** As above, plus ABUNDANCE 2.1: a Prey the (Picky) hunter {@code refused} just now, or that {@code pinchedRecently}
     *  (it pinched this hunter off within {@link #QUARRY_REST} ticks), is not quarry. A fish is never refused. */
    public static boolean isQuarry(boolean fish,boolean fishFair,MobBehaviour.Prey prey,PathfinderMob hunter,
                                   boolean refused,boolean pinchedRecently) {
        if(fish) return fishFair;
        return prey!=null&&!refused&&!pinchedRecently&&prey.takeableBy(hunter);
    }
    /** Whether this hunter is Picky and refuses this entity just now. */
    private boolean refused(Entity entity) {return mob instanceof MobBehaviour.Picky picky&&picky.refuses(entity);}
    /** Whether this very entity pinched the hunter off less than {@link #QUARRY_REST} ticks ago (one UUID compare). */
    private boolean pinchedRecently(Entity entity) {return pinchedRecently(pinchedBy,pinchedUntil,mob.tickCount,entity.getUUID());}
    /** The pinch-loop rule, pure: the candidate is the animal that pinched the hunter off and {@code tick} is still
     *  before {@code pinchedUntil}. */
    public static boolean pinchedRecently(java.util.UUID pinchedBy,int pinchedUntil,int tick,java.util.UUID candidate) {
        return pinchedBy!=null&&tick<pinchedUntil&&pinchedBy.equals(candidate);
    }
    /** WHETHER THE CHASE GOES ON, pure: the quarry is alive, the chase is not out of time, and a Prey is still takeable
     *  by this hunter (it may have burrowed to the line or been carried off by a heron since it was picked). */
    public static boolean keepChasing(boolean alive,int chase,MobBehaviour.Prey prey,PathfinderMob hunter) {
        return keepChasing(alive,chase,prey,hunter,false);
    }
    /** As above, plus ABUNDANCE 2.1: a Prey the Picky hunter now {@code refused} (it has just eaten one) is let go. */
    public static boolean keepChasing(boolean alive,int chase,MobBehaviour.Prey prey,PathfinderMob hunter,boolean refused) {
        return alive&&chase<CHASE_MOST&&(prey==null||!refused&&prey.takeableBy(hunter));
    }
    /** What a meal of it feeds, pure: a Prey says so itself, anything else caught is a fish. (The goal itself feeds by
     *  the item it holds, {@link OtterPrey#worth}; this stays for other hunters and the tests.) */
    public static float takeWorth(Object quarry) {
        return quarry instanceof MobBehaviour.Prey prey?prey.worth():FISH_WORTH;
    }
    /** What a fish is worth (R365), and how many shell-bit particles one crunch of a Prey's hooks throws. */
    public static final float FISH_WORTH=.34F;
    public static final int BITS_PER_CRUNCH=3;
    /** The hunter's callback when the meal is swallowed: the item it was and what it was worth. */
    @FunctionalInterface public interface Took {
        void ate(ItemStack meal,float worth);
    }

    /** WHICH FISH A HUNTER WILL RUN DOWN, as a seam other work can narrow or widen without touching this goal.
     *
     *  By default every live fish in the water is fair game, vanilla's and this mod's alike, because an otter is not
     *  particular. A requirement that gives a fish a stage an otter should treat differently -- fry on a redd in river
     *  gravel, a salmon spent on its run, a fish some other animal is holding -- installs a predicate here from its own
     *  content class, and every animal on this goal answers it at once. Composed rather than replaced, with
     *  {@link java.util.function.BiPredicate#and}, so two such requirements do not overwrite one another. */
    public static java.util.function.BiPredicate<PathfinderMob,AbstractFish> QUARRY=(hunter,fish)->true;
    /** Narrows {@link #QUARRY}: the fish must ALSO pass this. What a new stage of fish calls to join the seam. */
    public static void alsoRequire(java.util.function.BiPredicate<PathfinderMob,AbstractFish> rule) {
        QUARRY=QUARRY.and(rule);
    }
}
