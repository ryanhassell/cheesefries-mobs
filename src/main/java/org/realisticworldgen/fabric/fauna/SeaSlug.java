package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** SMALL FAUNA 2.22 (SF2-28). The sea slug (a nudibranch): a {@link Crawler} (ONE cheap non-living entity, no AI, no goals, no
 *  navigation, never saved) that creeps at {@link Crawler#SEA_SLUG} (.003 blocks a tick) over the bed of a reef or a kelp forest,
 *  and up ONE block of coral or kelp at most (the crawler's own {@code baseY} and {@link Crawler#MAX_CLIMB} rule: it was put on the
 *  bed, so it is never more than one block above it, and it is discarded if its water goes). Its render contract is the design's:
 *  {@code withdrawn} (the rhinophores and the gill plume are pulled in, nothing else), {@code sway} (the cerata swing, from
 *  {@link #sway}), {@code glide} (the foot ripple, from {@link Crawler#glide()}) and {@code variant}.
 *
 *  <p>VARIANT BY HABITAT (2.22). Four hard-coloured kinds, {@link #SPANISH_SHAWL} (purple, orange cerata), {@link #LEMON} (yellow dorid,
 *  a few hard dark spots, a white gill plume), {@link #OPALESCENT} (white, an orange stripe, a blue edge line, orange-tipped cerata)
 *  and {@link #ROSE} (pink, cerata). On a REEF (a coral block, plant or fan within {@link #CORAL_REACH}) all four are born; in a
 *  KELP forest only LEMON and OPALESCENT ({@link #pickVariant}). It is decided once, on the first server tick, where the stock put
 *  it down.
 *
 *  <p>FOOD. It is toxic: nobody eats it (it is in {@link FoodWeb} with no worth), {@link #takeableBy} is a plain no for every
 *  hunter and the eats tags have no sea slug line. It drops nothing. It does not live for ever: it leaves after {@link #MAX_AGE}
 *  ticks, and at once when no player is within {@link SmallFaunaStock#FAR_GONE} blocks (checked every {@link #WATCH_EVERY} ticks).
 *
 *  <p>BUDGET: the crawler's one vector addition a tick and one support read every 40 ticks; the watch is one comparison every 40
 *  ticks and one nearest-player read; the one coral scan (343 block reads) happens once, when it is first ticked.
 *  A grazing pause checks only the footprint (one to four columns) at a look and during the two rasps.
 *  Kelp sensing tries one adjacent column at a look and rechecks only the same pair during the pause. */
public class SeaSlug extends Crawler {
    /** The four kinds, by the number synced for the renderer. */
    public static final byte SPANISH_SHAWL=0,LEMON=1,OPALESCENT=2,ROSE=3;
    public static final int KINDS=4;
    /** Where coral counts as "a reef", blocks (the stock's own rule, {@code MobSpawns.CORAL_REACH}). */
    public static final int CORAL_REACH=3;
    /** Ticks a sea slug lasts at the very most (two days of 24000). */
    public static final int MAX_AGE=48000;
    /** The watch period, ticks (the crawler's own look period). */
    public static final int WATCH_EVERY=Crawler.CHECK_EVERY;
    /** The cerata sway: radians a tick, so a swing takes about 42 ticks. */
    public static final float SWAY_RATE=.15F;

    private static final EntityDataAccessor<Byte> VARIANT=SynchedEntityData.defineId(SeaSlug.class,EntityDataSerializers.BYTE);

    /** Two 14-tick rasps and four ticks of easing at either end. */
    public static final int GRAZE_TICKS=36;
    private static final EntityDataAccessor<Long> GRAZE_START=SynchedEntityData.defineId(SeaSlug.class,EntityDataSerializers.LONG);
    private final SeaSlugGraze graze=new SeaSlugGraze();
    private static final EntityDataAccessor<Long> HOLDFAST=SynchedEntityData.defineId(SeaSlug.class,EntityDataSerializers.LONG);
    private final SeaSlugHoldfast holdfast=new SeaSlugHoldfast();
    private boolean decided;

    public SeaSlug(EntityType<? extends SeaSlug> type,Level level) {
        super(type,level);
        entityData.set(VARIANT,pickVariant(random,true));   // `random`, not rng(): a subclass seam is not ready yet; onPlaced() decides by habitat
    }

    // ---------------------------------------------------------------- the pure rules (a test calls them)

    /** The kinds that live in a habitat: all four on a reef, LEMON and OPALESCENT in kelp. */
    public static byte[] kindsOf(boolean reef) {
        return reef?new byte[]{SPANISH_SHAWL,LEMON,OPALESCENT,ROSE}:new byte[]{LEMON,OPALESCENT};
    }
    /** The kind of a new sea slug where {@code reef} says there is coral about: an even draw among {@link #kindsOf}. */
    public static byte pickVariant(RandomSource random,boolean reef) {
        byte[] kinds=kindsOf(reef);
        return kinds[random.nextInt(kinds.length)];
    }
    /** Whether a block is a coral for the reef test: a coral block, a coral plant or fan, a wall fan. */
    public static boolean isCoral(BlockState state) {
        return state.is(BlockTags.CORAL_BLOCKS)||state.is(BlockTags.CORALS)||state.is(BlockTags.WALL_CORALS);
    }
    /** The cerata's swing, -1..1, at an age in ticks. Pure; a crawler's phase is its own age so a crowd does not swing in step
     *  (each has its own birth tick). */
    public static float sway(float age) {return (float)Math.sin(age*SWAY_RATE);}

    // ---------------------------------------------------------------- what it reads

    /** Whether there is coral within {@link #CORAL_REACH} blocks of it. A seam: a test answers without a world. */
    protected boolean coralNear() {
        var level=level();
        var at=blockPosition();
        var cell=new BlockPos.MutableBlockPos();
        for(int dx=-CORAL_REACH;dx<=CORAL_REACH;dx++) for(int dz=-CORAL_REACH;dz<=CORAL_REACH;dz++) {
            cell.set(at.getX()+dx,at.getY(),at.getZ()+dz);
            if(!level.isLoaded(cell)) continue;
            for(int dy=-CORAL_REACH;dy<=CORAL_REACH;dy++) {
                cell.setY(at.getY()+dy);
                if(isCoral(level.getBlockState(cell))) return true;
            }
        }
        return false;
    }
    /** Whether a player is within the stock's far distance. A seam. */
    protected boolean playerNear() {
        return level().getNearestPlayer(this,SmallFaunaStock.FAR_GONE)!=null;
    }

    @Override protected double crawlSpeed() {return graze.active()||holdfast.active()?0:Crawler.SEA_SLUG;}

    /** It climbs a coral plant or fan and the kelp one block (a holdfast, a stem); the coral blocks are solid already. */
    @Override protected boolean climbable(BlockState state) {return climbablePlant(state);}
    static boolean climbablePlant(BlockState state) {
        return state.is(BlockTags.CORALS)||state.is(Blocks.KELP)||state.is(Blocks.KELP_PLANT);
    }

    /** Match Crawler.canSit at placement. A climbable plant is support beneath a slug, but blocks its foot cell. */
    static boolean foothold(BlockGetter level,BlockPos pos) {
        var cell=level.getBlockState(pos);
        if(climbablePlant(cell)||!cell.getCollisionShape(level,pos).isEmpty())return false;
        var below=pos.below();
        var bed=level.getBlockState(below);
        return climbablePlant(bed)||!bed.getCollisionShape(level,below).isEmpty();
    }

    // ---------------------------------------------------------------- state for the renderer

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(VARIANT,SPANISH_SHAWL);
        data.define(GRAZE_START,-1L);
        data.define(HOLDFAST,0L);
    }
    public float holdfastTurn(float partialTicks) {
        long stamp=entityData.get(HOLDFAST);
        return stamp==0||withdrawn()?0:SeaSlugHoldfast.turn(stamp,level().getGameTime(),partialTicks);
    }
    /** A late observer sees the current stroke, without replaying the first one. */
    public float grazeTime(float partialTicks) {
        long start=entityData.get(GRAZE_START);
        return start<0||withdrawn()?0:Math.clamp(level().getGameTime()-start+partialTicks,0F,GRAZE_TICKS);
    }
    /** 0 SPANISH_SHAWL, 1 LEMON, 2 OPALESCENT, 3 ROSE. */
    public int variant() {return entityData.get(VARIANT);}
    protected void setVariant(byte variant) {entityData.set(VARIANT,variant);}
    /** Client only: how far the rhinophores and the plume are drawn in, eased 0..1 (now, last tick), for the renderer. */
    public float withdrawAmt,withdrawAmtO;
    /** The cerata's swing for the renderer, -1..1, from the slug's own age and the frame's fraction. */
    public float swing(float partialTicks) {return sway(age()+partialTicks+(getUUID().hashCode()&255));}

    // ---------------------------------------------------------------- one tick

    @Override public void tick() {
        var level=level();
        boolean server=level!=null&&!level.isClientSide();
        if(server&&!decided) {decided=true;setVariant(pickVariant(rng(),coralNear()));}
        super.tick();
        if(server) watch();
        else if(level!=null) {withdrawAmtO=withdrawAmt;withdrawAmt=Math.clamp(withdrawAmt+(withdrawn()?.12F:-.12F),0F,1F);}
    }

    /** The server's part of a tick, after the crawl. Public so a test drives it. */
    public final void watch() {
        if(isRemoved()) return;
        boolean look=(age()+Math.floorMod(getUUID().hashCode(),WATCH_EVERY))%WATCH_EVERY==0;
        if(look&&(age()>=MAX_AGE||!playerNear())) {discard();return;}
        boolean was=graze.active();
        if((look||was)&&level()!=null) {
            graze.update(level(),age(),look,!withdrawn()&&!stuck(),position());
            if(was!=graze.active()) entityData.set(GRAZE_START,graze.active()?level().getGameTime():-1L);
        }
        boolean sensing=holdfast.active();
        if((look||sensing)&&level()!=null) {
            holdfast.update(level(),age(),look,!graze.active()&&!withdrawn()&&!stuck(),position(),getYRot());
            if(sensing!=holdfast.active()) entityData.set(HOLDFAST,holdfast.stamp(level().getGameTime()));
        }
    }

    // ---------------------------------------------------------------- food: toxic, nothing takes it

    /** A sea slug is toxic or carries stolen stinging cells: no hunter takes one, shell or no shell, tag or no tag. */
    @Override public boolean takeableBy(PathfinderMob hunter) {return false;}
    @Override public float worth() {return 0F;}


    public SoundEvent withdrawSound() {return WildlifeSounds.SEA_SLUG_WITHDRAW;}

    @Override public void withdraw(int ticks) {
        boolean was=withdrawn();
        super.withdraw(ticks);
        if(graze.active()) {
            graze.cancel();
            entityData.set(GRAZE_START,-1L);
        }
        if(holdfast.active()) {
            holdfast.cancel();
            entityData.set(HOLDFAST,0L);
        }
        if(!was&&level()!=null&&!level().isClientSide()) {
            var sound=withdrawSound();
            if(sound!=null) level().playSound(null,getX(),getY(),getZ(),sound,SoundSource.NEUTRAL,.2F,1.2F);
        }
    }
}
