package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.CaveWoodrat;
import org.realisticworldgen.fabric.fauna.CaveWoodratContent;
import org.realisticworldgen.fabric.fauna.CaveWoodratVariant;

public final class CaveWoodratRenderer extends MobRenderer<CaveWoodrat,CaveWoodratRenderState,CaveWoodratModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"cave_woodrat"),"main");
    /** The skin of a variant (its synced ordinal; out of range is the first, as the entity's own {@code byId} does). */
    public static Identifier texture(int variant) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,
                "textures/entity/cave_woodrat/"+CaveWoodratVariant.byId(variant).file()+".png");
    }
    static final float SHADOW=.18F;

    public CaveWoodratRenderer(EntityRendererProvider.Context context) {
        super(context,new CaveWoodratModel(context.bakeLayer(LAYER)),SHADOW);
    }

    /** Called once from {@link PlanetClient}. */
    public static void register() {
        ModelLayerRegistry.registerModelLayer(LAYER,CaveWoodratModel::createBodyLayer);
        EntityRenderers.register(ENTITY_RENDERER,CaveWoodratContent.CAVE_WOODRAT,CaveWoodratRenderer::new);
    }

    /** The whole mapping from the animal's contract to the model's state, pure. */
    public static void fill(CaveWoodratRenderState s,float alert,float carry,float drum,float individual,int variant) {
        s.variant=variant;
        s.alert=Math.clamp(alert,0,1);
        s.carry=Math.clamp(carry,0,1);
        s.drumPhase=drum;
        s.individual=individual;
    }

    @Override public Identifier getTextureLocation(CaveWoodratRenderState state) {return texture(state.variant);}
    @Override public CaveWoodratRenderState createRenderState() {return new CaveWoodratRenderState();}
    @Override protected AABB getBoundingBoxForCulling(CaveWoodrat rat,float partial) {
        var bounds=super.getBoundingBoxForCulling(rat,partial);
        var floor=rat.middenFloor();
        return floor==null?bounds:bounds.minmax(new AABB(floor.above()));
    }
    @Override public void submit(CaveWoodratRenderState state,PoseStack pose,SubmitNodeCollector nodes,CameraRenderState camera) {
        super.submit(state,pose,nodes,camera);
        if(state.pile!=null&&!state.isInvisible)state.pile.submit(state,pose,nodes);
    }
    @Override public void extractRenderState(CaveWoodrat entity,CaveWoodratRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.pile=WoodratPile.at(entity);
        // The drum loops 0..1: lerp across the wrap would sweep the whole loop backwards, so take the later value on a wrap.
        float drum=entity.drum<entity.drumO?entity.drum:Mth.lerp(partialTicks,entity.drumO,entity.drum);
        fill(state,Mth.lerp(partialTicks,entity.alertO,entity.alert),Mth.lerp(partialTicks,entity.carryO,entity.carry),drum,
                entity.individual(),entity.variant().ordinal());
        state.denTap=entity.denTapTicks(partialTicks);
    }
}
