package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdSeason;
import org.realisticworldgen.fabric.bird.LevelClock;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** SMALL FAUNA 2 (SF2-21, design 2.15 + BIRDS-NESTS A4, A5, A7). THE SNOW BUNTING FLOCK: ONE entity per flock ({@link BirdFlock}), drawn as
 *  6 to 40 birds by the client.
 *
 *  <ul>
 *  <li><b>Season.</b> Plumage is a synced byte ({@link BuntingPlan.Plumage}) that follows {@link BirdSeason#nesting}: a breeding flock
 *      (6 to 10 birds) is white with a black back, a winter flock (10 to 20) is brown-washed. The season is read again every
 *      {@link BuntingPlan#SEASON_EVERY} ticks, so a flock that lives through the turn changes its coat.</li>
 *  <li><b>Feed.</b> The members stand on the ground in a 4 x 4 to 6 x 6 patch, hopping and pecking ({@link BirdFlock}). Every 200 to
 *      600 ticks the patch ROLLS forward 2 to 4 blocks (the rear birds leapfrog the front: the client reads the synced
 *      {@link #roll()} counter); the flock itself glides there at {@link BuntingPlan#ROLL_SPEED} a tick and only onto ground it can walk
 *      to (level with it or down a step, inside its tether, with no player near). On a glacier it takes one ice worm per 100 ticks
 *      ({@link BirdFlock#forage}: the worm's {@code takeableBy} asks {@code #realistic_worldgen:eats/ice_worm}, which lists this type).</li>
 *  <li><b>Wheel.</b> A player within 10 (5 sneaking), a hit, or one tick in 2000 sends it up ({@link BirdFlock#startWheel}); the wings flash
 *      white on each turn (the draw). It comes down 10 to 20 blocks away: the next patch is picked with {@link Spots#pick} among cells a
 *      flock can stand on, no player near and no other flock's patch within {@link BirdFlock#CLAIM_GAP}, with a worm under it scoring higher.</li>
 *  <li><b>Nest duty</b> (A4, A5): see {@link BuntingNests}. The nests are kept in {@link #nests()}; the nest's own clock hatches NESTLINGS and
 *      {@link #fledger} adds them to the nearest flock ({@link BirdFlock#fledge}, capped at 40) or, with none within
 *      {@link BuntingPlan#FLEDGE_REACH}, to a new small flock at the nest.</li>
 *  <li><b>Voice</b> (2.0.6): {@code snow_bunting.trill} (SF2-41b-ii).</li>
 *  </ul>
 *
 *  Eats: ice worm. Eaten by: nothing. Drops: none. Render contract: {@code count}, {@code mode}, {@code seed}, {@code roll}, {@code plumage}. */
public class BuntingFlock extends BirdFlock {
    private static final EntityDataAccessor<Byte> PLUMAGE=SynchedEntityData.defineId(BuntingFlock.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> ROLL=SynchedEntityData.defineId(BuntingFlock.class,EntityDataSerializers.BYTE);

    private final List<BlockPos> crevices=new ArrayList<>();
    private final Set<BlockPos> laid=new LinkedHashSet<>();
    private int nextRoll,nextDuty,nextSeason,nextTrill,turn,glideTicks;
    private double rollHeading;
    private Vec3 rollTo;
    private boolean started;
    private Roll clientRoll;

    /** Origin of an observed feeding shuffle. A joining client gets the counter, not a replay. */
    public record Roll(int tick,Vec3 from) {}
    public Roll clientRoll() {return clientRoll;}
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if(!level().isClientSide()||tickCount==0)return;
        if(key==ROLL||clientRoll!=null) {
            if(mode()!=Mode.FEED)clientRoll=null;
            else if(key==ROLL)clientRoll=new Roll(tickCount,position());
        }
    }

    public BuntingFlock(EntityType<? extends BirdFlock> type,Level level) {
        super(type,level);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(PLUMAGE,(byte)BuntingPlan.Plumage.WINTER.ordinal());
        data.define(ROLL,(byte)0);
    }

    // ---------------------------------------------------------------- the seams a test replaces

    /** Whether the place is in its breeding season now ({@link BirdSeason#nesting}). */
    protected boolean breedingSeason() {return BirdSeason.nesting(level(),blockPosition());}
    /** The nest duty's world; null when this level cannot hold a nest (a test level). */
    protected BuntingNests.World nestWorld() {
        return level() instanceof ServerLevel server?new BuntingNests.Live(server,getUUID(),blockPosition()):null;
    }
    /** Whether a worm lies in the patch round a spot (the patch scores higher for it). */
    protected boolean wormsAt(Vec3 spot) {
        double half=PATCH_MAX/2.0;
        return !level().getEntitiesOfClass(IceWorm.class,new AABB(spot.x-half,spot.y-.5,spot.z-half,spot.x+half,spot.y+1.5,spot.z+half),w->w.takeableBy(this)).isEmpty();
    }
    /** Whether a feeding flock rises of its own accord this tick (one in {@link BuntingPlan#WHEEL_ODDS}). A test sets it. */
    protected boolean wheelsAtRandom() {return BuntingPlan.wheelsNow(random);}
    /** Moves the flock by a glide step (the move keeps it on the ground). A test sets the position instead. */
    protected void glide(Vec3 step) {move(MoverType.SELF,new Vec3(step.x,-.08,step.z));}

    // ---------------------------------------------------------------- the render contract

    public BuntingPlan.Plumage plumage() {return BuntingPlan.Plumage.from(entityData.get(PLUMAGE));}
    public void setPlumage(BuntingPlan.Plumage plumage) {entityData.set(PLUMAGE,(byte)plumage.ordinal());}
    /** How many times the patch has rolled forward (wraps at 127): the client leapfrogs the rear birds over the front on each change. */
    public int roll() {return entityData.get(ROLL);}
    /** Where the flock is gliding to, or null. */
    public Vec3 rollTo() {return rollTo;}
    public double rollHeading() {return rollHeading;}

    // ---------------------------------------------------------------- birth

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        var out=super.finalizeSpawn(level,difficulty,reason,group);
        boolean breeding=breedingSeason();
        begin(breeding);
        setCount(BuntingPlan.rollCount(random,breeding));
        return out;
    }
    /** What a flock is at its start: the coat of the season, a first roll heading and the first roll's time. Public so a test starts one. */
    public void begin(boolean breeding) {
        started=true;
        setPlumage(BuntingPlan.Plumage.of(breeding));
        rollHeading=random.nextDouble()*Math.PI*2;
        nextRoll=tickCount+BuntingPlan.rollDelay(random);
        nextSeason=tickCount+BuntingPlan.SEASON_EVERY;
        nextDuty=tickCount+BuntingPlan.EVERY;
    }

    // ---------------------------------------------------------------- the step

    @Override public void serverStep() {
        if(!started) begin(breedingSeason());
        super.serverStep();
        var mode=mode();
        if(mode==Mode.FEED) {
            if(rollTo!=null) glideStep();
            else if(tickCount>=nextRoll) startRoll();
            // the random 1-in-2000 wheel is rolled while gliding too (design 2.15); startWheel ends the glide
            if(wheelsAtRandom()) startWheel(getX()+random.nextDouble()*2-1,getZ()+random.nextDouble()*2-1);
            if(tickCount>=nextDuty) {
                nextDuty=tickCount+BuntingPlan.EVERY;
                duty();
            }
        } else rollTo=null;
        if(tickCount>=nextSeason) {
            nextSeason=tickCount+BuntingPlan.SEASON_EVERY;
            setPlumage(BuntingPlan.Plumage.of(breedingSeason()));
        }
        trill();
    }

    // ---------------------------------------------------------------- the roll

    /** Picks the next place the patch rolls to: forward of the last roll, 2 to 4 blocks, onto ground the flock can walk to. Returns whether it
     *  started a roll. Public so a test drives it. */
    public boolean startRoll() {
        nextRoll=tickCount+BuntingPlan.rollDelay(random);
        double by=BuntingPlan.rollBy(random);
        var area=area();
        for(int attempt=0;attempt<BuntingPlan.ROLL_TRIES;attempt++) {
            double heading=BuntingPlan.rollHeading(rollHeading,attempt,random);
            var to=BuntingPlan.rollTarget(position(),heading,by);
            int x=Mth.floor(to.x),z=Mth.floor(to.z),y=surfaceAt(x,z);
            if(!BuntingPlan.rollable(getY(),y)||!BuntingPlan.tethered(area,to.x,to.z)) continue;
            var cell=new BlockPos(x,y,z);
            if(!landable(cell)) continue;
            if(level().getNearestPlayer(to.x,y,to.z,FLUSH_DISTANCE+2,e->e instanceof Player p&&!p.isSpectator())!=null) continue;
            rollHeading=heading;
            rollTo=new Vec3(to.x,y,to.z);
            glideTicks=0;
            entityData.set(ROLL,(byte)((roll()+1)&0x7f));
            return true;
        }
        return false;
    }
    private void glideStep() {
        var step=BuntingPlan.glideStep(position(),rollTo,BuntingPlan.ROLL_SPEED);
        glide(step);
        if(BuntingPlan.arrived(position(),rollTo)||horizontalCollision||++glideTicks>BuntingPlan.GLIDE_LIMIT) rollTo=null;
    }

    // ---------------------------------------------------------------- the next patch (A7)

    /** Where the wheel comes down: 10 to 20 blocks from where it ended, inside the tether, no player near, no other flock's patch within
     *  {@link BirdFlock#CLAIM_GAP}; {@link Spots#pick} chooses among the cells, a worm under the patch scoring higher. Null when none is. */
    @Override public Vec3 pickPatch(RandomSource random) {
        var from=position();var area=area();
        var cells=new ArrayList<BlockPos>();
        var spots=new java.util.HashMap<BlockPos,Vec3>();
        for(int i=0;i<BuntingPlan.NEXT_TRIES;i++) {
            double angle=random.nextDouble()*Math.PI*2,r=BuntingPlan.NEXT_MIN+random.nextDouble()*(BuntingPlan.NEXT_MAX-BuntingPlan.NEXT_MIN);
            int x=Mth.floor(from.x+Math.cos(angle)*r),z=Mth.floor(from.z+Math.sin(angle)*r);
            if(!BuntingPlan.tethered(area,x+.5,z+.5)) continue;
            var at=new BlockPos(x,surfaceAt(x,z),z);
            if(!landable(at)) continue;
            var spot=new Vec3(at.getX()+.5,at.getY(),at.getZ()+.5);
            if(level().getNearestPlayer(spot.x,spot.y,spot.z,FLUSH_DISTANCE+2,e->e instanceof Player p&&!p.isSpectator())!=null) continue;
            cells.add(at);spots.put(at,spot);
        }
        var claimed=claimedPatches(from);
        var got=Spots.pick(random,cells,c->wormsAt(spots.get(c))?BuntingPlan.WORM_BONUS:0,.5,c->{
            var s=spots.get(c);
            for(var k:claimed) if(Math.hypot(s.x-k.x,s.z-k.z)<CLAIM_GAP) return false;
            return true;
        });
        return got==null?null:spots.get(got);
    }

    // ---------------------------------------------------------------- nests (A4, A5)

    @Override public boolean addNest(BlockPos pos) {
        if(crevices.size()>=BuntingPlan.NESTS_MOST||crevices.contains(pos)) return false;
        crevices.add(pos.immutable());
        return true;
    }
    @Override public List<BlockPos> nests() {return List.copyOf(crevices);}
    @Override public BlockPos nextNest() {
        if(crevices.isEmpty()) return null;
        return crevices.get(turn++%crevices.size());
    }
    public Set<BlockPos> laidNests() {return Set.copyOf(laid);}
    /** One beat of the nest duty (see {@link BuntingNests#step}), only while the flock feeds. Public so a test drives it. */
    public BuntingNests.Did duty() {
        var world=nestWorld();
        return world==null?BuntingNests.Did.NOTHING:dutyIn(world);
    }
    public BuntingNests.Did dutyIn(BuntingNests.World world) {
        var did=BuntingNests.step(world,crevices,laid,turn,blockPosition(),random);
        if(did==BuntingNests.Did.BUILT||did==BuntingNests.Did.LAID) turn++;
        return did;
    }

    // ---------------------------------------------------------------- the hatch goes to the flock

    /** Pure: of the flocks near a nest the nearest within {@link BuntingPlan#FLEDGE_REACH}, or null. */
    public static BuntingFlock nearest(List<? extends BuntingFlock> flocks,Vec3 nest) {
        BuntingFlock best=null;double bestDistance=BuntingPlan.FLEDGE_REACH*BuntingPlan.FLEDGE_REACH;
        for(var f:flocks) {
            if(!f.isAlive()) continue;
            double d=f.position().distanceToSqr(nest);
            if(d<=bestDistance) {best=f;bestDistance=d;}
        }
        return best;
    }
    /** The fledge hook for this species, wrapped round {@code previous} (the default, or another flock card's): bunting nestlings join the
     *  nearest bunting flock; with none near they found a new one. Any other species goes to {@code previous}. */
    public static LevelClock.Fledger fledger(LevelClock.Fledger previous) {
        return (level,nest,species,n)->{
            if(species!=BirdEggs.Species.SNOW_BUNTING) {previous.fledge(level,nest,species,n);return;}
            var at=Vec3.atCenterOf(nest);
            var box=new AABB(at,at).inflate(BuntingPlan.FLEDGE_REACH);
            var flock=nearest(level.getEntitiesOfClass(BuntingFlock.class,box,f->true),at);
            if(flock!=null) {flock.fledge(n);return;}
            var type=LevelClock.chickType(species);
            if(type==null||!(type.create(level,EntitySpawnReason.NATURAL) instanceof BuntingFlock young)) return;
            young.snapTo(at.x,at.y,at.z,level.getRandom().nextFloat()*360F,0F);
            young.setCount(Math.max(BirdFlock.COUNT_MIN,n));
            young.begin(true);
            level.addFreshEntity(young);
        };
    }

    // ---------------------------------------------------------------- voice (SF2-41b-ii)

    /** HOOK ({@code snow_bunting.trill}): the tinkling trill of a flock on the wing. */
    protected SoundEvent trillVoice() {return org.realisticworldgen.fabric.AtmosphereContent.voice("snow_bunting","trill");}
    private void trill() {
        if(level().isClientSide()||tickCount<nextTrill) return;
        var m=mode();
        if(m!=Mode.WHEEL&&m!=Mode.STREAM) return;
        nextTrill=tickCount+BuntingPlan.TRILL_MIN+random.nextInt(BuntingPlan.TRILL_MAX-BuntingPlan.TRILL_MIN+1);
        if(level().getNearestPlayer(this,BuntingPlan.TRILL_HEARD)!=null)
            level().playSound(null,getX(),getY(),getZ(),trillVoice(),SoundSource.NEUTRAL,.5F,.96F+random.nextFloat()*.08F);
    }

    // ---------------------------------------------------------------- saved

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Plumage",plumage().ordinal());
        output.putString("Crevices",join(crevices));
        output.putString("Laid",join(laid));
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setPlumage(BuntingPlan.Plumage.from(input.getIntOr("Plumage",0)));
        crevices.clear();laid.clear();
        for(var part:input.getStringOr("Crevices","").split(";")) {var c=parse(part);if(c!=null) addNest(c);}
        for(var part:input.getStringOr("Laid","").split(";")) {var c=parse(part);if(c!=null&&crevices.contains(c)) laid.add(c);}
        started=false;rollTo=null;
    }
    private static String join(java.util.Collection<BlockPos> cells) {
        var sb=new StringBuilder();
        for(var c:cells) sb.append(c.getX()).append(',').append(c.getY()).append(',').append(c.getZ()).append(';');
        return sb.toString();
    }
    private static BlockPos parse(String text) {
        var xyz=text.split(",");
        if(xyz.length!=3) return null;
        try {return new BlockPos(Integer.parseInt(xyz[0].trim()),Integer.parseInt(xyz[1].trim()),Integer.parseInt(xyz[2].trim()));}
        catch(NumberFormatException e) {return null;}
    }
}
