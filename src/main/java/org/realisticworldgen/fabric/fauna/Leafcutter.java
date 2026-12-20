package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.NaturalSite;
import org.realisticworldgen.fabric.mob.SiteLedger;

/** Workers share the endpoints of a short trail. The garden is temporary even if all workers leave. */
public final class Leafcutter extends PathfinderMob {
    private static final NaturalSite.Quota GARDEN=new NaturalSite.Quota("leafcutter_garden",1,5);
    private static final EntityDataAccessor<Integer> LOAD=SynchedEntityData.defineId(Leafcutter.class,EntityDataSerializers.INT);
    public static final int SEARCH=0,OUT=1,CUT=2,RETURN=3,PLANT=4;
    private static final class Trail implements SpawnGroupData {
        final BlockPos home;
        BlockPos leaf,stop;
        int next,deliveries;
        long scan;
        boolean planted;
        Trail(BlockPos first) {home=first.immutable();}
    }
    private Trail trail;
    private int startAt;
    public float snip,snipO;
    public Leafcutter(EntityType<? extends Leafcutter> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,3).add(Attributes.MOVEMENT_SPEED,.162)
                .add(Attributes.STEP_HEIGHT,1).add(Attributes.FALL_DAMAGE_MULTIPLIER,0);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(LOAD,SEARCH);
    }
    public int task() {return entityData.get(LOAD);}
    public boolean laden() {return task()==RETURN||task()==PLANT;}
    public int deliveries() {return trail==null?0:trail.deliveries;}
    public BlockPos entrance() {return trail==null?null:trail.home;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.LEAFCUTTER_ANT_CLICK.event();}
    @Override protected float getSoundVolume() {return .13F;}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new Carry());
        goalSelector.addGoal(7,new WaterAvoidingRandomStrollGoal(this,.78,115));
    }
    private void join(Trail path) {
        trail=path;
        startAt=tickCount+10+path.next++%7*11;
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,
            EntitySpawnReason reason,SpawnGroupData group) {
        super.finalizeSpawn(level,difficulty,reason,group);
        if(reason!=EntitySpawnReason.NATURAL)return group;
        join(group instanceof Trail shared?shared:new Trail(blockPosition()));
        return trail;
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            snipO=snip;
            snip=Mth.approach(snip,task()==CUT?1:task()==PLANT?-1:0,.24F);
        }
    }
    private boolean leaves(BlockPos pos) {
        return level().hasChunkAt(pos)&&level().getBlockState(pos).is(BlockTags.LEAVES);
    }
    private boolean pathCell(BlockPos pos) {
        return level().hasChunkAt(pos)&&level().getBlockState(pos).isAir()&&level().getBlockState(pos.below()).isSolid();
    }
    private void follow() {
        for(var ant:level().getEntitiesOfClass(Leafcutter.class,getBoundingBox().inflate(6,2,6))) {
            if(ant==this||ant.trail==null||!ant.isAlive()||ant.trail.home.distSqr(blockPosition())>49)continue;
            join(ant.trail);
            return;
        }
        join(new Trail(blockPosition()));
    }
    private void locate() {
        long now=level().getGameTime();
        if(trail.scan>now)return;
        trail.scan=now+125;
        for(var p:BlockPos.withinManhattan(trail.home,11)) {
            if(Math.abs(p.getY()-trail.home.getY())>2||p.distSqr(trail.home)<16||!leaves(p))continue;
            // Prefer the near face so that small workers don't have to round
            // a solid corner with the leaf already in reach.
            Direction first=Direction.getApproximateNearest(trail.home.getX()-p.getX(),0,trail.home.getZ()-p.getZ());
            for(var side:new Direction[]{first,first.getClockWise(),first.getCounterClockWise(),first.getOpposite()}) {
                var stop=p.relative(side);
                if(!pathCell(stop))stop=stop.below();
                if(!pathCell(stop)||!pathCell(trail.home))continue;
                var path=navigation.createPath(stop,0);
                if(path!=null&&path.canReach()) {
                    trail.stop=stop.immutable();
                    trail.leaf=p.immutable();
                    return;
                }
            }
        }
    }
    private static boolean soil(ServerLevel level,BlockPos where) {
        var block=level.getBlockState(where);
        return block.is(Blocks.DIRT)||block.is(Blocks.GRASS_BLOCK)||block.is(Blocks.COARSE_DIRT)||block.is(Blocks.PODZOL);
    }
    private void garden(ServerLevel level) {
        trail.deliveries++;
        if(trail.planted||trail.deliveries<3||!NaturalSite.griefing(level))return;
        BlockPos entry=trail.home.below(),core=entry.below();
        if(!pathCell(trail.home)||!soil(level,entry)||!soil(level,core)||!level.getBlockState(core.below()).isSolid())return;
        SiteLedger book=SiteLedger.of(level);
        if(book.reverts().size()+2>SiteLedger.MAX_REVERTS||!NaturalSite.claim(level,entry,GARDEN).ok())return;
        var top=Blocks.ROOTED_DIRT.defaultBlockState();
        var fungus=Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState();
        long expiry=level.getGameTime()+SiteLedger.DAY_TICKS*2;
        book.schedule(core,fungus,level.getBlockState(core),expiry,GARDEN.kind());
        book.schedule(entry,top,level.getBlockState(entry),expiry,GARDEN.kind());
        level.setBlock(core,fungus,3);
        level.setBlock(entry,top,3);
        trail.planted=true;
        playSound(BigFaunaCall.LEAFCUTTER_ANT_RUSTLE.event(),.18F,.95F);
    }
    private final class Carry extends Goal {
        private int elapsed,wait,repath;
        Carry() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean canCut() {
            return trail.leaf!=null&&leaves(trail.leaf)&&pathCell(trail.stop);
        }
        @Override public boolean canUse() {
            if(!onGround()||isPassenger()||isLeashed()||isInWater()||tickCount<startAt)return false;
            if(trail==null||trail.home.distSqr(blockPosition())>225)follow();
            if(!canCut()) {
                trail.leaf=null;
                locate();
            }
            return tickCount>=startAt&&trail.leaf!=null&&pathCell(trail.home);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return elapsed<350&&!isPassenger()&&!isLeashed()&&task()!=SEARCH&&pathCell(trail.home)
                    &&(laden()||canCut());
        }
        @Override public void start() {
            elapsed=wait=repath=0;
            entityData.set(LOAD,OUT);
            navigation.stop();
        }
        @Override public void stop() {
            if(elapsed>=350&&trail!=null)trail.leaf=null;
            navigation.stop();
            entityData.set(LOAD,SEARCH);
            startAt=tickCount+18;
        }
        @Override public void tick() {
            elapsed++;
            BlockPos end=laden()?trail.home:trail.stop;
            var at=Vec3.atBottomCenterOf(end);
            if(distanceToSqr(at)>.36) {
                // A worker is narrower than a path node. Finish the last stride
                // when navigation stops in the neighbouring cell.
                if(navigation.isDone()&&Math.abs(at.y-getY())<.25&&distanceToSqr(at)<6.25) {
                    getMoveControl().setWantedPosition(at.x,at.y,at.z,1);
                } else if(tickCount>=repath) {
                    navigation.moveTo(at.x,at.y,at.z,1);
                    repath=tickCount+14;
                }
                return;
            }
            navigation.stop();
            repath=0;
            if(!laden()) {
                // Another worker can clear the shared leaf between selector checks.
                if(!canCut())return;
                var blade=Vec3.atCenterOf(trail.leaf);
                getLookControl().setLookAt(blade.x,blade.y,blade.z);
                entityData.set(LOAD,CUT);
                if(++wait>=12) {
                    entityData.set(LOAD,RETURN);
                    playSound(BigFaunaCall.LEAFCUTTER_ANT_CUT.event(),.105F,1+.12F*random.nextFloat());
                    wait=0;
                }
            } else {
                entityData.set(LOAD,PLANT);
                if(++wait>=9) {
                    if(level() instanceof ServerLevel server)garden(server);
                    entityData.set(LOAD,SEARCH);
                }
            }
        }
    }
}
