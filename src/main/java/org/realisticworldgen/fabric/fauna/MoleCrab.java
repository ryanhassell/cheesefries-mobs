package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Spots;

/** SMALL FAUNA 2.19 (SF2-25). The mole crab, Emerita: the egg-shaped sand crab of the swash zone. A pseudo-mob like the earthworm: a
 *  {@link FlatSprite} (an {@code Entity}, not living: no AI, no goals, no navigation, no health, not saved), drawn by the one
 *  {@code client/FlatSpriteRenderer} with its own strip. It lives in beds of 3 to 6 on the wet sand of a beach, where the water runs
 *  up and back.
 *
 *  <h2>The cycle</h2>
 *  The synched {@code alt} flag is {@code OUT}: false is BURIED (only the antennae and two eye texels in a dimple of wet sand,
 *  the strip's default texture), true is OUT (the whole carapace on the sand, the strip's alternate). A crab is BURIED for
 *  {@link #BURIED_MIN} to {@link #BURIED_MAX} ticks, then surfaces and is OUT for {@link #OUT_MIN} to {@link #OUT_MAX} ticks, in the
 *  middle of which it makes ONE hop ({@link FlatSprite#relocate}: one teleport, one position packet) of 1 to 2 blocks to another
 *  cell of the swash, and then buries again in four puffs of sand. The first dig-in is spread over the whole buried range from the
 *  crab's own random, so a bed of six never surfaces in step.
 *
 *  <p>The hop is the ONLY way it moves, and it is bounded two ways. It goes only to a cell the swash rule accepts
 *  ({@code MobSpawns.inSwash}: wet sand within two blocks under the sea and one over it, on a BEACH column), so no crab ever walks
 *  inland or onto rock; and it is chosen through {@link Spots} (a ring scan from a random angle, a softmax over what is free, a
 *  claim of one crab to a cell) and rejects a cell with another crab already on it, so a bed spreads along the strand and never
 *  stacks on one block. The target is a point inside the cell ({@code Spots.jitter}), not its centre.
 *
 *  <h2>Life</h2>
 *  Every {@link FlatSprite#CHECK_EVERY} ticks it checks that the block under it is still wet sand ({@code MobSpawns.wetSand}: a
 *  beach whose water has gone, or a dug-out cell, ends it); a hard {@link #MAX_AGE} ends one that never lost its sand, so the
 *  stock's 24 are always a fresh lot. It leaves at once (no leaving frames: a crab simply is not there).
 *
 *  <p>EATEN: the duck on the shore takes a SURFACED crab ({@link #takeableBy}: OUT, alive, and listed in
 *  {@code #realistic_worldgen:eats/mole_crab}); a buried one cannot be taken. (The heron's food-web row for it exists, but the
 *  heron's own hunt reaches only living prey: see the card report.) PLAYER: right-click with an EMPTY hand picks it up as the
 *  {@code mole_crab} item (bait: {@code #realistic_worldgen:fishing_bait}; not food); a hit discards it with no item.
 *
 *  <p>BUDGET: per tick one counter. Once per cycle (at most every 300 ticks) one Spots scan of at most 16 columns and a box query
 *  of one block; no scan any other time. The stock's pool is {@code SmallFaunaBudget.MOLE_CRABS}. */
public class MoleCrab extends FlatSprite {
    /** Ticks buried between two surfacings, and ticks out. */
    public static final int BURIED_MIN=300,BURIED_MAX=800,OUT_MIN=30,OUT_MAX=60;
    /** How far it hops, blocks (the Chebyshev ring the {@link Spots} scan walks), and how many cells above and below it looks. */
    public static final int HOP_MIN=1,HOP_MAX=2,HOP_UP_DOWN=1;
    /** How many candidate cells one hop looks at (the scan stops at 4 r^2 = 16 columns anyway). */
    public static final int HOP_CANDIDATES=16;
    /** A crab that never lost its sand ends after this many ticks (20 minutes). */
    public static final int MAX_AGE=24000;
    /** Sand puffs thrown when it digs in. */
    public static final int PUFFS=4;
    /** The {@link Spots.Claims} kind of a crab's cell: one crab to a cell. */
    public static final byte CLAIM_KIND=25;
    /** The size of the box (blocks, centred on a cell) in which another crab counts as being on that cell. */
    public static final double CROWD_BOX=.75;

