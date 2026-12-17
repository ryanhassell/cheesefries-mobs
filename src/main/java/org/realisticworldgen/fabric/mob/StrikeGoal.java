package org.realisticworldgen.fabric.mob;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.FoodWeb;

import java.util.EnumSet;
import java.util.function.Predicate;

/** SMALL FAUNA 2.0.4, 2.8 and 2.29 (SF2-14). THE LAND STRIKE: an ambusher that aims and lunges. The garter snake uses it on land
 *  (an earthworm, a newt); the sidewinder (SF2-35) shares it.
 *
 *  <ul>
 *  <li>SCAN: at most once every {@link #SCAN_EVERY} (20) ticks, in ONE box {@link #BOX_W} x {@link #BOX_H} x {@link #BOX_W} (4 x 2 x
 *      4) centred on the hunter. Never a radius search over the level. The first scan is staggered per goal, so a pond of
 *      snakes does not all look on one tick.</li>
 *  <li>AIM: {@link #AIM_MIN} to {@link #AIM_MAX} (6 to 12) ticks, still, looking at the prey. The animal's {@link Striker} is told
 *      the coil-up (0 to {@link #AIMED}).</li>
 *  <li>LUNGE: {@link #LUNGE_TICKS} (3) ticks that carry the hunter up to {@link #LUNGE_DISTANCE} (.8) blocks toward the prey,
 *      the strike at 1. At the end the prey is taken only if it is still within reach ({@link #REACH}); a miss costs the same.</li>
 *  <li>COOLDOWN: {@link #COOLDOWN_MIN} to {@link #COOLDOWN_MAX} (1200 to 2400) ticks after the lunge, hit or miss. Pacing is stamps
 *      on the level clock (the goal selector asks {@code canUse} only every other tick, and not while a higher goal holds the
 *      flag), so the cooldown is in ticks whoever calls and however seldom.</li>
 *  </ul>
 *  WHAT IT MAY EAT is decided by {@link #accepts}, which is {@link SnapPreyGoal#strictAllows} (the food web lists the prey for this
 *  hunter, it fits the mouth, it is edible FOR THIS HUNTER, its kind is known) and the kept-animal refusal; a prey that decides
 *  for itself ({@link MobBehaviour.Prey}) is asked ({@code takeableBy}). The goal itself only NARROWS this through {@code preyTest}. */
public class StrikeGoal extends Goal {
    public static final int SCAN_EVERY=20,AIM_MIN=6,AIM_MAX=12,LUNGE_TICKS=3,COOLDOWN_MIN=1200,COOLDOWN_MAX=2400,MAX_CANDIDATES=8;
    /** The scan box: 4 wide, 2 high, 4 long, centred on the hunter. */
    public static final double BOX_W=4,BOX_H=2;
    /** The whole lunge is no longer than this, spread over {@link #LUNGE_TICKS}. */
    public static final double LUNGE_DISTANCE=.8;
    /** The hit test after the lunge: the prey's hitbox touches the hunter's hitbox grown by this. */
    public static final double REACH=.45;
    /** The coil-up the animal draws at the end of the aim (the lunge itself is 1). */
    public static final float AIMED=.5F;

    /** What the hunter's body does about the strike: {@code amount} runs 0 at rest, up to {@link #AIMED} through the aim, and 1
     *  through the lunge. Called on the server; the animal syncs it to the renderer. */
    public interface Striker {
        void strike(float amount);
        /** The aim has begun on this prey (the sidewinder rattles here). Default: nothing. */
        default void aimed(Entity prey) {}
    }

    protected final PathfinderMob mob;
    private final Striker striker;
    private final Predicate<Entity> preyTest;
    private long cooldownUntil,nextScan;
    private boolean staggered;
    private Entity prey;
    private int ticks,aim;
    private boolean lunging;
    private int scans;
    private final double lungeStep;

