package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** SMALL FAUNA 2.7 (SF2-13). The garden snail: a {@link Snail} on the top of the ground, one block up a flower, a crop, a tuft of
 *  grass or a wall face, gliding at {@link Crawler#GARDEN_SNAIL} (.004 blocks a tick) and laying a glistening line behind it (the
 *  client's {@code TrackDecals}, two quads a block). The stock puts it down in rain, for 1200 ticks after rain, or at night.
 *
 *  <p>DRYING OUT. Every watch ({@link Snail#WATCH_EVERY} ticks) it counts the ticks since it last felt rain. Once that count is
 *  {@link #DRY_LEAVE} plus a spread of up to {@link #DRY_SPREAD} from its UUID (so a crowd that dried together does not leave
 *  together) AND it is day, it pulls into its shell and is gone {@link Snail#LEAVE_TICKS} ticks later. A snail that came out at
 *  night therefore goes in the morning; one in steady rain stays. The decision is the pure {@link #shouldLeave}. */
public class GardenSnail extends Snail {
    /** Ticks without rain before a snail goes in by day, at the least, and the extra spread from its UUID. */
    public static final int DRY_LEAVE=1200,DRY_SPREAD=600;

    private int dry;
    private int nextRasp;
    private Rasp rasping;

    public GardenSnail(EntityType<? extends GardenSnail> type,Level level) {super(type,level);}

    // ---------------------------------------------------------------- the pure rule (a test calls it)

    /** Ticks this snail must have been dry before it leaves by day: {@link #DRY_LEAVE} to {@code DRY_LEAVE+DRY_SPREAD-1}, from the UUID. */
    public static int dryLifeOf(UUID id) {return DRY_LEAVE+spreadOf(id,DRY_SPREAD);}
    /** Whether a snail that has been {@code dryTicks} without rain leaves now: only by day, and only once it is dry enough. */
    public static boolean shouldLeave(int dryTicks,boolean day,int dryLife) {return day&&dryTicks>=dryLife;}

    // ---------------------------------------------------------------- what it reads

    /** Whether rain falls on its block. A seam: a test says yes or no. */
    protected boolean rainingHere() {return level().isRainingAt(blockPosition());}
    /** Whether it is day (not dusk, night or dawn twilight). A seam. */
    protected boolean isDay() {return !FaunaTwoRows.Gate.twilightOrNight(level().getDefaultClockTime());}

    public int dryTicks() {return dry;}

    @Override public boolean garden() {return true;}
    @Override public String preyId() {return FoodWeb.GARDEN_SNAIL;}
    @Override protected double crawlSpeed() {return rasping==null?Crawler.GARDEN_SNAIL:0;}

    @Override public void withdraw(int ticks) {
        rasping=null;
        super.withdraw(ticks);
    }

    @Override protected void onWatch() {
        if(rainingHere()) dry=0; else dry+=WATCH_EVERY;
        boolean day=isDay();
        if(shouldLeave(dry,day,dryLifeOf(getUUID()))) {beginLeaving();return;}
        if(rasping!=null||age()>=nextRasp) rasp(!day||dry==0);
    }

    record Rasp(Vec3 anchor,BlockState surface) {
        static boolean edible(BlockState state) {
            return state.is(Blocks.MOSS_BLOCK)||state.is(Blocks.PALE_MOSS_BLOCK)
                    ||state.is(Blocks.MELON)||state.is(Blocks.PUMPKIN);
        }
        boolean stillHere(Vec3 feet,BlockState underfoot) {
            return surface==underfoot&&anchor.equals(feet);
        }
    }

    /** SF2-13. Rest for one watch between strokes, sampling only the top already under the mouth. */
    private void rasp(boolean activeHours) {
        var previous=rasping;
        rasping=null;
        if(!activeHours||withdrawn()||stuck()||isPassenger()||isVehicle()||isOnFire()
                ||!(level() instanceof ServerLevel server)) return;
        var feet=blockPosition();
        if(getY()!=feet.getY()||!server.hasChunkAt(feet)) return;
        var surface=server.getBlockState(feet.below());
        if(!Rasp.edible(surface)||!server.getBlockState(feet).isAir()) return;
        if(previous!=null&&!previous.stillHere(position(),surface)) return;
        var mouth=position().add(Vec3.directionFromRotation(0,getYRot()).scale(.15));
        if(!BlockPos.containing(mouth).equals(feet)) return;
        if(previous==null) {
            rasping=new Rasp(position(),surface);
            nextRasp=age()+8*WATCH_EVERY;
        }
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,surface),
                mouth.x,getY()+.025,mouth.z,1,.015,.01,.015,.005);
    }

    /** It climbs a flower, a crop and the grass and fern tufts one block (the stem it hangs on); not a leaf or a bush. */
    @Override protected boolean climbable(BlockState state) {
        return state.is(BlockTags.FLOWERS)||state.is(BlockTags.CROPS)||state.is(Blocks.SHORT_GRASS)||state.is(Blocks.TALL_GRASS)
                ||state.is(Blocks.FERN)||state.is(Blocks.LARGE_FERN);
    }
}
