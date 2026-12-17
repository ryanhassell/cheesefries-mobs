package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import org.realisticworldgen.fabric.BeaverWorks;
import org.realisticworldgen.fabric.StripMap;

public final class BarkStrip {
    private BarkStrip() {}

    /** The ticks of the sharpening animation the five rakes land on, and its length. */
    public static final int[] RAKE_TICKS={35,51,67,83,101};
    public static final int RAKE_LENGTH=160;
    /** The rake (index into {@link #RAKE_TICKS}) that takes the bark off: the third, in the middle of the work. */
    public static final int STRIP_RAKE=2;

    /** Which rake lands in the animation ticks after {@code from} up to and including {@code to}, or -1. */
    public static int rakeBetween(int from,int to) {
        for(int k=0;k<RAKE_TICKS.length;k++) if(RAKE_TICKS[k]>from&&RAKE_TICKS[k]<=to) return k;
        return -1;
    }

    /** The log the bear works, within reach of the claws: one above the foot of the trunk first, then two, then the foot;
     *  the first that has a stripped form. Null where every one is already stripped or has none. */
    public static BlockPos target(LevelAccessor level,BlockPos tree) {
        for(var at:new BlockPos[]{tree.above(),tree.above(2),tree})
            if(StripMap.strippable(level.getBlockState(at))) return at;
        return null;
    }

    /** The stripping itself: turns the targeted log into its stripped form on the same axis. {@code griefing} is the
     *  {@code mob_griefing} rule; false changes nothing. Returns the position stripped, or null. */
    public static BlockPos strip(LevelAccessor level,BlockPos tree,boolean griefing) {
        if(!griefing) return null;
        var at=target(level,tree);
        if(at==null) return null;
        var stripped=StripMap.strip(level.getBlockState(at));
        if(stripped==null) return null;
        level.setBlock(at,stripped,Block.UPDATE_ALL);
        return at;
    }

    /** What a rake does on a live level: bark chips on every one, and on {@link #STRIP_RAKE} the bark comes off (when the
     *  rule allows) with the axe's sound. The chips are cut from the bark that was there;{@code (hx,hz)} is where the
     *  paws are. Returns whether a log was stripped. */
    public static boolean rake(ServerLevel level,BlockPos tree,int rake,double hx,double hz) {
        boolean stripped=false;
        var bark=level.getBlockState(tree.above());
        if(rake==STRIP_RAKE) {
            var at=strip(level,tree,BeaverWorks.mayBuild(level));
            if(at!=null) {
                stripped=true;
                level.playSound(null,at,SoundEvents.AXE_STRIP.value(),SoundSource.NEUTRAL,.7F,.8F);
            }
        }
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,bark),hx,tree.getY()+1.6,hz,
                stripped?14:6,.15,.35,.15,.03);
        return stripped;
    }
}
