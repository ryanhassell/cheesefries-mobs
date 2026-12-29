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
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.planet.PlanetModel;

/** Suspends head-up in deep water. A close diver sends it sliding away. */
public final class Oarfish extends PelagicFish implements ShinyCharm.FreshFieldHost {
    private boolean freshCoat = true;

    @Override public boolean claimFreshCoat() {
        boolean first = freshCoat;
        freshCoat = false;
        return first;
    }

    @Override protected void readAdditionalSaveData(ValueInput input) {
        // A resident without a saved coat keeps its original flank markings.
        freshCoat = false;
        super.readAdditionalSaveData(input);
    }

    private static final EntityDataAccessor<Integer> DISPLAY=SynchedEntityData.defineId(Oarfish.class,EntityDataSerializers.INT);
    public float hang,hangO;
    public Oarfish(EntityType<? extends Oarfish> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return fishAttributes(22);}
    static boolean range(PlanetModel planet,int x,int z) {return offshore(planet,x,z,34);}
    static boolean water(LevelAccessor level,BlockPos p) {return column(level,p,8,4);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DISPLAY,0);
    }
    public int display() {return entityData.get(DISPLAY);}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.OARFISH_RIPPLE.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.OARFISH_WHIP.event();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            hangO=hang;
            hang=Mth.approach(hang,isInWater()?display()*.01F:0,.04F);
        }
    }
    private int rest,hold;
    private final OarfishKrill krill=new OarfishKrill();

    private static boolean calm(KrillSwarm cloud) {
        return cloud.isAlive()&&cloud.isInWater()&&!cloud.isPassenger()&&OarfishKrill.calm(cloud.count(),cloud.flee());
    }

    private boolean followKrill(ServerLevel level) {
        var feet=position();
        if(krill.search(tickCount,getId())) {
            var box=AABB.ofSize(feet.add(0,OarfishKrill.MOUTH,0),6,5,6);
            double nearest=Double.MAX_VALUE;
            int id=-1;
            for(var swarm:level.getEntitiesOfClass(KrillSwarm.class,box,Oarfish::calm)) {
                Vec3 centre=swarm.getBoundingBox().getCenter();
                double distance=OarfishKrill.distance(feet,centre);
                if(distance<nearest) {
                    nearest=distance;
                    id=swarm.getId();
                }
            }
            if(id!=-1)krill.begin(tickCount,id);
        }
        if(krill.target()==-1)return false;
        if(!(level.getEntity(krill.target()) instanceof KrillSwarm cloud)||!calm(cloud)) {
            krill.stop(tickCount);
            return false;
        }
        var move=krill.step(level,tickCount,feet,getDeltaMovement(),getYRot(),cloud.getBoundingBox().getCenter());
        if(move==null)return false;
        swim(move.heading(),move.speed(),move.rise(),.75);
        return true;
    }
    @Override void swimTick(ServerLevel level) {
        var p=blockPosition();
        boolean room=column(level,p,4,4);
        if(disturbed(5)) {
            if(rest<74&&display()>=25)playSound(BigFaunaCall.OARFISH_SWEEP.event(),.17F,.96F);
            rest=110;
        }
        if(rest>0)rest--;
        boolean up=rest==0&&room;
        if(up&&++hold>266) {
            hold=0;
            rest=136;
            up=false;
        }
        int height=Math.clamp(display()+(up?3:-5),0,100);
        entityData.set(DISPLAY,height);
        if(krill.upright(tickCount,height,up&&!horizontalCollision&&!verticalCollision
                &&getScale()==1&&getTarget()==null)&&followKrill(level))return;
        if(up) {
            swim(getYRot(),.006+.044*(1-height*.01),.007*Math.sin(tickCount*.09),.75);
        } else {
            double rise=!open(level,p.below(4))?.068:!open(level,p.above(6))||rest>60?-.046:0;
            swim(cruise(),rest>60?.13:.069,rise,2.8);
        }
    }
}
