package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** A dragonfly makes several short passes over open water before returning to a bank or reed. */
public final class Dragonfly extends PathfinderMob implements SmallFauna {
    public enum Flight {HOVER, DART, LAND, PERCH, STARTLE}
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(Dragonfly.class,EntityDataSerializers.BYTE);
    private static final Flight[] STATES=Flight.values();
    private boolean stocked;
    private Vec3 target;
    private BlockPos home,perch;
    private int remaining,passes,alarm;
    public float air=1,airO=1;

    public Dragonfly(EntityType<? extends Dragonfly> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,3).add(Attributes.MOVEMENT_SPEED,.2);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STATE,(byte)0);
    }
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean value) {stocked=value;}
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this))super.checkDespawn();}
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}
    @Override public boolean isPushable() {return false;}
    @Override public boolean canBeLeashed() {return false;}

    public Flight flight() {return STATES[entityData.get(STATE)];}
    private void aim(Flight state,Vec3 to,int ticks) {
        entityData.set(STATE,(byte)state.ordinal());
        target=to;
        remaining=ticks;
    }

    static boolean clear(LevelAccessor level,BlockPos p) {
        return level.hasChunkAt(p)&&level.getFluidState(p).isEmpty()
                &&level.getBlockState(p).getCollisionShape(level,p).isEmpty();
    }
    static boolean mayLand(LevelAccessor level,BlockPos p) {
        if(!clear(level,p))return false;
        var base=p.below();
        var support=level.getBlockState(base);
        return support.is(Blocks.SUGAR_CANE)||support.isFaceSturdy(level,base,Direction.UP);
    }
    static boolean openBank(LevelAccessor level,BlockPos p) {
        if(!clear(level,p)||!clear(level,p.above()))return false;
        for(int r=0;r<=4;r++)for(var dir:Direction.Plane.HORIZONTAL) {
            var q=p.relative(dir,r);
            if(!level.hasChunkAt(q))continue;
            for(int dy=-2;dy<=0;dy++) {
                var test=q.offset(0,dy,0);
                if(level.getFluidState(test).is(FluidTags.WATER)&&clear(level,test.above()))return true;
            }
        }
        return false;
    }

    /** Sample loaded columns only. Prefer water for a pass and the top of a reed for a rest. */
    private BlockPos site(ServerLevel level,boolean resting) {
        BlockPos best=null;
        double score=Double.NEGATIVE_INFINITY;
        for(int i=0;i<28;i++) {
            BlockPos q=home.offset(random.nextInt(15)-7,0,random.nextInt(15)-7);
            if(!level.hasChunkAt(q))continue;
            BlockPos p=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,q);
            if(Math.abs(p.getY()-home.getY())>3)continue;
            // Cane has no collision and does not always register on the heightmap.
            for(int j=0;j<3&&level.getBlockState(p).is(Blocks.SUGAR_CANE);j++)p=p.above();
            if(!clear(level,p)||!clear(level,p.above()))continue;
            if(resting ? !mayLand(level,p) : !level.getFluidState(p.below()).is(FluidTags.WATER))continue;
            double distance=position().distanceToSqr(Vec3.atBottomCenterOf(p));
            if(!resting&&distance<4)continue;
            double value=random.nextDouble()*3-Math.abs(Math.sqrt(distance)-(resting?2:5));
            if(resting&&level.getBlockState(p.below()).is(Blocks.SUGAR_CANE))value+=12;
            if(value>score) {score=value;best=p;}
        }
        return best;
    }

    private void choose(ServerLevel level) {
        if(passes>=3||SmallFaunaStock.Rules.night(level)) {
            perch=site(level,true);
            if(perch!=null) {
                aim(Flight.LAND,Vec3.atBottomCenterOf(perch),65);
                return;
            }
        }
        var surface=site(level,false);
        if(surface==null)surface=home.offset(random.nextInt(7)-3,0,random.nextInt(7)-3);
        aim(Flight.DART,Vec3.atBottomCenterOf(surface).add(0,.33+random.nextDouble()*.77,0),58);
        passes++;
    }

    private void fly(ServerLevel level) {
        if(home==null||home.distSqr(blockPosition())>24*24)home=blockPosition();
        if(alarm>0)alarm--;
        if(isInWater()) {
            setDeltaMovement(0,.19,0);
            move(MoverType.SELF,getDeltaMovement());
            aim(Flight.HOVER,position().add(0,.55,0),15);
            return;
        }
        if(alarm==0&&tickCount%4==0) {
            Player p=level.getNearestPlayer(getX(),getY(),getZ(),2.25,false);
            if(p!=null&&!p.isSpectator()&&hasLineOfSight(p)) {
                var away=position().subtract(p.position()).multiply(1,0,1).normalize();
                aim(Flight.STARTLE,position().add(away.scale(3)).add(0,1.45,0),18);
                alarm=60;
                passes=0;
            }
        }
        if(flight()==Flight.PERCH) {
            if(perch!=null&&mayLand(level,perch)&&(--remaining>0||SmallFaunaStock.Rules.night(level))) {
                setDeltaMovement(Vec3.ZERO);
                return;
            }
            passes=0;
            aim(Flight.HOVER,position().add(0,.65,0),12);
        }
        if(target==null||--remaining<=0)choose(level);
        Vec3 delta=target.subtract(position());
        double distance=delta.length();
        if(distance<.095&&flight()==Flight.LAND&&mayLand(level,perch)) {
            setPos(target.x,target.y,target.z);
            setDeltaMovement(Vec3.ZERO);
            aim(Flight.PERCH,target,80+random.nextInt(81));
            return;
        }
        if(distance<.15&&(flight()==Flight.DART||flight()==Flight.STARTLE))aim(Flight.HOVER,target,14+random.nextInt(22));
        double speed=switch(flight()) {
            case DART -> .235;
            case STARTLE -> .32;
            case LAND -> .16;
            default -> .085;
        };
        Vec3 desired=delta.normalize().scale(Math.min(distance*.55,speed));
        var velocity=getDeltaMovement().lerp(desired,.52);
        setDeltaMovement(velocity);
        if(velocity.horizontalDistanceSqr()>.00025) {
            float heading=(float)(Math.atan2(velocity.z,velocity.x)*Mth.RAD_TO_DEG)-90;
            float turn=Math.clamp(Mth.wrapDegrees(heading-getYRot()),-27F,27F);
            setYRot(getYRot()+turn);
            yHeadRot=yBodyRot=getYRot();
        }
        move(MoverType.SELF,velocity);
        if(horizontalCollision||verticalCollision&&flight()!=Flight.LAND) {
            aim(Flight.HOVER,position().add(0,verticalCollision?-.28:.65,0),8);
        }
    }
    @Override public void travel(Vec3 input) {
        if(level() instanceof ServerLevel server&&!isNoAi())fly(server);
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            airO=air;
            air=Math.clamp(air+(flight()==Flight.PERCH?-.16F:.25F),0,1);
        }
    }
}
