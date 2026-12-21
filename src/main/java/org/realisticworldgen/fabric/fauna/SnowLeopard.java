package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.ScavengeGoal;
import org.realisticworldgen.fabric.mob.StalkGoal;
import org.realisticworldgen.fabric.mob.Tell;

import java.util.UUID;

/** BIG FAUNA BF-B3 (1.4). THE SNOW LEOPARD: a smoky, rosetted cat of the crags with a tail as thick as its leg, a hunter of the ibex, the
 *  goat and the rabbit that sleeps off a kill on a ledge of its own.
 *
 *  <h2>What it does</h2>
 *  <ul>
 *  <li>HUNTS ({@link SnowLeopardHunt}): the shared stalk, hungry only, wild prey only ({@code WildPrey}), and sated for two days after a
 *      kill; the meat the prey drops it eats ({@code ScavengeGoal}).</li>
 *  <li>LEAPS ({@link SnowLeopardLeapGoal}, {@link SnowLeopardLeap}): across 4 and up 2 where a walk will not do, at its quarry
 *      (a pounce) or at the ledge it is making for.</li>
 *  <li>LIES UP ({@link SnowLeopardLedgeGoal}): on a claimed, jittered rock ledge, sated or tired, REST then SLEEP.</li>
 *  <li>NEVER ATTACKS A PLAYER: cornered and hit it hisses 12 ticks and swipes once ({@link SnowLeopardDefendGoal}); otherwise it
 *      keeps away from a person (its mind flees) and hunts only the animals above.</li>
 *  </ul>
 *  The render contract is {@link #work()}, {@link #hissSync()} and {@link #individual()}; the client reads them in
 *  {@code SnowLeopardRenderState}. */
