package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.realisticworldgen.fabric.fauna.ReefShark;

import java.util.UUID;

/** MORE FAUNA MF-B13 (design/more-fauna/reef_shark.md 5). CHUM: A REEF SHARK COMES TO RAW FISH DROPPED IN THE WATER.
 *
 *  A {@link GatherGoal} through its three hooks (MF-G0g), so no second finder of dropped items is written. The shark WANTS only
 *  raw cod, raw salmon and tropical fish that lie IN WATER and are past vanilla's pick-up delay; a stick, a cod on land and a
 *  stack a player has only just thrown are not chum. At most {@link #SHARKS_PER_ITEM} sharks work one stack (a claim of the
 *  shark's own PATROL kind at its own capacity 2, on the item's cell), each standing at a point 1 to 2 blocks off it. It
 *  is held to the usual rules of the reef shark: not sated, not a pup, in water; one mouthful (an item off the stack, four
 *  bubbles) makes it sated as a take does and ends the goal, so a stack of ten feeds the sharks one at a time.
 *
 *  <p>The wind-up is the {@link Tell}: it begins when the shark reaches the stack and a mouthful is taken only after
 *  {@link GatherGoal#BITE} ticks there, which is longer than the {@link Tell#MIN} ticks the tell must run. Cheap: the item box is
 *  the base goal's, at most every {@link MobBehaviour#SEARCH_EVERY} ticks, and nothing at all while sated. */
public class ChumGoal extends GatherGoal {
    /** Sharks at one stack. */
    public static final int SHARKS_PER_ITEM=LooseSpots.PATROL_CAPACITY;
    public static final byte CLAIM=LooseSpots.PATROL;
    /** The box the base goal looks in: wide, flat (24 x 12 x 24 is the design's; the base goal's reach box is the cube of 12). */
    public static final int REACH_BLOCKS=12;

    protected final ReefShark shark;
    private final Tell tell=new Tell(Tell.MIN);
    private BlockPos claimed;
    /** Mouthfuls taken, for the tests and a report. */
    private int taken;

    public ChumGoal(ReefShark shark,double speed) {
        super(shark,speed,REACH_BLOCKS);
        this.shark=shark;
    }

    // ---------------------------------------------------------------- pure rules

    /** Whether an item is chum: raw cod, raw salmon or a tropical fish; lying in water; the pick-up delay past. */
    public static boolean chum(Item item,boolean inWater,boolean delayed) {
        return inWater&&!delayed&&(item==Items.COD||item==Items.SALMON||item==Items.TROPICAL_FISH);
    }
    /** A point 1 to 2 blocks off {@code at}, on the ring, from two draws. */
    public static BlockPos offset(BlockPos at,RandomSource random) {
        double angle=random.nextDouble()*Math.PI*2;
        int r=1+random.nextInt(2);
        return at.offset((int)Math.round(Math.cos(angle)*r),0,(int)Math.round(Math.sin(angle)*r));
    }

    /** Whether a stack on {@code cell} still has room for this shark: fewer than {@link #SHARKS_PER_ITEM} OTHER sharks hold it. */
    public static boolean open(Spots.Claims claims,BlockPos cell,UUID who,long now) {
        return claims.holders(cell,CLAIM,who,now)<SHARKS_PER_ITEM;
    }
    /** Takes a place at the stack on {@code cell}; false when {@link #SHARKS_PER_ITEM} others already work it. */
    public static boolean take(Spots.Claims claims,BlockPos cell,UUID who,long now) {
        return claims.claim(cell,CLAIM,who,SHARKS_PER_ITEM,now);
    }

    // ---------------------------------------------------------------- hooks the tests replace

    protected Spots.Claims claims() {return Spots.Claims.of(shark.level());}
    protected UUID who() {return shark.getUUID();}
    protected long clock() {return shark.level().getGameTime();}
    protected boolean cannot() {return shark.isBaby()||shark.sated()||!shark.isInWater();}
    protected RandomSource dice() {return shark.getRandom();}

    public Tell tell() {return tell;}
    public int taken() {return taken;}

    @Override protected boolean wants(ItemEntity item) {
        if(!item.isAlive()||!chum(item.getItem().getItem(),item.isInWater(),item.hasPickUpDelay())) return false;
        // At most two sharks to one stack: a stack whose cell already holds two OTHER sharks is not chum for this one.
        return open(claims(),item.blockPosition(),who(),clock());
    }
    @Override protected BlockPos aim(BlockPos body) {
        if(claimed!=null) claims().release(claimed,CLAIM,who());
        claimed=body;
        take(claims(),body,who(),clock());
        return offset(body,dice());
    }
    @Override protected boolean feedsAt(ServerLevel level,BlockPos body) {return false;}

    @Override public boolean canUse() {
        if(cannot()) return false;
        return super.canUse();
    }
    @Override public boolean canContinueToUse() {
        return !cannot()&&super.canContinueToUse();
    }
    @Override public void start() {
        tell.cancel();
        super.start();
    }
    @Override public void tick() {
        super.tick();
        if(gathering()) {
            tell.begin();
            tell.tick();
            shark.strikeState(tell.sync(),false);
        }
    }
    @Override protected void fed() {
        tell.cancel();
        taken++;
        shark.strikeState(0,false);
        shark.sate(ReefStrikeGoal.satiety(dice(),ReefStrikeGoal.duskOrNight(shark.level().getDefaultClockTime())));
        shark.tookFish(null);
        if(shark.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.BUBBLE,shark.getX(),shark.getY()+shark.getBbHeight()*.5,shark.getZ(),4,.1,.1,.1,.02);
        }
    }
    @Override public void stop() {
        tell.cancel();
        if(claimed!=null) {claims().release(claimed,CLAIM,who());claimed=null;}
        shark.strikeState(0,false);
        super.stop();
    }
}
