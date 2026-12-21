package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.SnowMonkey;

/** SMALL FAUNA 2.33 (SF2-61). Draws a snow monkey with the picked look B ({@link SnowMonkeyModel}) in its one skin,
 *  {@code textures/entity/snow_monkey/snow_monkey.png} (64 x 64), at scale 1.0 (a juvenile .6, with a bigger head), shadow .35. The
 *  renderer copies the animal's render contract ({@link SnowMonkey#sit()} eased between ticks, {@code bathe}, {@code snow}, {@code shake},
 *  {@code groom}, {@code huddle}, {@code snowball}, {@code alarm}) into a {@link SnowMonkeyRenderState} and nothing else; the pure part is
 *  {@link #fill}, so the mapping is tested without an entity. */
public final class SnowMonkeyRenderer extends MobRenderer<SnowMonkey,SnowMonkeyRenderState,SnowMonkeyModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"snow_monkey"),"main");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/snow_monkey/snow_monkey.png");
    static final float SHADOW=.35F;

    public SnowMonkeyRenderer(EntityRendererProvider.Context context) {
        super(context,new SnowMonkeyModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(SnowMonkeyRenderState state,float sit,float bathe,float snow,float shake,float groom,boolean grooming,
                            boolean huddle,boolean alarm,float snowball,float individual) {
        state.sit=Math.clamp(sit,0F,1F);
        state.bathe=Math.clamp(bathe,0F,1F);
        state.snow=Math.clamp(snow,0F,1F);
        state.shake=Math.clamp(shake,0F,1F);
        state.groom=Math.clamp(groom,0F,1F);
        state.grooming=grooming;
        state.huddle=huddle;
        state.warmth=0;
        state.alarm=alarm;
        state.snowball=Math.clamp(snowball,0F,1F);
        state.individual=individual;
    }

    @Override public Identifier getTextureLocation(SnowMonkeyRenderState state) {return TEXTURE;}
    @Override public SnowMonkeyRenderState createRenderState() {return new SnowMonkeyRenderState();}
    @Override public void extractRenderState(SnowMonkey entity,SnowMonkeyRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,Mth.lerp(partialTicks,entity.sitO(),entity.sit()),entity.bathe(),entity.snow(),entity.shake(),entity.groom(),
                entity.grooming(),entity.huddle(),entity.alarm(),entity.snowball(),entity.individual());
        state.warmth=entity.warmth(partialTicks);
        if(entity.pickingBark()&&!state.alarm&&!state.huddle&&state.bathe==0) {
            // The seated grooming animation makes nine picks per cycle. Use one pick per second.
            state.grooming=true;
            state.groom=(state.ageInTicks%180F)/180F;
        }
    }
    @Override protected void scale(SnowMonkeyRenderState state,PoseStack pose) {
        super.scale(state,pose);
        if(state.isBaby) pose.scale(SnowMonkey.BABY_SCALE,SnowMonkey.BABY_SCALE,SnowMonkey.BABY_SCALE);
    }
    @Override protected float getShadowRadius(SnowMonkeyRenderState state) {
        return super.getShadowRadius(state)*(state.isBaby?SnowMonkey.BABY_SCALE:1F);
    }
}
