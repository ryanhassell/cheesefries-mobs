package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.YetiCrabCluster;

/** SMALL FAUNA 2.24 (SF2-30). Draws a yeti crab cluster with the picked look C ({@link YetiCrabClusterModel}, installed by the program-3 install run): one entity, one model of up
 *  to five crabs clinging to the face the entity is on, none drawn beyond the cull distance ({@link SwarmDraw}). The entity's body yaw
 *  is its face (the wall is the way the model's front points), so the whole picture is turned to the chimney. */
public final class YetiCrabClusterRenderer extends MobRenderer<YetiCrabCluster,YetiCrabClusterRenderState,YetiCrabClusterModel> {
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/yeti_crab/yeti_crab.png");
    static final float SHADOW=0F;
    /** The drawn cluster (the ring of crabs, their arms and fringes) is about {@link #DRAWN_WIDTH} blocks across the wall and
     *  {@link #DRAWN_HEIGHT} up it, centred on the middle of the hitbox, while the hitbox is only {@link YetiCrabCluster#WIDTH} square:
     *  culling by the hitbox dropped crabs at the screen's edges. */
    static final double DRAWN_WIDTH=4.2,DRAWN_HEIGHT=5.2,MARGIN=.25;
    /** How far the model stands off the entity's centre toward its wall, in blocks (the crab groups' z offset). */
    static final double WALL_REACH=(YetiCrabClusterModel.WALL_Z+24F+YetiCrabClusterModel.OFF_WALL)/16D;
    /** How far a crab that lets go falls below the cluster while it is still drawn, in blocks. */
    static final double FALL_REACH=YetiCrabClusterModel.FALL/16D;

    public YetiCrabClusterRenderer(EntityRendererProvider.Context context) {
        super(context,new YetiCrabClusterModel(context.bakeLayer(YetiCrabClusterModel.LAYER)),SHADOW);
    }

    /** The whole mapping from the animal's contract to the model's state, pure: {@code dropAge} in ticks (negative: no drop). */
    public static void fill(YetiCrabClusterRenderState state,int count,int seed,float faceYaw,int dropIndex,float dropAge) {
        state.count=count;state.seed=seed;
        state.bodyRot=faceYaw;state.yRot=0F;state.xRot=0F;
        state.dropIndex=dropAge<0F?-1:dropIndex;
        state.drop=dropAge<0F?-1F:Math.min(1F,dropAge/YetiCrabCluster.DROP_TICKS);
    }
    /** The culling box, pure: the drawn ring wherever the wall is (the face may be any horizontal side, so the box is square
     *  around the centre and reaches the wall offset each way), down to a falling crab; the gameplay hitbox is unchanged.
     *  {@code x,y,z} is the entity's position (its feet). */
    public static AABB cullingBox(double x,double y,double z) {
        double half=DRAWN_WIDTH/2+Math.abs(WALL_REACH)+MARGIN,up=DRAWN_HEIGHT/2+MARGIN,mid=y+YetiCrabCluster.HEIGHT/2D;
        return new AABB(x-half,Math.min(y,mid-up-FALL_REACH),z-half,x+half,Math.max(y+YetiCrabCluster.HEIGHT,mid+up),z+half);
    }
    @Override protected AABB getBoundingBoxForCulling(YetiCrabCluster entity,float partialTicks) {
        return cullingBox(entity.getX(),entity.getY(),entity.getZ()).minmax(super.getBoundingBoxForCulling(entity,partialTicks));
    }
    // Skip only the empty model. Vanilla still handles names, leashes and shadows.
    @Override protected RenderType getRenderType(YetiCrabClusterRenderState state,boolean visible,boolean translucent,boolean glowing) {
        if(SwarmDraw.members(state.count,state.distanceToCameraSq,YetiCrabClusterModel.MEMBERS)==0) return null;
        return super.getRenderType(state,visible,translucent,glowing);
    }
    @Override public Identifier getTextureLocation(YetiCrabClusterRenderState state) {return TEXTURE;}
    @Override public YetiCrabClusterRenderState createRenderState() {return new YetiCrabClusterRenderState();}
    @Override public void extractRenderState(YetiCrabCluster entity,YetiCrabClusterRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        fill(state,entity.swarmCount(),entity.swarmSeed(),entity.face().toYRot(),entity.dropIndex(),entity.dropAge(partialTicks));
        state.negativeX=entity.current(0,partialTicks);
        state.middle=entity.current(1,partialTicks);
        state.positiveX=entity.current(2,partialTicks);
    }
}
