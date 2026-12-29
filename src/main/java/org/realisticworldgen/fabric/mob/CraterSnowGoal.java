package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import org.realisticworldgen.fabric.PowderSnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumSet;

/** R300, R302, R366. Digging through snow to feed, and the crater it leaves.
 *
 *  R300 asks for two things and the second is the one that matters: reindeer "dig through snow to feed, WHICH SHOWS AS
 *  CRATERED SNOW WHERE A HERD HAS PASSED". That is R302's rule exactly -- the animal's work is left at block scale, so
 *  a player who never watches the animal still finds what it did, and a line of craters across a white hillside is a
 *  track he can follow to the herd.
 *
 *  THE CRATER IS MADE OF SNOW AND NOT OF A NEW BLOCK, and that was a decision rather than a shortcut. R225 says to
 *  reuse a vanilla block wherever one is genuinely true to the landform, and here one is: a feeding crater is a DISH
 *  SCRAPED IN SNOW, and vanilla's snow layer is already a depth from one to eight. So the dig takes the middle down to
 *  bare ground, leaves a single layer in the ring round it and takes a bite out of the ring beyond that, which is a
 *  bowl in the snow with its rim intact -- the real shape, in the real material, with no block, no blockstate, no model
 *  and no loot table invented for it. It weathers the way snow weathers: it fills in when it snows again, which is what
 *  a feeding crater does and what a bespoke block would have had to be taught.
 *
 *  Cheap: the ground is checked at the start and finish, the blocks are written ONCE at the end of the dig rather than
 *  per tick, and the whole thing is behind a feeding timer so a herd is not digging continuously. */
public class CraterSnowGoal extends Goal {
    /** How long one crater takes to dig, in ticks, and how long an animal is fed by one. */
    public static final int DIG_TICKS=70,FED=1400,FED_SPREAD=1800;
    /** How far out the crater reaches, in blocks. Two: a dish a player can see from a distance and step into. */
    public static final int REACH=2;
    /** How deep a drift has to be before there is anything to dig through. One layer of snow is not a crater. */
    public static final int NEEDS_LAYERS=2;

    private final PathfinderMob mob;
    private int timer,fed,look;
    private BlockPos at;
    private ServerLevel digLevel;

