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
    private int alarm;
    private int overhead(ServerLevel level) {
        var p=blockPosition();
        int depth=0;
        while(depth<48&&open(level,p.above(depth)))depth++;
        var above=p.above(depth);
        int sky=level.getBrightness(LightLayer.SKY,above);
        if(!level.canSeeSky(above))sky=0;
        long t=Math.floorMod(level.getDefaultClockTime(),24000);
        float sun=Math.clamp(.5F+.5F*(float)Math.cos((t-6000)*Math.PI/12000),0,1);
        int natural=Math.round((8+sun*(level.isRaining()?53:92))*sky/15F*(1-depth/63F));
        return Math.max(natural,level.getBrightness(LightLayer.BLOCK,p.above())*6);
    }
    @Override void swimTick(ServerLevel level) {
        if(tickCount%10==0||tickCount<2) {
            entityData.set(DISPLAY,overhead(level));
            leader=this;
            for(var fish:level.getEntitiesOfClass(Hatchetfish.class,getBoundingBox().inflate(9)))
                if(fish.isAlive()&&fish.getId()<leader.getId())leader=fish;
            if(disturbed(2)&&alarm==0) {
                alarm=50;
                if(leader==this)playSound(BigFaunaCall.MARINE_HATCHETFISH_SCATTER.event(),.13F,1.1F);
            }
        }
        if(alarm>0)alarm--;
        var p=blockPosition();
        float yaw=cruise();
        double speed=.059,rise=.009*Math.sin((tickCount+getId())*.09);
        if(alarm>25) {
            speed=.14;
            rise=-.035;
        } else if(leader!=null&&leader!=this&&leader.isAlive()&&distanceToSqr(leader)<121) {
            int lane=Math.floorMod(getId(),5)-2;
            var target=leader.position().add(forward(leader.getYRot()+90).scale(lane*.53))
                    .subtract(forward(leader.getYRot()).scale(1.18+.42*(getId()%3)));
            var to=target.subtract(position());
            yaw=to.horizontalDistanceSqr()>.36?bearing(to):leader.getYRot();
            speed=Math.clamp(.043+.039*to.horizontalDistance(),.045,.134);
            rise=Math.clamp(to.y*.11,-.068,.068);
        }
        if(!open(level,p.below(3)))rise=.05;
        else if(!open(level,p.above(8)))rise=-.056;
        swim(yaw,speed,rise,.78);
    }
}
