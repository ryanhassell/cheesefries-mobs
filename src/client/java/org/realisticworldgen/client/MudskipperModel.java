package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.realisticworldgen.client.mob.MobAnimations;

public final class MudskipperModel extends EntityModel<MudskipperRenderState> {
    static final float GROUND=24F,CHEST_Y=21F,DUTY=.6F,TAIL_BEND=.24F,FAN_TILT=.30F,FAN_ROLL=.22F;
    static final float SH_X=2.2F,SH_Y=-1.6F,SH_Z=-1.6F;              // the shoulder: under the head-chest junction
    static final float EYE_X=1.1F,EYE_Y=-3.5F,EYE_Z=-2.4F;           // the eye bumps: inside the crown, close set, 1.5 proud

    /** Ticks of the shows the entity runs: the display ({@code Mudskipper.DISPLAY_TICKS}), a peck, the slide into the water. */
    public static final int DISPLAY_TICKS=40,PECK_TICKS=14,SLIDE_TICKS=26;

    public static final class Pose {
        float chest=-.15F,body=0,tail=-.03F,tailYaw,caudal=.30F,caudalYaw,yaw,roll;   // chest, tail: WORLD; body: bend on the chest
        float head=.06F,headYaw,headRoll,jaw,gill;                                      // head: on the chest
        final float[] eyeSink=new float[2],eyeRoll={.05F,.08F};
        final float[] arm={.10F,.22F},splay={.08F,.13F},fan={.30F,.22F};
        float prop=1,air,spin,forward,reach=1,bank;
        float sail1=0,sail2=0,flutter;
    }

    static float bump(float x,float a,float b) {return x<=a||x>=b?0:Mth.sin((x-a)/(b-a)*Mth.PI);}
    static float smooth(float x,float a,float b) {return MobAnimations.ease((x-a)/(b-a));}
    static float pulse(float x,float sharp) {return x>0?(float)Math.pow(x,sharp):0;}

