package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.ModelShapes;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.BirdFlock;

/** SMALL FAUNA 2 (SF2-4). The TEMPORARY flock model (design 2.2: "flocks: tinted cubes per member"): {@link BirdFlock#COUNT_MAX} members,
 *  each ONE tinted cube for the body and two pairs of flapping quads for the wings (a dark pair and a white pair; the white pair shows on a
 *  turn, a whole-skin swap with no blend). It is the stand-in until a species' picked look is installed; the species cards (swiftlet,
 *  bunting) replace the member, never the layout: where every member sits is {@link FlockDraw}. One 16 x 16 sheet. */
public final class FlockModel extends EntityModel<FlockRenderState> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"bird_flock"),"main");
    public static final int MEMBERS=BirdFlock.COUNT_MAX;

    private static final class Member {
        final ModelPart group,body,wingR,wingL,flashR,flashL;
        Member(ModelPart root,int i) {
            group=root.getChild("m"+i);
            body=group.getChild("body");
            wingR=body.getChild("wingR");wingL=body.getChild("wingL");
            flashR=body.getChild("flashR");flashL=body.getChild("flashL");
        }
    }
    private final Member[] members=new Member[MEMBERS];

    public FlockModel(ModelPart root) {
        super(root);
        for(int i=0;i<MEMBERS;i++) members[i]=new Member(root,i);
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        for(int i=0;i<MEMBERS;i++) {
            var group=root.addOrReplaceChild("m"+i,CubeListBuilder.create(),PartPose.ZERO);
            // a 2 x 2 x 4 cube: the body, the head being its front end
            var body=group.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-1,-1,-2,2,2,4),PartPose.ZERO);
            // wings: 4 x 3 quads hinged on the body's sides (the bird's right is -x)
            body.addOrReplaceChild("wingR",ModelShapes.plane(0,8,ModelShapes.Axis.Y,-4,0,-1.5F,4,3),PartPose.offset(-1,-.5F,0));
            body.addOrReplaceChild("wingL",ModelShapes.plane(0,8,ModelShapes.Axis.Y,0,0,-1.5F,4,3),PartPose.offset(1,-.5F,0));
            body.addOrReplaceChild("flashR",ModelShapes.plane(0,11,ModelShapes.Axis.Y,-4,0,-1.5F,4,3),PartPose.offset(-1,-.5F,0));
            body.addOrReplaceChild("flashL",ModelShapes.plane(0,11,ModelShapes.Axis.Y,0,0,-1.5F,4,3),PartPose.offset(1,-.5F,0));
        }
        return LayerDefinition.create(mesh,16,16);
    }

    @Override public void setupAnim(FlockRenderState state) {
        super.setupAnim(state);
        int shown=FlockDraw.members(state.count,state.distanceToCameraSq);
        var out=new float[FlockDraw.SIZE];
        for(int i=0;i<MEMBERS;i++) {
            members[i].group.visible=i<shown;
            if(i>=shown) continue;
            FlockDraw.place(state.mode,state.seed,i,state.ageInTicks,state.fx,state.fz,state.speed,state.turn,state.patchSide,state.face,out);
            FlockDraw.toModel(out); // place is in the world frame; the renderer draws the model with no body yaw
            pose(members[i],i,state,out);
        }
    }
    private static void pose(Member m,int i,FlockRenderState state,float[] out) {
        m.group.x=out[FlockDraw.X]*16F;
        m.group.y=24F-out[FlockDraw.Y]*16F;
        m.group.z=out[FlockDraw.Z]*16F;
        m.group.yRot=out[FlockDraw.YAW];
        boolean cling=out[FlockDraw.CLING]>.5F;
        // clinging: belly to the surface (upside down on a ceiling, head up on a wall)
        m.group.zRot=cling&&state.face==Direction.UP?Mth.PI:0F;
        m.group.xRot=cling&&state.face.getAxis()!=Direction.Axis.Y?-1.2F:0F;
        m.body.xRot=.9F*out[FlockDraw.PECK];
        float flap=Mth.sin(state.ageInTicks*(.85F+.1F*(i%3))+FlockDraw.flapPhase(state.seed,i))*.9F*out[FlockDraw.FLY];
        boolean white=out[FlockDraw.FLASH]>.5F;
        m.wingR.visible=!white;m.wingL.visible=!white;m.flashR.visible=white;m.flashL.visible=white;
        m.wingR.zRot=flap;m.flashR.zRot=flap;m.wingL.zRot=-flap;m.flashL.zRot=-flap;
    }
}
