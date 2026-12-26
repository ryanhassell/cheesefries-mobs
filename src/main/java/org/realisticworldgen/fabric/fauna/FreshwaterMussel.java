package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.season.Seasons;
import org.realisticworldgen.planet.Year;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** MORE FAUNA MF-B19 (design/more-fauna/freshwater_mussel.md 5 to 7, 9). THE FRESHWATER MUSSEL: a {@link Crawler} (the cheap
 *  non-living shelled body of the snails: no AI, no goals, no health, no gravity, never saved, tracked to 32 blocks, updated every
 *  20 ticks) that stands upright in a gravel or sand river bed with its siphons up. It has NO goals at all; what it does is
 *  six small pieces of one tick, each with a number:
 *  <ul>
 *  <li>CLAMP. Every {@link #SCAN_EVERY} ticks (the phase from its UUID, so a bed ripples) it reads one box of radius
 *      {@link #SCAN_RADIUS}: a new or moving survival or adventure player, a boat, or any entity whose type
 *      {@code FoodWeb} lists as a hunter of it ({@link #threatens}) pulls it into the shell for {@link Crawler#WITHDRAW_MIN} to
 *      {@link Crawler#WITHDRAW_MAX} ticks after the last disturbance. A minnow, a creative player and another mussel do not.</li>
 *  <li>SINK. Shut, it sits one unit deeper ({@link #buryTarget}); in the local winter, one deeper again, and its gape opens half as
 *      often ({@link #gapeRate}). The eased {@link #bury} is the renderer's.</li>
 *  <li>PLOUGH. One bout every {@link #PLOUGH_GAP_MIN} to {@link #PLOUGH_GAP_MAX} ticks, {@link #PLOUGH_MIN} to
 *      {@link #PLOUGH_MAX} ticks at {@link #PLOUGH_SPEED} blocks a tick (at most .32 block), along the Crawler's own look-ahead:
 *      it stays over the bed in the same water. Outside a bout {@link #crawlSpeed} is 0.</li>
 *  <li>FILTER. Client side only, near a player: while open, a vanilla {@code underwater} mote drifts into the inhalant siphon
 *      ({@link #moteDue}), at most {@link #MOTES_PER_TICK} a client tick for all mussels ({@link MoteBudget}).</li>
 *  <li>STRANDED. A mussel whose own cell has held no water for {@link #STRANDED_TICKS} ticks is discarded, no item. (A bed that
 *      drains after it was put down goes through {@link Crawler}'s own look first, within 40 ticks.)</li>
 *  <li>OPENED. The second hit by a PLAYER (the first shut it, or the clamp had) rolls {@link #pearlRoll} and gives the pearl to that
 *      player's inventory, at their feet if it is full. An arrow or an explosion only discards.</li>
 *  </ul>
 *  A clamped mussel can still be taken ({@link #takeableBy} is {@link #isAlive()}): the reaction is visible, not a wall. It never
 *  attacks. Block changes: none. */
public class FreshwaterMussel extends Crawler {
    // Armed only on successful natural admission. No save or tracking data.
    int naturalWatch;
    @Override public void checkDespawn() {
        if(naturalWatch>0&&--naturalWatch==0) {
            naturalWatch=CHECK_EVERY;
            if(!stocked())VanillaWildlife.checkLightRange(this);
        }
    }

    /** Scan period (ticks) and radius (blocks) of the clamp reflex. */
    public static final int SCAN_EVERY=20;
    public static final double SCAN_RADIUS=2.5;
    /** The plough: blocks a tick in a bout, the bout's length and the gap between bouts (ticks). */
    public static final double PLOUGH_SPEED=.0008;
    public static final int PLOUGH_MIN=200,PLOUGH_MAX=400,PLOUGH_GAP_MIN=6000,PLOUGH_GAP_MAX=12000;
    /** Ticks out of water before a mussel is discarded. */
    public static final int STRANDED_TICKS=600;
    /** The season is read this often (ticks). */
    public static final int SEASON_EVERY=200;
    /** Units (1/16 block) of the shell under the bed line: open, shut, and one more in the local winter. */
    public static final int BURY_OPEN=3,BURY_SHUT=4,BURY_WINTER=1;
    /** The eased bury moves this many units a tick. */
    public static final float BURY_EASE=.1F;
    /** The most filter motes all mussels may draw in one client tick, and the camera distance they are drawn within. */
    public static final int MOTES_PER_TICK=8,MOTE_RANGE=16;
    /** A mote is due this often, at the least (ticks): between {@link #MOTE_EVERY_MIN} and {@link #MOTE_EVERY_MAX} by individual. */
    public static final int MOTE_EVERY_MIN=40,MOTE_EVERY_MAX=80;
    /** Ticks a mote takes to reach the siphon. */
    public static final int MOTE_TRAVEL=30;
    /** Where the motes aim: right, up and forward of the feet, in blocks, in the animal's frame (forward is the way it faces).
     *  The model's inhalant tip stands within one unit (1/16 block) of this. */
    public static final Vec3 SIPHON_OFFSET=new Vec3(0,.17,.06);
    /** The winter weight of the year at and over which a place is in its local winter. */
    public static final float WINTER_AT=.5F;
    /** The pearl: one in 12 from the pearl kind, one in 30 from the swan kind. */
    public static final int PEARL_ODDS=12,SWAN_ODDS=30;
    /** The block a mussel is spread over, and the rule that two never sit closer than this (blocks) nor more than three to a block. */
    public static final double SPREAD_APART=.3;
    public static final int PER_BLOCK=3;

    private static final EntityDataAccessor<Byte> KIND=SynchedEntityData.defineId(FreshwaterMussel.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> WINTER=SynchedEntityData.defineId(FreshwaterMussel.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> PLOUGHING=SynchedEntityData.defineId(FreshwaterMussel.class,EntityDataSerializers.BOOLEAN);

    private boolean placed,kinded,wasShut;
    /** MF-V4: whether the last server tick saw it clamped, so the click sounds once on the edge and never while it stays shut. */
    private boolean clampSeen;
    /** PURE (MF-V4). The click sounds on the tick the valves shut and never while they stay shut: at most one per clamp. */
    public static boolean clampNow(boolean wasShut,boolean shut) {return shut&&!wasShut;}
    /** The animal's name in its events (MF-V4, freshwater_mussel.md 8): {@code mob.freshwater_mussel.clamp}, the quietest voice of the run. */
    public static final String ANIMAL="freshwater_mussel";
    private int dry,ploughLeft,ploughGap=-1;
    /** The eased units under the bed line, and last tick's value (the frame lerp). */
    public float bury=BURY_OPEN,buryO=BURY_OPEN;

    public FreshwaterMussel(EntityType<? extends FreshwaterMussel> type,Level level) {
        super(type,level);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(KIND,(byte)FreshwaterMusselContent.Kind.PEARL.ordinal());
        data.define(WINTER,false);
        data.define(PLOUGHING,false);
    }

    /** MF-B19. When a wader stands still the valves reopen. Compare feet with the last disturbance, so small
     *  steps accumulate but position jitter does not keep the bed shut. Forget absent players after one scan. */
    static final class Waders {
        private static final double STEP=1.0/16;
        private Map<UUID,Vec3> previous=Map.of();
        private Map<UUID,Vec3> seen;

        boolean disturbs(UUID id,Vec3 feet,boolean harmless) {
            if(harmless) return false;
            if(seen==null) seen=HashMap.newHashMap(1);
            Vec3 anchor=previous.get(id);
            boolean moved=anchor==null||anchor.distanceToSqr(feet)>=STEP*STEP;
            seen.put(id,moved?feet:anchor);
            return moved;
        }

        void finishScan() {
            previous=seen==null?Map.of():seen;
            seen=null;
        }
    }

    private final Waders waders=new Waders();

    // ---------------------------------------------------------------- the pure rules (a test calls these)

    /** What the scan found in the box: a player, a boat or another entity, with the type id and whether a player is harmless
     *  (creative, spectator or standing still). */
    public record Threat(boolean player,boolean harmless,boolean boat,String typeId) {}

    /** Whether one thing in the box shuts it: a wader who disturbed the bed, a boat, or a hunter {@code FoodWeb}
     *  lists for it. A minnow, a creative player and a spectator do not. */
    public static boolean threatens(Threat t) {
        if(t.player()) return !t.harmless();
        return t.boat()||FoodWeb.eats(t.typeId(),FoodWeb.MUSSEL);
    }
    /** Whether any of these shuts it. */
    public static boolean anyThreat(List<Threat> found) {
        for(var t:found) if(threatens(t)) return true;
        return false;
    }

    /** The pearl: one in 12 for the pearl kind, one in 30 for the swan kind. */
    public static boolean pearlRoll(FreshwaterMusselContent.Kind kind,RandomSource random) {
        return random.nextInt(kind==FreshwaterMusselContent.Kind.SWAN?SWAN_ODDS:PEARL_ODDS)==0;
    }

    /** Units under the bed line it is eased toward: 3 open, 4 shut, one more in the local winter. */
    public static int buryTarget(boolean shut,boolean winter) {
        return BURY_OPEN+(shut?BURY_SHUT-BURY_OPEN:0)+(winter?BURY_WINTER:0);
    }
    /** How often the gape opens, as a multiple of the summer rate: half in the local winter. */
    public static float gapeRate(boolean winter) {return winter?.5F:1F;}

    /** Whether a filter mote is due this tick: once per {@link #MOTE_EVERY_MIN} to {@link #MOTE_EVERY_MAX} ticks, the period and
     *  the phase from the individual (0 or more; any int), so a bed does not breathe in step. Never twice within 40 ticks. */
    public static boolean moteDue(int age,int individual) {
        int h=Math.floorMod(individual,1009);
        int every=MOTE_EVERY_MIN+h%(MOTE_EVERY_MAX-MOTE_EVERY_MIN+1);
        return Math.floorMod(age+h*7,every)==0;
    }

    /** The shared cap on motes: at most {@link #MOTES_PER_TICK} in one client tick, whoever asks. */
    public static final class MoteBudget {
        private long tick=Long.MIN_VALUE;
        private int used;
        /** Whether a mote may be drawn at this game tick. */
        public synchronized boolean take(long gameTime) {
            if(gameTime!=tick) {tick=gameTime;used=0;}
            if(used>=MOTES_PER_TICK) return false;
            used++;
            return true;
        }
    }
    /** The budget every mussel on this client draws from. */
    public static final MoteBudget MOTES=new MoteBudget();

    /** A point inside block {@code (bx,by,bz)} for one mussel of a bed: near the middle ({@link LooseSpots#point}), at least
     *  {@link #SPREAD_APART} from every other mussel in {@code others} (horizontally), or null when the block already holds
     *  {@link #PER_BLOCK} or no point is free after a dozen tries. Pure. */
    public static Vec3 spreadPoint(int bx,int by,int bz,List<Vec3> others,RandomSource random) {
        int inBlock=0;
        for(var o:others) if(Mth.floor(o.x)==bx&&Mth.floor(o.z)==bz&&Mth.floor(o.y)==by) inBlock++;
        if(inBlock>=PER_BLOCK) return null;
        var cell=new BlockPos(bx,by,bz);
        for(int tries=0;tries<12;tries++) {
            var p=LooseSpots.point(cell,by,random,LooseSpots.POINT_R);
            boolean clear=true;
            for(var o:others) if(Math.hypot(o.x-p.x,o.z-p.z)<SPREAD_APART) {clear=false;break;}
            if(clear) return p;
        }
        return null;
    }

    // ---------------------------------------------------------------- what Crawler asks

    @Override protected double crawlSpeed() {return ploughing()?PLOUGH_SPEED:0;}
    /** A meal of it feeds .15 (a pond snail .10, a crayfish .20). */
    @Override public float worth() {return .15F;}
    /** A clamped mussel can still be taken: otherwise every hunter would arrive to a shut shell and never eat. */
    @Override public boolean takeableBy(PathfinderMob hunter) {return isAlive();}

    // ---------------------------------------------------------------- state the renderer reads

    public FreshwaterMusselContent.Kind kind() {
        int k=entityData.get(KIND);
        return k==FreshwaterMusselContent.Kind.SWAN.ordinal()?FreshwaterMusselContent.Kind.SWAN:FreshwaterMusselContent.Kind.PEARL;
    }
    public boolean winter() {return entityData.get(WINTER);}
    public boolean ploughing() {return entityData.get(PLOUGHING);}
    /** 0 shut to 1 open, eased (the Crawler's {@code shut} inverted). */
    public float gape() {return 1F-shut;}
    /** 0..1 from the UUID: the phase of its gape breath and valve clap. */
    public float individual() {return Math.floorMod(getUUID().hashCode(),1000)/1000F;}
    /** Where the motes aim, in the world. */
    public Vec3 siphonPoint() {
        double rad=Math.toRadians(getYRot());
        double fx=-Math.sin(rad),fz=Math.cos(rad);
        return new Vec3(getX()+fx*SIPHON_OFFSET.z,getY()+SIPHON_OFFSET.y,getZ()+fz*SIPHON_OFFSET.z);
    }
    /** Ticks until the next plough bout, negative before the first draw. */
    public int ploughGap() {return ploughGap;}
    public int ploughLeft() {return ploughLeft;}

    // ---------------------------------------------------------------- seams (a test overrides these)

    /** The things in the clamp box, read from the level. */
    protected List<Threat> nearby() {
        var out=new ArrayList<Threat>();
        var level=level();
        var box=new AABB(getX()-SCAN_RADIUS,getY()-SCAN_RADIUS,getZ()-SCAN_RADIUS,getX()+SCAN_RADIUS,getY()+SCAN_RADIUS,getZ()+SCAN_RADIUS);
        for(Entity e:level.getEntities(this,box,x->x!=this&&!(x instanceof FreshwaterMussel))) {
            if(e instanceof Player p) {
                if(waders.disturbs(p.getUUID(),p.position(),p.isCreative()||p.isSpectator()))
                    out.add(new Threat(true,false,false,"minecraft:player"));
            }
            else if(e instanceof AbstractBoat) out.add(new Threat(false,false,true,FoodWeb.id(e)));
            else if(FoodWeb.eats(FoodWeb.id(e),FoodWeb.MUSSEL)) out.add(new Threat(false,false,false,FoodWeb.id(e)));
        }
        waders.finishScan();
        return out;
    }
    /** The other mussels within a block of this one that have already found their place (their positions), for the spread: a body
     *  still at the candidate's middle waits its turn and does not count as crowding. */
    protected List<Vec3> neighbours() {
        var out=new ArrayList<Vec3>();
        var box=new AABB(getX()-1,getY()-1,getZ()-1,getX()+1,getY()+1,getZ()+1);
        for(var m:level().getEntitiesOfClass(FreshwaterMussel.class,box)) if(m!=this&&m.placed) out.add(m.position());
        return out;
    }
    /** Which kind the water here grows. */
    protected FreshwaterMusselContent.Kind decideKind() {return FreshwaterMusselContent.kindAt(level(),blockPosition());}
    /** The local year phase, 0..1. */
    protected float yearPhase() {return Seasons.localPhase(level(),blockPosition());}
    /** Whether the cell it stands in holds water. */
    protected boolean wet() {
        var t=terrain();
        return t.liquid(blockPosition().getX(),blockPosition().getY(),blockPosition().getZ());
    }
    /** Where the pearl goes: the player's inventory, nearby if it is full. */
    protected void givePearl(Player player) {
        var stack=new ItemStack(FreshwaterMusselContent.FRESHWATER_PEARL);
        player.getInventory().placeItemBackInInventory(stack,true,Prediction.SERVER_ONLY);
    }

    // ---------------------------------------------------------------- one tick

    @Override public void tick() {
        super.tick();
        var level=level();
        if(level==null) return;
        if(level.isClientSide()) clientTick(); else serverTick();
        buryO=bury;
        bury+=Math.clamp(buryTarget(withdrawn(),winter())-bury,-BURY_EASE,BURY_EASE);
    }

    /** The server's six small pieces. Public so a test drives a mussel without waiting on the entity manager. */
    public final void serverTick() {
        if(!placed) {
            placed=true;
            // a group is put down on one candidate: spread it, or drop the body when the block is full
            var at=blockPosition();
            var p=spreadPoint(at.getX(),at.getY(),at.getZ(),neighbours(),rng());
            if(p==null) {discard();return;}
            setPos(p.x,getY(),p.z);
            clampSeen=withdrawn();
        }
        // MF-V4: the valves meet -- one soft click per clamp, on the tick it shuts (a touch, a hit, a boat, a hunter all go through withdraw).
        if(clampNow(clampSeen,withdrawn())) FaunaVoice.say(this,ANIMAL,"clamp",1F);
        clampSeen=withdrawn();
        if(!kinded) {kinded=true;entityData.set(KIND,(byte)decideKind().ordinal());}
        int phase=Math.floorMod(getUUID().hashCode(),SCAN_EVERY);
        int age=age();
        if((age+phase)%SCAN_EVERY==0) {
            if(wet()) dry=0; else if((dry+=SCAN_EVERY)>=STRANDED_TICKS) {discard();return;}
            if(anyThreat(nearby())) withdraw(withdrawTicks(rng()));
        }
        if((age+phase)%SEASON_EVERY==0) {
            boolean winter=Year.winter(yearPhase())>=WINTER_AT;
            if(winter!=winter()) entityData.set(WINTER,winter);
        }
        if(ploughGap<0) ploughGap=PLOUGH_GAP_MIN+rng().nextInt(PLOUGH_GAP_MAX-PLOUGH_GAP_MIN+1);
        if(ploughLeft>0) {
            if(--ploughLeft==0) {
                entityData.set(PLOUGHING,false);
                ploughGap=PLOUGH_GAP_MIN+rng().nextInt(PLOUGH_GAP_MAX-PLOUGH_GAP_MIN+1);
            }
        } else if(--ploughGap<=0) {
            ploughLeft=PLOUGH_MIN+rng().nextInt(PLOUGH_MAX-PLOUGH_MIN+1);
            entityData.set(PLOUGHING,true);
        }
    }

    /** The client's pieces: the clamp puff on the edge and the filter motes. */
    private void clientTick() {
        boolean shutNow=withdrawn();
        if(shutNow&&!wasShut) puff();
        wasShut=shutNow;
        var level=level();
        if(shutNow||shut>.1F) return;
        if(!moteDue(age(),Math.floorMod(getUUID().hashCode(),1009))) return;
        if(level.getNearestPlayer(this,MOTE_RANGE)==null||!MOTES.take(level.getGameTime())) return;
        var random=level.getRandom();
        var siphon=siphonPoint();
        double angle=random.nextDouble()*Math.PI*2,away=.4+random.nextDouble()*.2;
        var from=siphon.add(Math.cos(angle)*away,(random.nextDouble()-.3)*.12,Math.sin(angle)*away);
        var drift=siphon.subtract(from).scale(1.0/MOTE_TRAVEL);
        level.addParticle(ParticleTypes.UNDERWATER,from.x,from.y,from.z,drift.x,drift.y,drift.z);
    }

    /** Two grit particles of the bed on the clamp edge, the mole crab's puff. */
    private void puff() {
        var level=level();
        var under=level.getBlockState(blockPosition().below());
        if(under.isAir()) return;
        var random=level.getRandom();
        var siphon=siphonPoint();
        for(int i=0;i<2;i++)
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK,under),siphon.x,getY()+.05,siphon.z,
                    (random.nextDouble()-.5)*.04,.03,(random.nextDouble()-.5)*.04);
    }

    // ---------------------------------------------------------------- the player

    /** A hit from a player: the first shuts it (if the clamp had not), the second opens it and may give the pearl. Anything else
     *  that damages it (an arrow, an explosion: {@link Crawler#hurtServer}) goes through {@link Crawler#hit}, which only discards. */
    @Override public boolean skipAttackInteraction(Entity attacker) {
        if(attacker instanceof Player player) {
            if(!level().isClientSide()) {
                if(withdrawn()) openedBy(player); else hit();
            }
            return true;
        }
        return false;
    }
    /** The opening: the pearl at the kind's rate, then the shell is empty and gone. */
    public void openedBy(Player player) {
        if(!isAlive()||level().isClientSide()) return;
        if(pearlRoll(kind(),rng())) givePearl(player);
        discard();
    }
}