    /** The pose as numbers, pure over the state. */
    public static Pose pose(MudskipperRenderState s) {
        var p=new Pose();
        float t=s.ageInTicks,own=s.individual*Mth.TWO_PI,side=s.individual>.5F?1F:-1F;
        float breath=Mth.sin(t*.11F+own);
        boolean wet=s.isInWater;
        // ---- REST, and under every action: propped on the arms, the head level and looking about, the tail on the mud curled to
        //      one side with its tip trailing, the gills pumping (cheeks swell, the mouth works), an eye pulled down now and then
        p.chest+=.012F*breath;
        p.headYaw=.30F*Mth.sin(t*.045F+own)*(.6F+.4F*Mth.sin(t*.019F+own*2));
        p.head+=.06F*Mth.sin(t*.031F+own+2);
        p.headRoll=.05F*Mth.sin(t*.045F+own+1);
        p.gill=.5F+.5F*Mth.sin(t*.42F+own);
        p.jaw=.07F*pulse(Mth.sin(t*.42F+own+.8F),2);
        p.tailYaw=side*.14F+.10F*Mth.sin(MobAnimations.lag(t,3)*.06F+own);
        p.caudalYaw=side*.12F+.14F*Mth.sin(MobAnimations.lag(t,6)*.06F+own);
        p.caudal+=.08F*Mth.sin(t*.07F+own);
        for(int i=0;i<2;i++) {
            p.eyeSink[i]=bump(((t*.012F+own*.3F+i*.37F)%1F+1F)%1F,.0F,.06F);
            p.eyeRoll[i]+=.03F*Mth.sin(t*.05F+i*1.7F+own);
            p.arm[i]+=.03F*Mth.sin(t*(.04F+.01F*i)+own*(1+i));
        }
        float flick=pulse(Mth.sin(t*.021F+own*3+3.6F),10);
        p.sail1=.55F*flick;p.sail2=.25F*flick;
        p.flutter=Mth.sin(t*.35F+own);

        // ---- THE CRUTCH WALK: both arms swing forward together (a beat apart), PLANT, and the body is vaulted up and over them
        //      (the prop does the vault); in the swing the chest drops back onto its belly and the tail shoves
        float sp=wet?0:Math.clamp(s.walkAnimationSpeed,0,1);
        if(sp>0) {
            float c=s.walkAnimationPos;
            for(int i=0;i<2;i++) {
                float ci=c-.05F*i;
                float st=MobAnimations.stance(ci,DUTY),lf=MobAnimations.lift(ci,DUTY);
                p.arm[i]=Mth.lerp(sp,p.arm[i],Mth.lerp(st,-.70F,.40F));
                p.splay[i]+=sp*.30F*lf;
                p.fan[i]+=sp*.25F*lf;
            }
            float lf0=MobAnimations.lift(c,DUTY);
            p.prop=1-.85F*sp*lf0;
            p.headYaw=Mth.lerp(sp,p.headYaw,.10F*Mth.sin(Mth.TWO_PI*c));
            p.head+=sp*.06F*Mth.sin(Mth.TWO_PI*c+2F);
            p.tailYaw=Mth.lerp(sp,p.tailYaw,side*.10F+.42F*Mth.sin(Mth.TWO_PI*(c-.12F)));
            p.caudalYaw=Mth.lerp(sp,p.caudalYaw,.40F*Mth.sin(Mth.TWO_PI*(c-.30F)));
            p.yaw=sp*.07F*Mth.sin(Mth.TWO_PI*(c+.1F));
            p.roll=sp*.05F*Mth.sin(Mth.TWO_PI*c);
            p.sail1*=1-sp;p.sail2*=1-sp;
        }

        // ---- THE PECK at the mud: the head dips and the jaw snaps (the arms stay planted)
        if(s.peck>=0) {
            float q=s.peck,dip=bump(q,0,1);
            p.head+=.75F*dip;
            p.headYaw*=1-dip;
            p.jaw=Math.max(p.jaw,.38F*bump(q,.15F,.55F));
            p.sail1*=1-dip;
            p.gill=Mth.lerp(dip,p.gill,1);
        }

        // ---- THE HOP: the tail curls round to one side, SNAPS across, and the flick throws the fish clear; arms tucked back
        if(s.hop>=0) {
            float h=s.hop;
            float crouch=bump(h,0,.28F),air=bump(h,.24F,.78F),land=bump(h,.74F,.98F);
            float curl=h<.26F?MobAnimations.ease(h/.26F):(h<.42F?1-1.8F*MobAnimations.ease((h-.26F)/.16F):-.8F*(1-MobAnimations.ease((h-.42F)/.45F)));
            p.tailYaw=side*1.05F*curl;
            p.caudalYaw=side*.55F*curl;
            p.yaw=-side*.22F*curl;
            p.air=5.5F*air;
            float airT=Math.clamp((h-.24F)/.54F,0,1);
            p.spin=air>0?-.35F*Mth.cos(Mth.PI*airT)*air:0;
            p.chest+=.15F*crouch;
            p.prop=1-Math.max(air,land*.5F);
            for(int i=0;i<2;i++) {
                p.arm[i]=Mth.lerp(air,p.arm[i],1.15F+.1F*i);
                p.splay[i]=Mth.lerp(air,p.splay[i],.55F);
            }
            p.head+=-.15F*air+.10F*land;
            p.jaw=Math.max(p.jaw,.25F*air);
            p.sail1*=1-air;p.sail2=Mth.lerp(air,p.sail2,.4F);
            p.caudal+=.35F*air;
            p.roll=.12F*air*side;
        }

        // ---- THE DISPLAY: up on straightened, braced arms, the head thrown up, the mouth GAPING wide, both sails raised high and
        //      shimmering, the tail curled up
        if(s.display>=0) {
            float q=s.display;
            float up=MobAnimations.ease(q/.15F)*(1-MobAnimations.ease((q-.86F)/.14F));
            float gape=smooth(q,.14F,.28F)*(1-smooth(q,.78F,.92F));
            p.chest=Mth.lerp(up,p.chest,-.62F);
            p.head=Mth.lerp(up,p.head,-.12F+.04F*Mth.sin(q*Mth.TWO_PI*3));
            p.headYaw=Mth.lerp(up,p.headYaw,.14F*Mth.sin(q*Mth.TWO_PI*1.5F));
            p.jaw=Mth.lerp(gape,p.jaw,.92F+.08F*Mth.sin(q*Mth.TWO_PI*4));
            p.sail1=Mth.lerp(smooth(q,.04F,.18F)*(1-smooth(q,.88F,.99F)),p.sail1,1F);
            p.sail2=Mth.lerp(smooth(q,.10F,.26F)*(1-smooth(q,.84F,.97F)),p.sail2,1F);
            p.flutter=Mth.sin(t*.9F+own);
            p.arm[0]=Mth.lerp(up,p.arm[0],.30F);p.arm[1]=Mth.lerp(up,p.arm[1],.40F);
            p.splay[0]=Mth.lerp(up,p.splay[0],.14F);p.splay[1]=Mth.lerp(up,p.splay[1],.20F);
            p.caudal=Mth.lerp(up,p.caudal,.85F);
            p.tail=Mth.lerp(up,p.tail,-.10F);
            p.tailYaw=Mth.lerp(up,p.tailYaw,side*.25F+.25F*Mth.sin(q*Mth.TWO_PI*3));
            p.gill=Mth.lerp(up,p.gill,1);
            p.reach=Mth.lerp(up,1,1.3F);                       // the arms STRAIGHTEN: the front rises on them
            p.eyeSink[0]=p.eyeSink[1]=0;
        }

        // ---- BASKING in the shallows (the rest of a mudskipper that is in the water and not going anywhere): lower, the arms
        //      resting forward, the head up and scanning, the sails half open to the sun
        float bk=s.bask>=0?s.bask:(wet&&s.slide<0?(t/100F)%1F:-1F);
        if(bk>=0) {
            float b=bk;
            p.chest=-.30F+.01F*breath;p.body=0;
            p.arm[0]=-.55F;p.arm[1]=-.45F+.05F*Mth.sin(b*Mth.TWO_PI);
            p.head=-.10F+.04F*Mth.sin(b*Mth.TWO_PI*2);
            p.headYaw=.40F*Mth.sin(b*Mth.TWO_PI)+.08F*Mth.sin(t*.07F+own);
            p.sail1=.40F;p.sail2=.35F;
            p.flutter=.5F*Mth.sin(b*Mth.TWO_PI*6);
            p.gill=.5F+.5F*Mth.sin(b*Mth.TWO_PI*8);
            p.jaw=.10F*(.5F+.5F*Mth.sin(b*Mth.TWO_PI*8));
            p.tailYaw=side*.38F+.20F*Mth.sin(b*Mth.TWO_PI*2+.7F);
            p.eyeSink[1]=bump(b,.55F,.62F);p.eyeSink[0]=bump(b,.57F,.64F);
        }

        // ---- SWIMMING: the arms swept back along the flanks, the sails down, the body level, and the tail beating in a wave
        float sw=wet?Math.clamp(s.swim*2.5F,0,1):0;
        if(sw>0) {
            float b=s.beat;
            p.prop*=1-sw;
            p.chest=Mth.lerp(sw,p.chest,-.08F);
            for(int i=0;i<2;i++) {p.arm[i]=Mth.lerp(sw,p.arm[i],.95F+.05F*i);p.splay[i]=Mth.lerp(sw,p.splay[i],.9F);}
            p.tailYaw=Mth.lerp(sw,p.tailYaw,.50F*Mth.sin(b));
            p.caudalYaw=Mth.lerp(sw,p.caudalYaw,.45F*Mth.sin(b-.9F));
            p.yaw=Mth.lerp(sw,p.yaw,.10F*Mth.sin(b-.4F));
            p.headYaw=Mth.lerp(sw,p.headYaw,-.15F*Mth.sin(b));
            p.sail1*=1-sw;p.sail2*=1-.7F*sw;
            p.jaw=Math.max(p.jaw,.04F+.04F*Mth.sin(b*2));
        }

        // ---- THE SLIDE back into the water: a lean, a shove with both arms swept back, the tail flicking, nose first under
        if(s.slide>=0) {
            float q=s.slide;
            float lean=bump(q,0,.30F),go=smooth(q,.20F,.50F),dive=smooth(q,.45F,.85F);
            p.prop=1-go;
            p.air=1.4F*go;                                      // the shove lifts it clear: the dive happens in the water
            p.chest+=.15F*lean+.95F*dive;
            p.body+=.25F*dive;
            p.tail+=.30F*dive;
            p.head+=.08F*lean+.35F*dive;
            for(int i=0;i<2;i++) {p.arm[i]=Mth.lerp(go,p.arm[i],1.0F);p.splay[i]=Mth.lerp(go,p.splay[i],1.0F);}
            p.tailYaw+=.9F*Mth.sin(q*Mth.TWO_PI*3.2F)*(.3F+go);
            p.caudal+=.3F*go;
            p.sail1*=1-go;p.sail2*=1-go;
            for(int i=0;i<2;i++) p.eyeSink[i]=Math.max(p.eyeSink[i],dive);
        }

        // A flank dip after the slide. Fold the sails, draw in the fins,
        // blink and counterturn the tail. Swimming always has first call.
        if(wet&&s.bathDip>0&&s.slide<0&&s.hop<0&&s.display<0&&s.peck<0&&s.flee<=0) {
            float dip=s.bathDip*(1-sw);
            p.bank=side*.86F*dip;
            p.sail1*=1-dip;p.sail2*=1-dip;
            p.headRoll-=.14F*side*dip;
            p.headYaw*=1-dip;
            p.tailYaw-=side*.52F*dip;
            for(int i=0;i<2;i++) {
                p.eyeSink[i]=Math.max(p.eyeSink[i],dip);
                p.arm[i]=Mth.lerp(dip,p.arm[i],.72F);
                p.splay[i]=Mth.lerp(dip,p.splay[i],.76F);
            }
        }

        // ---- FLEEING and DRY: the sails go down (a fleeing fish is streamlined; a dry one droops), the gills labour
        float dry=Math.clamp(1-s.moist*2.5F,0,1);
        float low=Math.max(s.flee,.8F*dry);
        if(low>0) {
            p.sail1*=1-low;p.sail2*=1-.5F*low;
            p.head+=.04F*low;
            p.gill=Mth.lerp(dry,p.gill,.5F+.5F*Mth.sin(t*.9F+own));
        }
        return p;
    }