    public StrikeGoal(PathfinderMob mob,Striker striker,Predicate<Entity> preyTest) {
        this.mob=mob;this.striker=striker;this.preyTest=preyTest;
        this.lungeStep=LUNGE_DISTANCE/LUNGE_TICKS;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    // ---------------------------------------------------------------- pure rules (the tests read these)

    /** The one box a scan looks in: 4 x 2 x 4 about the hunter's feet (a block of reach each side, one up and one down). */
    public static AABB scanBox(Vec3 feet) {
        return new AABB(feet.x-BOX_W/2,feet.y-BOX_H/2,feet.z-BOX_W/2,feet.x+BOX_W/2,feet.y+BOX_H/2,feet.z+BOX_W/2);
    }
    /** The aim, in [{@link #AIM_MIN}, {@link #AIM_MAX}] ticks. */
    public static int rollAim(RandomSource random) {return AIM_MIN+random.nextInt(AIM_MAX-AIM_MIN+1);}
    /** The wait after a lunge, in [{@link #COOLDOWN_MIN}, {@link #COOLDOWN_MAX}] ticks. */
    public static int rollCooldown(RandomSource random) {return COOLDOWN_MIN+random.nextInt(COOLDOWN_MAX-COOLDOWN_MIN+1);}
    /** The strike amount at aim tick {@code tick} of {@code aim}: a rise from 0 to {@link #AIMED}. */
    public static float aimAmount(int tick,int aim) {return aim<=0?AIMED:AIMED*Mth.clamp((float)tick/aim,0F,1F);}
    /** The velocity of one lunge tick: toward {@code to} along the ground, {@link #LUNGE_DISTANCE} over {@link #LUNGE_TICKS},
     *  never more than the distance left (so it does not shoot past a prey it is already touching). */
    public static Vec3 lungeVelocity(Vec3 from,Vec3 to) {
        double dx=to.x-from.x,dz=to.z-from.z,length=Math.sqrt(dx*dx+dz*dz);
        if(length<1e-6) return Vec3.ZERO;
        double step=Math.min(LUNGE_DISTANCE/LUNGE_TICKS,length);
        return new Vec3(dx/length*step,0,dz/length*step);
    }
    /** Whether the lunge connected: the prey's hitbox touches the hunter's, grown by {@link #REACH}. */
    public static boolean connects(AABB hunter,AABB prey) {return hunter.inflate(REACH).intersects(prey);}

    /** THE STRICT RULE for an entity (not necessarily a LivingEntity: an earthworm is a picture): the hunter lists it, it fits the
     *  mouth, it is edible for this hunter, it is known to the table; never a player; a hunter that discards its take refuses a kept
     *  animal; a prey that decides for itself agrees. */
    public static boolean accepts(PathfinderMob hunter,Entity target) {
        if(target==hunter||target==null||!target.isAlive()||target.isPassenger()||target instanceof Player) return false;
        String h=FoodWeb.id(hunter),p=FoodWeb.id(target);
        double scale=target instanceof LivingEntity living?living.getScale():1D;
        if(!SnapPreyGoal.strictAllows(h,p,scale,FoodWeb.edible(target),false)) return false;
        if(FoodWeb.discards(h)&&FoodWeb.kept(target)) return false;
        return !(target instanceof MobBehaviour.Prey held)||held.takeableBy(hunter);
    }

    // ---------------------------------------------------------------- hooks (a test overrides these; the world uses the defaults)

    protected long now() {return mob.level().getGameTime();}
    protected RandomSource random() {return mob.getRandom();}
    /** The ONLY entity query of the goal, always handed the box. */
    protected java.util.List<Entity> candidates(AABB box) {
        return mob.level().getEntities(mob,box,e->e.isAlive()&&!e.isPassenger());
    }
    /** The prey must be on the same footing as the hunter: not in water (the swimming snake has its own goal). */
    protected boolean footing(Entity target) {return !mob.isInWater()&&!target.isInWater();}

    // ---------------------------------------------------------------- the goal

    /** Whether a scan is due: not while the cooldown lies ahead, and not before {@link #SCAN_EVERY} ticks since the last. */
    boolean scanDue() {
        long now=now();
        if(!staggered) {staggered=true;nextScan=now+1+random().nextInt(SCAN_EVERY);}
        if(now<cooldownUntil||now<nextScan) return false;
        nextScan=now+SCAN_EVERY;
        return true;
    }
    public int scans() {return scans;}
    public int cooldownLeft() {return (int)Math.max(0L,cooldownUntil-now());}
    public boolean lunging() {return lunging;}
    public Entity prey() {return prey;}

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!scanDue()) return false;
        scans++;
        Entity best=null;double closest=Double.MAX_VALUE;int seen=0;
        for(var candidate:candidates(scanBox(mob.position()))) {
            if(++seen>MAX_CANDIDATES) break;
            if(!accepts(mob,candidate)||!footing(candidate)||!preyTest.test(candidate)) continue;
            double d=candidate.distanceToSqr(mob);
            if(d<closest) {closest=d;best=candidate;}
        }
        if(best==null) return false;
        prey=best;
        return true;
    }
    @Override public boolean canContinueToUse() {return prey!=null&&prey.isAlive()&&!mob.isInWater();}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        ticks=0;lunging=false;aim=rollAim(random());
        mob.getNavigation().stop();
        striker.aimed(prey);
        striker.strike(0F);
    }
    @Override public void stop() {
        // A strike that ended early (the prey went, the snake was frightened into water) still rests: the cooldown is the pacing.
        if(cooldownUntil<=now()) cooldownUntil=now()+(lunging||ticks>0?rollCooldown(random()):SCAN_EVERY*5);
        prey=null;ticks=0;lunging=false;
        striker.strike(0F);
    }
    @Override public void tick() {
        if(prey==null) return;
        mob.getLookControl().setLookAt(prey,60,30);
        ticks++;
        if(!lunging) {
            mob.getNavigation().stop();
            striker.strike(aimAmount(ticks,aim));
            if(ticks>=aim) {lunging=true;ticks=0;}
            return;
        }
        striker.strike(1F);
        var v=lungeVelocity(mob.position(),prey.position());
        mob.setDeltaMovement(v.x,mob.getDeltaMovement().y,v.z);
        if(ticks<LUNGE_TICKS) return;
        // The lunge is over: a take if it connected, a miss if the prey moved; either way the cooldown.
        if(prey.isAlive()&&connects(mob.getBoundingBox(),prey.getBoundingBox())&&accepts(mob,prey)) take(prey);
        cooldownUntil=now()+rollCooldown(random());
        prey=null;
    }

    /** The take: reported to the food web, then the prey takes itself (it is a {@link MobBehaviour.Prey}) or is discarded. */
    protected void take(Entity target) {
        FoodWeb.ate(mob,target);
        if(target instanceof MobBehaviour.Prey eaten) eaten.taken(mob);
        else target.discard();
    }
}
