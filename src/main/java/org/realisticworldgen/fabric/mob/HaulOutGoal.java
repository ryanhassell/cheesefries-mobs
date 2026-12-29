package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** R366. Leaves the water and lies on the shore, and goes back in: a seal on a rock, a turtle on the sand, an otter on a
 *  bank, a cormorant on a post.
 *
 *  The animal looks for dry ground it can reach from the water rather than for a spot on land it cannot get to. So the
 *  search runs along the WATERLINE, out from the animal, and takes the first block that has water beside it and air
 *  above it -- which is the definition of a haul-out and also the cheapest way to find one. It stays for a good while,
 *  because an animal that hauls out for four seconds reads as indecisive rather than as resting.
 *
 *  Two things make it look right rather than merely work. It only hauls out in daylight or warmth (given as a test the
 *  caller writes, because a seal and a turtle disagree), and it goes back to the SAME spot when it can, so a shore
 *  acquires the look of a place these animals use. */
public class HaulOutGoal extends Goal {
    private final PathfinderMob mob;
    private final double speed;
    private final int reach,stay,chance;
    private BlockPos spot;
    private int resting,search;
    /** BIRDS-NESTS 2.7 (BN-6): the walk to a jittered point of the spot (not the block centre), and the point. */
    private Spots.Approach approach;
    private Vec3 point;

    public HaulOutGoal(PathfinderMob mob,double speed,int reach,int stay,int chance) {
        this.mob=mob;this.speed=speed;this.reach=reach;this.stay=stay;this.chance=chance;
        setFlags(EnumSet.of(Flag.MOVE,Flag.JUMP));
    }

    /** Whether the conditions are right to come out at all. Overridden by an animal that only hauls out in the sun, or
     *  only by day, or only when the tide is down. */
    protected boolean wantsToHaulOut() {return mob.level().isBrightOutside();}
    /** How long it lies out once settled; an animal may roll its own. */
    protected int stayTicks() {return stay;}
    /** Where the spot is kept between visits (and who is told it): the animal itself by default. An animal whose own kept
     *  place is something else (the river otter's is its slide chute) gives a keeper of its own, or null for none. */
    protected MobBehaviour.Keeps keeper() {return mob instanceof MobBehaviour.Keeps keeps?keeps:null;}

    @Override public boolean canUse() {
        if(!mob.isInWater()||mob.getTarget()!=null||!wantsToHaulOut()) return false;
        if(mob.getRandom().nextInt(chance)!=0) return false;
        var keeps=keeper();
        var level=mob.level();
        var claims=Spots.Claims.of(level);
        long now=level.getGameTime();
        var shore=new ShoreEntry(level,mob.blockPosition());
        // A kept place is an AREA: the animal goes back to the shore it uses, to a free cell of it, not to the same block.
        if(keeps!=null&&keeps.kept()!=null&&keeps.kept().closerThan(mob.blockPosition(),reach*2)) {
            var again=LooseSpots.inArea(claims,LooseSpots.HAUL_OUT,LooseSpots.HAUL_CAPACITY,mob.getUUID(),keeps.kept(),3,mob.getRandom(),
                    shore::landing,now);
            if(again!=null) {spot=again;return true;}
        }
        if(search>0) {search--;return false;}
        search=MobBehaviour.SEARCH_EVERY*2;
        spot=LooseSpots.haulOut(shore,shore::landing,claims,mob.getUUID(),mob.blockPosition(),reach,mob.getRandom(),now);
        if(spot==null) return false;
        if(keeps!=null) keeps.keep(spot);
        return true;
    }
    @Override public boolean canContinueToUse() {
        return spot!=null&&(resting>0||approach!=null&&approach.state()==Spots.State.MOVING
                &&new ShoreEntry(mob.level(),spot).landing(spot));
    }
    @Override public void start() {
        resting=0;
        var shore=new ShoreEntry(mob.level(),spot);
        var target=Spots.jitter(shore,spot,mob.getRandom(),LooseSpots.POINT_R);
        // At a narrow bank the point can be in air while a wall keeps the animal outside arrival range.
        if(!fits(shore,target)) {
            target=Vec3.atBottomCenterOf(spot);
            if(!fits(shore,target)) {leave();return;}
        }
        point=target;
        approach=Spots.approach(mob,point,speed);
    }
    private boolean fits(ShoreEntry shore,Vec3 target) {
        var box=mob.getBoundingBox().move(target.subtract(mob.position()));
        for(var p:BlockPos.betweenClosed(box)) if(!shore.loaded(p)) return false;
        return mob.level().noBlockCollision(mob,box);
    }
    @Override public void tick() {
        if(spot==null) return;
        if(mob.tickCount%20==0) Spots.Claims.of(mob.level()).refresh(spot,LooseSpots.HAUL_OUT,mob.getUUID(),mob.level().getGameTime());
        if(resting==0) {
            var state=approach.tick();
            if(state==Spots.State.MOVING) return;
            if(state==Spots.State.GAVE_UP) {leave();return;}
            mob.getNavigation().stop();
            resting=stayTicks();
        }
        if(--resting<=0) leave();
    }
    /** Lets go of the beach cell (the claim) and ends the stay. */
    private void leave() {
        if(spot!=null) Spots.Claims.of(mob.level()).release(spot,LooseSpots.HAUL_OUT,mob.getUUID());
        // Direct steering on the final stretch survives a navigation stop. Leave a newer order alone.
        var move=mob.getMoveControl();
        if(point!=null&&move.hasWanted()&&move.getSpeedModifier()==speed
                &&move.getWantedX()==point.x&&move.getWantedY()==point.y&&move.getWantedZ()==point.z) move.setWait();
        point=null;
        spot=null;
    }
    @Override public void stop() {
        leave();
        resting=0;approach=null;mob.getNavigation().stop();
    }
    /** Whether the animal is out of the water and settled, which the client reads to draw it lying rather than swimming. */
    public boolean hauledOut() {return resting>0;}
}
