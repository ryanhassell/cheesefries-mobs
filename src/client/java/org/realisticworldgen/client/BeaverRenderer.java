package org.realisticworldgen.client;

import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.Beaver;
import org.realisticworldgen.fabric.BeaverMeal;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.RareCoat;

public final class BeaverRenderer extends MobRenderer<Beaver,BeaverRenderState,BeaverModel> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"beaver");
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(ID,"main");
    static final Identifier TEXTURE=ID.withPath("textures/entity/beaver.png");
    static final Identifier PIEBALD=ID.withPath("textures/entity/beaver_piebald.png");

    public BeaverRenderer(EntityRendererProvider.Context context) {
        super(context,new BeaverModel(context.bakeLayer(LAYER)),.45F);
        // A short length of the game's oak log. Align the grain across the jaws.
        addLayer(new HeldMeat.Layer<>(this,BeaverModel::woodGrip,new HeldMeat.Mouth(0,2,-3.85F,1F,pose->{
            pose.rotateDegrees(Axis.ZP,90);
            pose.scale(.31F,1.55F,.31F);
        })));
    }
    @Override public void scale(BeaverRenderState state,com.mojang.blaze3d.vertex.PoseStack pose) {
        super.scale(state,pose);
        if(state.isBaby)pose.scale(state.ageScale,state.ageScale,state.ageScale);
    }
    @Override public Identifier getTextureLocation(BeaverRenderState state) {return state.piebald?PIEBALD:TEXTURE;}
    @Override public BeaverRenderState createRenderState() {return new BeaverRenderState();}
    @Override protected AABB getBoundingBoxForCulling(Beaver beaver,float partial) {
        return super.getBoundingBoxForCulling(beaver,partial).inflate(.92,.68,.92);
    }
    @Override public void extractRenderState(Beaver entity,BeaverRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.doing=entity.doing();
        state.phase=entity.phase();
        state.work=Mth.lerp(partialTicks,entity.workO,entity.work);
        state.haul=Mth.lerp(partialTicks,entity.haulO,entity.haul);
        state.slap=Mth.lerp(partialTicks,entity.slapO,entity.slap);
        state.swim=entity.isInWater()?1:0;
        state.stroke=entity.stroke(partialTicks);
        state.bank=entity.bank(partialTicks);
        state.meal=entity.mealTime(partialTicks);
        if(state.sharingTime()>=0)state.bodyRot=Mth.rotLerp(BeaverMeal.reach(state.meal),state.bodyRot,entity.mealYaw());
        state.individual=(entity.getUUID().getMostSignificantBits()>>>40)/(float)(1<<24);
        state.piebald=RareCoat.present(entity.getUUID());
        ItemStackRenderState wood=null;
        if(state.haul>.35F||state.twig()) {
            wood=new ItemStackRenderState();
            Minecraft.getInstance().getItemModelResolver().updateForLiving(wood,Items.OAK_LOG.getDefaultInstance(),
                    ItemDisplayContext.FIXED,entity);
        }
        ((FabricRenderState)state).setData(HeldMeat.KEY,wood);
    }
}
