package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.BearClimbing;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;

/** R304, R335, R366. TEARING A BEE NEST OPEN AND EATING THE COMB WHILE THE SWARM TURNS ON YOU.
 *
 *  Shared, because it is not the bear's alone: R320's honey badger does it, R329's badger does it, and R304 is only the
 *  first animal here to want it. What the goal owns is the SHAPE -- find a nest with something in it, go to it, tear it
 *  over several passes rather than in one hit, take the comb, and take the stings -- and what the animal owns is what
 *  it looks like doing it and how much it minds.
 *
 *  <h2>The swarm is the point</h2>
 *  R304 says the bear "takes the stings and shrugs them off", and a nest that simply emptied when an animal touched it
 *  would be a container, not a beehive. So the bees are ANGERED for real, through vanilla's own anger: every bee in the
 *  hive comes out and targets the raider, and it is hurt while it feeds. That is the R335 half of this -- vanilla's bee
 *  answering one of ours -- and it is done by setting a target on the bees that are already there rather than by any
 *  change to the Bee class. Bees from another colony stay out of it. Campfire smoke protects both kinds of hive.
 *
 *  Only loaded chunks are inspected. Search their block entities, keeping the nearest eligible colony. */
public final class RaidNestGoal extends Goal {
    /** How often the animal may LOOK for a nest, in ticks. */
    public static final int LOOK_EVERY=40;
    /** How far it will look, and how close it has to be to work at one. */
    public static final int RANGE=16,REACH=3;
    /** Passes it takes to open a nest, and the ticks a pass takes. R304: it TEARS the nest open, which is work, and a
     *  player who comes over the rise has time to see it happening. */
    public static final int PASSES=5,PASS_TICKS=26;
    /** How long it stays and eats after it is open. */
    public static final int FEED_TICKS=120;
    /** How many bees will come out at it, at most: vanilla's own hive releases its own occupants, and this is only a
     *  bound on how many are told to turn on the raider so a hive full of bees cannot cost a frame. */
    public static final int SWARM=8;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final double speed;
    private final java.util.function.BooleanSupplier willing;
    private final java.util.function.Consumer<ItemStack> ate;
    private BearClimbing climbing;
    private BlockPos nest;
    private BeehiveBlockEntity colony;
    private int nextSearch,pass,timer,fed,walking;
    /** How long it will walk at a nest it cannot reach before it gives it up. */
    public static final int WALK_LIMIT=300;
    // Only failed approaches are deferred. Keep positions, never references to unloaded colonies.
    private final Map<BlockPos,Integer> retryAt=new HashMap<>();

    /** @param willing the cheap question asked before any search: an animal that has just fed does not rob a nest.
     *  @param ate what it got, handed to the animal so a bear can gorge and a badger can carry it off. */
    public RaidNestGoal(PathfinderMob mob,MobBehaviour.Busy busy,double speed,
                        java.util.function.BooleanSupplier willing,java.util.function.Consumer<ItemStack> ate) {
        this.mob=mob;this.busy=busy;this.speed=speed;this.willing=willing;this.ate=ate;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }

    /** Only bears can reach high colonies by climbing the supporting tree. */
    public RaidNestGoal climbing(BearClimbing climbing) {this.climbing=climbing;return this;}

    @Override public boolean canUse() {
        if(LandStock.stocked(mob)) return false; // AB-2b: a stocked animal writes no block
        if(!mob.isAlive()||!(mob.level() instanceof ServerLevel level)) return false;
        if(mob.tickCount<nextSearch) return false;
        if(!willing.getAsBoolean()||!NaturalSite.griefing(level)) return false;
        nextSearch=mob.tickCount+LOOK_EVERY;
        colony=find(level);
        if(colony==null) return false;
        nest=colony.getBlockPos();
        return true;
    }
    @Override public boolean canContinueToUse() {
        if(nest==null||walking>=WALK_LIMIT||!mob.isAlive()||!(mob.level() instanceof ServerLevel level)) return false;
        // Two halves, and the first draft ran them together with an || that made the second unreachable: opening the
        // nest empties it, so `full` went false on the same tick, and the goal stopped INSTANTLY at the moment the
        // comb came out -- which is exactly the moment R304 is about. The tearing continues while there is comb in
        // there to get; the FEEDING continues for its own time afterwards, with the swarm on the animal.
        if(pass<PASSES) return mayRaid(level);
        return fed<FEED_TICKS;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void start() {
        pass=0;timer=0;fed=0;walking=0;
        busy.setDoing(MobBehaviour.Doing.RAID);
        if(climbing!=null) climbing.approachNest(nest);
    }
    @Override public void stop() {
        if(nest!=null&&pass<PASSES&&walking>=WALK_LIMIT) retryAt.put(nest,mob.tickCount+2*WALK_LIMIT);
        nest=null;colony=null;
        if(climbing!=null) climbing.stop();
        busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);mob.getNavigation().stop();
    }

