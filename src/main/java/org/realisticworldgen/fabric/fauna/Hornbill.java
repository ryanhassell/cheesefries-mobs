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
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Fly out to leaves, then pass a single fruit through a mud seal. Both props belong to the bird. */
public final class Hornbill extends ForestBird {
    private static final EntityDataAccessor<Optional<BlockPos>> TREE=SynchedEntityData.defineId(Hornbill.class,EntityDataSerializers.OPTIONAL_BLOCK_POS);
    private static final EntityDataAccessor<Direction> OPENING=SynchedEntityData.defineId(Hornbill.class,EntityDataSerializers.DIRECTION);
    private static final EntityDataAccessor<Integer> STATE=SynchedEntityData.defineId(Hornbill.class,EntityDataSerializers.INT);
    public static final int REST=0,OUT=1,PICK=2,BACK=3,PASS=4,EMPTY=5;
    public float offer,offerO;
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
    public int stage() {return entityData.get(STATE);}
    public int deliveries() {return meals;}
    public boolean carrying() {return stage()==BACK||stage()==PASS;}
    @Override public boolean flyingAway() {return super.flyingAway()||stage()!=REST;}
    @Override protected SoundEvent getAmbientSound() {return flyingAway()?null:BigFaunaCall.RHINOCEROS_HORNBILL_HONK.event();}
    @Override SoundEvent alarm() {return BigFaunaCall.RHINOCEROS_HORNBILL_CROAK.event();}
    @Override Goal displayGoal() {return new Deliver();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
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
    private boolean clear(Vec3 start,Vec3 end) {
        int n=(int)Math.ceil(start.distanceTo(end)*3);
        for(int i=1;i<=n;i++) {
            Vec3 p=start.lerp(end,(double)i/n);
            if(!level().hasChunkAt(BlockPos.containing(p))
                    ||!level().noCollision(this,getBoundingBox().move(p.subtract(position()))))return false;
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
        private Vec3 gather,feed;
        private int ready=14,column,time,beat;
        Deliver() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        private boolean openingNear(Vec3 target) {
            for(var p:BlockPos.withinManhattan(blockPosition().above(3),7)) {
                if(p.getY()<getBlockY()+2||!CanopyMob.wood(level(),p))continue;
                for(var d:Direction.Plane.HORIZONTAL) {
                    if(!usable(p,d))continue;
                    var latch=Vec3.atCenterOf(p).add(d.getStepX()*1.74,-.82,d.getStepZ()*1.74);
                    if(latch.distanceToSqr(target)<6.25||!clear(target,latch))continue;
                    if(!level().getEntitiesOfClass(Hornbill.class,new AABB(p).inflate(18),
                            h->h!=Hornbill.this&&p.equals(h.nest())).isEmpty())continue;
                    tree=p.immutable();
                    side=d;
                    feed=latch;
                    return true;
                }
            }
            return false;
        }
        @Override public boolean canUse() {
            if(!isAlive()||hurtTime>0||!onGround()||isPassenger()||isLeashed()||tickCount<ready||isInWater())return false;
            for(int c=0;c<12;c++) {
                int i=(column++*127)%289;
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
                    break;
                }
            }
            if(column>=289) {column=0;ready=tickCount+134;}
            return false;
        }
        @Override public boolean canContinueToUse() {
            return stage()!=REST&&time<195&&isAlive()&&hurtTime==0&&!isPassenger()&&!isLeashed()&&!isInWater()
                    &&tree!=null&&tree.equals(nest())&&side==opening()&&usable(tree,side)
                    &&(carrying()||stage()==EMPTY||fruit(branch));
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            navigation.stop();
            time=beat=0;
            entityData.set(OPENING,side);
            entityData.set(TREE,Optional.of(tree));
            entityData.set(STATE,OUT);
        }
        @Override public void stop() {
            entityData.set(TREE,Optional.empty());
            entityData.set(STATE,REST);
            ready=tickCount+320+random.nextInt(170);
            column=0;
        }
        @Override public void tick() {
            // The branch is needed until pickup. A delivery still needs a live bird and an open nest.
            if(!canContinueToUse())return;
            time++;
            int action=stage();
            Vec3 goal=action<=PICK?gather:feed;
            Vec3 delta=goal.subtract(position());
            if(delta.lengthSqr()>.012) {
                if(delta.horizontalDistanceSqr()>.01)face(delta);
                setDeltaMovement(delta.normalize().scale(Math.min(.29,delta.length())));
                return;
            }
            setDeltaMovement(delta);
            if(action>=BACK)face(Vec3.atCenterOf(tree).subtract(position()));
            switch(action) {
                case OUT -> entityData.set(STATE,PICK);
                case PICK -> {
                    if(++beat>=13) {beat=0;entityData.set(STATE,BACK);}
                }
                case BACK -> entityData.set(STATE,PASS);
                case PASS -> {
                    if(++beat>=20) {
                        meals++;
                        beat=0;
                        entityData.set(STATE,EMPTY);
                        playSound(BigFaunaCall.RHINOCEROS_HORNBILL_CLACK.event(),.24F,1);
                    }
                }
                case EMPTY -> {if(++beat>=17)time=195;}
            }
        }
    }
}
