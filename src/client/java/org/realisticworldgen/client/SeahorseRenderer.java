package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Seahorse;
import org.realisticworldgen.fabric.fauna.SeahorseRules;

/** SMALL FAUNA 2.21 (SF2-56). Draws a seahorse with the picked look D ({@link SeahorseModel}) in one of six skins,
 *  {@code textures/entity/seahorse/<variant>[_bright].png} (32 x 32): YELLOW, BROWN, ORANGE, and the BRIGHT tones of the dawn
 *  greeting. The renderer copies the animal's render contract (the eased public floats and accessors of {@link Seahorse}) into a
 *  {@link SeahorseRenderState} and nothing else; the pure part is {@link #fill}, so the mapping is tested without an entity. Out of
 *  water it lies on its side, as a vanilla fish does. */
public final class SeahorseRenderer extends MobRenderer<Seahorse,SeahorseRenderState,SeahorseModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"seahorse"),"main");
    static final float SHADOW=.1F;
    /** The six skins: {@code [variant][bright]}. */
    private static final Identifier[][] TEXTURES=new Identifier[SeahorseRules.Variant.values().length][2];
    static {
        for(var v:SeahorseRules.Variant.values()) {
            String name=v.name().toLowerCase(java.util.Locale.ROOT);
            TEXTURES[v.ordinal()][0]=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/seahorse/"+name+".png");
            TEXTURES[v.ordinal()][1]=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/seahorse/"+name+"_bright.png");
        }
    }
    /** The skin of a variant (the entity's {@code Variant} ordinal) in its normal or bright tones. */
    public static Identifier texture(int variant,boolean bright) {return TEXTURES[Math.floorMod(variant,TEXTURES.length)][bright?1:0];}

    public SeahorseRenderer(EntityRendererProvider.Context context) {
        super(context,new SeahorseModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(SeahorseRenderState state,float hold,float swim,float fin,float snick,float greet,float sway,
                            float individual,int variant,boolean bright) {
        state.snickTurn=0;
        state.hold=hold;state.swim=swim;state.fin=fin;state.snick=snick;state.greet=greet;state.sway=sway;
        state.individual=individual;state.variant=variant;state.bright=bright;
    }

    @Override public Identifier getTextureLocation(SeahorseRenderState state) {return texture(state.variant,state.bright);}
    @Override public SeahorseRenderState createRenderState() {return new SeahorseRenderState();}
    @Override public void extractRenderState(Seahorse entity,SeahorseRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.hold(partialTicks),entity.swim(),entity.fin(),entity.snick(),Mth.lerp(partialTicks,entity.greetAmtO,entity.greetAmt),
                SeahorseRules.sway(entity.holdPhase(),state.ageInTicks),MobAnimations.individual(entity.getUUID()),
                entity.variant().ordinal(),entity.skin()==SeahorseRules.Skin.BRIGHT);
        state.snickTurn=entity.snickTurn();
    }
    @Override protected void setupRotations(SeahorseRenderState state,PoseStack pose,float bodyRot,float scale) {
        super.setupRotations(state,pose,bodyRot,scale);
        if(!state.isInWater) {
            pose.translate(.2F,.1F,0F);
            pose.rotateDegrees(Axis.ZP,90F);
        }
    }
}