public final class SnowLeopard extends Animal implements Mind.Holder,MobBehaviour.Alarmable,MobBehaviour.Busy,SnowLeopardLeapGoal.Leaper {
    /** Every state the model draws that the server decides (walk and gallop are read from the speed on the client). */
    public enum Work {IDLE,STALK,CROUCH,POUNCE,LEAP,EAT,REST,SLEEP,HISS,SWIPE}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(SnowLeopard.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> HISS=SynchedEntityData.defineId(SnowLeopard.class,EntityDataSerializers.INT);

    /** Hitbox (design 1.0): an ocelot's own box, .6 by .7; a cub is .45 of it. */
    public static final float WIDE=.6F,TALL=.7F,EYES=.55F,CUB=.45F;
    public static final double HEALTH=22,SPEED=.3,KNOCKBACK=.1;
    /** A swipe shows for this many ticks. */
    public static final int SWIPE_TICKS=8;
    /** A crouch before the pounce: it is within this many blocks of its quarry and still stalking. */
    public static final double CROUCH_WITHIN=7;

    private Mind mind;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private SnowLeopardHunt hunt;
    private SnowLeopardLedgeGoal ledge;
    private boolean leaping,pouncing,lying,deep;
    private int alarm,swipe;
    /** Game time of its last kill, or -1 (saved). */
    private long lastKill=-1;

    public SnowLeopard(EntityType<? extends SnowLeopard> type,Level level) {super(type,level);}

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,HEALTH)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.KNOCKBACK_RESISTANCE,KNOCKBACK)
                .add(Attributes.ATTACK_DAMAGE,SnowLeopardDefendGoal.DAMAGE)
                .add(Attributes.ATTACK_KNOCKBACK,.3)
                .add(Attributes.FOLLOW_RANGE,28)
                .add(Attributes.STEP_HEIGHT,1.0);
    }

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.SNOW_LEOPARD,random);return mind;}

    /** Ten goals of its own: the defence, the leap, the hunt, the scavenge, the ledge, a stroll and a look round, and the three the mind
     *  wires (watching, the drink and the rest). */
    @Override protected void registerGoals() {
        // A nearby hit starts a warning before the ordinary flee goal takes over.
        goalSelector.addGoal(0,new SnowLeopardDefendGoal(this));
        var wiring=Minds.wire(this,mind(),goalSelector).wary(1,1.5,null);
        goalSelector.addGoal(2,new SnowLeopardLeapGoal(this,this::leapAt,this::pouncingNow,this));
        hunt=new SnowLeopardHunt(this);
        goalSelector.addGoal(3,hunt);
        goalSelector.addGoal(4,new ScavengeGoal(this,1.1,24,true,
                ()->!isBaby()&&mind().wants(Mind.Need.HUNGER)&&!SnowLeopardHunt.sated(level().getGameTime(),lastKill),
                ()->mind().ate(null,.3F)));
        wiring.drink(5,.8);
        ledge=new SnowLeopardLedgeGoal(this);
        goalSelector.addGoal(6,ledge);
        wiring.rest(6);
        goalSelector.addGoal(7,new WaterAvoidingRandomStrollGoal(this,.6,160));
        goalSelector.addGoal(9,new RandomLookAroundGoal(this));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)0);
        data.define(HISS,0);
    }

    // ---------------------------------------------------------------- the render contract

    // Client pose clocks. A cat first tracked asleep is already settled.
    public static final int LIE_TICKS=20,DOZE_TICKS=12;
    private int lyingTicks=LIE_TICKS+1,sleepingTicks=DOZE_TICKS+1;
    public int lyingTicks() {return lyingTicks;}
    public int sleepingTicks() {return sleepingTicks;}

    public Work work() {
        int i=entityData.get(WORK);
        return Work.values()[Math.clamp(i,0,Work.values().length-1)];
    }
    /** The synced hiss number ({@link Tell#sync}): 0, or 1 plus the ticks the hiss has run. */
    public int hissSync() {return entityData.get(HISS);}
    /** 0 to 1 from the UUID: puts its ear flicks and tail twitches out of step with the next cat. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFF)/65535F;}
    public static float individual(UUID id) {return (id.getLeastSignificantBits()&0xFFFF)/65535F;}

    // ---------------------------------------------------------------- behaviour seams

    public long lastKill() {return lastKill;}
    /** The hunt reports a kill: it is sated for two days from now. */
    public void killed(long gameTime) {lastKill=gameTime;}
    public void setHiss(Tell tell) {entityData.set(HISS,tell==null?0:tell.sync());}
    public void swiped() {swipe=SWIPE_TICKS;}
    /** The ledge goal: lying up, and whether it is asleep. */
    public void lieUp(boolean on,boolean asleep) {lying=on;deep=on&&asleep;}
    @Override public void leaping(boolean on,boolean pounce) {leaping=on;pouncing=on&&pounce;}
    private Boolean pouncingNow() {return hunt!=null&&hunt.stage()==StalkGoal.Stage.RUSH;}
    /** Where it means to go, for the leap: the quarry it rushes, else the ledge it walks to. */
    private Vec3 leapAt() {
        if(hunt!=null&&hunt.stage()==StalkGoal.Stage.RUSH&&hunt.quarry()!=null&&hunt.quarry().isAlive()) return hunt.quarry().position();
        return ledge==null?null:ledge.destination();
    }
    @Override public void setDoing(MobBehaviour.Doing doing) {this.doing=doing;}
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {}
    @Override public void setAlarm(boolean alarmed) {if(alarmed) alarm=Math.max(alarm,60);}
    @Override public boolean alarmed() {return alarm>0;}

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            int pose=entityData.get(WORK);
            boolean asleep=pose==Work.SLEEP.ordinal();
            lyingTicks=asleep||pose==Work.REST.ordinal()?Math.min(lyingTicks+1,LIE_TICKS+1):0;
            sleepingTicks=asleep?Math.min(sleepingTicks+1,DOZE_TICKS+1):0;
            return;
        }
        if(alarm>0) alarm--;
        if(swipe>0) swipe--;
        Work work=Work.IDLE;
        var stage=hunt==null?null:hunt.stage();
        if(Tell.winding(entityData.get(HISS))) work=Work.HISS;
        else if(swipe>0) work=Work.SWIPE;
        else if(leaping) work=pouncing?Work.POUNCE:Work.LEAP;
        else if(stage==StalkGoal.Stage.EAT||doing==MobBehaviour.Doing.SCAVENGE) work=Work.EAT;
        else if(stage==StalkGoal.Stage.STALK) {
            var q=hunt.quarry();
            work=q!=null&&distanceTo(q)<CROUCH_WITHIN?Work.CROUCH:Work.STALK;
        }
        else if(lying) work=deep?Work.SLEEP:Work.REST;
        else if(doing==MobBehaviour.Doing.SLEEP) work=Work.SLEEP;
        if(work==Work.HISS&&work()!=work&&!isBaby())BigFaunaCall.SNOW_LEOPARD_HISS.say(this);
        entityData.set(WORK,(byte)work.ordinal());
    }

    // ---------------------------------------------------------------- spawning, breeding, dying

    /** R202. The crag rule ({@link MobSpawns#cragColumn}, the ibex's own): where its prey lives. */
    public static boolean checkSpawnRules(EntityType<SnowLeopard> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return MobSpawns.onCrag(level,pos);
    }
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.RABBIT)||stack.is(Items.MUTTON);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=SnowLeopardContent.SNOW_LEOPARD.create(level,EntitySpawnReason.BREEDING);
        LandStock.inherit(this,other,child);
        return child;
    }

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()) setAlarm(true);
        return hurt;
    }
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putLong("LastKill",lastKill);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        lastKill=input.getLongOr("LastKill",-1L);
        alarm=0;
    }

    @Override public boolean removeWhenFarAway(double distance) {return false;}
    private static final EntityDimensions CUB_BOX=EntityDimensions.scalable(WIDE*CUB,TALL*CUB).withEyeHeight(EYES*CUB);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?CUB_BOX:super.getDefaultDimensions(pose);}
    @Override public boolean canBeLeashed() {return false;}
    /** A cat is not a mount. */
    @Override protected boolean canAddPassenger(Entity passenger) {return false;}
}
