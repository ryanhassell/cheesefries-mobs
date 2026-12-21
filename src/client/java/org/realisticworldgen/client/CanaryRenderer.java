package org.realisticworldgen.client;

import com.google.common.collect.MapMaker;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.bird.BirdFlight;
import org.realisticworldgen.fabric.fauna.Canary;

import java.util.Map;

/** PF-CAN-B. Draws a canary with the installed look A ({@link CanaryModel}) and its frozen skin {@code textures/entity/canary/canary.png}; a
 *  chick has its own rig and skin ({@code canary_young.png}) drawn at scale 1, as the badger cub is. It maps the entity's render contract
 *  (flight phase, song, peck, beg) onto {@link CanaryRenderState}, easing the aloft flag on the game clock so the model never snaps. */
public final class CanaryRenderer extends AgeableMobRenderer<Canary,CanaryRenderState,CanaryModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"canary"),"main");
    public static final ModelLayerLocation CHICK_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"canary"),"chick");
    public static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/canary/canary.png"),
            CHICK_TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/canary/canary_young.png");

    private static final class Eased {float time=-1,fly,duck;}
    // Weak identity keys keep poses with live birds without sweeping the flock on every draw.
    private final Map<Canary,Eased> eased=new MapMaker().weakKeys().makeMap();

    public CanaryRenderer(EntityRendererProvider.Context context) {
        super(context,new CanaryModel(context.bakeLayer(LAYER),false),new CanaryModel(context.bakeLayer(CHICK_LAYER),true),.1F);
    }
    public static Identifier texture(boolean chick) {return chick?CHICK_TEXTURE:TEXTURE;}
    @Override public Identifier getTextureLocation(CanaryRenderState state) {return texture(state.isBaby);}
    @Override public CanaryRenderState createRenderState() {return new CanaryRenderState();}

    private static float approach(float value,float target,float up,float down) {
        return target>value?Math.min(target,value+up):Math.max(target,value-down);
    }
    @Override public void extractRenderState(Canary entity,CanaryRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        float now=entity.level().getGameTime()+partialTicks;
        var e=eased.computeIfAbsent(entity,k->new Eased());
        float dt=e.time<0?100:Math.clamp(now-e.time,0,100);
        e.time=now;
        boolean aloft=entity.flightPhase()!=BirdFlight.Phase.GROUNDED;
        e.fly=dt>=100?(aloft?1:0):approach(e.fly,aloft?1:0,.20F*dt,.12F*dt);
        state.fly=e.fly;
        state.sing=entity.sing();
        state.peck=entity.peck(partialTicks);
        state.beg=entity.isBaby()&&entity.beg()?1:0;
        // Drop in four ticks, then unfold more cautiously.
        e.duck=approach(e.duck,entity.isBaby()&&entity.crouching()&&!aloft?1:0,.25F*dt,.1F*dt);
        state.duck=e.duck;
        state.individual=MobAnimations.individual(entity.getUUID());
    }
}
