package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.bird.BirdFlight;
import org.realisticworldgen.fabric.fauna.Hummingbird;

/** SF2-52. Draws a hummingbird with the picked look A, exactly ({@link HummingbirdModel}, at game scale): the male's skin, the male's FLASH skin (the gorget swapped dark to ruby while the bird faces the viewer,
 *  a skin row swap decided here from the viewer's direction), the female's (grey-white throat, white tail tips) and the chick's
 *  (fluffier and plainer, at the baby scale with the head scaled up). The renderer copies the animal's render contract into a
 *  {@link HummingbirdRenderState} and nothing else; the pure parts are {@link #fill}, {@link #texture} and {@link #facesViewer}. */
public final class HummingbirdRenderer extends MobRenderer<Hummingbird,HummingbirdRenderState,HummingbirdModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"hummingbird"),"main");
    public static final Identifier MALE=skin("male"),FLASH=skin("flash"),FEMALE=skin("female"),CHICK=skin("chick");
    static final float SHADOW=.05F;
    /** The gorget flashes within this many blocks, and when the bird faces the viewer within this cosine (about 40 degrees). */
    static final double FLASH_RANGE=24,FLASH_COS=.77;

    private static Identifier skin(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/hummingbird/"+name+".png");
    }
    /** The skin of one bird: a chick's, the female's, or the male's, in its flash while he faces the viewer. */
    public static Identifier texture(boolean baby,boolean male,boolean flash) {return baby?CHICK:!male?FEMALE:flash?FLASH:MALE;}

    /** Whether a bird looking along {@code facingDeg} (a game yaw, degrees) faces a viewer at {@code (dx,dz)} from it. */
    public static boolean facesViewer(float facingDeg,double dx,double dz) {
        double len=Math.sqrt(dx*dx+dz*dz);
        if(len<1e-6||len>FLASH_RANGE) return false;
        double fx=-Math.sin(Math.toRadians(facingDeg)),fz=Math.cos(Math.toRadians(facingDeg));
        return (fx*dx+fz*dz)/len>FLASH_COS;
    }

    /** How far a bird looking along {@code facingDeg} has turned to a viewer at {@code (dx,dz)} for the chin to lift: 0 from about 60
     *  degrees off, rising smoothly to 1 where the flash skin takes over ({@link #FLASH_COS}), so the pose never pops. */
    public static float chinToward(float facingDeg,double dx,double dz) {
        double len=Math.sqrt(dx*dx+dz*dz);
        if(len<1e-6||len>FLASH_RANGE) return 0F;
        double fx=-Math.sin(Math.toRadians(facingDeg)),fz=Math.cos(Math.toRadians(facingDeg));
        double k=((fx*dx+fz*dz)/len-.5)/(FLASH_COS-.5);
        return k<=0?0F:k>=1?1F:(float)(k*k*(3-2*k));
    }

    public HummingbirdRenderer(EntityRendererProvider.Context context) {
        super(context,new HummingbirdModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(HummingbirdRenderState s,boolean aloft,float hover,float sip,boolean torpid,float display,float launch,
                            float land,boolean baby,boolean begging,float individual) {
        s.hover=Mth.clamp(hover,0F,1F);
        s.fly=KingfisherRenderer.flyBlend(aloft||s.hover>.5F,launch,land);
        s.sip=Mth.clamp(sip,0F,1F);
        s.fluff=torpid?1F:0F;
        s.display=Mth.clamp(display,0F,1F);
        s.launch=launch;
        s.land=land;
        s.chick=baby?1F:0F;
        s.beg=begging?1F:0F;
        s.individual=individual;
    }

    @Override public Identifier getTextureLocation(HummingbirdRenderState state) {return texture(state.isBaby,state.male,state.flash);}

    @Override public HummingbirdRenderState createRenderState() {return new HummingbirdRenderState();}
    @Override public void extractRenderState(Hummingbird entity,HummingbirdRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        boolean aloft=entity.flightPhase()!=BirdFlight.Phase.GROUNDED;
        fill(state,aloft,entity.hover(partialTicks),entity.sip(partialTicks),entity.fluff(),entity.display(),
                entity.motion.launch(partialTicks),entity.motion.land(partialTicks),entity.isBaby(),entity.beg(),
                MobAnimations.individual(entity.getUUID()));
        state.male=entity.gorget();
        var viewer=Minecraft.getInstance().getCameraEntity();
        boolean shows=state.male&&!entity.isBaby()&&!entity.fluff()&&viewer!=null;
        state.flash=shows&&facesViewer(state.bodyRot+state.yRot,viewer.getX()-entity.getX(),viewer.getZ()-entity.getZ());
        state.chin=shows?chinToward(state.bodyRot+state.yRot,viewer.getX()-entity.getX(),viewer.getZ()-entity.getZ()):0F;
    }

    /** A chick is drawn at the BABY SCALE the game gives every young mob: the model already draws a chick's proportions. */
    @Override protected void scale(HummingbirdRenderState state,PoseStack poseStack) {
        super.scale(state,poseStack);
        if(state.isBaby) poseStack.scale(state.ageScale,state.ageScale,state.ageScale);
    }
    @Override protected float getShadowRadius(HummingbirdRenderState state) {
        return super.getShadowRadius(state)*(state.isBaby?state.ageScale:1F);
    }
}
