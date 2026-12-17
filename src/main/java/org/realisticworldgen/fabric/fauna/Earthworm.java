package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.Duck;

import java.util.UUID;

/** SMALL FAUNA 2.17 (SF-17). The earthworm, a pseudo-mob: a flat picture lying on wet ground that wriggles and never moves.
 *  It is a {@link FlatSprite} (an {@code Entity} that is not living: no AI, no goals, no physics, no health, not saved), drawn by
 *  {@code client/FlatSpriteRenderer} with the earthworm's own strip, so there is no renderer class of its own.
 *
 *  <p>What it does is the sprite's own: it never moves, and every {@link FlatSprite#CHECK_EVERY} ticks it checks that the block
 *  under it is still worm soil and that it has not been dry too long. Rain keeps it up; once the rain has stopped at its spot it
 *  stays {@link #dryLifeOf} ticks (1200 to 3000, from its UUID) and then leaves into its hole. A hard {@link #MAX_AGE} ends one
 *  that never dried (a world of endless rain), so no worm lives forever. When the check fails it sets {@code leaving} and the
 *  renderer draws the burrowing frames; the server discards it {@link #leaveTicks} later.
 *
 *  <p>The player right-clicks it to pick it up (an {@code earthworm} item: bait, not food) and hits it to be rid of it (no
 *  item). A duck eats it through the ground forage of SF-2b: the worm's own {@link #takeableBy} says yes to them
 *  and to nothing else. No fish, adult newt or turtle takes one; a worm never enters the water.
 *
 *  <p>BUDGET: there is no scan and no per-tick work beyond {@code FlatSprite.advance}; the check reads two blocks every 40
 *  ticks. How many there are is the stock's pool ({@code SmallFaunaBudget.WORMS}, {@link WormRain}). */
public class Earthworm extends FlatSprite {
    /** Ticks a worm lasts at the very most, rain or not (10 minutes). */
    public static final int MAX_AGE=12000;
    /** A worm stays this many ticks after the rain has stopped at its spot: at the least and, with the UUID's spread, at the most. */
    public static final int DRY_MIN=1200,DRY_MAX=3000;
    /** Share of worms drawn half out of their hole (the alternate strip): 30 %. */
    public static final int HALF_OUT_PERCENT=30;
    /** How many are put down at once: the stock's {@code atOnce} of the row. */
    public static final int AT_ONCE=3;

    private int dry;

    public Earthworm(EntityType<? extends Earthworm> type,Level level) {
        super(type,level);
        life=MAX_AGE;
        setAlt(halfOut(getUUID()));
    }

    // ---------------------------------------------------------------- the pure rules (a test calls these)

    /** Ticks this worm stays after the rain has stopped at its spot: {@link #DRY_MIN}..{@link #DRY_MAX}, from the UUID. */
    public static int dryLifeOf(UUID id) {
        return DRY_MIN+(int)Math.floorMod(id.getMostSignificantBits()^id.getLeastSignificantBits(),(long)(DRY_MAX-DRY_MIN+1));
    }
    /** Whether this worm is drawn half out of its hole (30 %). Pure, from the UUID. */
    public static boolean halfOut(UUID id) {return ((id.getLeastSignificantBits()>>>8)&0xFF)*100/256<HALF_OUT_PERCENT;}
    /** The check of 2.17: it stays while the block under it is still worm soil and it has not been dry for its whole dry life. */
    public static boolean stays(boolean soilUnder,int dryTicks,int dryLife) {return soilUnder&&dryTicks<dryLife;}
    /** Who ate a worm before SF2-2: the duck (BN-3 removed the corvids). Pure, so a test can ask a class; the live answer is
     *  the tag ({@link FaunaTags}). */
    public static boolean eatenBy(Class<?> hunter) {return Duck.class.isAssignableFrom(hunter);}

    // ---------------------------------------------------------------- the server's check

    /** Ticks it has been dry (no rain at its spot), counted in the {@link FlatSprite#CHECK_EVERY} steps of the check. */
    public int dryTicks() {return dry;}

    /** Whether the block under {@code at} is worm soil ({@code #realistic_worldgen:worm_soil}). A seam: the tests' level has no
     *  data tags loaded, so a test worm answers from block identity. */
    protected boolean soilUnder(BlockPos at) {return level().getBlockState(at.below()).is(SmallFaunaContent.WORM_SOIL);}

    @Override protected void periodic() {
        var level=level();
        BlockPos at=blockPosition();
        boolean soil=soilUnder(at);
        if(level.isRainingAt(at)) dry=0; else dry+=CHECK_EVERY;
        if(!stays(soil,dry,dryLifeOf(getUUID()))) leave();
    }

    // ---------------------------------------------------------------- food, the player

    /** The hunters in {@code #realistic_worldgen:eats/earthworm} take it (SF2-2: data; the duck, the garter snake and the hedgehog),
     *  while it is alive and not leaving; nothing else does. */
    @Override public boolean takeableBy(PathfinderMob hunter) {return super.takeableBy(hunter)&&FaunaTags.eats(FoodWeb.EARTHWORM,hunter);}
    @Override public float worth() {return .05F;}

    /** HOOK ({@code earthworm.pick}): the tiny wet pluck of a pick-up. */
    public static SoundEvent pickSound() {return org.realisticworldgen.fabric.AtmosphereContent.voice("earthworm","pick");}

    /** The item a pick-up gives. */
    public static ItemStack picked() {return new ItemStack(SmallFaunaContent.EARTHWORM_ITEM);}

    /** Right-click: the worm goes into the player's hand as the {@code earthworm} item. */
    @Override public InteractionResult interact(Player player,InteractionHand hand,Vec3 location) {
        if(leaving()||!isAlive()) return InteractionResult.PASS;
        if(!level().isClientSide()) {
            var stack=picked();
            if(!player.getInventory().add(stack)&&level() instanceof ServerLevel server) player.spawnAtLocation(server,stack);
            var sound=pickSound();
            if(sound!=null) level().playSound(null,getX(),getY(),getZ(),sound,SoundSource.NEUTRAL,.4F,1F);
            discard();
        }
        return InteractionResult.SUCCESS;
    }

    /** A hit from a player discards it (no item); nothing else can hurt a picture. */
    @Override public boolean skipAttackInteraction(Entity attacker) {
        if(attacker instanceof Player) {
            if(!level().isClientSide()) discard();
            return true;
        }
        return false;
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {return false;}

    // It has a thin pick box (the type's size) so it can be clicked; a flat picture is still no obstacle and no target.
    @Override public boolean isPickable() {return isAlive()&&!leaving();}
    @Override public boolean isAttackable() {return true;}
    @Override public boolean canBeHitByProjectile() {return false;}
}
