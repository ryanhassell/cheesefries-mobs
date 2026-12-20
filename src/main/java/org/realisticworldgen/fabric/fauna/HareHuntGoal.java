package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import org.realisticworldgen.fabric.mob.WildPrey;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

/** MORE FAUNA MF-B6 (snowshoe_hare.md 5.3). THE FOX TAKES A HARE: a plain goal added by one line in {@code PlanetFoxMixin} to the
 *  vanilla fox (and to no other animal that extends it: the fennec has its own diet). Vanilla's {@code STALKABLE_PREY} is a chicken or
 *  a rabbit, so the fox's crouch and pounce never wake for a hare (read with javap: {@code Fox$StalkPreyGoal.canUse} tests that
 *  predicate), but {@code Fox$FoxMeleeAttackGoal} runs down and bites ANY target while the fox is not sitting, asleep, crouched or
 *  face-planted. This goal therefore only CHOOSES the hare and keeps the books; vanilla's melee does the chase and the bite and no
 *  vanilla goal is edited.
 *
 *  <p>Every {@link #SCAN_EVERY} ticks (one box of {@link #BOX}, by the game clock: a goal is asked only on every other tick, so a modulo of
 *  the tick count would never come round for half the foxes) it picks the nearest hare that {@code FoodWeb} lists for the hunter, that is
 *  wild ({@link WildPrey}), and that the fox can pick out: a still hare whose coat matches the ground is seen only inside
 *  {@link CoatCamo#spotRange}. It sets the target and then supervises: a chase lost (the gap growing, or too long) clears the target and
 *  the fox leaves hares alone for {@link #BREAK} ticks; a kill sates it for {@link #SATED_LEAST} to {@link #SATED_MOST} ticks. The
 *  clocks are the goal's own (a fox reloaded from the save starts hungry; the fennec keeps its clock in NBT, a vanilla fox has no
 *  place for one). No flags: it never competes with a vanilla goal. */
public final class HareHuntGoal extends Goal {
    public static final int SCAN_EVERY=20,BOX=16,CHASE_MAX=100,GAP_GROWS=40,BREAK=1200,SATED_LEAST=6000,SATED_MOST=12000;

    private final Mob hunter;
    private final BooleanSupplier able;
    private long nextScan=Long.MIN_VALUE,satedUntil,breakUntil;   // the first look is at once: foxes made at different times fall out of step
    private LivingEntity prey;
    private int age,growing;
    private double lastGap;
    /** Test seam: how many box queries this goal has made. */
    int scans;

    public HareHuntGoal(Mob hunter,BooleanSupplier able) {
        this.hunter=hunter;this.able=able;
        setFlags(EnumSet.noneOf(Goal.Flag.class));
    }

    /** Only the vanilla fox takes the hare; the fennec (a subclass of it) and every other animal never gets the goal. */
    public static boolean huntsHares(EntityType<?> type) {return type==EntityTypes.FOX;}

    /** Whether the hunter can pick a hare out at this distance, pure: moving, or on mismatched ground, it is seen from afar; still and
     *  matched it is seen only close. */
    public static boolean spotted(CoatCamo.Wearer hare,boolean onSnow,boolean moving,double distance) {
        return distance<=CoatCamo.spotRange(hare.coat(),onSnow,moving);
    }
    /** A chase is lost when it has run its course or the gap has been growing for {@link #GAP_GROWS} ticks. */
    public static boolean chaseLost(int age,int growing) {return age>=CHASE_MAX||growing>=GAP_GROWS;}

    @Override public boolean canUse() {
        var level=hunter.level();
        if(level.isClientSide()) return false;
        long now=level.getGameTime();
        if(now<nextScan) return false;
        nextScan=now+SCAN_EVERY;
        if(now<satedUntil||now<breakUntil||hunter.getTarget()!=null||!able.getAsBoolean()) return false;
        scans++;
        var id=FoodWeb.id(hunter);
        LivingEntity best=null;double bestGap=Double.MAX_VALUE;
        for(var candidate:level.getEntitiesOfClass(SnowshoeHare.class,hunter.getBoundingBox().inflate(BOX),LivingEntity::isAlive)) {
            if(!WildPrey.ok(candidate)||!FoodWeb.allowsFor(id,candidate)) continue;
            double gap=hunter.distanceTo(candidate);
            if(!spotted(candidate,candidate.onSnow(),candidate.moving(),gap)||gap>=bestGap) continue;
            best=candidate;bestGap=gap;
        }
        if(best==null) return false;
        prey=best;
        hunter.setTarget(best);
        return true;
    }
    @Override public boolean canContinueToUse() {
        return prey!=null&&hunter.getTarget()==prey&&!prey.isRemoved()&&prey.level()==hunter.level()
                &&WildPrey.ok(prey)&&FoodWeb.allowsFor(FoodWeb.id(hunter),prey);
    }
    @Override public void start() {age=0;growing=0;lastGap=hunter.distanceTo(prey);}
    @Override public void tick() {
        if(prey==null) return;
        if(!prey.isAlive()) {finish(true);return;}
        // Running goals also tick between the selector's continuation checks.
        if(!canContinueToUse()) {stop();return;}
        age++;
        double gap=hunter.distanceTo(prey);
        growing=Math.max(0,growing+(gap>lastGap+.01?1:-1));
        lastGap=gap;
        if(chaseLost(age,growing)) finish(false);
    }
    @Override public void stop() {
        // Vanilla melee follows the fox's target even after this goal has stopped.
        if(prey!=null&&hunter.getTarget()==prey) hunter.setTarget(null);
        prey=null;
    }
    /** CHASE_MAX and GAP_GROWS count tick() calls, and Mob.serverAiStep runs goalSelector.tick() only on alternate game ticks (the other
     *  ticks go through tickRunningGoals(false), which skips goals that do not ask for every tick): without this the chase would last
     *  twice the card's 100 ticks and the gap rule 80. The body is a few arithmetic ops, so every tick stays cheap. */
    @Override public boolean requiresUpdateEveryTick() {return true;}

    /** The end of a chase the goal supervised: a kill (the hare is dead and this hunter hurt it last) sates the hunter; anything else is a
     *  lost chase and the hunter leaves hares alone for a while. */
    private void finish(boolean preyDead) {
        long now=hunter.level().getGameTime();
        var target=prey;
        if(preyDead&&target.getLastHurtByMob()==hunter) {
            satedUntil=now+SATED_LEAST+hunter.getRandom().nextInt(SATED_MOST-SATED_LEAST+1);
            FoodWeb.ate(hunter,target);
        } else breakUntil=now+BREAK;
        if(hunter.getTarget()==target) hunter.setTarget(null);
        prey=null;
    }

    /** Test seams. */
    long satedUntil() {return satedUntil;}
    long breakUntil() {return breakUntil;}
    void sate(long until) {satedUntil=until;}
}
