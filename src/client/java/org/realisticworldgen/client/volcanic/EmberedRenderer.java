package org.realisticworldgen.client.volcanic;

import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.skeleton.SkeletonModel;
import net.minecraft.client.renderer.entity.AbstractSkeletonRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.SkeletonRenderState;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.volcanic.Embered;

/** The Embered, on the Parched's renderer shape: vanilla's skeleton model and armor, in its own 64 by 64 skin (the art
 *  lane's "most texture" pick, user 2026-10-27) on {@link VolcanicModelLayers#EMBERED}, the skeleton's layer with the
 *  left arm and left leg on sheet areas of their own. The skin carries everything: there is no clothing layer.
 *
 *  One layer sits on it, behind a constant:
 *  <ul>
 *  <li>{@link #EMBER_GLOW}: the full-bright ember texels ({@code embered_embers.png}), which sit exactly over the skin's
 *  glowing magma texels and are ADDED to the lit skin under them (the sheet's formula, see {@link EmberGlowLayer}).</li>
 *  </ul> */
public class EmberedRenderer extends AbstractSkeletonRenderer<Embered,SkeletonRenderState> {
    /** Draw the eyes-style ember glow. Set false to remove it. */
    static final boolean EMBER_GLOW=true;

    static final Identifier SKIN=texture("embered");
    static final Identifier EMBERS=texture("embered_embers");

    static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath("realistic_worldgen","textures/entity/embered/"+name+".png");
    }

    public EmberedRenderer(EntityRendererProvider.Context context) {
        super(context,VolcanicModelLayers.EMBERED,ModelLayers.SKELETON_ARMOR);
        if(EMBER_GLOW) addLayer(new EmberGlowLayer<SkeletonRenderState,SkeletonModel<SkeletonRenderState>>(this,EMBERS,null,true));
    }

    @Override public Identifier getTextureLocation(SkeletonRenderState state) {return SKIN;}

    @Override public SkeletonRenderState createRenderState() {return new SkeletonRenderState();}
}
