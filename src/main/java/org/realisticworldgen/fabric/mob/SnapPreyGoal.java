package org.realisticworldgen.fabric.mob;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.FoodWeb;
import org.realisticworldgen.fabric.fauna.SwarmEntity;

import java.util.EnumSet;
import java.util.List;
import java.util.function.Predicate;

/** SMALL FAUNA 2.0.4. A SWIMMER THAT SNAPS AT SMALLER PREY (a fish, and since SF2-2 any {@link PathfinderMob}: the garter snake uses it
 *  in water). {@code SnapPreyGoal(mob, preyTest, reach, cooldownMin,
 *  cooldownMax, bottomOnly)}: a hunter that passes a prey it eats within {@code reach} lunges (6 ticks, speed x3), and the
 *  prey is taken. A {@link MobBehaviour.Prey} takes itself ({@code taken}: a shrimp swarm loses 1 to 3), anything else is
 *  eaten whole: discarded, four BUBBLE particles, no loot. The long cooldown keeps stocked numbers steady (the stock refills).
 *
 *  <h2>What it may eat is decided HERE, strictly</h2>
 *  {@code preyTest} can only NARROW the rule, never widen it. {@link FoodWeb#allows} answers yes for any prey the table does
 *  not know (the legacy rule for the old game's hunters), which would let a trout swallow a vanilla cod, a pufferfish,
 *  another mod's mob or a villager. This goal therefore asks {@link #strictAllows} itself, on the scan and again on the
 *  take: the hunter lists the prey ({@link FoodWeb#eats}), the prey fits the mouth by scale, it is edible, an UNKNOWN type is
 *  refused, and a {@link Player} is never a candidate.
 *
 *  <h2>Pacing is game time, not calls</h2>
 *  The goal selector asks {@code canUse} only every other tick, and not at all while a higher-priority MOVE goal holds the
 *  flag, so a countdown per call would run at half speed or freeze. The cooldown and the think pause are stamps on the level
 *  clock ({@link #now}); the pacing is in ticks whoever calls, and however seldom.
 *
 *  <h2>Ambush or chase</h2>
 *  {@code bottomOnly} is the ambush hunter (flounder, sculpin, catfish): it starts a lunge only from the bed and only
 *  along the bed (the lunge never lifts it), and it does not chase. The others lunge from where they swim.
 *
 *  <h2>The cost is the whole design</h2>
 *  A stocked pond holds dozens of these, so the goal is narrow in time and space. Between scans it only counts down; it
 *  scans for prey at most once every {@link #THINK_EVERY} ticks (the {@link ChaseFishGoal} pattern) and then only inside
 *  one axis-aligned box the size of its reach ({@code getBoundingBox().inflate(reach)}), never a radius search over the
 *  level. After a meal it does not scan at all until the cooldown has run out. */
public class SnapPreyGoal extends Goal {
    /** A scan at most this often, in ticks. */
    public static final int THINK_EVERY=20;
    /** The lunge lasts this many ticks, at this multiple of the fish's cruise speed. */
    public static final int LUNGE_TICKS=6;
    public static final double LUNGE_SPEED_X=3.0D,CRUISE=.1D;
    /** How far past its reach a prey may have drifted by the end of the lunge and still be taken. */
    public static final double SLACK=.35D;
    /** The cost cap on candidates examined in one scan. */
    public static final int MAX_CANDIDATES=8;

    protected final PathfinderMob mob;
    private final Predicate<LivingEntity> preyTest;
    private final double reach;
    private final int cooldownMin,cooldownMax;
    private final boolean bottomOnly;

    /** The game tick before which no scan happens after a meal or a rest, and the tick of the next allowed scan. */
    private long cooldownUntil,nextScan;
    /** The first scan is staggered once, from the mob's own seeded random (never an identity hash, which differs per run). */
    private boolean staggered;
    private LivingEntity prey;
    private int lunge;
    /** Prey scans made (a test reads it; the world never does). */
    private int scans;

