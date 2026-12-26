package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdBehaviour;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.EggClock;
import org.realisticworldgen.fabric.bird.NestLedger;
import org.realisticworldgen.fabric.bird.Nests;
import org.realisticworldgen.fabric.bird.OstrichClutch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;

/** BIRDS-NESTS 2.8 (BN-10). WHO EATS THE EGGS: a squirrel in the trees, a fox on the ground at night.
 *
 *  A raid is rare by construction, and every part of that is a rule in the pure core below, not a hope:
 *  <ul>
 *  <li>LEDGER ONLY. The raider asks {@link NestLedger#nearLive} for nests within {@link #RANGE}; it never scans blocks. An
 *      empty ledger costs one early return every {@link #LOOK_EVERY} ticks.</li>
 *  <li>ONE EGG. A raid takes exactly one egg, and the nest is left with the rest.</li>
 *  <li>ONCE A DAY PER NEST. The ledger's {@code lastRaid} is the per-nest cooldown ({@link #DAY} ticks), whoever raided.</li>
 *  <li>NEVER A SITTING PARENT. A parent on the eggs is a nest nobody robs; the parent that is away is the opening.</li>
 *  <li>NEVER A CHICK. Nestlings (the nest block's last hatch stage) are not eggs.</li>
 *  <li>EACH ITS OWN NESTS. The squirrel takes tree nests (platform, cup, hollow); the fox ground nests (scrape, mound,
 *      crevice, burrow). A fox does not climb, a squirrel does not dig.</li>
 *  <li>SATIATED. After a meal the raider rests {@link #SATIATED} ticks; a stocked (AB-2b) animal writes no block.</li>
 *  <li>LOOSE. The nest is picked by a softmax over distance with a claim on it (two raiders never go for one nest) and the
 *      raider walks to a jittered point beside it, not to the nest cell.</li>
 *  </ul>
 *
 *  The goal below is the fox's. The squirrel is a scripted climber (its own errands, bark and bursts, no navigation), so
 *  it asks the SAME pure rules ({@link #choose}, {@link #raid}) from its own RAID errand instead of running this goal. */
public final class EggRaidGoal extends Goal {
    /** How often a raider looks, how far, and how long one nest is safe once raided (one game day). */
    public static final int LOOK_EVERY=160,RANGE=12,DAY=24000;
    /** How long it works at the nest, how far it will walk before it gives up, and how long it rests after a meal. */
    public static final int EAT_TICKS=40,GIVE_UP=500,SATIATED=6000;
    /** How close it must be to take an egg, horizontally and vertically. */
    public static final double REACH=2.6,REACH_UP=2.5;
    /** The {@link Spots.Claims} kind: a raider holds the nest it is going for. */
    public static final byte CLAIM=(byte)'R';

    /** Who raids, and which nests it can get at. */
    public enum Raider {
        SQUIRREL(BirdNestBlock.Kind.PLATFORM,BirdNestBlock.Kind.CUP,BirdNestBlock.Kind.HOLLOW),
        FOX(BirdNestBlock.Kind.SCRAPE,BirdNestBlock.Kind.MOUND,BirdNestBlock.Kind.CREVICE,BirdNestBlock.Kind.BURROW);
        private final Set<BirdNestBlock.Kind> nests;
        Raider(BirdNestBlock.Kind first,BirdNestBlock.Kind... more) {nests=EnumSet.of(first,more);}
        public boolean takes(BirdNestBlock.Kind kind) {return nests.contains(kind);}
        /** The fox works at night; the squirrel by day (its own day already sends it to its den at night). */
        public boolean active(long dayTime) {return this==FOX?night(dayTime):!night(dayTime);}
    }

    /** Dark enough for a fox to be out: from dusk to just before dawn. */
    public static boolean night(long dayTime) {
        long t=Math.floorMod(dayTime,24000L);
        return t>=13000&&t<=23500;
    }

    // ---------------------------------------------------------------------------------------------- the pure rules

    /** Whether this raider may take an egg from this nest now. {@code entry} is the ledger's knowledge of it. */
    public static boolean eligible(Raider raider,NestLedger.Entry entry,BlockState state,boolean parentSitting,long now) {
        if(entry==null||entry.planned()) return false;
        if(!Nests.anyNest(state)||!raider.takes(Nests.kindOf(state))) return false;
        if(Nests.eggs(state)<=0) return false;
        if(Nests.hatch(state)>=EggClock.NESTLINGS) return false; // never a chick
        if(parentSitting) return false;
        return entry.lastRaid()==Long.MIN_VALUE||now-entry.lastRaid()>=DAY;
    }

