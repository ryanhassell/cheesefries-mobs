package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.mob.Lodging;
import org.realisticworldgen.planet.Year;

/** R365, from play: "the river otters should do the same beehive like behavior". THE HOLT KEEPS ITS OTTERS.
 *
 *  R365 already said the word: "they keep a holt under a bank or a root", and KEEP is what this makes true. Until now
 *  an otter that went home stood at the mouth of the hole and lay down outside it, which reads as an animal loitering
 *  by a wall; now it GOES IN, the way a bee goes into a hive and a beaver into its lodge, and the bank is empty while
 *  the family is asleep in it. The machinery is {@link Lodging}, shared with the beaver's lodge rather than written
 *  twice; what is here is only what makes a holt a HOLT.
 *
 *  <h2>A holt is not a lodge, in four ways</h2>
 *  <ul>
 *  <li>ITS DOOR IS ITS MOUTH. A lodge's way in is under the water somewhere round a mound; a holt is an opening in a
 *      bank with a face, and an otter comes out of that face -- into the water in front of it if there is water, onto
 *      the bank beside it if the river has dropped.</li>
 *  <li>ITS HOURS ARE THE OTHER WAY ROUND FROM A BEAVER'S. An otter fishes at dawn and dusk and lies up through the
 *      middle of the day ({@link RiverOtter}), so the holt is full at noon and empty at first light.</li>
 *  <li>IT HOLDS A FAMILY, NOT A COLONY: a bitch and her cubs, {@link #CAPACITY}.</li>
 *  <li>IT HAS NO STORE. An otter hoards nothing, so there is no honey to harvest here -- what the block shows is
 *      simply whether anybody is home ({@link OtterHoltBlock#HOME}), which is the thing a player walking a river wants
 *      to know.</li>
 *  </ul> */
public final class OtterHoltBlockEntity extends Lodging {
    /** A family: a bitch and her cubs, or a pair. */
    public static final int CAPACITY=4;
    /** Ticks an otter lies up at least once it is in. Short enough that a player who waits sees one come out. */
    public static final int LIE=600;
    /** How near a player keeps the family in: an otter is warier than a beaver and the bank is open ground. */
    public static final double WARY=10;
    /** The hours it will come out in are the hours an otter is NOT lying up, read from the otter's own window
     *  ({@link RiverOtter#REST_FROM}) rather than written again here: a holt that opened at a different hour from the
     *  one its otters wanted to be in would let them out and take them straight back. */

    public OtterHoltBlockEntity(BlockPos pos,BlockState state) {super(StreamLife.HOLT_ENTITY,pos,state);}

    @Override protected int capacity() {return CAPACITY;}
    @Override protected boolean accepts(Mob mob) {return mob instanceof RiverOtter;}

    @Override protected Stay arriving(Mob mob) {
        var otter=(RiverOtter)mob;
        otter.goneHome(getBlockPos());
        var pos=getBlockPos();
        if(level!=null) level.playSound(null,pos,SoundEvents.ROOTED_DIRT.breakSound().orElseThrow().value(),SoundSource.NEUTRAL,.35F,1.4F);
        return new Stay(save(otter,RealisticWorldgen.LOGGER),0,LIE,false);
    }

    /** Out at dawn and dusk and through the night; asleep through the middle of the day. And nobody comes out onto an
     *  open bank with a player standing on it. */
    @Override protected boolean open(ServerLevel level,BlockPos pos) {
        float at=Year.withinDay(level.getDefaultClockTime());
        if(at>=RiverOtter.REST_FROM&&at<=RiverOtter.REST_TO) return false;
        return level.getNearestPlayer(pos.getX()+.5,pos.getY(),pos.getZ()+.5,WARY,EntitySelector.NO_SPECTATORS)==null;
    }

    @Override protected void cameOut(ServerLevel level,BlockPos pos,Entity entity,Stay stay,boolean emergency) {
        if(entity instanceof RiverOtter otter) otter.cameOut(pos);
        level.playSound(null,entity.blockPosition(),SoundEvents.PLAYER_SPLASH,SoundSource.NEUTRAL,.3F,1.5F);
    }

    /** A holt with cubs in it is heard before it is seen: the thin whistle through the bank. */
    @Override protected void murmur(ServerLevel level,BlockPos pos) {
        if(level.getRandom().nextInt(1100)!=0) return;
        level.playSound(null,pos,SoundEvents.FOX_SNIFF,SoundSource.NEUTRAL,.3F,1.6F+level.getRandom().nextFloat()*.3F);
    }

    /** The bank says whether the family is at home: fresh bedding and eyes in the dark of the mouth. */
    @Override protected void occupancy(boolean in) {
        if(level==null) return;
        var pos=getBlockPos();
        var state=level.getBlockState(pos);
        if(!(state.getBlock() instanceof OtterHoltBlock)) return;
        if(state.getValue(OtterHoltBlock.HOME)!=in) level.setBlock(pos,state.setValue(OtterHoltBlock.HOME,in),3);
    }

    /** WHERE AN OTTER COMES OUT: out of the mouth, which is the one face of a holt that is not bank. The water in
     *  front of it first -- an otter leaves a holt by slipping into the river -- then the bank beside it, a block up or
     *  down, for a holt whose river has dropped; and in an emergency the block over the mouth, because the alternative
     *  is an otter left inside a bank that is being taken apart. */
    @Override public BlockPos door(Level level,BlockPos at,boolean emergency) {
        var state=level.getBlockState(at);
        var mouth=state.getBlock() instanceof OtterHoltBlock?state.getValue(OtterHoltBlock.FACING):Direction.NORTH;
        var cursor=new BlockPos.MutableBlockPos();
        // The river in front of the mouth, which is where an otter leaves a holt: a holt sits above the waterline, so
        // the water is looked for DOWN as well as out -- the generated holts stand up to four blocks over their river.
        for(int out=1;out<=3;out++) for(int dy=0;dy>=-4;dy--) {
            cursor.set(at.getX()+mouth.getStepX()*out,at.getY()+dy,at.getZ()+mouth.getStepZ()*out);
            if(level.getFluidState(cursor).is(FluidTags.WATER)&&level.getBlockState(cursor).getCollisionShape(level,cursor).isEmpty())
                return cursor.immutable();
        }
        // Failing that, the bank in front of the mouth. This is the one that matters and the first version left it out:
        // a holt in a dry bank found no water and then asked the ring, whose eight columns are mostly the bank itself,
        // so the family could not come out at all.
        for(int out=1;out<=2;out++) for(int dy:new int[]{0,-1,1,-2}) {
            cursor.set(at.getX()+mouth.getStepX()*out,at.getY()+dy,at.getZ()+mouth.getStepZ()*out);
            if(standable(level,cursor)) return cursor.immutable();
        }
        int start=level.getRandom().nextInt(RING.length);
        for(int dy=1;dy>=-2;dy--) for(int k=0;k<RING.length;k++) {
            int[] d=RING[(start+k)%RING.length];
            cursor.set(at.getX()+d[0],at.getY()+dy,at.getZ()+d[1]);
            if(standable(level,cursor)) return cursor.immutable();
        }
        if(emergency) {
            var above=at.above();
            if(level.getBlockState(above).getCollisionShape(level,above).isEmpty()) return above;
        }
        return null;
    }
    /** The eight columns round the holt: a bank is narrow, so an otter never surfaces far from its own door. */
    private static final int[][] RING=ring(1);
}
