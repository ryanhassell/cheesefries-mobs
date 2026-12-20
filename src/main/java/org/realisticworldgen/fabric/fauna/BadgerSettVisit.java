package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Sett;
import org.realisticworldgen.fabric.mob.Spots;

/** One trip after the night's last meal. Reserve a resting patch, never the
 * entrance a frightened clan member may need. No new sett search. */
final class BadgerSettVisit {
    static final int RANGE=12,WALK_LIMIT=140;
    enum Step {WALK,GROOM,END}
    final Sett.Mouth mouth;
    final BlockPos patch;
    final Vec3 target;
    private int walked,groomed;

    private BadgerSettVisit(Sett.Mouth mouth,BlockPos patch) {
        this.mouth=mouth;
        this.patch=patch;
        this.target=Vec3.atBottomCenterOf(patch);
    }

    static boolean calm(float fear,Mind.Need need) {
        return fear<.25F&&need!=Mind.Need.SAFETY&&need!=Mind.Need.THIRST&&need!=Mind.Need.REST;
    }

    static BadgerSettVisit choose(Sett.Site site,Sett.Ground ground,Vec3 feet,Spots.Claims claims,UUID who,long now) {
        if(site==null)return null;
        BadgerSettVisit best=null;
        double distance=RANGE*RANGE;
        for(var entrance:site.mouths()) {
            for(var side:Direction.Plane.HORIZONTAL) {
                var spot=entrance.cell().relative(side);
                if(site.at(spot)!=null||Math.abs(spot.getY()-feet.y)>2)continue;
                double d=feet.distanceToSqr(Vec3.atBottomCenterOf(spot));
                if(d>distance||!claims.free(spot,LooseSpots.BED,who,1,now))continue;
                var candidate=new BadgerSettVisit(entrance,spot);
                if(!candidate.open(site,ground))continue;
                best=candidate;
                distance=d;
            }
        }
        return best!=null&&claims.claim(best.patch,LooseSpots.BED,who,1,now)?best:null;
    }

    private boolean open(Sett.Site site,Sett.Ground ground) {
        var floor=patch.below();
        if(site==null||!site.mouths().contains(mouth)||site.at(patch)!=null)return false;
        if(!ground.loaded(mouth.solid())||!ground.loaded(mouth.cell())||!ground.loaded(patch))return false;
        if(!ground.earth(mouth.solid())||!ground.passable(mouth.cell())||!ground.passable(patch.above()))return false;
        if(!ground.earth(floor)||ground.water(floor)||ground.topY(floor)!=patch.getY())return false;
        // The long nose and the tail both extend past the collision box.
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++) {
            var edge=patch.offset(x,0,z);
            if(!ground.loaded(edge)||!ground.passable(edge))return false;
        }
        return true;
    }

    boolean keep(Sett.Site site,Sett.Ground ground,Spots.Claims claims,UUID who,long now) {
        return open(site,ground)&&claims.refresh(patch,LooseSpots.BED,who,now);
    }

    void release(Spots.Claims claims,UUID who) {claims.release(patch,LooseSpots.BED,who);}

    /** The ordinary approach accepts a one-block height difference. Do not
     * sit on a lower ledge or try to continue grooming after being pushed. */
    Step advance(Spots.State approach,Vec3 feet,boolean settled) {
        if(approach==Spots.State.GAVE_UP||groomed>=Badger.SETT_GROOM_TICKS)return Step.END;
        if(approach==Spots.State.MOVING)return ++walked<WALK_LIMIT?Step.WALK:Step.END;
        if(Math.abs(feet.y-target.y)>.04||feet.distanceToSqr(target)>.35*.35)return Step.END;
        if(!settled)return groomed==0&&++walked<WALK_LIMIT?Step.WALK:Step.END;
        groomed++;
        return Step.GROOM;
    }

    float phase() {return (groomed-1)/(float)Badger.SETT_GROOM_TICKS;}
}
