package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.CosmeticDig;
import org.realisticworldgen.fabric.mob.GroundForage;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.WildPrey;

import java.util.EnumSet;

/** MORE FAUNA MF-B8 (design/more-fauna/meerkat.md 5.1 item 4, 6). THE MEERKAT'S FORAGE. While it is hungry (at least {@value #HUNGRY}) and
 *  not sated, in the day, up, and with nothing to fear:
 *  <ol>
 *  <li>EVERY {@value #LOOK_EVERY} TICKS one box query ({@link GroundForage#onLand}) for a lizard's dropped tail, a tailless lizard or a
 *      surfaced earthworm. The prey decides ({@code takeableBy}, through the {@code eats/*} tags); the food web decides too
 *      ({@link #takes}: {@code FoodWeb.allowsFor}, which refuses a kept animal because the meerkat DISCARDS what it takes, and
 *      {@code WildPrey.ok}). It walks to it, sits up, holds it in its forepaws ({@code EAT}, {@value #PECKS} pecks) and takes it.
 *      A lizard or a tail sates it {@value #SATED_LIZARD} ticks, a worm {@value #SATED_WORM}.</li>
 *  <li>OTHERWISE a DIG bout: a claimed ({@code ROOT}), jittered spot within {@value #DIG_REACH} of the warren, head down for
 *      {@value #DIG_MIN} to {@value #DIG_MAX} ticks, the floor block's break particles thrown by {@link CosmeticDig} (a level event,
 *      near a player only). One dig in {@value #FIND_ONE_IN} finds a grub ({@code mind.ate(null,.2)} and a {@value #FIND_EAT}-tick EAT):
 *      the grub is implicit, no item, no entity, no insect.</li>
 *  </ol>
 *  NO BLOCK IS CHANGED, ever: {@code MeerkatBehaviourTests} reads this file and refuses any block-writing call. */
public final class MeerkatForageGoal extends Goal {
    public static final float HUNGRY=.3F;
    public static final int LOOK_EVERY=GroundForage.LOOK_EVERY,PECKS=3,DIG_MIN=60,DIG_MAX=120,DIG_REACH=6,FIND_ONE_IN=3,FIND_EAT=20;
    /** Ticks it is not hungry for after a lizard (or its tail) and after a worm; on top of {@code GroundForage}'s own 200-tick rest. */
    public static final int SATED_LIZARD=1200,SATED_WORM=400;
    /** The share of a meal each is worth to the mind ({@code mind.ate(pos,share)}): a lizard .6, a worm .25. */
    public static final float WORTH_LIZARD=.6F,WORTH_WORM=.25F;

    public enum Phase {NONE,SEEK,EAT,DIG,FIND}

    // ---------------------------------------------------------------- the pure rules

    /** Ticks the meal keeps it from the next: 1200 after a lizard or a tail, 400 after anything else (a worm). */
    public static int satedFor(String preyId) {
        return FoodWeb.LIZARD.equals(preyId)||FoodWeb.LIZARD_TAIL.equals(preyId)?SATED_LIZARD:SATED_WORM;
    }
    public static float worthOf(String preyId) {
        return FoodWeb.LIZARD.equals(preyId)||FoodWeb.LIZARD_TAIL.equals(preyId)?WORTH_LIZARD:WORTH_WORM;
    }
    /** Whether it may look for food now: hungry enough, past its sated clock, and not afraid. THE SATED CLOCK: drop the second test and a
     *  meerkat that has just eaten a tail takes another at once. */
    public static boolean mayLook(float hunger,long now,long satedUntil,float fear) {
        return hunger>=HUNGRY&&now>=satedUntil&&fear<.3F;
    }
    /** One dig in {@value #FIND_ONE_IN} finds something. */
    public static boolean finds(RandomSource random) {return random.nextInt(FIND_ONE_IN)==0;}
    public static int digLength(RandomSource random) {return DIG_MIN+random.nextInt(DIG_MAX-DIG_MIN+1);}

