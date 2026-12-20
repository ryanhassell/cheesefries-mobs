package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.List;

/** R333, R349, R335, R366. WORKING A SHOAL INTO A BALL, AND TAKING IT IN TURNS.
 *
 *  R333's first clause is the one that decides whether the animal reads as a family or as four animals that happen to
 *  be near each other: "They drive a shoal into a tight ball and take it in turns." Both halves are behaviour a player
 *  watches from outside:
 *  <ul>
 *  <li>THE BALL IS R349's SHOAL. This goal used to gather any five small water animals it could find in a box and push
 *      each of them toward their average every few ticks, which gave a pod a second, private idea of what a shoal was.
 *      There is now one: a {@link Shoal} is found the way every fish-eater finds it -- from the short list of live
 *      shoals, not by searching the water -- and working it is telling it so ({@link Shoal#hunted}). The shoal balls
 *      itself, spins, and shies from the pod's bodies; the pod does not push fish.</li>
 *  <li>THE TURNS ARE REAL TURNS. Exactly one animal of the pod is making a pass at any moment, chosen by the pod itself
 *      in a fixed order, and the rest hold station round the ball and keep it tight. The one making the pass goes
 *      straight through the ball -- the ball opens round it -- and it is the only one that takes anything:
 *      {@link #PER_PASS} fish, the nearest to its head, which is a tail-slap and a mouthful and not a feeding frenzy.</li>
 *  <li>AND THE YOUNG WATCH, then go. R333's second clause is "teaches its young": a calf takes its turn only
 *      after it has seen {@link #WATCHES} of its mother's -- and its pass is slower and it takes nothing the first time.</li>
 *  </ul>
 *  A ball is drawn to ({@link #DRAW} blocks) from much further than a pod would have found five fish, because R349 asks
 *  for a baitball to draw everything that eats fish, and a pod a hundred blocks off hears one.
 *
 *  <h2>Cheap by construction</h2>
 *  ONE list read of the live shoals every {@link MobBehaviour#SEARCH_EVERY} ticks while there is no ball, no box query
 *  at all, and a pod that has one reads its centre off the shoal. The take is one pass over the ball's fish once a
 *  {@link #PASS}. */
public class BaitBallGoal extends Goal {
    /** How far a pod hears a ball, and how many fish make one worth coming to. */
    public static final double DRAW=96;
    public static final int SHOAL=Shoal.END+2;
    /** How long one animal's pass lasts, and how long a whole ball is worked before the pod moves on. */
    public static final int PASS=50,BALL_TICKS=2400;
    /** How far out the animals that are not passing hold, beyond the ball's rim; how many fish one pass takes, and how
     *  far from its head it can take them. */
    public static final double STATION=4.5,REACH=3.4;
    public static final int PER_PASS=2;
    /** How many of its mother's passes a calf watches before it is given one. */
    public static final int WATCHES=2;

    /** What an animal using this goal has to be able to say about itself and its pod. */
    public interface Pod {
        /** Every animal of this pod within reach, this one included, in a stable order. */
        List<? extends LivingEntity> pod(double radius);
        /** Told when this animal starts and stops a pass, so it can drive its own animation. */
        void passing(boolean passing);
        /** Whether this one is a calf being taught. */
        boolean learner();
        /** Adult this calf follows while cruising, if one is already known. */
        LivingEntity teacher();
        BaitBallGoal baitBallGoal();
    }

    private final PathfinderMob mob;
    private final double speed;
    private Shoal shoal;
    private int search,ticks,joinedAt,nearSince,pass,watched,taken;
    private LivingEntity instructor;
    private boolean practised;

