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
import org.realisticworldgen.client.mob.ModelShapes;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.SmallFaunaBudget;

/** SMALL FAUNA 2.15 (SF-26). The SHRIMP SWARM, the picked look A (second edition): ONE model of {@link SmallFaunaBudget#SWARM_MEMBERS}
 *  shrimp, each of five boxed parts and still tiny (four units long, five tall with the curl):
 *
 *  <pre>
 *   body      one 1 x 3 x 4 box whose two sides are a drawn shrimp: a rostrum spike at the front, the carapace with its painted eye, the
 *             back with a dark band at the joint, and two stubs of walking legs under the belly (alpha cuts)
 *   tail      a pivot hinged at the top of the body's rear; its abdomen is one 1 x 4 x 1 box (two of them on the same hinge: the plain
 *             one and the one that carries eggs, 30 in 100 shrimp), which drops BELOW the belly and hooks FORWARD under it
 *   fan       a 3 x 2 plane at the tail's foot, cut to a fan (telson and uropods), tucked forward under the belly; it opens on a flick
 *   feelers   two 1 x 5 ribbons, banked so they show from the side and from above: the long antennae, splayed forward
 *  </pre>
 *  The skin is SOLID pale tones with a few darker bands at the segment joints and no half alpha (the swarm renders cutout). It is
 *  16 x 32: the lower half holds only the egg-carrying abdomen.
 *
 *  Which members are drawn is {@link SwarmDraw#members} (the cap and the cull); where each one sits and how it moves is
 *  {@link ShrimpSwarmLayout}, a pure function of (seed, i, K, tick, ticks since the scare). Every pose the entity sets is answered: the
 *  drift, the pick at the bed, the scatter's flicks, the spread and the regather. */
