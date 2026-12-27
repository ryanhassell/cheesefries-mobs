package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.BirdFlock;
import org.realisticworldgen.fabric.fauna.RockDoveFlock;

/** A folded wing opens along its long edge. Flight drives both shoulders, neck extension and tucked feet. */
public final class RockDoveModel extends EntityModel<FlockRenderState> {
    static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"rock_dove"),"main");
    private final ModelPart[] groups=new ModelPart[BirdFlock.COUNT_MAX];
    private final float[] out=new float[FlockDraw.SIZE];
    private final float[] ahead=new float[FlockDraw.SIZE];

    RockDoveModel(ModelPart root) {
        super(root);
        for(int i=0;i<groups.length;i++) groups[i]=root.getChild("m"+i);
    }

    private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
            int width,int height,int depth,float inflate,float px,float py,float pz) {
        return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
    }
    static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        for(int i=0;i<BirdFlock.COUNT_MAX;i++) {
            var group=mesh.getRoot().addOrReplaceChild("m"+i,CubeListBuilder.create(),PartPose.ZERO);
            var body=box(group,"body",0,0,-2.5F,-2.4F,-4,5,5,8,0,0,-4.4F,0);
            var neck=box(body,"neck",20,13,-2,-3.6F,-1.95F,4,4,4,0,0,-.6F,-2.7F);
            var head=box(neck,"head",36,13,-2,-3.65F,-2.26F,4,4,4,.11F,0,-3,-.7F);
            box(head,"bill",32,26,-1,-.5F,-2,2,1,2,0,0,-.95F,-2.12F);
            box(body,"tail",0,26,-2,-.5F,0,4,1,6,0,0,.22F,3.45F);
            box(body,"wing_l",26,0,-1,0,0,1,4,9,0,-2.4F,-2.1F,-2.4F);
            box(body,"wing_r",0,13,0,0,0,1,4,9,0,2.4F,-2.1F,-2.4F);
            box(body,"foot_l",20,26,-.5F,0,-1.4F,1,2,2,0,-1.28F,2.4F,0);
            box(body,"foot_r",26,26,-.5F,0,-1.4F,1,2,2,0,1.28F,2.4F,0);
        }
        return LayerDefinition.create(mesh,64,64);
    }

    static float stroke(float ticks,float phase) {
        return (90-49*(float)Math.sin(ticks*1.52F+phase))*Mth.DEG_TO_RAD;
    }

    @Override public void setupAnim(FlockRenderState s) {
        super.setupAnim(s);
        boolean commute=s.mode==BirdFlock.Mode.STREAM;
        boolean inRange=commute&&s.distanceToCameraSq<=RockDoveFlock.COMMUTE_RANGE*RockDoveFlock.COMMUTE_RANGE;
        int shown=FlockDraw.members(s.count,inRange?0:s.distanceToCameraSq);
        float loose=commute?s.doveSpread:0;
        for(int i=0;i<groups.length;i++) {
            var group=groups[i];
            group.visible=i<shown;
            if(!group.visible) continue;
            float phase=FlockDraw.flapPhase(s.seed,i);
            boolean roost=s.mode==BirdFlock.Mode.ROOST;
            boolean air=s.mode==BirdFlock.Mode.WHEEL||s.mode==BirdFlock.Mode.STREAM;
            if(commute) {
                // Follow the tangent of the actual compressed column and its opening/closing motion.
                position(s,i,phase,shown,0,out);
                position(s,i,phase,shown,.5F,ahead);
                float vx=s.fx*s.speed+2*(ahead[FlockDraw.X]-out[FlockDraw.X]);
                float vz=s.fz*s.speed+2*(ahead[FlockDraw.Z]-out[FlockDraw.Z]);
                out[FlockDraw.YAW]=(float)Math.atan2(vx,vz);
            } else FlockDraw.place(s.mode,s.seed,i,s.ageInTicks,s.fx,s.fz,s.speed,s.turn,s.patchSide,s.face,out);
            if(roost) {
                float side=(i-(shown-1)*.5F)*.39F;
                out[FlockDraw.X]=-s.face.getStepZ()*side;
                out[FlockDraw.Z]=s.face.getStepX()*side;
                out[FlockDraw.Y]=0;
                out[FlockDraw.YAW]=(float)Math.atan2(-s.face.getStepX(),-s.face.getStepZ())+.22F*(float)Math.sin(phase);
            }
            FlockDraw.toModel(out);
            group.x=out[FlockDraw.X]*16;
            group.y=24-out[FlockDraw.Y]*16;
            group.z=out[FlockDraw.Z]*16;
            // FlockDraw aims local +Z along the heading. This rig's bill is at -Z.
            // A feeding hop also has a travel heading. Leave resting poses and roost twitches alone.
            boolean hopping=s.mode==BirdFlock.Mode.FEED&&out[FlockDraw.FLY]>0;
            group.yRot=out[FlockDraw.YAW]+(air||hopping?Mth.PI:0);
            group.xScale=group.yScale=group.zScale=.69F;
            var body=group.getChild("body");
            var neck=body.getChild("neck");
            var head=neck.getChild("head");
            var left=body.getChild("wing_l");
            var right=body.getChild("wing_r");
            float peek=(float)Math.sin(s.ageInTicks*.11F+phase);
            float peck=air||roost?0:out[FlockDraw.PECK];
            float beat=stroke(s.ageInTicks,phase);
            body.xRot=(air?9:37*peck)*Mth.DEG_TO_RAD;
            body.y-=.83F*peck;
            body.zRot=air?Math.clamp(-s.turn*2,-.42F,.42F)+peek*.06F:0;
            body.zRot+=loose*((s.seed&4)==0?-.16F:.16F);
            neck.xRot=(air?45:9+39*peck+peek*3)*Mth.DEG_TO_RAD;
            head.xRot=-(air?51:9+9*peck)*Mth.DEG_TO_RAD;
            head.yRot=peek*(air?.08F:.41F);
            head.getChild("bill").xRot=7*Mth.DEG_TO_RAD;
            body.getChild("tail").xRot=(air?6+4*peek:-18)*Mth.DEG_TO_RAD;
            left.xRot=right.xRot=air?Mth.HALF_PI:-2*Mth.DEG_TO_RAD;
            left.zRot=air?-beat:0;
            right.zRot=air?beat:0;
            var l=body.getChild("foot_l");
            var r=body.getChild("foot_r");
            l.xRot=r.xRot=(air?75:-37*peck)*Mth.DEG_TO_RAD;
            l.z=r.z=-1.4F*peck;
            l.y=r.y=2.4F+.59F*peck;
        }
    }

    /** The server already steers the wind-drifted arc. Split its tight travelling column
     *  into birds circling at staggered heights, then rejoin the original course. */
    private static void position(FlockRenderState s,int i,float phase,int shown,float dt,float[] pos) {
        float t=Math.clamp(s.doveSpread+s.doveChange*dt,0,1);
        if(t<1)FlockDraw.place(s.mode,s.seed,i,s.ageInTicks+dt,s.fx,s.fz,s.speed,s.turn,s.patchSide,s.face,pos);
        if(t==0)return;
        float omega=((s.seed&4)==0?1:-1)*Mth.TWO_PI/200;
        float bearing=FlockDraw.flapPhase(s.seed,0)+i*Mth.TWO_PI/shown+(s.doveOrbit+dt)*omega;
        float angle=bearing+.08F*Mth.sin(phase)+.06F*Mth.sin(2*bearing+phase);
        float radius=3.15F+(i&1)*.85F+.42F*Mth.sin(phase)+.32F*Mth.sin(bearing+phase);
        float x=radius*Mth.cos(angle),z=radius*Mth.sin(angle);
        float height=.5F+((i&1)==0?-.68F:.68F)+.24F*Mth.sin(2*angle+phase);
        pos[FlockDraw.X]=t==1?x:Mth.lerp(t,pos[FlockDraw.X],x);
        pos[FlockDraw.Y]=t==1?height:Mth.lerp(t,pos[FlockDraw.Y],height);
        pos[FlockDraw.Z]=t==1?z:Mth.lerp(t,pos[FlockDraw.Z],z);
    }
}
