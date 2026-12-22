package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Predicate;

/** R366. Holds a herd together, and closes it into a defensive ring when something comes: musk oxen round their calves,
 *  a band of horses, a pod.
 *
 *  Two behaviours in one goal because they are one behaviour seen at two distances. At rest an animal drifts toward the
 *  herd's middle if it has strayed and away from whichever neighbour it is crowding, which is all a herd is. When
 *  something frightening comes, the young are gathered to the middle and the adults take stations on a circle round
 *  them FACING OUT -- the ring is not a tighter huddle, it is a change of facing, and an animal that only huddles reads
 *  as frightened rather than as defending.
 *
 *  The herd is read every {@link MobBehaviour#SEARCH_EVERY} ticks, not every tick, and only from entities the level
 *  already has loaded in one box. */
public class HerdRingGoal extends Goal {
    private final PathfinderMob mob;
    private final double speed,herdRadius,personal,ringRadius,frightened;
    private final Predicate<Entity> feared;
    private final List<LivingEntity> herd=new ArrayList<>();
    private int look;
    private Entity threat;
    private boolean defenseOnly;

    /** Herds with their own follow goal only need the high priority ring when threatened. */
    public HerdRingGoal defenseOnly() {
        defenseOnly=true;
        return this;
    }

    /** @param herdRadius how far an animal counts its neighbours.
     *  @param personal how close a neighbour has to be before it is crowding.
     *  @param ringRadius how far out from the young the adults stand when the ring forms. */
    public HerdRingGoal(PathfinderMob mob,double speed,double herdRadius,double personal,double ringRadius,
            double frightened,Predicate<Entity> feared) {
        this.mob=mob;this.speed=speed;this.herdRadius=herdRadius;this.personal=personal;
        this.ringRadius=ringRadius;this.frightened=frightened;this.feared=feared;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    private void read() {
        herd.clear();
        for(var entity:mob.level().getEntities(mob,mob.getBoundingBox().inflate(herdRadius),
                e->e instanceof LivingEntity other&&MobBehaviour.sameKind(mob,other)))
            herd.add((LivingEntity)entity);
        threat=MobBehaviour.feared(mob,frightened,feared);
    }

    @Override public boolean canUse() {
        // An interruption empties the cached herd. Let a newly noticed threat break the idle delay,
        // but never trigger an entity search just to find out whether there is a threat.
        if(look>0&&herd.isEmpty()&&threat==null) {
            var mind=Mind.of(mob);
            if(mind!=null&&mind.noticed(mob,frightened,feared)!=null) look=0;
        }
        if(look>0) look--;
        else {look=MobBehaviour.SEARCH_EVERY;read();}
        return !herd.isEmpty()&&(!defenseOnly||threat!=null&&threat.isAlive()
                &&threat.distanceToSqr(mob)<frightened*frightened);
    }
    /** A RING IS HELD UNTIL THE THING GOES, and that is why this is not simply "am I still walking somewhere".
     *
     *  The navigation test alone was a real bug and a subtle one: an animal that had ARRIVED at its station on the
     *  circle had a finished path, so the goal stopped, {@link #stop} cleared its display, and one tick later
     *  {@link #canUse} found the threat again and started over. The ring flickered on and off several times a second
     *  -- which the model reads as the head bobbing, and which a predator asking {@link MobBehaviour.Displays#displaying}
     *  reads as a ring that keeps opening. */
    @Override public boolean canContinueToUse() {
        if(threat!=null&&threat.isAlive()&&threat.distanceToSqr(mob)<frightened*frightened*1.8) return true;
        return !defenseOnly&&!herd.isEmpty()&&!mob.getNavigation().isDone();
    }
    @Override public boolean requiresUpdateEveryTick() {return false;}

    @Override public void start() {look=0;tick();}
    @Override public void tick() {
        // The herd and the threat are re-read WHILE THE GOAL RUNS, on the same clock canUse searches on. A goal that
        // only read the world in canUse never refreshed once it started, so a ring went on facing a wolf that had left
        // and never turned toward one that arrived.
        if(--look<=0) {look=MobBehaviour.SEARCH_EVERY;read();}
        if(herd.isEmpty()) return;
        // The middle of what matters: the young if there are any and something is coming, otherwise the whole herd.
        double cx=0,cz=0;int count=0;
        boolean ring=threat!=null;
        for(var other:herd) {
            if(ring&&!other.isBaby()) continue;
            cx+=other.getX();cz+=other.getZ();count++;
        }
        if(count==0) {for(var other:herd) {cx+=other.getX();cz+=other.getZ();count++;}ring=false;}
        cx/=count;cz/=count;
        if(ring&&!mob.isBaby()) {
            // A station on the circle, kept by the direction this animal already lies in from the middle, so the herd
            // does not all converge on one point of the ring.
            double dx=mob.getX()-cx,dz=mob.getZ()-cz,d=Math.sqrt(dx*dx+dz*dz);
            if(d<.01) {dx=1;dz=0;d=1;}
            mob.getNavigation().moveTo(cx+dx/d*ringRadius,mob.getY(),cz+dz/d*ringRadius,speed);
            if(threat!=null) MobBehaviour.face(mob,threat);
            if(mob instanceof MobBehaviour.Displays displays) displays.setDisplaying(true);
            return;
        }
        if(mob instanceof MobBehaviour.Displays displays) displays.setDisplaying(false);
        // At rest: in toward the herd if it has strayed, out from whoever it is crowding.
        double toX=cx-mob.getX(),toZ=cz-mob.getZ();
        double away=Math.sqrt(toX*toX+toZ*toZ);
        double pushX=0,pushZ=0;
        for(var other:herd) {
            double dx=mob.getX()-other.getX(),dz=mob.getZ()-other.getZ(),d=Math.sqrt(dx*dx+dz*dz);
            if(d<.01||d>personal) continue;
            pushX+=dx/d*(personal-d);pushZ+=dz/d*(personal-d);
        }
        if(away<personal&&pushX==0&&pushZ==0) return;
        double goX=mob.getX()+(away>herdRadius*.5?toX/away*2:0)+pushX;
        double goZ=mob.getZ()+(away>herdRadius*.5?toZ/away*2:0)+pushZ;
        mob.getNavigation().moveTo(goX,mob.getY(),goZ,speed);
    }
    @Override public void stop() {
        herd.clear();threat=null;
        if(mob instanceof MobBehaviour.Displays displays) displays.setDisplaying(false);
    }
}
