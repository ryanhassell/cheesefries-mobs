package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/** R433. WHAT PREY DOES ABOUT A THREAT IT HAS NOTICED: watch it, freeze, bunch up with its own kind, and run -- each at
 *  the distance and in the order the species does, from what its {@link Mind} knows.
 *
 *  Every fright goal before this ran one response at one fixed distance from a box search: at twelve blocks the animal
 *  ran, at thirteen it grazed on with a player walking straight at it. An animal that has noticed something does a
 *  sequence, and the sequence is what reads as aware:
 *  <ol>
 *  <li>WATCH -- stops, head up, and turns to face it. Most threats end here: a player passing at thirty blocks is
 *      watched, not fled.</li>
 *  <li>FREEZE -- for a small animal that relies on not being seen: goes still, and only bolts when the thing is on top
 *      of it.</li>
 *  <li>BUNCH -- for a herd: closes up on its own kind while it watches, so when it runs it runs as one.</li>
 *  <li>FLEE -- inside its flight distance ({@link Mind#flightFrom}: farther for a predator, farther again for a player
 *      it holds a grudge against, much nearer for one that has fed it), or as soon as it is hurt or its kind raises the
 *      alarm: away, to its own escape terrain where it has one (water for an otter, a crag for an ibex, a trunk for a
 *      squirrel) and simply away where it does not, fast, until the thing is well behind it.</li>
 *  </ol>
 *  An animal that STANDS (a musk ox's ring) or HIDES (a hermit crab's shell) lets its own goal answer a close threat and
 *  uses this one only to watch. Cheap: it re-plans every half second at most, from the mind's last look. */
public final class WaryGoal extends Goal {
    /** Where a species runs to, given where the threat is; null to simply run away. */
    @FunctionalInterface public interface Escape {Vec3 toward(PathfinderMob mob,Vec3 threat);}

    public enum Stage {WATCH,FREEZE,BUNCH,FLEE}
    private final PathfinderMob mob;
    private final Mind mind;
    private final double run;
    private final Escape escape;
    private Stage stage;
    private int replan,fled,goAge;
    private Vec3 to;
    /** BIRDS-NESTS 2.7. The walk it is on (to its bunch slot, or to its escape point): an approach to a POINT, not a
     *  block, so a herd does not end on one block centre. */
    private Spots.Approach go;
    /** How far apart bunched animals stand, in blocks, for a body this wide. */
    static double bunchSpacing(double width) {return width*1.6+.5;}

