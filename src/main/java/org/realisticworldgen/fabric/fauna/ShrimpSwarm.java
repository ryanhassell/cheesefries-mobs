package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Bucketable;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.SwimControl;
import org.realisticworldgen.planet.RiverFlowLaw.SpeedClass;

import java.util.EnumSet;
import java.util.function.BiPredicate;

/** SMALL FAUNA 2.15 (SF-15). The freshwater shrimp swarm: glass shrimp and scuds of slow streams, ponds and lake edges, among
 *  roots, leaf litter and weed in the shallows. ONE server entity with ONE small hitbox stands for four to twelve shrimp; the
 *  client draws the members ({@link Swarm}, {@code ShrimpSwarmModel}: a member cap and a distance cull), so a patch costs one
 *  body, one simple AI and no more than the shared ceiling counts it for. Since SF2-3 it is a {@link SwarmEntity} of shape
 *  {@link SwarmEntity.Shape#BED}, behaviour bit for bit.
 *
 *  <ul>
 *  <li><b>Wander.</b> On the bed, slowly, within {@link #HOME_RADIUS} blocks of where it was put, in water one to two deep
 *      that runs slower than a slow current (the stock's own rule).</li>
 *  <li><b>Scatter</b> (the base's). A player, a duck or any fish, newt or turtle that eats shrimp within {@link #ALARM_REACH} blocks (one
 *      look every {@link #THINK_EVERY} ticks, in a box that size, never a radius over the level) sends the swarm two to three
 *      blocks away at {@link #SCATTER_SPEED}; the drawing spreads and regathers over {@link #SCATTER_TICKS} ticks ({@link #flee}).</li>
 *  <li><b>Eaten a few at a time</b> (the base's). {@link #takeableBy} is the food web's say; {@link #taken} removes one to three (a duck one
 *      to two) and the swarm is gone only at none.</li>
 *  <li><b>Bucketable.</b> A water bucket takes the whole swarm, the count kept.</li>
 *  <li><b>Bounded.</b> Stocked, not persistent, never saved unless a bucket or a name tag asked it to stay.</li>
 *  </ul>
 *  Render contract (2.3 and 2.15): {@link #individual}, {@link #inWater}, {@link #swim}, {@link #flee}, {@link #variant} (always 0),
 *  {@link #swarmCount}, {@link #swarmSeed}. Every shrimp's own place is computed by the client from these and the age: nothing
 *  per shrimp lives on the server. */
public final class ShrimpSwarm extends SwarmEntity implements Bucketable {
    /** 2.15: four to twelve shrimp. */
    public static final int COUNT_MIN=4,COUNT_MAX=12;
    /** The farthest (blocks) it wanders from where it was put. */
    public static final double HOME_RADIUS=6;
    /** Move-control multipliers on {@link #MOVEMENT_SPEED}: the wander and the scatter (2.15: ".2" and "1.2"). */
    public static final double WANDER_SPEED=.2,SCATTER_SPEED=1.2;
    /** A wander is thought of about every this many ticks while idle; its candidate tries. */
    public static final int WANDER_EVERY=40,WANDER_TRIES=3;
    public static final double MOVEMENT_SPEED=.12,MAX_HEALTH=4;

    /** The stock's own flow rule: slower than a slow current. A test replaces it, the way a river is not on the plain level. */
    public static volatile BiPredicate<LevelReader,BlockPos> slowWater=(l,p)->SmallFaunaStock.Rules.flowBelow(l,p,SpeedClass.SLOW);

    private Vec3 wanderTo;

