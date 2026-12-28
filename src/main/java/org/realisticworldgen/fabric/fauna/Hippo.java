package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.mob.BreathGoal;
import org.realisticworldgen.fabric.mob.GrazeGoal;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.RideParentGoal;
import org.realisticworldgen.fabric.mob.Tell;
import org.realisticworldgen.fabric.mob.TrailWear;
import org.realisticworldgen.fabric.mob.WadeControl;

import java.util.UUID;

/** BIG FAUNA BF-B7 (1.8). THE HIPPO: a barrel on short legs that lies in a warm river pool by day and walks out at night to graze.
 *
 *  <h2>What it does</h2>
 *  <ul>
 *  <li>WATER BY DAY, LAND BY NIGHT ({@link HippoTripGoal}, {@link HippoDay}): at dusk the pod walks out by two or three claimed exits,
 *      grazes within {@link HippoDay#RANGE} of its pool ({@link GrazeGoal}) and is back in the water by dawn. Each animal's own
 *      edge of the day moves a few minutes so a pod does not leave on one tick.</li>
 *  <li>SINKS AND WALKS THE BED ({@link WadeControl}, sink mode): in water over half its height it sinks and walks on the bottom
 *      (the model's bed_walk), and rises only for air ({@link BreathGoal}): it comes up every 3 to 5 minutes
 *      ({@link HippoDay#budget}), its tank is sized for it, and it breathes fast at the top.</li>
 *  <li>WEARS TRAILS ({@link TrailWear}): the grass it walks to graze turns to {@code dirt_path} at the third outing and back to grass
 *      five days after the last walk; never near a built block, never past 24 path blocks to a pod.</li>
 *  <li>YAWNS, AND CHARGES ONLY IF HIT ({@link HippoWarnGoal}): a 40-tick yawn for a player within 6 of it in the water; a hit
 *      earns one tell and one short charge of {@link HippoWarnGoal#DAMAGE}, never on Peaceful.</li>
 *  <li>A CALF RIDES ITS MOTHER in the water ({@link RideParentGoal}).</li>
 *  </ul>
 *  The render contract is {@link #work()}, {@link #tellSync()}, {@link #waterline()} and {@link #individual()}; the client reads
 *  them in {@code HippoRenderState}. */