    private int timer,hopAt=-1;

    public MoleCrab(EntityType<? extends MoleCrab> type,Level level) {
        super(type,level);
        life=MAX_AGE;
        setAlt(false);
        // the first surfacing is spread over the whole buried range, so a bed does not come up together
        timer=1+random.nextInt(BURIED_MAX);
    }

    // ---------------------------------------------------------------- the pure rules (a test calls these)

    /** Ticks buried before the next surfacing: {@link #BURIED_MIN}..{@link #BURIED_MAX}. */
    public static int buriedFor(RandomSource random) {return BURIED_MIN+random.nextInt(BURIED_MAX-BURIED_MIN+1);}
    /** Ticks out: {@link #OUT_MIN}..{@link #OUT_MAX}. */
    public static int outFor(RandomSource random) {return OUT_MIN+random.nextInt(OUT_MAX-OUT_MIN+1);}
    /** The timer value (counting down) at which the hop is made: the middle of the time out, so it scuttles while it is up. */
    public static int hopAtOf(int outTicks) {return outTicks/2;}
    /** Whether {@code to} is a legal hop from {@code from}: one to two blocks along the ground (never the same column). */
    public static boolean hopRange(BlockPos from,BlockPos to) {
        int dx=to.getX()-from.getX(),dz=to.getZ()-from.getZ();
        int d2=dx*dx+dz*dz;
        return d2>=HOP_MIN*HOP_MIN&&d2<=HOP_MAX*HOP_MAX+1&&Math.abs(to.getY()-from.getY())<=HOP_UP_DOWN;
    }
    /** The check of 2.19: it stays while the block under it is still wet sand. */
    public static boolean stays(boolean wetSandUnder) {return wetSandUnder;}
    /** Whether a hunter may take it: it is OUT, alive and not leaving, and the eats tag lists the hunter. */
    public static boolean takeable(boolean alive,boolean leaving,boolean out,boolean listed) {return alive&&!leaving&&out&&listed;}

    // ---------------------------------------------------------------- seams (the tests' level has no planet and no data tags)

