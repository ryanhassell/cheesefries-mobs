package org.realisticworldgen.fabric.fauna;

import java.util.Comparator;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobSpawns;

/** Partners share a world tick so their leaps stay together even when the goals start on different ticks. */
public final class Crane extends ForestBird {
    public static final int FREE=0,BOW=1,TOSS=2,LEAP=3;
    // The low two bits keep the duet beat independent of each bird's own patch of turf.
    private static final int DIP=4,GRASS=8;
    private static final EntityDataAccessor<Integer> STEP=SynchedEntityData.defineId(Crane.class,EntityDataSerializers.INT);
    private Crane partner;
    private long startAt,restUntil;
    public float bow,bowO,lift,liftO,dip,dipO;
    public Crane(EntityType<? extends Crane> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return birdAttributes(15,.21);}
    static boolean bank(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null||!MobSpawns.freshMarginColumn(planet,pos.getX(),pos.getZ())
                ||!level.getBlockState(pos).isAir()||!level.getBlockState(pos.below()).isSolid())return false;
        for(var p:BlockPos.withinManhattan(pos.below(),7))
            if(Math.abs(p.getY()-pos.getY())<=2&&PoolLife.water(level,p)&&level.getBlockState(p.above()).isAir())return true;
        return false;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STEP,FREE);
    }
    public int step() {return entityData.get(STEP)&3;}
    public boolean holdsGrass() {return (entityData.get(STEP)&GRASS)!=0&&onGround()&&calm();}
    @Override SoundEvent alarm() {return BigFaunaCall.RED_CROWNED_CRANE_ALARM.event();}
    @Override protected SoundEvent getAmbientSound() {return step()==FREE?BigFaunaCall.RED_CROWNED_CRANE_BUGLE.event():null;}
    @Override Goal displayGoal() {return new Dance();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            bowO=bow;
            liftO=lift;
            dipO=dip;
            dip=Mth.approach(dip,(entityData.get(STEP)&DIP)!=0&&onGround()&&calm()?1:0,.25F);
            bow=Mth.approach(bow,step()==BOW?1:0,step()==TOSS?.36F:.105F);
            lift=Mth.approach(lift,step()==LEAP?1:0,.18F);
        }
    }
    private boolean calm() {
        return isAlive()&&!isNoAi()&&!isPassenger()&&!isVehicle()&&hurtTime==0
                &&!flyingAway()&&!isInWater()&&!isInLava()&&!isOnFire();
    }
    private boolean available() {
        return calm()&&!mayBeLeashed()&&level().getGameTime()>=restUntil;
    }
    private boolean loadedBetween(Crane other) {
        var area=getBoundingBox().minmax(other.getBoundingBox());
        var border=level().getWorldBorder();
        return area.minY>level().getMinY()&&area.maxY<level().getMaxY()+1
                &&border.isWithinBounds(area.minX,area.minZ)&&border.isWithinBounds(area.maxX,area.maxZ)
                &&level().hasChunksAt(Mth.floor(area.minX),Mth.floor(area.minZ),Mth.floor(area.maxX),Mth.floor(area.maxZ));
    }
    private boolean room() {
        var space=getBoundingBox().expandTowards(0,2.4,0);
        return space.minY>level().getMinY()&&space.maxY<level().getMaxY()+1&&level().noCollision(this,space);
    }
    static boolean tuft(BlockState floor,BlockState plant,BlockState above) {
        if(plant.isAir())return floor.is(Blocks.GRASS_BLOCK)&&above.isAir();
        if(!floor.isSolid()||!floor.getFluidState().isEmpty())return false;
        if(plant.is(Blocks.SHORT_GRASS))return above.isAir();
        return plant.is(Blocks.TALL_GRASS)&&above.is(Blocks.TALL_GRASS)
                &&plant.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.LOWER
                &&above.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.UPPER;
    }
    private final class Dance extends Goal {
        private int next;
        private Crane chosen;
        private BlockPos patch;
        private BlockState cover,soil;
        private long lastDip;
        Dance() {setFlags(EnumSet.of(Flag.LOOK,Flag.MOVE,Flag.JUMP));}
        private boolean candidate(Crane other) {
            return other!=null&&other!=Crane.this&&other.partner==null&&other.level()==level()
                    &&other.available()&&other.onGround()&&distanceToSqr(other)<64&&loadedBetween(other)&&other.room()&&hasLineOfSight(other);
        }
        @Override public boolean canUse() {
            chosen=null;
            if(!available()||!onGround())return false;
            if(partner!=null) {
                if(canContinueToUse())return true;
                stop();
                return false;
            }
            if(tickCount<next)return false;
            next=tickCount+25;
            chosen=level().getEntitiesOfClass(Crane.class,getBoundingBox().inflate(8,1,8),this::candidate).stream()
                    .min(Comparator.comparingDouble(c->distanceToSqr(c))).orElse(null);
            return chosen!=null&&room();
        }
        @Override public void start() {
            if(partner==null) {
                // An invitation can be withdrawn or the candidate can pair elsewhere before this start.
                if(!available()||!onGround()||!candidate(chosen)||!room())return;
                partner=chosen;
                partner.partner=Crane.this;
                partner.startAt=startAt=level().getGameTime()+9;
                partner.navigation.stop();
            }
            patch=null;
            navigation.stop();
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return partner!=null&&partner.partner==Crane.this&&available()&&partner.available()
                    &&level()==partner.level()&&distanceToSqr(partner)<81&&loadedBetween(partner)&&hasLineOfSight(partner)
                    &&level().getGameTime()-startAt<104;
        }
        @Override public void stop() {
            if(partner!=null&&partner.partner==Crane.this) {
                partner.partner=null;
                partner.restUntil=level().getGameTime()+430;
                partner.entityData.set(STEP,FREE);
            }
            patch=null;
            chosen=partner=null;
            restUntil=level().getGameTime()+430;
            navigation.stop();
            entityData.set(STEP,FREE);
        }
        // The lowered bill reaches one block towards the partner. Sample only that column.
        // A sprig is a temporary visual, never a harvested block, drop or saved inventory item.
        private boolean grassAtBill(Vec3 delta,boolean first) {
            if(!onGround()||!partner.onGround()||Math.abs(getY()-getBlockY())>.02
                    ||delta.horizontalDistanceSqr()<4*getScale()*getScale())return false;
            var tip=position().add(delta.multiply(1,0,1).normalize().scale(getScale()));
            var at=BlockPos.containing(tip);
            var world=level();
            // loadedBetween covers the entire ray because the bill never extends past the midpoint.
            if((!first&&!at.equals(patch))||!world.isInWorldBounds(at.below())||!world.isInWorldBounds(at.above())
                    ||!world.getWorldBorder().isWithinBounds(at)||!world.hasChunkAt(at))return false;
            var plant=world.getBlockState(at);
            var floor=world.getBlockState(at.below());
            if(!first&&(plant!=cover||floor!=soil))return false;
            if(!tuft(floor,plant,world.getBlockState(at.above())))return false;
            if(world.clip(new ClipContext(position().add(0,.85*getScale(),0),tip.add(0,.08*getScale(),0),
                    ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,Crane.this)).getType()!=HitResult.Type.MISS)return false;
            patch=at;
            cover=plant;
            soil=floor;
            return true;
        }
        private int pluck(int beat,Vec3 delta) {
            if(beat!=9&&patch==null)return 0;
            // A temporarily non-ticking pair can miss a whole round and resume on the next toss.
            long now=level().getGameTime();
            if(beat<9||beat>19||(beat!=9&&now!=lastDip+1)||!grassAtBill(delta,beat==9)) {
                patch=null;
                return 0;
            }
            lastDip=now;
            if(beat<13)return DIP;
            if(beat<19)return DIP|GRASS;
            patch=null;
            if(holdsGrass()&&level() instanceof ServerLevel server) {
                var p=position().add(delta.multiply(1,0,1).normalize().scale(.79*getScale()));
                var grass=new ItemParticleOption(ParticleTypes.ITEM,Items.SHORT_GRASS);
                for(int i=0;i<5;i++)server.sendParticles(grass,p.x,getY()+1.38*getScale(),p.z,0,
                        random.nextDouble()*.1-.05,.25+random.nextDouble()*.1,random.nextDouble()*.1-.05,1);
            }
            return 0;
        }
        @Override public void tick() {
            if(!canContinueToUse()) {if(partner!=null)stop();return;}
            var delta=partner.position().subtract(position());
            face(delta);
            int age=(int)(level().getGameTime()-startAt);
            if(age<0)return;
            if(age<16&&delta.horizontalDistanceSqr()>13) {
                if(age%5==0)navigation.moveTo(partner,.92);
                return;
            }
            navigation.stop();
            int beat=(age-16)%44;
            if(beat<0)return;
            int pose=beat<16?BOW:beat<22?TOSS:beat<36?LEAP:FREE;
            entityData.set(STEP,pose|pluck(beat,delta));
            if(beat==22&&onGround()&&room()) {
                setDeltaMovement(0,.55,0);
                if(getId()<partner.getId())playSound(BigFaunaCall.RED_CROWNED_CRANE_DUET.event(),.23F,1);
            }
        }
    }
}