    public BaitBallGoal(PathfinderMob mob,double speed) {
        this.mob=mob;this.speed=speed;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    /** The ball this animal is working, or null. */
    public Shoal shoal() {return shoal;}
    /** Where the ball is, for anything that wants to show it. */
    public net.minecraft.world.phys.Vec3 ball() {return shoal==null?null:shoal.centre();}
    /** Whether this animal is the one making a pass right now. */
    public boolean passing() {return pass>0;}
    /** Fish this animal has taken, all told. */
    public int taken() {return taken;}

    @Override public boolean canUse() {
        if(!mob.isInWater()||!(mob instanceof Pod)) return false;
        if(--search>0) return false;
        search=MobBehaviour.SEARCH_EVERY;
        shoal=Shoal.nearest(mob.level(),mob.getX(),mob.getY(),mob.getZ(),DRAW,SHOAL);
        return shoal!=null;
    }
    @Override public boolean canContinueToUse() {
        return shoal!=null&&!shoal.over()&&shoal.size()>=Shoal.END&&ticks<BALL_TICKS&&mob.isInWater();
    }
    @Override public void start() {
        ticks=pass=watched=0;
        practised=false;
        nearSince=joinedAt=shoal.age();
        instructor=null;
        ((Pod)mob).passing(false);
    }
    @Override public void stop() {
        shoal=null;pass=0;instructor=null;
        ((Pod)mob).passing(false);
        mob.getNavigation().stop();
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    private boolean here(LivingEntity animal) {
        double range=shoal.radius()+STATION+10;
        return animal.isAlive()&&animal.distanceToSqr(shoal.x(),shoal.y(),shoal.z())<=range*range;
    }

    private boolean teaching(LivingEntity adult) {
        if(!(adult instanceof Pod pod)||pod.learner()||!here(adult)) return false;
        var goal=pod.baitBallGoal();
        return goal!=null&&goal.shoal==shoal;
    }

    private void observed(LivingEntity adult,int started) {
        if(watched>=WATCHES||nearSince>started||!here(mob)) return;
        // A young animal may join a hunt before its first flank search. Stay with one teacher
        // for both demonstrations. If it leaves, start over with the next available adult.
        if(!teaching(instructor)) {
            var mother=((Pod)mob).teacher();
            instructor=teaching(mother)?mother:adult;
            watched=0;
        }
        if(instructor==adult) watched++;
    }

    @Override public void tick() {
        ticks++;
        if(shoal==null) return;
        double bx=shoal.x(),by=shoal.y(),bz=shoal.z(),r=shoal.radius();
        double dx=bx-mob.getX(),dz=bz-mob.getZ();
        double far=dx*dx+dz*dz;
        // STILL ON ITS WAY. A pod coming to a ball swims straight at it and only starts working it once it is there;
        // saying so to the shoal before then would ball fish no animal is near yet.
        int elapsed=joinedAt+ticks-1;
        if(!here(mob)) {
            nearSince=elapsed+1;
            if(pass>0) {
                pass=0;
                ((Pod)mob).passing(false);
            }
            mob.getMoveControl().setWantedPosition(bx,by,bz,speed*1.2);
            mob.getLookControl().setLookAt(bx,by,bz);
            return;
        }
        shoal.hunted(mob);
        // WHOSE TURN IT IS. The pod is asked in its own stable order and the turn walks down it, so each animal makes
        // a pass and stands off again while the next one goes. A calf waits for two demonstrations.
        var pod=((Pod)mob).pod(DRAW/4);
        if(pod.isEmpty()) return;
        int index=pod.indexOf(mob);
        if(index<0) return;
        // Align even a late arrival to the shoal's clock. Starting midway through a slot would overlap
        // the next animal's pass. A calf learns only at the end of a real adult pass below.
        boolean learner=((Pod)mob).learner();
        if(elapsed%PASS==0&&(elapsed/PASS)%pod.size()==index&&pass<=0&&(!learner||watched>=WATCHES)) {
            pass=PASS;
            ((Pod)mob).passing(true);
        }
        if(pass>0) {
            // THE PASS. Straight through the ball and out the far side, which is why it is a pass and not a hover.
            double length=Math.sqrt(far+(by-mob.getY())*(by-mob.getY()));
            double ax=bx,ay=by,az=bz;
            if(length>.01) {ax+=dx/length*r*2;ay+=(by-mob.getY())/length*r*2;az+=dz/length*r*2;}
            mob.getMoveControl().setWantedPosition(ax,ay,az,speed*(learner?.8:1.25));
            mob.getLookControl().setLookAt(bx,by,bz);
            if(--pass<=0) {
                ((Pod)mob).passing(false);
                if(!learner) {
                    for(var member:pod) {
                        if(!(member instanceof Pod calf)||!calf.learner()) continue;
                        var lesson=calf.baitBallGoal();
                        if(lesson!=null&&lesson.shoal==shoal) lesson.observed(mob,elapsed-PASS+1);
                    }
                }
                // Only the first calf pass is for practice. Later turns can take fish.
                if(learner&&!practised) practised=true;
                else {
                    var look=mob.getLookAngle();
                    double head=mob.getBbWidth()*.6;
                    taken+=shoal.take(mob,mob.getX()+look.x*head,mob.getY()+mob.getBbHeight()*.5,mob.getZ()+look.z*head,
                            REACH+r,PER_PASS);
                }
            }
            return;
        }
        // STANDING OFF. The rest of the pod holds a ring outside the ball and faces in, which is what keeps the ball a
        // ball: the station is taken from the animal's own place in the pod, so they spread instead of stacking, and it
        // is a little DEEPER than the ball, because a pod works a ball from under it and pins it against the surface.
        double around=index/(double)pod.size()*Math.PI*2+ticks*.006;
        double ring=r+STATION;
        mob.getMoveControl().setWantedPosition(bx+Math.cos(around)*ring,by-1.5+Math.sin(around*1.7),bz+Math.sin(around)*ring,speed*.7);
        mob.getLookControl().setLookAt(bx,by,bz);
    }
}
