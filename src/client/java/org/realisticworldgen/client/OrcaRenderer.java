package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.Orca;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** A calf follows the vanilla baby scale. The rig carries the adult's authored size. */
public final class OrcaRenderer extends MobRenderer<Orca,OrcaRenderState,OrcaModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"orca"),"main");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/orca.png");

    public OrcaRenderer(EntityRendererProvider.Context context) {
        super(context,new OrcaModel(context.bakeLayer(LAYER)),1.1F);
    }
    @Override public Identifier getTextureLocation(OrcaRenderState state) {return TEXTURE;}
    // The 8-block body can cross the edge of the camera while the collision box is out of view.
    static AABB visibleBounds(double x,double y,double z) {return visibleBounds(x,y,z,1);}
    static AABB visibleBounds(double x,double y,double z,float size) {
        // On a shallow plunge the nose clears the bed and the stock rises above seven blocks.
        double radius=5.25*size;
        return new AABB(x-radius,y-4.5*size,z-radius,x+radius,y+8*size,z+radius);
    }

    @Override protected AABB getBoundingBoxForCulling(Orca orca,float partialTicks) {
        return super.getBoundingBoxForCulling(orca,partialTicks)
                .minmax(visibleBounds(orca.getX(),orca.getY(),orca.getZ(),orca.getScale()*orca.getAgeScale()));
    }

    // The deepest part of a dive can reach almost three blocks below the box.
    // Sample the loaded column under the pivot, including partial-height floors.
    private static float floorDistance(Orca orca,double x,double y,double z) {
        var level=orca.level();
        var pos=new BlockPos.MutableBlockPos().set(x,y,z);
        int reach=(int)Math.ceil(4*orca.getScale()*orca.getAgeScale());
        for(int i=0;i<=reach;i++,pos.move(Direction.DOWN)) {
            var shape=level.getBlockState(pos).getCollisionShape(level,pos);
            if(!shape.isEmpty()) return (float)Math.max(0,y-pos.getY()-shape.max(Direction.Axis.Y));
        }
        return Float.POSITIVE_INFINITY;
    }

    @Override public OrcaRenderState createRenderState() {return new OrcaRenderState();}
    @Override public void extractRenderState(Orca entity,OrcaRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.work=entity.working();
        state.phase=entity.phase();
        state.floorDistance=floorDistance(entity,state.x,state.y,state.z);
        state.up=net.minecraft.util.Mth.lerp(partialTicks,entity.upO,entity.up);
        state.pass=state.work==Orca.Work.PASS?1F:0F;
        state.press=net.minecraft.util.Mth.lerp(partialTicks,entity.pressO,entity.press);
        state.dash=net.minecraft.util.Mth.lerp(partialTicks,entity.dashO,entity.dash);
        state.plunge=net.minecraft.util.Mth.lerp(partialTicks,entity.plungeO,entity.plunge);
        state.ball=net.minecraft.util.Mth.lerp(partialTicks,entity.ballO,entity.ball);
        state.stroke=entity.motion.stroke(partialTicks);
        state.effort=entity.motion.effort(partialTicks);
        state.turn=entity.motion.turn(partialTicks);
        state.pitch=entity.motion.pitch(partialTicks);
        state.individual=MobAnimations.individual(entity.getUUID());
    }
}
