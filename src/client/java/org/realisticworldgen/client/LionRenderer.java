package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Lion;
import org.realisticworldgen.fabric.fauna.LionContent;

public final class LionRenderer extends MobRenderer<Lion,LionRenderState,LionModel> {
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}
    private static final ModelLayerLocation FEMALE=new ModelLayerLocation(id("lion"),"main"),
            MALE=new ModelLayerLocation(id("lion"),"male"),CUB=new ModelLayerLocation(id("lion"),"cub");
    private static final Identifier LIONESS=id("textures/entity/lion/lion.png"),MANED=id("textures/entity/lion/lion_male.png"),
            YOUNG=id("textures/entity/lion/lion_young.png");
    private final LionModel female,male,cub;
    public LionRenderer(EntityRendererProvider.Context context) {
        super(context,new LionModel(context.bakeLayer(FEMALE),false),.55F);
        female=model;
        male=new LionModel(context.bakeLayer(MALE),false);
        cub=new LionModel(context.bakeLayer(CUB),true);
    }
    public static Identifier skin(boolean baby,boolean male) {return baby?YOUNG:male?MANED:LIONESS;}
    @Override public Identifier getTextureLocation(LionRenderState state) {return skin(state.isBaby,state.male);}
    @Override public LionRenderState createRenderState() {return new LionRenderState();}
    @Override public void extractRenderState(Lion cat,LionRenderState state,float partialTick) {
        super.extractRenderState(cat,state,partialTick);
        state.male=cat.male();
        state.pose=LionRenderState.Pose.valueOf(cat.work().name());
        float t=(cat.poseTicks()+partialTick)/state.pose.ticks;
        state.phase=switch(state.pose) {
            case POUNCE,ROAR,SWIPE,DRINK -> Math.min(1,t);
            default -> t%1;
        };
    }
    @Override public void submit(LionRenderState state,PoseStack pose,SubmitNodeCollector collector,CameraRenderState camera) {
        model=state.isBaby?cub:state.male?male:female;
        super.submit(state,pose,collector,camera);
    }
    public static void register() {
        ModelLayerRegistry.registerModelLayer(FEMALE,LionModel::lioness);
        ModelLayerRegistry.registerModelLayer(MALE,LionModel::male);
        ModelLayerRegistry.registerModelLayer(CUB,LionModel::cub);
        EntityRenderers.register(ENTITY_RENDERER,LionContent.LION,LionRenderer::new);
    }
}
