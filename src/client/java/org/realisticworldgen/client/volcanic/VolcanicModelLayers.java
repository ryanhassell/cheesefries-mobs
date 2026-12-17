package org.realisticworldgen.client.volcanic;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.MeshTransformer;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.monster.skeleton.SkeletonModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.SkeletonRenderState;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** The model layers of the Smoldered and the Embered, for the 64 by 64 skins the art lane drew (VU-M3, user pick of
 *  2026-10-27, "the most texture for both").
 *
 *  Both mobs wear vanilla's own humanoid meshes. The only change is the art lane's player-style layout: the LEFT arm and
 *  the LEFT leg own a stretch of the sheet (left arm at 32,48, left leg at 16,48) and are not mirrored from the right
 *  limbs, so the left limbs carry magma of their own. Every other part, cube, pivot, size and dilation is vanilla's (the
 *  tests compare them cube by cube), so vanilla's animation and armor keep working unchanged:
 *  <ul>
 *  <li>{@link #SMOLDERED}: the husk's layer (the zombie mesh grown by 1.0625), 64 by 64, own left limbs;</li>
 *  <li>{@link #EMBERED}: the skeleton's layer, on a 64 by 64 sheet instead of 64 by 32, own left limbs.</li>
 *  </ul>
 *  The Smoldered baby needs no layer definition here: vanilla's baby zombie mesh (the husk baby's layer) already gives the
 *  baby's left arm (28,16) and left leg (0,16) their own, unmirrored UVs on a 64 by 64 sheet, which is the layout the art
 *  lane drew. It is baked from {@link ModelLayers#HUSK_BABY} and given the same bottom-face flip as the adult
 *  ({@link #bakeSmoldered}).
 *
 *  THE BOTTOM FACES. Vanilla's cube lays the bottom face's V from the back edge to the front edge (front edge at the lower
 *  row of the face's strip); the art lane's renderer ({@code rwlib.py _faces}) lays it from the front edge to the back edge.
 *  So in the zombie pose, where the arm's bottom (the hand end) faces forward, the Smoldered's hand ends, the head underside
 *  and the soles came out upside down against the picked sheet. {@link #flipBottomFaces} flips the V of every bottom face
 *  once, at bake time, so the picture on the skin is the artists'. Only the Smoldered's own skin meshes get it: armor models
 *  are baked from vanilla's layers and keep vanilla's armor art orientation. */
public final class VolcanicModelLayers {
    public static final ModelLayerLocation SMOLDERED=layer("smoldered");
    public static final ModelLayerLocation EMBERED=layer("embered");

    /** Vanilla's husk scale (the layers table scales the husk's mesh by this). */
    static final float HUSK_SCALE=1.0625F;

    private VolcanicModelLayers() {}

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,name),"main");
    }

    /** The husk's layer with the left arm at (32,48) and the left leg at (16,48), not mirrored. */
    public static LayerDefinition smolderedLayer() {
        MeshDefinition mesh=HumanoidModel.createMesh(CubeDeformation.NONE,0F);
        PartDefinition root=mesh.getRoot();
        root.addOrReplaceChild("left_arm",CubeListBuilder.create().texOffs(32,48).addBox(-1F,-2F,-2F,4F,12F,4F,CubeDeformation.NONE),
                PartPose.offset(5F,2F,0F));
        root.addOrReplaceChild("left_leg",CubeListBuilder.create().texOffs(16,48).addBox(-2F,0F,-2F,4F,12F,4F,CubeDeformation.NONE),
                PartPose.offset(1.9F,12F,0F));
        return LayerDefinition.create(mesh,64,64).apply(MeshTransformer.scaling(HUSK_SCALE));
    }

    /** The skeleton's layer on a 64 by 64 sheet, with the left arm at (32,48) and the left leg at (16,48), not mirrored. */
    public static LayerDefinition emberedLayer() {
        MeshDefinition mesh=HumanoidModel.createMesh(CubeDeformation.NONE,0F);
        PartDefinition root=mesh.getRoot();
        SkeletonMesh.limbs(root);
        root.addOrReplaceChild("left_arm",CubeListBuilder.create().texOffs(32,48).addBox(-1F,-2F,-1F,2F,12F,2F),
                PartPose.offset(5F,2F,0F));
        root.addOrReplaceChild("left_leg",CubeListBuilder.create().texOffs(16,48).addBox(-1F,0F,-1F,2F,12F,2F),
                PartPose.offset(2F,12F,0F));
        return LayerDefinition.create(mesh,64,64);
    }

    /** The Smoldered's skin model for {@code layer} ({@link #SMOLDERED}, or vanilla's husk baby layer): baked, with every bottom
     *  face's V flipped to the art lane's order. Each call bakes afresh (the entity model set bakes a new part tree per call),
     *  so the flip is applied once per part tree. */
    public static ModelPart bakeSmoldered(EntityRendererProvider.Context context,ModelLayerLocation layer) {
        return flipBottomFaces(context.bakeLayer(layer));
    }

    /** Flips the V of the bottom face of every cube under {@code root}, in place: the polygon whose four corners all sit at the
     *  cube's largest model y (model y runs down) gets each corner's v mirrored about the middle of the face's v span, so the
     *  front edge swaps rows with the back edge and nothing else about the cube changes. Call once per freshly baked tree; a
     *  second call undoes the first. Returns {@code root}. */
    public static ModelPart flipBottomFaces(ModelPart root) {
        root.visit(new PoseStack(),(pose,path,index,cube)->flipBottomFace(cube));
        return root;
    }

    private static void flipBottomFace(ModelPart.Cube cube) {
        float maxY=-Float.MAX_VALUE;
        for(var poly:cube.polygons) for(var v:poly.vertices()) maxY=Math.max(maxY,v.y());
        for(int i=0;i<cube.polygons.length;i++) {
            var poly=cube.polygons[i];
            var in=poly.vertices();
            float lo=Float.MAX_VALUE,hi=-Float.MAX_VALUE;
            boolean bottom=true;
            for(var v:in) {
                lo=Math.min(lo,v.v());hi=Math.max(hi,v.v());
                if(Math.abs(v.y()-maxY)>1e-6F) bottom=false;
            }
            if(!bottom) continue;
            var out=new ModelPart.Vertex[in.length];
            for(int k=0;k<in.length;k++) out[k]=new ModelPart.Vertex(in[k].x(),in[k].y(),in[k].z(),in[k].u(),lo+hi-in[k].v());
            cube.polygons[i]=new ModelPart.Polygon(out,poly.normal());
        }
    }

    /** A way into vanilla's protected skeleton limb builder, so the thin arms and legs stay vanilla's own code. */
    private static final class SkeletonMesh extends SkeletonModel<SkeletonRenderState> {
        private SkeletonMesh(ModelPart part) {super(part);}
        static void limbs(PartDefinition root) {createDefaultSkeletonMesh(root);}
    }
}
