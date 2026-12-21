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
import net.minecraft.world.level.LightLayer;

/** Shoals follow the oldest local fish. Ventral photophores respond to light from overhead. */
public final class Hatchetfish extends PelagicFish {
    private static final EntityDataAccessor<Integer> DISPLAY=SynchedEntityData.defineId(Hatchetfish.class,EntityDataSerializers.INT);
    public float glow,glowO;
    public Hatchetfish(EntityType<? extends Hatchetfish> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {return fishAttributes(4);}
    static boolean range(PlanetModel planet,int x,int z) {return offshore(planet,x,z,30);}
    static boolean water(LevelAccessor level,BlockPos p) {return column(level,p,11,3);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DISPLAY,0);
    }
    public int display() {return entityData.get(DISPLAY);}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.MARINE_HATCHETFISH_SWISH.event();}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.MARINE_HATCHETFISH_FIZZ.event();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            glowO=glow;
            glow=Mth.approach(glow,isInWater()?display()*.01F:0,.04F);
        }
    }
    private Hatchetfish leader;
    private HatchetfishSchool trail;
    private int alarm,rank;
    private boolean company;
    private HatchetfishDepth band=HatchetfishDepth.DARK;

    private boolean schooling() {
        return isAlive()&&isInWater()&&!isNoAi()&&!isPassenger()&&!isVehicle()&&getScale()==1
                &&!horizontalCollision&&!verticalCollision&&alarm==0&&hurtTime==0&&getTarget()==null;
    }

    static HatchetfishDepth overhead(LevelAccessor level,BlockPos p,long time,boolean rain) {
        int depth=PelagicWater.SEA.depth(level,p,48);
        if(depth<0)return HatchetfishDepth.DARK;
        var above=p.above(depth);
        int sky=level.getBrightness(LightLayer.SKY,above);
        if(!level.canSeeSky(above))sky=0;
        long t=Math.floorMod(time,24000);
        float sun=Math.clamp(.5F+.5F*(float)Math.cos((t-6000)*Math.PI/12000),0,1);
        int natural=Math.round((8+sun*(rain?53:92))*sky/15F*(1-depth/63F));
        int light=Math.max(natural,level.getBrightness(LightLayer.BLOCK,p.above())*6);
        double target=sky>0&&depth>0&&depth<48?HatchetfishDepth.target(level,p,above,t):Double.NaN;
        return new HatchetfishDepth(light,target);
    }
    @Override void swimTick(ServerLevel level) {
        if(tickCount%10==0||tickCount<2) {
            band=overhead(level,blockPosition(),level.getDefaultClockTime(),level.isRaining());
            entityData.set(DISPLAY,band.light());
            leader=this;
            boolean eldest=true;
            company=false;
            rank=0;
            for(var fish:level.getEntitiesOfClass(Hatchetfish.class,getBoundingBox().inflate(9))) {
                if(fish.isAlive()&&fish.getId()<getId())eldest=false;
                if(fish==this||!fish.schooling())continue;
                company=true;
                if(fish.getId()>=getId()||!HatchetfishSchool.connected(level,position(),fish.position()))continue;
                rank++;
                if(fish.getId()<leader.getId())leader=fish;
            }
            if(disturbed(2)&&alarm==0) {
                alarm=50;
                if(eldest)playSound(BigFaunaCall.MARINE_HATCHETFISH_SCATTER.event(),.13F,1.1F);
            }
        }
        if(alarm>0)alarm--;
        var p=blockPosition();
        float yaw=cruise();
        double speed=.059,rise=.009*Math.sin((tickCount+getId())*.09);
        if(alarm>25) {
            speed=.14;
            rise=-.035;
        }
        boolean calm=company&&schooling();
        if(calm&&leader==this) {
            if(trail==null)trail=new HatchetfishSchool();
            trail.record(level.getGameTime(),position());
        } else {
            if(trail!=null)trail.reset();
            if(calm&&leader!=null&&leader.level()==level&&leader.leader==leader&&leader.trail!=null
                    &&leader.schooling()&&distanceToSqr(leader)<121) {
                var course=leader.trail.follow(level,level.getGameTime(),rank,getBoundingBox(),getDeltaMovement(),getYRot());
                if(course!=null) {
                    yaw=course.yaw();
                    speed=course.speed();
                    rise=course.rise();
                }
            }
        }
        if(!open(level,p.below(3)))rise=.05;
        else {
            double lift=band.steer(level,getBoundingBox(),getDeltaMovement(),rise,alarm,hurtTime);
            if(Double.isFinite(lift))rise=lift;
            else if(!open(level,p.above(8)))rise=-.056;
        }
        swim(yaw,speed,rise,.78);
    }
}
