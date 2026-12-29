package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;

/** SMALL FAUNA 2.9 (SF-9). THE CATFISH: a whiskered, scaleless fish of warm, muddy rivers and lakes, 18 texels and a hitbox of
 *  .8 x .4 at the size of the model, and some grow huge.
 *
 *  <ul>
 *  <li><b>DAY.</b> It lies in the deepest water within {@link CatfishRules#SCAN_RADIUS} blocks (one bed scan every
 *      {@link CatfishRules#SCAN_EVERY} ticks, {@link CatfishRules#deepest}), swims there, and settles on the bed; its barbels
 *      sweep slowly. An ordinary fish can ease under a bank on the same bed. It leaves a place for another only when the other is {@link CatfishRules#WORTH_MOVING} blocks deeper.</li>
 *  <li><b>NIGHT.</b> It gets up and roams along the bed at half its day speed ({@link #ROAM_SPEED}), tasting the mud; its
 *      barbels sweep fast.</li>
 *  <li><b>AMBUSH.</b> {@link SnapPreyGoal} with {@code bottomOnly}: a minnow, shrimp swarm, crayfish, bluegill or sculpin that
 *      fits its mouth, from the bed, along the bed. What it eats is the food web's row, nothing else.</li>
 *  <li><b>SIZE.</b> The {@code SCALE} attribute is its size: 0.8 to 1.2 for a new one, and 2 % of the stock's are GIANTS at 2.0 to
 *      2.6, never within 64 blocks of another. A giant is not bucketable and nothing in the mod takes it (the food web's mouth
 *      gates); it drops 3 to 5 raw. The scale is an attribute, so any catfish that is saved keeps it.</li>
 *  </ul>
 *
 *  <h2>Cheap by construction</h2>
 *  No wander goal and no path: its motion is arithmetic on its own velocity in {@link #aiStep}, like the flounder and the blind
 *  cave fish. The bed scan runs once in 400 ticks by day. After settling it can also check three blocks along the bed for
 *  shelter, validating the short lane during approach and once per 40 ticks at rest. The only entity query is the ambush goal's, every 20 ticks inside its reach box; the giant check
 *  at birth is one box query, once per catfish.
 *
 *  <h2>Render contract (2.3 and 2.9)</h2>
 *  {@link #individual()}, {@link #inWater()}, {@link #swim()}, {@link #flee()}, {@link #variant()}, and the three of its own:
 *  {@link #barbels()} (the sweep phase, radians), {@link #settled()} (0..1) and {@link #scale()} (the renderer scale is the
 *  attribute). All of them are eased on the client from the synchronised settle counter and mode. */
public final class Catfish extends AbstractFish implements Mind.Holder,SmallFauna,ShinyCharm.FreshFieldHost {
    /** What it is doing: lying in its hole, roaming the bed, swimming to a deeper place, or getting away. */
    public enum Mode {SETTLED,ROAM,GO,FLEE}
    static final EntityDataAccessor<Integer> SETTLE=SynchedEntityData.defineId(Catfish.class,EntityDataSerializers.INT);
    static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(Catfish.class,EntityDataSerializers.BYTE);

