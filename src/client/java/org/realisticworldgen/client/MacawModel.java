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

/** A folded wing opens along its long edge. Flight drives both shoulders, head carriage and tucked feet. */
public final class MacawModel extends EntityModel<FlockRenderState> {
    static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"macaw"),"main");
    private final ModelPart[] groups=new ModelPart[BirdFlock.COUNT_MAX];
    private final float[] out=new float[FlockDraw.SIZE];

    MacawModel(ModelPart root) {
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
            var body=box(group,"body",0,15,-2.5F,-2.5F,-4,5,5,8,0,0,-4.2F,0);
            var head=box(body,"head",0,28,-2.5F,-4.68F,-3.93F,5,5,5,.18F,0,-.98F,-2.45F);
            var bill=box(head,"bill",34,28,-1.5F,-1.46F,-2.32F,3,2,3,0,0,-1.6F,-3.66F);
            box(bill,"hook",10,38,-1,-.39F,-.75F,2,2,1,0,0,.15F,-1.69F);
            box(body,"wing_l",0,0,-1,0,0,1,5,10,0,-2.4F,-2.09F,-2.83F);
            box(body,"wing_r",22,0,0,0,0,1,5,10,0,2.4F,-2.09F,-2.83F);
            var tail=box(body,"tail",26,15,-1.5F,-.5F,.23F,3,1,9,0,0,-.45F,2.42F);
            box(tail,"pennant",20,28,-1,-.5F,0,2,1,5,0,0,0,9.23F);
            box(body,"foot_l",46,28,-1,.1F,-2,2,2,3,0,-1.26F,2.07F,.17F);
            box(body,"foot_r",0,38,-1,.1F,-2,2,2,3,0,1.26F,2.07F,.17F);
        }
        return LayerDefinition.create(mesh,64,64);
    }
    @Override public void setupAnim(FlockRenderState s) {
        super.setupAnim(s);
        int shown=FlockDraw.members(s.count,s.distanceToCameraSq);
        for(int i=0;i<groups.length;i++) {
            var group=groups[i];
            group.visible=i<shown;
            if(!group.visible)continue;
            float phase=FlockDraw.flapPhase(s.seed,i);
            boolean roost=s.mode==BirdFlock.Mode.ROOST;
            boolean wall=roost&&s.face.getAxis().isHorizontal();
            boolean waiting=roost&&i>=s.perches.size();
            boolean air=!roost||waiting;
            FlockDraw.place(waiting?BirdFlock.Mode.WHEEL:s.mode,s.seed,i,s.ageInTicks,s.fx,s.fz,s.speed,s.turn,s.patchSide,s.face,out);
            float peek=(float)Math.sin(s.ageInTicks*.115F+phase);
            if(waiting)out[FlockDraw.Y]+=wall?3:4;
            else if(wall) {
                var seat=s.perches.get(i);
                var face=seat.face();
                // Pin the pivot to the mineral face. Body pitch changes about the gripping feet.
                out[FlockDraw.X]=seat.air().getX()-s.origin.getX()+face.getStepX()*.5F;
                out[FlockDraw.Z]=seat.air().getZ()-s.origin.getZ()+face.getStepZ()*.5F;
                out[FlockDraw.Y]=seat.air().getY()-s.origin.getY()+.66F;
                out[FlockDraw.YAW]=(float)Math.atan2(-face.getStepX(),-face.getStepZ());
            } else if(roost) {
                var at=s.perches.get(i).air();
                out[FlockDraw.X]=at.getX()-s.origin.getX();
                out[FlockDraw.Z]=at.getZ()-s.origin.getZ();
                out[FlockDraw.Y]=at.getY()-s.origin.getY();
            }
            FlockDraw.toModel(out);
            group.x=out[FlockDraw.X]*16;
            group.y=24-out[FlockDraw.Y]*16;
            group.z=out[FlockDraw.Z]*16;
            group.yRot=out[FlockDraw.YAW]+(air?Mth.PI:0);
            group.xScale=group.yScale=group.zScale=.55F;
            var body=group.getChild("body");
            var head=body.getChild("head");
            var bill=head.getChild("bill");
            var left=body.getChild("wing_l");
            var right=body.getChild("wing_r");
            float beat=(float)Math.sin(s.ageInTicks*.96F+phase),unit=Mth.DEG_TO_RAD;
            body.xRot=unit*(air?-1+3*beat:-12);
            body.zRot=air?Math.clamp(-s.turn*2,-.42F,.42F)+peek*.06F:0;
            head.xRot=unit*(air?16:12);
            head.yRot=peek*(air?.08F:.44F);
            bill.xRot=10*unit;
            bill.getChild("hook").xRot=8*unit;
            body.getChild("tail").xRot=unit*(air?-6-2*beat:0);
            left.xRot=right.xRot=air?-Mth.HALF_PI:7*unit;
            left.zRot=air?(89-27*beat)*unit:0;
            right.zRot=-left.zRot;
            if(air){left.z+=5;right.z+=5;}
            body.getChild("foot_l").xRot=body.getChild("foot_r").xRot=unit*(air?64:12);
            if(wall&&!waiting) cling(body,s.ageInTicks,phase,peek,s.perches.get(i).laterite());
            else if(!air)preen(body,s.ageInTicks,phase);
        }
    }

    /** A short nibble through the folded shoulder feathers, staggered across the crown. */
    private static void preen(ModelPart body,float time,float phase) {
        // Centre the bill and long pennant within a single leaf top, with both feet planted.
        body.z=-3.25F;
        var foot=body.getChild("foot_l");
        foot.y=body.getChild("foot_r").y=(-body.y-2.1F+foot.z*Mth.sin(body.xRot))/Mth.cos(body.xRot);
        float u=(time+phase*32)%200;
        if(u>=44)return;
        float bend=Math.clamp(Math.min(u,44-u)/12,0,1);
        bend=bend*bend*(3-2*bend);
        float nibble=Mth.cos(.68F*u);
        int side=phase<Mth.PI?1:-1;
        var head=body.getChild("head");
        head.yRot=Mth.lerp(bend,head.yRot,side*(110+4*nibble)*Mth.DEG_TO_RAD);
        // Tuck the hook before turning past the near edge of the wing.
        float lift=1-bend;
        head.xRot=Mth.lerp(1-lift*lift*lift,head.xRot,(64.5F+4*nibble)*Mth.DEG_TO_RAD);
        head.getChild("bill").xRot+=bend*nibble*.13F;
        body.getChild(side>0?"wing_l":"wing_r").zRot=side*bend*.21F;
        body.getChild("tail").xRot+=bend*.07F;
    }

    /** A slow bite in soft clay, a pair of quick scrapes at the harder red bank. */
    private static void cling(ModelPart body,float time,float phase,float peek,boolean laterite) {
        float beat=time*.18F+phase;
        float bite=laterite?(Mth.cos(beat)>0?0:Math.max(0,Mth.cos(beat*3))):Math.max(0,Mth.sin(beat));
        bite*=bite;
        float pitch=(-73+10*bite)*Mth.DEG_TO_RAD;
        body.xRot=pitch;
        var left=body.getChild("foot_l");
        var right=body.getChild("foot_r");
        left.z=right.z=-2.4F;
        left.xRot=right.xRot=-Mth.PI/4-pitch;
        // The sole projects 2.1 units down and 2 towards the bank at 45 degrees.
        body.y=left.z*Mth.sin(pitch)-left.y*Mth.cos(pitch);
        body.z=2.93F-left.z*Mth.cos(pitch)-left.y*Mth.sin(pitch);
        var head=body.getChild("head");
        head.xRot=(-37+20*bite)*Mth.DEG_TO_RAD-pitch;
        head.yRot=.17F*peek*(1-bite);
        head.getChild("bill").xRot=(15-6*bite)*Mth.DEG_TO_RAD;
        body.getChild("tail").xRot=(-4+4*bite)*Mth.DEG_TO_RAD;
    }
}
