package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Termite;

/** TM-I2. Draws the termite body with the picked look (B, "russet", {@link TermiteModel}) in three skins, the typed art of branch
 *  tm/l2 byte for byte (the install test holds their hashes): the worker {@code termite.png}, the soldier {@code termite_soldier.png}
 *  (the alarm skin, like vanilla's angry bee) and the nymph {@code termite_young.png}.
 *
 *  An {@link AgeableMobRenderer} only for its choice of a second model: the nymph is its own five-box build, and the body is not
 *  an ageable mob, so {@code isBaby} is set from {@link Termite#young} and means "the young build" here. The scale stays 1 (the
 *  hitbox is the baby bee's .275 by .25 already). A soldier wins over a nymph: the alarm must read. The renderer copies the body's eased
 *  public float and the synched flags and nothing else; the pure part is {@link #fill}, so the mapping is tested without an entity. */
public final class TermiteRenderer extends AgeableMobRenderer<Termite,TermiteRenderState,TermiteModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"termite"),"main");
    public static final ModelLayerLocation YOUNG_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"termite"),"young");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/termite.png"),
            SOLDIER_TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/termite_soldier.png"),
            YOUNG_TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/termite_young.png");
    static final float SHADOW=.08F;

    public TermiteRenderer(EntityRendererProvider.Context context) {
        super(context,new TermiteModel(context.bakeLayer(LAYER)),new TermiteModel(context.bakeLayer(YOUNG_LAYER)),SHADOW);
    }

    /** The whole mapping from the body's contract to the model's state, pure. */
    public static void fill(TermiteRenderState state,float bow,float nip,float individual,boolean soldier,boolean young) {
        state.bow=bow;state.nip=nip;state.individual=individual;
        state.soldier=soldier;state.young=young;state.isBaby=young&&!soldier;
    }
    /** The skin of one body, pure: the alarm skin first, then the nymph's, else the worker's. */
    public static Identifier textureFor(boolean soldier,boolean young) {
        return soldier?SOLDIER_TEXTURE:young?YOUNG_TEXTURE:TEXTURE;
    }
    @Override public Identifier getTextureLocation(TermiteRenderState state) {return textureFor(state.soldier,state.young);}
    @Override public TermiteRenderState createRenderState() {return new TermiteRenderState();}
    @Override public void extractRenderState(Termite entity,TermiteRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,Mth.lerp(partialTicks,entity.bowO,entity.bow),Mth.sin(entity.getSwingAnimation(partialTicks)*Mth.PI),
                MobAnimations.individual(entity.getUUID()),entity.soldier(),entity.young());
    }
}