    public SnapPreyGoal(PathfinderMob mob,Predicate<LivingEntity> preyTest,double reach,int cooldownMin,int cooldownMax,
                        boolean bottomOnly) {
        this.mob=mob;this.preyTest=preyTest;this.reach=reach;
        this.cooldownMin=cooldownMin;this.cooldownMax=Math.max(cooldownMin,cooldownMax);this.bottomOnly=bottomOnly;
        // A stocked pond of them does not all scan on the same tick: the first scan is staggered per goal (see scanDue).
        setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    // ---------------------------------------------------------------- pure rules (the tests read these)

    /** The one box a scan looks in: the hunter's hitbox grown by its reach. */
    public static AABB scanBox(AABB hunterBox,double reach) {return hunterBox.inflate(reach);}
    /** Whether a prey is within reach, pure: its hitbox touches the hunter's hitbox grown by the reach. */
    public static boolean inReach(AABB hunterBox,AABB preyBox,double reach) {
        return scanBox(hunterBox,reach).intersects(preyBox);
    }
    /** The lunge velocity for one tick: toward the prey at three times cruise; an ambusher keeps it flat. */
    public static Vec3 lungeVelocity(Vec3 from,Vec3 to,boolean flat) {
        Vec3 way=to.subtract(from);
        if(flat) way=new Vec3(way.x,0,way.z);
        double length=way.length();
        if(length<1e-6) return Vec3.ZERO;
        return way.scale(CRUISE*LUNGE_SPEED_X/length);
    }
    /** The cooldown after a meal, in [min,max]. */
    public static int cooldownAfter(RandomSource random,int min,int max) {
        return max<=min?min:min+random.nextInt(max-min+1);
    }

    /** THE STRICT RULE, pure: the hunter lists the prey, it fits the mouth at this scale, it is edible right now, its type is
     *  KNOWN to the table (an unknown type is refused, unlike {@link FoodWeb#allows}), and it is not a player. */
    public static boolean strictAllows(String hunterId,String preyId,double scale,boolean edible,boolean player) {
        // SF2-2: an eft is food for the garter snake alone (FoodWeb.edibleFor); for every fish this is the old `edible`.
        return !player&&FoodWeb.edibleFor(hunterId,preyId,edible)&&FoodWeb.known(preyId)&&FoodWeb.eats(hunterId,preyId)&&FoodWeb.fits(hunterId,preyId,scale);
    }
    /** Whether this goal may hunt and eat the entity: the strict rule AND the card's {@code preyTest} (which narrows only). */
    protected boolean accepts(LivingEntity target) {
        return strictAllows(typeId(mob),typeId(target),scaleOf(target),FoodWeb.edible(target),target instanceof Player)
                // Both eat() and the default Prey.taken() discard outright, even for unlisted hunters.
                // A swarm's own partial take still follows the food web's rule.
                &&(!FoodWeb.kept(target)||target instanceof SwarmEntity&&!FoodWeb.discards(typeId(mob)))
                &&preyTest.test(target);
    }

    // ---------------------------------------------------------------- hooks (a test overrides these; the world uses the defaults)

    protected boolean serverSide() {return !mob.level().isClientSide();}
    protected AABB hunterBox() {return mob.getBoundingBox();}
    /** The ONLY entity query of the goal, always handed the reach box. It returns what is in the box; what may be EATEN is
     *  decided by {@link #accepts}, which every caller applies. */
    protected List<LivingEntity> candidates(AABB box) {
        return mob.level().getEntitiesOfClass(LivingEntity.class,box,e->e!=mob&&e.isAlive()&&!e.isPassenger());
    }
    /** The level clock in ticks (the pacing stamps). */
    protected long now() {return mob.level().getGameTime();}
    /** The registry id of an entity's type. */
    protected String typeId(Entity entity) {return FoodWeb.id(entity);}
    protected double scaleOf(LivingEntity target) {return target.getScale();}
    /** Whether the hunter lies on the bed (an ambusher snaps only from there). */
    protected boolean onBed() {
        var below=mob.blockPosition().below();
        return mob.level().getBlockState(below).isFaceSturdy(mob.level(),below,net.minecraft.core.Direction.UP);
    }
    protected double distanceTo(LivingEntity target) {return Math.sqrt(mob.distanceToSqr(target));}
    protected AABB boxOf(LivingEntity target) {return target.getBoundingBox();}
    protected boolean alive(LivingEntity target) {return target.isAlive();}
    protected RandomSource random() {return mob.getRandom();}
    /** One tick of the lunge: look at it and drive at it. */
    protected void steer(LivingEntity target) {
        mob.getLookControl().setLookAt(target,60,30);
        mob.setDeltaMovement(lungeVelocity(mob.position(),target.position(),bottomOnly));
    }
    /** The take: the prey takes itself when it is a {@link MobBehaviour.Prey} (a swarm loses 1 to 3), otherwise it is
     *  eaten whole. Reported to {@link FoodWeb#ate} either way. */
    protected void eat(LivingEntity target) {
        if(!accepts(target)) return;
        FoodWeb.ate(typeId(mob),typeId(target));
        if(mob.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.BUBBLE,target.getX(),target.getY()+target.getBbHeight()*.5,target.getZ(),4,.1,.1,.1,.02);
        }
        if(target instanceof MobBehaviour.Prey eaten) eaten.taken(mob);
        else discard(target);
    }
    /** Removes an eaten plain prey (a hook only because Entity.discard is final). */
    protected void discard(LivingEntity target) {target.discard();}

