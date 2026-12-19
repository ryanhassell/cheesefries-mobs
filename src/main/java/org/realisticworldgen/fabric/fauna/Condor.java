package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.Heights;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdBehaviour;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdFlight;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.DefendNestGoal;
import org.realisticworldgen.fabric.bird.NestingGoal;
import org.realisticworldgen.fabric.bird.Soar;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.ScavengeGoal;

import java.util.ArrayList;
import java.util.EnumSet;

/** BIG FAUNA BF-B9 (1.10, 2.5). THE ANDEAN CONDOR: a {@link PerchBird} (the woodpecker's base: perch, hop, flush, flight) that SOARS.
 *
 *  <ul>
 *  <li>SOAR ({@link CondorSoarGoal}, on {@link Soar}): by day it takes off, by three hops or a ledge drop, and rides ridge lift and
 *      thermals for minutes at a time, flapping only to climb out of no lift; it reads the ground at most twice every 40 ticks.</li>
 *  <li>MEAT ({@link CondorMeatGoal}): meat lying on land within 48, it comes down beside it and walks in ({@link ScavengeGoal}: pieces on
 *      the ground only, no corpses), and is sated for a day after a meal.</li>
 *  <li>ROOST ({@link CondorRoostGoal}): at night it comes down to a ledge, a claimed cell ({@link CondorSpots}), and the perch goal holds it
 *      there until morning.</li>
 *  <li>NEVER ATTACKS. It fears nothing by type: the base's flush takes it away from a person inside {@link #FLUSH}.</li></ul>
 *
 *  No nest and no chick in BF (D-B10): the base's nesting goals are taken out and {@link #chick()} is null.
 *
 *  The render contract: {@link #work()}, {@link #bank()}, {@link #doing()} and the base's {@code flightPhase}, {@code perched}, {@code perchAct},
 *  {@code motion}; {@code CondorRenderState} names the poses the install draws from them. */
