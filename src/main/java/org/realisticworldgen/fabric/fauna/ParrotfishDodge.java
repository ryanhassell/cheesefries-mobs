package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.PreyFright;
import org.realisticworldgen.fabric.mob.ReefStrikeGoal;
import org.realisticworldgen.fabric.mob.Tell;

/** PF-W3 / MF-B13. Turn away once on the shark's tell. No tracking after the first sighting. */
record ParrotfishDodge(float heading,int until) {
    static ParrotfishDodge begin(Vec3 fish,Vec3 shark,float yaw,int tick) {
        if(fish.distanceToSqr(shark)>ReefStrikeGoal.REACH*ReefStrikeGoal.REACH)return null;
        var away=fish.subtract(shark);
        return new ParrotfishDodge(away.horizontalDistanceSqr()<.0001?yaw:PelagicFish.bearing(away),tick+Tell.MIN);
    }

    record Step(float yaw,Vec3 motion) {}

    Step step(LevelReader level,AABB body,float yaw,int tick) {
        if(tick>=until||body.getXsize()>.81||body.getYsize()>.51||body.getZsize()>.81)return null;
        float turn=Mth.approachDegrees(yaw,heading,30);
        // Fold out of the grazing pose before accelerating. Never swim back at the shark mid-turn.
        float remaining=Math.abs(Mth.wrapDegrees(heading-turn));
        if(remaining>60)return new Step(turn,Vec3.ZERO);
        double speed=PreyFright.MAX*Math.min(1,(90-remaining)/60);
        var dart=PelagicFish.forward(turn).scale(speed);
        if(clear(level,body.expandTowards(dart)))return new Step(turn,dart);
        // A resting fish may be tucked behind coral. Rise past its lip only in water.
        var lift=new Vec3(0,.128,0);
        return clear(level,body.expandTowards(lift))?new Step(turn,lift):null;
    }

    private static boolean clear(LevelReader level,AABB swept) {
        for(var p:BlockPos.betweenClosed(Mth.floor(swept.minX),Mth.floor(swept.minY),Mth.floor(swept.minZ),
                Mth.floor(swept.maxX),Mth.floor(swept.maxY),Mth.floor(swept.maxZ))) {
            if(!level.hasChunkAt(p))return false;
            var block=level.getBlockState(p);
            if(!block.is(Blocks.WATER)||!block.getFluidState().isSource())return false;
        }
        return true;
    }
}