    public ShrimpSwarm(EntityType<? extends ShrimpSwarm> type,Level level) {
        super(type,level);
        // It WALKS the bed: water costs it nothing to path through and it never floats (the crayfish's way).
        setPathfindingMalus(PathType.WATER,0);
        setPathfindingMalus(PathType.WATER_BORDER,0);
        getNavigation().setCanFloat(false);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED);
    }
    @Override public Shape shape() {return Shape.BED;}
    @Override public int maxCount() {return COUNT_MAX;}
    @Override public String foodId() {return FoodWeb.SHRIMP;}

    @Override protected void registerGoals() {
        goalSelector.addGoal(1,new ScatterGoal());
        goalSelector.addGoal(5,new WanderGoal());
    }

    public int variant() {return 0;}

    // ---------------------------------------------------------------- the walk

    /** The walk along the bed: the isopod's push and weight, the crayfish's way. */
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        moveRelative((float)SwimControl.FLOOR_GRIP,input);
        move(MoverType.SELF,getDeltaMovement());
        var v=getDeltaMovement();
        double up=horizontalCollision?.12:v.y*.8-SwimControl.FLOOR_WEIGHT;
        setDeltaMovement(v.x*SwimControl.FLOOR_DRAG,up,v.z*SwimControl.FLOOR_DRAG);
    }

    // ---------------------------------------------------------------- the goals

    private final class ScatterGoal extends Goal {
        ScatterGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {return run>0&&runTo!=null;}
        @Override public boolean canContinueToUse() {return run>0&&runTo!=null&&!getNavigation().isDone();}
        @Override public void start() {getNavigation().moveTo(runTo.x,runTo.y,runTo.z,SCATTER_SPEED);}
        @Override public void stop() {getNavigation().stop();}
    }
    private final class WanderGoal extends Goal {
        WanderGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(scatter>0||random.nextInt(WANDER_EVERY)!=0) return false;
            wanderTo=pickWander(random);
            return wanderTo!=null;
        }
        @Override public boolean canContinueToUse() {return scatter<=0&&wanderTo!=null&&!getNavigation().isDone();}
        @Override public void start() {getNavigation().moveTo(wanderTo.x,wanderTo.y,wanderTo.z,WANDER_SPEED);}
        @Override public void stop() {getNavigation().stop();wanderTo=null;}
    }
    /** A spot within three blocks and within {@link #HOME_RADIUS} of home that the stock would put a swarm in (water one to two
     *  deep, slower than a slow current). Of the {@link #WANDER_TRIES} candidates it takes the first that is also snug (2.15: near the
     *  bank, or under duckweed or leaves), else the first that is merely good; null after the tries find none. */
    public Vec3 pickWander(RandomSource random) {
        rehomeIfAdrift();
        var centre=home==null?blockPosition():home;
        Vec3 fallback=null;
        for(int i=0;i<WANDER_TRIES;i++) {
            double x=getX()+(random.nextDouble()*2-1)*3,z=getZ()+(random.nextDouble()*2-1)*3;
            if(!withinHome(centre.getX()+.5,centre.getZ()+.5,x,z)) continue;
            for(int dy:new int[]{0,-1,1}) {
                var cell=BlockPos.containing(x,getY()+dy,z);
                if(!goodSpot(level(),cell)) continue;
                var spot=new Vec3(x,cell.getY(),z);
                if(snug(level(),cell)) return spot;
                if(fallback==null) fallback=spot;
                break;
            }
        }
        return fallback;
    }
    /** A swarm farther from home than a wander plus a run can bring it back (a chase after chase, the river's drift, or a planet seam
     *  that moved every entity across the world) takes where it is now for its home, so the leash never locks it still. */
    public void rehomeIfAdrift() {
        if(home!=null&&adrift(home.getX()+.5,home.getZ()+.5,getX(),getZ())) home=blockPosition();
    }
    /** Pure: farther from home than {@link #HOME_RADIUS} plus the longest run, where a wander (three blocks from here) can no longer
     *  reach a spot inside the leash. */
    public static boolean adrift(double homeX,double homeZ,double x,double z) {
        return Math.hypot(x-homeX,z-homeZ)>HOME_RADIUS+RUN_MAX;
    }
    /** The shallows it likes (2.15, "among roots, leaf litter and weed"): a bank (a solid, non-water block beside the cell) or a cover
     *  (a block that is neither air nor water on the surface above the water column: duckweed, a lily pad, a leaf mat). */
    static boolean snug(LevelReader level,BlockPos cell) {
        for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var state=level.getBlockState(cell.relative(side));
            if(!state.isAir()&&state.getFluidState().isEmpty()) return true;
        }
        var top=cell.above();
        for(int i=0;i<3&&level.getFluidState(top).is(FluidTags.WATER);i++) top=top.above();
        var cover=level.getBlockState(top);
        return !cover.isAir()&&cover.getFluidState().isEmpty();
    }
    /** Pure: inside the leash. */
    public static boolean withinHome(double homeX,double homeZ,double x,double z) {
        return Math.hypot(x-homeX,z-homeZ)<=HOME_RADIUS;
    }
    /** The water rule of a wander (and the stock's): water, one or two deep, flow slower than slow. */
    static boolean goodSpot(LevelReader level,BlockPos cell) {
        return SmallFaunaStock.Rules.water(level,cell)&&SmallFaunaStock.Rules.depthIn(level,cell,1,2)&&slowWater.test(level,cell);
    }

    // ---------------------------------------------------------------- eaten a few at a time (Prey)

    /** The take rule, pure: alive, not carried off, some left, and a hunter the food web lets eat shrimp. */
    public static boolean takeable(String hunterId,boolean alive,boolean passenger,int count) {
        return takeable(FoodWeb.SHRIMP,hunterId,alive,passenger,count);
    }
    /** A shrimp swarm is a snack: the food web's .08. */
    @Override public float worth() {return .08F;}

    // ---------------------------------------------------------------- where it comes from

    /** A swarm of four to twelve is rolled once, unless it came out of a bucket (the bucket carries its own count). */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                   SpawnGroupData group) {
        if(reason!=EntitySpawnReason.BUCKET) setCount(rollCount(random));
        home=blockPosition();
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        return super.finalizeSpawn(level,difficulty,reason,group);
    }
    /** Four to twelve, evenly. */
    public static int rollCount(RandomSource random) {return COUNT_MIN+random.nextInt(COUNT_MAX-COUNT_MIN+1);}

    /** The stock places it; a spawn egg, a command and a bucket may put it in any water. */
    public static boolean checkSpawnRules(EntityType<ShrimpSwarm> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND||reason==EntitySpawnReason.BUCKET) return true;
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    // ---------------------------------------------------------------- bucketed

    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        return Bucketable.bucketMobPickup(player,hand,this).orElse(super.mobInteract(player,hand));
    }
    @Override public void saveToBucketTag(ItemStack stack) {
        Bucketable.saveDefaultDataToBucketTag(this,stack);
        bucketCountTag(stack);
    }
    @Override public void loadFromBucketTag(CompoundTag tag) {
        Bucketable.loadDefaultDataFromBucketTag(this,tag);
        setCount(clampCount(tag.getIntOr("Count",8)));
    }
    /** A bucket's count made sane: one to twelve (a tag with none pours out eight). */
    public static int clampCount(int count) {return clampCount(count,COUNT_MAX);}
    @Override public ItemStack getBucketItemStack() {return new ItemStack(SmallFaunaContent.BUCKET_OF_SHRIMP);}
    @Override public SoundEvent getPickupSound() {return SoundEvents.BUCKET_FILL_FISH;}

    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {
        return WildlifeSounds.SHRIMP_SWARM_HURT;
    }
    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() {return WildlifeSounds.SHRIMP_SWARM_DEATH;}
}
