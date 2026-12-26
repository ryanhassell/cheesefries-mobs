package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

import java.util.HashMap;

public final class GiantAnteaterModel extends EntityModel<GiantAnteaterRenderState> {
    public static final int TEX_W=128,ADULT_TEX_H=64,PUP_TEX_H=16;
    /** Walk position (the game's walkAnimationPos) for one full cycle of the legs. */
    public static final float STRIDE=12.6F;
    /** The legs' swing at full speed, the rear's pitch and the sip's, radians. */
    public static final float SWING=.38F,REAR_PITCH=.8727F,SIP_PITCH=.342F;

    /** name, parent, texture origin, box (x,y,z,w,h,d) relative to the pivot, pivot offset from the parent pivot, rotation degrees. */
    private record P(String name,String parent,int u,int v,float x,float y,float z,int w,int h,int d,float px,float py,float pz,float rx,float ry,float rz) {}
    private static final P[] PUP={
        new P("body","",0,0, -2.5F,-2.5F,-4F,5,5,8, 0F,18.5F,0F, 0F,0F,0F),
        new P("head","body",26,0, -2F,-2.0F,-4F,4,4,4, 0F,-0.25F,-3F, 8F,0F,0F),
        new P("snout","head",62,0, -1F,-1F,-4F,2,2,4, 0F,-0.25F,-3F, 0F,0F,0F),
        new P("ear_l","head",106,0, -0.5F,-1.0F,-0.5F,1,1,1, 1.25F,-1.75F,-0.5F, 0F,0F,0F),
        new P("ear_r","head",110,0, -0.5F,-1.0F,-0.5F,1,1,1, -1.25F,-1.75F,-0.5F, 0F,0F,0F),
        new P("tail_1","body",42,0, -1F,-2F,-0.5F,2,4,4, 0F,0.5F,4F, -8F,0F,0F),
        new P("tail_2","tail_1",54,0, -0.5F,-2F,0F,1,4,3, 0F,0F,3F, -14F,0F,0F),
        new P("fore_l","body",74,0, -1.0F,0F,-1F,2,4,2, 1.75F,1.5F,-2F, 0F,0F,0F),
        new P("fore_r","body",82,0, -1.0F,0F,-1F,2,4,2, -1.75F,1.5F,-2F, 0F,0F,0F),
        new P("hind_l","",90,0, -1.0F,0F,-1.0F,2,4,2, 1.75F,20F,2.75F, 0F,0F,0F),
        new P("hind_r","",98,0, -1.0F,0F,-1.0F,2,4,2, -1.75F,20F,2.75F, 0F,0F,0F)};

