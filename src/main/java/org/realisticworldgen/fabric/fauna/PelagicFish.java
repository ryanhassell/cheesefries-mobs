package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.SwimControl;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.WhaleRoads;

/** Midwater swimmers. Steer within loaded water even when the player is near a chunk boundary. */
public abstract class PelagicFish extends WaterAnimal implements SmallFauna {
    private boolean stocked;
    private int turn;
    private float course;
    PelagicFish(EntityType<? extends PelagicFish> type,Level level) {super(type,level);}
    static AttributeSupplier.Builder fishAttributes(double health) {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,health).add(Attributes.MOVEMENT_SPEED,1);
    }
    static boolean offshore(PlanetModel planet,int x,int z,double minimum) {
        if(planet==null)return false;
        var sample=planet.column(x,z);
        return planet.config.seaLevel()-sample.height()>=minimum&&WhaleRoads.road(planet,sample,x,z);
    }
    static boolean open(LevelAccessor level,BlockPos p) {return WhaleSharkContent.open(level,p);}
    static boolean column(LevelAccessor level,BlockPos p,int over,int under) {
        for(int dy=-under;dy<=over;dy++)if(!open(level,p.above(dy)))return false;
        return true;
    }
    @Override protected PathNavigation createNavigation(Level level) {return new WaterBoundPathNavigation(this,level);}
    @Override public boolean canBreatheUnderwater() {return true;}
    @Override public boolean canBeLeashed() {return false;}
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean value) {stocked=value;}
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this))super.checkDespawn();}
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}
    @Override public int getAmbientSoundInterval() {return 520;}
    @Override protected float getSoundVolume() {return .12F;}

    final boolean disturbed(int radius) {
        for(var p:level().players())if(!p.isSpectator()&&!p.isCreative()&&distanceToSqr(p)<radius*radius)return true;
        return hurtTime>0;
    }
    final void steer(float angle) {
        course=angle;
        turn=tickCount+40;
    }
    final float cruise() {
        if(tickCount>=turn) {
            steer(getYRot()+random.nextFloat()*70-35);
            turn+=random.nextInt(70);
        }
        return course;
    }
    static float bearing(Vec3 vector) {return (float)(Mth.atan2(vector.z,vector.x)*Mth.RAD_TO_DEG)-90;}
    static Vec3 forward(float yaw) {return Vec3.directionFromRotation(0,yaw);}
    final void swim(float heading,double speed,double rise,double clearance) {
        float yaw=Mth.approachDegrees(getYRot(),heading,7F);
        var step=forward(yaw);
        if(horizontalCollision||!open(level(),BlockPos.containing(position().add(step.scale(clearance))))) {
            steer(yaw+100);
            yaw+=8;
            speed=0;
        }
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        if(rise!=0&&!open(level(),BlockPos.containing(getX(),getY()+(rise>0?.25:-.34),getZ())))rise=0;
        setDeltaMovement(getDeltaMovement().lerp(step.scale(speed).add(0,rise,0),.32));
    }
    abstract void swimTick(ServerLevel level);
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        if(!(level() instanceof ServerLevel server)||isNoAi()||isPassenger()) {
            SwimControl.swim(this,input);
            return;
        }
        swimTick(server);
        move(MoverType.SELF,getDeltaMovement());
        setDeltaMovement(getDeltaMovement().scale(.96));
    }
}
