package org.realisticworldgen.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.FallenTreeFeature;
import org.realisticworldgen.fabric.fauna.HollowLogs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FallenTreeFeature.class)
abstract class FallenLogMixin {
    // Vanilla advances the cursor once for each block, leaving it just past the last log.
    // This hook skips stumps, failed placements and all standing trees.
    @Inject(method="placeFallenLog",at=@At("RETURN"))
    private void cheesefries$hollow(WorldGenLevel level,RandomSource random,int length,
            BlockPos.MutableBlockPos end,Direction along,CallbackInfo ci) {
        HollowLogs.decorate(level,end.relative(along,-length),along,length);
    }
}
