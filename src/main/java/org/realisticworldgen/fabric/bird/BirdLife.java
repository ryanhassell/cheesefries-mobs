package org.realisticworldgen.fabric.bird;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.UUID;

/** BIRDS-NESTS 8.1 (BN-12). THE LIFE THE KEPT BIRDS SHARE: the saved pair (mate, sex), the idle act the model and the
 *  courtship read, and the one loose walk. Heron, duck and woodpecker each hold one and answer the {@link
 *  BirdBehaviour.Nester} contract through it, so the three do not carry three copies of the same fields.
 *
 *  <ul>
 *  <li><b>Pair and sex</b>: {@code mate} and {@code male} are SAVED ({@link #save}, {@link #load}); sex is assigned once at
 *      spawn by {@link Courtship#sexAtSpawn} ({@link #spawned}).</li>
 *  <li><b>The loose walk</b> ({@link #walkTo}): a picked cell is CLAIMED ({@link Spots.Claims}) and the bird aims at a
 *      jittered point of it ({@link Spots#jitter}), reached by {@link Spots#approach}. Never a block centre.</li>
 *  <li><b>Fall damage</b> ({@link #hurtsOnFall}): never a chick ({@link Brood#fallSafe}), never a flier.</li>
 *  </ul> */
public final class BirdLife {
    /** Claim kinds of the kept birds: a spot on the pond (two ducks may share a wide spot) and a standing place in the shallows. */
    public static final byte POND=(byte)'W',SHALLOW=(byte)'H';
    public static final int POND_CAPACITY=2,SHALLOW_CAPACITY=1;

    private UUID mate;
    private boolean male;
    private byte act;
    private int actTicks;
    private Spots.Approach walk;
    private BlockPos claimed;
    private byte claimedKind;

    /** @param id the bird's UUID: the low bit is the sex until {@link #spawned} assigns one. */
    public BirdLife(UUID id) {male=(id.getLeastSignificantBits()&1L)==0;}

    // ---------------------------------------------------------------- the pair and the act

    public UUID mate() {return mate;}
    public void setMate(UUID mate) {this.mate=mate;}
    public boolean male() {return male;}
    public void setMale(boolean male) {this.male=male;}
    public byte act() {return act;}
    public int actTicks() {return actTicks;}
    public void setAct(byte act,int ticks) {this.act=act;this.actTicks=Math.max(0,ticks);}
    /** Whether the act is a courtship display (its code lies past the routine's acts). */
    public boolean displaying() {return act>BirdRoutine.Act.values().length;}

    /** The assigned sex: opposite the nearest unpaired adult of its type within 48, else the UUID bit. Adults only. */
    public void spawned(Mob bird,net.minecraft.world.level.ServerLevelAccessor level,net.minecraft.world.entity.EntitySpawnReason reason) {
        if(!bird.isBaby()) male=Courtship.sexAtSpawn(level,bird,reason);
    }

    public void save(ValueOutput out) {
        if(mate!=null) out.putString("Mate",mate.toString());
        out.putBoolean("Male",male);
    }
    public void load(ValueInput in) {
        mate=parseMate(in.getStringOr("Mate",""));
        male=in.getBooleanOr("Male",male);
    }
    /** A saved mate id, or null for none or a damaged value. */
    public static UUID parseMate(String text) {
        if(text==null||text.isEmpty()) return null;
        try {return UUID.fromString(text);} catch(IllegalArgumentException e) {return null;}
    }

    // ---------------------------------------------------------------- falls

    /** Whether a fall hurts this bird: never a chick ({@link Brood#fallSafe}), never a flier. */
    public static boolean hurtsOnFall(Mob bird,boolean flier) {return !Brood.fallSafe(bird)&&!flier;}

    // ---------------------------------------------------------------- the loose walk

    /** Claims {@code spot} (kind, capacity), releases the cell held before, and sets off for a jittered point of it. */
    public void walkTo(Mob mob,BlockPos spot,byte kind,int capacity,double speed,double jitter) {
        var level=mob.level();
        releaseClaim(mob);
        Spots.Claims.of(level).claim(spot,kind,mob.getUUID(),capacity,level.getGameTime());
        claimed=spot;claimedKind=kind;
        walk=Spots.approach(mob,Spots.jitter(new Spots.LevelEnv(level),spot,mob.getRandom(),jitter),speed);
    }
    /** A walk to a jittered point of {@code spot} with no claim (a goal that was handed a block: the nest). */
    public void goNear(Mob mob,BlockPos spot,double speed,double jitter) {
        walk=Spots.approach(mob,Spots.jitter(new Spots.LevelEnv(mob.level()),spot,mob.getRandom(),jitter),speed);
    }
    /** One tick of the walk in hand; true while it is still going. */
    public boolean tickWalk() {
        if(walk==null) return false;
        if(walk.tick()==Spots.State.MOVING) return true;
        walk=null;
        return false;
    }
    public boolean walking() {return walk!=null;}
    /** Ends the walk and stops the navigation; the claim is kept until the next walk or {@link #releaseClaim}. */
    public void stopWalk(Mob mob) {
        if(walk!=null) {walk=null;mob.getNavigation().stop();}
    }
    public void releaseClaim(Mob mob) {
        if(claimed!=null) Spots.Claims.of(mob.level()).release(claimed,claimedKind,mob.getUUID());
        claimed=null;
    }
}