    /** Whether this meerkat may take this prey: the prey agrees (it is tailless, it is in reach of this kind of hunter), the food
     *  web lists it AND it is not a kept animal (a name tag or persistence: the meerkat discards what it takes), and it is wild
     *  ({@link WildPrey#ok}). DROP {@code allowsFor} and a name-tagged lizard is eaten. */
    public static boolean takes(PathfinderMob hunter,Entity prey) {
        if(!(prey instanceof MobBehaviour.Prey edible)||!prey.isAlive()) return false;
        if(!FoodWeb.allowsFor(FoodWeb.id(hunter),prey)) return false;
        if(prey instanceof net.minecraft.world.entity.LivingEntity living&&!WildPrey.ok(living)) return false;
        return edible.takeableBy(hunter);
    }

    // ---------------------------------------------------------------- the goal

    private final Meerkat mob;
    private final GroundForage<Entity> forage=new GroundForage<>(PECKS);
    private Phase phase=Phase.NONE;
    private Spots.Approach approach;
    private CosmeticDig dig;
    private BlockPos spot;
    private int look,eatLeft,gaveUp;
    private boolean lookedOnce;

    public MeerkatForageGoal(Meerkat mob) {
        this.mob=mob;
        look=1+Math.floorMod(mob.getUUID().hashCode(),LOOK_EVERY);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    public Phase phase() {return phase;}
    /** The pose of the head, 0 up to 1 down, for the render contract. */
    public float digPose() {return phase==Phase.DIG&&dig!=null?dig.pose():0F;}
    /** An IDLE animal in motion walks or runs on the client. Only planted paws should scratch or hold food. */
    Meerkat.State pose() {
        if(!canContinueToUse())return Meerkat.State.IDLE;
        return poseFor(phase,mob.peckTicks(0)>=0,digPose()>0);
    }
    static Meerkat.State poseFor(Phase phase,boolean holding,boolean digging) {
        return switch(phase) {
            case EAT,FIND -> Meerkat.State.EAT;
            case DIG -> digging?Meerkat.State.FORAGE:Meerkat.State.IDLE;
            case SEEK -> holding?Meerkat.State.EAT:Meerkat.State.IDLE;
            case NONE -> Meerkat.State.IDLE;
        };
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    private boolean ready() {
        return mob.isAlive()&&!mob.isBaby()&&!mob.alarmed()&&!mob.isPassenger()&&!mob.isInWater()&&mob.sink()<=.05F;
    }
    @Override public boolean canUse() {
        if(!(mob.level() instanceof ServerLevel level)||!ready()) return false;
        if(--look>0) return false;
        look=LOOK_EVERY;
        var mind=mob.mind();
        long now=level.getGameTime();
        if(mind.awake(mob)<.5||!mayLook(mind.hunger(),now,mob.satedUntil(),mind.fear())) return false;
        if(forage.mayLook(now,level.getNearestPlayer(mob,GroundForage.SHY)!=null)) {
            var found=GroundForage.onLand(level,mob);
            found.removeIf(e->!takes(mob,e));
            var prey=forage.nearest(found,e->mob.distanceToSqr(e),now,mob.getRandom(),null);
            if(prey!=null) {
                forage.begin(prey);
                phase=Phase.SEEK;
                return true;
            }
        }
        return startDig(level,now);
    }
    private boolean startDig(ServerLevel level,long now) {
        var home=mob.warrenCentre();
        var from=home!=null?home:mob.blockPosition();
        var env=new Spots.LevelEnv(level);
        spot=Spots.choose(env,Spots.Claims.of(level),LooseSpots.ROOT,LooseSpots.ROOT_CAPACITY,mob.getUUID(),from,DIG_REACH,2,mob.getRandom(),
                c->Meerkat.digCell(level,c),c->-Math.sqrt(c.distSqr(from)),LooseSpots.NEAR_TEMP,now);
        if(spot==null) return false;
        var point=Spots.jitter(env,spot.below(),mob.getRandom(),LooseSpots.POINT_R);
        approach=Spots.approach(mob,new Vec3(point.x,mob.getY(),point.z),.9);
        phase=Phase.DIG;
        dig=null;
        gaveUp=0;
        return true;
    }
    @Override public boolean canContinueToUse() {
        return phase!=Phase.NONE&&ready()&&mob.mind().fear()<.3F;
    }
    @Override public void start() {mob.setDoing(MobBehaviour.Doing.GRAZE);}
    @Override public void stop() {
        if(mob.level() instanceof ServerLevel level&&spot!=null) Spots.Claims.of(level).release(spot,LooseSpots.ROOT,mob.getUUID());
        spot=null;approach=null;dig=null;
        if(forage.busy()) forage.abandon(mob.level().getGameTime(),false);
        mob.sit(false);
        phase=Phase.NONE;
        mob.getNavigation().stop();
        mob.setDoing(MobBehaviour.Doing.IDLE);
    }

    @Override public void tick() {
        if(!(mob.level() instanceof ServerLevel level)||!canContinueToUse()) return;
        long now=level.getGameTime();
        switch(phase) {
            case SEEK -> seek(level,now);
            case EAT -> {
                mob.getNavigation().stop();
                if(--eatLeft<=0) {phase=Phase.NONE;}
            }
            case DIG -> digTick(level,now);
            case FIND -> {
                mob.getNavigation().stop();
                if(--eatLeft<=0) phase=Phase.NONE;
            }
            default -> {}
        }
    }
    private void seek(ServerLevel level,long now) {
        var prey=forage.target();
        if(prey==null||!prey.isAlive()) {phase=Phase.NONE;mob.sit(false);forage.abandon(now,false);return;}
        boolean player=level.getNearestPlayer(mob,GroundForage.SHY)!=null;
        var act=step(now,mob.distanceToSqr(prey),player,()->takes(mob,prey));
        switch(act) {
            case WALK -> {if(mob.getNavigation().isDone()) mob.getNavigation().moveTo(prey,.9);}
            case PECK -> {mob.getNavigation().stop();mob.getLookControl().setLookAt(prey,30,30);}
            case TAKE -> {
                String id=FoodWeb.id(prey);
                if(prey instanceof MobBehaviour.Prey eaten) eaten.taken(mob);
                FoodWeb.ate(FoodWeb.id(mob),id);
                mob.mind().ate(mob.blockPosition(),worthOf(id));
                mob.sated(now+satedFor(id));
                phase=Phase.EAT;
                eatLeft=FIND_EAT;
            }
            case ABORT -> phase=Phase.NONE;
            default -> {}
        }
    }
    GroundForage.Act step(long now,double distanceSqr,boolean player,java.util.function.BooleanSupplier takeable) {
        var act=forage.tick(now,distanceSqr,player,takeable);
        mob.sit(act==GroundForage.Act.PECK);
        return act;
    }
    private void digTick(ServerLevel level,long now) {
        if(!Meerkat.digCell(level,spot)
                ||(dig!=null&&!Spots.arrived(mob.position(),Vec3.atBottomCenterOf(spot),GroundForage.TAKE_REACH))
                ||!Spots.Claims.of(level).refresh(spot,LooseSpots.ROOT,mob.getUUID(),now)) {
            phase=Phase.NONE;
            return;
        }
        if(dig==null) {
            var state=approach==null?Spots.State.ARRIVED:approach.tick();
            if(state==Spots.State.GAVE_UP||++gaveUp>120) {phase=Phase.NONE;return;}
            if(state==Spots.State.ARRIVED) {
                dig=new CosmeticDig(digLength(mob.getRandom()));
                dig.start();
                mob.getNavigation().stop();
            }
            return;
        }
        var floor=spot.below();
        if(!dig.tick(CosmeticDig.stage(level,floor),floor)) {
            if(finds(mob.getRandom())) {
                mob.mind().ate(null,.2F);
                phase=Phase.FIND;
                eatLeft=FIND_EAT;
            } else phase=Phase.NONE;
            dig=null;
        }
    }
}
