package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.function.Predicate;

/** BIG FAUNA BF-B8 (1.9, 2.5). THE WATER'S-EDGE AMBUSH: a hunter that lies in the water and takes an animal that comes to drink, or a person
 *  who wades, after a TELL it always shows, and never otherwise. Generic: no animal is named; the crocodile wires it.
 *
 *  <ul>
 *  <li>SCAN: at most every {@link #SCAN_EVERY} (20) ticks, in ONE box {@link #BOX_W} x {@link #BOX_H} x {@link #BOX_W} (6 x 2 x 6) centred on the
 *      hunter (the {@code StrikeGoal} scan, widened), at most {@link #MAX_CANDIDATES} candidates. Never a radius search.</li>
 *  <li>WHO: {@link #fair}. A wild animal at the water's edge ({@code WildPrey}: never a tamed, owned, name-tagged or leashed animal, never a
 *      villager) or a player in water at most {@link #MAX_DEPTH} deep or within {@link #EDGE} block of it. NEVER on Peaceful, at anything
 *      aboard a boat, at a target more than {@link #EDGE} block onto land, while sated, or as a hatchling.</li>
 *  <li>THE TELL: the hunter sinks to eyes-only and turns to the target for {@link #TELL_TICKS} (20) ticks ({@link Tell}), a bubble V-wake runs
 *      at the target, and only then does {@code Tell.strike()} allow the lunge. The tell is dropped the moment the target stops being fair.</li>
 *  <li>THE LUNGE: {@link #LUNGE_TICKS} (6) ticks, at most {@link #REACH} (3) blocks in all (so never a chase onto land), then the vanilla
 *      attack ({@code doHurtTarget}: the attribute's damage with the difficulty scaling vanilla gives a mob's blow). A cooldown of
 *      {@link #COOLDOWN_MIN} to {@link #COOLDOWN_MAX} ticks follows, hit or miss, and a miss is told to the hunter (it goes deep).</li>
 *  </ul>
 *  Every rule that decides is pure ({@link #fair}, {@link Core}, {@link #lungeSpeed}); the goal only reads the world into them. */
public final class AmbushGoal extends Goal {
    public static final int SCAN_EVERY=20,TELL_TICKS=Tell.STANDARD,LUNGE_TICKS=6,COOLDOWN_MIN=200,COOLDOWN_MAX=400,MAX_CANDIDATES=8;
    /** The scan box, the lunge's whole length, the contact grow, the nearest edge a target may stand at, and the deepest water a wader is taken in. */
    public static final double BOX_W=6,BOX_H=2,REACH=3,CONTACT=.35,EDGE=1,MAX_DEPTH=2;
    /** "Not near water": the value of {@link Subject#ontoLand} when no water is within {@link #EDGE} block. */
    public static final int NOT_NEAR=99;

    /** What the hunter's body does about the ambush. Called on the server. */
    public interface Ambusher {
        /** The tell as it stands (null when none): the body writes it to its synced data and sinks to eyes-only. */
        void tellNow(Tell tell);
        default void warning(LivingEntity target,boolean start) {}
        /** The lunge has begun or ended. */
        void lunging(boolean on);
        /** The lunge missed: the body goes deep. */
        void missed();
        /** Whether a meal sates it now. */
        boolean sated(long now);
        /** A hatchling never ambushes. */
        boolean hatchling();
    }

    /** What the rules read of a would-be target. {@code ontoLand} is 0 in water, 1 with water beside it, {@link #NOT_NEAR} otherwise. */
    public record Subject(boolean player,boolean harmless,boolean aboard,int ontoLand,boolean inWater,double waterDepth,
                          WildPrey.Traits traits,boolean fits) {}

    // ---------------------------------------------------------------- the pure rules

