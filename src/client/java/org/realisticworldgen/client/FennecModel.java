package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;

/** SMALL FAUNA 2.28 (SF2-34 look C r4, installed by SF3 install card SF2-59). The FENNEC FOX, the way vanilla does cute (the fox kit,
 *  the cat, the rabbit): ten parts in vanilla's box economy, a head nearly as wide as the whole body is long (7 x 6 x 5 on a 5 x 5 x 6
 *  body), a short snout, two big flat ears (4 wide, 6 tall, ONE thick; their round tops are cut in the skin with alpha, a dark rim
 *  round a pink inner), short legs, and a bushy tail with a black tip. The head is carried tilted, a little to one side, which is most
 *  of what makes it look curious. The eyes are PAINTED flush on the head (one dark texel each); nothing bulges.
 *  <pre>
 *   body 5x5x6 > head 7x6x5 (snout 3x2x2, ear_l / ear_r 4x6x1) , tail 4x4x6 , leg0..leg3 2x4x2
 *  </pre>
 *  One 64 x 32 sheet serves every state: idle, walk, trot, ear swivel, dig, sit, sleep and pounce. */
public final class FennecModel extends EntityModel<FennecRenderState> {
    public static final int TEX_W=64,TEX_H=32;
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.WALK_DUTY,6F),
            TROT=new Gait.Cycle(Gait.Pattern.TROT,Gait.TROT_DUTY,9F);

    static final float BODY_Y=19.0F,HIP_Y=1.5F,LEG=4F,CLEAR=1.2F;
    /** Where the four hips are, fore-first-side, fore-second-side, hind-first-side, hind-second-side. Never a mirrored pair. */
    static final float[] HIP_X={1.5F,-1.55F,1.45F,-1.5F},HIP_Z={-1.8F,-1.75F,2.05F,2.0F};
    static final float HEAD_Y=-.5F,HEAD_Z=-2.5F,EAR_X=2.1F,EAR_Y=-2.4F,EAR_Z=-2.0F;
    static final int[][] LEG_UV={{42,16},{50,16},{42,22},{50,22}};

    private final ModelPart body,head,snout,tail;
    private final ModelPart[] ear=new ModelPart[2],leg=new ModelPart[4];
    private final Gait.Foot foot=new Gait.Foot();

    public FennecModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        head=body.getChild("head");
        snout=head.getChild("snout");
        tail=body.getChild("tail");
        ear[0]=head.getChild("ear_l");
        ear[1]=head.getChild("ear_r");
        for(int i=0;i<4;i++) leg[i]=body.getChild("leg"+i);
    }

    private static CubeListBuilder box(int u,int v,float x,float y,float z,int w,int h,int dd) {
        return CubeListBuilder.create().texOffs(u,v).addBox(x,y,z,w,h,dd);
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",box(0,16,-2.5F,-2.5F,-3,5,5,6),PartPose.offset(0,BODY_Y,0));
        // THE HEAD: 7 wide, 6 tall, 5 deep, pivoted at the middle of its back face.
        var head=body.addOrReplaceChild("head",box(0,0,-3.5F,-3,-5,7,6,5),PartPose.offset(0,HEAD_Y,HEAD_Z));
        head.addOrReplaceChild("snout",box(0,11,-1.5F,-1,-2,3,2,2),PartPose.offset(0,1.5F,-5));
        // THE EARS: 4 wide, 6 tall, ONE thick, pivoted at the bottom middle, sunk into the crown.
        head.addOrReplaceChild("ear_l",box(24,0,-2,-6,-.5F,4,6,1),PartPose.offsetAndRotation(EAR_X,EAR_Y,EAR_Z,-.1F,-.15F,.20F));
        head.addOrReplaceChild("ear_r",box(34,0,-2,-6,-.5F,4,6,1),PartPose.offsetAndRotation(-EAR_X,EAR_Y,EAR_Z+.2F,-.1F,.15F,-.20F));
        body.addOrReplaceChild("tail",box(22,16,-2,-2,0,4,4,6),PartPose.offsetAndRotation(0,-.8F,2.6F,-.2F,0,0));
        for(int i=0;i<4;i++) {
            body.addOrReplaceChild("leg"+i,box(LEG_UV[i][0],LEG_UV[i][1],-1,0,-1,2,(int)LEG,2),PartPose.offset(HIP_X[i],HIP_Y,HIP_Z[i]));
        }
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }

    private static float c(float v) {return Mth.clamp(v,0,1);}
    /** Piecewise-eased through (phase,value) pairs; the first phase is 0 and the last is 1. */
    static float key(float p,float... kv) {
        p-=Mth.floor(p);
        for(int i=0;i+3<kv.length;i+=2) {
            if(p<=kv[i+2]) return Mth.lerp(MobAnimations.ease((p-kv[i])/(kv[i+2]-kv[i])),kv[i+1],kv[i+3]);
        }
        return kv[kv.length-1];
    }
    /** An ear flick: mostly nothing, now and then a quick one, each ear on its own clock. */
    private static float flick(float t,float rate,float ph) {
        float v=Mth.sin(t*rate+ph)*Mth.sin(t*rate*.37F+ph*2.1F+1F);
        return Math.max(0,v-.45F)/.55F;
    }

    @Override public void setupAnim(FennecRenderState s) {
        super.setupAnim(s);
        float t=s.ageInTicks,own=s.individual*Mth.TWO_PI;
        float sit=c(s.sit),sleep=c(s.sleep),dig=c(s.dig),pounce=c(s.pounce),listen=c(s.listen);
        float pose=Math.max(Math.max(sit,sleep),Math.max(dig,pounce));
        float pos=s.walkAnimationPos;
        float drive=Gait.settle(Math.min(1,s.walkAnimationSpeed))*(1-pose);
        var cycle=s.fast>.5F?TROT:WALK;
        float still=1-drive,calm=still*(1-pose);
        float breath=MobAnimations.breathe(t,.14F,own)*(1-.5F*sleep);
        float side=Mth.sin(own)>=0?1:-1;
        float p=s.phase-Mth.floor(s.phase),turns=p*Mth.TWO_PI;
        float wp=pos/cycle.stride()*Mth.TWO_PI;

        // ---- the pounce: crouch, spring, flight, landing ----
        float pY=0,pPitch=0,pHead=0,pTail=0,pFore=0,pHind=0,air=0;
        if(pounce>0) {
            pY=key(p, 0,0, .14F,.6F, .30F,.9F, .42F,-1.6F, .56F,-6.0F, .70F,-5.4F, .82F,-5.0F, .92F,-2.2F, 1,0);
            pPitch=Mth.clamp(key(p, 0,0, .14F,.06F, .30F,.10F, .42F,-.30F, .56F,.05F, .70F,.60F, .82F,1.0F, .92F,.35F, 1,0),-.4F,1.0F);
            pFore=key(p, 0,0, .30F,.20F, .42F,-.85F, .56F,-1.15F, .70F,-1.0F, .82F,-1.2F, .92F,-.3F, 1,0);
            pHind=key(p, 0,0, .30F,0, .42F,.95F, .56F,.95F, .70F,.55F, .82F,-.2F, .92F,0, 1,0);
            pHead=key(p, 0,0, .30F,.12F, .42F,-.30F, .56F,.10F, .70F,.40F, .82F,.50F, .92F,.15F, 1,0);
            pTail=key(p, 0,0, .3F,.2F, .42F,-.3F, .6F,.6F, .8F,.2F, 1,0);
            air=key(p, 0,0, .34F,0, .46F,1, .84F,1, .94F,0, 1,0);
        }
        float scrape=Mth.sin(turns*3);

        // ---- the body ----
        float sink=Gait.sink(cycle,pos,4,LEG)*drive;
        body.y=BODY_Y+sink+.10F*breath*still+sit*.9F+sleep*2.4F+dig*.5F+pounce*pY;
        body.xRot=-sit*.62F+dig*(.28F+.05F*scrape)+pounce*pPitch;
        body.zRot=Gait.roll(cycle,pos,4)*.045F*drive;
        body.yRot=.06F*Mth.sin(t*.02F+own)*calm+side*.05F*(1-pose);

        // ---- the legs ----
        for(int i=0;i<4;i++) {
            boolean hind=i>=2;
            float stand=Gait.toGround(body.y,HIP_X[i],HIP_Y,HIP_Z[i],body.xRot,body.zRot,0);
            Gait.path(foot,cycle.phase(pos,i,4),cycle.duty(),cycle.reach()*drive,stand,CLEAR*drive);
            Gait.intoBody(foot,body.xRot);
            Gait.solveOne(foot,LEG,0);
            float rx=foot.upper,ry=HIP_Y+foot.slideY,rz=HIP_Z[i]+foot.slideZ;
            float wSit=hind?sit:0,wSleep=sleep,wDig=hind?0:dig,wAir=pounce*air;
            float free=Math.min(1,wSit+wSleep+wDig+wAir);
            float posed=0;
            if(free>0) {
                float aSit=-1.3F-body.xRot;
                float aSleep=hind?-1.45F:-1.2F;
                float aDig=(i==0?scrape:Mth.sin(turns*3+Mth.PI+.4F))*.9F-.35F;
                float aAir=hind?pHind:pFore;
                posed=(wSit*aSit+wSleep*aSleep+wDig*aDig+wAir*aAir)/(wSit+wSleep+wDig+wAir);
            }
            leg[i].xRot=Mth.lerp(free,rx,posed);
            leg[i].y=Mth.lerp(free,ry,HIP_Y);
            leg[i].z=Mth.lerp(free,rz,HIP_Z[i]);
            leg[i].zRot=sleep*(i%2==0?.14F:-.14F);
            if(free>0) {
                float ang=leg[i].xRot+body.xRot;
                float hipWorld=body.y+leg[i].y*Mth.cos(body.xRot)*Mth.cos(body.zRot)-leg[i].z*Mth.sin(body.xRot)
                        +HIP_X[i]*Mth.sin(body.zRot);
                float sole=hipWorld+LEG*Mth.cos(ang)+Math.abs(Mth.sin(ang));
                leg[i].y-=free*Math.max(0,sole-Gait.GROUND)/Math.max(.3F,Mth.cos(body.xRot));
            }
        }

        // ---- the head: counter the body, look about, carry the tilt, tuck into the flank ----
        float level=-body.xRot*.8F;
        float headPitch=.05F+.03F*breath+level+dig*.20F+pounce*pHead+sleep*.18F+listen*.05F+.04F*Mth.sin(wp*2)*drive;
        float headYaw=.20F*Mth.sin(t*.031F+own)*calm+sleep*side*1.0F+listen*.28F*Mth.sin(turns)+side*.10F*(1-pose);
        head.x=side*sleep*1.3F;
        head.y=HEAD_Y-sleep*.6F;
        head.z=HEAD_Z+sleep*.6F;
        head.xRot=headPitch+Mth.clamp(s.xRot,-40F,40F)*Mth.DEG_TO_RAD*(1-sleep)*(1-pounce);
        head.yRot=headYaw+Mth.clamp(s.yRot,-60F,60F)*Mth.DEG_TO_RAD*(1-sleep)*(1-pounce);
        // THE TILT: the head held a little over to one side, drifting a touch, and straightening as it moves off
        head.zRot=side*(.15F*(1-drive*.7F)*(1-pounce))+.05F*Mth.sin(t*.027F+own+1)*calm+listen*.12F*Mth.sin(turns+.6F)
                +side*sleep*.2F;
        snout.xRot=.06F*Mth.sin(t*.35F+own)*(1-pose)+dig*.14F*Mth.sin(turns*6);

        // ---- the ears: the whole point of the animal ----
        for(int e=0;e<2;e++) {
            ModelPart er=ear[e];
            float sgn=e==0?1:-1,ph=own+e*2.3F;
            float fl=flick(t,.083F+e*.011F,ph)*calm;
            float sw=.14F*Mth.sin(t*.045F+ph)*(1-listen)*(1-sleep);
            float lag=e==0?0:.5F;
            er.zRot=sgn*(.20F+sleep*.15F+dig*.2F+.05F*Mth.sin(t*.05F+ph)*calm+.10F*fl);
            er.yRot=-sgn*.15F*(1-sleep)+sgn*(sw+.35F*fl)+listen*.7F*Mth.sin(turns-lag)+sleep*Mth.PI;
            float root=-.10F-.40F*fl-listen*.25F+sleep*1.2F+.09F*Mth.sin(wp+e)*drive+pounce*.25F*(1-air);
            er.xRot=root-dig*.80F;
        }

        // ---- the tail ----
        tail.xRot=-.20F+.07F*breath+drive*.2F+sit*.9F+sleep*.45F+dig*.2F+pounce*pTail;
        tail.yRot=.16F*Mth.sin(t*.058F+own)*calm+.20F*Mth.sin(wp)*drive+side*sleep*2.0F+dig*.35F*Mth.sin(turns*3-.7F);
    }

}