    // ------------------------------------------------------------------------------------------------ the layer

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var chest=root.addOrReplaceChild("chest",CubeListBuilder.create().texOffs(0,9).addBox(-2.5F,-5,-2,5,5,2),PartPose.offset(0,CHEST_Y,0));
        var head=chest.addOrReplaceChild("head",CubeListBuilder.create().texOffs(0,0).addBox(-3,-4,-4,6,4,5),PartPose.offset(0,-1,-2));
        head.addOrReplaceChild("jaw",CubeListBuilder.create().texOffs(22,0).addBox(-3,0,-4,6,1,4),PartPose.ZERO);
        head.addOrReplaceChild("throat",CubeListBuilder.create().texOffs(28,9).addBox(-2.5F,-1.1F,-2.9F,5,2,3),PartPose.offset(0,0,-.1F));
        head.addOrReplaceChild("eye_p",CubeListBuilder.create().texOffs(22,5).addBox(-1,-2,-1,2,2,2),PartPose.offset(EYE_X,EYE_Y,EYE_Z));
        head.addOrReplaceChild("eye_n",CubeListBuilder.create().texOffs(30,5).addBox(-1,-2,-1,2,2,2),PartPose.offset(-EYE_X,EYE_Y,EYE_Z));
        var body=chest.addOrReplaceChild("body",CubeListBuilder.create().texOffs(42,0).addBox(-2,-4,0,4,4,3),PartPose.ZERO);
        var tail=body.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(14,9).addBox(-1.5F,-3,-1,3,3,4),PartPose.offset(0,0,3));
        tail.addOrReplaceChild("caudal",CubeListBuilder.create().texOffs(20,17).addBox(0,-2.5F,0,0,4,3),PartPose.offset(0,-1.5F,3));
        for(int i=0;i<2;i++) {
            var arm=chest.addOrReplaceChild(i==0?"arm_p":"arm_n",CubeListBuilder.create().texOffs(i==0?44:52,9).addBox(-1,0,-1,2,3,2),
                    PartPose.offset(i==0?SH_X:-SH_X,SH_Y,SH_Z));
            arm.addOrReplaceChild("fan",CubeListBuilder.create().texOffs(i==0?0:10,17).addBox(i==0?-1:-2,0,-2.5F,3,0,3),PartPose.offset(0,3.1F,0));
        }
        // the two sails sit a hair either side of the midline, so where they overlap neither fights the other for the same depth
        chest.addOrReplaceChild("dorsal1",CubeListBuilder.create().texOffs(26,17).addBox(0,-6,0,0,6,5),PartPose.offset(-.03F,-3.9F,-1.5F));
        body.addOrReplaceChild("dorsal2",CubeListBuilder.create().texOffs(36,17).addBox(0,-4,0,0,4,5),PartPose.offset(.03F,-2.7F,1.5F));
        return LayerDefinition.create(mesh,64,32);
    }

    // ------------------------------------------------------------------------------------------------ the model

    final ModelPart chest,head,jaw,throat,body,tail,caudal,dorsal1,dorsal2;
    final ModelPart[] eye=new ModelPart[2],arm=new ModelPart[2],fan=new ModelPart[2];
    /** The prop angle the last frame solved to (a test seam and a debugging number). */
    public float lastProp;

    public MudskipperModel(ModelPart root) {
        super(root);
        chest=root.getChild("chest");head=chest.getChild("head");jaw=head.getChild("jaw");throat=head.getChild("throat");
        body=chest.getChild("body");tail=body.getChild("tail");caudal=tail.getChild("caudal");
        dorsal1=chest.getChild("dorsal1");dorsal2=body.getChild("dorsal2");
        eye[0]=head.getChild("eye_p");eye[1]=head.getChild("eye_n");
        arm[0]=chest.getChild("arm_p");arm[1]=chest.getChild("arm_n");
        fan[0]=arm[0].getChild("fan");fan[1]=arm[1].getChild("fan");
    }

    static float worldY(float x,float y,float z,ModelPart... chain) {
        var ps=new PoseStack();
        for(var part:chain) part.translateAndRotate(ps);
        return ps.last().pose().transformPosition(new Vector3f(x/16F,y/16F,z/16F),new Vector3f()).y*16F;
    }

    /** The lowest point of the fish (y down, so the largest) leaving out the arms. */
    float bodyLow() {
        float low=-1e9F;
        for(float x:new float[] {-2.5F,2.5F}) {low=Math.max(low,worldY(x,0,0,chest));low=Math.max(low,worldY(x,0,-2,chest));}
        for(float x:new float[] {-3,3}) {
            low=Math.max(low,worldY(x,1,-4,chest,head,jaw));low=Math.max(low,worldY(x,1,0,chest,head,jaw));
            low=Math.max(low,worldY(x,0,-4,chest,head));low=Math.max(low,worldY(x,0,1,chest,head));
        }
        for(float x:new float[] {-2,2}) {low=Math.max(low,worldY(x,0,0,chest,body));low=Math.max(low,worldY(x,0,3,chest,body));}
        for(float x:new float[] {-1.5F,1.5F}) {low=Math.max(low,worldY(x,0,0,chest,body,tail));low=Math.max(low,worldY(x,0,3,chest,body,tail));}
        for(float z:new float[] {0,3}) for(float y:new float[] {-2.5F,1.5F}) low=Math.max(low,worldY(0,y,z,chest,body,tail,caudal));
        return low;
    }
    float armLow(int i) {
        float low=-1e9F,x0=i==0?-1:-2;
        for(float x:new float[] {x0,x0+3}) for(float z:new float[] {-2.5F,.5F}) low=Math.max(low,worldY(x,0,z,chest,arm[i],fan[i]));
        for(float x:new float[] {-1,1}) for(float z:new float[] {-1,1}) low=Math.max(low,worldY(x,3,z,chest,arm[i]));
        return low;
    }
    /** The trunk is one piece: the body follows the chest (a small bend only), the tail bends at its joint by TAIL_BEND at
     *  most toward lying flat, the head rides the chest. The fans are laid back near flat on the mud whatever the arm does. */
    void pitches(Pose p,float v) {
        float c=p.chest+v,b=Math.clamp(p.body,-.05F,.30F);
        chest.xRot=c+p.spin;body.xRot=b;
        tail.xRot=Math.clamp(p.tail-c-b,-TAIL_BEND,TAIL_BEND);
        head.xRot=p.head;
        for(int i=0;i<2;i++) {
            float sg=i==0?1:-1;
            fan[i].xRot=-(chest.xRot+arm[i].xRot)-FAN_TILT;
            fan[i].zRot=sg*p.splay[i]-sg*FAN_ROLL;
        }
    }
    void place(Pose p) {chest.y=CHEST_Y;chest.y+=GROUND-p.air-bodyLow();}

    @Override public void setupAnim(MudskipperRenderState s) {
        super.setupAnim(s);
        var p=pose(s);
        chest.yRot=p.yaw;chest.zRot=p.roll;chest.z=p.forward;
        head.yRot=p.headYaw;head.zRot=p.headRoll;head.xScale=1+.05F*p.gill;
        jaw.xRot=p.jaw;throat.xRot=.5F*p.jaw;
        tail.yRot=p.tailYaw;caudal.xRot=p.caudal;caudal.yRot=p.caudalYaw;
        for(int i=0;i<2;i++) {
            float sg=i==0?1:-1;
            eye[i].y=EYE_Y+1.5F*p.eyeSink[i];eye[i].zRot=sg*p.eyeRoll[i];
            arm[i].xRot=p.arm[i];arm[i].yScale=p.reach;arm[i].zRot=-sg*p.splay[i];
            fan[i].yRot=sg*p.fan[i];
        }
        // a sail is lowered the way a fin is: its rays lean back and it shortens toward its root (never swung through the back)
        dorsal1.xRot=Mth.lerp(p.sail1,-.78F,.04F)+.06F*p.flutter*p.sail1;
        dorsal1.yScale=Mth.lerp(p.sail1,.82F,1F);
        dorsal2.xRot=Mth.lerp(p.sail2,-.16F,.02F)+.04F*Mth.sin(p.flutter*1.7F+1)*p.sail2;
        dorsal2.yScale=Mth.lerp(p.sail2,.58F,1F);
        // THE PROP: tail on the mud, then pitch the front until the lower fan meets the mud (Newton on the prop angle). With the
        // prop off (swimming, a skip, the slide) there is nothing to solve.
        float target=GROUND-p.air,v=0;
        if(p.prop>.02F) for(int k=0;k<8;k++) {
            pitches(p,v);place(p);
            float f=Math.max(armLow(0),armLow(1))-target;
            if(Math.abs(f)<.01F) break;
            pitches(p,v+.02F);place(p);
            float d=(Math.max(armLow(0),armLow(1))-target-f)/.02F;
            if(Math.abs(d)<1e-3F) break;
            v=Math.clamp(v-f/d,-.9F,.7F);
        }
        lastProp=v;
        // Solve the ordinary stance first. During a dip the lower flank
        // takes the weight, so the opposite fin can come off the bed.
        chest.zRot+=p.bank;
        pitches(p,v*p.prop);place(p);
        // nothing ever goes through the mud: an arm swinging low lifts the whole fish rather than sinking into the floor
        float over=Math.max(armLow(0),armLow(1))-(GROUND-p.air);
        if(over>0) chest.y-=over;
    }
}