    // ---------------------------------------------------------------- the goal

    /** Whether a scan is due at the level clock: not while the cooldown stamp lies ahead, and otherwise not before
     *  {@link #THINK_EVERY} ticks have passed since the last scan, however often it is asked. */
    boolean scanDue() {
        long now=now();
        if(!staggered) {staggered=true;nextScan=now+1+random().nextInt(THINK_EVERY);}
        if(now<cooldownUntil||now<nextScan) return false;
        nextScan=now+THINK_EVERY;
        return true;
    }
    /** Scans made so far. */
    public int scans() {return scans;}
    /** Ticks of cooldown left. */
    public int cooldownLeft() {return (int)Math.max(0L,cooldownUntil-now());}

    @Override public boolean canUse() {
        if(!serverSide()||!mob.isAlive()) return false;
        if(!scanDue()) return false;
        if(bottomOnly&&!onBed()) return false;
        scans++;
        var box=scanBox(hunterBox(),reach);
        LivingEntity best=null;double closest=Double.MAX_VALUE;int seen=0;
        for(var candidate:candidates(box)) {
            if(++seen>MAX_CANDIDATES) break;
            if(!available(candidate)||!accepts(candidate)||!mob.hasLineOfSight(candidate)) continue;
            // A bluegill refuses one minnow in three; a roll per scan, only for a prey that is otherwise taken.
            if(FoodWeb.refuses(typeId(mob),typeId(candidate),random().nextFloat())) continue;
            double d=distanceTo(candidate);
            if(d<closest) {closest=d;best=candidate;}
        }
        if(best==null) return false;
        prey=best;
        return true;
    }
    private boolean available(LivingEntity target) {
        return target!=null&&alive(target)&&!target.isPassenger()&&target.level()==mob.level()
                &&mob.level().hasChunkAt(target.blockPosition());
    }
    @Override public boolean canContinueToUse() {
        return mob.isAlive()&&available(prey)&&lunge<LUNGE_TICKS;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {lunge=0;}
    @Override public void stop() {
        prey=null;lunge=0;
        // A lunge that took nothing still rests: the cooldown is the pacing of the whole goal.
        if(cooldownUntil<=now()) cooldownUntil=now()+cooldownAfter(random(),cooldownMin,cooldownMax);
    }

    @Override public void tick() {
        // The last frame can run between selector checks. Never steer at a vanished or transferred fish.
        if(!mob.isAlive()||!available(prey)
                ||!inReach(hunterBox(),boxOf(prey),reach+SLACK+LUNGE_TICKS*CRUISE*LUNGE_SPEED_X)) {
            prey=null;
            return;
        }
        lunge++;
        steer(prey);
        if(lunge<LUNGE_TICKS) return;
        if(alive(prey)&&inReach(hunterBox(),boxOf(prey),reach+SLACK)&&mob.hasLineOfSight(prey)) {
            eat(prey);
            cooldownUntil=now()+cooldownAfter(random(),cooldownMin,cooldownMax);
        }
        prey=null;
    }
}
