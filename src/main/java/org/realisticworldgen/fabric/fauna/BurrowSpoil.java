package org.realisticworldgen.fabric.fauna;

import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.CosmeticDig;
import org.realisticworldgen.fabric.mob.DigBurrowGoal;
import org.realisticworldgen.fabric.mob.Sett;

/** PT-6. A few chips from the first shallow bed under a working burrow.
 * Read the actual column so the clue also works on old, edited and vanilla terrain. */
record BurrowSpoil(BlockParticleOption chips,Vec3 point) {
    static final int SHALLOW=3;

    static boolean host(BlockState state) {
        // Worldgen includes its rock families in the vanilla base stone tag.
        return state.is(BlockTags.BASE_STONE_OVERWORLD)||state.is(Blocks.CALCITE)
                ||state.is(Blocks.SANDSTONE)||state.is(Blocks.RED_SANDSTONE)||state.is(Blocks.TERRACOTTA);
    }

    /** The caller has verified the opening itself. Never look through water, a void or construction. */
    static BurrowSpoil sample(LevelReader level,BlockPos solid,Direction face) {
        return sample(level,solid,face,SHALLOW);
    }

    /** Count only layers below the solid lip, which the caller has already checked. */
    static BurrowSpoil sample(LevelReader level,BlockPos solid,Direction face,int layers) {
        if(!level.hasChunkAt(solid))return null;
        for(int depth=1;depth<=layers;depth++) {
            var p=solid.below(depth);
            if(p.getY()<level.getMinY())break;
            var state=level.getBlockState(p);
            if(!state.getFluidState().isEmpty()||state.hasBlockEntity())break;
            if(host(state))return new BurrowSpoil(new BlockParticleOption(ParticleTypes.BLOCK,state),
                    BurrowMouth.surfacePoint(solid,face).relative(face,.09));
            if(!state.is(Blocks.DIRT)&&!DigBurrowGoal.earth(state))break;
        }
        return null;
    }

    void scatter(ServerLevel server,int count) {
        server.sendParticles(chips,point.x,point.y,point.z,count,.09,.045,.09,.045);
    }

    static boolean atMouth(LevelReader level,Sett.Site sett,Sett.Mouth mouth,Vec3 feet) {
        if(sett==null||mouth==null||!sett.mouths().contains(mouth)
                ||feet.distanceToSqr(Vec3.atBottomCenterOf(mouth.cell()))>.8*.8
                ||!level.hasChunkAt(mouth.solid())||!level.hasChunkAt(mouth.cell()))return false;
        var wall=level.getBlockState(mouth.solid());
        var cell=level.getBlockState(mouth.cell());
        return DigBurrowGoal.earth(wall)&&!wall.hasBlockEntity()&&wall.getFluidState().isEmpty()
                &&cell.getFluidState().isEmpty()&&cell.getCollisionShape(level,mouth.cell()).isEmpty();
    }

    /** Substitute two strokes of a sett dig. Keep the usual cadence, distance gate and plain-soil fallback. */
    static CosmeticDig.Stage settDig(LevelReader level,Direction face,CosmeticDig.Stage soil,Consumer<BurrowSpoil> chips) {
        return new CosmeticDig.Stage() {
            private int strokes;
            @Override public boolean playerNear() {return soil.playerNear();}
            @Override public void breakParticles(BlockPos at) {
                strokes++;
                if(strokes==2||strokes==5) {
                    var sample=sample(level,at,face);
                    if(sample!=null) {chips.accept(sample);return;}
                }
                soil.breakParticles(at);
            }
        };
    }
}
