package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.planet.PlanetModel;

/** Small bottom dwellers. Settle on the bed, and walk only to submerged, supported cells. */
public abstract class ReefAnimal extends PelagicFish {
    private static final EntityDataAccessor<Integer> ACTION=SynchedEntityData.defineId(ReefAnimal.class,EntityDataSerializers.INT);
    public float step,stepO;
    private float direction;
    private int walkUntil,rest;
    ReefAnimal(EntityType<? extends ReefAnimal> type,Level level) {super(type,level);}
    static boolean range(PlanetModel p,int x,int z) {return GardenEelContent.warm(p,x,z);}
    static boolean water(LevelAccessor level,BlockPos p) {
        return column(level,p,2,0)&&supported(level,p);
    }
    static boolean supported(LevelAccessor level,BlockPos p) {
        return level.hasChunkAt(p)&&level.getBlockState(p.below()).isFaceSturdy(level,p.below(),net.minecraft.core.Direction.UP);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(ACTION,0);
    }
    public int action() {return entityData.get(ACTION);}
    final void frame(int n) {entityData.set(ACTION,n);}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            stepO=step;
            step=action();
        }
    }
    final void face(Vec3 target) {
        float yaw=bearing(target.subtract(position()));
        setYRot(Mth.approachDegrees(getYRot(),yaw,24));
        setYHeadRot(getYRot());
        setYBodyRot(getYRot());
    }
    @Override final void swimTick(ServerLevel level) {
        if(!supported(level,blockPosition())) {
            frame(0);
            setDeltaMovement(0,-.09,0);
            return;
        }
        setDeltaMovement(0,-.04,0);
        if(encounter(level))return;
        if(tickCount>=rest) {
            direction=random.nextFloat()*360;
            walkUntil=tickCount+32+random.nextInt(43);
            rest=walkUntil+30+random.nextInt(90);
        }
        if(tickCount<walkUntil)walk(forward(direction));
    }
    final void walk(Vec3 heading) {
        if(!water(level(),BlockPos.containing(position().add(heading.scale(.47)))))return;
        face(position().add(heading));
        setDeltaMovement(heading.scale(.044).add(0,-.04,0));
    }
    abstract boolean encounter(ServerLevel level);
}