    @Override public void tick() {
        if(nest==null) return;
        // Running-only ticks skip the selector's continuation check, including during the walk.
        if(!canContinueToUse()) {stop();return;}
        var level=(ServerLevel)mob.level();
        mob.getLookControl().setLookAt(nest.getX()+.5,nest.getY()+.5,nest.getZ()+.5);
        if(pass<PASSES) {
            if(!positionForStrike())return;
        } else if(climbing!=null&&climbing.descend())return;
        mob.getNavigation().stop();
        if(pass<PASSES) {
            busy.setDoing(MobBehaviour.Doing.RAID);
            busy.setDoingPhase(timer/(float)PASS_TICKS);
            if(++timer<PASS_TICKS) return;
            // The selector can tick a running goal without asking canContinueToUse on this tick.
            // Another bear, a player, or a protection change may have beaten this paw to the comb.
            if(!mayRaid(level)) {stop();return;}
            timer=0;pass++;
            level.playSound(null,nest,SoundEvents.BEEHIVE_SHEAR,SoundSource.NEUTRAL,.8F,.7F);
            level.levelEvent(2001,nest,net.minecraft.world.level.block.Block.getId(level.getBlockState(nest)));
            if(pass==1) rouse(level);
            if(pass>=PASSES) open(level);
            return;
        }
        // Open: eating the comb, and being stung the whole time.
        busy.setDoing(MobBehaviour.Doing.STUNG);
        busy.setDoingPhase(fed/(float)FEED_TICKS);
        fed++;
    }

    /** Vanilla assigns the hive position on release. Leave the neighbouring colony's bees alone. */
    private void rouse(ServerLevel level) {
        colony.emptyAllLivingFromHive(null,level.getBlockState(nest),BeehiveBlockEntity.BeeReleaseStatus.EMERGENCY);
        int told=0;
        for(var bee:level.getEntitiesOfClass(Bee.class,mob.getBoundingBox().inflate(10),b->nest.equals(b.getHivePos()))) {
            if(told++>=SWARM) break;
            bee.setTarget(mob);
            bee.setPersistentAngerTarget(EntityReference.of(mob));
            bee.startPersistentAngerTimer();
        }
    }
    /** Change only the honey level. Keep the hive, its facing and block entity intact. */
    private void open(ServerLevel level) {
        var state=level.getBlockState(nest);
        int honey=state.getValue(BeehiveBlock.HONEY_LEVEL);
        if(!level.setBlockAndUpdate(nest,state.setValue(BeehiveBlock.HONEY_LEVEL,0))) {stop();return;}
        colony=null; // Descent and feeding no longer need the block entity.
        ate.accept(new ItemStack(Items.HONEYCOMB,1+honey/3));
        level.playSound(null,nest,SoundEvents.BEEHIVE_DRIP,SoundSource.NEUTRAL,1,.8F);
    }

    /** A ripe hive or nest, nearest first. Never load a chunk to look for food. */
    private BeehiveBlockEntity find(ServerLevel level) {
        retryAt.values().removeIf(tick->mob.tickCount>=tick);
        var from=mob.blockPosition();
        BeehiveBlockEntity nearest=null;
        double best=Double.POSITIVE_INFINITY;
        for(int cx=(from.getX()-RANGE)>>4;cx<=(from.getX()+RANGE)>>4;cx++)
            for(int cz=(from.getZ()-RANGE)>>4;cz<=(from.getZ()+RANGE)>>4;cz++) {
                var chunk=level.getChunkSource().getChunkNow(cx,cz);
                if(chunk==null) continue;
                for(var entity:chunk.getBlockEntities().values()) {
                    if(!(entity instanceof BeehiveBlockEntity hive)||hive.isRemoved()) continue;
                    var pos=hive.getBlockPos();
                    if(retryAt.containsKey(pos)) continue;
                    int dy=pos.getY()-from.getY();
                    if(dy< -4||dy>6||Math.abs(pos.getX()-from.getX())>RANGE||Math.abs(pos.getZ()-from.getZ())>RANGE) continue;
                    double distance=pos.distToCenterSqr(mob.position());
                    if(distance>=best||climbing!=null&&!climbing.withinOwnerRange(pos)||available(level,pos)!=hive) continue;
                    nearest=hive;
                    best=distance;
                }
            }
        return nearest;
    }
    private boolean mayRaid(ServerLevel level) {
        // Allow detours to the far corners of the search square. A teleport must not restart a distant climb.
        if(colony==null||colony.isRemoved()||colony.getLevel()!=level
                ||nest.distToCenterSqr(mob.position())>4*RANGE*RANGE) return false;
        return !LandStock.stocked(mob)&&willing.getAsBoolean()&&NaturalSite.griefing(level)
                &&(climbing==null||climbing.withinOwnerRange(nest))
                &&available(level,nest)==colony;
    }