    public CraterSnowGoal(PathfinderMob mob) {
        this.mob=mob;
        fed=mob.getRandom().nextInt(FED);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    /** How far through a dig it is, 0 to 1, for the animal's own render state. */
    public float digging() {return timer<=0?0:Math.min(1,timer/(float)DIG_TICKS);}

    @Override public boolean canUse() {
        if(LandStock.stocked(mob)) return false; // AB-2b: a stocked animal writes no block
        if(fed>0) {fed--;return false;}
        if(look>0) {look--;return false;}
        look=MobBehaviour.SEARCH_EVERY;
        if(!(mob.level() instanceof ServerLevel level)||!mob.isAlive()||mob.isPassenger()) return false;
        at=diggable(level);
        if(at!=null) digLevel=level;
        return at!=null;
    }
    @Override public boolean canContinueToUse() {
        if(timer>=DIG_TICKS||at==null||mob.level()!=digLevel||!mob.isAlive()||mob.isPassenger()||LandStock.stocked(mob)) return false;
        // The same nine columns and two heights as the original search, including a step onto the drift.
        var feet=mob.blockPosition();
        int dy=feet.getY()-at.getY();
        return dy>=0&&dy<=1&&Math.abs(feet.getX()-at.getX())<=1&&Math.abs(feet.getZ()-at.getZ())<=1
                &&ready(digLevel,at,0);
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void start() {timer=0;mob.getNavigation().stop();}
    @Override public void tick() {
        // Running-only selector ticks can reach the last scrape without a continuation check.
        if(!canContinueToUse()) {stop();return;}
        mob.getNavigation().stop();
        // Head down into the snow, and throw powder while it works: R378's rule that a behaviour must show in the air,
        // and the thing that tells a player at forty blocks what the animal is doing.
        mob.getLookControl().setLookAt(at.getX()+.5,at.getY(),at.getZ()+.5);
        timer++;
        if(timer%6==0)
            digLevel.sendParticles(ParticleTypes.SNOWFLAKE,at.getX()+.5,at.getY()+.35,at.getZ()+.5,
                    6,.35,.12,.35,.02);
        if(timer%18==0) mob.playSound(SoundEvents.SNOW.breakSound().orElseThrow().value(),.45F,1.1F+mob.getRandom().nextFloat()*.3F);
        if(timer>=DIG_TICKS) {
            if(!deep(digLevel.getBlockState(at))) {stop();return;}
            crater(digLevel,at);
            fed=FED+mob.getRandom().nextInt(FED_SPREAD);
        }
    }
    @Override public void stop() {timer=0;at=null;digLevel=null;}

    /** A ticket alone can still leave a column loading. Check the entire dish before changing any snow. */
    private static boolean ready(ServerLevel level,BlockPos pos,int radius) {
        var chunks=level.getChunkSource();
        int lastX=(pos.getX()+radius)>>4,lastZ=(pos.getZ()+radius)>>4;
        for(int x=(pos.getX()-radius)>>4;x<=lastX;x++)
            for(int z=(pos.getZ()-radius)>>4;z<=lastZ;z++)
                if(chunks.getChunkNow(x,z)==null) return false;
        return true;
    }

    /** Snow deep enough to be worth digging, at the animal's own feet or a step from them. Nine columns read, once
     *  every {@link MobBehaviour#SEARCH_EVERY} ticks, and only when the animal is actually hungry. */
    private BlockPos diggable(ServerLevel level) {
        var cursor=new BlockPos.MutableBlockPos();
        var feet=mob.blockPosition();
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
            cursor.set(feet.getX()+dx,feet.getY(),feet.getZ()+dz);
            if(!ready(level,cursor,0)) continue;
            if(deep(level.getBlockState(cursor))) return cursor.immutable();
            cursor.setY(feet.getY()-1);
            if(deep(level.getBlockState(cursor))) return cursor.immutable();
        }
        return null;
    }
    /** SN-16d. A snow LAYER of any make: vanilla's, the mod's {@code SurfaceSnowBlock} (a {@link SnowLayerBlock}
     *  subclass, so {@code is(Blocks.SNOW)} is false for it) and the mod's {@code PowderSnowLayerBlock}. A crater goal
     *  that only knew vanilla snow ignored every drift the weather laid down. */
    public static boolean isSnowLayer(BlockState state) {
        // Salt uses snow's stacking geometry. Never dig a pile or shave it at a crater rim.
        if(state.getBlock() instanceof org.realisticworldgen.fabric.SaltPileBlock)return false;
        return state.getBlock() instanceof SnowLayerBlock||PowderSnowLayerBlock.isLayer(state);
    }
    /** Whether a state is snow worth digging through: a layer at the threshold, or a full drift. */
    public static boolean deep(BlockState state) {
        if(isSnowLayer(state)) return state.getValue(SnowLayerBlock.LAYERS)>=NEEDS_LAYERS;
        return state.is(Blocks.SNOW_BLOCK)||state.is(Blocks.POWDER_SNOW);
    }

    /** THE CRATER: a dish, cut once. The middle goes to bare ground, the first ring is left at a single layer, and the
     *  second is halved -- so the hole has a rim and reads as a bowl rather than as a square hole punched in the snow.
     *  Up to twenty-one columns written, once, at the end of a seventy-tick dig. */
    public static void crater(ServerLevel level,BlockPos middle) {
        // Feeding still completes with mob griefing off. Only the terrain change needs permission.
        if(!NaturalSite.griefing(level)||!ready(level,middle,REACH)) return;
        var cursor=new BlockPos.MutableBlockPos();
        for(int dx=-REACH;dx<=REACH;dx++) for(int dz=-REACH;dz<=REACH;dz++) {
            int ring=Math.max(Math.abs(dx),Math.abs(dz));
            // The corners of the outer ring are left alone, which is what stops the crater being a square.
            if(ring==REACH&&Math.abs(dx)==Math.abs(dz)) continue;
            for(int dy=1;dy>=-1;dy--) {
                cursor.set(middle.getX()+dx,middle.getY()+dy,middle.getZ()+dz);
                var state=level.getBlockState(cursor);
                if(!deep(state)&&!isSnowLayer(state)) continue;
                scrape(level,cursor.immutable(),state,ring);
                break;
            }
        }
        level.playSound(null,middle,SoundEvents.SNOW.breakSound().orElseThrow().value(),net.minecraft.sounds.SoundSource.NEUTRAL,.7F,.8F);
    }
    /** One column of the dish. A drift (a full snow block or powder snow) is cut down to a layer first, because a
     *  crater in a metre of snow is still a crater and not a pit to the bedrock. */
    private static void scrape(ServerLevel level,BlockPos pos,BlockState state,int ring) {
        var after=scraped(state,ring);
        // Never write a layer its host would break at the next neighbour update (a drift over packed ice): leave bare ground.
        if(after!=state&&isSnowLayer(after)&&!after.canSurvive(level,pos)) after=Blocks.AIR.defaultBlockState();
        if(after!=state) level.setBlock(pos,after,3);
    }
    /** The state a column is left in at {@code ring} (0 the middle). Layers keep their own block, so the mod's snow
     *  stays the mod's snow with fewer layers; the same state comes back when nothing changes. */
    public static BlockState scraped(BlockState state,int ring) {
        if(state.is(Blocks.SNOW_BLOCK)||state.is(Blocks.POWDER_SNOW))
            return ring==0?Blocks.AIR.defaultBlockState()
                    :org.realisticworldgen.fabric.WorldgenContent.SURFACE_SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,ring==1?1:3);
        if(!isSnowLayer(state)) return state;
        int layers=state.getValue(SnowLayerBlock.LAYERS);
        int left=switch(ring) {case 0->0;case 1->1;default->Math.max(1,layers/2);};
        if(left<=0) return Blocks.AIR.defaultBlockState();
        return left<layers?state.setValue(SnowLayerBlock.LAYERS,left):state;
    }
}
