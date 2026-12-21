package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Newt;

/** SMALL FAUNA 2.16 (SF-32). Draws a newt with the picked look ({@link NewtModel}, look B r2) in the skin of its stage: the
 *  ADULT (olive, a yellow belly) or the EFT (bright orange), both 32 x 32 on one layout under {@code textures/entity/newt/}.
 *  The renderer copies the animal's render contract (the eased public floats of {@link Newt}) into a {@link NewtRenderState} and
 *  nothing else; the pure part is {@link #fill}, so the mapping is tested without an entity. Scale 1.0 (the model is nine units,
 *  .56 of a block, long), shadow .1.
 *
 *  The mapping: the walk is the entity's gait phase ({@code walk}) and how fast it is moving ({@code swim}); an adult in the
 *  water walks the pond BED (smaller strides, the head low), eased in and out by the entity; the rise to breathe is the entity's
 *  eased {@code breathe} (0..1) turned into a progress through one rise: up while it is increasing (the kick off and the climb),
 *  the gulp while it holds at the surface, the dive while it falls. */
public final class NewtRenderer extends MobRenderer<Newt,NewtRenderState,NewtModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"newt"),"main");
    public static final Identifier ADULT=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/newt/newt.png");
    public static final Identifier EFT=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/newt/newt_eft.png");
    static final float SHADOW=.1F;

    public NewtRenderer(EntityRendererProvider.Context context) {
        super(context,new NewtModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** A phase 0..1 eased between two ticks along the shorter way round. */
    public static float lerpPhase(float last,float now,float partial) {
        float d=((now-last+1.5F)%1F+1F)%1F-.5F;
        return ((last+d*partial)%1F+1F)%1F;
    }
    /** Progress 0..1 through one rise to breathe from the eased {@code breathe} and its change this tick, or -1 when it is not
     *  rising. Up (increasing) is the first .62 of the rise; holding at the surface is the gulp (.64 to .78, once per
     *  {@link Newt#GULP_TICKS}); falling is the dive (.78 to 1). */
    public static float rise(float breathe,float delta,float ageInTicks) {
        if(breathe<=.001F) return -1F;
        if(delta>.001F) return .62F*Math.clamp(breathe,0F,1F);
        if(delta<-.001F) return .78F+.22F*(1F-Math.clamp(breathe,0F,1F));
        float u=ageInTicks/Newt.GULP_TICKS;
        return .64F+.14F*(u-Mth.floor(u));
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(NewtRenderState state,float walk,float swim,float bed,float breathe,float breatheDelta,boolean eft,float individual) {
        state.stride=walk;
        state.moving=Math.clamp(swim*2.5F,0F,1F);
        state.bed=eft?0F:Math.clamp(bed,0F,1F);
        float r=rise(breathe,breatheDelta,state.ageInTicks);
        state.rising=r>=0F;state.rise=Math.max(0F,r);
        state.eft=eft;state.individual=individual;
        state.biteTicks=-1;
        state.tuck=0;
    }

    /** The skin of a stage. */
    public static Identifier texture(boolean eft) {return eft?EFT:ADULT;}

    @Override public Identifier getTextureLocation(NewtRenderState state) {return texture(state.eft);}
    @Override public NewtRenderState createRenderState() {return new NewtRenderState();}
    @Override public void extractRenderState(Newt entity,NewtRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,lerpPhase(entity.walkO,entity.walk,partialTicks),entity.swim(),Mth.lerp(partialTicks,entity.bedO,entity.bed),
                Mth.lerp(partialTicks,entity.breatheO,entity.breathe),entity.breathe-entity.breatheO,entity.eft(),
                MobAnimations.individual(entity.getUUID()));
        state.biteTicks=entity.biteTicks(partialTicks);
        if(state.eft&&entity.onGround()&&!entity.isInWater()&&entity.hurtTime==0)
            state.tuck=Mth.lerp(partialTicks,entity.tuckO,entity.tuck);
    }
}
