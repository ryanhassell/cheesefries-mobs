package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.StripBerriesGoal;

/** The robin feeds at the near face of a fruiting bush, never on top of its thorns. */
public final class RobinBerries {
    private RobinBerries() {}
    public static final int LAST_BITE=20,DURATION=34;

    static boolean fruit(Level level,BlockPos at) {
        return level.isLoaded(at)&&StripBerriesGoal.ripe(level.getBlockState(at));
    }

    static boolean footing(Level level,BlockPos at) {
        if(!level.isLoaded(at))return false;
        var state=level.getBlockState(at);
        return (state.isAir()||state.is(Blocks.SHORT_GRASS)||state.is(Blocks.LEAF_LITTER))
                &&Hedgehog.standable(level,at);
    }

    static Vec3 stand(BlockPos bush,BlockPos cell) {
        return Vec3.atBottomCenterOf(bush).lerp(Vec3.atBottomCenterOf(cell),.70);
    }

    static boolean inReach(Vec3 feet,BlockPos bush,BlockPos cell,double width,double scale) {
        if(!BlockPos.containing(feet).equals(cell)||Math.abs(feet.y()-cell.getY())>.06)return false;
        var offset=feet.subtract(Vec3.atBottomCenterOf(bush));
        double gap=(cell.getX()!=bush.getX()?Math.abs(offset.x()):Math.abs(offset.z()))-.5;
        double reach=.5+.45*scale;
        return gap>=width*.5&&offset.horizontalDistanceSqr()<=reach*reach;
    }

    public static float bite(float age) {
        if(age<0||age>=24)return 0;
        float phase=1-Math.abs(age%8-4)*.25F;
        return phase*phase*(3-2*phase);
    }

    public static float swallow(float age) {
        if(age<=23||age>=DURATION)return 0;
        float rise=Math.min((age-23)/4,(DURATION-age)/7);
        return rise*rise*(3-2*rise);
    }
}