    /** The nest this raider goes for, or null: the eligible ones among {@code hits}, a softmax over how near they are,
     *  skipping any another raider already holds ({@code free}). */
    public static BlockPos choose(Raider raider,List<NestLedger.Hit> hits,BlockPos from,Function<BlockPos,BlockState> states,
                                  Predicate<BlockPos> parentSitting,long now,RandomSource random,Predicate<BlockPos> free) {
        var ok=new ArrayList<BlockPos>();
        for(var hit:hits) {
            if(eligible(raider,hit.entry(),states.apply(hit.pos()),parentSitting.test(hit.pos()),now)) ok.add(hit.pos());
        }
        return Spots.pick(random,ok,p->-Math.sqrt(p.distSqr(from)),4.0,free);
    }

    /** Takes the egg from the ledger's point of view: null when the rules refuse, else the nest as it is left (one egg
     *  fewer) with the raid written into the ledger. The world is written by {@link #raid}. */
    public static BlockState take(Raider raider,NestLedger ledger,BlockPos pos,BlockState state,boolean parentSitting,long now) {
        var next=afterRaid(raider,ledger,pos,state,parentSitting,now);
        if(next!=null) ledger.raided(pos,now);
        return next;
    }
    private static BlockState afterRaid(Raider raider,NestLedger ledger,BlockPos pos,BlockState state,boolean parentSitting,long now) {
        if(!eligible(raider,ledger.get(pos,now),state,parentSitting,now)) return null;
        return Nests.withEggs(state,Nests.eggs(state)-1);
    }

    // ---------------------------------------------------------------------------------------------- the live world

    private static final Set<Entity> RAIDING=Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    /** Whether this animal is out after eggs right now: the nest's owners treat it as an intruder first (DefendNestGoal). */
    public static boolean raiding(Entity entity) {return RAIDING.contains(entity);}
    public static void setRaiding(Entity entity,boolean on) {if(on) RAIDING.add(entity); else RAIDING.remove(entity);}

    /** Whether a parent is sitting on this nest (or its mate): the one bird that makes a raid impossible. */
    public static boolean parentSitting(ServerLevel level,BlockPos nest) {
        return !level.getEntitiesOfClass(Mob.class,new AABB(nest).inflate(5),
                m->m.isAlive()&&(m instanceof BirdBehaviour.Nester n&&n.sitting()&&nest.equals(n.nest())
                        ||m instanceof OstrichClutch.Bird bird&&bird.guarding(nest))).isEmpty();
    }

    /** Takes one egg from the nest at {@code pos} for {@code mob} if the rules allow: writes the block, the ledger and the
     *  sounds. False when nothing was taken. */
    public static boolean raid(Mob mob,Raider raider,BlockPos pos) {
        if(LandStock.stocked(mob)) return false; // AB-2b: a stocked animal writes no block
        if(!(mob.level() instanceof ServerLevel level)||!mob.isAlive()||mob.isPassenger()
                ||!NaturalSite.griefing(level)||!level.hasChunkAt(pos)) return false;
        var centre=Vec3.atCenterOf(pos);
        double dx=mob.getX()-centre.x,dz=mob.getZ()-centre.z;
        // Squirrels reach from the bark. Foxes stand beside the nest.
        if(raider==Raider.SQUIRREL?mob.position().distanceToSqr(centre)>9:
                dx*dx+dz*dz>REACH*REACH||Math.abs(mob.getY()-centre.y)>REACH_UP) return false;
        long now=level.getGameTime();
        var state=level.getBlockState(pos);
        var ledger=NestLedger.of(level);
        var next=afterRaid(raider,ledger,pos,state,parentSitting(level,pos),now);
        if(next==null||!level.setBlock(pos,next,3)) return false;
        ledger.raided(pos,now);
        NestLedger.touch(level,pos);
        float pitch=raider==Raider.SQUIRREL?1.5F:1.0F;
        level.playSound(null,pos,SoundEvents.TURTLE_EGG_CRACK,SoundSource.NEUTRAL,.8F,pitch);
        level.levelEvent(2001,pos,Block.getId(Blocks.TURTLE_EGG.defaultBlockState()));
        level.playSound(null,pos,SoundEvents.FOX_EAT,SoundSource.NEUTRAL,.6F,pitch+.2F);
        return true;
    }

    // ---------------------------------------------------------------------------------------------- the fox's goal

    private final PathfinderMob mob;
    private final Raider raider;
    private final double speed;
    private final BooleanSupplier able;
    private BlockPos nest;
    /** The raid is over (it ate, or gave up): the goal ends and {@link #stop} releases the claim, which needs {@code nest} still set. */
    private boolean done;
    private Spots.Approach approach;
    private int look,eat,walking;
    private long nextRaid;
    private boolean fled;

