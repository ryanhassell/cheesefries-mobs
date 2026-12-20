package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.MantaRay;

import java.util.Arrays;
import java.util.WeakHashMap;

/** MORE FAUNA MF-I12. Draws a reef manta ray with its picked look ({@link MantaRayModel}, look B) and its five skins under
 *  {@code textures/entity/manta_ray/}: {@code manta_ray_chevron_a.png}, {@code manta_ray_chevron_b.png} (the second belly-spot set),
 *  {@code manta_ray_black.png}, and the pup's {@code manta_ray_pup.png} and {@code manta_ray_pup_black.png} (128 x 64 each).
 *
 *  An {@link AgeableMobRenderer} on the pup: a pup has a rig and a skin of its own (the pick), drawn at {@link MantaRay#PUP_SCALE} about
 *  the entity's feet, so it sits in its .65 x .2 box. The pup wears one chevron skin whichever set its elders wear (the pick holds one pup
 *  pattern, "fewer belly spots, softer patches").
 *
 *  What it takes off the entity: the state byte, the ticks it has been in it, the UUID's individual, the pup flag and the skin. The pose
 *  is not drawn as a snap: {@link #ease} moves the pose numbers toward the new state's row over {@link #EASE_TICKS}, and the beat phase
 *  is integrated from the eased period, so a change of tempo never jumps the wing. */
public final class MantaRayRenderer extends AgeableMobRenderer<MantaRay,MantaRayRenderState,MantaRayModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"manta_ray"),"main");
    public static final ModelLayerLocation PUP_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"manta_ray"),"pup");
    private static final String FOLDER="textures/entity/manta_ray/manta_ray_";
    public static final Identifier CHEVRON_A=tex("chevron_a"),CHEVRON_B=tex("chevron_b"),BLACK=tex("black"),PUP=tex("pup"),PUP_BLACK=tex("pup_black");
    public static final float SHADOW=.5F;
    /** Ticks a blend between two states takes (A7: at least five). */
    public static final float EASE_TICKS=6F;

    private static Identifier tex(String name) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,FOLDER+name+".png");}

    public MantaRayRenderer(EntityRendererProvider.Context context) {
        super(context,new MantaRayModel(context.bakeLayer(LAYER)),new MantaRayModel(context.bakeLayer(PUP_LAYER)),SHADOW);
    }

    /** The skin of one manta ray: the chevron sets and the black morph, and the pup's two. */
    public static Identifier skinOf(MantaRay.Skin skin,boolean pup) {
        if(pup) return skin==MantaRay.Skin.BLACK?PUP_BLACK:PUP;
        return switch(skin) {case CHEVRON_A->CHEVRON_A;case CHEVRON_B->CHEVRON_B;case BLACK->BLACK;};
    }

    static float renderScale(boolean pup,float attribute) {
        return pup?attribute*(float)MantaRay.PUP_SCALE:attribute;
    }

    // The tips and whip reach nearly two blocks from the pivot in a flip.
    static AABB visibleBounds(AABB box,float size) {return box.inflate(2*size);}
    @Override protected AABB getBoundingBoxForCulling(MantaRay entity,float partialTicks) {
        return visibleBounds(super.getBoundingBoxForCulling(entity,partialTicks),renderScale(entity.pup(),entity.getScale()));
    }

    @Override public Identifier getTextureLocation(MantaRayRenderState state) {return skinOf(state.skin,state.pup);}
    @Override public MantaRayRenderState createRenderState() {return new MantaRayRenderState();}

    /** The eased pose of each manta ray, kept between frames (the render state is new every frame): slot 0..N-1 the numbers, N the beat
     *  phase in cycles, N+1 the tick they were last moved at. */
    private final WeakHashMap<MantaRay,float[]> poses=new WeakHashMap<>();

    @Override public void extractRenderState(MantaRay entity,MantaRayRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.state=entity.state();
        state.stateAge=entity.stateTicks()+partialTicks;
        state.individual=entity.individual();
        state.pup=entity.pup();
        state.isBaby=state.pup;
        state.skin=entity.skin();
        state.scale=renderScale(state.pup,state.scale);
        int n=MantaRayModel.N;
        float now=entity.tickCount+partialTicks;
        var w=poses.computeIfAbsent(entity,e->start(state.state,state.individual,now));
        float dt=now-w[n+1];
        if(dt<0F||dt>40F) {System.arraycopy(MantaRayModel.target(state.state),0,w,0,n);dt=0F;}
        ease(w,MantaRayModel.target(state.state),dt);
        w[n]+=dt/Math.max(1F,w[MantaRayModel.PERIOD]);
        w[n+1]=now;
        state.pose=Arrays.copyOf(w,n);
        state.beat=w[n];
    }
    private static float[] start(MantaRay.State s,float individual,float now) {
        int n=MantaRayModel.N;
        var w=new float[n+2];
        System.arraycopy(MantaRayModel.target(s),0,w,0,n);
        w[n]=individual;w[n+1]=now;
        return w;
    }

    /** Moves each number toward the target by {@code dt / EASE_TICKS} of the way (never past it). Pure. */
    public static void ease(float[] pose,float[] target,float dt) {
        float k=Mth.clamp(dt/EASE_TICKS,0F,1F);
        for(int i=0;i<target.length;i++) pose[i]+=(target[i]-pose[i])*k;
    }
}