    public WaryGoal(PathfinderMob mob,Mind mind,double run,Escape escape) {
        this.mob=mob;this.mind=mind;this.run=run;this.escape=escape;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    public Stage stage() {return stage;}

    @Override public boolean canUse() {
        var style=mind.profile.style();
        if(style==Mind.Style.IGNORE||mind.fear()<.4F||mind.threatAt()==null) return false;
        // A stander or a hider answers a CLOSE threat with its own goal; this only watches for it.
        if((style==Mind.Style.STAND||style==Mind.Style.HIDE)&&mind.fear()>=.8F) return false;
        return true;
    }
    @Override public boolean canContinueToUse() {
        if(mind.threatAt()==null) return false;
        var style=mind.profile.style();
        if((style==Mind.Style.STAND||style==Mind.Style.HIDE)&&mind.fear()>=.8F) return false;
        if(stage==Stage.FLEE) {
            // Runs until the thing is well behind it, and never less than two seconds -- an animal that stops a step
            // outside its flight distance turns back round into it.
            double d=mind.threatDistance(mob);
            return fled<40||d<mind.flightFrom(mob,mind.threat())*2.2&&fled<400;
        }
        return mind.fear()>=.3F;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {stage=choose();replan=0;fled=0;to=null;go=null;alarmed(true);}
    @Override public void stop() {
        stage=null;to=null;go=null;mob.getNavigation().stop();alarmed(false);
    }

    /** BUNCH, pure: where one member of a bunching group goes. Not the centroid (which sends every member to one point
     *  and stacks them there) but its own golden-angle slot round the centroid of the whole group, by its rank in UUID
     *  order, pushed off any member standing on it. {@code others} excludes {@code self}. */
    static Vec3 bunchSlot(UUID self,Vec3 selfPosition,List<Spots.Kin> others,double spacing) {
        double x=selfPosition.x,z=selfPosition.z;
        for(var k:others) {x+=k.position().x;z+=k.position().z;}
        int n=others.size()+1;
        return Spots.slot(self,new Vec3(x/n,selfPosition.y,z/n),others,spacing);
    }
    private void headFor(Vec3 point,double speed) {go=Spots.approach(mob,point,speed);goAge=0;go.tick();}
    private void alarmed(boolean alarmed) {
        if(mob instanceof MobBehaviour.Alarmable alarmable) alarmable.setAlarm(alarmed);
    }

    /** Which part of the sequence it is in, from how near the thing is and how afraid it is. */
    private Stage choose() {
        var style=mind.profile.style();
        double d=mind.threatDistance(mob),flight=mind.flightFrom(mob,mind.threat());
        if(stage==Stage.FLEE) return Stage.FLEE;
        boolean close=d<=flight||mind.fear()>=.95F;
        if(style==Mind.Style.FREEZE) return d<=flight*.55||mind.fear()>=.99F&&mind.how()!=Senses.Sense.TOLD?Stage.FLEE:Stage.FREEZE;
        if(close&&style!=Mind.Style.STAND&&style!=Mind.Style.HIDE) return Stage.FLEE;
        if(style==Mind.Style.BUNCH&&mind.profile.company()>0) return Stage.BUNCH;
        return Stage.WATCH;
    }

    /** Still, where it is. A swimmer's control keeps the last point it was sent to after its path is gone, and a whale
     *  watching something went on pushing into the bank it had been heading for; it is told to hold here. */
    private void hold() {
        go=null;
        mob.getNavigation().stop();
        if(mob.isInWater()) mob.getMoveControl().setWantedPosition(mob.getX(),mob.getY(),mob.getZ(),0);
    }
    @Override public void tick() {
        var at=mind.threatAt();
        if(at==null) return;
        if(--replan<=0) {
            var next=choose();
            if(next!=stage) {stage=next;to=null;go=null;}
            replan=10;
        }
        if(go!=null) {go.tick();goAge++;}
        switch(stage) {
            case WATCH -> {
                hold();
                mob.getLookControl().setLookAt(at.x,at.y+1,at.z,30,30);
            }
            case FREEZE -> hold();
            case BUNCH -> {
                mob.getLookControl().setLookAt(at.x,at.y+1,at.z,30,30);
                if(replan==10) {
                    var others=new ArrayList<Spots.Kin>();
                    for(var e:mob.level().getEntities(mob,mob.getBoundingBox().inflate(mind.profile.company()*1.5),
                            e->e instanceof LivingEntity other&&MobBehaviour.sameKind(mob,other)&&e.isAlive())) others.add(new Spots.Kin(e.getUUID(),e.position()));
                    if(!others.isEmpty()) {
                        var slot=bunchSlot(mob.getUUID(),mob.position(),others,bunchSpacing(mob.getBbWidth()));
                        if(Math.hypot(slot.x-mob.getX(),slot.z-mob.getZ())>.7) headFor(slot,run*.7);
                        else {go=null;mob.getNavigation().stop();}
                    }
                }
            }
            case FLEE -> {
                fled++;
                // Re-plans when it has arrived, when its path ended short of the point, and every so often.
                boolean over=go==null||to==null||go.state()!=Spots.State.MOVING
                        ||goAge>10&&mob.getNavigation().isDone()&&mob.position().distanceToSqr(to.x,mob.getY(),to.z)>Spots.NEAR*Spots.NEAR;
                if(to==null||over||replan==10&&fled%20==0) {
                    // Its own shelter first, if it remembers one near and the way to it is not past the thing -- a
                    // holt, a burrow, a den -- then its species' escape; never a way out that ends in a fall it would
                    // not survive, or in lava (Safety).
                    Vec3 next=null;
                    var home=mind.shelter();
                    if(home!=null&&home.closerThan(mob.blockPosition(),20)) {
                        var h=Vec3.atBottomCenterOf(home);
                        if(h.distanceTo(at)>mob.position().distanceTo(at)) next=h;
                    }
                    if(next==null&&escape!=null) next=escape.toward(mob,at);
                    if(next!=null&&Safety.lethal(mob,next)) next=null;
                    if(next==null&&!mob.isInWater()) next=LandRandomPos.getPosAway(mob,16,7,at);
                    if(next!=null&&Safety.lethal(mob,next)) next=null;
                    if(next==null) next=DefaultRandomPos.getPosAway(mob,12,7,at);
                    if(next!=null&&!mob.isInWater()&&Safety.lethal(mob,next)) next=null;
                    if(next!=null) {to=next;headFor(next,run);}
                }
            }
        }
    }
}
