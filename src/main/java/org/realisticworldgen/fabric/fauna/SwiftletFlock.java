package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.Heights;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.LevelClock;
import org.realisticworldgen.fabric.bird.NestClaims;
import org.realisticworldgen.fabric.bird.NestSites;
import org.realisticworldgen.fabric.bird.WallNestBlock;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** SMALL FAUNA 2 (SF2-20, design 2.14 + BIRDS-NESTS A4, A5, A7). THE CAVE SWIFTLETS: ONE entity per flock ({@link BirdFlock}), drawn as
 *  6 to 40 birds by the client.
 *
 *  <ul>
 *  <li><b>Roost.</b> Found once per flock ({@link SwiftletPlan#pickRoost}): a stone ceiling with sky within 16 sideways, a way out to the
 *      sky, and a cell no other flock holds (a {@link Spots.Claims} claim, so eight flocks stocked in one hall hang from different points).</li>
 *  <li><b>Day.</b> A flock stocked from dusk to dawn is a NIGHT flock of 16 to 40; at DUSK it begins in the sky 30 to 60 blocks out and
 *      STREAMS in, wheels over the mouth for 200 to 400 ticks, spirals down the shaft and ROOSTS on the ceiling; at DAWN it streams out and
 *      is discarded 64 blocks away. One flock stocked by day is a small DAY flock of 6 to 10 that stays.</li>
 *  <li><b>Hit or flushed</b> ({@link BirdFlock#startWheel}): in the cave it startles round the roost and settles again; in the open it
 *      wheels and then goes home (or out, past dawn). It never lands to feed.</li>
 *  <li><b>Nest duty</b> (A4, A5): see {@link SwiftletCups}. The cups are kept in {@link #nests()}; the nest's own clock hatches NESTLINGS and
 *      {@link #fledger} adds them to the nearest flock ({@link BirdFlock#fledge}, capped at 40) or, with none within {@link #FLEDGE_REACH},
 *      to a new small flock at the nest.</li>
 *  <li><b>Voices</b> (2.0.6): {@code swiftlet.click} and {@code swiftlet.twitter} (SF2-41b-ii).</li>
 *  </ul>
 *
 *  Eats: nothing in the mod. Eaten by: nothing. Drops: none. */
public class SwiftletFlock extends BirdFlock implements LevelClock.WallCupParent {
    /** A hatch fledges into a flock this close (blocks); farther, the nestlings found a new flock at the nest. */
    public static final double FLEDGE_REACH=64;
    /** A click every 100 to 300 ticks in the dark when a player is within 16; a twitter every 60 to 120 in flight within 40. */
    public static final int CLICK_MIN=100,CLICK_MAX=300,TWITTER_MIN=60,TWITTER_MAX=120;
    public static final double CLICK_HEARD=16,TWITTER_HEARD=40;
    /** The roost claim kind in {@link Spots.Claims}; a flock holds one cell at a time, for as long as it lives. */
    public static final byte ROOST_CLAIM=(byte)'W';
    public static final int ROOST_CLAIM_TTL=24000*2;

    private SwiftletPlan.Kind kind=SwiftletPlan.Kind.DAY;
    private boolean planned;
    private int nextPlan;
    private static final int PLAN_RETRY=100;
    // Allow a full sky approach, the offset mouth and room to wheel. Never trace a route across a teleport.
    private static final int MAX_RETURN=3*SwiftletPlan.OUT_FAR;
    private BlockPos roost;
    private SwiftletPlan.Way way;
    private int nextClick,nextTwitter,nextDuty,turn;
    private final List<BlockPos> cups=new ArrayList<>();

    public SwiftletFlock(EntityType<? extends BirdFlock> type,Level level) {
        super(type,level);
    }

    // ---------------------------------------------------------------- the seams a test replaces

    /** Day time now (a flock keeps its own clock out of the level's so a test sets it). */
    protected long clock() {return level().getDefaultClockTime();}
    /** The world the plan reads. */
    protected SwiftletPlan.World world() {return levelWorld(level());}
    /** The nest duty's world; null when this level cannot hold a nest (a test level). */
    protected SwiftletCups.Cups cupWorld() {
        return level() instanceof ServerLevel server&&roost!=null?new SwiftletCups.Live(server,getUUID(),roost):null;
    }
    /** The roost cells other flocks hold. */
    protected Spots.Claims roostClaims() {return CLAIMS.computeIfAbsent(level(),l->new Spots.Claims(ROOST_CLAIM_TTL));}
    private static final java.util.Map<Level,Spots.Claims> CLAIMS=java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    /** Whether a point is in a loaded chunk (a sky start in an unloaded one is refused). */
    protected boolean loaded(Vec3 at) {return level().hasChunkAt(BlockPos.containing(at));}
    /** Whether the cave's season is the breeding one. */
    protected long gameTime() {return level().getGameTime();}

    /** The plan's world over a level. */
    public static SwiftletPlan.World levelWorld(Level level) {
        return new SwiftletPlan.World() {
            private final BlockPos.MutableBlockPos m=new BlockPos.MutableBlockPos();
            @Override public boolean air(int x,int y,int z) {
                if(!level.hasChunkAt(m.set(x,y,z))) return false;
                var s=level.getBlockState(m);
                return s.getCollisionShape(level,m).isEmpty()&&s.getFluidState().isEmpty();
            }
            @Override public boolean stone(int x,int y,int z) {
                return level.hasChunkAt(m.set(x,y,z))&&org.realisticworldgen.fabric.mob.MobSpawns.wallStone(level.getBlockState(m));
            }
            @Override public boolean sky(int x,int y,int z) {return level.hasChunkAt(m.set(x,y,z))&&level.canSeeSky(m);}
            @Override public int surface(int x,int z) {
                // Rim and cruise take the maximum over the known columns.
                return level.hasChunkAt(m.set(x,0,z))?Heights.free(level,Heightmap.Types.MOTION_BLOCKING,x,z):level.getMinY();
            }
        };
    }

    // ---------------------------------------------------------------- what it is, for a test and the client

    public SwiftletPlan.Kind kind() {return kind;}
    /** Sets the kind (a flock born of a hatch is a day flock; a test sets it as finalizeSpawn would from the clock). */
    public void setKind(SwiftletPlan.Kind kind) {this.kind=kind;}
    public BlockPos roostCell() {return roost;}
    public SwiftletPlan.Way way() {return way;}
    public boolean planned() {return planned;}
    /** Whether a roost cell is held by some flock (the claim lives until the holder is removed). */
    public boolean roostClaimsHeld(BlockPos cell) {return roostClaims().held(cell,ROOST_CLAIM,gameTime());}

    // ---------------------------------------------------------------- birth

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        var out=super.finalizeSpawn(level,difficulty,reason,group);
        kind=SwiftletPlan.kindAt(level.getLevel().getDefaultClockTime());
        setCount(SwiftletPlan.rollCount(random,kind));
        return out;
    }

    /** Takes the first step after birth: find the roost and go there. Public so a test starts a flock without a server. */
    public void plan() {
        if(planned||tickCount<nextPlan) return;
        if(roost!=null) {
            // The flock may have loaded before its cave or the opening may be temporarily blocked.
            way=retainRoost()?SwiftletPlan.way(world(),roost,random):null;
            planned=way!=null;
            if(!planned) nextPlan=tickCount+PLAN_RETRY;
            return;
        }
        planned=true;
        var w=world();
        long clock=clock();
        var chosen=SwiftletPlan.pickRoost(w,blockPosition(),random,cell->roostClaims().free(cell,ROOST_CLAIM,getUUID(),1,gameTime()));
        if(chosen==null) {
            // Nowhere to roost: put down by an egg or a command it just wheels; a stocked one goes.
            if(stocked()) discard(); else startWheel(getX()+1,getZ());
            return;
        }
        roostClaims().claim(chosen.roost(),ROOST_CLAIM,getUUID(),1,gameTime());
        roost=chosen.roost();way=chosen;
        if(SwiftletPlan.streamsIn(kind,clock)) {
            var from=SwiftletPlan.skyStart(w,way,random,this::loaded);
            setPos(from.x,from.y,from.z);
            stream(SwiftletPlan.arrival(w,way,from,SwiftletPlan.rollWheel(random)),End.ROOST);
        } else roost(roost,Direction.UP);
    }
    private boolean canReachRoost() {
        return Math.hypot(getX()-roost.getX()-.5,getZ()-roost.getZ()-.5)<=MAX_RETURN&&level().hasChunkAt(roost);
    }
    // The route can still lead to an exposed cell after the roof is broken.
    // Claims are transient, so a saved home must also be reclaimed after reload.
    static boolean holdHome(SwiftletPlan.World w,BlockPos at,Spots.Claims claims,UUID self,long now) {
        int x=at.getX(),y=at.getY(),z=at.getZ();
        return w.air(x,y,z)&&w.stone(x,y+1,z)&&!w.sky(x,y,z)
                &&claims.claim(at,ROOST_CLAIM,self,1,now);
    }
    private boolean retainRoost() {
        if(!canReachRoost()) return false;
        if(holdHome(world(),roost,roostClaims(),getUUID(),gameTime())) return true;
        if(mode()==Mode.ROOST) super.startWheel(getX()+1,getZ());
        return false;
    }
    @Override public void roost(BlockPos pos,Direction face) {
        if(mode()==Mode.STREAM&&roost!=null&&!validatePlan()) {
            super.startWheel(getX()+1,getZ());
            return;
        }
        super.roost(pos,face);
    }
    /** A route can go stale between planning and the next landing, alarm or nest visit. */
    private boolean validatePlan() {
        if(!planned) return false;
        if(roost==null||retainRoost()) return true;
        way=null;
        planned=false;
        nextPlan=tickCount+PLAN_RETRY;
        return false;
    }
    private void stream(List<Vec3> route,End end) {
        beginStream(new Stream(route,end,roost,Direction.UP));
    }

    // ---------------------------------------------------------------- the step

    @Override public void serverStep() {
        if(!planned) plan();
        super.serverStep();
        if(tickCount%20==Math.floorMod(getUUID().hashCode(),20)) upkeep();
        if(tickCount>=nextDuty&&mode()==Mode.ROOST&&validatePlan()) {
            nextDuty=tickCount+SwiftletCups.EVERY;
            duty();
        }
        voices();
    }
    /** Dawn: a night flock goes out; a flock in the sky past its time is sent the same way. */
    private void upkeep() {
        if(roost==null||way==null) return;
        if(mode()==Mode.ROOST&&SwiftletPlan.leaves(kind,clock())&&validatePlan()) leave();
    }
    private void leave() {
        stream(SwiftletPlan.departure(world(),way,random.nextDouble()*Math.PI*2),End.DISCARD);
    }
    /** After a wheel: home to the roost, or out when it is past its time. A flock with no roost wheels on. */
    @Override protected void onWheelEnd() {
        if(!validatePlan()) return;
        if(roost==null||way==null) {
            if(stocked()) discard();
            return;
        }
        if(SwiftletPlan.leaves(kind,clock())) {
            // it wheeled out of the cave past dawn: out to the sky from where it is
            beginStream(new Stream(SwiftletPlan.exit(world(),way,position(),random.nextDouble()*Math.PI*2),End.DISCARD,roost,Direction.UP));
            return;
        }
        stream(SwiftletPlan.arrival(world(),way,position(),0),End.ROOST);
    }
    /** In the cave a hit or a flush startles the flock round its roost; in the open it wheels as any flock does. */
    @Override public void startWheel(double fromX,double fromZ) {
        if(roost!=null&&way!=null&&mode()!=Mode.WHEEL&&validatePlan()&&!inOpen()) {
            boolean atRest=mode()==Mode.ROOST&&position().equals(Vec3.atBottomCenterOf(roost));
            stream(SwiftletPlan.startle(world(),roost,100+random.nextInt(101),atRest),End.ROOST);
            return;
        }
        super.startWheel(fromX,fromZ);
    }
    @Override protected boolean canForage() {return false;}
    /** Whether the flock is under the open sky (not in the cave). */
    protected boolean inOpen() {
        var at=blockPosition();
        return world().sky(at.getX(),at.getY(),at.getZ());
    }

    // ---------------------------------------------------------------- nests (A4)

    /** A saved list alone does not prove attendance. Use the live holder and the same dry
     *  approach as nest duty without renewing the claim or changing the flock's plan. */
    @Override public boolean tendsCup(BlockPos pos) {
        if(mode()!=Mode.ROOST||!planned||roost==null||!roost.equals(blockPosition())||!cups.contains(pos)) return false;
        var level=level();
        if(!level.hasChunkAt(pos)||!NestClaims.claimed(level,pos)||!NestClaims.free(level,pos,getUUID(),null)) return false;
        var state=level.getBlockState(pos);
        if(!SwiftletCups.isCup(state)||!WallNestBlock.finished(state)) return false;
        var w=world();
        int x=roost.getX(),y=roost.getY(),z=roost.getZ();
        return w.stone(x,y+1,z)&&!w.sky(x,y,z)
                &&SwiftletCups.accessible(new NestSites.LevelTerrain(level),roost,pos,state.getValue(WallNestBlock.FACING));
    }

    @Override public boolean addNest(BlockPos pos) {
        if(cups.size()>=SwiftletCups.MOST||cups.contains(pos)) return false;
        cups.add(pos.immutable());
        return true;
    }
    @Override public List<BlockPos> nests() {return List.copyOf(cups);}
    @Override public BlockPos nextNest() {
        if(cups.isEmpty()) return null;
        return cups.get(turn++%cups.size());
    }
    /** One beat of the nest duty (see {@link SwiftletCups#step}), only while the flock hangs at its roost. Public so a test drives it. */
    public SwiftletCups.Did duty() {
        var world=cupWorld();
        if(world==null||roost==null) return SwiftletCups.Did.NOTHING;
        return dutyIn(world);
    }
    public SwiftletCups.Did dutyIn(SwiftletCups.Cups world) {
        var did=SwiftletCups.step(world,cups,turn,roost,random);
        if(did==SwiftletCups.Did.BUILT||did==SwiftletCups.Did.LAID) turn++;
        return did;
    }

    // ---------------------------------------------------------------- the hatch goes to the flock

    /** Pure: of the flocks near a nest the nearest within {@link #FLEDGE_REACH}, or null. */
    public static SwiftletFlock nearest(List<? extends SwiftletFlock> flocks,Vec3 nest) {
        SwiftletFlock best=null;double bestDistance=FLEDGE_REACH*FLEDGE_REACH;
        for(var f:flocks) {
            if(!f.isAlive()) continue;
            double d=f.position().distanceToSqr(nest);
            if(d<=bestDistance) {best=f;bestDistance=d;}
        }
        return best;
    }
    /** The fledge hook for this species, wrapped round {@code previous} (the default, or another flock card's): swiftlet nestlings join the
     *  nearest swiftlet flock; with none near they found a new one. Any other species goes to {@code previous}. */
    public static LevelClock.Fledger fledger(LevelClock.Fledger previous) {
        return (level,nest,species,n)->{
            if(species!=BirdEggs.Species.CAVE_SWIFTLET) {previous.fledge(level,nest,species,n);return;}
            var at=Vec3.atCenterOf(nest);
            var box=new AABB(at,at).inflate(FLEDGE_REACH);
            var flock=nearest(level.getEntitiesOfClass(SwiftletFlock.class,box,f->true),at);
            if(flock!=null) {flock.fledge(n);return;}
            var type=LevelClock.chickType(species);
            if(type==null||!(type.create(level,EntitySpawnReason.NATURAL) instanceof SwiftletFlock young)) return;
            young.snapTo(at.x,at.y,at.z,level.getRandom().nextFloat()*360F,0F);
            // a flock is at least six: the new one starts at that and is a day flock, so it stays and roosts where it hatched
            young.kind=SwiftletPlan.Kind.DAY;
            young.setCount(Math.max(BirdFlock.COUNT_MIN,n));
            level.addFreshEntity(young);
        };
    }

    // ---------------------------------------------------------------- voices (SF2-41b-ii)

    /** HOOK ({@code swiftlet.click}): the echolocation click in the dark. */
    protected SoundEvent clickVoice() {return org.realisticworldgen.fabric.AtmosphereContent.voice("swiftlet","click");}
    /** HOOK ({@code swiftlet.twitter}): the twitter of a flock on the wing. */
    protected SoundEvent twitterVoice() {return org.realisticworldgen.fabric.AtmosphereContent.voice("swiftlet","twitter");}
    private void voices() {
        if(level().isClientSide()||tickCount<nextClick&&tickCount<nextTwitter) return;
        var m=mode();
        if(m==Mode.ROOST&&tickCount>=nextClick) {
            nextClick=tickCount+CLICK_MIN+random.nextInt(CLICK_MAX-CLICK_MIN+1);
            if(!inOpen()&&level().getNearestPlayer(this,CLICK_HEARD)!=null)
                level().playSound(null,getX(),getY(),getZ(),clickVoice(),SoundSource.NEUTRAL,.5F,.96F+random.nextFloat()*.08F);
        } else if((m==Mode.STREAM||m==Mode.WHEEL)&&tickCount>=nextTwitter) {
            nextTwitter=tickCount+TWITTER_MIN+random.nextInt(TWITTER_MAX-TWITTER_MIN+1);
            if(level().getNearestPlayer(this,TWITTER_HEARD)!=null)
                level().playSound(null,getX(),getY(),getZ(),twitterVoice(),SoundSource.NEUTRAL,.5F,.96F+random.nextFloat()*.08F);
        }
    }

    // ---------------------------------------------------------------- saved

    @Override public void remove(RemovalReason reason) {
        if(roost!=null&&!level().isClientSide()) roostClaims().release(roost,ROOST_CLAIM,getUUID());
        super.remove(reason);
    }
    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putString("Kind",kind.name());
        output.putBoolean("Planned",planned);
        if(roost!=null) output.putString("Roost",roost.getX()+","+roost.getY()+","+roost.getZ());
        var sb=new StringBuilder();
        for(var c:cups) sb.append(c.getX()).append(',').append(c.getY()).append(',').append(c.getZ()).append(';');
        output.putString("Cups",sb.toString());
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        try {kind=SwiftletPlan.Kind.valueOf(input.getStringOr("Kind","DAY"));} catch(IllegalArgumentException e) {kind=SwiftletPlan.Kind.DAY;}
        planned=false;
        way=null;
        nextPlan=0;
        var r=parse(input.getStringOr("Roost",""));
        roost=r;
        cups.clear();
        for(var part:input.getStringOr("Cups","").split(";")) {
            var c=parse(part);
            if(c!=null) addNest(c);
        }
    }
    private static BlockPos parse(String text) {
        var xyz=text.split(",");
        if(xyz.length!=3) return null;
        try {return new BlockPos(Integer.parseInt(xyz[0].trim()),Integer.parseInt(xyz[1].trim()),Integer.parseInt(xyz[2].trim()));}
        catch(NumberFormatException e) {return null;}
    }
}
