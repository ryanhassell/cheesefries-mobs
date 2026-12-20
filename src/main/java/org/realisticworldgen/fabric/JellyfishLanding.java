package org.realisticworldgen.fabric;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;

import static org.realisticworldgen.fabric.UpsideDownJellyfish.*;

/** R212. The last three bell contractions can carry a drifting Cassiopea
 * back to a soft patch of lagoon floor. There is no search while at rest. */
record JellyfishLanding(BlockPos bed,Vec3 centre) {
    // Baked bell and arms, including the rocking margin, extend beyond
    // the .5 by .25 collision box during the lifting stroke.
    static final double RADIUS=.38,HEIGHT=.86;
    static final int PULSES=3;

    static boolean due(int remaining,int period) {return remaining==PULSES*period-1;}

    static JellyfishLanding choose(LevelReader sea,Vec3 feet,Vec3 motion,Vec3 bearing,
                                   Predicate<Vec3> occupied) {
        var base=BlockPos.containing(feet);
        var natural=feet.add(motion.x*6,0,motion.z*6).add(bearing.scale(.55));
        JellyfishLanding best=null;
        double score=Double.POSITIVE_INFINITY;
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++) {
            var p=base.offset(x,-1,z);
            if(!sea.hasChunkAt(p))continue;
            // A pulse can lift it just into the second water cell.
            if(sea.getBlockState(p).getFluidState().is(Fluids.WATER))p=p.below();
            var end=Vec3.atBottomCenterOf(p.above());
            var offset=end.subtract(feet);
            if(offset.horizontalDistanceSqr()>1.45*1.45||offset.dot(bearing)<-.45||offset.y< -1.45)continue;
            double cost=end.subtract(natural).horizontalDistanceSqr()+.12*offset.y*offset.y;
            if(cost>=score||occupied.test(end))continue;
            var spot=new JellyfishLanding(p,end);
            if(!spot.clear(sea,feet,motion))continue;
            best=spot;
            score=cost;
        }
        return best;
    }

    boolean clear(LevelReader sea,Vec3 feet,Vec3 motion) {
        if(!(motion.lengthSqr()<=.12*.12)||!(feet.distanceToSqr(centre)<=2.3*2.3)
                ||feet.y<centre.y-.001||!sea.hasChunkAt(bed))return false;
        var floor=sea.getBlockState(bed);
        if(!floor.is(Blocks.MUD)&&!floor.is(Blocks.CLAY)&&!floor.is(Blocks.SAND)
                &&!floor.is(Blocks.RED_SAND)&&!floor.is(BlockTags.SAND))return false;
        // Check the whole descent and a little coast in the current direction.
        var area=new AABB(feet,centre).inflate(RADIUS,0,RADIUS).expandTowards(0,HEIGHT,0)
                .expandTowards(motion.x*4,Math.max(0,motion.y)*4,motion.z*4);
        return water(sea,area);
    }

    static boolean ahead(LevelReader sea,AABB body,double hx,double hz) {
        if(hx*hx+hz*hz<.01)return false;
        // A jelly resting on mud has the lower eighth of its box in
        // the dry block cell above the collision face. Check the water
        // at the rim when lifting off, then the whole submerged box.
        var area=body.expandTowards(hx*1.5,0,hz*1.5);
        if(body.minY-Math.floor(body.minY)>=.875) {
            if(!sea.hasChunksAt(BlockPos.containing(area.minX,area.minY,area.minZ),
                    BlockPos.containing(area.maxX,area.maxY,area.maxZ)))return false;
            var at=BlockPos.containing(body.getCenter().x,body.minY,body.getCenter().z);
            if(sea.getBlockState(at).is(Blocks.MUD))area=area.setMinY(Math.min(Math.ceil(body.minY),body.maxY));
        }
        return water(sea,area);
    }

    private static boolean water(LevelReader sea,AABB area) {
        var low=BlockPos.containing(area.minX,area.minY,area.minZ);
        var high=BlockPos.containing(area.maxX,area.maxY,area.maxZ);
        if(!sea.hasChunksAt(low,high))return false;
        for(var p:BlockPos.betweenClosed(low,high)) {
            var state=sea.getBlockState(p);
            if(!state.getFluidState().is(Fluids.WATER)||!state.getCollisionShape(sea,p).isEmpty())return false;
        }
        return true;
    }

    /** Impulse before flight drag. Allow for the coast after the last
     * pulse, when the stronger resting drag takes over. No snapping. */
    Vec3 push(Vec3 feet,Vec3 motion,int remaining,int period) {
        double interval=DRAG*(1-Math.pow(DRAG,period))/(1-DRAG);
        double tail=Math.pow(DRAG,remaining%period+1);
        double travel=remaining/period*interval+DRAG*(1-tail)/(1-DRAG)+tail*REST_DRAG/(1-REST_DRAG);
        var adjust=centre.subtract(feet).scale(1/travel).subtract(motion).multiply(1,0,1);
        if(adjust.lengthSqr()>THRUST*THRUST)adjust=adjust.normalize().scale(THRUST);
        return adjust.add(0,LIFT*remaining/(PULSES*period),0);
    }
}
