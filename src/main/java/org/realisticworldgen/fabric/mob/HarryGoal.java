package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** R333, R319, R366. HARRYING SOMETHING TOO BIG TO KILL, and giving up.
 *
 *  R333 asks for one line -- "they harry a whale (R319)" -- and the word is harry, not hunt. A pod of orcas against a
 *  grown rorqual does not win; it worries the animal for a while, takes nothing, and leaves. That outcome is the
 *  behaviour, and it is the same shape {@link PackHunt} already gave the wolves against a ring of musk oxen: pressure,
 *  a clock, and LEAVE as a real and common ending rather than a failure.
 *
 *  So this goal is written to end badly on purpose:
 *  <ul>
 *  <li>the pod takes station round the quarry and each animal makes a pass in turn, the same turn-taking the baitball
 *      uses, because it is the same pod doing the same thing to something bigger;</li>
 *  <li>each pass costs the quarry a little -- {@link #NIP} -- which on a grown whale's health pool is nothing, and is
 *      meant to be nothing: what a player watching sees is a large animal being bothered and not being brought down;</li>
 *  <li>after {@link #PRESS_TICKS} the pod gives up and the quarry is left alone for {@link #GIVEN_UP} ticks, so it is
 *      not immediately harried again by the same animals;</li>
 *  <li>and a CALF is the exception. A pod will take a calf, which is what actually happens and which is the one route
 *      by which R333's animals make one of R319's whale falls. {@link #calf} is what the caller decides.</li>
 *  </ul>
 *
 *  Cheap: one box query at most every {@link MobBehaviour#SEARCH_EVERY} ticks and only while nothing is being harried,
 *  and a whale is a big target so the box is small ({@link #LOOK}). */
public class HarryGoal extends Goal {
    /** How far a pod notices something worth harrying, how close it presses, and how long it presses for. */
    public static final double LOOK=20,PRESS=3.4,STATION=6.5;
    public static final int PRESS_TICKS=900,GIVEN_UP=2400,PASS=44;
    /** What one pass takes off a grown quarry. Small enough that a pod can press one for the whole of PRESS_TICKS and
     *  leave it alive, which is the outcome this goal exists to produce. */
    public static final float NIP=2.5F;
    /** What one pass takes off a calf, which a pod genuinely does kill. */
    public static final float CALF_BITE=9F;

    private final PathfinderMob mob;
    private final double speed;
    private final BaitBallGoal.Pod pod;
    private final java.util.function.Predicate<LivingEntity> quarryIs;
    private LivingEntity quarry;
    private int search,ticks,pass,rest;
    private double aimX,aimY,aimZ,pace;
    private boolean lost;
    /** R433: when the pod is hungry enough to go after one at all, and what it does with a kill. */
    private java.util.function.BooleanSupplier when=()->true;
    private java.util.function.Consumer<LivingEntity> killed=prey->{};
    /** R433. Only when this is true: a predator hunts when it is hungry, which is what separates it from a turret. */
    public HarryGoal when(java.util.function.BooleanSupplier when) {this.when=when;return this;}
    /** R433. What a kill is to it: a meal. */
    public HarryGoal killed(java.util.function.Consumer<LivingEntity> killed) {this.killed=killed;return this;}

    public HarryGoal(PathfinderMob mob,double speed,BaitBallGoal.Pod pod,
                     java.util.function.Predicate<LivingEntity> quarryIs) {
        this.mob=mob;this.speed=speed;this.pod=pod;this.quarryIs=quarryIs;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    /** What is being harried, for the model and for anything that wants to draw the pressure. */
    public LivingEntity quarry() {return quarry;}
    public boolean passing() {return pass>0;}

    @Override public boolean canUse() {
        if(!mob.isInWater()) return false;
        if(rest>0) {rest--;return false;}
        if(--search>0) return false;
        search=MobBehaviour.SEARCH_EVERY;
        // A POD, NOT A LONE ANIMAL. One orca does not harry a whale, and a goal that let it would show a player the
        // thing R333 is not about.
        if(pod.pod(LOOK).size()<2) return false;
        if(!when.getAsBoolean()) return false;
        // R433: THE WEAK FIRST. Of what is in reach, a calf over a cow and a hurt animal over a whole one, and the
        // nearest only among equals -- which is how a pod picks, and why it is a calf that makes a fall.
        LivingEntity best=null;double bestScore=-1;
        for(var e:mob.level().getEntitiesOfClass(LivingEntity.class,mob.getBoundingBox().inflate(LOOK),l->l.isAlive()&&quarryIs.test(l))) {
            double score=Senses.weakness(e)*3+(1-e.distanceTo(mob)/LOOK);
            if(score>bestScore) {bestScore=score;best=e;}
        }
        quarry=best;
        return quarry!=null;
    }
    @Override public boolean canContinueToUse() {return continues(mob.isInWater());}
    /** MORE FAUNA MF-B11: the quarry is RE-TESTED every tick, so a beluga that reaches water two deep or less (no longer a quarry
     *  for {@code Beluga.harriable}) ends the harry at once and the pod rests {@link #GIVEN_UP}. A whale stays a quarry for as long
     *  as it is alive, so the test changes nothing for it. */
    public boolean continues(boolean inWater) {
        return !lost&&quarry!=null&&quarry.isAlive()&&quarryIs.test(quarry)&&ticks<PRESS_TICKS&&inWater
                &&mob.distanceToSqr(quarry)<LOOK*LOOK*4;
    }
    @Override public void start() {ticks=0;pass=0;lost=false;}

    private void steer(double x,double y,double z,double modifier) {
        aimX=x;aimY=y;aimZ=z;pace=modifier;
        mob.getMoveControl().setWantedPosition(x,y,z,modifier);
    }

    // Navigation.stop alone leaves SwimControl following the previous pass into the refuge.
    private void releaseOrder() {
        var move=mob.getMoveControl();
        if(pace>0&&move.hasWanted()&&move.getSpeedModifier()==pace&&move.getWantedX()==aimX
                &&move.getWantedY()==aimY&&move.getWantedZ()==aimZ)
            move.setWantedPosition(mob.getX(),mob.getY(),mob.getZ(),0);
        pace=0;
    }
    @Override public void stop() {
        // THE GIVING UP IS THE POINT. Written here, at the one place the goal ends, so every way out of it -- the
        // clock, the quarry swimming away, the pod breaking up -- leaves the same rest behind it.
        releaseOrder();
        quarry=null;pass=0;rest=GIVEN_UP;
        mob.getNavigation().stop();
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void tick() {
        // The selector can skip its continuation check between AI ticks. A beluga can reach the shelf
        // on the last tick of a pass. End the order before any steering, bite or kill credit.
        if(!continues(mob.isInWater())) {lost=true;pass=0;releaseOrder();return;}
        var others=pod.pod(LOOK);
        // The last partner may leave between the selector check and a bite.
        if(others.size()<2) {lost=true;pass=0;releaseOrder();return;}
        ticks++;
        int index=Math.max(0,others.indexOf(mob));
        boolean mine=(ticks/PASS)%others.size()==index;
        mob.getLookControl().setLookAt(quarry,30,30);
        if(mine&&pass<=0) pass=PASS;
        if(pass>0) {
            var aim=quarry.position();
            steer(aim.x,aim.y,aim.z,speed*1.5);
            if(--pass<=0&&mob.distanceToSqr(quarry)<PRESS*PRESS) {
                boolean calf=quarry.isBaby();
                quarry.hurt(mob.damageSources().mobAttack(mob),calf?CALF_BITE:NIP);
                if(!quarry.isAlive()) killed.accept(quarry);
            }
            return;
        }
        double around=index/(double)others.size()*Math.PI*2+ticks*.01;
        steer(
                quarry.getX()+Math.cos(around)*STATION,quarry.getY()+Math.sin(around*1.3)*2,
                quarry.getZ()+Math.sin(around)*STATION,speed);
    }
}
