package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

/** R311, R366. PICKING UP MEAT OFF THE GROUND AND EATING IT.
 *
 *  The whole behaviour, in the order a player watching a wolf would read it:
 *  <ol>
 *  <li>it COMES to a piece of meat lying on the ground -- from its own nose;</li>
 *  <li>it PICKS THE PIECE UP: one item off the stack, held in the main hand, where a player can see it in its mouth
 *      (the wolf's and the bear's layers, the fox's own). "have the wolves or any hunting animal
 *      have the raw meat in its mouth and eating it";</li>
 *  <li>it EATS it where it stands, over {@link Meat#EAT_TICKS} ticks, chewing with the sound and the crumbs
 *      ({@link Meat#chew});</li>
 *  <li>and back for another until it has had a {@link #MEAL}, then it WALKS OFF ({@link #LEAVE}) and is sated for
 *      {@link #SATED} ticks -- which is what hands whatever is left to the next thing down the order.</li>
 *  </ol>
 *  A piece still in the mouth when something else calls the animal away goes down in one: never dropped for free.
 *
 *  THE ORDER, and no more of it than falls out ({@link Meat#outranked}): a bear or a wolf standing over a piece moves
 *  anything lower off it. There is no waiting for a hide, no turns and no phases -- there is no body, only a piece of
 *  meat on the grass, and whoever is standing on it has it.
 *
 *  WHOSE IT IS: every piece is asked {@link Meat#takeable} -- vanilla's own pick-up delay, and never one a player who
 *  dropped it is standing over. A wolf does not rob you.
 *
 *  Written once, here, for every walking animal that eats meat off the ground: vanilla's wolf and fox (through their
 *  mixins, R335) and this mod's brown bear. *
 *  CHEAP: a counter, the animal's own gate, the index's one-read "is there any meat in this level" ({@link Meat#any}),
 *  and only then the nearest piece, every {@link #LOOK_EVERY} ticks. No block is read and no box of the world is
 *  searched. At the meat, who else is there -- the one entity query in this goal -- is asked every {@link #ORDER_EVERY}
 *  ticks, and again at the moment the piece is picked up, so a bear that walked up since the last look is never taken
 *  from in front of. Both are countdowns kept by the goal, never {@code tickCount % n}: a mob's goals are asked on
 *  alternate ticks chosen by its id, and a modulus test on the wrong parity never comes true (R433). */
public class ScavengeGoal extends Goal {
    /** How often an animal not already at meat asks whether there is any. */
    public static final int LOOK_EVERY=60;
    /** Mouthfuls in a meal, and how long a fed animal leaves meat alone. */
    public static final int MEAL=4,SATED=12000;
    /** How far off it stands while something bigger has the piece, and how close it has to be to take it (plus half its
     *  own width, so a bear reaches from further off than a fox). */
    public static final double WAIT=6.5,AT=1.8;
    /** How long it will give way, or walk at meat it cannot reach, before it goes back to its day. */
    public static final int PATIENCE=900;
    /** Ticks between looks at who else is at the meat. */
    public static final int ORDER_EVERY=10;
    /** The reach and the stoop over the piece before it comes off the ground, in ticks. */
    public static final int PICK_UP=14;
    /** HOW FAR A FED ANIMAL WALKS OFF, and how long it is given to get there. A wolf that has had its meal and stands
     *  where it ate hands the rest to nobody: in the world smoke's order scene the bear and both wolves finished by
     *  tick 542 and stayed put, and the fox spent the remaining thousand ticks giving way to them beside four pieces
     *  of beef it never got. Walking off is the whole of what makes the pecking order a queue rather than a wall. */
    public static final double LEAVE=9;
    public static final int LEAVE_TICKS=120;

    private final PathfinderMob mob;
    private final double speed;
    private final int reach;
    private final boolean bolts;
    private final BooleanSupplier willing;
    private final Runnable fed;
    private ItemEntity meat;
    private BlockPos spot;
    private ItemStack piece=ItemStack.EMPTY;
    /** The stack placed by this goal, or null when something else was already in the mouth. */
    private ItemStack displayed;
    private boolean held;
    private net.minecraft.world.phys.Vec3 leaveTo;
    private int look,timer,meal,patience,askOrder;
    private long satedUntil;
    private boolean waiting,outranked;