    /** The site's tickets can be present while the hive or its entrance is still loading. */
    private static boolean ready(ServerLevel level,BlockPos pos) {
        if(!NaturalSite.loaded(level,pos)) return false;
        int r=NaturalSite.RADIUS;
        var chunks=level.getChunkSource();
        for(int x=(pos.getX()-r)>>4;x<=(pos.getX()+r)>>4;x++)
            for(int z=(pos.getZ()-r)>>4;z<=(pos.getZ()+r)>>4;z++)
                if(chunks.getChunkNow(x,z)==null) return false;
        return true;
    }

    private BeehiveBlockEntity available(ServerLevel level,BlockPos pos) {
        if(!ready(level,pos)) return null;
        BlockState state=level.getBlockState(pos);
        if(!(state.is(Blocks.BEE_NEST)||state.is(Blocks.BEEHIVE))
                ||state.getValue(BeehiveBlock.HONEY_LEVEL)!=BeehiveBlock.MAX_HONEY_LEVELS) return null;
        if(!level.getWorldBorder().isWithinBounds(pos)||protectedSpawn(level,pos)
                ||!mob.mayInteract(level,pos)||!level.mayInteract(mob,pos)
                ||!(level.getBlockEntity(pos) instanceof BeehiveBlockEntity hive)||hive.isSedated()) return null;
        // Emergency release can otherwise push the bees into a sealed block.
        var entrance=pos.relative(state.getValue(BeehiveBlock.FACING));
        if(!hive.isEmpty()&&!level.getBlockState(entrance).getCollisionShape(level,entrance).isEmpty()) return null;
        return hive;
    }

    /** ServerLevel.mayInteract only tests spawn protection for players. Apply the non-op radius to wildlife too. */
    static boolean protectedSpawn(ServerLevel level,BlockPos pos) {
        if(!(level.getServer() instanceof DedicatedServer server)||server.spawnProtectionRadius()<=0
                ||server.getPlayerList().getOps().isEmpty()) return false;
        var spawn=level.getRespawnData();
        return spawn.dimension()==level.dimension()&&Math.max(Math.abs(pos.getX()-spawn.pos().getX()),
                Math.abs(pos.getZ()-spawn.pos().getZ()))<=server.spawnProtectionRadius();
    }

    private boolean positionForStrike() {
        // A nearby trunk is a fallback. Test a grounded strike before committing to
        // the climb, but keep an active grip until the bear reaches the top.
        // Four blocks overhead is still a climb, even if the ray from a brown
        // bear's eyes can just touch the underside at the outer reach limit.
        boolean ground=climbing!=null&&nest.getY()-mob.getY()<=REACH&&climbing.groundedApproach();
        if(ground&&inReach(nest))return true;
        if(climbing!=null&&climbing.ascend()) {walking++;return false;}
        if(!ground&&inReach(nest))return true;
        if(walking++%10==0&&mob.getNavigation().isDone())
            mob.getNavigation().moveTo(nest.getX()+.5,nest.getY(),nest.getZ()+.5,speed);
        return false;
    }

    private boolean inReach(BlockPos pos) {
        var level=mob.level();
        var eye=mob.getEyePosition();
        var centre=Vec3.atCenterOf(pos);
        if(eye.distanceToSqr(centre)>(REACH+1)*(REACH+1)||!NaturalSite.loaded(level,pos)) return false;
        var aim=climbing==null?centre:climbing.nestAim(pos);
        var hit=level.clip(new ClipContext(eye,aim,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mob));
        // Close to a post the centre ray can strike the support first. Try the exposed hive
        // face immediately above that hit, still requiring the hive to be the first collision.
        if(climbing!=null&&hit.getType()==HitResult.Type.BLOCK&&hit.getDirection().getAxis().isHorizontal()
                &&hit.getBlockPos().equals(pos.below())&&climbing.canBraceBelow(pos)) {
            var face=centre.relative(hit.getDirection(),.499);
            hit=level.clip(new ClipContext(eye,face,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mob));
        }
        return hit.getType()==HitResult.Type.BLOCK&&pos.equals(hit.getBlockPos())
                &&eye.distanceToSqr(hit.getLocation())<=REACH*REACH;
    }
}
