package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** SF-19. Rise beside a floating leaf, reach twice at its edge and lower the neck between bites. */
record TurtleLilyPad(BlockPos pool,Direction facing) {
    static final int PERIOD=18,DURATION=2*PERIOD;

    static boolean calm(PaintedTurtle.Work work,int hurt,float fear,long slide,long dive) {
        return (work==PaintedTurtle.Work.IDLE||work==PaintedTurtle.Work.FORAGE)
                &&hurt==0&&fear<.8F&&slide<0&&dive<0;
    }

    /** One neighbour at the existing nibble decision. No path or search around the shore. */
    static TurtleLilyPad ahead(LevelReader level,Vec3 feet,float yaw,Vec3 velocity) {
        var site=new TurtleLilyPad(BlockPos.containing(feet),Direction.fromYRot(yaw));
        return site.inReach(feet,velocity)&&site.intact(level)?site:null;
    }

    private static boolean water(LevelReader level,BlockPos cell) {
        var state=level.getBlockState(cell);
        return state.is(Blocks.WATER)&&state.getFluidState().isSource();
    }

    boolean intact(LevelReader level) {
        var under=pool.relative(facing);
        return level.hasChunkAt(under)&&level.getBlockState(under.above()).is(Blocks.LILY_PAD)
                &&level.hasChunkAt(pool)&&level.getBlockState(pool.above()).isAir()
                &&water(level,under)&&water(level,pool);
    }

    /** The entire .6-wide shell stays inside this one clear column. A shove breaks contact. */
    boolean inReach(Vec3 feet,Vec3 velocity) {
        return Math.abs(feet.x-pool.getX()-.5)<=.19&&Math.abs(feet.z-pool.getZ()-.5)<=.19
                &&feet.y>=pool.getY()&&feet.y<=pool.getY()+.84&&velocity.lengthSqr()<=.14*.14;
    }

    float turn(float yaw) {return Mth.approachDegrees(yaw,facing.toYRot(),6F);}

    boolean ready(Vec3 feet,float yaw) {
        return Math.abs(Mth.wrapDegrees(yaw-facing.toYRot()))<=5F
                &&feet.distanceToSqr(target(false))<=.03*.03;
    }

    boolean atRim(Vec3 feet) {
        return feet.distanceToSqr(target(false))<=.11*.11;
    }

    static boolean reaching(int tick) {return tick>=0&&tick<DURATION&&tick%PERIOD<9;}

    /** The swimming rig extends the nose from .66 to .71 blocks. Stop just short of
     *  the rim with the neck drawn in and let that stretch carry the nose to the leaf. */
    private Vec3 target(boolean reach) {
        double back=reach?.13:.15;
        return new Vec3(pool.getX()+.5-facing.getStepX()*back,pool.getY()+(reach?.75:.675),
                pool.getZ()+.5-facing.getStepZ()*back);
    }

    Vec3 paddle(Vec3 feet,Vec3 velocity,boolean reach) {
        var target=target(reach);
        // Paddle adds .004 before movement and travel subtracts it after drag.
        return new Vec3(step(target.x-feet.x,velocity.x),step(target.y-feet.y,velocity.y+.004)-.004,
                step(target.z-feet.z,velocity.z));
    }

    private static double step(double gap,double velocity) {
        double eased=Math.clamp(velocity*.28+gap*.24,-.045,.045);
        return Math.clamp(eased,Math.min(0,gap),Math.max(0,gap));
    }
}