    public static final double MAX_HEALTH=8D;
    /** Ticks from afloat to lying (counted up), and how fast it gets up (counts a tick). */
    public static final int SETTLE_TICKS=40,UNSETTLE_STEP=3;
    /** Blocks a tick: swimming to a deeper place by day; roaming at night, HALF of that (design 2.9: 50 %); a flight. */
    public static final double CRUISE_SPEED=.06D,ROAM_SPEED=CRUISE_SPEED*.5D,FLEE_SPEED=.12D;
    /** How close (blocks) to the target column it must be to lie down, and how near the bed (times its scale). */
    public static final double ARRIVE=.3D,SETTLE_GAP=.5D;
    /** The gap it keeps over the bed (blocks, times its scale), and the largest vertical step a tick. */
    public static final double HOVER=.06D,CLIMB=.1D,SINK=.06D;
    /** A roam leg is this many ticks before it turns a little; a turn is this many degrees at most. */
    public static final int LEG_MIN=60,LEG_MAX=160;
    public static final double TURN_MAX_DEGREES=70D;
    /** Ticks without progress (a wall in the way) before it gives up a target and lies where it is. */
    public static final int STUCK_LIMIT=60;
    /** A flight from an otter, a heron or a bear: ticks. */
    public static final int FLEE_FOR=20;
    /** Its snap: reach in blocks and the rest after a lunge or a meal, in ticks. */
    public static final double SNAP_REACH=1.2D;
    public static final int SNAP_MIN=1200,SNAP_MAX=2400;
    /** How far under it the bed search goes, and how far up the column ahead it looks for water over a wall (blocks). */
    public static final int BED_REACH=8,CLIMB_REACH=10;

    private boolean stocked,spawnSizeRolled;
    private boolean freshCoat=true;
    private Mind mind;
    private int fleeing,legLeft,stuck;
    private double headingX=1,headingZ,fleeX=1,fleeZ,lastGap=Double.MAX_VALUE;
    /** The bed scan: the level tick of the next one, and where it sent the fish (a bed cell), or none. */
    private long nextScan;
    private BlockPos target;
    private int targetDepth;
    private final CatfishShelter shelter=new CatfishShelter();
    /** True while the ambush is lunging: nothing else moves it. */
    private boolean lunging;
    /** Bed scans made (a test counts them). */
    public int scans;
    /** Client only, eased with the previous tick's value: the render contract. */
    public float settled,settledO,swim,swimO,flee,fleeO,barbels,barbelsO;

