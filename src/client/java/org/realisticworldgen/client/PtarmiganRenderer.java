package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.bird.BirdFlight;
import org.realisticworldgen.fabric.fauna.Ptarmigan;

/** SF2-53. Draws a ptarmigan with the picked look B on the woodpecker's bird body ({@link PtarmiganModel}). The skin is one WHOLE-SKIN
 *  swap per coat (SUMMER, MOULT, WINTER: {@link Ptarmigan#coat()}, the synced {@code SkinStates} byte) on the tick the byte changes, and a
 *  chick wears its own downy skin. The renderer copies the animal's render contract (flight phase, the eased {@code fly} and crouch, the
 *  roost, the peck, the display, the take-off's {@code BirdMotion}) into a {@link PtarmiganRenderState} and nothing else; {@link #fill} is
 *  the pure part. A chick is drawn at the baby scale the game gives every young mob (BN-12), its feet on the ground. */
public final class PtarmiganRenderer extends MobRenderer<Ptarmigan,PtarmiganRenderState,PtarmiganModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"ptarmigan"),"main");
    /** One skin per {@code SeasonCoat.Coat}, in enum order, and the chick's. */
    public static final String[] COATS={"ptarmigan","ptarmigan_moult","ptarmigan_winter"};
    public static final String CHICK="ptarmigan_chick";
    static final Identifier[] SKINS=new Identifier[COATS.length];
    static final Identifier CHICK_SKIN=skin(CHICK);
    static {for(int i=0;i<COATS.length;i++) SKINS[i]=skin(COATS[i]);}
    static final float SHADOW=.2F;

    private static Identifier skin(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/ptarmigan/"+name+".png");
    }

    public PtarmiganRenderer(EntityRendererProvider.Context context) {
        super(context,new PtarmiganModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The skin for a coat index (the enum's ordinal) and age. */
    public static Identifier textureFor(int coat,boolean chick) {
        return chick?CHICK_SKIN:SKINS[Mth.clamp(coat,0,SKINS.length-1)];
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(PtarmiganRenderState state,float fly,boolean climbing,boolean descending,float launch,float land,float crouch,
                            float roost,float peck,float display,boolean chick,float individual) {
        state.fly=fly;
        state.climb=climbing?1F:0F;
        state.land=descending?land:0F;
        state.launch=launch;
        state.crouch=crouch;
        state.roost=roost;
        state.peck=peck;
        state.display=display;
        state.chick=chick?1F:0F;
        state.individual=individual;
    }

    @Override public Identifier getTextureLocation(PtarmiganRenderState state) {return state.texture;}
    @Override public PtarmiganRenderState createRenderState() {return new PtarmiganRenderState();}
    @Override public void extractRenderState(Ptarmigan bird,PtarmiganRenderState state,float partialTicks) {
        super.extractRenderState(bird,state,partialTicks);
        var phase=bird.flightPhase();
        fill(state,bird.fly(partialTicks),phase==BirdFlight.Phase.CLIMB,phase==BirdFlight.Phase.DESCEND,bird.motion.launch(partialTicks),
                bird.motion.land(partialTicks),bird.crouchAmount(partialTicks),bird.roost(partialTicks),bird.peck(partialTicks),bird.display(),
                bird.isBaby(),MobAnimations.individual(bird.getUUID()));
        state.texture=textureFor(bird.coat().ordinal(),bird.isBaby());
    }

    /** BN-12. A chick is drawn at the BABY SCALE the game gives every young mob: the model already draws a chick's proportions. */
    @Override protected void scale(PtarmiganRenderState state,PoseStack poseStack) {
        super.scale(state,poseStack);
        if(state.isBaby) poseStack.scale(state.ageScale,state.ageScale,state.ageScale);
        // The roost: the model lies belly to the ground and the renderer lowers it the rest of the way into the snow (no block changes).
        if(state.roost>0F) poseStack.translate(0F,-state.roost*Ptarmigan.ROOST_DEPTH*.15F,0F);
    }
    @Override protected float getShadowRadius(PtarmiganRenderState state) {
        return super.getShadowRadius(state)*(state.isBaby?state.ageScale:1F);
    }
}
