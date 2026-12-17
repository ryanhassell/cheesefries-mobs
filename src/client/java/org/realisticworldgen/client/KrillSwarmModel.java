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
import org.realisticworldgen.fabric.fauna.KrillShape;
import org.realisticworldgen.fabric.fauna.KrillSwarm;

public final class KrillSwarmModel extends EntityModel<KrillSwarmRenderState> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"krill_swarm"),"main");
    public static final int MEMBERS=KrillSwarm.DRAW_CAP;
    /** The carapace pivot's offset from the animal's middle (3.5 long, the carapace's centre 1.25 forward of it) and the tail's rest bends. */
    static final float BODY_Z=-1.25F,ABD_REST=-.15F,TAIL_REST=-.30F,FAN_REST=-.25F;
    /** The body pivot's height in model units (2 over the floor of the box, 24 down). */
    static final float PIVOT_Y=22F;
    /** The middle of the cloud's hitbox, in model units up from the feet. */
    static final float CENTRE_UP=KrillSwarm.HEIGHT/2*16F;

    private static final class Member {
        final ModelPart group,body,abdomen,tail,fan;
        Member(ModelPart root,int i) {
            group=root.getChild("m"+i);
            body=group.getChild("body");abdomen=body.getChild("abdomen");tail=abdomen.getChild("tail");fan=tail.getChild("fan");
        }
    }
    private final Member[] members=new Member[MEMBERS];
    private final float[] at=new float[3];

    public KrillSwarmModel(ModelPart root) {
        super(root);
        for(int i=0;i<MEMBERS;i++) members[i]=new Member(root,i);
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        for(int i=0;i<MEMBERS;i++) {
            var group=root.addOrReplaceChild("m"+i,CubeListBuilder.create(),PartPose.ZERO);
            var body=group.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0).addBox(-1.5F,-1,-.5F,3,2,1),
                    PartPose.offset(0,PIVOT_Y,BODY_Z));
            var abdomen=body.addOrReplaceChild("abdomen",CubeListBuilder.create().texOffs(8,0).addBox(-1,0,0,2,2,1),PartPose.offset(0,-1,.5F));
            var tail=abdomen.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(0,3).addBox(-.5F,-.5F,0,1,1,1),PartPose.offset(0,1,1));
            tail.addOrReplaceChild("fan",CubeListBuilder.create().texOffs(5,3).addBox(-1,0,0,2,0,.5F),PartPose.offset(0,0,1));
        }
        return LayerDefinition.create(mesh,16,16);
    }

    @Override public void setupAnim(KrillSwarmRenderState state) {
        super.setupAnim(state);
        int shown=SwarmDraw.members(state.count,state.distanceToCameraSq,MEMBERS);
        for(int i=0;i<MEMBERS;i++) {
            members[i].group.visible=i<shown;
            if(i<shown) pose(i,state.seed,state.ageInTicks,state.flee);
        }
    }

    /** The studio's close-up: ONE krill (member 0) in the middle of the box, facing forward, in the state's drift, scatter or regather.
     *  The same {@link #pose} as the cloud's members, only the place is the middle. */
    public void poseOne(KrillSwarmRenderState state) {
        // the other 47 stay hidden but are posed too, so the studio's checks see every part of the model move
        for(int i=0;i<MEMBERS;i++) {members[i].group.visible=i==0;pose(i,state.seed,state.ageInTicks,state.flee);}
        var m=members[0];
        m.group.x=0F;m.group.z=0F;m.group.y=0F;m.group.yRot=0F;
    }

    /** Puts member {@code i} where {@link SwarmDraw#volume} says and poses its tail: a slow drift, a hard flick at the start of a scatter,
     *  a quick beat while it regathers (the studio's three states for look B). */
    void pose(int i,int seed,float time,float flee) {
        var m=members[i];
        SwarmDraw.volume(KrillShape.VOLUME,seed,i,time,flee,at);
        m.group.x=at[0]*16F;m.group.z=at[2]*16F;m.group.y=-(CENTRE_UP-(24F-PIVOT_Y))-at[1]*16F;
        float own=((seed*31+i*17)&0xFFFF)/65535F,phase=time/60F;
        m.group.yRot=SwarmDraw.heading(seed,i,time);
        float rx,ry=0,rz=0,y=0,z=0,abd,tl,fan,fanY=0;
        float t=1F-flee,span=SwarmDraw.FLICK_SPAN*2F;
        if(flee>0F&&t<span) {
            float u=t/span,e=flick(u),e2=flick(Math.max(0F,u-.04F)),e3=flick(Math.max(0F,u-.08F));
            rx=.20F*e;z=1.4F*e;y=-.4F*e;ry=.15F*e*(own<.5F?1:-1);
            abd=ABD_REST-.75F*e;tl=TAIL_REST-1.0F*e2;fan=FAN_REST-.9F*e3;fanY=.3F*e3*(own<.5F?1:-1);
        } else if(flee>0F) {
            float p=time/45F;
            rx=.10F+.06F*wave(4,p,own);y=.25F*wave(4,p,own);ry=.12F*wave(2,p,own*2);
            abd=-.12F+.22F*wave(4,p,own);tl=-.20F+.40F*wave(4,p,own-.08F);fan=-.15F+.50F*wave(4,p,own-.18F);fanY=.18F*wave(4,p,own-.28F);
        } else {
            rx=.04F+.06F*wave(2,phase,own*3);y=.4F*wave(1,phase,own);ry=.10F*wave(1,phase,own*2);rz=.05F*wave(2,phase,own*5);
            abd=ABD_REST+.08F*wave(3,phase,own);tl=TAIL_REST+.14F*wave(3,phase,own-.08F);fan=FAN_REST+.20F*wave(3,phase,own-.17F);
            fanY=.15F*wave(3,phase,own-.25F);
        }
        m.body.y=PIVOT_Y+y;m.body.z=BODY_Z+z;
        m.body.xRot=rx;m.body.yRot=ry;m.body.zRot=rz;
        m.abdomen.xRot=abd;m.tail.xRot=tl;m.fan.xRot=fan;m.fan.yRot=fanY;
    }
    /** The scatter flick's envelope: a hard rise in a tenth of the loop and a squared decay over the next six tenths. */
    static float flick(float t) {
        if(t<=0F) return 0F;
        if(t<.1F) return t/.1F;
        float d=(t-.1F)/.6F;
        return d>=1F?0F:(1F-d)*(1F-d);
    }
    static float wave(float cycles,float phase,float offset) {return Mth.sin(Mth.TWO_PI*(cycles*phase+offset));}
}