    public Catfish(EntityType<? extends Catfish> type,Level level) {
        super(type,level);
        double angle=random.nextDouble()*Math.PI*2;
        headingX=Math.cos(angle);headingZ=Math.sin(angle);
        legLeft=LEG_MIN+random.nextInt(LEG_MAX-LEG_MIN+1);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return AbstractFish.createAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH);
    }

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.CATFISH,random);return mind;}
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** MISC removes beyond 128 blocks; a stocked body keeps WATER_AMBIENT's 64 (ABUNDANCE 2.5). */
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    /** A stocked catfish is never written to a chunk (it despawns behind the player like a fish); a bucketed or named one is. */
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}

    /** The ambush goal: a snap that also tells the body not to move on its own while it lunges. */
    private final class Ambush extends SnapPreyGoal {
        Ambush(Catfish mob) {super(mob,e->true,SNAP_REACH,SNAP_MIN,SNAP_MAX,true);}
        @Override public void start() {lunging=true;super.start();}
        @Override public void stop() {lunging=false;super.stop();}
    }
    /** No wander, no panic, no avoid goal: everything but the ambush is arithmetic in {@link #aiStep}. */
    @Override protected void registerGoals() {
        goalSelector.addGoal(1,new Ambush(this));
    }
    /** Its goals (a test counts them and finds the ambush). */
    java.util.Set<WrappedGoal> goals() {return goalSelector.getAvailableGoals();}

    // ---------------------------------------------------------------- size

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat&&!fromBucket();
        freshCoat=false;
        return fresh;
    }

    @Override public void readAdditionalSaveData(ValueInput input) {
        // An older saved catfish can have its original UUID roll with no attachment.
        freshCoat=false;
        super.readAdditionalSaveData(input);
    }

    /** The size, which is the attribute: the renderer and the hitbox both read it. */
    public float scale() {return getScale();}
    public boolean isGiant() {return CatfishRules.isGiant(getScale());}
    /** Sets the size and the hitbox with it. */
    void setSize(float scale) {
        var attribute=getAttribute(Attributes.SCALE);
        if(attribute!=null) attribute.setBaseValue(scale);
        refreshDimensions();
    }
    /** Another giant within 64 blocks (a box, one query, at birth only). */
    private boolean giantNear() {
        double r=CatfishRules.GIANT_SPACING;
        return !level().getEntitiesOfClass(Catfish.class,getBoundingBox().inflate(r,r,r),c->c!=this&&c.isAlive()&&c.isGiant()).isEmpty();
    }
    /** The size roll of a new catfish: the stock's and an egg's are rolled (2 % a giant, never beside another); a bucket or a
     *  saved one keeps what it has. {@code random} is the roll, a test hands its own. */
    void rollSize(RandomSource random) {setSize(CatfishRules.rollScale(random,giantNear()));}

    // NaturalSpawner tests the registered box before finalizeSpawn. Check the actual roll first.
    @Override public boolean checkSpawnRules(LevelAccessor level,EntitySpawnReason reason) {
        if(!super.checkSpawnRules(level,reason))return false;
        if(reason!=EntitySpawnReason.NATURAL||!firstTick)return true;
        if(!spawnSizeRolled) {
            rollSize(getRandom());
            spawnSizeRolled=true;
        }
        return SmallFaunaStock.fitsRolledFish(level,this);
    }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData data) {
        var result=super.finalizeSpawn(level,difficulty,reason,data);
        if(reason!=EntitySpawnReason.BUCKET&&reason!=EntitySpawnReason.LOAD&&reason!=EntitySpawnReason.CONVERSION
                &&!(reason==EntitySpawnReason.NATURAL&&spawnSizeRolled))rollSize(getRandom());
        return result;
    }

    // ---------------------------------------------------------------- bucket, loot

    /** A bucket takes only a catfish under scale 1.4, and a giant is left alone. */
    @Override public boolean canBePickedUpWithBucket(ItemStack bucket) {
        return super.canBePickedUpWithBucket(bucket)&&CatfishRules.bucketable(getScale());
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if(!CatfishRules.bucketable(getScale())) return InteractionResult.PASS;
        return super.mobInteract(player,hand);
    }
    /** The bucket remembers the size, so a poured-out catfish is as big as the one picked up. */
    @Override public void saveToBucketTag(ItemStack stack) {
        super.saveToBucketTag(stack);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA,stack,tag->tag.putFloat("CatfishScale",getScale()));
    }
    @Override public void loadFromBucketTag(CompoundTag tag) {
        freshCoat=false;
        super.loadFromBucketTag(tag);
        float scale=tag.getFloatOr("CatfishScale",1F);
        if(scale>=CatfishRules.NORMAL_MIN-1e-3F&&CatfishRules.bucketable(scale)) setSize(scale);
    }
    @Override public ItemStack getBucketItemStack() {return new ItemStack(CatfishContent.BUCKET_OF_CATFISH);}
    /** A giant drops 3 to 5 raw catfish (its own table); any other, one. */
    @Override protected void dropFromLootTable(ServerLevel level,DamageSource source,boolean playerKill) {
        if(isGiant()) dropFromLootTable(level,source,playerKill,CatfishContent.GIANT_LOOT);
        else super.dropFromLootTable(level,source,playerKill);
    }

    // ---------------------------------------------------------------- sounds (SF-22 points the grunt at catfish.grunt)

    @Override protected SoundEvent getFlopSound() {return WildlifeSounds.CATFISH_FLOP;}
    @Override protected SoundEvent getSwimSound() {return SoundEvents.FISH_SWIM;}
    @Override protected SoundEvent getAmbientSound() {return null;}
    /** The bucket interaction plays this only on successful capture. */
    @Override public SoundEvent getPickupSound() {return gruntSound();}
    protected SoundEvent gruntSound() {return org.realisticworldgen.fabric.AtmosphereContent.voice("catfish","grunt");}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return gruntSound();}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.CATFISH_DEATH;}
    @Override public int getMaxSpawnClusterSize() {return 1;}

    /** Where a catfish may be PLACED outside the stock: an egg, a command, a bucket anywhere in water; the stock has its own
     *  rules (the table row) and the vanilla spawner never rolls for it (no biome lists it). */
    public static boolean checkSpawnRules(EntityType<Catfish> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    // ---------------------------------------------------------------- state (synchronised)

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(SETTLE,0);
        data.define(MODE,(byte)Mode.ROAM.ordinal());
    }
    /** 0 afloat to {@link #SETTLE_TICKS} lying. */
    public int settle() {return entityData.get(SETTLE);}
    private void setSettle(int settle) {if(settle!=settle()) entityData.set(SETTLE,settle);}
    public Mode mode() {return Mode.values()[Math.clamp(entityData.get(MODE),(byte)0,(byte)(Mode.values().length-1))];}
    private void setMode(Mode mode) {if(mode()!=mode) entityData.set(MODE,(byte)mode.ordinal());}
    /** Lying in its hole. */
    public boolean lying() {return settle()>=SETTLE_TICKS;}
    /** Where the bed scan sent it (the bottom water cell of the chosen column), or null. */
    BlockPos target() {return target;}

    // ---------------------------------------------------------------- the render contract (2.3, 2.9)

    /** 0..1 from the UUID, for asymmetry. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFFL)/65535F;}
    public boolean inWater() {return isInWater();}
    public int variant() {return 0;}
    public float settled() {return settled;}
    public float settled(float partial) {return Mth.lerp(partial,settledO,settled);}
    public float swim() {return swim;}
    public float flee() {return flee;}
    /** The barbels' sweep phase: a slow wave when it lies, quick when it roams. */
    public float barbels() {return barbels;}
    public float barbels(float partial) {return Mth.lerp(partial,barbelsO,barbels);}

    // ---------------------------------------------------------------- pure rules (the tests read these)

    /** The vertical velocity that reaches {@code want} from {@code y}: eased, climbing at most {@link #CLIMB}, sinking at most {@link #SINK}. */
    public static double vertical(double want,double y) {return Math.clamp((want-y)*.35,-SINK,CLIMB);}
    /** The settle counter one tick on: up while it lies, down {@link #UNSETTLE_STEP} a tick once it is up. */
    public static int settleStep(int settle,boolean lying) {
        return lying?Math.min(SETTLE_TICKS,settle+1):Math.max(0,settle-UNSETTLE_STEP);
    }
    /** How fast the barbels sweep (radians a tick): slowly when it lies, quickly when it roams. */
    public static float barbelRate(float settled,boolean roaming) {
        return Mth.lerp(settled,roaming?.34F:.16F,.05F);
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        serverStep();
    }
    /** What a catfish does each server tick after vanilla's own step. Package-private so a test drives it on the plain test level,
     *  which is no {@code ServerLevel} and so cannot run {@code Mob.serverAiStep}. */
    void serverStep() {
        if(!isInWater()) {shelter.stop();return;}
        mind().tick(this);
        if(lunging) {shelter.stop();return;}
        if(fleeing==0&&mind().fear()>=.8F&&mind().threatAt() instanceof Vec3 at) {
            double dx=getX()-at.x,dz=getZ()-at.z,d=Math.sqrt(dx*dx+dz*dz);
            if(d<mind().flightFrom(this,mind().threat())*1.2) {
                if(d<1e-3) {dx=fleeX;dz=fleeZ;d=1;}
                fleeX=dx/d;fleeZ=dz/d;
                fleeing=FLEE_FOR;
            }
        }
        if(fleeing>0) {shelter.stop();fleeStep();return;}
        if(CatfishRules.night(level().getDefaultClockTime())) {shelter.stop();roam();} else day();
    }

    private void fleeStep() {
        fleeing--;
        setMode(Mode.FLEE);
        setSettle(settleStep(settle(),false));
        double ease=Math.max(.3,fleeing/(double)FLEE_FOR);
        setDeltaMovement(fleeX*FLEE_SPEED*ease,vertical(want(bedTop(getX(),getZ())),getY()),fleeZ*FLEE_SPEED*ease);
        headingX=fleeX;headingZ=fleeZ;
        face();
    }

    /** DAY: look for the deepest water once in {@link CatfishRules#SCAN_EVERY} ticks, swim to it, lie down. */
    private void day() {
        long now=level().getGameTime();
        if(target==null||now>=nextScan) {
            nextScan=now+CatfishRules.SCAN_EVERY;
            scan();
        }
        double bedHere=bedTop(getX(),getZ());
        if(target==null) {lie(bedHere);return;}
        double dx=target.getX()+.5-getX(),dz=target.getZ()+.5-getZ(),d=Math.sqrt(dx*dx+dz*dz);
        boolean usingBank=shelter.active();
        var cover=shelter.step(level(),target,position(),getScale(),now,lying(),hurtTime==0&&!isNoAi()&&isAlive());
        if(cover!=null) {
            if(CatfishShelter.distance(position(),cover)<=CatfishShelter.ARRIVE) {lie(bedHere);return;}
            setMode(Mode.GO);
            setSettle(settleStep(settle(),false));
            float yaw=CatfishShelter.turn(position(),cover,getYRot());
            setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
            aim(Math.toRadians(yaw+90));
            setDeltaMovement(CatfishShelter.glide(position(),cover,yaw,getScale()));
            return;
        }
        // A changed bank or a push can close the way back. Fall back to the normal local rest.
        if(usingBank) stuck=STUCK_LIMIT;
        if(d<=ARRIVE||stuck>=STUCK_LIMIT) {
            // there, or as near as it can get: down onto the bed and lie (one that cannot get down, its width over a rim, lies
            // where it rests once it has tried for STUCK_LIMIT ticks)
            if(getY()-bedHere<=SETTLE_GAP*getScale()+.1||onGround()&&stuck>=STUCK_LIMIT) {lie(bedHere);return;}
            if(onGround()) stuck++;
            setMode(Mode.GO);
            setSettle(settleStep(settle(),false));
            var v=getDeltaMovement();
            setDeltaMovement(v.x*.5,-SINK,v.z*.5);
            return;
        }
        setMode(Mode.GO);
        setSettle(settleStep(settle(),false));
        headingX=dx/d;headingZ=dz/d;
        // progress counts: a tick that did not bring it nearer (a wall) adds to the stuck count
        stuck=d<lastGap-.005?Math.max(0,stuck-1):stuck+1;
        lastGap=d;
        swim(CRUISE_SPEED);
    }

    /** One bed scan: the deepest water within reach; it goes there when that is worth the trip, and otherwise stays. */
    private void scan() {
        scans++;
        // Under a bank, measuring from the roof would make a deeper pool look shallow.
        var here=blockPosition();
        // Resting on mud can put the feet a fraction below the water cell.
        if(shelter.active()&&getY()>=target.getY()-.35&&here.getY()<target.getY()) here=here.above();
        var best=CatfishRules.deepest(level(),here,shelter.surfaceColumn(level(),target,here));
        if(best==null) return;
        if(target==null||CatfishRules.worthMoving(targetDepth,best.depth())) {
            shelter.stop();
            target=best.pos();
            targetDepth=best.depth();
            stuck=0;lastGap=Double.MAX_VALUE;
        }
    }

    /** Lying in the hole: still, over the bed, barbels sweeping. */
    private void lie(double bedHere) {
        setMode(Mode.SETTLED);
        boolean down=onGround()||getY()-bedHere<=SETTLE_GAP*getScale()+.1;
        setSettle(settleStep(settle(),down));
        var v=getDeltaMovement();
        setDeltaMovement(v.x*.5,down?Math.min(v.y,0)-.01:-SINK,v.z*.5);
    }

    /** NIGHT: up, and roaming along the bed at half speed, turning a little every leg and away from a wall. */
    private void roam() {
        setMode(Mode.ROAM);
        setSettle(settleStep(settle(),false));
        target=null;stuck=0;lastGap=Double.MAX_VALUE;
        if(--legLeft<=0) {
            legLeft=LEG_MIN+random.nextInt(LEG_MAX-LEG_MIN+1);
            turn((random.nextDouble()*2-1)*Math.toRadians(TURN_MAX_DEGREES));
        }
        swim(ROAM_SPEED);
    }

    /** Along the heading at {@code speed}, hugging the bed (it climbs a step it sees one cell ahead). */
    private void swim(double speed) {
        if((tickCount+getId())%3==0&&blockedAhead()) turn(Math.PI/2+random.nextDouble()*Math.PI/2*(random.nextBoolean()?1:-1));
        double here=bedTop(getX(),getZ()),ahead=bedTop(getX()+headingX*.9,getZ()+headingZ*.9);
        double bed=Double.isNaN(here)?ahead:Double.isNaN(ahead)?here:Math.max(here,ahead);
        setDeltaMovement(headingX*speed,vertical(want(bed),getY()),headingZ*speed);
        face();
    }
    /** The height it wants over a bed whose top is {@code bed}; with no bed in reach it sinks. */
    private double want(double bed) {return Double.isNaN(bed)?getY()-1:bed+HOVER*getScale();}

    /** Points it along {@code radians} for the next leg. */
    void aim(double radians) {headingX=Math.cos(radians);headingZ=Math.sin(radians);}
    private void turn(double radians) {
        double a=Math.atan2(headingZ,headingX)+radians;
        headingX=Math.cos(a);headingZ=Math.sin(a);
    }
    /** Whether the way ahead is shut: a shore (no water in the column ahead within {@link #CLIMB_REACH} blocks above its own height).
     *  A wall with water over it, the side of a pit or a step in the bed, is not shut: it climbs it ({@link #swim} follows the bed up). */
    private boolean blockedAhead() {
        double reach=.8+getBbWidth()*.5;
        var m=BlockPos.containing(getX()+headingX*reach,getY()+.1,getZ()+headingZ*reach).mutable();
        for(int k=0;k<=CLIMB_REACH;k++) {
            if(level().getFluidState(m).is(FluidTags.WATER)) return false;
            m.move(Direction.UP);
        }
        return true;
    }
    /** The top of the first collidable block under (x, z) within {@link #BED_REACH} of its own height, or NaN. */
    private double bedTop(double x,double z) {
        var m=BlockPos.containing(x,getY()+.6,z).mutable();
        for(int i=0;i<=BED_REACH;i++) {
            var state=level().getBlockState(m);
            var shape=state.getCollisionShape(level(),m);
            if(!shape.isEmpty()) return m.getY()+shape.max(Direction.Axis.Y);
            m.move(Direction.DOWN);
        }
        return Double.NaN;
    }
    private void face() {
        float yaw=(float)(Mth.atan2(headingZ,headingX)*Mth.RAD_TO_DEG)-90;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
    }

    /** The client eases the contract rather than switching it, so it lies down and gets up instead of snapping. */
    private void ease() {
        settledO=settled;swimO=swim;fleeO=flee;barbelsO=barbels;
        settled=Math.clamp(settle()/(float)SETTLE_TICKS,0,1);
        var mode=mode();
        swim=Math.clamp(swim+Math.clamp((mode==Mode.SETTLED?0F:1F)-swim,-.1F,.1F),0,1);
        flee=Math.clamp(flee+Math.clamp((mode==Mode.FLEE?1F:0F)-flee,-.3F,.3F),0,1);
        barbels+=barbelRate(settled,mode==Mode.ROAM||mode==Mode.FLEE);
    }
}