    /** @param reach how far the animal's own nose finds meat.
     *  @param bolts whether it bolts a piece: a wolf or a bear gets a joint down in one go, a fox (false) worries at it
     *               and takes twice as long. (It was whether the animal could open a hide, when there were carcasses.)
     *  @param willing the animal's own gate -- hungry, not tame, not denned -- asked before anything else.
     *  @param fed told on every mouthful eaten, for an animal that puts on condition. */
    public ScavengeGoal(PathfinderMob mob,double speed,int reach,boolean bolts,BooleanSupplier willing,Runnable fed) {
        this.mob=mob;this.speed=speed;this.reach=reach;this.bolts=bolts;this.willing=willing;this.fed=fed;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(--look>0) return false;
        look=LOOK_EVERY+mob.getRandom().nextInt(20);
        if(mob.getTarget()!=null||!willing.getAsBoolean()) return false;
        if(!(mob.level() instanceof ServerLevel level)) return false;
        if(level.getGameTime()<satedUntil||!Meat.any(level)) return false;
        meat=Meat.nearest(level,mob.blockPosition(),reach,m->Meat.takeable(m)&&Meat.onLand(m));
        return meat!=null;
    }
    @Override public boolean canContinueToUse() {
        if(!mob.isAlive()) return false;
        if(leaveTo!=null) return patience>0&&mob.getTarget()==null;
        return patience>0&&meal<MEAL&&mob.getTarget()==null
                &&(held?hasPiece():meat!=null&&willing.getAsBoolean());
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void start() {
        meal=0;patience=PATIENCE;waiting=false;outranked=false;askOrder=0;timer=PICK_UP;
        piece=ItemStack.EMPTY;displayed=null;held=false;leaveTo=null;
        spot=meat.blockPosition();
        mob.getNavigation().moveTo(meat.getX(),meat.getY(),meat.getZ(),speed);
        if(mob instanceof MobBehaviour.Busy busy) busy.setDoing(MobBehaviour.Doing.SCAVENGE);
    }
    @Override public void stop() {
        swallow();
        if(meal>0) satedUntil=mob.level().getGameTime()+SATED;
        meat=null;spot=null;waiting=false;piece=ItemStack.EMPTY;held=false;leaveTo=null;
        mob.getNavigation().stop();
        if(mob instanceof MobBehaviour.Busy busy) {busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);}
    }
    private boolean hasPiece() {
        return displayed==null||mob.getMainHandItem()==displayed&&ItemStack.matches(displayed,piece);
    }
    /** On interruption only the original, still held mouthful goes down. */
    private boolean swallow() {
        if(!held) return false;
        held=false;
        boolean eaten=mob.isAlive()&&hasPiece();
        if(eaten) {
            if(displayed!=null) mob.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
            Meat.swallowed(mob,piece);
        }
        displayed=null;
        piece=ItemStack.EMPTY;
        return eaten;
    }

    @Override public void tick() {
        if(!(mob.level() instanceof ServerLevel level)||!canContinueToUse()) return;
        patience--;
        if(leaveTo!=null) {away();return;}
        if(held) {eating(level);return;}
        toTheMeat(level);
    }

