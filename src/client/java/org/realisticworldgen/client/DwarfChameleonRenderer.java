package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.DwarfChameleon;

/** SMALL FAUNA 2.31 (SF2-61). Draws a Cape dwarf chameleon with the picked look A ({@link DwarfChameleonModel}) in the skin of its COLOUR
 *  STATE: calm, display, dark or pale, four 64 x 32 skins of one layout under {@code textures/entity/dwarf_chameleon/}, swapped whole
 *  (a discrete step, never a blend: design D6). The renderer copies the animal's render contract into a {@link DwarfChameleonRenderState}
 *  and nothing else; the pure part is {@link #fill}, so the mapping is tested without an entity. Scale 1.0, shadow .06.
 *
 *  The walk is the model's own gait solver driven by the inherited walk position and speed (the feet land where the body really went);
 *  the entity's {@code rock} phase is the stand-in's and is not used. The display's sway and the hiss are client envelopes over the
 *  age, so the state needs no extra synced data. */
public final class DwarfChameleonRenderer extends MobRenderer<DwarfChameleon,DwarfChameleonRenderState,DwarfChameleonModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"dwarf_chameleon"),"main");
    /** The colour-state skins in {@link DwarfChameleon.Skin} order. */
    public static final String[] SKINS={"calm","display","dark","pale"};
    static final float SHADOW=.06F;

    public DwarfChameleonRenderer(EntityRendererProvider.Context context) {
        super(context,new DwarfChameleonModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The skin of a colour state (a bad index draws the calm, the first). */
    public static Identifier texture(int skin) {
        String name=SKINS[Math.clamp(skin,0,SKINS.length-1)];
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/dwarf_chameleon/dwarf_chameleon_"+name+".png");
    }

    /** The display's sway, -1..1, a slow side-to-side that is out of step for every chameleon. */
    public static float sway(float age,float individual) {return Mth.sin(age*.16F+individual*Mth.TWO_PI);}

    /** The hiss: open-mouthed pulses while it is stressed, none otherwise. */
    public static float hiss(boolean stressed,float age,float individual) {
        return stressed?Math.max(0F,Mth.sin(age*.32F+individual*Mth.TWO_PI)):0F;
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(DwarfChameleonRenderState state,int skin,float perch,float tongue,float puff,float hide,boolean asleep,
                            boolean stressed,float individual) {
        state.skin=Math.clamp(skin,0,SKINS.length-1);
        state.perch=Math.clamp(perch,0F,1F);
        state.tongue=Math.clamp(tongue,0F,1F);
        state.puff=Math.clamp(puff,0F,1F);
        state.hide=Math.clamp(hide,0F,1F);
        state.sleep=asleep?1F:0F;
        state.individual=individual;
        state.sway=sway(state.ageInTicks,individual);
        state.hiss=hiss(stressed,state.ageInTicks,individual);
    }

    @Override public Identifier getTextureLocation(DwarfChameleonRenderState state) {return texture(state.skin);}
    @Override public DwarfChameleonRenderState createRenderState() {return new DwarfChameleonRenderState();}
    @Override public void extractRenderState(DwarfChameleon entity,DwarfChameleonRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.skin().ordinal(),entity.perch(),entity.tongue(),entity.puff(),entity.hide(),entity.asleep(),entity.stressed(),
                entity.individual());
    }
}
