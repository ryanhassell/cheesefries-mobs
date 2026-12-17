package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.DesertTortoise;

import java.util.HashMap;
import java.util.Map;

/** MF-I7. Draws the desert tortoise ({@link DesertTortoiseModel}, design/more-fauna/desert_tortoise.md 9 and 10): the picked look B for
 *  an adult, in the MALE skin (with the gular horn) or the FEMALE skin (the same rig with the gular hidden: Must 10), and look A's
 *  hatchling for a juvenile, its own layer drawn at the age scale .5 (shell about 9 cm).
 *
 *  <p>The entity's state and its {@code withdrawn} flag are switches; the renderer EASES them into the model's channels
 *  ({@link DesertTortoiseEase}: the head goes in first, then the forelegs, then the hind legs, and they come out in that order) and
 *  copies the rest of the contract into a {@link DesertTortoiseRenderState}. The pure part is {@link #fill}. */
public final class DesertTortoiseRenderer extends AgeableMobRenderer<DesertTortoise,DesertTortoiseRenderState,DesertTortoiseModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"desert_tortoise"),"main");
    public static final ModelLayerLocation YOUNG_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"desert_tortoise"),"young");
    public static final Identifier MALE=texture("desert_tortoise_male"),FEMALE=texture("desert_tortoise_female"),
            YOUNG=texture("desert_tortoise_young");
    /** The shadow of an adult (the shell is .25 wide). */
    static final float SHADOW=.2F;
    /** A pose-easing record is kept for this many tortoises in view at most; past it the table is cleared (they snap, once). */
    static final int MAX_EASED=128;

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/desert_tortoise/"+name+".png");
    }

    private record Eased(DesertTortoiseEase ease,float[] last) {}
    private final Map<Integer,Eased> eased=new HashMap<>();

    public DesertTortoiseRenderer(EntityRendererProvider.Context context) {
        super(context,new DesertTortoiseModel(context.bakeLayer(LAYER),false),
                new DesertTortoiseModel(context.bakeLayer(YOUNG_LAYER),true),SHADOW);
    }

    /** The skin: a juvenile's own, then the male's or the female's. */
    public static Identifier textureOf(boolean juvenile,boolean male) {return juvenile?YOUNG:male?MALE:FEMALE;}

    /** The whole mapping from the animal's contract (not the eased channels) to the render state, pure. */
    public static void fill(DesertTortoiseRenderState s,DesertTortoise.State state,boolean withdrawn,float phase,boolean male,
                            boolean juvenile,float individual) {
        s.state=state;
        s.withdrawn=withdrawn;
        s.phase=Mth.clamp(phase,0F,1F);
        s.male=male;
        s.juvenile=juvenile;
        s.individual=individual;
    }

    @Override public Identifier getTextureLocation(DesertTortoiseRenderState state) {return textureOf(state.juvenile,state.male);}
    @Override public DesertTortoiseRenderState createRenderState() {return new DesertTortoiseRenderState();}
    @Override public void extractRenderState(DesertTortoise entity,DesertTortoiseRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.state(),entity.withdrawn(),entity.phase(),entity.male(),entity.isBaby(),entity.individual());
        float now=entity.tickCount+partialTicks;
        var want=DesertTortoiseEase.want(state.state,state.withdrawn);
        if(eased.size()>MAX_EASED) eased.clear();
        var e=eased.get(entity.getId());
        if(e==null) {
            e=new Eased(new DesertTortoiseEase(),new float[] {now});
            e.ease().snap(want);
            eased.put(entity.getId(),e);
        } else {
            float dt=now-e.last()[0];
            // a new frame of the same tick adds nothing; a long gap (it left view) is not an animation
            if(dt<0||dt>40) e.ease().snap(want);
            else e.ease().step(want,dt);
            e.last()[0]=now;
        }
        e.ease().into(state);
    }

    @Override protected void scale(DesertTortoiseRenderState state,PoseStack pose) {
        super.scale(state,pose);
        if(state.isBaby) pose.scale(DesertTortoiseModel.AGE_SCALE,DesertTortoiseModel.AGE_SCALE,DesertTortoiseModel.AGE_SCALE);
    }
    @Override protected float getShadowRadius(DesertTortoiseRenderState state) {
        return super.getShadowRadius(state)*(state.isBaby?DesertTortoiseModel.AGE_SCALE:1F);
    }
}
