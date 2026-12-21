package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** SF-8. One warning towards the hand, then a turn back to the sand. No pursuit or contact. */
record BluegillFeint(Vec3 home,Vec3 tip,BlockPos lo,BlockPos hi) {
    static final int TICKS=2*Bluegill.LUNGE_TICKS;
    private static final double SPEED=.22;

    /** Keep vanilla panic (0) and the food snap (1) above nesting. Without a nest, avoidance
     *  still precedes vanilla random swimming (4). Reuse the vanilla goal and its predicate. */
    static void order(GoalSelector goals,Goal nest,Goal avoid) {
        if(avoid!=null) {
            goals.removeGoal(avoid);
            goals.addGoal(3,avoid);
        }
        goals.addGoal(2,nest);
    }

    /** Check the swept footprint once, on the existing player look. Stay in the bottom water
     *  layer even if the hand is above the surface. Never follow the player away from this spot. */
    static BluegillFeint plan(LevelReader level,Vec3 feet,Vec3 home,Vec3 hand) {
        if(feet.distanceToSqr(home)>.36||feet.y<home.y-.5||feet.y>home.y+.03) return null;
        double dx=hand.x-home.x,dz=hand.z-home.z,d=Math.sqrt(dx*dx+dz*dz);
        if(!(d>.55)) return null;
        double reach=Math.min(.95,d-.3)/d;
        Vec3 tip=home.add(dx*reach,-.1,dz*reach);
        if(feet.distanceToSqr(tip)<.09) return null;
        // The unscaled fish is .4 wide and .35 high. Include the starting offset and both legs.
        var lo=BlockPos.containing(Math.min(feet.x,Math.min(home.x,tip.x))-.21,home.y,
                Math.min(feet.z,Math.min(home.z,tip.z))-.21);
        var hi=BlockPos.containing(Math.max(feet.x,Math.max(home.x,tip.x))+.21,home.y,
                Math.max(feet.z,Math.max(home.z,tip.z))+.21);
        if(!level.hasChunksAt(lo,hi)) return null;
        for(var p:BlockPos.betweenClosed(lo,hi)) {
            var state=level.getBlockState(p);
            if(!state.is(Blocks.WATER)||!state.getFluidState().isSource()) return null;
        }
        return new BluegillFeint(home,tip,lo,hi);
    }

    boolean loaded(LevelReader level) {return level.hasChunksAt(lo,hi);}

    // A passenger's hand may be above the water but the hull can still occupy
    // the last part of a shallow dart. Recheck a moving hull without a new query.
    boolean clearFor(Player player,Vec3 feet) {
        return !(player.getVehicle() instanceof AbstractBoat boat)||clearOf(boat.getBoundingBox(),feet);
    }

    boolean clearOf(AABB hull,Vec3 feet) {
        var lane=new AABB(home,tip).minmax(new AABB(feet,feet)).inflate(.21,0,.21).expandTowards(0,.36,0);
        return !lane.intersects(hull);
    }

    Vec3 velocity(Vec3 feet,int left) {
        if(left<=1||left>TICKS) return Vec3.ZERO;
        Vec3 delta=(left>Bluegill.LUNGE_TICKS?tip:home).subtract(feet);
        double length=delta.length();
        return length<=SPEED?delta:delta.scale(SPEED/length);
    }

    float turn(float yaw,Vec3 feet,int left) {
        var target=left>Bluegill.LUNGE_TICKS+1?tip:home;
        double dx=target.x-feet.x,dz=target.z-feet.z;
        if(dx*dx+dz*dz<.0001) return yaw;
        return Mth.approachDegrees(yaw,(float)(Mth.atan2(dz,dx)*Mth.RAD_TO_DEG)-90,60);
    }
}