    /** Whether the hunter may go for this target now. See the class comment: every refusal is one clause. */
    public static boolean fair(boolean peaceful,boolean sated,boolean hatchling,Subject s) {return fair(peaceful,sated,hatchling,s,(int)EDGE);}
    /** LF2-G0. {@link #fair} with a PER-HUNTER PLAYER EDGE: how far onto land a PLAYER may stand and still be taken (0: the player must be IN
     *  water; 1: the crocodile's, a bank beside water). An animal always keeps {@link #EDGE}, so a bank drinker is still taken by a hunter whose
     *  player edge is 0 (the anaconda). */
    public static boolean fair(boolean peaceful,boolean sated,boolean hatchling,Subject s,int playerEdge) {
        if(peaceful||sated||hatchling||s==null) return false;
        if(s.aboard()) return false;                      // at a boat (or, for a hunter that asked, any vehicle): never
        if(s.ontoLand()>(s.player()?playerEdge:EDGE)) return false;   // over the edge onto land: never
        if(s.player()) return !s.harmless()&&(!s.inWater()||s.waterDepth()<=MAX_DEPTH);
        return s.fits()&&WildPrey.ok(s.traits());         // a wild animal only
    }
    /** The lunge speed (blocks a tick): the distance to the target, never more than {@link #REACH}, spread over {@link #LUNGE_TICKS}. */
    public static double lungeSpeed(double distance) {return Math.min(Math.max(0,distance),REACH)/LUNGE_TICKS;}
    /** The wind-up at a tick: the least of the whole mod ({@link Tell#MIN}) is under it. */
    public static int rollCooldown(RandomSource random) {return COOLDOWN_MIN+random.nextInt(COOLDOWN_MAX-COOLDOWN_MIN+1);}

    /** The ambush as a state machine over a {@link Tell}: the tell runs first, and the lunge begins only on the tick {@code Tell.strike()} allows. */
    public static final class Core {
        public enum Phase {IDLE,TELL,LUNGE}
        public enum Event {NONE,TELLING,LUNGE_BEGIN,LUNGING,LUNGE_END,CANCELLED}
        private final Tell tell=new Tell(TELL_TICKS);
        private Phase phase=Phase.IDLE;
        private int lunge;

        public Phase phase() {return phase;}
        public Tell tell() {return tell;}
        public int lungeTicks() {return lunge;}
        public void begin() {tell.begin();phase=Phase.TELL;lunge=0;}
        public void cancel() {tell.cancel();phase=Phase.IDLE;lunge=0;}
        /** One tick. {@code fair}: the target is still fair (difficulty included). */
        public Event tick(boolean fair) {
            switch(phase) {
                case TELL->{
                    if(!fair) {cancel();return Event.CANCELLED;}
                    tell.tick();
                    if(tell.strike()) {phase=Phase.LUNGE;lunge=0;return Event.LUNGE_BEGIN;}
                    return Event.TELLING;
                }
                case LUNGE->{
                    if(!fair) {cancel();return Event.CANCELLED;}
                    lunge++;
                    if(lunge>=LUNGE_TICKS) {phase=Phase.IDLE;lunge=0;return Event.LUNGE_END;}
                    return Event.LUNGING;
                }
                default->{return Event.NONE;}
            }
        }
    }

    // ---------------------------------------------------------------- the goal

    private final PathfinderMob mob;
    private final Ambusher body;
    private final Predicate<LivingEntity> fits;
    private final int playerEdge;
    private final boolean anyVehicle;
    private final Core core=new Core();
    private long cooldownUntil,nextScan;
    private boolean staggered,hit,lunged;
    private LivingEntity target;
    private double speed;
    private Vec3 launch;
    private int scans,checkIn;

