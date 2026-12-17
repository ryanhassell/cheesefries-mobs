package org.realisticworldgen.fabric.fauna;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import org.realisticworldgen.fabric.AtmosphereContent;

import java.util.UUID;

/** SMALL FAUNA 2.7 (SF2-13). The shared body of the two snails, {@link GardenSnail} and {@link PondSnail}: a {@link Crawler} (one
 *  cheap non-living entity, no AI, no goals, no navigation, never saved) with a {@code variant}, a {@code glide} (the foot
 *  ripple, from {@link Crawler#glide()}) and an {@code inverted} flag for the renderer, plus the three things a snail adds to a
 *  crawler:
 *  <ul><li>it is PREY of the hunters its eats tag lists ({@code #realistic_worldgen:eats/garden_snail} and
 *  {@code .../pond_snail}, SF2-2): one line of data, written by the hunter's own card, adds a hunter; a snail in its shell is
 *  safe ({@link Crawler#takeableBy} says no while withdrawn);</li>
 *  <li>it does not live for ever: a snail leaves after {@link #MAX_AGE} ticks, and at once when no player is within
 *  {@link SmallFaunaStock#FAR_GONE} blocks (the stock's own far rule, checked every {@link #WATCH_EVERY} ticks, never per tick);</li>
 *  <li>it has voice hooks ({@link #withdrawSound()}) that SF2-41 fills; until then they are null and nothing plays.</li></ul>
 *
 *  BUDGET: nothing here runs per tick except the {@code snailTick} counter test; the watch is one comparison every 40 ticks
 *  and one nearest-player read. The subclasses add their own rule to the watch ({@link GardenSnail}: drying out;
 *  {@link PondSnail}: the surface glide). */
public abstract class Snail extends Crawler {
    /** Ticks a snail lasts at the very most (two days of 24000). */
    public static final int MAX_AGE=48000;
    /** The watch period, ticks (the crawler's own look period). */
    public static final int WATCH_EVERY=Crawler.CHECK_EVERY;
    /** Ticks in the shell before a snail that is leaving is gone. */
    public static final int LEAVE_TICKS=60;

    private static final EntityDataAccessor<Byte> VARIANT=SynchedEntityData.defineId(Snail.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> INVERTED=SynchedEntityData.defineId(Snail.class,EntityDataSerializers.BOOLEAN);

    private boolean decided;
    private int leaveLeft;

    protected Snail(EntityType<?> type,Level level) {
        super(type,level);
        entityData.set(VARIANT,pickVariant(random,garden()?GARDEN_BROWN_PERCENT:POND_LYMNAEA_PERCENT));   // `random`, not rng(): a subclass seam is not ready yet
    }

    /** Percent of garden snails that are BROWN (banded) rather than PALE; of pond snails that are LYMNAEA rather than RAMSHORN. */
    public static final int GARDEN_BROWN_PERCENT=70,POND_LYMNAEA_PERCENT=60;
    /** The two variants of each kind: the first is the common one. */
    public static final byte COMMON=0,RARE=1;

    /** Pure: the variant of a new snail, {@link #COMMON} for {@code commonPercent} in a hundred. */
    public static byte pickVariant(RandomSource random,int commonPercent) {return random.nextInt(100)<commonPercent?COMMON:RARE;}

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(VARIANT,COMMON);
        data.define(INVERTED,false);
    }

    // ---------------------------------------------------------------- what a subclass says

    /** Whether this is the garden snail (land) rather than the pond snail. */
    public abstract boolean garden();
    /** The registry id of this snail's food-web entry (the key of its eats tag). */
    public abstract String preyId();
    /** The subclass's part of the watch, every {@link #WATCH_EVERY} ticks on the server. */
    protected void onWatch() {}
    /** The first server tick, before the first move: the subclass puts itself where it belongs (the pond snail's surface glide). */
    protected void onPlaced() {}

    // ---------------------------------------------------------------- state for the renderer

    /** 0 the common variant (garden BROWN, pond LYMNAEA), 1 the other (garden PALE, pond RAMSHORN). */
    public int variant() {return entityData.get(VARIANT);}
    /** Upside down under the surface film (pond only). */
    public boolean inverted() {return entityData.get(INVERTED);}
    @Override protected boolean flipped() {return inverted();}
    protected void setInverted(boolean value) {entityData.set(INVERTED,value);}
    /** Whether it is on its way out (garden snail that has dried: in its shell until {@link #LEAVE_TICKS} are up). */
    public boolean leaving() {return leaveLeft>0;}
    /** Ticks until it is gone while leaving. */
    public int leaveLeft() {return leaveLeft;}
    /** Whether this snail lays a glistening line behind it: a garden snail that is out of its shell. Pure over the state. */
    public boolean leavesGlisten() {return garden()&&!withdrawn()&&!inverted();}

    /** Starts the walk out: into the shell, gone {@link #LEAVE_TICKS} later. */
    protected void beginLeaving() {
        if(leaveLeft>0) return;
        leaveLeft=LEAVE_TICKS;
        withdraw(LEAVE_TICKS+1);
    }

    // ---------------------------------------------------------------- one tick

    /** Whether a player is within the stock's far distance. A seam: a test answers without a world of players. */
    protected boolean playerNear() {
        var level=level();
        return level.getNearestPlayer(this,SmallFaunaStock.FAR_GONE)!=null;
    }

    @Override public void tick() {
        var level=level();
        boolean server=level!=null&&!level.isClientSide();
        if(server&&!decided) {decided=true;onPlaced();}
        super.tick();
        if(server) snailTick();
    }

    /** The server's part of a tick, after the crawl. Public so a test drives it. */
    public final void snailTick() {
        if(isRemoved()) return;
        if(leaveLeft>0) {
            if(--leaveLeft==0) discard();
            return;
        }
        if((age()+Math.floorMod(getUUID().hashCode(),WATCH_EVERY))%WATCH_EVERY!=0) return;
        if(age()>=MAX_AGE||!playerNear()) {discard();return;}
        onWatch();
    }

    // ---------------------------------------------------------------- food

    /** The hunters in this snail's eats tag take it, while it is out of its shell; nothing else does. */
    @Override public boolean takeableBy(PathfinderMob hunter) {
        return super.takeableBy(hunter)&&!leaving()&&FaunaTags.eats(preyId(),hunter);
    }
    @Override public float worth() {return garden()?.15F:.10F;}

    // ---------------------------------------------------------------- voice hooks (SF2-41 fills them)

    /** HOOK ({@code mob.<snail>.withdraw}): the small wet click of the foot pulling into the shell; null until the sound exists. */
    public SoundEvent withdrawSound() {
        try {return AtmosphereContent.voice(garden()?"garden_snail":"pond_snail","withdraw");}
        catch(IllegalArgumentException notYet) {return null;}
    }

    @Override public void withdraw(int ticks) {
        boolean was=withdrawn();
        super.withdraw(ticks);
        if(!was&&level()!=null&&!level().isClientSide()) {
            var sound=withdrawSound();
            if(sound!=null) level().playSound(null,getX(),getY(),getZ(),sound,SoundSource.NEUTRAL,.3F,1F);
        }
    }

    /** The id of a snail's spread, from the UUID: 0..{@code bound}-1, so a crowd that dried together does not leave together. */
    static int spreadOf(UUID id,int bound) {return (int)Math.floorMod(id.getMostSignificantBits()^id.getLeastSignificantBits(),(long)bound);}
}
