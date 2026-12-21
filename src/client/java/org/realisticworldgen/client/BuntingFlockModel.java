package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.BirdFlock;

/** SMALL FAUNA 2 (SF2-54). THE SNOW BUNTING FLOCK: {@link BirdFlock#COUNT_MAX} members, each the picked look A ({@link BuntingMember}, four parts),
 *  replacing the temporary cube-and-quads {@link FlockModel} for this species. Where every member sits is still {@link FlockDraw}; the plumage
 *  (winter or breeding) is the skin the renderer binds, never a model change. */
public final class BuntingFlockModel extends EntityModel<FlockRenderState> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"bunting_flock"),"main");
    public static final int MEMBERS=BirdFlock.COUNT_MAX;
    static final float BANK_SIGN=-1F,LOOK_AHEAD=3F;

    private final ModelPart[] groups=new ModelPart[MEMBERS];
    private final BuntingMember.Rig[] rigs=new BuntingMember.Rig[MEMBERS];
    private final float[] out=new float[FlockDraw.SIZE],ahead=new float[FlockDraw.SIZE];

    public BuntingFlockModel(ModelPart root) {
        super(root);
        for(int i=0;i<MEMBERS;i++) {
            groups[i]=root.getChild("m"+i);
            rigs[i]=new BuntingMember.Rig(groups[i].getChild("body"));
        }
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        for(int i=0;i<MEMBERS;i++) {
            var group=root.addOrReplaceChild("m"+i,CubeListBuilder.create(),PartPose.ZERO);
            BuntingMember.build(group,BuntingMember.FLOCK_Y);
        }
        return LayerDefinition.create(mesh,BuntingMember.TEX_W,BuntingMember.TEX_H);
    }

    static float memberTurn(FlockRenderState state,int i,float[] out,float[] ahead) {
        // Only the full flight branch of BuntingMember.memberPose uses bank, never a hop or twitch.
        if(out[FlockDraw.FLY]<=.99F)return 0F;
        FlockDraw.place(state.mode,state.seed,i,state.ageInTicks+LOOK_AHEAD,state.fx,state.fz,state.speed,state.turn,state.patchSide,state.face,ahead);
        FlockDraw.toModel(ahead);
        return SwiftletFlockModel.turn(ahead[FlockDraw.YAW]-out[FlockDraw.YAW])*BANK_SIGN;
    }

    @Override public void setupAnim(FlockRenderState state) {
        super.setupAnim(state);
        int shown=FlockDraw.members(state.count,state.distanceToCameraSq);
        for(int i=0;i<MEMBERS;i++) {
            groups[i].visible=i<shown;
            if(i>=shown) continue;
            FlockDraw.place(state.mode,state.seed,i,state.ageInTicks,state.fx,state.fz,state.speed,state.turn,state.patchSide,state.face,out);
            FlockDraw.toModel(out);
            float dyaw=memberTurn(state,i,out,ahead);
            float offset=FlockDraw.flapPhase(state.seed,i)/Mth.TWO_PI;
            rigs[i].apply(BuntingMember.memberPose(state.mode,out,dyaw,state.ageInTicks,offset,offset));
            // a bunting stands with its feet on the ground: the group is its feet, the chest rides 2.5 units above them
            var g=groups[i];
            g.x=out[FlockDraw.X]*16F;g.y=24F-out[FlockDraw.Y]*16F;g.z=out[FlockDraw.Z]*16F;g.yRot=out[FlockDraw.YAW];
            g.xRot=0;g.zRot=0;
        }
    }
}
