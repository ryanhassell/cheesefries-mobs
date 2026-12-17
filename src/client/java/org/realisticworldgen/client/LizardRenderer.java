package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Lizard;

/** SMALL FAUNA 2.18 (SF-31). Draws a lizard with the picked look ({@link LizardModel}, look B r2) in the skin of its colour form
 *  and its tail: GREEN (a wall lizard), SANDY (two pale stripes), or the REGROWN green tail (one plain tone), each 26 x 13 under
 *  {@code textures/entity/lizard/}. The renderer copies the animal's render contract (the synced floats of {@link Lizard}) into a
 *  {@link LizardRenderState} and nothing else; the pure part is {@link #fill}, so the mapping is tested without an entity.
 *  Scale 1.0 (the model is ten units, .6 of a block, long), shadow .12.
 *
 *  The mapping: the dart is vanilla's walk position and speed (the model's trot reads them); basking is the entity's
 *  {@code bask} (it eases it by a tenth a tick on the server); the push-up display is its {@code bob} phase (0 when off, so -1 to the model); the tail is {@code tail} (0 a stump
 *  to 1 whole) and {@code regrown} (shorter, plain). */
public final class LizardRenderer extends MobRenderer<Lizard,LizardRenderState,LizardModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"lizard"),"main");
    public static final Identifier GREEN=skin("lizard"),SANDY=skin("lizard_sandy"),REGROWN=skin("lizard_regrown");
    static final float SHADOW=.12F;

    private static Identifier skin(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/lizard/"+name+".png");
    }

    public LizardRenderer(EntityRendererProvider.Context context) {
        super(context,new LizardModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The skin: sandy keeps its stripes; a green lizard with a regrown tail shows the plain regrown tone. */
    public static Identifier texture(boolean sandy,boolean regrown) {return sandy?SANDY:regrown?REGROWN:GREEN;}

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(LizardRenderState state,float bask,float bob,float tail,boolean regrown,boolean sandy,float individual) {
        state.bask=Mth.clamp(bask,0F,1F);
        state.bob=bob>0F?Mth.clamp(bob,0F,.999F):-1F;
        state.tail=Mth.clamp(tail,0F,1F);state.regrown=regrown;
        state.sandy=sandy;state.individual=individual;
    }

    @Override public Identifier getTextureLocation(LizardRenderState state) {return texture(state.sandy,state.regrown);}
    @Override public LizardRenderState createRenderState() {return new LizardRenderState();}
    @Override public void extractRenderState(Lizard entity,LizardRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.bask(),entity.bob(),entity.tail(),entity.regrown(),
                entity.form()==Lizard.Variant.SANDY,MobAnimations.individual(entity.getUUID()));
    }
}
