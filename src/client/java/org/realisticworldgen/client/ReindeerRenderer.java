package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.Reindeer;
import org.realisticworldgen.fabric.sled.Sled;

import java.util.WeakHashMap;

/** Adult and calf each have their own studio rig and skin. */
public final class ReindeerRenderer extends AgeableMobRenderer<Reindeer,ReindeerRenderState,ReindeerModel> {
    private final WeakHashMap<Reindeer,Stride> strides=new WeakHashMap<>();
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"reindeer"),"main");
    public static final ModelLayerLocation CALF_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"reindeer"),"calf");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/reindeer.png"),
            CALF_TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/reindeer_calf.png");

    public ReindeerRenderer(EntityRendererProvider.Context context) {
        super(context,new ReindeerModel(context.bakeLayer(LAYER),false),new ReindeerModel(context.bakeLayer(CALF_LAYER),true),.75F);
    }
    @Override public Identifier getTextureLocation(ReindeerRenderState state) {return state.isBaby?CALF_TEXTURE:TEXTURE;}
    @Override public ReindeerRenderState createRenderState() {return new ReindeerRenderState();}
    @Override public void extractRenderState(Reindeer entity,ReindeerRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.run=Mth.lerp(partialTicks,entity.runO,entity.run);
        state.lick=Mth.lerp(partialTicks,entity.lickO,entity.lick);
        state.alert=Mth.lerp(partialTicks,entity.alertO,entity.alert);
        // Keep the powder cue on its server tick. Interpolate only the return to rest.
        float live=entity.diggingNow();
        state.dig=live>0?live:Mth.lerp(partialTicks,entity.digO,entity.dig);
        // A calf carries none whatever its parent did.
        state.antlered=entity.antlered()&&!entity.isBaby();
        state.individual=MobAnimations.individual(entity.getUUID());
        strides.computeIfAbsent(entity,deer->new Stride()).advance(state,
                !state.isBaby&&entity.getLeashHolder() instanceof Sled);
    }

    /** Accumulate only new travel at the current stride length. Dividing a lifetime distance by a
     *  changing stride would rewind the feet each time the sled accelerated. */
    static final class Stride {
        private double x,z;
        private float age=-1,phase,trot,pull,gallop;
        private final float[] planted=new float[4],shift=new float[4];

        void advance(ReindeerRenderState state,boolean hitched) {
            float dt=state.ageInTicks-age;
            double dx=state.x-x,dz=state.z-z;
            float distance=(float)Math.hypot(dx,dz);
            // The team still faces forward while backing up. Use the client's displacement
            // along that heading since the sled's throttle is available only on the server.
            float yaw=state.bodyRot*Mth.DEG_TO_RAD;
            float forward=hitched?(float)(dz*Mth.cos(yaw)-dx*Mth.sin(yaw)):distance;
            float pace=ReindeerModel.trot(state.walkAnimationSpeed);
            boolean reset=age<0||dt<0||dt>10||distance>dt+.5F;
            float speed=reset||dt==0?state.walkAnimationSpeed*.25F:forward/dt;
            float effort=hitched?MobAnimations.ease(speed/.12F):0;
            float scale=(state.isBaby?CALF:1)*(state.scale>0?state.scale:1);
            float travel=reset?0:forward*16/scale;
            if(reset) {
                trot=pace;
                pull=effort;
                phase=state.individual;
                gallop=0;
            } else {
                trot=MobAnimations.approach(trot,pace,dt/6);
                pull=MobAnimations.approach(pull,effort,dt/5);
                gallop=MobAnimations.approach(gallop,hitched?MobAnimations.ease((speed-.30F)/.10F):0,dt/8);
            }
            state.run=Math.max(state.run,gallop);
            float stride=ReindeerModel.ground(trot,state.run);
            phase+=travel/stride;
            phase-=Mth.floor(phase);
            // Changing rhythm shifts the nominal footfalls. Preserve a planted hoof's
            // world position, then return it to the new rhythm during the next swing.
            float reach=ReindeerModel.reach(trot,state.run),duty=reach/stride;
            for(int i=0;i<4;i++) {
                float p=ReindeerModel.footPhase(i,phase,trot,state.run);
                if(reset||Math.abs(travel)>=stride-reach||state.walkAnimationSpeed<Gait.SETTLE) {
                    planted[i]=Float.NaN;
                    shift[i]=0;
                }
                if(p<duty) {
                    float back=p*stride-.5F*reach;
                    shift[i]=Float.isNaN(planted[i])?0:Math.clamp(planted[i]+travel-back,-2,2);
                    planted[i]=back+shift[i];
                    state.stanceShift[i]=shift[i];
                } else {
                    planted[i]=Float.NaN;
                    float swing=MobAnimations.ease((p-duty)/(1-duty));
                    state.stanceShift[i]=shift[i]*(travel<0?swing:1-swing);
                }
            }
            age=state.ageInTicks;
            x=state.x;
            z=state.z;
            state.stridePhase=phase;
            state.trot=trot;
            state.pull=pull;
        }
    }

    /** Scale about the feet, after the renderer has established its ground origin. */
    public static final float CALF=.60F;

    @Override protected void scale(ReindeerRenderState state,PoseStack poseStack) {
        super.scale(state,poseStack);
        if(state.isBaby) poseStack.scale(CALF,CALF,CALF);
    }
    @Override protected float getShadowRadius(ReindeerRenderState state) {
        return super.getShadowRadius(state)*(state.isBaby?CALF:1);
    }
}
