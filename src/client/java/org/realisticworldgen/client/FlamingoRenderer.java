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
import org.realisticworldgen.fabric.fauna.Flamingo;

/** SF2-58. Draws a flamingo with the picked look D ({@link FlamingoModel}, built on the woodpecker's bird body): the lesser skin on natron and
 *  soda lakes, James's on the salars, and a grey precocial chick's own skin at the baby scale. The renderer copies the animal's render contract
 *  into a {@link FlamingoRenderState} and nothing else; the pure part is {@link #fill}, the skin choice is {@link #texture}. It replaces SF2-32's
 *  temporary renderer (the woodpecker stretched and tinted). */
public final class FlamingoRenderer extends MobRenderer<Flamingo,FlamingoRenderState,FlamingoModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"flamingo"),"main");
    public static final Identifier LESSER=skin("lesser"),JAMES=skin("james"),CHICK=skin("chick");
    static final float SHADOW=.3F;
    /** The running take-off's progress while the legs are still on the water: wings coming open and beating, legs working, not yet lifted. */
    static final float RUNNING=.5F;
    /** How fast the head flags in a march and the loop of the feed's sweep is read, in phases per tick (the march is one phase in 50 ticks). */
    static final float FLAG_RATE=.02F;

    private static Identifier skin(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/flamingo/"+name+".png");
    }
    /** The skin of one bird: a chick's grey, else its kind's. */
    public static Identifier texture(Flamingo.Kind kind,boolean baby) {return baby?CHICK:kind==Flamingo.Kind.JAMES?JAMES:LESSER;}

    public FlamingoRenderer(EntityRendererProvider.Context context) {
        super(context,new FlamingoModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** How far it is flying: the take-off eases in after the crouch, the landing eases out after touchdown. */
    public static float flyBlend(boolean aloft,float launch,float land) {
        if(aloft) {
            if(launch>0&&launch<1) {
                float k=Math.clamp((launch-.25F)/.40F,0F,1F);
                return k*k*(3-2*k);
            }
            return 1F;
        }
        return Math.clamp(land,0F,1F);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(FlamingoRenderState s,boolean aloft,float launch,float land,float feed,float sweep,float flag,boolean oneLeg,
                            boolean tuck,boolean running,boolean baby,float age,float individual) {
        // At partial tick zero, a fresh launch and a bird first seen in flight both report zero.
        s.fly=aloft&&running&&launch==0?0F:flyBlend(aloft,launch,land);
        s.feed=Math.clamp(feed,0F,1F);
        s.cycle=s.feed>.01F?Math.clamp(sweep,0F,1F):Mth.frac(age*FLAG_RATE);
        s.flagging=Math.clamp(flag,0F,1F);
        s.oneLeg=oneLeg?1F:0F;
        s.tuck=tuck?1F:0F;
        s.run=running&&(!aloft||s.fly<1)?RUNNING:0F;
        // Keep the same phase through touchdown until the wings have folded.
        s.beat=aloft||running||s.fly>0?Mth.frac(age*.09F):0F;
        s.chick=baby?1F:0F;
        s.individual=individual;
    }

    @Override public Identifier getTextureLocation(FlamingoRenderState state) {return texture(state.james?Flamingo.Kind.JAMES:Flamingo.Kind.LESSER,state.chick>.5F);}

    @Override public FlamingoRenderState createRenderState() {return new FlamingoRenderState();}
    @Override public void extractRenderState(Flamingo entity,FlamingoRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        boolean aloft=entity.flightPhase()!=BirdFlight.Phase.GROUNDED;
        fill(state,aloft,entity.motion.launch(partialTicks),entity.motion.land(partialTicks),entity.feed(partialTicks),entity.sweep(partialTicks),
                entity.flag(partialTicks),entity.oneLeg(),entity.tuck(),entity.runningStroke(),entity.isBaby(),state.ageInTicks,
                MobAnimations.individual(entity.getUUID()));
        state.james=entity.variant()==Flamingo.Kind.JAMES;
    }

    /** A chick is drawn at the BABY SCALE the game gives every young mob; the model already draws its proportions. */
    @Override protected void scale(FlamingoRenderState state,PoseStack poseStack) {
        super.scale(state,poseStack);
        if(state.isBaby) poseStack.scale(state.ageScale,state.ageScale,state.ageScale);
    }
}
