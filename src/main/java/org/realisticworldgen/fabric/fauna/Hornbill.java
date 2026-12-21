package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;

/** Fly out to leaves, then pass a single fruit through a mud seal. Both props belong to the bird. */
public final class Hornbill extends ForestBird {
    private static final EntityDataAccessor<Optional<BlockPos>> TREE=SynchedEntityData.defineId(Hornbill.class,EntityDataSerializers.OPTIONAL_BLOCK_POS);
    private static final EntityDataAccessor<Direction> OPENING=SynchedEntityData.defineId(Hornbill.class,EntityDataSerializers.DIRECTION);
    private static final EntityDataAccessor<Integer> STATE=SynchedEntityData.defineId(Hornbill.class,EntityDataSerializers.INT);
    public static final int REST=0,OUT=1,PICK=2,BACK=3,PASS=4,EMPTY=5;
    private static final int HOLLOW=8;
    public float offer,offerO,receive,receiveO;
    private int meals;
    public Hornbill(EntityType<? extends Hornbill> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return birdAttributes(14,.23);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(TREE,Optional.empty());
        data.define(OPENING,Direction.NORTH);
        data.define(STATE,REST);
    }
    public BlockPos nest() {return entityData.get(TREE).orElse(null);}
    public Direction opening() {return entityData.get(OPENING);}
    public int stage() {return entityData.get(STATE)&~HOLLOW;}
    public boolean atHollow() {return (entityData.get(STATE)&HOLLOW)!=0;}
    public int deliveries() {return meals;}
    public boolean carrying() {return stage()==BACK||stage()==PASS;}
    @Override public boolean flyingAway() {return super.flyingAway()||stage()!=REST;}
    @Override protected SoundEvent getAmbientSound() {return flyingAway()?null:BigFaunaCall.RHINOCEROS_HORNBILL_HONK.event();}
    @Override SoundEvent alarm() {return BigFaunaCall.RHINOCEROS_HORNBILL_CROAK.event();}
    @Override Goal displayGoal() {return new Deliver();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            receiveO=receive;
            receive=Mth.approach(receive,atHollow()&&stage()==PASS?1:0,.1F);
            offerO=offer;
            offer=Mth.approach(offer,stage()==PASS||stage()==EMPTY?1:0,.064F);
        }
    }
    private boolean fruit(BlockPos p) {
        if(!level().hasChunkAt(p))return false;
        var leaf=level().getBlockState(p);
        return leaf.is(Blocks.OAK_LEAVES)||leaf.is(Blocks.JUNGLE_LEAVES)
                ||leaf.is(Blocks.DARK_OAK_LEAVES)||leaf.is(Blocks.CHERRY_LEAVES);
    }
    private boolean room(Vec3 at) {
        var box=getBoundingBox().move(at.subtract(position()));
        return level().hasChunksAt(Mth.floor(box.minX),Mth.floor(box.minZ),Mth.floor(box.maxX),Mth.floor(box.maxZ))
                &&level().noCollision(this,box);
    }
    private boolean clear(Vec3 start,Vec3 end) {
        int n=(int)Math.ceil(start.distanceTo(end)*3);
        for(int i=1;i<=n;i++) {
            if(!room(start.lerp(end,(double)i/n)))return false;
        }
        return true;
    }
    private boolean usable(BlockPos log,Direction side) {
        return CanopyMob.wood(level(),log)&&CanopyMob.wood(level(),log.below())
                &&CanopyMob.wood(level(),log.above())&&level().hasChunkAt(log.relative(side))
                &&level().getBlockState(log.relative(side)).isAir();
    }
    private final class Deliver extends Goal {
        private BlockPos branch,tree;
        private Direction side;
        private BlockState entrance;
        private Vec3 gather,feed;
        private int ready=14,column,time,beat;
        Deliver() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        // Keep the ordinary display off any continuous trunk with a hollow in the search band.
        private boolean plainTrunk(BlockPos log) {
            for(int direction=-1;direction<=1;direction+=2) {
                for(int i=1;i<=8;i++) {
                    var p=log.above(i*direction);
                    if(!CanopyMob.wood(level(),p))break;
                    if(level().getBlockState(p).getBlock() instanceof TreeHollowBlock)return false;
                }
            }
            return true;
        }
        private boolean reserved(BlockPos p) {
            return !level().getEntitiesOfClass(Hornbill.class,new AABB(p).inflate(18),
                    h->h!=Hornbill.this&&h.isAlive()&&p.equals(h.nest())).isEmpty();
        }
        private boolean occupied(BlockPos p) {
            return !level().getEntitiesOfClass(LivingEntity.class,new AABB(p).inflate(.18),
                    e->e!=Hornbill.this&&e.isAlive()&&!e.isSpectator()).isEmpty();
        }
        private boolean select(BlockPos p,BlockState state,Direction d,Vec3 target) {
            if(!usable(p,d))return false;
            var latch=Vec3.atCenterOf(p).add(d.getStepX()*1.74,-.82,d.getStepZ()*1.74);
            if(latch.distanceToSqr(target)<6.25||!clear(target,latch))return false;
            if(reserved(p)||state.getBlock() instanceof TreeHollowBlock&&occupied(p))return false;
            tree=p.immutable();
            entrance=state;
            side=d;
            feed=latch;
            return true;
        }
        private boolean openingNear(Vec3 target) {
            tree=null;
            for(var p:BlockPos.withinManhattan(blockPosition().above(3),7)) {
                if(p.getY()<getBlockY()+2||!CanopyMob.wood(level(),p))continue;
                var state=level().getBlockState(p);
                if(state.getBlock() instanceof TreeHollowBlock) {
                    if(state.getValue(TreeHollowBlock.HELD)==TreeHollowBlock.Held.EMPTY
                            &&select(p,state,state.getValue(TreeHollowBlock.FACING),target))return true;
                } else if(tree==null&&plainTrunk(p)) {
                    for(var d:Direction.Plane.HORIZONTAL)if(select(p,state,d,target))break;
                }
            }
            return tree!=null;
        }
        private boolean free() {
            return !level().isClientSide()&&isAlive()&&!isNoAi()&&hurtTime==0&&!isPassenger()&&!isVehicle()
                    &&!mayBeLeashed()&&!isInWater()&&!isOnFire();
        }
        private boolean intact() {
            return tree!=null&&usable(tree,side)&&level().getBlockState(tree)==entrance;
        }
        private void stageAtNest(int phase) {
            entityData.set(STATE,entrance.getBlock() instanceof TreeHollowBlock?phase|HOLLOW:phase);
        }
        @Override public boolean canUse() {
            if(tickCount<ready||!onGround()||!free())return false;
            for(int c=0;c<12&&column<289;c++) {
                int i=(144+column++*127)%289;
                var base=blockPosition().offset(i%17-8,0,i/17-8);
                for(int h=3;h<=9;h++) {
                    var p=base.above(h);
                    if(!fruit(p))continue;
                    var target=Vec3.atBottomCenterOf(p).add(0,-1.32,0);
                    if(!clear(position(),target))break;
                    if(openingNear(target)) {
                        gather=target;
                        branch=p;
                        return true;
                    }
                    // At most one nest search in this poll, even under a dense fruit canopy.
                    if(column<289)return false;
                    break;
                }
            }
            if(column>=289) {column=0;ready=tickCount+134;}
            return false;
        }
        @Override public boolean canContinueToUse() {
            return stage()!=REST&&time<195&&free()&&intact()&&tree.equals(nest())&&side==opening()
                    &&(carrying()||stage()==EMPTY||fruit(branch))
                    &&position().distanceToSqr(stage()<=PICK?gather:feed)<=20*20;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            if(!free()||!intact()||!fruit(branch)||reserved(tree)
                    ||entrance.getBlock() instanceof TreeHollowBlock&&occupied(tree)) {stop();return;}
            navigation.stop();
            time=beat=0;
            entityData.set(OPENING,side);
            entityData.set(TREE,Optional.of(tree));
            stageAtNest(OUT);
        }
        @Override public void stop() {
            if(tree==null)return;
            tree=null;
            entrance=null;
            entityData.set(TREE,Optional.empty());
            entityData.set(STATE,REST);
            ready=tickCount+320+random.nextInt(170);
            column=0;
        }
        @Override public void tick() {
            // The branch is needed until pickup. A delivery still needs a live bird and an open nest.
            if(!canContinueToUse()) {stop();return;}
            time++;
            int action=stage();
            Vec3 goal=action<=PICK?gather:feed;
            Vec3 delta=goal.subtract(position());
            if(delta.lengthSqr()>.012) {
                var step=delta.normalize().scale(Math.min(.29,delta.length()));
                if(!room(position().add(step))) {stop();return;}
                if(delta.horizontalDistanceSqr()>.01)face(delta);
                setDeltaMovement(step);
                return;
            }
            if(!room(goal)) {stop();return;}
            setDeltaMovement(delta);
            if(action>=BACK)face(Vec3.atCenterOf(tree).subtract(position()));
            switch(action) {
                case OUT -> stageAtNest(PICK);
                case PICK -> {
                    if(++beat>=13) {beat=0;stageAtNest(BACK);}
                }
                case BACK -> stageAtNest(PASS);
                case PASS -> {
                    if(++beat>=20) {
                        if(atHollow()&&occupied(tree)) {stop();return;}
                        meals++;
                        beat=0;
                        stageAtNest(EMPTY);
                        playSound(BigFaunaCall.RHINOCEROS_HORNBILL_CLACK.event(),.24F,1);
                    }
                }
                case EMPTY -> {if(++beat>=17)time=195;}
            }
        }
    }
}