    /** {@code fits}: whether an animal is a size the hunter takes (a player is never asked). */
    public AmbushGoal(PathfinderMob mob,Ambusher body,Predicate<LivingEntity> fits) {this(mob,body,fits,(int)EDGE,false);}
    /** LF2-G0: {@code playerEdge} is {@link #fair(boolean,boolean,boolean,Subject,int)}'s per-hunter player edge, and {@code anyVehicle} makes a
     *  target aboard ANY vehicle (a boat, a minecart, a horse, a strider) unfair, not only a boat. The crocodile keeps 1 and boats only. */
    public AmbushGoal(PathfinderMob mob,Ambusher body,Predicate<LivingEntity> fits,int playerEdge,boolean anyVehicle) {
        this.mob=mob;this.body=body;this.fits=fits;this.playerEdge=playerEdge;this.anyVehicle=anyVehicle;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    public Core core() {return core;}
    /** Whether a target riding {@code vehicle} is out of reach: aboard a boat, or aboard ANY vehicle when the hunter asked for that. */
    public static boolean aboard(net.minecraft.world.entity.Entity vehicle,boolean anyVehicle) {
        return vehicle!=null&&(anyVehicle||vehicle instanceof AbstractBoat);
    }
    public int scans() {return scans;}
    public LivingEntity target() {return target;}
    public long cooldownLeft() {return Math.max(0L,cooldownUntil-mob.level().getGameTime());}

    public static AABB scanBox(Vec3 feet) {
        return new AABB(feet.x-BOX_W/2,feet.y-.5,feet.z-BOX_W/2,feet.x+BOX_W/2,feet.y-.5+BOX_H,feet.z+BOX_W/2);
    }

    /** The target as the rules read it. */
    Subject subject(LivingEntity e) {
        var level=e.level();
        boolean player=e instanceof Player;
        boolean harmless=e instanceof Player p&&(p.isCreative()||p.isSpectator());
        boolean aboard=aboard(e.getVehicle(),anyVehicle);
        boolean inWater=e.isInWater();
        int onto=inWater?0:waterBeside(e)?1:NOT_NEAR;
        double depth=inWater?WadeControl.columnDepth(level,e.blockPosition()):0;
        return new Subject(player,harmless,aboard,onto,inWater,depth,WildPrey.traits(e),!player&&e instanceof Animal&&fits.test(e));
    }
    /** Water in the 3 x 3 of cells at the target's feet and under them. */
    private static boolean waterBeside(LivingEntity e) {
        var level=e.level();
        var base=e.blockPosition();
        var cursor=new BlockPos.MutableBlockPos();
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) for(int dy=-1;dy<=0;dy++) {
            cursor.set(base.getX()+dx,base.getY()+dy,base.getZ()+dz);
            if(level.hasChunkAt(cursor)&&level.getFluidState(cursor).is(net.minecraft.tags.FluidTags.WATER)) return true;
        }
        return false;
    }
    private boolean peaceful() {return mob.level().getDifficulty()==Difficulty.PEACEFUL;}
    private boolean present(LivingEntity candidate) {
        return candidate!=null&&candidate.isAlive()&&candidate.level()==mob.level()
                &&mob.level().hasChunkAt(candidate.blockPosition());
    }
    private boolean stillFair() {
        if(!mob.isAlive()||!present(target)) return false;
        long now=mob.level().getGameTime();
        // The cheap clauses every tick; the water reads every fourth tick (the tell is 20 ticks).
        if(peaceful()||body.sated(now)||body.hatchling()||aboard(target.getVehicle(),anyVehicle)) return false;
        if(mob.distanceToSqr(target)>(BOX_W+1)*(BOX_W+1)) return false;
        // Recheck the bank edge on every bite frame, including launch.
        if(core.phase()!=Core.Phase.LUNGE&&core.tell().ticks()<TELL_TICKS-1&&--checkIn>0) return true;
        checkIn=4;
        return fair(false,false,false,subject(target),playerEdge);
    }

