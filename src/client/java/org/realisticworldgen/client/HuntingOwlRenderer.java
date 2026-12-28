package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.bird.BirdFlight;
import org.realisticworldgen.fabric.fauna.HuntingOwl;
import org.realisticworldgen.fabric.fauna.HuntingOwls;
import org.realisticworldgen.fabric.fauna.WildCompanions;

public final class HuntingOwlRenderer extends MobRenderer<HuntingOwl,HuntingOwlModel.State,HuntingOwlModel> {
    private final Identifier skin;
    private final float size;

    private HuntingOwlRenderer(EntityRendererProvider.Context context,ModelLayerLocation layer,boolean snowy,String name) {
        super(context,new HuntingOwlModel(context.bakeLayer(layer),snowy),snowy?.32F:.24F);
        skin=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/"+name+".png");
        size=snowy?1.21F:1;
    }

    static void register() {
        bind("barn_owl",false);
        bind("snowy_owl",true);
    }
    private static void bind(String name,boolean snowy) {
        var layer=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,name),"main");
        ModelLayerRegistry.registerModelLayer(layer,snowy?HuntingOwlModel::snowy:HuntingOwlModel::barn);
        EntityRenderers.register(ENTITY_RENDERER,snowy?HuntingOwls.SNOWY:HuntingOwls.BARN,
                context->new HuntingOwlRenderer(context,layer,snowy,name));
    }
    @Override public Identifier getTextureLocation(HuntingOwlModel.State state) {return skin;}
    @Override public HuntingOwlModel.State createRenderState() {return new HuntingOwlModel.State();}
    @Override public boolean shouldRender(HuntingOwl entity,net.minecraft.client.renderer.culling.Frustum frustum,
                                          double x,double y,double z,float partial) {
        return !CompanionMotion.hidden(entity)&&super.shouldRender(entity,frustum,x,y,z,partial);
    }
    @Override protected float getShadowRadius(HuntingOwlModel.State state) {
        return state.carried?0:super.getShadowRadius(state);
    }
    @Override public void extractRenderState(HuntingOwl owl,HuntingOwlModel.State s,float partial) {
        super.extractRenderState(owl,s,partial);
        s.launch=owl.motion.launch(partial);
        s.land=owl.motion.land(partial);
        s.fly=BurrowingOwlRenderer.flyBlend(owl.flightPhase()!=BirdFlight.Phase.GROUNDED,s.launch,s.land);
        s.individual=MobAnimations.individual(owl.getUUID());
        s.listening=owl.listening(partial);
        s.heardYaw=owl.heardYaw();
        boolean settled=owl.onGround()&&!owl.isPassenger()&&!owl.isInWater()&&!owl.isOnFire()&&owl.hurtTime==0;
        s.treat=settled?WildCompanions.treat(owl,partial):0;
        s.rest=settled?WildCompanions.rest(owl,partial):0;
        s.act=owl.perchAct();
        s.progress=s.act.ticks==0?0:Math.clamp((owl.actTicks()+partial)/s.act.ticks,0,1);
        s.carried=CompanionMotion.seat(owl,s,partial);
        if(s.carried) {
            s.launch=s.land=s.fly=s.listening=s.treat=s.progress=0;
            s.act=org.realisticworldgen.fabric.fauna.PerchBird.Act.NONE;
            // A perched owl balances upright and looks around instead of tucking into a sleep pose.
            s.rest=.12F;
            s.scale*=owl.snowy()?.64F:.72F;
        }
    }
    @Override protected void scale(HuntingOwlModel.State state,PoseStack pose) {
        super.scale(state,pose);
        float scale=size*(state.isBaby?state.ageScale:1);
        pose.scale(scale,scale,scale);
    }
}