public final class ShrimpSwarmModel extends EntityModel<ShrimpSwarmRenderState> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"shrimp_swarm"),"main");
    public static final int MEMBERS=SmallFaunaBudget.SWARM_MEMBERS;
    static final int TEXTURE_W=16,TEXTURE_H=32;

    /** One shrimp's parts. */
    private static final class Member {
        final ModelPart group,body,tail,plain,eggs,fan,feelerR,feelerL;
        Member(ModelPart root,int i) {
            group=root.getChild("m"+i);
            body=group.getChild("body");
            tail=body.getChild("tail");
            plain=tail.getChild("plain");
            eggs=tail.getChild("eggs");
            fan=tail.getChild("fan");
            feelerR=body.getChild("feelerR");
            feelerL=body.getChild("feelerL");
        }
    }
    private final Member[] members=new Member[MEMBERS];

    public ShrimpSwarmModel(ModelPart root) {
        super(root);
        for(int i=0;i<MEMBERS;i++) members[i]=new Member(root,i);
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        for(int i=0;i<MEMBERS;i++) {
            var group=root.addOrReplaceChild("m"+i,CubeListBuilder.create(),PartPose.ZERO);
            // the sprite box: z -2 to 2, y -1.5 to 1.5 about a pivot 20.5 up from the sole (the stubs of legs end at 22, the tail foot at 23.8)
            var body=group.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-.5F,-1.5F,-2,1,3,4),
                    PartPose.offset(0,20.5F,0));
            // the dropping abdomen: hinged at the top of the back's rear end, its foot swings FORWARD under the belly
            var tail=body.addOrReplaceChild("tail",CubeListBuilder.create(),PartPose.offsetAndRotation(0,-.5F,2,-.35F,0,0));
            tail.addOrReplaceChild("plain",CubeListBuilder.create().texOffs(10,0).addBox(-.5F,0,0,1,4,1),PartPose.ZERO);
            tail.addOrReplaceChild("eggs",CubeListBuilder.create().texOffs(10,16).addBox(-.5F,0,0,1,4,1),PartPose.ZERO);
            tail.addOrReplaceChild("fan",ModelShapes.plane(0,8,ModelShapes.Axis.Y,-1.5F,0,-2,3,2),
                    PartPose.offsetAndRotation(0,4,.5F,.45F,0,0));
            // The long antennae: 1 x 5 ribbons that run forward and up from under the rostrum, banked 43 degrees so each shows from the
            // side and from above. The animal's right is -x.
            body.addOrReplaceChild("feelerR",ModelShapes.plane(4,10,ModelShapes.Axis.Y,-.5F,0,-5,1,5),
                    PartPose.offsetAndRotation(-.3F,-.3F,-2,-.45F,.35F,.75F));
            body.addOrReplaceChild("feelerL",ModelShapes.plane(0,10,ModelShapes.Axis.Y,-.5F,0,-5,1,5),
                    PartPose.offsetAndRotation(.3F,-.3F,-2,-.45F,-.35F,-.75F));
        }
        return LayerDefinition.create(mesh,TEXTURE_W,TEXTURE_H);
    }

    @Override public void setupAnim(ShrimpSwarmRenderState state) {
        super.setupAnim(state);
        int shown=SwarmDraw.members(state.count,state.distanceToCameraSq);
        int k=Math.max(1,Math.min(state.count,MEMBERS));
        for(int i=0;i<MEMBERS;i++) {
            members[i].group.visible=i<shown;
            if(i<shown) pose(i,SwarmDraw.bed(state.seed,i,k,state.ageInTicks,state.since,state.loop),state.ageInTicks);
        }
    }

    /** Studio: only member 0 is drawn, at the origin and as {@code placed} says (one shrimp up close); the hidden ones are posed the same
     *  so the studio's checks see every part move. */
    public void poseOne(ShrimpSwarmLayout.Placed placed,float t) {
        for(int i=0;i<MEMBERS;i++) {members[i].group.visible=i==0;pose(i,placed,t);}
    }

    /** Puts member {@code i} where the layout says and poses its parts (the shrimp's own animation: a pick at the bed, a flick, a drift). */
    void pose(int i,ShrimpSwarmLayout.Placed p,float t) {
        var m=members[i];
        m.group.x=p.x();m.group.z=p.z();m.group.y=-p.y();m.group.yRot=p.yaw();
        float own=p.individual()*Mth.TWO_PI;
        float curl=ShrimpSwarmLayout.curl(p.flick()),pick=p.pick(),swim=p.swim();
        float beat=Mth.sin(t*.34F+own),feel=Mth.sin(t*.15F+own),flutter=Mth.sin(t*.7F+own);
        m.body.xRot=.55F*pick-.3F*curl+.05F*Mth.sin(t*.11F+own)*(1-pick);
        m.body.yRot=.07F*Mth.sin(t*.07F+own*2)*swim;
        m.body.zRot=.04F*Mth.sin(t*.13F+own);
        m.body.zScale=1-.1F*curl;
        // the tail: the abdomen closes under the belly in a flick and the fan opens; in a drift the swimmerets beat it
        m.tail.xRot=-.35F-.75F*curl+.1F*beat*swim+.05F*pick;
        m.plain.visible=!p.eggs();
        m.eggs.visible=p.eggs();
        m.fan.xRot=.45F+.15F*curl+.2F*Mth.sin(t*.34F+own+.8F)*swim;
        m.fan.xScale=1+.5F*curl;
        // the feelers sweep: wide and slow when drifting, a quick flutter in a pick, laid in close by a flick
        m.feelerR.yRot=.35F+.16F*feel+.25F*flutter*pick-.2F*curl;
        m.feelerL.yRot=-.35F-.16F*Mth.sin(t*.15F+own+1.3F)-.25F*Mth.sin(t*.7F+own+1)*pick+.2F*curl;
        m.feelerR.xRot=-.45F+.12F*swim+.1F*curl-.55F*pick;
        m.feelerL.xRot=-.45F+.12F*swim+.1F*curl-.55F*pick;
    }
}
