package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.BrineShrimpShape;
import org.realisticworldgen.fabric.fauna.BrineShrimpSwarm;

public final class BrineShrimpSwarmModel extends EntityModel<BrineShrimpSwarmRenderState> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"brine_shrimp_swarm"),"main");
    public static final int MEMBERS=BrineShrimpSwarm.DRAW_CAP;
    static final float TURN=Mth.TWO_PI/24F,FLICK=Mth.TWO_PI/16F;
    /** The body pivot's height in model units (1.5 over the floor of the box, 24 down). */
    static final float PIVOT_Y=22.5F;
    /** The middle of the cloud's hitbox, in model units up from the feet. */
    static final float CENTRE_UP=BrineShrimpSwarm.HEIGHT/2*16F;

    private static final class Member {
        final ModelPart group,body,tail,prongL,prongR;
        Member(ModelPart root,int i) {
            group=root.getChild("m"+i);
            body=group.getChild("body");tail=body.getChild("tail");prongL=tail.getChild("prong_l");prongR=tail.getChild("prong_r");
        }
    }
    private final Member[] members=new Member[MEMBERS];
    private final float[] at=new float[3];

    public BrineShrimpSwarmModel(ModelPart root) {
        super(root,RenderTypes::entityCutout);
        for(int i=0;i<MEMBERS;i++) members[i]=new Member(root,i);
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        for(int i=0;i<MEMBERS;i++) {
            var group=root.addOrReplaceChild("m"+i,CubeListBuilder.create(),PartPose.ZERO);
            var body=group.addOrReplaceChild("body",CubeListBuilder.create()
                    .texOffs(0,0).addBox(-1.5F,-.5F,-4F,3,1,1)
                    .texOffs(8,0).addBox(-.5F,-1.5F,-3F,1,2,3)
                    .texOffs(0,5).addBox(-1.5F,.5F,-3F,3,0,3),PartPose.offset(0,PIVOT_Y,0));
            // The hinge is the middle of the thorax's rear face: the abdomen swings on it, and the two prongs of the furca hang off the
            // abdomen's last unit, each on a root of its own.
            var tail=body.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(0,8).addBox(-.5F,-.5F,0F,1,1,3),PartPose.ZERO);
            tail.addOrReplaceChild("prong_l",CubeListBuilder.create().texOffs(0,12).addBox(-.5F,-.5F,0F,1,1,2),PartPose.offset(-1F,0,2F));
            tail.addOrReplaceChild("prong_r",CubeListBuilder.create().texOffs(8,8).addBox(-.5F,-.5F,0F,1,1,2),PartPose.offset(1F,0,2F));
        }
        return LayerDefinition.create(mesh,16,16);
    }

    @Override public void setupAnim(BrineShrimpSwarmRenderState state) {
        super.setupAnim(state);
        int shown=SwarmDraw.members(state.count,state.distanceToCameraSq,MEMBERS);
        for(int i=0;i<MEMBERS;i++) {
            members[i].group.visible=i<shown;
            if(i>=shown) continue;
            pose(i,state.seed,state.ageInTicks,state.flee);
            if(state.filtering>0&&state.flee<=0) {
                // Keep each path and heading, but gather into a thin belly-up feeding layer.
                var m=members[i];
                float middle=24F-PIVOT_Y-CENTRE_UP;
                m.group.y=Mth.lerp(.72F*state.filtering,m.group.y,middle);
                m.body.xRot=Mth.lerp(state.filtering,m.body.xRot,-.16F+.06F*Mth.sin(state.ageInTicks*FLICK+i));
            }
        }
    }

    /** The studio's close-up: ONE shrimp (member 0) in the middle of the box, facing forward, in the state's swim or scatter. The same
     *  {@link #pose} as the cloud's members, only the place is the middle (and the box floor under it, 1.5 units below the body). */
    public void poseOne(BrineShrimpSwarmRenderState state) {
        // the other fifteen stay hidden but are posed too, so the studio's checks see every part of the model move
        for(int i=0;i<MEMBERS;i++) {members[i].group.visible=i==0;pose(i,state.seed,state.ageInTicks,state.flee);}
        var m=members[0];
        m.group.x=0F;m.group.z=0F;m.group.y=0F;m.group.yRot=0F;
    }

    /** Pure: the scatter amount (0 swimming, 1 tail-flicking) of a flee value: the hard flick over the first half of the scatter, then a
     *  steady beat while the cloud regathers. */
    static float scatterOf(float flee) {
        if(flee<=0F) return 0F;
        float t=1F-flee,span=SwarmDraw.FLICK_SPAN*2F;
        return t<span?flick(t/span):.3F;
    }
    /** The scatter flick's envelope: a hard rise in a tenth of the loop and a squared decay over the next six tenths. */
    static float flick(float t) {
        if(t<=0F) return 0F;
        if(t<.1F) return t/.1F;
        float d=(t-.1F)/.6F;
        return d>=1F?0F:(1F-d)*(1F-d);
    }

    /** Puts member {@code i} where {@link SwarmDraw#volume} says and poses it (look B's swim, tail beat and scatter flick). */
    void pose(int i,int seed,float t,float flee) {
        var m=members[i];
        m.group.yRot=SwarmDraw.volumeAndHeading(BrineShrimpShape.VOLUME,seed,i,t,flee,at);
        m.group.x=at[0]*16F;m.group.z=at[2]*16F;m.group.y=-(CENTRE_UP-(24F-PIVOT_Y))-at[1]*16F;
        float individual=((seed*31+i*17)&0xFFFF)/65535F,ind=individual*Mth.TWO_PI;
        float flick=scatterOf(flee),swim=1-flick;
        var body=m.body;
        body.zRot=Mth.PI+.11F*(individual-.5F)+swim*.12F*Mth.sin(t*TURN+ind*1.3F)+flick*.30F*Mth.sin(t*FLICK*3+ind);
        body.yRot=swim*.12F*Mth.sin(t*TURN*2+ind)+flick*.45F*Mth.sin(t*FLICK*4+ind);
        body.xRot=-.07F+swim*.08F*Mth.sin(t*TURN*3+ind*.7F)+flick*.30F*Mth.sin(t*FLICK*2+ind+1F);
        body.y=PIVOT_Y-swim*.4F*(.5F+.5F*Mth.sin(t*TURN*2+ind+1.2F))-flick*1F;
        float lunge=Mth.sin(Mth.PI*((t/8F)%1F));
        body.z=-flick*2.6F*lunge*lunge;
        // The tail: arched toward the belly, undulating a beat behind the body, flicking shut on a scatter.
        float snap=Mth.sin(t*FLICK*2+ind)*.5F+.5F;
        m.tail.xRot=-.22F+swim*.14F*Mth.sin(t*TURN*2+ind-.7F)-flick*(.25F+.95F*snap*snap);
        m.tail.yRot=swim*.42F*Mth.sin(t*TURN*2+ind-1.2F)+flick*.30F*Mth.sin(t*FLICK*4+ind-.9F)+.06F*(individual-.5F);
        // The fork opens a little at rest, wider as the tail snaps shut, and the two prongs never open by the same amount.
        float open=.16F+flick*.2F*snap+swim*.05F*Mth.sin(t*TURN*3+ind);
        m.prongL.yRot=-open-.04F*individual;
        m.prongR.yRot=open+.05F*(1F-individual);
    }
}