    /** Pixel Studio geometry, in Minecraft model coordinates. */
    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();
        var body=mesh.getRoot().addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,0).addBox(-4F,-4.5F,-7F,8F,9F,14F),PartPose.offset(0F,13.5F,0F));
        var neck=body.addOrReplaceChild("neck",CubeListBuilder.create()
                .texOffs(96,0).addBox(-3F,-3F,-6F,6F,6F,7F),PartPose.offsetAndRotation(0F,-0.5F,-5.5F,0.15708F,0F,0F));
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,23).addBox(-2.5F,-2.5F,-5F,5F,5F,6F),PartPose.offset(0F,0F,-4.5F));
        var snout=head.addOrReplaceChild("snout",CubeListBuilder.create()
                .texOffs(82,23).addBox(-1.5F,-1F,-5.5F,3F,3F,6F)
                .texOffs(0,34).addBox(-1F,-0.2F,-8.5F,2F,2F,4F),PartPose.offset(0F,0F,-3.5F));
        snout.addOrReplaceChild("tongue",CubeListBuilder.create()
                .texOffs(112,23).addBox(-0.5F,-0.5F,-6.7F,1F,1F,6F),PartPose.offset(0F,1F,-1.5F));
        head.addOrReplaceChild("ear_l",CubeListBuilder.create()
                .texOffs(12,34).addBox(-1F,-1.5F,-1F,2F,2F,1F),PartPose.offsetAndRotation(2F,-2F,-1.75F,0F,0F,-0.244346F));
        head.addOrReplaceChild("ear_r",CubeListBuilder.create()
                .texOffs(18,34).addBox(-1F,-1.5F,-1F,2F,2F,1F),PartPose.offsetAndRotation(-2F,-2F,-1.75F,0F,0F,0.174533F));
        var tail_1=body.addOrReplaceChild("tail_1",CubeListBuilder.create()
                .texOffs(70,0).addBox(-2.5F,-4F,-0.5F,5F,8F,8F),PartPose.offsetAndRotation(0F,0.5F,5.5F,-0.10472F,0F,0F));
        tail_1.addOrReplaceChild("tail_2",CubeListBuilder.create()
                .texOffs(44,0).addBox(-2F,-4F,-1F,4F,9F,9F)
                .texOffs(100,23).addBox(-1.5F,-1.5F,7F,3F,6F,3F),PartPose.offsetAndRotation(0F,0F,5.5F,-0.20944F,0F,0F));
        body.addOrReplaceChild("fore_l",CubeListBuilder.create()
                .texOffs(22,23).addBox(-2F,0F,-2F,4F,7F,4F),PartPose.offset(2.25F,3.5F,-4F));
        body.addOrReplaceChild("fore_r",CubeListBuilder.create()
                .texOffs(38,23).addBox(-2F,0F,-2F,4F,7F,4F),PartPose.offset(-2.25F,3.5F,-4F));
        mesh.getRoot().addOrReplaceChild("hind_l",CubeListBuilder.create()
                .texOffs(54,23).addBox(-1.5F,0F,-2F,3F,7F,4F),PartPose.offset(2.75F,17F,3.5F));
        mesh.getRoot().addOrReplaceChild("hind_r",CubeListBuilder.create()
                .texOffs(68,23).addBox(-1.5F,0F,-2F,3F,7F,4F),PartPose.offset(-2.75F,17F,3.5F));
        return LayerDefinition.create(mesh,128,64);
    }

    public static LayerDefinition createPupLayer() {return layer(PUP,PUP_TEX_H);}
    private static LayerDefinition layer(P[] rows,int texH) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        defs.put("",mesh.getRoot());
        for(P r:rows) {
            var cubes=CubeListBuilder.create().texOffs(r.u(),r.v()).addBox(r.x(),r.y(),r.z(),r.w(),r.h(),r.d());
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offsetAndRotation(r.px(),r.py(),r.pz(),(float)Math.toRadians(r.rx()),(float)Math.toRadians(r.ry()),(float)Math.toRadians(r.rz()))));
        }
        return LayerDefinition.create(mesh,TEX_W,texH);
    }

    private final ModelPart body,neck,head,snout,tongue,earL,earR,t1,t2,fl,fr,hl,hr;
    private final float[] rBody,rNeck,rHead,rSnout,rTongue,rEarL,rEarR,rT1,rT2,rFl,rFr,rHl,rHr;
    /** The body's rear-bottom point the rear pose turns about, from the body pivot: where the hind feet are. */
    private final float hipY,hipZ,lieDown;

    public GiantAnteaterModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        neck=body.hasChild("neck")?body.getChild("neck"):null;
        head=neck!=null?neck.getChild("head"):body.getChild("head");
        snout=head.getChild("snout");
        tongue=snout.hasChild("tongue")?snout.getChild("tongue"):null;
        earL=head.getChild("ear_l");earR=head.getChild("ear_r");
        t1=body.getChild("tail_1");t2=t1.getChild("tail_2");
        fl=body.getChild("fore_l");fr=body.getChild("fore_r");hl=root.getChild("hind_l");hr=root.getChild("hind_r");
        rBody=rest(body);rNeck=neck==null?null:rest(neck);rHead=rest(head);rSnout=rest(snout);rTongue=tongue==null?null:rest(tongue);
        rEarL=rest(earL);rEarR=rest(earR);rT1=rest(t1);rT2=rest(t2);rFl=rest(fl);rFr=rest(fr);rHl=rest(hl);rHr=rest(hr);
        boolean pup=neck==null;
        hipY=pup?2.5F:4.5F;hipZ=pup?2.75F:3.5F;lieDown=pup?1.5F:2.5F;
    }

    private static float[] rest(ModelPart p) {return new float[] {p.x,p.y,p.z,p.xRot,p.yRot,p.zRot};}
    private static void put(ModelPart p,float[] r,float dx,float dy,float dz,float rx,float ry,float rz) {
        p.x=r[0]+dx;p.y=r[1]+dy;p.z=r[2]+dz;p.xRot=r[3]+rx;p.yRot=r[4]+ry;p.zRot=r[5]+rz;
    }
    static float c01(float v) {return Math.clamp(v,0,1);}

    /** The tongue's reach, 0 to 1, at a point of a sip: three flicks between the first sixth and the end. Pure. */
    public static float flick(float phase) {
        if(phase<.15F||phase>.95F) return 0F;
        float f=Math.max(0F,Mth.sin(phase*3F*Mth.TWO_PI-1.2F));
        return f*f;
    }
    /** The fore leg's rake before the flicks begin: one lift and fall in the first 40 per cent of a sip. Pure. */
    public static float rake(float phase) {return phase<.4F?Mth.sin(phase/.4F*Mth.PI):0F;}
    /** Walk weight: nothing while still, full from a slow walk. */
    static float settle(float speed) {return c01(speed*3F);}

    @Override public void setupAnim(GiantAnteaterRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float rear=c01(st.rear),rest=c01(st.rest),sip=c01(st.sip),swipe=c01(st.swipe),alarm=c01(st.alarm);
        float busy=Math.max(rear,Math.max(rest,sip));
        float go=settle(Math.min(1F,st.walkAnimationSpeed))*(1-busy);
        float still=1-go;
        float w=st.walkAnimationPos/STRIDE*Mth.TWO_PI;
        float s=Mth.sin(w)*SWING*go;

        // THE BODY: a small bob in the walk, down in the rest, turned about the hips in the rear.
        float lie=rest*lieDown;
        float bodyDy=-Math.abs(Mth.sin(w))*.25F*go+Mth.sin(t*.07F+own)*.08F*still*(1-rest)+lie;
        float bodyRx=-REAR_PITCH*rear;
        float dy=bodyDy,dz=0;
        if(bodyRx!=0) { // turn the body about the hip point: p - R p
            float c=Mth.cos(bodyRx),sn=Mth.sin(bodyRx);
            dy+=hipY-(hipY*c-hipZ*sn);dz+=hipZ-(hipY*sn+hipZ*c);
        }
        put(body,rBody,0,dy,dz,bodyRx,0,0);

        // THE HEAD LINE: low and swinging in the walk, down in the sip, turned to the flank in the rest, up when wary.
        float headRx=(.06F+Mth.sin(w+.8F)*.07F)*go+Mth.sin(t*.07F+own)*.025F*still*(1-rest)+.35F*rear+.2F*rest-.18F*alarm*(1-sip);
        float headRy=Mth.sin(w)*.09F*go+rest*1.0F;
        float neckRy=rest*.3F;
        float down=(neck==null?.5236F:SIP_PITCH)*sip;
        if(neck!=null) headRx*=1-sip;
        // Lift clear of the ground and sweep the long snout once each way as the tongue retracts.
        if(neck!=null&&st.shakePhase>0&&st.shakePhase<1) {
            float wave=Mth.sin(st.shakePhase*Mth.PI);
            float lift=wave*wave*(1-Math.max(alarm,Math.max(rear,Math.max(swipe,rest))));
            headRx-=.15F*lift;
            headRy+=.4F*lift*Mth.sin(st.shakePhase*Mth.TWO_PI);
        }
        if(neck!=null) {
            put(neck,rNeck,0,0,0,down*.5F+headRx*.5F,neckRy,0);
            put(head,rHead,0,0,0,down*.5F+headRx*.5F,headRy,0);
        } else put(head,rHead,0,0,0,down+headRx,headRy+neckRy,0);
        put(snout,rSnout,0,0,0,0,0,0);
        // The tongue lies inside the snout and comes out only in a sip.
        if(tongue!=null) put(tongue,rTongue,0,0,-5F*flick(st.phase)*c01((sip-.6F)/.4F),0,0,0);
        float earBack=alarm*.5F;
        put(earL,rEarL,0,0,0,0,0,-earBack+Mth.sin(t*.09F+own)*.06F*still);
        put(earR,rEarR,0,0,0,0,0,earBack+Mth.sin(t*.11F+own+1.3F)*.06F*still);

        // THE BANNER: drifts at rest, the second link a beat behind in the walk, braced in the rear, swung forward over the body at rest.
        float tail1Ry=Mth.sin(w-.6F)*.14F*go+Mth.sin(t*.06F+own-.5F)*.10F*still*(1-rest)+2.6F*rest;
        float tail2Ry=Mth.sin(w-1.5F)*.26F*go+Mth.sin(t*.05F+own-1.2F)*.16F*still*(1-rest)+.5F*rest;
        float tail2Rx=Mth.sin(w*2-1F)*.05F*go+.45F*rear;
        put(t1,rT1,(neck==null?3.5F:5.8F)*rest,0,0,(neck==null?1.35F:1.0F)*rear+.1F*rest,tail1Ry,0);
        put(t2,rT2,0,0,0,tail2Rx,tail2Ry,0);

        // THE LEGS: diagonal pairs; folded in the rest; spread in the rear; the sip's rake and the swipe on the left fore.
        float fold=-1.35F*rest,hindFold=1.35F*rest;
        float spread=.55F*rear;
        float foreSwing=s-.5F*rear+Mth.sin(w)*.12F*rear;
        put(fl,rFl,0,0,0,foreSwing+fold-rake(st.phase)*.9F*sip-swipe*1.3F,0,spread+swipe*.3F);
        put(fr,rFr,0,0,0,-foreSwing+fold,0,-spread);
        put(hl,rHl,0,lie,0,-s+hindFold,0,0);
        put(hr,rHr,0,lie,0,s+hindFold,0,0);
    }
}