    /** Walking to the piece, giving way while something bigger has it, and the stoop that picks it up. */
    private void toTheMeat(ServerLevel level) {
        if(meat==null) return;
        // Eaten, taken, merged or despawned: the next piece of the same kill, if there is one where it lay.
        if(meat.level()!=level||!Meat.takeable(meat)) {
            meat=Meat.at(level,spot);
            if(meat==null) return;
            timer=PICK_UP;
            askOrder=0;
        }
        spot=meat.blockPosition();
        var centre=meat.position();
        double d=mob.distanceToSqr(centre);
        mob.getLookControl().setLookAt(centre.x,centre.y+.2,centre.z);
        // THE ORDER. Something bigger standing on it: hold off a few blocks, facing it.
        if(--askOrder<=0) {askOrder=ORDER_EVERY;outranked=Meat.outranked(level,spot,mob);}
        if(outranked) {
            waiting=true;timer=PICK_UP;
            if(d<WAIT*WAIT*.6) {
                var away=mob.position().subtract(centre).normalize().scale(WAIT);
                if(mob.getNavigation().isDone()) mob.getNavigation().moveTo(centre.x+away.x,mob.getY(),centre.z+away.z,speed*.8);
            } else if(d>WAIT*WAIT*1.8&&mob.getNavigation().isDone()) {
                mob.getNavigation().moveTo(centre.x,centre.y,centre.z,speed);
            } else if(d<=WAIT*WAIT*1.8) mob.getNavigation().stop();
            if(mob instanceof MobBehaviour.Busy busy) busy.setDoingPhase(0);
            return;
        }
        waiting=false;
        // Close enough to reach is measured from where the animal stands, so a big one reaches from further off: a
        // bear's path can end a body-width short of a piece a wolf walks right up to.
        double reachTo=AT+mob.getBbWidth()*.5;
        if(d>reachTo*reachTo) {
            timer=PICK_UP;
            if(mob.getNavigation().isDone()) mob.getNavigation().moveTo(centre.x,centre.y,centre.z,speed);
            return;
        }
        // AT IT: head down over the piece, and then it comes off the ground.
        mob.getNavigation().stop();
        patience=PATIENCE;
        if(mob instanceof MobBehaviour.Busy busy) busy.setDoingPhase(1-timer/(float)PICK_UP);
        if(--timer>0) return;
        timer=PICK_UP;
        // Asked again at the pick-up itself: something bigger may have walked up since the last look.
        if(Meat.outranked(level,spot,mob)) {outranked=true;askOrder=ORDER_EVERY;return;}
        var took=Meat.take(meat,mob);
        if(took.isEmpty()) {meat=Meat.at(level,spot);return;}
        piece=took;
        mob.playSound(net.minecraft.sounds.SoundEvents.ITEM_PICKUP,.5F,.9F+mob.getRandom().nextFloat()*.2F);
        // IN THE MOUTH, where a player can see it -- unless the mouth is full already (a fox with a berry), when it
        // goes straight down.
        boolean mouthFree=mob.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty();
        if(mouthFree) {
            displayed=piece.copy();
            mob.setItemSlot(EquipmentSlot.MAINHAND,displayed);
        }
        held=true;
        timer=bolts?Meat.EAT_TICKS:Meat.EAT_TICKS*2;
    }

    /** Eating the piece it is holding: head down over it, chewing with the sound and the crumbs, and then it is gone. */
    private void eating(ServerLevel level) {
        mob.getNavigation().stop();
        var look=mob.getLookAngle();
        mob.getLookControl().setLookAt(mob.getX()+look.x*1.5,mob.getY(),mob.getZ()+look.z*1.5);
        if(mob instanceof MobBehaviour.Busy busy) busy.setDoingPhase(.5F+.5F*(float)Math.sin(timer*.6));
        if(timer%15==0) Meat.chew(level,mob,piece);
        if(--timer>0) return;
        if(!swallow()) return;
        meal++;
        mob.heal(1);
        if(fed!=null) fed.run();
        if(meal>=MEAL) {leave();return;}
        // Back for the next piece of the same kill, if there is one where the last lay.
        meat=Meat.at(level,spot);
        timer=PICK_UP;
        if(meat!=null) mob.getNavigation().moveTo(meat.getX(),meat.getY(),meat.getZ(),speed);
    }

    /** OFF THE MEAT, FED: it walks {@link #LEAVE} blocks clear of where it ate and then goes back to its day, which
     *  is what hands the rest to the next thing down the order. */
    private void leave() {
        meat=null;
        if(mob instanceof MobBehaviour.Busy busy) busy.setDoingPhase(0);
        if(spot==null) {leaveTo=null;return;}
        var from=net.minecraft.world.phys.Vec3.atBottomCenterOf(spot);
        var off=mob.position().subtract(from);
        double angle=Math.hypot(off.x,off.z)<1e-3?mob.getRandom().nextDouble()*Math.PI*2:Math.atan2(off.z,off.x);
        leaveTo=new net.minecraft.world.phys.Vec3(from.x+Math.cos(angle)*LEAVE,mob.getY(),from.z+Math.sin(angle)*LEAVE);
        timer=LEAVE_TICKS;
        mob.getNavigation().moveTo(leaveTo.x,leaveTo.y,leaveTo.z,speed*.9);
    }
    private void away() {
        if(mob instanceof MobBehaviour.Busy busy) busy.setDoingPhase(0);
        boolean there=mob.distanceToSqr(leaveTo.x,mob.getY(),leaveTo.z)<4
                ||spot!=null&&mob.distanceToSqr(net.minecraft.world.phys.Vec3.atBottomCenterOf(spot))>LEAVE*LEAVE;
        if(--timer>0&&!there&&!mob.getNavigation().isDone()) return;
        leaveTo=null;
    }

    /** Whether it is standing off rather than eating, for a model and a test. */
    public boolean waiting() {return meat!=null&&waiting;}
    /** Whether it has a piece of meat in its mouth. */
    public boolean carrying() {return held;}
    /** Where the meat it is working is, or null. */
    public BlockPos at() {return meat==null?null:spot;}
}
