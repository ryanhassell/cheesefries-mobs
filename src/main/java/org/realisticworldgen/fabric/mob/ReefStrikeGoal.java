package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.Cuttlefish;
import org.realisticworldgen.fabric.fauna.FoodWeb;
import org.realisticworldgen.fabric.fauna.Parrotfish;
import org.realisticworldgen.fabric.fauna.ReefShark;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** MORE FAUNA MF-B13 (design/more-fauna/reef_shark.md 5). THE REEF SHARK'S STRIKE: {@link SnapPreyGoal} with a TELL in front of
 *  it and a stricter list of what it may take.
 *
 *  <ul>
 *  <li>THE TELL. Every strike is first wound up for {@link Tell#MIN} ticks (BF-G1's {@link Tell}): the shark turns to the fish,
 *      holds, and the fish may swim off ({@link PreyFright} shoves it from {@link ReefShark}'s own aiStep); the goal ends with
 *      the base cooldown (200 to 400) when it does. Only then does the base goal's 6-tick lunge run.</li>
 *  <li>WHAT IT TAKES. A wild fish ({@link WildPrey}) that is not kept ({@link FoodWeb#kept}: a custom name, a persistent mob, a
 *      fish let go from a bucket) and that is either on the shark's vanilla prey rows ({@link FoodWeb#takesVanilla}: tropical fish
 *      and cod) or on its mod rows, and fits the mouth. Never a player, a pufferfish, a squid or a dolphin: they have no
 *      row, and {@link SnapPreyGoal#strictAllows} refuses an unknown type.</li>
 *  <li>ONE FISH, ONE SHARK. The chosen fish's cell is claimed ({@link LooseSpots#PREY}, capacity 1) for the tell and the lunge,
 *      and a fish another shark has claimed is not a candidate.</li>
 *  <li>SATIETY. A take makes it sated ({@link #satiety}): 2400 to 3600 ticks by day, 1200 to 2400 at dusk and night. A miss
 *      sets nothing: the base cooldown is all it rests. While sated, or a pup, or out of water, it does not scan at all.</li>
 *  </ul>
 *
 *  Every level-touching read is a protected hook, so {@code ReefSharkBehaviourTests} drives the real goal on a bare shark. */
public class ReefStrikeGoal extends SnapPreyGoal {
    /** The strike reach in blocks, the base cooldown after a meal or a miss, the claim kind and its capacity. */
    public static final double REACH=3.5;
    public static final int REST_MIN=200,REST_MAX=400;
    public static final byte CLAIM=LooseSpots.PREY;
    public static final int CLAIM_CAPACITY=LooseSpots.PREY_CAPACITY;
    /** Sated ticks after a take: by day, and at dusk and night (the real blacktip's dusk peak). */
    public static final int DAY_MIN=2400,DAY_MAX=3600,NIGHT_MIN=1200,NIGHT_MAX=2400;

    protected final ReefShark shark;
    private final Tell tell=new Tell(Tell.MIN);
    private LivingEntity chosen,target;
    private double chosenD;
    private BlockPos claimed;
    private boolean lunging;
    private ReefInkTurn turn;

    public ReefStrikeGoal(ReefShark shark) {
        super(shark,e->true,REACH,REST_MIN,REST_MAX,false);
        this.shark=shark;
    }

    // ---------------------------------------------------------------- pure rules

    /** THE LIST, pure: whether a hunter with this id may take this prey. A player, a prey somebody owns (not wild) and a kept
     *  prey never; a vanilla prey row of the hunter if the fish fits the mouth at this scale; otherwise the strict mod rule. */
    public static boolean takes(String hunterId,String preyId,double scale,boolean edible,boolean player,boolean wild,boolean kept) {
        if(player||!wild||kept||!edible) return false;
        if(FoodWeb.takesVanilla(hunterId,preyId)) return FoodWeb.vanillaWidth(hunterId,preyId)*scale<=FoodWeb.mouth(hunterId);
        return strictAllows(hunterId,preyId,scale,edible,false);
    }
    /** Ticks of satiety after a take: {@link #DAY_MIN}..{@link #DAY_MAX} by day, {@link #NIGHT_MIN}..{@link #NIGHT_MAX} at dusk
     *  and night. */
    public static int satiety(RandomSource random,boolean night) {
        return night?NIGHT_MIN+random.nextInt(NIGHT_MAX-NIGHT_MIN+1):DAY_MIN+random.nextInt(DAY_MAX-DAY_MIN+1);
    }
    /** Whether the day clock reads dusk or night (the real blacktip hunts hardest from dusk to dawn): 11500 to 500. */
    public static boolean duskOrNight(long dayTime) {
        long t=Math.floorMod(dayTime,24000L);
        return t>=11500||t<500;
    }

    // ---------------------------------------------------------------- hooks

    protected Spots.Claims claims() {return Spots.Claims.of(mob.level());}
    protected UUID who() {return mob.getUUID();}
    protected boolean babyNow() {return shark.isBaby();}
    protected boolean inWaterNow() {return shark.isInWater();}
    protected boolean satedNow() {return shark.sated();}
    protected boolean night() {return duskOrNight(mob.level().getDefaultClockTime());}
    protected BlockPos cellOf(LivingEntity fish) {return fish.blockPosition();}
    protected boolean wild(LivingEntity fish) {return WildPrey.ok(fish);}
    protected boolean keptNow(LivingEntity fish) {return FoodWeb.kept(fish);}
    /** Sates the shark for this many ticks (the base goal's rest is separate). */
    protected void sate(int ticks) {shark.sate(ticks);}
    /** Tells the shark (and its synced data) where the strike stands. */
    protected void publish(boolean telling,boolean striking) {shark.strikeState(telling?tell.sync():0,striking);}
    protected void face(LivingEntity fish) {mob.getLookControl().setLookAt(fish,60,30);}
    /** The wind-up holds the shark almost still: the water takes a quarter of its drift each tick. */
    protected void hold() {mob.setDeltaMovement(mob.getDeltaMovement().scale(.75));}

    // ---------------------------------------------------------------- the tell

    public Tell tell() {return tell;}
    public boolean telling() {return tell.winding();}
    public boolean lunging() {return lunging;}

    @Override protected boolean accepts(LivingEntity target) {
        if(target instanceof Cuttlefish c&&!c.takeableBy(shark))return false;
        return takes(typeId(mob),typeId(target),scaleOf(target),FoodWeb.edible(target),target instanceof Player,wild(target),keptNow(target));
    }
    /** The one entity query (the base goal's), a hook so a test needs no level. */
    protected List<LivingEntity> inBox(AABB box) {return super.candidates(box);}
    @Override protected List<LivingEntity> candidates(AABB box) {
        var all=inBox(box);
        var free=new ArrayList<LivingEntity>(all.size());
        long now=now();
        for(var fish:all) if(claims().holders(cellOf(fish),CLAIM,who(),now)==0) free.add(fish);
        return free;
    }
    /** The distance to a fish (a hook; {@link #distanceTo} wraps it to note the nearest accepted fish). */
    protected double measure(LivingEntity fish) {return super.distanceTo(fish);}
    @Override protected double distanceTo(LivingEntity fish) {
        double d=measure(fish);
        if(d<chosenD) {chosenD=d;chosen=fish;}
        return d;
    }

    @Override public boolean canUse() {
        if(!serverSide()||babyNow()||!inWaterNow()||satedNow()) return false;
        chosen=null;chosenD=Double.MAX_VALUE;
        if(!super.canUse()) return false;
        target=chosen;
        return target!=null;
    }
    @Override public boolean canContinueToUse() {
        if(turn!=null)return turn.active(now())&&canTurn();
        if(!inWaterNow()) return false;
        if(tell.winding()) return target!=null&&alive(target)&&inReach(hunterBox(),boxOf(target),REACH+SLACK);
        return super.canContinueToUse();
    }
    @Override public void start() {
        super.start();
        lunging=false;
        tell.begin();
        if(target!=null) {
            claimed=cellOf(target);
            claims().claim(claimed,CLAIM,who(),CLAIM_CAPACITY,now());
        }
        publish(true,false);
        // The ambient flinch covers vanilla fish. Only warn the actual parrotfish target here.
        if(target instanceof Parrotfish fish&&accepts(fish))fish.evadeStrike(shark);
    }
    private void releaseTarget() {
        tell.cancel();
        lunging=false;
        if(claimed!=null) {claims().release(claimed,CLAIM,who());claimed=null;}
        publish(false,false);
        target=null;
        chosen=null;
    }
    @Override public void stop() {
        turn=null;
        releaseTarget();
        super.stop();
    }
    @Override public void tick() {
        if(turn!=null) {
            turnAway();
            return;
        }
        if(tell.winding()) {
            tell.tick();
            if(target!=null) face(target);
            hold();
            publish(true,false);
            if(!tell.ready()) return;
            tell.strike();
            lunging=true;
            publish(false,true);
        }
        super.tick();
    }
    @Override protected void eat(LivingEntity fish) {
        if(!accepts(fish)) return;
        // SnapPreyGoal credits a meal before Prey.taken. Give a charged cuttlefish
        // its defence first. The normal 200-400 tick lunge cooldown still applies.
        if(repelled(fish)) {
            releaseTarget();
            breakAway(fish);
            return;
        }
        consume(fish);
        sate(satiety(random(),night()));
        took(fish);
    }
    protected boolean repelled(LivingEntity fish) {
        return fish instanceof Cuttlefish c&&c.repelBite(shark);
    }
    protected void consume(LivingEntity fish) {super.eat(fish);}

    private boolean canTurn() {
        return inWaterNow()&&shark.isAlive()&&!babyNow()&&!satedNow()&&!shark.isNoAi()
                &&!shark.isPassenger()&&!shark.isVehicle()&&shark.hurtTime==0&&shark.getTarget()==null
                &&!shark.horizontalCollision&&!shark.verticalCollision&&shark.getScale()==1;
    }
    protected void breakAway(LivingEntity fish) {
        if(!canTurn())return;
        turn=ReefInkTurn.begin(shark.level(),hunterBox(),fish.position().subtract(shark.position()),shark.getYRot(),now());
        // Cancel the old charge even at a wall where neither side is safe.
        shark.getMoveControl().setWantedPosition(shark.getX(),shark.getY(),shark.getZ(),0);
        shark.setDeltaMovement(Vec3.ZERO);
        if(turn!=null)turnAway();
    }
    private void turnAway() {
        long now=now();
        if(!canTurn()||!turn.active(now)) {
            turn=null;
            return;
        }
        var step=turn.step(shark.level(),hunterBox(),now);
        if(step==null) {
            shark.setDeltaMovement(Vec3.ZERO);
            turn=null;
            return;
        }
        float yaw=turn.bearing(now);
        shark.setYRot(yaw);
        shark.setYBodyRot(yaw);
        shark.setYHeadRot(yaw);
        shark.setDeltaMovement(step);
    }
    /** The shark's head shake and the mind's meal. */
    protected void took(LivingEntity fish) {shark.tookFish(fish);}

    /** The target of the running strike, or null (a report and the tests read it). */
    public LivingEntity target() {return target;}
}
