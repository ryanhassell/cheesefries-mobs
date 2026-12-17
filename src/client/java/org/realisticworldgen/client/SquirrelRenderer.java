package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.Squirrel;

/** R306. Draws a squirrel with its model ({@link SquirrelModel}) and its authored skin. */
public final class SquirrelRenderer extends MobRenderer<Squirrel,SquirrelRenderState,SquirrelModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"squirrel"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/squirrel.png");

    public SquirrelRenderer(EntityRendererProvider.Context context) {
        super(context,new SquirrelModel(context.bakeLayer(LAYER)),.22F);
    }
    @Override public Identifier getTextureLocation(SquirrelRenderState state) {return TEXTURE;}
    @Override public SquirrelRenderState createRenderState() {return new SquirrelRenderState();}
    @Override public void extractRenderState(Squirrel entity,SquirrelRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.bark=Mth.lerp(partialTicks,entity.barkO,entity.bark);
        state.headDown=Mth.lerp(partialTicks,entity.headDownO,entity.headDown);
        state.sit=Mth.lerp(partialTicks,entity.sitO,entity.sit);
        state.flick=Mth.lerp(partialTicks,entity.flickO,entity.flick);
        state.leap=Mth.lerp(partialTicks,entity.leapO,entity.leap);
        state.leaping=entity.working()==Squirrel.Work.LEAP?1:0;
        state.dig=Mth.lerp(partialTicks,entity.digO,entity.dig);
        state.chew=Mth.lerp(partialTicks,entity.chewO,entity.chew);
        state.den=Mth.lerp(partialTicks,entity.denO,entity.denning);
        state.scold=Mth.lerp(partialTicks,entity.scoldO,entity.scold);
        state.climb=entity.working()==Squirrel.Work.CLIMB?1:0;
        var carried=entity.carrying();
        state.carry=carried==null?0:carried==org.realisticworldgen.fabric.wood.Wood.Nut.ACORN?1:2;
        state.individual=MobAnimations.individual(entity.getUUID());
        if(state.bark>.5F||state.den>.5F) state.shadowRadius=0;
    }
}
