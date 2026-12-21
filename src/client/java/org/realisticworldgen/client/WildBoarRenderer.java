package org.realisticworldgen.client;

import com.google.common.collect.MapMaker;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.client.WildBoarRenderState.Pose;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.WildBoar;
import org.realisticworldgen.fabric.mob.Tell;

import java.util.Map;

/** MORE FAUNA MF-I2. Draws the wild boar ({@link WildBoarModel}, the picked look B and the redo's piglet) in three skins:
 *  {@code textures/entity/wild_boar/male.png} (the picked look, byte for byte), {@code sow.png} (the same grid with the grey face swapped to the
 *  coat's own tones) and {@code piglet.png} (the picked piglet). The sow is the male's rig at {@code Attributes.SCALE} {@link WildBoar#SOW_SCALE}
 *  (the vanilla render scale already applies it) with the tusk parts hidden; the piglet is its own model drawn at scale 1.
 *
 *  The model is ONE object for every boar, so the renderer keeps each boar's own EASING between poses ({@link Ease}) and hands the model the pose
 *  it left, the pose it is in and how far through the change it is. {@link #pose} is the whole mapping from the entity's contract
 *  ({@code Work}, the synced tell, the walk speed) to the pose, pure. */
public final class WildBoarRenderer extends AgeableMobRenderer<WildBoar,WildBoarRenderState,WildBoarModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"wild_boar"),"main");
    public static final ModelLayerLocation PIGLET_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"wild_boar"),"piglet");
    public static final Identifier MALE=texture("male"),SOW=texture("sow"),PIGLET=texture("piglet");
    /** Ticks a change of pose takes. */
    public static final float EASE_TICKS=6F;
    /** Below this walk speed an animal in no state of its own is standing. */
    public static final float STILL=.045F;
    private static Identifier texture(String file) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/wild_boar/"+file+".png");
    }

    /** Where the install hooks in: both model layers and the digging spoil. Called once by the MoreFaunaClient slot. */
    public static void layers() {
        ModelLayerRegistry.registerModelLayer(LAYER,WildBoarModel::createAdultLayer);
        ModelLayerRegistry.registerModelLayer(PIGLET_LAYER,WildBoarModel::createPigletLayer);
        Air.install(new WildBoarThrows());
    }

    // Each boar has its own age clock. Weak identity keys retire its pose on unload
    // without comparing unrelated clocks or scanning the whole herd on every draw.
    private final Map<WildBoar,Ease> eases=new MapMaker().weakKeys().makeMap();

    public WildBoarRenderer(EntityRendererProvider.Context context) {
        super(context,new WildBoarModel(context.bakeLayer(LAYER)),new WildBoarModel(context.bakeLayer(PIGLET_LAYER)),.5F);
    }

    /** One boar's easing between poses: the pose it is in, the one it left and how far through the change it is. */
    static final class Ease {
        Pose pose=Pose.IDLE,from=Pose.IDLE;
        float blend=1F,last=Float.NaN;
        /** Advance to {@code target} at the clock {@code now} (ticks); a new target starts a new change from the pose it was in. */
        void step(Pose target,float now) {
            float dt=Float.isNaN(last)?EASE_TICKS:Math.max(0F,Math.min(now-last,EASE_TICKS));
            boolean first=Float.isNaN(last);
            last=now;
            if(first) {pose=target;from=target;blend=1F;return;}
            if(target!=pose) {from=pose;pose=target;blend=0F;}
            blend=Math.min(1F,blend+dt/EASE_TICKS);
        }
    }

    /** The pose of the contract, pure: the tell and the rush are CHARGE, the server's work decides the rest, and a boar in no work of its own is
     *  standing, walking, trotting or galloping by its walk speed. */
    public static Pose pose(WildBoar.Work work,boolean winding,float walkSpeed) {
        if(work==WildBoar.Work.CHARGE||winding) return Pose.CHARGE;
        switch(work) {
            case SWIM: return Pose.SWIM;
            case SLEEP: return Pose.SLEEP;
            case ROOT: return Pose.ROOT;
            case CHEW: return Pose.CHEW;
            case RUB: return Pose.RUB;
            case ALARM: return Pose.ALARM;
            default: break;
        }
        if(walkSpeed<STILL) return Pose.IDLE;
        return switch(WildBoarModel.gaitOf(walkSpeed)) {case 0->Pose.WALK;case 1->Pose.TROT;default->Pose.GALLOP;};
    }

    /** The whole mapping from the entity's contract to the render state's, pure (the easing is added by {@link #extractRenderState}). */
    public static void fill(WildBoarRenderState s,WildBoar.Work work,int tellSync,boolean male,float individual,float walkSpeed) {
        boolean winding=Tell.winding(tellSync);
        s.pose=pose(work,winding,walkSpeed);
        s.male=male;
        s.individual=individual;
        s.gait=WildBoarModel.gaitOf(walkSpeed);
        // The rush has no tell number left to show: the tell is 1 for the whole of it.
        s.tell=work==WildBoar.Work.CHARGE?1F:winding?Math.min(.999F,Tell.progress(tellSync,Tell.STANDARD)):0F;
    }

    public static Identifier textureOf(boolean baby,boolean male) {return baby?PIGLET:male?MALE:SOW;}

    @Override public Identifier getTextureLocation(WildBoarRenderState state) {return textureOf(state.isBaby,state.male);}
    @Override public WildBoarRenderState createRenderState() {return new WildBoarRenderState();}

    @Override public void extractRenderState(WildBoar boar,WildBoarRenderState state,float partialTicks) {
        super.extractRenderState(boar,state,partialTicks);
        fill(state,boar.work(),boar.tellSync(),boar.male(),boar.individual(),state.walkAnimationSpeed);
        var ease=eases.computeIfAbsent(boar,k->new Ease());
        ease.step(state.pose,state.ageInTicks);
        state.from=ease.from;state.blend=ease.blend;
    }
}