    boolean scanDue(long now) {
        if(!staggered) {staggered=true;nextScan=now+1+mob.getRandom().nextInt(SCAN_EVERY);}
        if(now<cooldownUntil||now<nextScan) return false;
        nextScan=now+SCAN_EVERY;
        return true;
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!mob.isAlive()) return false;
        long now=mob.level().getGameTime();
        if(!scanDue(now)) return false;
        if(peaceful()||body.hatchling()||body.sated(now)) return false;
        scans++;
        LivingEntity best=null;double closest=Double.MAX_VALUE;int seen=0;
        for(var candidate:mob.level().getEntitiesOfClass(LivingEntity.class,scanBox(mob.position()),e->e!=mob&&e.isAlive())) {
            if(++seen>MAX_CANDIDATES) break;
            if(!present(candidate)||!fair(false,false,false,subject(candidate),playerEdge)) continue;
            double d=candidate.distanceToSqr(mob);
            if(d<closest) {closest=d;best=candidate;}
        }
        if(best==null) return false;
        target=best;
        return true;
    }
    @Override public boolean canContinueToUse() {return target!=null&&core.phase()!=Core.Phase.IDLE;}
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void start() {
        hit=false;lunged=false;checkIn=0;
        mob.getNavigation().stop();
        core.begin();
        body.warning(target,true);
        body.tellNow(core.tell());
    }
    @Override public void stop() {
        core.cancel();
        body.tellNow(null);
        body.lunging(false);
        if(lunged&&!hit) body.missed();
        // Pacing: the cooldown after a lunge, a short wait after a tell that was dropped.
        cooldownUntil=mob.level().getGameTime()+(lunged?rollCooldown(mob.getRandom()):SCAN_EVERY*3);
        if(lunged)stopRush();
        launch=null;target=null;speed=0;hit=false;lunged=false;
    }

    @Override public void tick() {
        if(target==null||core.phase()==Core.Phase.IDLE) return;
        var event=core.tick(stillFair());
        if(event!=Core.Event.CANCELLED) mob.getLookControl().setLookAt(target,60,30);
        switch(event) {
            case TELLING->{
                body.warning(target,false);
                mob.getNavigation().stop();
                body.tellNow(core.tell());
                if(core.tell().ticks()%3==0) wake();
            }
            case CANCELLED->{
                if(lunged)stopRush();
                body.lunging(false);
                body.tellNow(null);
            }
            case LUNGE_BEGIN->{
                var d=target.position().subtract(mob.position());
                launch=mob.position();
                speed=lungeSpeed(Math.sqrt(d.x*d.x+d.z*d.z));
                lunged=true;
                body.lunging(true);
                body.tellNow(null);
                push(d);
            }
            case LUNGING->{
                push(target.position().subtract(mob.position()));
                connect();
            }
            case LUNGE_END->{
                connect();
                stopRush();
                body.lunging(false);
            }
            default->{}
        }
    }

    private void stopRush() {
        mob.setDeltaMovement(0,mob.getDeltaMovement().y,0);
    }
    private void push(Vec3 to) {
        double len=Math.hypot(to.x,to.z);
        double remaining=REACH-launch.subtract(mob.position()).horizontalDistance();
        double step=Math.min(Math.min(len,speed),remaining);
        if(len<1.0E-4||step<=0) {stopRush();return;}
        mob.setDeltaMovement(to.x/len*step,mob.getDeltaMovement().y,to.z/len*step);
    }

    /** Count the target from take-off, even if it backs away during the rush. */
    public static boolean withinReach(Vec3 start,Vec3 target) {
        return target.subtract(start).horizontalDistanceSqr()<=REACH*REACH;
    }

    private void connect() {
        if(hit||target==null||!target.isAlive()||!withinReach(launch,target.position()))return;
        if(mob.getBoundingBox().inflate(CONTACT).intersects(target.getBoundingBox())
                &&mob.hasLineOfSight(target)&&mob.level() instanceof ServerLevel server) {
            hit=true;
            mob.doHurtTarget(server,target);
        }
    }

    /** A moving tip with two arms trailing behind it. All points stay
     * between the crocodile and its target, at the surface of the water. */
    public static Vec3 wakePoint(Vec3 from,Vec3 to,double progress,int row,int side) {
        var d=to.subtract(from);
        double length=Math.hypot(d.x,d.z);
        if(length<1.0E-4)return from;
        double tip=Math.min(REACH,length)*Math.clamp(progress,0,1);
        double back=Math.min(.32,tip*.4)*row;
        double spread=side*back*.62;
        return from.add((d.x*(tip-back)-d.z*spread)/length,0,(d.z*(tip-back)+d.x*spread)/length);
    }

    private void wake() {
        if(!(mob.level() instanceof ServerLevel server))return;
        var from=mob.position().add(0,mob.getBbHeight()*.8,0);
        for(int row=0;row<=2;row++)for(int side=-1;side<=1;side+=2) {
            if(row==0&&side==1)continue;
            var p=wakePoint(from,target.position(),core.tell().ticks()/(double)TELL_TICKS,row,side);
            var cell=BlockPos.containing(p);
            if(server.hasChunkAt(cell)&&server.getFluidState(cell).is(net.minecraft.tags.FluidTags.WATER))
                server.sendParticles(ParticleTypes.BUBBLE,p.x,p.y,p.z,2,.025,.01,.025,0);
        }
    }
}