public final class Hippo extends Animal implements Mind.Holder,MobBehaviour.Busy,BreathGoal.Diver,RideParentGoal.Carrier,RideParentGoal.Young,
        ShinyCharm.FreshFieldHost {
    /** Every state the model draws that the server decides (walk and trot are read from the speed on the client). */
    public enum Work {IDLE,SUBMERGE,SURFACE,BED_WALK,GRAZE,YAWN,CHARGE,SLEEP,CHARGE_TELL}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Hippo.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> WATERLINE=SynchedEntityData.defineId(Hippo.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> TELL=SynchedEntityData.defineId(Hippo.class,EntityDataSerializers.INT);

    /** Hitbox (design 1.0): 1.7 wide, 1.6 tall, a sniffer's box; a calf is .35 of it. */
    public static final float WIDE=1.7F,TALL=1.6F,EYES=1.45F,CALF_WIDE=.6F,CALF_TALL=.56F;
    /** Health, speed, knockback resistance. */
    public static final double HEALTH=50,SPEED=.22,KNOCKBACK=.7;
    /** The water over the feet in which the model draws the top plane at the waterline (the sheet's marker). */
    public static final double WATERLINE_DEPTH=1.4;
    /** The ticks between two looks at the ground it walks on (a trail is worn by outings, not by steps). */
    public static final int WEAR_EVERY=10;
    /** How the waterline is synced: tenths of a block, to 12.7. */
    private static final double WATERLINE_UNIT=10;

    private Mind mind;
    private final WadeControl sink=new WadeControl(WadeControl.Mode.SINK,TALL);
    private final WadeControl calfWade=new WadeControl(WadeControl.Mode.WADE,CALF_TALL);
    private BreathGoal breath;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private float doingPhase;
    private boolean diving,breathing,charging,chargeTell;
    private int underSince,diveBudget;
    /** Client pose history only. TELL includes the extra one, so this is the end of the last warning tick. */
    public int lastYawn,lastYawnTick;
    private BlockPos pool;
    private UUID parent;
    private final TrailWear.Book book=new TrailWear.Book();

    @Override public boolean checkSpawnObstruction(net.minecraft.world.level.LevelReader level) {
        return org.realisticworldgen.fabric.mob.WaterSpawn.fits(this,level);
    }

    private transient boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean first=freshCoat;
        freshCoat=false;
        return first;
    }

    public Hippo(EntityType<? extends Hippo> type,Level level) {
        super(type,level);
        // Water is where it works: it walks the bed, so water does not cost it a step.
        setPathfindingMalus(PathType.WATER,0F);
        setPathfindingMalus(PathType.WATER_BORDER,0F);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,HEALTH)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.KNOCKBACK_RESISTANCE,KNOCKBACK)
                .add(Attributes.ATTACK_DAMAGE,HippoWarnGoal.DAMAGE)
                .add(Attributes.ATTACK_KNOCKBACK,1.0)
                .add(Attributes.FOLLOW_RANGE,20)
                .add(Attributes.STEP_HEIGHT,1.0);
    }

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.HIPPO,random);return mind;}

    /** Ten goals in all (2.5 allows ten): the three every mind has, and seven of its own, with no vanilla float (the {@link WadeControl}
     *  decides when it rises): the breath, the yawn and charge, the three walks (one goal), the calf's ride, the graze, the rest and a
     *  look at a player. */
    @Override protected void registerGoals() {
        breath=new BreathGoal(this,this,1.0);
        goalSelector.addGoal(0,breath);
        goalSelector.addGoal(1,new HippoWarnGoal(this));
        var wiring=Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(2,new HippoTripGoal(this,mind(),.9,()->HippoDay.jitter(getUUID()),()->pool,at->pool=at));
        goalSelector.addGoal(3,new RideParentGoal(this,1.0,16));
        goalSelector.addGoal(4,new GrazeGoal(this,this,.7,()->mind().hunger()>.2F&&!isInWater(),GrazeGoal::forage,
                worth->mind().ate(null,Math.min(.4F,worth*.1F))));
        wiring.rest(6);
        goalSelector.addGoal(8,new LookAtPlayerGoal(this,Player.class,10));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)0);
        data.define(WATERLINE,(byte)0);
        data.define(TELL,0);
    }

    // ---------------------------------------------------------------- the render contract

    public Work work() {
        int i=entityData.get(WORK);
        return Work.values()[Math.clamp(i,0,Work.values().length-1)];
    }
    /** The synced tell number ({@link Tell#sync}): 0, or 1 plus the ticks the yawn or the charge's tell has run. */
    public int tellSync() {return entityData.get(TELL);}
    /** The water over its feet, blocks (0 on land): the model puts the top plane at it when it is about {@link #WATERLINE_DEPTH}. */
    public float waterline() {return (float)(entityData.get(WATERLINE)/WATERLINE_UNIT);}
    /** 0 to 1 from the UUID: puts its ear flicks and glances out of step with the next hippo. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFF)/65535F;}

    // ---------------------------------------------------------------- behaviour seams

    public void setTell(Tell tell) {
        chargeTell=tell!=null&&tell.required()==Tell.STANDARD;
        entityData.set(TELL,tell==null?0:tell.sync());
    }
    public void setCharging(boolean on) {charging=on;}
    @Override public void setDoing(MobBehaviour.Doing doing) {this.doing=doing;}
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {doingPhase=phase;}
    /** The pool it settled in (its anchor for the night's range), or null. */
    public BlockPos pool() {return pool;}

    // the diver: the shared breath goal reads these
    @Override public int underSince() {return diving?underSince:-1;}
    @Override public int diveBudget() {return diveBudget;}
    @Override public boolean hunting() {return false;}
    @Override public void holdSurface(boolean hold) {breathing=hold;}
    /** A tank sized for a 3 to 5 minute dive (see {@link HippoDay}). */
    @Override public int getMaxAirSupply() {return HippoDay.MAX_AIR;}

    // the calf's ride
    @Override public boolean willCarry(LivingEntity young) {
        return !isBaby()&&isInWater()&&!isUnderWater()&&young instanceof Hippo calf&&calf.isBaby();
    }
    @Override public UUID parent() {return parent;}
    @Override public void setParent(UUID parent) {this.parent=parent;}
    @Override protected boolean canAddPassenger(Entity passenger) {
        return passenger instanceof Hippo calf&&calf.isBaby()&&getPassengers().isEmpty();
    }
    @Override protected void addPassenger(Entity passenger) {
        super.addPassenger(passenger);
        // Older saves have the riding pair but no parent UUID. Keep an existing link on a forced ride.
        if(!level().isClientSide()&&isAlive()&&!isBaby()&&passenger instanceof Hippo calf
                &&calf.isAlive()&&calf.isBaby()&&calf.parent()==null) calf.setParent(getUUID());
    }

    // ---------------------------------------------------------------- the tick

    private int nextHonk=400,answerAt;

    // One nearby adult can reply after the first honk ends. Replies cannot
    // start another exchange, even where two pods share the same pool.
    private void podCall(Work next) {
        if(isBaby()||isSilent()||tickCount<nextHonk)return;
        if(answerAt!=0&&tickCount<answerAt)return;
        boolean reply=answerAt!=0;
        answerAt=0;
        if(!isInWater()||isUnderWater()||(next!=Work.SURFACE&&next!=Work.SUBMERGE&&next!=Work.BED_WALK))return;
        if(!reply&&(tickCount%80!=0||random.nextInt(10)!=0))return;
        BigFaunaCall.HIPPO_HONK.say(this);
        nextHonk=tickCount+900;
        if(reply)return;
        for(var other:level().getEntitiesOfClass(Hippo.class,getBoundingBox().inflate(16))) {
            if(other==this||other.isBaby()||other.isSilent()||other.isUnderWater()||!other.isInWater()
                    ||other.answerAt!=0||other.tickCount<other.nextHonk)continue;
            other.answerAt=other.tickCount+52;
            break;
        }
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            int sync=tellSync();
            if(sync>0) {
                lastYawn=entityData.get(WORK)==Work.YAWN.ordinal()?sync:0;
                lastYawnTick=tickCount;
            }
            return;
        }
        // A dive starts the tick the eyes go under and rolls its budget then (3 to 5 minutes).
        if(isUnderWater()) {
            if(!diving) {diving=true;underSince=tickCount;diveBudget=HippoDay.budget(random);}
        } else {
            diving=false;
            if(getAirSupply()<getMaxAirSupply()) setAirSupply(HippoDay.refill(getAirSupply()));
        }
        // A calf floats where a grown hippo sinks.
        var buoyancy=(isBaby()?calfWade:sink).tick(this,breath!=null&&breath.active());
        double depth=isInWater()?(isBaby()?calfWade:sink).depth():0;
        entityData.set(WATERLINE,(byte)Math.clamp((int)Math.round(depth*WATERLINE_UNIT),0,127));
        Work next=decide(buoyancy);
        if(next==Work.YAWN&&work()!=next&&!isBaby())BigFaunaCall.HIPPO_YAWN.say(this);
        entityData.set(WORK,(byte)next.ordinal());
        podCall(next);
        if(isInWater()&&!isUnderWater()&&tickCount%40==0) rememberPool();
        if(!isBaby()&&tickCount%WEAR_EVERY==0) wear();
    }
    /** The pool it floats in is its anchor for the night, kept while it is in the water by day. */
    private void rememberPool() {
        if(!HippoDay.ashore(level().getDefaultClockTime(),HippoDay.jitter(getUUID()))) pool=blockPosition();
    }
    /** The state the model draws, decided in one place so two can never both be true. */
    private Work decide(WadeControl.Buoyancy buoyancy) {
        if(charging) return Work.CHARGE;
        if(Tell.winding(entityData.get(TELL))) return chargeTell?Work.CHARGE_TELL:Work.YAWN;
        if(isInWater()) {
            if(breath!=null&&breath.active()) return Work.SURFACE;
            boolean moving=getDeltaMovement().horizontalDistanceSqr()>2.5e-3;
            return moving&&buoyancy==WadeControl.Buoyancy.SINK?Work.BED_WALK:Work.SUBMERGE;
        }
        return switch(doing) {
            case GRAZE->Work.GRAZE;
            case SLEEP->Work.SLEEP;
            default->Work.IDLE;
        };
    }
    /** A walk over grass at night counts toward a trail (a pass is an outing, see {@link TrailWear}). */
    private void wear() {
        if(!onGround()||isInWater()||!(level() instanceof ServerLevel server)) return;
        if(!HippoDay.ashore(level().getDefaultClockTime(),HippoDay.jitter(getUUID()))) return;
        TrailWear.step(book,new TrailWear.LevelGround(server),blockPosition().below(),server.getGameTime());
    }

    // ---------------------------------------------------------------- spawning, breeding, dying

    /** R202. The column rule ({@link HippoContent#hippoPoolColumn}): a warm river or lake pool with grass near. */
    public static boolean checkSpawnRules(EntityType<Hippo> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return HippoContent.inHippoPool(level,pos);
    }
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.HAY_BLOCK);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=HippoContent.HIPPO.create(level,EntitySpawnReason.BREEDING);
        LandStock.inherit(this,other,child);
        return child;
    }
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if(pool!=null) output.putLong("Pool",pool.asLong());
        if(parent!=null) output.store("Parent",UUIDUtil.CODEC,parent);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        freshCoat=false; // A resident without a saved choice must keep its original appearance.
        super.readAdditionalSaveData(input);
        pool=input.getLong("Pool").map(BlockPos::of).orElse(null);
        parent=input.read("Parent",UUIDUtil.CODEC).orElse(null);
    }
    @Override public void restoreFrom(Entity old) {
        super.restoreFrom(old);
        // The family can travel together, but the grazing pool belongs to the old level.
        if(old.level()!=level()) pool=null;
    }

    @Override public boolean removeWhenFarAway(double distance) {return false;}
    private static final EntityDimensions CALF=EntityDimensions.scalable(CALF_WIDE,CALF_TALL).withEyeHeight(.5F);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?CALF:super.getDefaultDimensions(pose);}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected Entity.MovementEmission getMovementEmission() {return Entity.MovementEmission.ALL;}
}
