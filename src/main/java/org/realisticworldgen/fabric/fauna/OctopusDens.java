package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

/** SMALL FAUNA 2.23 (SF2-29). What an octopus's den is and where it finds one.
 *
 *  <p>A DEN is a water block with solid blocks above it and on at least two of its four sides (so 3 or more of the five
 *  neighbours that are not the bed, the roof among them), over a bed that is rock rather than soft sand, mud, clay or gravel.
 *  The open side(s) are where it looks out. It is found by a scan of a {@link #W} x {@link #H} x {@link #W} box round the octopus
 *  ({@code 12 x 6 x 12}), run by the octopus every {@link #SCAN_EVERY} (200) ticks until it has one; the candidates are scored by
 *  distance plus a random jitter, so two octopuses beside the same rocks pick different holes, and each den is claimed in
 *  {@link OctopusSpots} so no two share one. */
public final class OctopusDens {
    private OctopusDens() {}
    public static final int W=12,H=6,SCAN_EVERY=200;
    /** The jitter (squared blocks) added to a candidate's score; the closer den usually wins, but not always. */
    public static final float JITTER=30F;
    /** A den: the water block, and the horizontal direction it looks out of. */
    public record Site(BlockPos pos,Direction face) {}

    /** Pure: the roof is solid, at least two of the four sides are, and the bed is hard. */
    public static boolean qualifies(boolean roof,int solidSides,boolean hardBed) {return roof&&solidSides>=2&&hardBed;}

    private static boolean solid(Level level,BlockPos pos,Direction towards) {
        BlockState s=level.getBlockState(pos);
        return s.isFaceSturdy(level,pos,towards);
    }
    /** The site at {@code pos} if it is a den, or null. The open face is the first open side from the {@code lookFrom} turn
     *  (any, when two are open). */
    public static Site siteAt(Level level,BlockPos pos,int lookFrom) {
        if(!level.getFluidState(pos).is(FluidTags.WATER)) return null;
        if(!solid(level,pos.above(),Direction.DOWN)) return null;
        var below=pos.below();
        boolean hard=solid(level,below,Direction.UP)&&!Flounder.softBed(level.getBlockState(below));
        if(!hard) return null;
        int sides=0;Direction face=null;
        for(int i=0;i<4;i++) {
            var d=Direction.from2DDataValue((i+lookFrom)&3);
            if(solid(level,pos.relative(d),d.getOpposite())) sides++;
            else if(face==null&&level.getFluidState(pos.relative(d)).is(FluidTags.WATER)) face=d;
        }
        if(face==null||!qualifies(true,sides,true)) return null;
        return new Site(pos.immutable(),face);
    }
    /** Whether {@code site} is still a den. */
    public static boolean still(Level level,Site site) {
        var now=siteAt(level,site.pos(),site.face().get2DDataValue());
        return now!=null;
    }
    /** The centre of the den block on the bed, for walking to. */
    public static net.minecraft.world.phys.Vec3 centre(Site site) {
        return new net.minecraft.world.phys.Vec3(site.pos().getX()+.5,site.pos().getY(),site.pos().getZ()+.5);
    }

    /** The den for {@code owner} near {@code origin}: the free candidate with the least (distance squared + jitter), claimed for
     *  it; null when none. */
    public static Site find(Level level,BlockPos origin,RandomSource random,UUID owner,long now) {
        Site best=null;float bestScore=Float.MAX_VALUE;
        int lookFrom=random.nextInt(4);
        var m=new BlockPos.MutableBlockPos();
        for(int dx=-W/2;dx<W/2;dx++) for(int dz=-W/2;dz<W/2;dz++) for(int dy=-H/2;dy<H/2;dy++) {
            m.set(origin.getX()+dx,origin.getY()+dy,origin.getZ()+dz);
            if(!solid(level,m.above(),Direction.DOWN)) continue;
            var site=siteAt(level,m,lookFrom);
            if(site==null||!OctopusSpots.free(level,site.pos().asLong(),owner,now)) continue;
            float score=(float)origin.distSqr(site.pos())+random.nextFloat()*JITTER;
            if(score<bestScore) {bestScore=score;best=site;}
        }
        if(best!=null&&!OctopusSpots.claim(level,best.pos().asLong(),owner,now,OctopusSpots.DEN_TICKS)) return null;
        return best;
    }
}
