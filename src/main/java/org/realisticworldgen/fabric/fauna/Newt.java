package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Bucketable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;
import org.realisticworldgen.fabric.mob.SwimControl;
import org.realisticworldgen.fabric.mob.Trees;

import java.util.EnumSet;
import java.util.function.Predicate;

/** SMALL FAUNA 2.16 (SF-16). The EASTERN NEWT, in its two lives.
 *
 *  <ul>
 *  <li><b>EFT</b> (the juvenile "red eft", bright orange): lives on the damp forest floor, walks slowly and OPENLY because it is
 *      toxic (it does not flee a bird, and nothing eats it: {@link #edible} and {@link #takeableBy} say no), is active at night
 *      or in rain ({@link #eftActive}), hides under or beside a log by day ({@link HideGoal}), eats the odd earthworm it stands beside
 *      ({@link #mayEatWorm}). After {@link #GROW_TICKS} of age an eft that reaches a pond becomes an ADULT ({@link #matures});
 *      one that is old enough but dry walks to the nearest water ({@link MatureGoal}).</li>
 *  <li><b>ADULT</b> (olive green, a row of red spots, a yellow belly): lives in the pond, walks the bed
 *      ({@link AmphibiousPathNavigation}), rises to the surface to breathe every {@link #BREATHE_MIN} to {@link #BREATHE_MAX}
 *      ticks ({@link BreatheGoal}), rests on leaves or under lily pads ({@link RestGoal}), snaps at shrimp ({@link SnapPreyGoal}); the
 *      heron takes it one strike in four. An adult out of the water goes back to it ({@link ReturnGoal}). It never takes a worm
 *      (a worm never enters the water).</li>
 *  </ul>
 *  The stage is synced, saved and kept in the bucket. The stock puts down an adult in a pond and an eft on land: the stage
 *  follows where the animal is put ({@link #stageFor}).
 *
 *  <h2>Bounded by construction</h2>
 *  No entity scan runs in {@code tick()}: the one scan is the worm check, made only when a 1-in-30 roll passes at most every
 *  {@link #SCAN_EVERY} ticks, in a box one block out. The log search and the water searches are block reads, each rate
 *  limited (the log search backs off 200 ticks when it finds nothing). The prey goal is {@link SnapPreyGoal} (a box the size of
 *  its reach, every 20 ticks). A stocked newt is never saved and despawns like any water animal ({@link SmallFauna}); a
 *  bucketed one stays.
 *
 *  <h2>The render contract (2.3 + 2.16)</h2>
 *  {@link #individual()}, {@link #inWater()}, {@link #swim()}, {@link #flee()} (always 0: a newt does not run), {@link #variant()}
 *  (0), and {@link #stage()}, {@link #breathe()} (0..1, the rise to the surface), {@link #walk()} (the gait phase, 0..1 per stride). */
public final class Newt extends PathfinderMob implements Mind.Holder,MobBehaviour.Prey,Bucketable,SmallFauna,FoodWeb.Edibility {
    public enum Stage {EFT,ADULT}
    /** What it is doing, synced as a byte, in the order the client reads it. */
    public enum Work {IDLE,HIDE,BREATHE,REST}