    /** @param able the cheap question asked before any look: awake, not a cub, not busy. */
    public EggRaidGoal(PathfinderMob mob,Raider raider,double speed,BooleanSupplier able) {
        this.mob=mob;this.raider=raider;this.speed=speed;this.able=able;
        look=mob.getRandom().nextInt(LOOK_EVERY);
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(LandStock.stocked(mob)) return false; // AB-2b: a stocked animal writes no block
        if(mob.level().isClientSide()||!able.getAsBoolean()) return false;
        if(--look>0) return false;
        look=LOOK_EVERY+mob.getRandom().nextInt(LOOK_EVERY);
        var level=(ServerLevel)mob.level();
        long now=level.getGameTime();
        if(now<nextRaid||!raider.active(level.getDefaultClockTime())) return false;
        var hits=NestLedger.nearLive(level,mob.blockPosition(),RANGE);
        if(hits.isEmpty()) return false;
        var claims=Spots.Claims.of(level);
        var who=mob.getUUID();
        // A ledger entry remains valid through unload. Do not resolve its block until the chunk returns.
        var pick=choose(raider,hits,mob.blockPosition(),
                p->level.hasChunkAt(p)?level.getBlockState(p):Blocks.AIR.defaultBlockState(),
                p->level.hasChunkAt(p)&&parentSitting(level,p),now,mob.getRandom(),
                p->claims.free(p,CLAIM,who,1,now));
        if(pick==null||!claims.claim(pick,CLAIM,who,1,now)) return false;
        nest=pick;
        return true;
    }
    @Override public boolean canContinueToUse() {return continues(nest!=null,done,fled,walking);}
    /** Whether the raid goes on: it has a nest and has neither finished, fled nor walked too long. Pure, for the test. */
    static boolean continues(boolean hasNest,boolean done,boolean fled,int walking) {return hasNest&&!done&&!fled&&walking<GIVE_UP;}
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void start() {
        eat=0;walking=0;fled=false;done=false;
        setRaiding(mob,true);
        var env=new Spots.Env() {
            @Override public double topY(BlockPos p) {return p.getY();}
            @Override public boolean openAt(double x,double y,double z) {return true;}
        };
        // A point beside the nest, not the nest cell: a fox on a scrape would trample it, and two foxes never share a cell.
        approach=Spots.approach(mob,Spots.jitter(env,nest,mob.getRandom(),1.6),speed);
    }
    @Override public void stop() {
        setRaiding(mob,false);
        if(nest!=null) Spots.Claims.of(mob.level()).release(nest,CLAIM,mob.getUUID());
        nest=null;approach=null;
        mob.getNavigation().stop();
    }

    @Override public void tick() {
        // requiresUpdateEveryTick: on an odd tick the continue check is skipped, so a raid that ended (bite, gave up or
        // fled) on the tick before must not bite or reset nextRaid a second time.
        if(nest==null||done||fled) return;
        var level=(ServerLevel)mob.level();
        long now=level.getGameTime();
        if(!level.hasChunkAt(nest)) {done=true;return;}
        // A parent that comes at it ends the raid: it flees and does not come back for a while.
        if(mob.hurtTime>0||defended(level)) {
            fled=true;nextRaid=now+SATIATED/2;
            return;
        }
        Spots.Claims.of(level).claim(nest,CLAIM,mob.getUUID(),1,now);
        mob.getLookControl().setLookAt(nest.getX()+.5,nest.getY()+.5,nest.getZ()+.5);
        var centre=Vec3.atCenterOf(nest);
        double dx=mob.getX()-centre.x,dz=mob.getZ()-centre.z;
        if(dx*dx+dz*dz<=REACH*REACH&&Math.abs(mob.getY()-centre.y)<=REACH_UP) {
            mob.getNavigation().stop();
            if(++eat<EAT_TICKS) return;
            // The rules are asked again at the bite: a parent may have come back, the egg may be gone.
            nextRaid=now+(raid(mob,raider,nest)?SATIATED:600);
            done=true;
            return;
        }
        walking++;
        if(approach!=null&&approach.tick()==Spots.State.GAVE_UP) {nextRaid=now+600;done=true;}
    }

    /** Whether the nest's owner is coming at this raider. */
    private boolean defended(ServerLevel level) {
        var me=mob;
        return !level.getEntitiesOfClass(Mob.class,new AABB(nest).inflate(8),
                m->m.isAlive()&&m.getTarget()==me&&m instanceof BirdBehaviour.Nester n&&nest.equals(n.nest())).isEmpty();
    }
}