    /** Whether the block under {@code at} is wet sand. */
    protected boolean wetSandUnder(BlockPos at) {return MobSpawns.wetSand(level(),at.below());}
    /** Whether {@code cell} (the air or water cell above the sand) is a cell of the swash a crab may hop to. */
    protected boolean swashAt(BlockPos cell) {return MobSpawns.inSwash(level(),cell);}
    /** Whether another crab is already on or beside this cell. */
    protected boolean crabNear(BlockPos cell) {
        var box=new net.minecraft.world.phys.AABB(cell).inflate(CROWD_BOX-.5,.5,CROWD_BOX-.5);
        return !level().getEntitiesOfClass(MoleCrab.class,box,other->other!=this&&other.isAlive()).isEmpty();
    }
    /** HOOK: {@code count} sand puffs where it digs in. Server side only. */
    protected void puff(int count) {
        if(!(level() instanceof ServerLevel server)) return;
        var under=server.getBlockState(blockPosition().below());
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,under),getX(),getY()+.05,getZ(),count,.12,.02,.12,.03);
    }

    // ---------------------------------------------------------------- the cycle (server side)

    /** True while it is OUT (the whole carapace on the sand). */
    public boolean out() {return alt();}
    /** Ticks until its next change of state. */
    public int timer() {return timer;}

    @Override public void tick() {
        super.tick();
        var level=level();
        if(level==null||level.isClientSide()||isRemoved()||leaving()) return;
        step();
    }

    /** One server tick of the cycle. Public so a test drives it. */
    public void step() {
        if(alt()&&timer==hopAt) hop();
        if(--timer>0) return;
        if(alt()) bury(); else surface();
    }

    private void surface() {
        setAlt(true);
        timer=outFor(random);
        hopAt=hopAtOf(timer);
    }

    private void bury() {
        setAlt(false);
        hopAt=-1;
        timer=buriedFor(random);
        puff(PUFFS);
    }

    /** The one hop of a cycle: to a free cell of the swash 1 to 2 blocks off, or nowhere if there is none (it stays and still buries). */
    private void hop() {
        var cell=hopTarget();
        if(cell==null) return;
        var env=new Spots.LevelEnv(level());
        // the point inside the sand block's top face, not its centre
        var point=Spots.jitter(env,cell.below(),random,.3);
        relocate(new Vec3(point.x,point.y,point.z));
    }

    /** The cell (above the wet sand) it hops to, or null. Chosen through {@link Spots}: random ring start, softmax over the free
     *  cells, one crab to a cell, a cell with a crab on it refused. */
    protected BlockPos hopTarget() {
        var level=level();
        var here=blockPosition();
        var env=new Spots.LevelEnv(level);
        var claims=Spots.Claims.of(level);
        long now=level.getGameTime();
        var cells=Spots.scan(env,here.below(),HOP_MAX,HOP_UP_DOWN,random,sand->{
            var cell=sand.above();
            return hopRange(here,cell)&&swashAt(cell)&&!crabNear(cell);
        },HOP_CANDIDATES);
        // a little farther is a little better (it rides the wave a bit up the strand), the same level is better than another; the
        // softmax over the best eight keeps the choice loose, and a cell another crab holds is skipped
        var got=Spots.pick(random,cells,sand->-Math.abs(sand.getY()-(here.getY()-1))+.4*Math.sqrt(sand.distSqr(here.below())),1.0,
                sand->claims.free(sand,CLAIM_KIND,getUUID(),1,now));
        if(got==null||!claims.claim(got,CLAIM_KIND,getUUID(),1,now)) return null;
        return got.above();
    }

    // ---------------------------------------------------------------- the server's check

    @Override protected void periodic() {
        if(!stays(wetSandUnder(blockPosition()))) leave();
    }
    /** A crab is simply gone: no leaving frames. */
    @Override protected int leaveTicks() {return 0;}

    @Override public void remove(RemovalReason reason) {
        if(level()!=null&&!level().isClientSide()) Spots.Claims.of(level()).releaseAll(getUUID());
        super.remove(reason);
    }

    // ---------------------------------------------------------------- food, the player

    /** The hunters in {@code #realistic_worldgen:eats/mole_crab} take it, only while it is OUT. */
    @Override public boolean takeableBy(PathfinderMob hunter) {
        return takeable(isAlive(),leaving(),alt(),FaunaTags.eats(FoodWeb.MOLE_CRAB,hunter));
    }
    @Override public float worth() {return .15F;}

    /** HOOK: the soft sand sound of a pick-up (vanilla's, no voice of its own: 2.0.6). */
    public static SoundEvent pickSound() {return WildlifeSounds.MOLE_CRAB_PICK;}

    /** The item a pick-up gives. */
    public static ItemStack picked() {return new ItemStack(MoleCrabContent.MOLE_CRAB_ITEM);}

    /** An empty hand, or a hand already holding mole crabs (the first one picked up lands in the selected slot, and a stack of bait is
     *  gathered one crab after another). Anything else in the hand passes. */
    public static boolean canPickWith(ItemStack held) {return held.isEmpty()||held.is(MoleCrabContent.MOLE_CRAB_ITEM);}

    /** Right-click with an EMPTY hand: the crab goes into the player's inventory as the {@code mole_crab} item, buried or not (digging
     *  bait out of the wet sand is the old way). A hand with something else in it passes. */
    @Override public InteractionResult interact(Player player,InteractionHand hand,Vec3 location) {
        if(leaving()||!isAlive()||!canPickWith(player.getItemInHand(hand))) return InteractionResult.PASS;
        if(!level().isClientSide()) {
            var stack=picked();
            if(!player.getInventory().add(stack)&&level() instanceof ServerLevel server) player.spawnAtLocation(server,stack);
            level().playSound(null,getX(),getY(),getZ(),pickSound(),SoundSource.NEUTRAL,.4F,1.2F);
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

    @Override public boolean isPickable() {return isAlive()&&!leaving();}
    @Override public boolean isAttackable() {return true;}
    @Override public boolean canBeHitByProjectile() {return false;}
}
