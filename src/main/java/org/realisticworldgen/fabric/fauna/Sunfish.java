package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.realisticworldgen.planet.PlanetModel;

/** A fin breaks the surface before the fish rolls broadside to the sun. */
public final class Sunfish extends PelagicFish {
    private static final EntityDataAccessor<Integer> DISPLAY=SynchedEntityData.defineId(Sunfish.class,EntityDataSerializers.INT);
    public float roll,rollO;
    public Sunfish(EntityType<? extends Sunfish> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return fishAttributes(28);}
    static boolean range(PlanetModel planet,int x,int z) {return offshore(planet,x,z,20);}
    static boolean water(LevelAccessor level,BlockPos p) {return column(level,p,1,5);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DISPLAY,0);
    }
    public int display() {return entityData.get(DISPLAY);}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.OCEAN_SUNFISH_LAP.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.OCEAN_SUNFISH_THUMP.event();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            rollO=roll;
            roll=Mth.approach(roll,isInWater()?display()*.01F:0,.04F);
        }
    }
    private int rest,still;
    private int surface(ServerLevel level) {
        var p=blockPosition();
        for(int i=0;i<=48;i++) {
            var cell=p.above(i);
            if(open(level,cell))continue;
            if(i==0||!level.getBlockState(cell).isAir()||!level.canSeeSky(cell))break;
            for(var d:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                var rim=cell.relative(d);
                if(!open(level,rim.below())||!open(level,rim.below(2))||!level.getBlockState(rim).isAir())return Integer.MIN_VALUE;
            }
            return cell.getY();
        }
        return Integer.MIN_VALUE;
    }
    @Override void swimTick(ServerLevel level) {
        long time=Math.floorMod(level.getDefaultClockTime(),24000);
        if(rest>0)rest--;
        if(disturbed(4))rest=180;
        int top=rest==0&&time>=900&&time<=10900&&!level.isRaining()?surface(level):Integer.MIN_VALUE;
        if(top!=Integer.MIN_VALUE) {
            double target=top-1.06;
            if(Math.abs(target-getY())<.18) {
                if(++still==1)playSound(BigFaunaCall.OCEAN_SUNFISH_SPLASH.event(),.19F,.92F);
            } else still=0;
            if(still>170)rest=425;
            entityData.set(DISPLAY,Math.clamp(display()+(still>=24?3:-4),0,100));
            swim(getYRot(),still>0?.001:.018,Math.clamp((target-getY())*.18,-.09,.15),1);
        } else {
            still=0;
            entityData.set(DISPLAY,Math.max(0,display()-5));
            var p=blockPosition();
            double rise=!open(level,p.below(3))?.074:!open(level,p.above(6))?-.095:
                    rest==0&&time<11000?.054:.014*Math.sin(tickCount*.04);
            swim(cruise(),display()>0?.026:.073,rise,1.4);
        }
    }
}