public final class Condor extends PerchBird implements MobBehaviour.Busy {
    /** What the server decides in the air or on the way into it; on the ground the base's perch states and the speed say the rest. */
    public enum Work {IDLE,HOP,TAKE_OFF,FLAP,GLIDE,RIDGE,THERMAL}

    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Condor.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> BANK=SynchedEntityData.defineId(Condor.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DOING=SynchedEntityData.defineId(Condor.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DOING_PHASE=SynchedEntityData.defineId(Condor.class,EntityDataSerializers.BYTE);

    /** Hitbox (1.0): .8 wide, 1.0 tall; the wings reach out past it. */
    public static final float WIDE=.8F,TALL=1.0F,EYES=.85F;
    public static final double HEALTH=20,SPEED=.2;
    /** A person inside this many blocks flushes it (a big shy bird; half when sneaking). */
    public static final double FLUSH=12;
    /** Sated for a day (24000 ticks) after a meal. */
    public static final long SATED_FOR=24000;
    /** The ledges it roosts on and the long dwell of the night, ticks; by day it sits 600 to 1800. */
    public static final int NIGHT_DWELL=6000,DAY_DWELL=600,DAY_DWELL_SPREAD=1200;
    /** The nest the base asks for and never gets: BF has no condor nest (D-B10). The values are never read. */
    public static final BirdBehaviour.Kind NESTING=new BirdBehaviour.Kind(BirdNestBlock.Kind.PLATFORM,BirdBehaviour.ALONE,1,1,300,4000,9000,2,0,
            BirdEggs.Species.HERON,false);

    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private long lastMeal=-1;
    private BlockPos roost;

    public Condor(EntityType<? extends Condor> type,Level level) {super(type,level,3,.05,.05);}

    public static AttributeSupplier.Builder createAttributes() {return PerchBird.createAttributes(HEALTH,SPEED);}

    // ---------------------------------------------------------------- what the shared perch bird asks of a species

    @Override protected Mind.Profile profile() {return Minds.CONDOR;}
    @Override public BirdBehaviour.Kind kind() {return NESTING;}
    @Override protected EnumSet<PerchFinder.Kind> perchKinds() {return EnumSet.of(PerchFinder.Kind.ROCK_TOP,PerchFinder.Kind.POST,PerchFinder.Kind.LOG_TOP);}
    @Override protected double flushDistance() {return FLUSH;}
    /** It preens and stretches its wings; it does not peck, sing or dust. */
    @Override protected int actWeight(Act act) {
        return switch(act) {case PREEN->4;case STRETCH->3;case BOB->1;default->0;};
    }
    /** The higher the perch the better. */
    @Override protected double perchWeight(PerchFinder.Perch perch) {return Mth.clamp((perch.point().y-getY())*.2,-1,2);}
    @Override protected int dwellTicks() {
        return night(level().getDefaultClockTime())?NIGHT_DWELL+random.nextInt(NIGHT_DWELL):DAY_DWELL+random.nextInt(DAY_DWELL_SPREAD);
    }
    @Override public AgeableMob chick() {return null;}

    /** Ten goals at the most: the base's perch goal, and its own soar, meat and roost; the base's nest goals are taken out. */
    @Override protected void registerBirdGoals() {
        for(var wrapped:new ArrayList<>(goalSelector.getAvailableGoals())) {
            var goal=wrapped.getGoal();
            if(goal instanceof NestingGoal||goal instanceof DefendNestGoal) goalSelector.removeGoal(goal);
        }
        goalSelector.addGoal(1,new CondorMeatGoal(this));
        goalSelector.addGoal(2,new CondorSoarGoal(this));
        goalSelector.addGoal(2,new CondorRoostGoal(this));
    }

    public static boolean night(long clock) {
        long t=Math.floorMod(clock,24000L);
        return t>=12500&&t<23500;
    }
    /** The spawn rule: the column rule at the cell (a spawn egg anywhere). */
    public static boolean checkSpawnRules(EntityType<Condor> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,net.minecraft.util.RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return CondorContent.onCondorGround(level,pos);
    }

    // ---------------------------------------------------------------- coming down

    /** Down from the air, or to a roost: the nearest claimed ledge within {@link CondorSpots#ROOST_R} of the ground under it, else the
     *  ground there, flown by the base's own flight (so the climb, the descent and the flare are the ones every bird has). One heightmap
     *  read, when it begins. */
    void comeDown() {
        roost=null;
        if(!(level() instanceof net.minecraft.server.level.ServerLevel server)) return;
        int ground=Heights.free(server,net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,getBlockX(),getBlockZ());
        var from=new BlockPos(getBlockX(),ground,getBlockZ());
        var cell=CondorSpots.findRoost(new CondorSpots.LevelWorld(server),org.realisticworldgen.fabric.mob.Spots.Claims.of(server),getUUID(),from,random,
                server.getGameTime());
        roost=cell;
        flyToCell(cell==null?from:cell);
    }
    /** The ledge it was last sent to and holds a claim on, or null. */
    BlockPos roost() {return roost;}
    /** Flies to a landing point inside the cell (never its centre). */
    void flyToCell(BlockPos cell) {
        var p=org.realisticworldgen.fabric.mob.Spots.jitter(new org.realisticworldgen.fabric.mob.Spots.LevelEnv(level()),cell,random,1.0,null);
        flight().flyTo(BlockPos.containing(p),p);
    }
    /** The base's perch goal looks for a perch within a few ticks. */
    void perchAgain() {perchSoon();}

    // ---------------------------------------------------------------- sated

    /** Whether a meal at {@code lastMeal} still keeps it from meat at {@code now} (never fed: -1). */
    public static boolean sated(long now,long lastMeal) {return lastMeal>=0&&now-lastMeal<SATED_FOR;}
    boolean sated() {return sated(level().getGameTime(),lastMeal);}
    void fed() {lastMeal=level().getGameTime();mind().ate(blockPosition(),.6F);}

    // ---------------------------------------------------------------- the render contract

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)0);
        data.define(BANK,(byte)0);
        data.define(DOING,(byte)0);
        data.define(DOING_PHASE,(byte)0);
    }
    public Work work() {return Work.values()[Mth.clamp(entityData.get(WORK),0,Work.values().length-1)];}
    void setWork(Work work) {if(work()!=work) entityData.set(WORK,(byte)work.ordinal());}
    /** -1 to 1: how far the wings bank into the turn (negative left). */
    public float bank() {return entityData.get(BANK)/100F;}
    void setBank(double bank) {byte b=(byte)Math.round(Mth.clamp(bank,-1,1)*100);if(entityData.get(BANK)!=b) entityData.set(BANK,b);}
    /** Whether the server holds it in the air itself (soaring or climbing out): no gravity, no walking physics. */
    public boolean soaring() {return work().ordinal()>=Work.TAKE_OFF.ordinal();}

    @Override public MobBehaviour.Doing doing() {
        int i=entityData.get(DOING);
        return MobBehaviour.Doing.values()[Mth.clamp(i,0,MobBehaviour.Doing.values().length-1)];
    }
    @Override public void setDoing(MobBehaviour.Doing next) {doing=next;entityData.set(DOING,(byte)next.ordinal());}
    @Override public void setDoingPhase(float phase) {entityData.set(DOING_PHASE,(byte)Mth.clamp(Math.round(phase*100),0,100));}
    /** 0 to 1 through the current piece of work (the head down at the meat). */
    public float doingPhase() {return entityData.get(DOING_PHASE)/100F;}

    /** While the server soars it, the base's idea of "in the air" (its own flight) does not hold; these say what a soar says. */
    @Override public BirdFlight.Phase flightPhase() {
        return switch(work()) {
            case TAKE_OFF,FLAP->BirdFlight.Phase.CLIMB;
            case GLIDE,RIDGE,THERMAL->BirdFlight.Phase.CRUISE;
            default->super.flightPhase();
        };
    }
    @Override public boolean isFlapping() {
        var w=work();
        return w==Work.TAKE_OFF||w==Work.FLAP||(!soaring()&&super.isFlapping());
    }
    @Override protected double getDefaultGravity() {return soaring()?0:super.getDefaultGravity();}
    @Override public void travel(Vec3 input) {
        if(soaring()) return;
        super.travel(input);
    }

    // ---------------------------------------------------------------- save

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putLong("LastMeal",lastMeal);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        lastMeal=input.getLongOr("LastMeal",-1L);
    }

    /** Test seam: whether it holds no target goal. */
    boolean targetSelectorEmpty() {return targetSelector.getAvailableGoals().isEmpty();}
    /** Test seam: the goals this bird holds. */
    public java.util.List<net.minecraft.world.entity.ai.goal.Goal> goalsHeld() {return goalsForTest();}
}
