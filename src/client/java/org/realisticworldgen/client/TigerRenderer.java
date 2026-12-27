package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import java.util.HashMap;
import java.util.WeakHashMap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Tiger;

public final class TigerRenderer extends AgeableMobRenderer<Tiger,TigerRenderer.State,TigerRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"tiger");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main"),CUB=new ModelLayerLocation(ID,"cub");
    private static final Identifier[] SKIN=new Identifier[8];
    static {
        for(int i=0;i<8;i++)SKIN[i]=ID.withPath("textures/entity/tiger"+((i&4)!=0?"_taiga":"")
                +((i&2)!=0?"_young":"")+((i&1)!=0?"_asleep":"")+".png");
    }
    static void registerLayers() {
        ModelLayerRegistry.registerModelLayer(MAIN,TigerRenderer::a);
        ModelLayerRegistry.registerModelLayer(CUB,TigerRenderer::aYoung);
    }
    public TigerRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN),false),new Model(context.bakeLayer(CUB),true),.49F);
    }
    private static final int CROSSING=4;
    private record Edge(String action,float phase,boolean ground,int tick) {}
    private final WeakHashMap<Tiger,Waterline> crossings=new WeakHashMap<>();

    public static final class State extends LivingEntityRenderState {
        public String action="idle";
        public float phase;
        public boolean taiga,grounded;
        private final Edge[] edges=new Edge[CROSSING];
        private int count;
        private int now;
        private float partial;
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State s) {
        return SKIN[(s.taiga?4:0)+(s.isBaby?2:0)+(s.action.equals("sleep")?1:0)];
    }
    @Override public void extractRenderState(Tiger e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.taiga=e.taiga();
        s.grounded=e.onGround();
        crossings.computeIfAbsent(e,k->new Waterline()).sample(s,e.motion(),e.isInWater(),e.started(),e.tickCount,partial);
    }

    // Only the cat's own water flag crosses the bank. A hunt can stop and reset
    // ACT while the cat is still paddling, so keep that stroke's original clock.
    static final class Waterline {
        private final Edge[] edges=new Edge[CROSSING];
        private int count,lastTick,since;
        private boolean young,ground;
        private Tiger.Motion last;

        void sample(State s,Tiger.Motion action,boolean wet,int start,int tick,float partial) {
            if(wet)action=Tiger.Motion.SWIM;
            else if(action==Tiger.Motion.IDLE&&s.walkAnimationSpeed>.035F)action=Tiger.Motion.WALK;
            if(last==null||tick<lastTick||tick-lastTick>CROSSING||young!=s.isBaby) {
                count=0;
            } else {
                int keep=0;
                for(int i=0;i<count;i++)if(tick-edges[i].tick<CROSSING)edges[keep++]=edges[i];
                count=keep;
                if(wet!=(last==Tiger.Motion.SWIM)) {
                    // Fluid contact is sampled once per entity tick. Save the outgoing
                    // pose at that instant, including an unfinished pounce or swipe.
                    if(count>0&&edges[count-1].tick==tick)count--;
                    else edges[count++]=new Edge(last.key,phase(last,tick-since),ground,tick);
                } else if(wet)start=since;
            }
            last=action;lastTick=tick;since=start;young=s.isBaby;ground=s.grounded;
            s.action=action.key;
            s.phase=phase(action,s.ageInTicks-start);
            s.count=count;s.now=tick;s.partial=partial;
            if(count!=0)System.arraycopy(edges,0,s.edges,0,count);
        }

        private static float phase(Tiger.Motion action,float elapsed) {
            float phase=elapsed/action.period;
            return action.once?Math.clamp(phase,0,1):phase-(float)Math.floor(phase);
        }
    }
    interface Pose {void set(String state,float phase,float look);}
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart trunk;
        final Pose pose;
        private final PartPose[] ready;
        private final float[] target=new float[9*allParts().size()];
        Model(ModelPart root,boolean cub) {
            super(root);
            trunk=root.getChild(cub?"body":"chest");
            pose=poser(root,cub);
            if(cub)ready=null;
            else {
                // Both attacks start at the end of the grounded twenty-tick warning.
                pose.set("crouch_tell",0,0);
                contact.settle(trunk);
                ready=allParts().stream().map(ModelPart::storePose).toArray(PartPose[]::new);
                resetPose();
            }
        }
        private void release(float ticks) {
            // Keep live gaze and tail lash. Reach the authored pose by the earliest hit.
            if(ready==null||ticks>=2F)return;
            float t=ease(ticks*.5F);
            for(int i=0;i<ready.length;i++) {
                var part=allParts().get(i);
                var from=ready[i];
                part.y=Mth.lerp(t,from.y(),part.y);
                part.z=Mth.lerp(t,from.z(),part.z);
                part.xRot=Mth.lerp(t,from.xRot(),part.xRot);
            }
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float look=rad(Math.clamp(s.yRot,-54,54));
            draw(s.action,s.phase,look,s.grounded);
            if(s.count==0)return;
            boolean planted=s.grounded&&!s.action.equals("pounce");
            // The difference between successive eased weights belongs to the pose
            // between those edges, even if a shallow crossing reverses in one tick.
            for(int i=s.count-1;i>=0;i--) {
                var edge=s.edges[i];
                float w=weight(s,edge);
                if(w>=1)continue;
                if(i>0)w/=weight(s,s.edges[i-1]);
                int j=0;
                for(int k=0;k<allParts().size();k++) {
                    var p=allParts().get(k);
                    target[j++]=p.x;target[j++]=p.y;target[j++]=p.z;
                    target[j++]=p.xRot;target[j++]=p.yRot;target[j++]=p.zRot;
                    target[j++]=p.xScale;target[j++]=p.yScale;target[j++]=p.zScale;
                }
                draw(edge.action,edge.phase,look,edge.ground);
                j=0;
                for(int k=0;k<allParts().size();k++) {
                    var p=allParts().get(k);
                    p.setPos(Mth.lerp(w,p.x,target[j++]),Mth.lerp(w,p.y,target[j++]),Mth.lerp(w,p.z,target[j++]));
                    p.setRotation(Mth.lerp(w,p.xRot,target[j++]),Mth.lerp(w,p.yRot,target[j++]),Mth.lerp(w,p.zRot,target[j++]));
                    p.xScale=Mth.lerp(w,p.xScale,target[j++]);
                    p.yScale=Mth.lerp(w,p.yScale,target[j++]);
                    p.zScale=Mth.lerp(w,p.zScale,target[j++]);
                }
                planted&=edge.ground&&!edge.action.equals("pounce");
            }
            if(s.grounded&&!s.action.equals("pounce")) {
                // Keep shallow wading planted. On first bottom contact only lift a
                // buried paw, without dragging a finishing pounce down to the floor.
                float y=trunk.y;
                contact.settle(trunk);
                if(!planted)trunk.y=Math.min(y,trunk.y);
            }
        }
        private static float weight(State s,Edge edge) {
            return ease(Math.clamp((s.now-edge.tick+s.partial)/CROSSING,0F,1F));
        }
        private void draw(String action,float phase,float look,boolean grounded) {
            pose.set(action,phase,look);
            if(action.equals("pounce"))release(phase*Tiger.Motion.POUNCE.period);
            else if(action.equals("swipe"))release(phase*Tiger.Motion.SWIPE.period);
            if(grounded&&!action.equals("pounce"))contact.settle(trunk);
        }
    }
    /** name, parent ("" root), box x,y,z (from the pivot), w,h,d, pivot x,y,z (relative to the parent), rotation degrees. */
    private record P(String name,String parent,float x,float y,float z,float w,float h,float d,float px,float py,float pz,float rx,float ry,float rz) {}

    private static P p(String n,String par,float x,float y,float z,float w,float h,float d,float px,float py,float pz,float rx,float ry,float rz) {
        return new P(n,par,x,y,z,w,h,d,px,py,pz,rx,ry,rz);
    }

    /** An ear 2x2x1, .5 sunk, turned 30 degrees outward so the right view shows the dark back of the ear with its white spot. */
    private static P ear(String n,boolean right) {return p(n,"head",-1,-2,-.5F,2,2,1, right?-3F:3F,-3,-1F, 0,right?30:-30,right?-3:4);}

    private static final P[] A = {
        p("chest","",-5,9,0,10,9,7, 0,0,0, 0,0,0),
        p("body","chest",-4.5F,-4,-.5F,9,8,7, 0,13,7.5F, 0,0,0),
        p("haunch","chest",-5,9,14,10,8,6, 0,0,0, 0,0,0),
        p("neck","chest",-3.5F,-2.95F,-5.5F,7,6,6, 0,12,1.5F, 0,0,0),
        p("head","neck",-4,-3.5F,-4.5F,8,7,6, 0,-.5F,-4, 0,0,0),
        p("muzzle","head",-3,-.5F,-7.5F,6,2,4, 0,0,0, 0,0,0),
        p("jaw","head",-3,0,-4,6,2,4, 0,1.38F,-3.25F, 0,0,0),
        p("ruff","head",-5,-.62F,-.38F,10,4,2, 0,0,0, 0,0,0),
        ear("ear_r",true),ear("ear_l",false),
        p("leg_fr","chest",-2,-1,-2,4,9,4, -2.9F,16,3.5F, 0,0,0),
        p("leg_fl","chest",-2,-1,-2,4,9,4, 2.9F,16,3.5F, 0,0,0),
        p("leg_hr","haunch",-1.5F,-1,-2,3,9,4, -3.4F,16,17, 0,0,0),
        p("leg_hl","haunch",-1.5F,-1,-2,3,9,4, 3.4F,16,17, 0,0,0),
        p("tail","haunch",-1,-1,0,2,2,8, 0,10.5F,19, -50,0,0),
        p("tail_end","tail",-1,-1,-.5F,2,2,7, 0,0,7.5F, 35,0,0)};

    private static final P[] YOUNG = {
        p("body","",-2.5F,17,0,5,4,8, 0,0,0, 0,0,0),
        p("neck","body",-1.5F,-2.05F,-2.75F,3,4,3, 0,18,.75F, 0,0,0),
        p("head","neck",-3,-2.5F,-2.75F,6,5,4, 0,-.5F,-1.5F, 0,0,0),
        p("muzzle","head",-1.5F,.4F,-3.5F,3,2,1, 0,0,0, 0,0,0),
        p("ear_r","head",-1,-1,-.5F,2,1,1, -2,-2.25F,-.25F, 0,20,0),
        p("ear_l","head",-1,-1,-.5F,2,1,1, 2,-2.25F,-.25F, 0,-20,0),
        p("leg_fr","body",-1,0,-1,2,4,2, -1.4F,20,2, 0,0,0),
        p("leg_fl","body",-1,0,-1,2,4,2, 1.4F,20,2, 0,0,0),
        p("leg_hr","body",-1,0,-1,2,4,2, -1.4F,20,6.5F, 0,0,0),
        p("leg_hl","body",-1,0,-1,2,4,2, 1.4F,20,6.5F, 0,0,0),
        p("tail","body",-.5F,-.5F,-.5F,1,1,5, 0,18,7.5F, -45,0,0),
        p("tail_end","tail",-.5F,-.5F,0,1,1,2, 0,0,4.25F, 30,0,0)};

    public static LayerDefinition a() {return layer(A,128,64);}
    public static LayerDefinition aYoung() {return layer(YOUNG,64,32);}

    private static LayerDefinition layer(P[] rows,int tw,int th) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        defs.put("",mesh.getRoot());
        int u=0,v=0,shelf=0;
        for(P r:rows) {
            int fw=(int)(2*(r.d()+r.w())),fh=(int)(r.d()+r.h());
            if(u+fw>tw) {u=0;v+=shelf;shelf=0;}
            var cubes=CubeListBuilder.create().texOffs(u,v).addBox(r.x(),r.y(),r.z(),r.w(),r.h(),r.d());
            u+=fw;shelf=Math.max(shelf,fh);
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offsetAndRotation(r.px(),r.py(),r.pz(),(float)Math.toRadians(r.rx()),(float)Math.toRadians(r.ry()),(float)Math.toRadians(r.rz()))));
        }
        return LayerDefinition.create(mesh,tw,th);
    }

    /** How high the pivot of a leg (len below the pivot, half its depth) sits when the leg is pitched th and its low corner is on the ground. */
    private static float foldTop(float len,float half,float th) {
        return (float)(len*Math.cos(th)+half*Math.sin(Math.abs(th)));
    }

    private static float ease(float x) {return x*x*(3F-2F*x);}
    private static float rad(float deg) {return (float)Math.toRadians(deg);}

    public static Pose poser(ModelPart root,boolean cub) {
        ModelPart trunk=root.getChild(cub?"body":"chest");
        ModelPart barrel=cub?null:trunk.getChild("body"),haunch=cub?trunk:trunk.getChild("haunch");
        ModelPart neck=trunk.getChild("neck"),head=neck.getChild("head");
        ModelPart jaw=head.hasChild("jaw")?head.getChild("jaw"):null;
        ModelPart fr=trunk.getChild("leg_fr"),fl=trunk.getChild("leg_fl"),hr=haunch.getChild("leg_hr"),hl=haunch.getChild("leg_hl");
        ModelPart tail=haunch.getChild("tail"),tailEnd=tail.getChild("tail_end");
        ModelPart earR=head.getChild("ear_r"),earL=head.getChild("ear_l");
        float barrelY0=barrel==null?0F:barrel.y;
        float end0=tailEnd.xRot,tail0=tail.xRot,tailY0=tail.y,tailZ0=tail.z,earR0=earR.zRot,earL0=earL.zRot,headY0=head.y;
        float legY0=fr.y,foreZ0=fr.z,hindZ0=hr.z,frX0=fr.x,flX0=fl.x,hrX0=hr.x,hlX0=hl.x;
        // the leg below its pivot, and half its depth
        float legLen=cub?4F:8F,legHalf=cub?1F:2F,tailHalf=cub?.5F:1F,hindOut=cub?1.25F:1.75F;
        // Lower the shoulders four units during a stalk. At rest, settle the underside of the trunk on the ground
        float stalkDrop=cub?1.5F:4F,restDrop=cub?3F:6F;
        // the hip (the point the reared body turns about) and the brisket (the point the tilt of a tell turns about), in the trunk frame
        float hipY=cub?20F:16F,hipZ=cub?6.5F:17F,brY=cub?21F:18F,brZ=cub?2F:3.5F;
        float headLimit=rad(35),neckLimit=rad(25);
        return (state,phase,look)->{
            float t=phase*(float)(Math.PI*2),s=(float)Math.sin(t);
            float drop=0F,pitch=0F,fixY=0F,fixZ=0F,aFR=0F,aFL=0F,aHR=0F,aHL=0F,liftFL=0F;
            float neckX=0F,headX=0F,yaw=0F,tailRot=tail0,tailYaw=0F,endYaw=Float.NaN,hindFwd=0F,jw=0F,breath=0F,bob=0F,flickR=0F,flickL=0F,endCurve=end0;
            boolean lying=false,plant=false;
            switch(state) {
                case "walk" -> {aFR=-.38F*s;aFL=.38F*s;aHR=.38F*s;aHL=-.38F*s;neckX=.1F+(float)Math.sin(t*2)*.03F;headX=-.06F;tailYaw=s*.14F;bob=-(float)Math.abs(s)*.25F;}
                case "stalk","freeze","crouch_tell" -> {
                    drop=stalkDrop;plant=true;
                    float g=state.equals("stalk")?s:0F;
                    // the forelegs stay under the shoulders, the hind legs are bent back; the hips come 1.5 forward so the thigh stays inside the haunch
                    aFR=-rad(8F+10F*g);aFL=-rad(8F-10F*g);aHR=rad(20F-7F*g);aHL=rad(20F+7F*g);hindFwd=cub?.5F:1.5F;
                    neckX=rad(10);headX=-rad(8);tailRot=-.05F;endCurve=rad(12);tailYaw=s*.06F;breath=s*.01F;
                    if(state.equals("freeze")) {aFL=-rad(26);liftFL=cub?.5F:1F;tailYaw=0F;flickR=(float)Math.pow(Math.max(0,Math.sin(t*2)),6)*.3F;}
                    if(state.equals("crouch_tell")) {pitch=rad(3.4F);fixY=brY;fixZ=brZ;tailYaw=(float)Math.sin(t*2)*.75F;jw=rad(10);breath=(float)Math.sin(t*2)*.02F;}
                }
                case "pounce" -> {float e=ease(phase<.5F?phase*2F:2F-phase*2F);drop=-4.5F*e*(cub?.4F:1F);aFR=-1.35F*e;aFL=aFR;aHR=1.25F*e;aHL=aHR;neckX=-.1F*e;headX=-.05F*e;
                    tailRot=tail0*(1F-e);endCurve=rad(12)+(end0-rad(12))*(1F-e);jw=rad(12)*e;}
                case "gallop" -> {float c=(float)Math.cos(t);aFR=-.2F+.85F*s;aFL=-.2F+.85F*(float)Math.sin(t-.5F);aHR=.15F-.8F*(float)Math.sin(t-.3F);aHL=.15F-.8F*(float)Math.sin(t-.8F);
                    drop=-1.2F*Math.max(0F,c)*(cub?.4F:1F);pitch=rad(4)*s;fixY=hipY-2F;fixZ=hipZ*.5F;neckX=.12F-.06F*s;headX=-.1F;tailRot=-.25F+.1F*s;endCurve=rad(15);}
                case "swim" -> {aFR=rad(25)*s;aFL=-rad(25)*s;aHR=-rad(25)*s;aHL=rad(25)*s;neckX=-rad(15);headX=-rad(10);tailRot=-.1F;endCurve=rad(10);tailYaw=s*.25F;bob=s*.3F;}
                case "eat" -> {neckX=rad(28);headX=rad(14)+(float)Math.sin(t*2)*.05F;jw=rad(7)*(1F+(float)Math.sin(t*2));tailYaw=s*.12F;breath=s*.02F;}
                case "mark_tree" -> {pitch=-rad(60);fixY=hipY;fixZ=hipZ;aHR=rad(60);aHL=rad(60);aFR=-rad(40F+14F*s);aFL=-rad(40F-14F*s);
                    neckX=rad(20);headX=rad(26);tailRot=tail0+rad(52);tailYaw=s*.1F;}
                case "swipe" -> {float e=ease(phase<.35F?phase/.35F:Math.max(0F,1F-(phase-.35F)/.65F));aFR=-rad(70)*e;neckX=.04F;jw=rad(8)*e;tailYaw=s*.2F;
                    flickR=.2F*e;flickL=.2F*e;}
                case "look_left" -> {yaw=rad(60)+s*.03F;neckX=-.04F;tailYaw=s*.15F;breath=s*.02F;
                    flickL=(float)Math.pow(Math.max(0,Math.sin(t*2)),6)*.3F;}
                case "rest" -> {lying=true;drop=restDrop;neckX=-.08F+s*.03F;headX=.03F;yaw=.3F+s*.06F;breath=s*.04F;tailRot=0F;tailYaw=-rad(90)+s*.04F;endYaw=-rad(86)+s*.07F;}
                case "sleep" -> {lying=true;drop=restDrop;neckX=rad(8);headX=rad(6);yaw=.3F;breath=s*.05F;tailRot=0F;tailYaw=-rad(90);endYaw=-rad(88);}
                default -> {yaw=(float)Math.sin(t-.6F*(float)Math.PI)*.3F;neckX=(float)Math.sin(t*2)*.03F;tailYaw=s*.2F;breath=s*.025F;
                    flickR=(float)Math.pow(Math.max(0,Math.sin(t*2-.5)),6)*.3F;flickL=(float)Math.pow(Math.max(0,Math.sin(t*2+Math.PI-.5)),6)*.3F;}
            }
            // the trunk: sunk by drop, pitched about the point (fixY, fixZ) of its own frame, which stays where it is
            double cp=Math.cos(pitch),sp=Math.sin(pitch);
            trunk.xRot=pitch;
            trunk.y=drop+bob+(float)(fixY-(fixY*cp-fixZ*sp));
            trunk.z=(cub?-2.5F:-5F)+(float)(fixZ-(fixY*sp+fixZ*cp));
            // the breath widens the barrel (its top stays in the plane of the chest and haunch tops: no seam across the back)
            if(barrel!=null) barrel.xScale=1F+breath;
            // round 4: lying, the barrel (tucked 1 above the brisket) sags to the ground, its top line unmoved: no daylight under the belly
            if(barrel!=null) {barrel.yScale=lying?1.125F:1F;barrel.y=barrelY0+(lying?.5F:0F);}
            if(!lying&&!state.equals("mark_tree"))yaw+=look;
            // the neck carries the turn: .4 of the yaw, the head (local) .6, inside its limit
            neck.xRot=neckX;neck.yRot=Math.max(-neckLimit,Math.min(neckLimit,yaw*.4F));
            head.xRot=headX;head.yRot=Math.max(-headLimit,Math.min(headLimit,yaw*.6F));
            if(cub) head.y=headY0-breath*4F;
            if(jaw!=null) jaw.xRot=jw;
            fr.x=frX0;fl.x=flX0;hr.x=hrX0;hl.x=hlX0;
            fr.z=foreZ0;fl.z=foreZ0;hr.z=hindZ0-hindFwd;hl.z=hindZ0-hindFwd;
            fr.y=legY0;fl.y=legY0;hr.y=legY0;hl.y=legY0;
            tail.y=tailY0;tail.z=tailZ0;
            if(lying) {
                // the legs lie flat on the ground pointing forward (half their depth above it); the hind pair beside the flanks, one a little ahead
                float flat=-(float)(Math.PI/2),ly=24F-legHalf-drop;
                fr.xRot=flat;fl.xRot=flat;hr.xRot=flat;hl.xRot=flat;
                fr.y=ly;fl.y=ly;hr.y=ly;hl.y=ly;
                fl.z=foreZ0+(cub?.5F:1F);hl.z=hindZ0-(cub?.5F:1F);
                hr.x=hrX0-hindOut;hl.x=hlX0+hindOut;
                tail.y=24F-tailHalf-drop;
                // the tail lies across the rump, just clear of its rear face, and its end half turns forward along the right flank
                tail.z=tailZ0+tailHalf+(cub?.6F:1.1F);
            }
            else {
                fr.xRot=aFR;fl.xRot=aFL;hr.xRot=aHR;hl.xRot=aHL;
                if(plant) {
                    // the pivot of each leg is set so that its low corner is on the ground at its own pitch
                    fr.y=24F-foldTop(legLen,legHalf,aFR)-drop;fl.y=24F-foldTop(legLen,legHalf,aFL)-drop-liftFL;
                    hr.y=24F-foldTop(legLen,legHalf,aHR)-drop;hl.y=24F-foldTop(legLen,legHalf,aHL)-drop;
                }
            }
            tail.xRot=tailRot;
            tail.yRot=tailYaw;
            // the end half keeps its upward curve (35 from the base) when the tail hangs; held level it keeps 12; lying it curls on round the flank
            tailEnd.xRot=lying?0F:endCurve;tailEnd.yRot=Float.isNaN(endYaw)?tailYaw*.6F:endYaw;
            earR.zRot=earR0-flickR;earL.zRot=earL0+flickL;
        };
    }
}
