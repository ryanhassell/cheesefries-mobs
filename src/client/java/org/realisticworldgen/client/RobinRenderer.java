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
import org.realisticworldgen.fabric.fauna.PerchBird;
import org.realisticworldgen.fabric.fauna.Robin;

import java.util.HashMap;
import java.util.Map;

/** SF2-50. Draws a robin with {@link RobinModel} (built on the woodpecker's) and its authored skin. It maps the entity's render
 *  contract ({@code flightPhase}, {@code motion}, {@code cock}, {@code pull}, {@code sing}, {@code peck}, {@code perchAct},
 *  {@code crouching}, {@code beg}, {@code isBaby}) onto {@link RobinRenderState}, and eases the few things the server only
 *  sends as steps (aloft or not, sitting, the held pull) on the game clock, so the model never snaps between poses. */
public final class RobinRenderer extends MobRenderer<Robin,RobinRenderState,RobinModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"robin"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/robin/robin.png");

    /** What one bird's eased channels are, and when they were last moved (the level's game time). */
    private static final class Eased {float time=-1,fly,crouch,pulling;}
    private final Map<Integer,Eased> eased=new HashMap<>();

    public RobinRenderer(EntityRendererProvider.Context context) {
        super(context,new RobinModel(context.bakeLayer(LAYER)),.15F);
    }
    @Override public Identifier getTextureLocation(RobinRenderState state) {return TEXTURE;}
    @Override public RobinRenderState createRenderState() {return new RobinRenderState();}

    private static float approach(float value,float target,float up,float down) {
        return target>value?Math.min(target,value+up):Math.max(target,value-down);
    }

    @Override public void extractRenderState(Robin entity,RobinRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        float now=entity.level().getGameTime()+partialTicks;
        var e=eased.computeIfAbsent(entity.getId(),k->new Eased());
        float dt=e.time<0?100:Mth.clamp(now-e.time,0,100);
        e.time=now;
        boolean aloft=entity.flightPhase()!=BirdFlight.Phase.GROUNDED;
        float launch=entity.motion.launch(partialTicks);
        e.fly=dt>=100?(aloft?1:0):approach(e.fly,aloft?1:0,.20F*dt,.12F*dt);
        e.crouch=dt>=100?(entity.crouching()?1:0):approach(e.crouch,entity.crouching()?1:0,.16F*dt,.10F*dt);
        state.carrying=entity.carryingFood();
        e.pulling=aloft?0:approach(e.pulling,!state.carrying&&entity.pull()>.02F?1:0,.5F*dt,state.carrying?.20F*dt:.06F*dt);
        if(eased.size()>192) eased.values().removeIf(v->now-v.time>400);
        state.fly=Math.max(e.fly,launch>0&&launch<1?launch:0);
        state.launch=launch;
        state.land=entity.motion.land(partialTicks);
        state.climb=entity.motion.climb(partialTicks);
        state.cock=entity.cock();
        state.pull=entity.pull();
        state.pulling=e.pulling;
        state.sing=Math.max(entity.sing(),0F);
        state.peck=entity.peck(partialTicks);
        // The routine acts, each a bout: 0 to 1 to 0 over the act's own length.
        var act=entity.perchAct();
        float bout=act==PerchBird.Act.NONE?0:Mth.sin(Mth.PI*Mth.clamp(entity.actTicks()/(float)Math.max(1,act.ticks),0,1));
        state.preen=act==PerchBird.Act.PREEN?bout:0;
        state.drink=act==PerchBird.Act.DRINK?bout:0;
        state.stretch=act==PerchBird.Act.STRETCH?bout:0;
        if(act==PerchBird.Act.PECK) state.peck=Math.max(state.peck,bout);
        state.crouch=e.crouch;
        state.chick=entity.isBaby()?1:0;
        state.beg=entity.isBaby()&&entity.beg()?1:0;
        state.individual=MobAnimations.individual(entity.getUUID());
    }

    /** BN-12. A chick is drawn at the BABY SCALE the game gives every young mob (half): the model already draws a chick's
     *  proportions (the head scaled up, the wings short); without this a hatchling stood as tall as its parent. The origin is the
     *  bird's feet, so a small chick still stands on the ground. */
    @Override protected void scale(RobinRenderState state,PoseStack poseStack) {
        super.scale(state,poseStack);
        if(state.isBaby) poseStack.scale(state.ageScale,state.ageScale,state.ageScale);
    }
    @Override protected float getShadowRadius(RobinRenderState state) {
        return super.getShadowRadius(state)*(state.isBaby?state.ageScale:1F);
    }
}