    private static final EntityDataAccessor<Byte> STAGE=SynchedEntityData.defineId(Newt.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Newt.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> BITE=SynchedEntityData.defineId(Newt.class,EntityDataSerializers.LONG);

    // ---------------------------------------------------------------- the numbers of section 2.16
    public static final double MAX_HEALTH=4,MOVEMENT_SPEED=.14;
    /** An eft this old (ticks of life) that reaches a pond becomes an adult. */
    public static final int GROW_TICKS=48000;
    /** An adult rises to breathe every this many ticks (rolled each time). */
    public static final int BREATHE_MIN=600,BREATHE_MAX=1200;
    /** It holds at the surface this long, and gives up a rise after this long. */
    public static final int GULP_TICKS=12,RISE_GIVE_UP=100;
    /** The eft takes a worm within this many blocks, on average once in {@link #WORM_EVERY} ticks. */
    public static final double WORM_REACH=1.0;
    public static final int WORM_EVERY=600;
    public static final int SNAP_TICK=7,BITE_TICKS=19;
    private static final double SNAP_REACH=.32;
    /** Ticks between the looks the goals make, and how long the log search backs off when it found nothing. */
    public static final int SCAN_EVERY=20,HIDE_BACKOFF=200;
    /** How far the eft looks for a log, and the water an old eft walks to (blocks). */
    public static final int HIDE_REACH=8,HIDE_BAND=1,POND_REACH=24,RETURN_REACH=12;
    /** Walking pace (a speed modifier): the eft's slow open walk, the adult on the bed. */
    public static final double SPEED_EFT=.7,SPEED_ADULT=1.0;
    /** Its swim, blocks a tick at a speed modifier of one. */
    public static final double SWIM_TOP=.10;
    /** A rest on the leaves lasts this long (ticks, min and spread). */
    public static final int REST_MIN=100,REST_SPREAD=100;

    private Mind minded;
    private boolean stocked,fromBucket;
    private int grown,nextBreath,nextWorm,restLeft;
    /** Client only: the render contract, eased. */
    public float breathe,breatheO,walk,walkO,bed,bedO,tuck,tuckO;

    public Newt(EntityType<? extends Newt> type,Level level) {
        super(type,level);
        moveControl=SwimControl.amphibious(this,85,12,SwimControl.factor(SWIM_TOP,MOVEMENT_SPEED));
        lookControl=new SwimControl.Look(this,10);
        nextBreath=rollBreathe(random);
        applyStage(Stage.EFT);
    }
    @Override protected PathNavigation createNavigation(Level level) {return new AmphibiousPathNavigation(this,level);}
    @Override public Mind mind() {if(minded==null) minded=new Mind(Minds.NEWT,random);return minded;}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED)
                .add(Attributes.FOLLOW_RANGE,10);
    }
    @Override public boolean canBreatheUnderwater() {return true;}
    /** The river carries it as it carries a bed animal (a coupling in {@link SmallFaunaContent}); nothing else pushes it. */
    @Override public boolean isPushedByFluid() {return false;}

    // ---------------------------------------------------------------- the pure rules (the tests read these)

    /** The stage a new newt takes from where it is put: an adult in the water, an eft on land. */
    public static Stage stageFor(boolean inWater) {return inWater?Stage.ADULT:Stage.EFT;}
    /** An eft becomes an adult only when it is old enough AND it is in a pond (2.16). An adult never changes. */
    public static boolean matures(Stage stage,int grown,boolean inWater) {return stage==Stage.EFT&&grown>=GROW_TICKS&&inWater;}
    /** An eft that is old enough but dry goes looking for water. */
    public static boolean seeksPond(Stage stage,int grown,boolean inWater) {return stage==Stage.EFT&&grown>=GROW_TICKS&&!inWater;}
    /** An eft is out and about at night or in rain; by day, dry, it hides. */
    public static boolean eftActive(boolean night,boolean raining) {return night||raining;}
    /** Only an eft, on land, takes a worm, within reach, and then only on a roll of 1 in {@link #WORM_EVERY}/{@link #SCAN_EVERY}
     *  (so one tick in {@link #WORM_EVERY} on average). {@code roll} is a uniform draw in [0,1). */
    public static boolean mayEatWorm(Stage stage,boolean onLand,double distance,float roll) {
        return stage==Stage.EFT&&onLand&&distance<=WORM_REACH&&roll<(float)SCAN_EVERY/WORM_EVERY;
    }
    /** Food only when it is an adult: an eft is toxic and nothing takes it (the food web's rule, 2.0.3). */
    public static boolean edible(Stage stage) {return stage==Stage.ADULT;}
    /** The next rise to breathe, in [{@link #BREATHE_MIN}, {@link #BREATHE_MAX}] ticks. */
    public static int rollBreathe(RandomSource random) {return BREATHE_MIN+random.nextInt(BREATHE_MAX-BREATHE_MIN+1);}
    /** Whether an adult in the water is due to rise. */
    public static boolean breatheDue(Stage stage,boolean inWater,int tickCount,int nextBreath) {
        return stage==Stage.ADULT&&inWater&&tickCount>=nextBreath;
    }

    /** Keep the actual supporting log, not just a navigation destination. */
    record Shelter(BlockPos log,BlockPos spot) {
        boolean intact(LevelReader level) {
            return level.hasChunkAt(log)&&Trees.barkAt(level,log)&&dryFloor(level,spot);
        }
    }
    private static boolean dryFloor(LevelReader level,BlockPos feet) {
        if(!level.hasChunkAt(feet))return false;
        var state=level.getBlockState(feet);
        if(!state.isAir()&&!state.is(Blocks.LEAF_LITTER)&&!state.is(Blocks.FERN)&&!state.is(Blocks.SHORT_GRASS))return false;
        var below=feet.below();
        var floor=level.getBlockState(below);
        return !floor.is(Blocks.MAGMA_BLOCK)&&!floor.is(BlockTags.CAMPFIRES)&&floor.getFluidState().isEmpty()
                &&floor.isFaceSturdy(level,below,Direction.UP);
    }
    /** Trees returns the highest bark in its band. Try a dry gap beneath it, then
     *  the closest grounded side of that same column, starting at foot height. */
    static Shelter shelter(LevelReader level,BlockPos from,BlockPos trunk) {
        if(!level.hasChunkAt(trunk))return null;
        var foot=new BlockPos(trunk.getX(),from.getY(),trunk.getZ());
        if(Trees.barkAt(level,foot.above())&&dryFloor(level,foot))return new Shelter(foot.above(),foot);
        Shelter best=null;
        for(int i=0;i<3;i++) {
            var log=i==0?foot:i==1?foot.below():foot.above();
            if(!Trees.barkAt(level,log))continue;
            for(var side:Direction.Plane.HORIZONTAL) {
                var spot=log.relative(side);
                if(best!=null&&spot.distSqr(from)>=best.spot.distSqr(from))continue;
                if(!dryFloor(level,spot))continue;
                best=new Shelter(log,spot);
                if(spot.equals(from))return best;
            }
        }
        return best;
    }
    public static BlockPos besideTrunk(LevelReader level,BlockPos trunk) {
        var cover=shelter(level,trunk,trunk);
        return cover==null?null:cover.spot;
    }
    /** Room to stand and dry ground under it. */
    public static boolean standable(LevelReader level,BlockPos cell) {
        return level.getBlockState(cell).getCollisionShape(level,cell).isEmpty()&&level.getFluidState(cell).isEmpty()
                &&level.getBlockState(cell.below()).isFaceSturdy(level,cell.below(),Direction.UP)
                &&level.getFluidState(cell.below()).isEmpty();
    }
    /** A cell on the land to walk to within five of {@code from}: dry, with ground under it. At most {@link #PICK_TRIES} tries. */
    public static final int PICK_TRIES=6;
    public static BlockPos pickLand(LevelReader level,BlockPos from,RandomSource random) {
        for(int t=0;t<PICK_TRIES;t++) {
            int x=from.getX()+random.nextInt(11)-5,z=from.getZ()+random.nextInt(11)-5;
            if(!level.hasChunkAt(new BlockPos(x,from.getY(),z)))continue;
            for(int dy=2;dy>=-3;dy--) {
                var cell=new BlockPos(x,from.getY()+dy,z);
                if(standable(level,cell)) return cell;
            }
        }
        return null;
    }
    /** A cell on the pond bed to walk to within five of {@code from}: water with water-free sturdy ground under it. */
    public static BlockPos pickBed(LevelReader level,BlockPos from,RandomSource random) {
        for(int t=0;t<PICK_TRIES;t++) {
            int x=from.getX()+random.nextInt(11)-5,z=from.getZ()+random.nextInt(11)-5;
            for(int dy=2;dy>=-4;dy--) {
                var cell=new BlockPos(x,from.getY()+dy,z);
                if(level.getFluidState(cell).is(FluidTags.WATER)&&!level.getFluidState(cell.below()).is(FluidTags.WATER)
                        &&level.getBlockState(cell.below()).isFaceSturdy(level,cell.below(),Direction.UP)) return cell;
            }
        }
        return null;
    }
    /** The top water cell of the column through {@code from}, counted up to {@code cap} cells; null if {@code from} is dry. */
    public static BlockPos surfaceAbove(LevelReader level,BlockPos from,int cap) {
        if(!level.getFluidState(from).is(FluidTags.WATER)) return null;
        var cursor=from.mutable();
        int n=0;
        while(n++<cap&&level.getFluidState(cursor.above()).is(FluidTags.WATER)) cursor.move(Direction.UP);
        return cursor.immutable();
    }
    /** A water cell lying on submerged leaves within three of {@code from}: where an adult rests. Bounded (7x7x5 reads). */
    public static BlockPos leafBed(LevelReader level,BlockPos from) {
        var cursor=new BlockPos.MutableBlockPos();
        BlockPos best=null;double closest=Double.MAX_VALUE;
        for(int dx=-3;dx<=3;dx++) for(int dz=-3;dz<=3;dz++) {
            cursor.set(from.getX()+dx,from.getY(),from.getZ()+dz);
            if(!level.hasChunkAt(cursor)) continue;
            for(int dy=1;dy>=-3;dy--) {
                cursor.setY(from.getY()+dy);
                if(!level.getFluidState(cursor).is(FluidTags.WATER)) continue;
                if(!level.getBlockState(cursor.below()).is(BlockTags.LEAVES)) continue;
                double d=dx*dx+dz*dz+dy*dy;
                if(d<closest) {closest=d;best=cursor.immutable();}
            }
        }
        return best;
    }

    private static boolean openWater(LevelReader level,BlockPos pos) {
        if(!level.hasChunkAt(pos)) return false;
        var state=level.getBlockState(pos);
        return state.is(Blocks.WATER)&&state.getFluidState().isSource();
    }
    private static boolean shadedBed(LevelReader level,BlockPos pos) {
        if(!level.getBlockState(pos.above()).is(Blocks.LILY_PAD)) return false;
        var floor=pos.below();
        return level.getBlockState(floor).isFaceSturdy(level,floor,Direction.UP);
    }
    /** In a shallow pond, tuck under a pad here or one unobstructed swim away. */
    static BlockPos lilyCover(LevelReader level,BlockPos from) {
        if(!openWater(level,from)) return null;
        if(shadedBed(level,from)) return from.immutable();
        for(var side:Direction.Plane.HORIZONTAL) {
            var pos=from.relative(side);
            if(openWater(level,pos)&&shadedBed(level,pos)) return pos;
        }
        return null;
    }

    // ---------------------------------------------------------------- the stage

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STAGE,(byte)Stage.EFT.ordinal());
        data.define(WORK,(byte)Work.IDLE.ordinal());
        data.define(BITE,-1L);
    }
    public Stage stage() {return Stage.values()[Math.clamp(entityData.get(STAGE),0,Stage.values().length-1)];}
    public void setStage(Stage stage) {
        if(stage==Stage.ADULT&&entityData.get(BITE)>=0)entityData.set(BITE,-1L);
        if(stage!=stage()) entityData.set(STAGE,(byte)stage.ordinal());
        applyStage(stage);
        if(stage==Stage.ADULT&&grown<GROW_TICKS) grown=GROW_TICKS;
    }
    /** An eft keeps off the water; an adult has no fear of it. */
    private void applyStage(Stage stage) {
        boolean eft=stage==Stage.EFT;
        setPathfindingMalus(PathType.WATER,eft?6F:0F);
        setPathfindingMalus(PathType.WATER_BORDER,eft?2F:0F);
    }
    public Work work() {return Work.values()[Math.clamp(entityData.get(WORK),0,Work.values().length-1)];}
    public void work(Work w) {if(w!=work()) entityData.set(WORK,(byte)w.ordinal());}
    /** Ticks of life as an eft (or the adult's constant). Saved and kept in the bucket. */
    public int grown() {return grown;}
    public void setGrown(int grown) {this.grown=Math.max(0,grown);}
    public boolean eft() {return stage()==Stage.EFT;}
    public boolean adult() {return stage()==Stage.ADULT;}

    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData group) {
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        adoptStage(level,reason);
        return super.finalizeSpawn(level,difficulty,reason,group);
    }
    /** A bucket restores its own stage right after; everything else takes the stage of the place it is put (the entity is not
     *  ticked yet, so the water is read from the level, not from isInWater()). */
    public void adoptStage(LevelReader level,EntitySpawnReason reason) {
        if(reason!=EntitySpawnReason.BUCKET) setStage(stageFor(level.getFluidState(blockPosition()).is(FluidTags.WATER)));
    }

    // ---------------------------------------------------------------- the goals

    @Override protected void registerGoals() {
        Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(1,new LeaveWaterGoal());
        goalSelector.addGoal(1,new MatureGoal());
        goalSelector.addGoal(2,new ReturnGoal());
        goalSelector.addGoal(3,new BreatheGoal());
        goalSelector.addGoal(3,new SnapPreyGoal(this,e->true,1.0,1200,2400,true) {
            @Override public boolean canUse() {return adult()&&isInWater()&&super.canUse();}
        });
        goalSelector.addGoal(4,new HideGoal());
        goalSelector.addGoal(5,new WormGoal());
        goalSelector.addGoal(5,new RestGoal());
        goalSelector.addGoal(6,new StrollGoal());
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }

    /** Night by the same clock and split the minds use. */
    private boolean night() {return SmallFaunaStock.Rules.night(level().getDefaultClockTime());}
    private boolean rainingHere() {
        var level=level();
        if(!level.isRaining())return false;
        var here=blockPosition();
        if(!level.hasChunkAt(here))return false;
        if(level.canSeeSky(here))return true;
        // The eft under a fallen log can feel rain at its open edge.
        if(!Trees.barkAt(level,here.above()))return false;
        for(var dir:Direction.Plane.HORIZONTAL) {
            var edge=here.relative(dir);
            if(dryFloor(level,edge)&&level.canSeeSky(edge))return true;
        }
        return false;
    }

    /** An eft in the water that is not ready for it leaves for the land. */
    public final class LeaveWaterGoal extends Goal {
        private int next;
        public LeaveWaterGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(!eft()||!isInWater()||grown>=GROW_TICKS||tickCount<next) return false;
            next=tickCount+SCAN_EVERY;
            var land=pickLand(level(),blockPosition(),random);
            if(land==null) return false;
            return getNavigation().moveTo(land.getX()+.5,land.getY(),land.getZ()+.5,SPEED_EFT);
        }
        @Override public boolean canContinueToUse() {return eft()&&isInWater()&&!getNavigation().isDone();}
        @Override public void stop() {getNavigation().stop();}
    }

    /** An old eft on land walks to the nearest water (within {@link #POND_REACH}); it turns adult when it gets in. */
    public final class MatureGoal extends Goal {
        private int next;private BlockPos water;
        public MatureGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(!seeksPond(stage(),grown,isInWater())||tickCount<next) return false;
            next=tickCount+SCAN_EVERY*2;
            water=MobBehaviour.nearestWater(level(),blockPosition(),POND_REACH,3,2);
            return water!=null;
        }
        @Override public boolean canContinueToUse() {return water!=null&&eft()&&!isInWater()&&!getNavigation().isDone();}
        @Override public void start() {
            work(Work.IDLE);
            getNavigation().moveTo(water.getX()+.5,water.getY(),water.getZ()+.5,SPEED_EFT);
        }
        @Override public void stop() {getNavigation().stop();water=null;}
    }

    /** An adult on land goes back to the water. */
    public final class ReturnGoal extends Goal {
        private int next;private BlockPos water;
        public ReturnGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(!adult()||isInWater()||!onGround()||tickCount<next) return false;
            next=tickCount+SCAN_EVERY;
            water=MobBehaviour.nearestWater(level(),blockPosition(),RETURN_REACH,2,1);
            return water!=null;
        }
        @Override public boolean canContinueToUse() {return water!=null&&adult()&&!isInWater()&&!getNavigation().isDone();}
        @Override public void start() {getNavigation().moveTo(water.getX()+.5,water.getY(),water.getZ()+.5,SPEED_ADULT);}
        @Override public void stop() {getNavigation().stop();water=null;}
    }

    /** The adult rises to the surface, takes a breath ({@link #GULP_TICKS}), and sinks back; again in 600 to 1200 ticks. */
    public final class BreatheGoal extends Goal {
        private BlockPos top;private int rising,gulp;
        public BreatheGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            if(!breatheDue(stage(),isInWater(),tickCount,nextBreath)) return false;
            top=surfaceAbove(level(),blockPosition(),16);
            return top!=null;
        }
        @Override public boolean canContinueToUse() {return top!=null&&adult()&&isInWater()&&(gulp>0||rising<RISE_GIVE_UP);}
        @Override public void start() {
            rising=0;gulp=0;work(Work.BREATHE);
            getNavigation().moveTo(top.getX()+.5,top.getY(),top.getZ()+.5,SPEED_ADULT);
        }
        @Override public void tick() {
            if(gulp>0) {gulp--;return;}
            rising++;
            // At the surface (its head in the top cell) it gulps, still.
            if(getEyeY()>=top.getY()+.4||getNavigation().isDone()) {
                getNavigation().stop();
                gulp=GULP_TICKS;
                rising=RISE_GIVE_UP; // the rise is over; only the gulp keeps the goal
            }
        }
        @Override public void stop() {
            getNavigation().stop();top=null;rising=0;gulp=0;
            if(work()==Work.BREATHE) work(Work.IDLE);
            nextBreath=tickCount+rollBreathe(random);
        }
    }

    /** An eft settles only on reaching real cover. A failed path is not a hiding place. */
    public final class HideGoal extends Goal {
        private int next,give;
        private Shelter cover;
        private Level home;
        public HideGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean quiet() {
            return eft()&&isAlive()&&!isNoAi()&&hurtTime==0&&!isInWater()&&!isInLava()&&!isOnFire()
                    &&!isPassenger()&&!isVehicle()&&!mayBeLeashed()&&!eftActive(night(),rainingHere());
        }
        @Override public boolean canUse() {
            if(tickCount<next||work()!=Work.IDLE||!onGround()||!quiet())return false;
            var trunk=Trees.trunkSpot(Newt.this,HIDE_REACH,HIDE_BAND);
            cover=trunk==null?null:shelter(level(),blockPosition(),trunk);
            if(cover==null) {next=tickCount+HIDE_BACKOFF;return false;}
            home=level();
            return true;
        }
        private boolean arrived() {return onGround()&&blockPosition().equals(cover.spot);}
        private boolean available() {
            return cover!=null&&home==level()&&blockPosition().distSqr(cover.spot)<=4*HIDE_REACH*HIDE_REACH
                    &&quiet()&&cover.intact(home);
        }
        @Override public boolean canContinueToUse() {
            return give<RISE_GIVE_UP*3&&available()&&(arrived()||work()==Work.IDLE&&!getNavigation().isDone());
        }
        @Override public void start() {
            give=0;
            if(!available()) {stop();return;}
            if(!arrived()) {
                var spot=cover.spot;
                if(!getNavigation().moveTo(spot.getX()+.5,spot.getY(),spot.getZ()+.5,SPEED_EFT))stop();
            }
        }
        @Override public void tick() {
            if(cover==null||work()==Work.HIDE)return;
            if(!canContinueToUse()) {stop();return;}
            if(!arrived()) {give++;return;}
            getNavigation().stop();
            work(Work.HIDE);
        }
        @Override public void stop() {
            if(cover==null)return;
            getNavigation().stop();
            cover=null;home=null;give=0;
            if(work()==Work.HIDE)work(Work.IDLE);
            next=tickCount+SCAN_EVERY*2;
        }
    }

    /** Rest on submerged leaves first, then under a nearby lily pad, otherwise in place. */
    public final class RestGoal extends Goal {
        private int next=200;private BlockPos leaves,pad;
        public RestGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        private boolean freeToSwim() {
            return isAlive()&&hurtTime==0&&!isPassenger()&&!isVehicle()&&getLeashData()==null;
        }
        private boolean stillCovered() {
            var here=blockPosition();
            return freeToSwim()&&here.getY()==pad.getY()&&here.distManhattan(pad)<=1
                    &&openWater(level(),here)&&(here.equals(pad)||openWater(level(),pad))&&shadedBed(level(),pad);
        }
        @Override public boolean canUse() {
            if(!adult()||!isInWater()||work()!=Work.IDLE||tickCount<next) return false;
            next=tickCount+300+random.nextInt(300);
            if(random.nextInt(3)!=0) return false;
            leaves=leafBed(level(),blockPosition());
            pad=leaves==null&&freeToSwim()?lilyCover(level(),blockPosition()):null;
            return true;
        }
        @Override public boolean canContinueToUse() {
            return restLeft>0&&adult()&&isInWater()&&(pad==null||work()==Work.REST&&stillCovered());
        }
        @Override public void start() {
            if(pad!=null&&(!adult()||!isInWater()||work()!=Work.IDLE||!stillCovered())) return;
            restLeft=REST_MIN+random.nextInt(REST_SPREAD);work(Work.REST);
            if(leaves!=null) getNavigation().moveTo(leaves.getX()+.5,leaves.getY(),leaves.getZ()+.5,SPEED_ADULT);
            if(pad!=null) {
                getNavigation().stop();
                getMoveControl().setWantedPosition(pad.getX()+.5,pad.getY(),pad.getZ()+.5,SPEED_ADULT);
            }
        }
        @Override public void tick() {restLeft--;}
        @Override public void stop() {
            if(pad==null) getNavigation().stop();
            else {
                // Direct swim commands outlive navigation. Cancel only our own destination.
                var move=getMoveControl();
                if(move.hasWanted()&&move.getWantedX()==pad.getX()+.5&&move.getWantedY()==pad.getY()
                        &&move.getWantedZ()==pad.getZ()+.5) move.strafe(0,0);
            }
            restLeft=0;leaves=null;pad=null;
            if(work()==Work.REST) work(Work.IDLE);
        }
    }

    /** Wanders: an eft over the land when it is active, an adult over the pond bed. */
    public final class StrollGoal extends Goal {
        private int next=40;
        public StrollGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(tickCount<next||work()!=Work.IDLE) return false;
            next=tickCount+60+random.nextInt(100);
            BlockPos target;
            if(adult()) {
                if(!isInWater()) return false;
                target=pickBed(level(),blockPosition(),random);
            } else {
                if(isInWater()||!eftActive(night(),rainingHere())) return false;
                target=pickLand(level(),blockPosition(),random);
            }
            if(target==null) return false;
            return getNavigation().moveTo(target.getX()+.5,target.getY(),target.getZ()+.5,adult()?SPEED_ADULT:SPEED_EFT);
        }
        @Override public boolean canContinueToUse() {return !getNavigation().isDone()&&work()==Work.IDLE;}
        @Override public void stop() {getNavigation().stop();}
    }

    // ---------------------------------------------------------------- Prey (2.0.3) and the food web

    /** Only an adult in the water is food, and only to a hunter the table lists; an eft is toxic: nothing takes it. */
    @Override public boolean takeableBy(PathfinderMob hunter) {
        // SF2-14: the garter snake is resistant to the toxin, so an eft is food for it too (FoodWeb.edibleFor); every other hunter
        // still needs an adult.
        return isAlive()&&!isPassenger()&&(edible(stage())||hunter instanceof GarterSnake);
    }
    @Override public boolean edible() {return edible(stage());}
    @Override public float worth() {return FoodWeb.worth(FoodWeb.HERON,FoodWeb.NEWT);}

    // ---------------------------------------------------------------- SmallFauna

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** A stocked newt is never written to a chunk unless a bucket or a name tag asked it to stay. */
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }

    // ---------------------------------------------------------------- the bucket (2.0.6: a bucket, the stage kept, no food)

    @Override public boolean fromBucket() {return fromBucket;}
    @Override public void setFromBucket(boolean value) {fromBucket=value;}
    @Override public boolean requiresCustomPersistence() {return fromBucket||super.requiresCustomPersistence();}
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        return Bucketable.bucketMobPickup(player,hand,this).orElse(super.mobInteract(player,hand));
    }
    @Override public void saveToBucketTag(ItemStack stack) {
        Bucketable.saveDefaultDataToBucketTag(this,stack);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA,stack,tag->{
            tag.putInt("Stage",stage().ordinal());
            tag.putInt("Grown",grown);
        });
    }
    @Override public void loadFromBucketTag(CompoundTag tag) {
        Bucketable.loadDefaultDataFromBucketTag(this,tag);
        setGrown(tag.getIntOr("Grown",0));
        setStage(Stage.values()[Math.clamp(tag.getIntOr("Stage",Stage.ADULT.ordinal()),0,Stage.values().length-1)]);
    }
    @Override public ItemStack getBucketItemStack() {return new ItemStack(SmallFaunaContent.BUCKET_OF_NEWT);}
    @Override public SoundEvent getPickupSound() {return SoundEvents.BUCKET_FILL_FISH;}

    // ---------------------------------------------------------------- the voices (2.0.7): a newt is silent but for vanilla's flop and splash

    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.NEWT_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.NEWT_DEATH;}
    @Override protected float getSoundVolume() {return .4F;}

    // ---------------------------------------------------------------- the render contract

    /** A stable 0..1 from the UUID, for asymmetry. */
    public float individual() {return (float)((getUUID().getLeastSignificantBits()>>>8)&0xFF)/255F;}
    public boolean inWater() {return isInWater();}
    public int variant() {return 0;}
    /** 0..1: how fast it is moving now (a client estimate from how far it moved last tick). */
    public float swim() {
        double dx=getX()-xo,dz=getZ()-zo;
        return Math.clamp((float)Math.sqrt(dx*dx+dz*dz)*8F,0F,1F);
    }
    /** A newt does not run: the burst is always 0. */
    public float flee() {return 0F;}
    /** 0..1: the rise to the surface to breathe (eased on the client). */
    public float breathe() {return level().isClientSide()?breathe:(work()==Work.BREATHE?1F:0F);}
    /** The gait phase, 0..1 per stride. */
    public float walk() {return walk;}

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!isLocalInstanceAuthoritative()) return;
        serverStep();
    }
    /** Age and stage change. The worm search runs only while its goal can take the next step. */
    public void serverStep() {
        if(stage()==Stage.EFT&&grown<Integer.MAX_VALUE) grown++;
        if(tickCount%SCAN_EVERY!=0) return;
        if(matures(stage(),grown,isInWater())) setStage(Stage.ADULT);
    }

    private boolean freeToFeed() {
        return !level().isClientSide()&&eft()&&isAlive()&&!isNoAi()&&onGround()&&!isInWater()&&!isInLava()&&!isOnFire()
                &&!isInPowderSnow&&getTarget()==null
                &&hurtTime==0&&!isPassenger()&&!isVehicle()&&!mayBeLeashed()&&work()==Work.IDLE;
    }
    /** One rare, bounded scan. Keep the selected worm pickable until the jaws actually close. */
    private Entity findWorm(Predicate<Entity> isWorm,float roll) {
        if(!mayEatWorm(stage(),!isInWater(),0,roll)||!freeToFeed())return null;
        Entity best=null;double closest=Double.MAX_VALUE;
        for(var e:level().getEntities(this,getBoundingBox().inflate(WORM_REACH),
                e->e.isAlive()&&!e.isPassenger()&&e instanceof MobBehaviour.Prey&&isWorm.test(e))) {
            double d=e.distanceToSqr(this);
            if(d<closest&&reachable(e)) {closest=d;best=e;}
        }
        return best;
    }
    private boolean reachable(Entity worm) {
        if(!worm.isAlive()||worm.level()!=level()||worm.isPassenger()||worm.isInWater()
                ||distanceToSqr(worm)>WORM_REACH*WORM_REACH||Math.abs(getY()-worm.getY())>.15)return false;
        var at=worm.blockPosition();
        // A diagonal across a chunk corner can touch two more columns before the worm.
        var here=blockPosition();
        if(at.getX()!=here.getX()&&at.getZ()!=here.getZ()) {
            var x=new BlockPos(at.getX(),here.getY(),here.getZ());
            var z=new BlockPos(here.getX(),here.getY(),at.getZ());
            if(!level().hasChunkAt(x)||!level().hasChunkAt(z)||!standable(level(),x)||!standable(level(),z))return false;
        }
        return level().hasChunkAt(at)&&level().getWorldBorder().isWithinBounds(at)&&standable(level(),at)
                &&((MobBehaviour.Prey)worm).takeableBy(this)&&hasLineOfSight(worm);
    }
    /** Immediate feeding for callers that supply their own prey predicate and roll. */
    public boolean eatWorm(Predicate<Entity> isWorm,float roll) {
        var best=findWorm(isWorm,roll);
        if(best==null||entityData.get(BITE)>=0||distanceToSqr(best)>SNAP_REACH*SNAP_REACH) return false;
        swallow(best);
        return true;
    }
    private void swallow(Entity worm) {
        FoodWeb.ate(this,worm);
        ((MobBehaviour.Prey)worm).taken(this);
    }
    /** Shared game time lets a new observer join during the swallow. */
    public float biteTicks(float partial) {
        long start=entityData.get(BITE);
        if(start<0||!eft()||!isAlive()||isNoAi()||isPassenger()||isVehicle()||mayBeLeashed()
                ||isInWater()||hurtTime>0||work()!=Work.IDLE)return -1;
        float elapsed=level().getGameTime()-start+partial;
        return elapsed>=0&&elapsed<BITE_TICKS?elapsed:-1;
    }
    final class WormGoal extends Goal {
        private Entity worm;
        private int steps;
        WormGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean requiresUpdateEveryTick(){return true;}
        @Override public boolean canUse(){
            if(tickCount<nextWorm||!eft())return false;
            nextWorm=tickCount+SCAN_EVERY;
            worm=findWorm(Earthworm.class::isInstance,random.nextFloat());
            return worm!=null;
        }
        @Override public void start(){
            steps=0;
            getNavigation().stop();
        }
        @Override public boolean canContinueToUse(){
            if(!freeToFeed())return false;
            long start=entityData.get(BITE);
            if(start<0)return steps<24&&worm!=null&&reachable(worm);
            long age=level().getGameTime()-start;
            return age>=0&&age<BITE_TICKS&&(worm==null||age<=SNAP_TICK
                    &&distanceToSqr(worm)<=SNAP_REACH*SNAP_REACH&&reachable(worm));
        }
        @Override public void tick(){
            if(!canContinueToUse()){stop();return;}
            if(worm==null)return;
            long start=entityData.get(BITE);
            if(start>=0){
                if(level().getGameTime()-start==SNAP_TICK){swallow(worm);worm=null;}
                return;
            }
            steps++;
            double dx=worm.getX()-getX(),dz=worm.getZ()-getZ();
            float aim=(float)Math.toDegrees(Math.atan2(dz,dx))-90;
            float yaw=Mth.approachDegrees(getYRot(),aim,25);
            setYRot(yaw);
            yBodyRot=yHeadRot=yaw;
            if(dx*dx+dz*dz>.001&&Math.abs(Mth.wrapDegrees(aim-yaw))>10)return;
            if(distanceToSqr(worm)>SNAP_REACH*SNAP_REACH){
                getMoveControl().setWantedPosition(worm.getX(),getY(),worm.getZ(),SPEED_EFT);
                return;
            }
            entityData.set(BITE,level().getGameTime());
        }
        @Override public void stop(){
            var move=getMoveControl();
            if(worm!=null&&move.hasWanted()&&move.getWantedX()==worm.getX()&&move.getWantedZ()==worm.getZ())
                move.strafe(0,0);
            worm=null;
            entityData.set(BITE,-1L);
        }
    }
    /** The client eases the shows so the rise and the gait do not snap. */
    private void ease() {
        breatheO=breathe;walkO=walk;bedO=bed;tuckO=tuck;
        tuck+=Math.clamp((work()==Work.HIDE?1F:0F)-tuck,-.20F,.10F);
        bed+=Math.clamp((isInWater()?1F:0F)-bed,-.1F,.1F);   // SF-32: the pond-bed gait eases in and out of the water
        breathe+=Math.clamp((work()==Work.BREATHE?1F:0F)-breathe,-.05F,.1F);
        double dx=getX()-xo,dz=getZ()-zo;
        walk=(walk+(float)Math.sqrt(dx*dx+dz*dz)*(eft()?3.0F:2.2F))%1F;
    }

    // ---------------------------------------------------------------- saving

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("FromBucket",fromBucket);
        output.putInt("Stage",stage().ordinal());
        output.putInt("Grown",grown);
        mind().save(output);
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        fromBucket=input.getBooleanOr("FromBucket",false);
        grown=Math.max(0,input.getIntOr("Grown",0));
        setStage(Stage.values()[Math.clamp(input.getIntOr("Stage",Stage.EFT.ordinal()),0,Stage.values().length-1)]);
        mind().load(input);
    }
}
