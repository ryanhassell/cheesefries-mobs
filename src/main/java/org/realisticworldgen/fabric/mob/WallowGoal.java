package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** BIG FAUNA BF-B1 (1.2, 2.5). THE DUST WALLOW: once a day a bison walks to a bare patch (or, failing that, a flat grass spot),
 *  lies down, rolls on its back, kicks and gets up, and leaves a round bare patch that vanilla grass spread greens over again.
 *
 *  <p><b>Where.</b> {@link #findSpot}: a bare dirt cell within {@link #REACH} first, else a flat natural grass spot; either way ONE
 *  cell, claimed with capacity 1 ({@link #CLAIM}, {@link LooseSpots#nearby}), so a herd that is due on the same morning spreads over
 *  the meadow instead of stacking on the nearest patch.
 *  Animals that also use mud can pick a clear mud bed in the bare-ground search. They walk to its centre and
 *  throw the wet soil a shorter distance. The mud bath never edits the bed.
 *
 *  <p><b>What changes.</b> A bare dirt spot changes nothing. On grass, the cell and its four neighbours (a 3x3 minus the corners,
 *  {@link #patch}: five blocks) of {@code grass_block} become plain {@code minecraft:dirt}, and ONLY through {@link NaturalSite}:
 *  {@code mobGriefing} on, every block within 3 natural, the per-chunk and per-day {@link #QUOTA} not reached. A refused wallow is
 *  still rolled (the animal does not know), it just leaves no mark. Vanilla grass spread regrows the dirt; a {@link SiteLedger}
 *  revert is booked {@link #REGROW} ticks out as the backstop, and it does not touch a block a player changed since.
 *
 *  <p><b>Once a day per bison.</b> The animal keeps {@code nextWallow} (a game time); {@link #due} is the whole rule. Dust is sent
 *  only when a player is within {@link #DUST_NEAR}.
 *
 *  <p>The stages of the roll are {@link #stage}, a pure function of the tick, and the animal syncs the tick so the model plays the
 *  same stage the server does. Generic over the animal (it asks {@link Wallower}); nothing here names the bison. */
public final class WallowGoal extends Goal {
    /** BF claim kinds start at 64 (MORE-FAUNA G0 1.1). */
    public static final byte CLAIM=64;
    public static final int CAPACITY=1;
    /** How far it looks for a spot, up and down, and the least time between two looks when it is due. */
    public static final int REACH=16,DY=3,LOOK_EVERY=40;
    /** A bison due for a wallow starts one on a look with this chance (1 in n): on average a few minutes after it is due. */
    public static final int ONE_IN=6;
    /** Ticks of the roll in all, and where each stage ends: lie down, roll onto the back, kick, rise. */
    public static final int TOTAL=160,LIE_END=30,ROLL_END=80,KICK_END=120;
    /** The patch is made at this tick of the roll (the back is on the ground). */
    public static final int PATCH_AT=60;
    public static final long DAY_TICKS=SiteLedger.DAY_TICKS;
    /** Dust is sent only to players this near. */
    public static final double DUST_NEAR=48;
    /** The backstop revert: two days, so it greens over "in a day or two" even where grass spread cannot reach it. */
    public static final long REGROW=2*DAY_TICKS;
    /** One wallow patch per chunk per day, three per level per day. */
    public static final NaturalSite.Quota QUOTA=new NaturalSite.Quota("wallow",1,3);
    public static final String LEDGER_KIND="wallow";

    public enum Stage {LIE,ROLL,KICK,RISE}

    /** What an animal that wallows tells the goal and the model. */
    public interface Wallower {
        /** The game time before which it will not wallow again. */
        long nextWallow();
        void setNextWallow(long time);
        /** The tick of the roll in progress, or -1 when none (the animal syncs it). */
        void setWallowTick(int tick);
        /** Whether it is calm enough to lie down (no fright, no threat). */
        boolean calm();
        /** Whether it is the kind that may wallow (an adult). */
        boolean mayWallow();
        /** Allow a mud bath in the same daily slot as a dust roll. */
        default boolean usesMud() {return false;}
    }

    private final PathfinderMob mob;
    private final Wallower who;
    private final double speed;
    private BlockPos spot;
    private Spots.Approach mud;
    private Spots.Claims claims;
    private int look,tick,walked;
    private boolean rolling,done;

    public WallowGoal(PathfinderMob mob,Wallower who,double speed) {
        this.mob=mob;this.who=who;this.speed=speed;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
        look=mob.getRandom().nextInt(LOOK_EVERY);
    }

    // ---------------------------------------------------------------- the pure rules (a test calls these)

    /** The whole of "once a day": due once the game time has reached the animal's own next time. */
    public static boolean due(long now,long nextWallow) {return now>=nextWallow;}
    /** The next time after a wallow at {@code now}: a day, and a little more from the roll so a herd drifts apart. */
    public static long next(long now,int jitter) {return now+DAY_TICKS+Math.max(0,jitter);}
    /** The five GROUND blocks of the patch round {@code ground}: a 3x3 minus its four corners. */
    public static List<BlockPos> patch(BlockPos ground) {
        var cells=new ArrayList<BlockPos>(5);
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
            if(dx!=0&&dz!=0) continue;
            cells.add(ground.offset(dx,0,dz));
        }
        return cells;
    }
    /** The stage of the roll at {@code tick} (0 to {@link #TOTAL}); null outside it. */
    public static Stage stage(int tick) {
        if(tick<0||tick>=TOTAL) return null;
        if(tick<LIE_END) return Stage.LIE;
        if(tick<ROLL_END) return Stage.ROLL;
        if(tick<KICK_END) return Stage.KICK;
        return Stage.RISE;
    }
    /** The patch itself, pure over the verdict: nothing at all unless the {@link NaturalSite} verdict is OK; then every grass
     *  block of {@code ground} is handed to {@code toDirt}. Returns how many were changed. */
    public static int apply(NaturalSite.Verdict verdict,List<BlockPos> ground,Predicate<BlockPos> isGrass,Consumer<BlockPos> toDirt) {
        if(verdict==null||!verdict.ok()) return 0;
        int changed=0;
        for(var p:ground) if(isGrass.test(p)) {toDirt.accept(p);changed++;}
        return changed;
    }
    /** Whether any block of the patch is grass (a bare spot changes nothing, so it asks nothing of {@link NaturalSite}). */
    public static boolean anyGrass(List<BlockPos> ground,Predicate<BlockPos> isGrass) {
        for(var p:ground) if(isGrass.test(p)) return true;
        return false;
    }

    /** A bare spot: dirt or coarse dirt under the cell, air in it and above. {@code at} is the standing cell. */
    public static boolean bare(LevelReader level,BlockPos at) {
        return bareOrMud(level,at,null);
    }
    /** Check the wider footprint only on actual mud. The ordinary dust search reads no extra cells. */
    static boolean bareOrMud(LevelReader level,BlockPos at,Predicate<BlockPos> mudReady) {
        var under=level.getBlockState(at.below());
        if(mudReady!=null&&under.is(Blocks.MUD)) return mudReady.test(at)&&mudPad(level,at);
        return (under.is(Blocks.DIRT)||under.is(Blocks.COARSE_DIRT))&&clear(level.getBlockState(at))&&clear(level.getBlockState(at.above()));
    }
    /** Mud is lower than dirt. Require a level bed under the whole roll, with two open blocks above it. */
    static boolean mudPad(LevelReader level,BlockPos at) {
        var cursor=new BlockPos.MutableBlockPos();
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
            cursor.setWithOffset(at,dx,-1,dz);
            if(!level.getBlockState(cursor).is(Blocks.MUD)
                    ||!level.getBlockState(cursor.move(0,1,0)).isAir()
                    ||!level.getBlockState(cursor.move(0,1,0)).isAir()) return false;
        }
        return true;
    }
    /** A flat natural grass spot: grass under the cell and its four neighbours, all at one height, with room above each. */
    public static boolean flatGrass(LevelReader level,BlockPos at) {
        for(var p:patch(at)) {
            if(!level.getBlockState(p.below()).is(Blocks.GRASS_BLOCK)) return false;
            if(!clear(level.getBlockState(p))||!clear(level.getBlockState(p.above()))) return false;
        }
        return true;
    }
    private static boolean clear(BlockState state) {return state.isAir()||state.canBeReplaced()&&state.getFluidState().isEmpty();}

    /** How far from the animal a flat-grass search may be centred, and how wide each search is: a herd that is due on the same morning
     *  spreads over the meadow instead of stacking on the first spot a ring scan finds. */
    public static final int JITTER=10,NEAR=6,TRIES=3;

    /** The destination: a bare dirt cell if one is free, else a flat grass spot, each claimed with capacity 1. Bare dirt is rare, so
     *  it is searched once over the whole reach; grass is everywhere, so it is searched round a few points chosen at random about the
     *  animal (a jittered centre each, never the nearest spot). Null when none. */
    public static BlockPos findSpot(Spots.Env env,Spots.Claims claims,UUID who,BlockPos from,RandomSource random,
                                    Predicate<BlockPos> bare,Predicate<BlockPos> flat,long now) {
        var found=LooseSpots.nearby(env,claims,CLAIM,CAPACITY,who,from,REACH,DY,random,bare,now);
        if(found!=null) return found;
        for(int attempt=0;attempt<TRIES;attempt++) {
            var centre=from.offset(random.nextInt(2*JITTER+1)-JITTER,0,random.nextInt(2*JITTER+1)-JITTER);
            found=LooseSpots.nearby(env,claims,CLAIM,CAPACITY,who,centre,NEAR,DY,random,flat,now);
            if(found!=null&&Math.abs(found.getX()-from.getX())<=REACH&&Math.abs(found.getZ()-from.getZ())<=REACH) return found;
            if(found!=null) claims.release(found,CLAIM,who);
        }
        return null;
    }

    // ---------------------------------------------------------------- the goal

    /** A chunk ticket can precede the terrain. Include the neighbours a grass or natural-site check will read. */
    private static boolean ready(ServerLevel level,BlockPos at,int margin) {
        var chunks=level.getChunkSource();
        int lastX=(at.getX()+margin)>>4,lastZ=(at.getZ()+margin)>>4;
        for(int x=(at.getX()-margin)>>4;x<=lastX;x++)
            for(int z=(at.getZ()-margin)>>4;z<=lastZ;z++)
                if(chunks.getChunkNow(x,z)==null) return false;
        return true;
    }

    private boolean atSpot() {
        if(mud!=null) return onMud(mob.position(),mud.target());
        double dx=spot.getX()+.5-mob.getX(),dz=spot.getZ()+.5-mob.getZ();
        return dx*dx+dz*dz<=1.8&&Math.abs(mob.getY()-spot.getY())<=.5;
    }
    static boolean onMud(Vec3 feet,Vec3 centre) {
        return Spots.arrived(feet,centre,.5)&&Math.abs(feet.y-centre.y)<=.2;
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!mob.isAlive()||mob.isPassenger()||!who.mayWallow()) return false;
        if(--look>0) return false;
        look=LOOK_EVERY+mob.getRandom().nextInt(20);
        var level=(ServerLevel)mob.level();
        if(!due(level.getGameTime(),who.nextWallow())) return false;
        if(!who.calm()||mob.isInWater()||!mob.onGround()||mob.getRandom().nextInt(ONE_IN)!=0) return false;
        // By day only: a herd lies down to roll in the light.
        if(!level.isBrightOutside()) return false;
        var local=Spots.Claims.of(level);
        var env=new Spots.LevelEnv(level);
        Predicate<BlockPos> mudReady=who.usesMud()?c->ready(level,c,1):null;
        spot=findSpot(env,local,mob.getUUID(),mob.blockPosition(),mob.getRandom(),
                c->ready(level,c,0)&&bareOrMud(level,c,mudReady),c->ready(level,c,1)&&flatGrass(level,c),level.getGameTime());
        if(spot==null) return false;
        claims=local;
        if(mudReady!=null&&level.getBlockState(spot.below()).is(Blocks.MUD))
            mud=Spots.approach(mob,Vec3.atBottomCenterOf(spot),speed);
        return true;
    }
    @Override public boolean canContinueToUse() {
        if(spot==null||done||!mob.isAlive()||mob.isPassenger()||!who.mayWallow()||!who.calm()
                ||!(mob.level() instanceof ServerLevel level)||claims!=Spots.Claims.of(level)) return false;
        // Allow detours to the corners of the search square, but never a distant walk back after teleporting.
        return (rolling?atSpot()&&mob.onGround()&&!mob.isInWater():walked<400&&spot.closerThan(mob.blockPosition(),2*REACH))
                &&(mud==null?ready(level,spot,0):!mob.isInWater()&&ready(level,spot,1)&&mudPad(level,spot));
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {tick=0;walked=0;rolling=false;done=false;}
    @Override public void stop() {
        if(spot==null) return;
        claims.release(spot,CLAIM,mob.getUUID());
        // A wallow that was interrupted is not made up for the next hour: due again in a quarter of a day.
        if(rolling&&!done) who.setNextWallow(mob.level().getGameTime()+DAY_TICKS/4);
        who.setWallowTick(-1);
        spot=null;claims=null;mud=null;rolling=false;done=false;tick=0;
        mob.getNavigation().stop();
    }

    @Override public void tick() {
        // Running-only selector ticks skip continuation. The walk alone can outlast a claim.
        if(!canContinueToUse()||!claims.refresh(spot,CLAIM,mob.getUUID(),mob.level().getGameTime())) {stop();return;}
        var level=(ServerLevel)mob.level();
        if(!rolling) {
            walked++;
            if(!atSpot()) {
                if(mud!=null) {
                    if(mud.tick()!=Spots.State.MOVING) stop();
                    return;
                }
                if(mob.getNavigation().isDone()||walked%20==0)
                    Spots.Mover.of(mob).pathTo(spot,speed);
                return;
            }
            if(!mob.onGround()||mob.isInWater()) {stop();return;}
            rolling=true;tick=0;
            mob.getNavigation().stop();
        }
        mob.getNavigation().stop();
        who.setWallowTick(tick);
        if(tick==PATCH_AT&&mud==null) makePatch(level);
        if(tick%10==5&&stage(tick)!=Stage.LIE&&stage(tick)!=Stage.RISE&&level.hasNearbyAlivePlayer(mob.getX(),mob.getY(),mob.getZ(),DUST_NEAR)) {
            var shown=level.getBlockState(spot.below());
            if(shown.isAir()) shown=Blocks.DIRT.defaultBlockState();
            double spread=mud==null?.8:.55;
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,shown),mob.getX(),mob.getY()+.2,mob.getZ(),
                    6,spread,.1,spread,mud==null?.03:.015);
        }
        if(++tick>=TOTAL) {
            who.setNextWallow(next(level.getGameTime(),mob.getRandom().nextInt(2400)));
            done=true;      // canContinueToUse turns false; stop() releases the claim
            who.setWallowTick(-1);
        }
    }

    /** The patch: only if some of it is grass, only through {@link NaturalSite#claim}, and booked for the backstop revert. */
    private void makePatch(ServerLevel level) {
        if(!ready(level,spot,NaturalSite.RADIUS)) return;
        var ground=patch(spot.below());
        if(!anyGrass(ground,p->level.getBlockState(p).is(Blocks.GRASS_BLOCK))) return;
        var verdict=NaturalSite.claim(level,spot.below(),QUOTA);
        var ledger=SiteLedger.of(level);
        var dirt=Blocks.DIRT.defaultBlockState();
        long due=level.getGameTime()+REGROW;
        apply(verdict,ground,p->level.getBlockState(p).is(Blocks.GRASS_BLOCK),p->{
            var was=level.getBlockState(p);
            level.setBlock(p,dirt,3);
            ledger.schedule(p,dirt,was,due,LEDGER_KIND);
        });
    }
}
