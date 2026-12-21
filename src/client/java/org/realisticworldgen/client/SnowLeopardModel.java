package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

import java.util.HashMap;

public final class SnowLeopardModel extends EntityModel<SnowLeopardRenderState> {
    public static final int TEX_W=64,ADULT_H=64,YOUNG_H=32;

    /** name, parent ("" root), box x,y,z (from the pivot), w,h,d, pivot x,y,z (relative to the parent), rotation degrees: the pick's row. */
    public record P(String name,String parent,float x,float y,float z,int w,int h,int d,float px,float py,float pz,float rx,float ry,float rz) {}
    private static P p(String n,String par,float x,float y,float z,int w,int h,int d,float px,float py,float pz,float rx,float ry,float rz) {
        return new P(n,par,x,y,z,w,h,d,px,py,pz,rx,ry,rz);
    }

    /** The picked look B, adult: SnowLeopardCandidates rows 70-82. */
    public static final P[] ADULT_ROWS = {
        p("chest","",-3.5F,-3,-4,7,6,8, 0,16.5F,-2.5F, 0,0,0),
        p("haunch","",-3,-2.5F,-3.5F,6,5,7, 0,15.5F,4.5F, 0,0,0),
        p("cranium","",-3,-2.5F,-1.5F,6,5,3, 0,16,-7, 0,0,0),
        p("muzzle","cranium",-1.5F,.5F,-3.25F,3,2,2, 0,0,0, 0,0,0),
        p("ear_l","cranium",-1,-2,-.5F,2,2,1, 2,-2,.5F, 0,0,8),
        p("ear_r","cranium",-1,-2,-.5F,2,2,1, -2,-2,.5F, 0,0,-12),
        p("fore_l","",-1.5F,0,-1.5F,3,6,3, 2.25F,18,-4, 0,0,0),
        p("fore_r","",-1.5F,0,-1.5F,3,6,3, -2.25F,18,-4, 0,0,0),
        p("hind_l","",-1.5F,0,-2,3,8,4, 2,16,5, 0,0,0),
        p("hind_r","",-1.5F,0,-2,3,8,4, -2,16,5, 0,0,0),
        p("tail0","",-1.5F,-1.5F,-1,3,3,7, 0,14.5F,7, -40,0,0),
        p("tail1","tail0",-1.5F,-1.5F,-.5F,3,3,6, 0,0,5.5F, 35,0,0),
        p("tail2","tail1",-1.5F,-1.5F,-.5F,3,3,5, 0,0,5, 45,0,0)};

    /** The picked cub (round 1, B), SnowLeopardCandidates rows 97-108. */
    public static final P[] YOUNG_ROWS = {
        p("body","",-2,-1.5F,-3,4,3,6, 0,20.5F,0, 0,0,0),
        p("cranium","",-2.5F,-2,-1.5F,5,4,3, 0,19.5F,-3.5F, 0,0,0),
        p("muzzle","cranium",-1.5F,0,-2.25F,3,2,1, 0,0,0, 0,0,0),
        p("ear_l","cranium",-1,-1,-.5F,2,1,1, 1.5F,-1.88F,1, 0,0,6),
        p("ear_r","cranium",-1,-1,-.5F,2,1,1, -1.5F,-1.88F,1, 0,0,-8),
        p("fore_l","",-1,0,-1,2,3,2, 1.5F,21,-1.5F, 0,0,0),
        p("fore_r","",-1,0,-1,2,3,2, -1.5F,21,-1.5F, 0,0,0),
        p("hind_l","",-1,0,-1,2,3,2, 1.5F,21,1.5F, 0,0,0),
        p("hind_r","",-1,0,-1,2,3,2, -1.5F,21,1.5F, 0,0,0),
        p("tail0","",-1,-1,-1,2,2,4, 0,20,3, -20,0,0),
        p("tail1","tail0",-1,-1,-.5F,2,2,3, 0,0,3, 25,0,0),
        p("tail2","tail1",-1,-1,-.5F,2,2,3, 0,0,2.5F, 20,0,0)};

    /** The layer of the pick's rows: SnowLeopardCandidates.layer, a shelf packer in row order (the typed skins were laid on this packing). */
    public static LayerDefinition layer(P[] rows,int tw,int th) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        defs.put("",mesh.getRoot());
        int u=0,v=0,shelf=0;
        for(P r:rows) {
            int fw=2*(r.d()+r.w()),fh=r.d()+r.h();
            if(u+fw>tw) {u=0;v+=shelf;shelf=0;}
            var cubes=CubeListBuilder.create().texOffs(u,v).addBox(r.x(),r.y(),r.z(),r.w(),r.h(),r.d());
            u+=fw;shelf=Math.max(shelf,fh);
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offsetAndRotation(r.px(),r.py(),r.pz(),(float)Math.toRadians(r.rx()),(float)Math.toRadians(r.ry()),(float)Math.toRadians(r.rz()))));
        }
        return LayerDefinition.create(mesh,tw,th);
    }
    public static LayerDefinition createBodyLayer() {return layer(ADULT_ROWS,TEX_W,ADULT_H);}
    public static LayerDefinition createCubLayer() {return layer(YOUNG_ROWS,TEX_W,YOUNG_H);}

    /** The periods of the idle's three channels, in ticks, before the per-cat stretch: breath, look, tail (pairwise coprime, so one cat's idle takes long to repeat). */
    public static final int[] IDLE_PERIODS={83,127,59};

    private final boolean cub;
    private final P[] rows;
    private final ModelPart torso,haunch,head,earL,earR,fl,fr,hl,hr,t0,t1,t2;

    public SnowLeopardModel(ModelPart root,boolean cub) {
        super(root);
        this.cub=cub;
        rows=cub?YOUNG_ROWS:ADULT_ROWS;
        torso=root.getChild(cub?"body":"chest");
        haunch=cub?null:root.getChild("haunch");
        head=root.getChild("cranium");
        earL=head.getChild("ear_l");earR=head.getChild("ear_r");
        fl=root.getChild("fore_l");fr=root.getChild("fore_r");hl=root.getChild("hind_l");hr=root.getChild("hind_r");
        t0=root.getChild("tail0");t1=t0.getChild("tail1");t2=t1.getChild("tail2");
    }

    private P row(String name) {
        for(var r:rows) if(r.name().equals(name)) return r;
        throw new IllegalArgumentException(name);
    }
    /** Height of the lowest face of a level box above the ground when standing. */
    private float bottom(String name) {var r=row(name);return 24F-(r.py()+r.y()+r.h());}
    /** The pivot y that puts a leg, hinged at {@code theta}, exactly on the floor: its lowest corner is {@code L cos + D/2 |sin|} under the pivot. */
    public static float floor(P leg,float theta) {
        return 24F-under(leg,theta);
    }
    /** How far the lowest corner of a leg hinged at {@code theta} is below its pivot. */
    private static float under(P leg,float theta) {
        return leg.h()*(float)Math.cos(theta)+leg.d()/2F*Math.abs((float)Math.sin(theta));
    }
    // Every value below is ADDED to the rest value the reset just restored, never accumulated across frames.
    @Override public void setupAnim(SnowLeopardRenderState s) {
        super.setupAnim(s);
        float ind=s.individual,t=s.ageInTicks;
        float breath=(float)Math.sin(t*6.2832F/(IDLE_PERIODS[0]*(1F+.1F*ind))+ind*6.28F);
        float look=(float)Math.sin(t*6.2832F/(IDLE_PERIODS[1]*(1F+.1F*ind))+.8F+ind*3.1F);
        float twitch=(float)Math.sin(t*6.2832F/(IDLE_PERIODS[2]*(1F+.1F*ind))-1F+ind*5F);
        float speed=Math.min(1F,s.walkAnimationSpeed*1.6F),pos=BabyWalk.pos(s.walkAnimationPos,s.isBaby);
        float flick=(float)Math.sin(t*.37F+ind*9F)*.05F;
        boolean flat=false;
        switch(s.pose) {
            case IDLE -> {
                head.xRot+=look*.03F;head.yRot+=look*.3F;
                tail(twitch*.06F,twitch*.08F,twitch*.1F);
                float up=-(breath*.5F+.5F)*.12F;torso.y+=up;if(haunch!=null) haunch.y+=up;
            }
            case WALK -> {
                float w=(float)Math.sin(pos*.8F)*.5F*speed;
                diagonal(w);
                head.xRot+=(float)Math.sin(pos*1.6F)*.03F*speed;
                // the heavy tail trails the legs by about an eighth of the cycle
                tail((float)Math.sin(pos*.8F-.75F)*.12F,(float)Math.sin(pos*.8F-1.25F)*.14F,(float)Math.sin(pos*.8F-1.75F)*.16F);
                float up=-Math.abs((float)Math.sin(pos*.8F))*.3F*speed;torso.y+=up;if(haunch!=null) haunch.y+=up;
            }
            case GALLOP -> {
                // the rotary gallop: the fore pair reaches, the hind pair drives a third of a cycle behind, the right of each pair a hair late
                float ph=pos*.9F;
                float a=(float)Math.sin(ph)*.95F*speed,a2=(float)Math.sin(ph-.3F)*.95F*speed,b=(float)Math.sin(ph-2F)*.95F*speed,b2=(float)Math.sin(ph-2.3F)*.95F*speed;
                fl.xRot+=a;fr.xRot+=a2;hl.xRot+=b;hr.xRot+=b2;
                float arch=(float)Math.sin(ph-1F)*.08F*speed;
                torso.xRot+=arch;if(haunch!=null) haunch.xRot-=arch;
                head.xRot+=-.1F+(float)Math.sin(ph-1F)*.05F*speed;
                t0.xRot+=.45F;t1.xRot-=.2F;tail((float)Math.sin(ph-.8F)*.1F,(float)Math.sin(ph-1.2F)*.12F,(float)Math.sin(ph-1.6F)*.14F);
                float up=-Math.abs((float)Math.sin(ph))*.9F*speed;torso.y+=up;if(haunch!=null) haunch.y+=up;head.y+=up;
            }
            case STALK -> {
                // the pick's stalk: belly low, the shoulders up, the tail low and level
                float drop=cub?1F:3.6F,fore=cub?-.85F:-1.42F,hind=cub?-.85F:-1.37F;
                sink(drop);
                fl.xRot+=fore;fr.xRot+=fore;hl.xRot+=hind;hr.xRot+=hind;
                float creep=(float)Math.sin(pos*.6F)*.12F*speed;fl.xRot+=creep;hr.xRot+=creep;fr.xRot-=creep;hl.xRot-=creep;
                head.xRot+=.12F;torso.xRot-=.04F;
                t0.xRot+=.3F;tail(twitch*.1F,twitch*.1F,twitch*.1F);
            }
            case CROUCH -> {
                // the last of the stalk, flat before the spring: lower than the stalk, the rump wagging, the tail still
                sinkBody(cub?1.2F:4.2F);
                plant(fl,"fore_l",cub?-.9F:-1.45F);plant(fr,"fore_r",cub?-.9F:-1.45F);plant(hl,"hind_l",cub?-.7F:-1.2F);plant(hr,"hind_r",cub?-.7F:-1.2F);
                head.xRot+=.12F;
                float wag=(float)Math.sin(t*.55F+ind*6F)*.1F;
                if(haunch!=null) haunch.yRot+=wag;else torso.yRot+=wag*.5F;
                t0.xRot+=.1F;tail(-wag*1.5F,-wag*2F,-wag*2.5F);
            }
            case POUNCE -> {
                // the spring: the forelegs reach, the hind legs trail, the body long and level, the tail straight out behind
                torso.xRot+=.12F;
                fl.xRot+=-1.2F;fr.xRot+=-1.05F;hl.xRot+=.85F;hr.xRot+=.95F;
                head.xRot+=.1F;
                t0.xRot=0F;t1.xRot=0F;t2.xRot=0F;
            }
            case LEAP -> {
                // the long leap: nose up, the forelegs tucked and the hind legs driving, the tail up as the balance
                torso.xRot-=.15F;
                fl.xRot+=-.8F;fr.xRot+=-.7F;hl.xRot+=.6F;hr.xRot+=.7F;
                head.xRot+=.12F;
                t0.xRot+=.5F;t1.xRot-=.15F;
            }
            case EAT -> {
                // belly nearly on the floor over the kill, the paws planted flat under the chin, the head down, a chew
                float belly=bottom(cub?"body":"chest")-.3F;
                torso.y+=belly;if(haunch!=null) haunch.y+=bottom("haunch")-.3F;
                head.y+=belly*.85F;t0.y+=belly;
                plant(fl,"fore_l",-1.2F);plant(fr,"fore_r",-1.1F);plant(hl,"hind_l",-1.0F);plant(hr,"hind_r",-.9F);
                head.xRot+=.95F+(float)Math.sin(t*.8F)*.06F;
                t0.xRot+=.5F;tail(twitch*.08F,twitch*.1F,twitch*.12F);
            }
            case REST,SLEEP -> {
                lie(s.pose==SnowLeopardRenderState.Pose.SLEEP?s.doze:0,breath,flick);
                if(s.recline<1)settle(s.recline,breath,look,twitch);
                flat=true;
            }
            case HISS -> {
                float h=s.hiss*s.hiss*(3F-2F*s.hiss);
                sinkBody((cub?.5F:1.4F)*h);
                plant(fl,"fore_l",.25F*h);plant(fr,"fore_r",.25F*h);
                head.xRot+=-.12F*h;head.yRot+=(float)Math.sin(t*1.7F)*.12F*h;
                earL.zRot+=.7F*h;earR.zRot-=.7F*h;flat=true;
                t0.xRot+=.4F*h;tail((float)Math.sin(t*.5F)*.3F*h,0F,0F);
            }
            case SWIPE -> {
                float sw=(float)Math.sin(t*.8F);
                sinkBody(cub?.5F:1.2F);
                fl.xRot+=-1.2F+sw*.4F;fl.zRot+=-sw*.5F;plant(fr,"fore_r",.2F);
                head.yRot+=.2F;earL.zRot+=.5F;earR.zRot-=.5F;flat=true;
                t0.xRot+=.3F;
            }
        }
        if(!flat) {earL.zRot+=flick;earR.zRot-=flick*.6F;}
        if(s.pose==SnowLeopardRenderState.Pose.SLEEP) {earL.zRot+=.18F*s.doze;earR.zRot-=.18F*s.doze;}
        if(!cub) {
            head.xScale=1.08F; head.yScale=1.01F; head.zScale=1.26F;
            earL.yScale=earR.yScale=.96F; earL.x+=.31F; earR.x-=.31F;
            var nose=head.getChild("muzzle");
            nose.xScale=1.16F; nose.yScale=.98F; nose.zScale=.84F;
            fl.xScale=fr.xScale=.91F; fl.zScale=fr.zScale=.95F;
            hl.xScale=hr.xScale=.93F; hl.zScale=hr.zScale=.94F;
        }
    }

    private void diagonal(float w) {fl.xRot+=w;hr.xRot+=w;fr.xRot-=w;hl.xRot-=w;}
    /** A leg hinged at {@code theta} with its lowest corner on the floor. */
    private void plant(ModelPart leg,String name,float theta) {leg.xRot=theta;leg.y=floor(row(name),theta);}
    private void tail(float a,float b,float c) {t0.yRot+=a;t1.yRot+=b;t2.yRot+=c;}
    /** The pick's belly-low drop: every mover goes down by {@code d} (the pick's {@code movers}, y only). */
    private void sink(float d) {
        sinkBody(d);fl.y+=d;fr.y+=d;hl.y+=d;hr.y+=d;
    }
    /** The body, head and tail lower by {@code d} while the legs stay for the caller to plant. */
    private void sinkBody(float d) {
        torso.y+=d;if(haunch!=null) haunch.y+=d;head.y+=d;t0.y+=d;
    }

    /** How far below the head's pivot the lowest corner of the cranium and the muzzle hang when the head is turned by pitch, yaw and roll (the model's own rotation order). */
    private float headDepth(float pitch,float yaw,float roll) {
        var m=new org.joml.Matrix3f().rotateZYX(roll,yaw,pitch);
        float low=-1e9F;
        var v=new org.joml.Vector3f();
        for(String n:new String[]{"cranium","muzzle"}) {
            P r=row(n);
            for(int i=0;i<8;i++) {
                v.set(r.x()+((i&1)==0?0:r.w()),r.y()+((i&2)==0?0:r.h()),r.z()+((i&4)==0?0:r.d()));
                m.transform(v);low=Math.max(low,v.y);
            }
        }
        return low;
    }

    /** THE LIE (rest and sleep), the named fix, re-posed after the pose judge's round: a sphinx, like a vanilla cat or fox lying down, and the FACE
     *  (the eyes and the pale muzzle, which carry the picked look) always shows. Chest and haunch on the floor; the forelegs hinged FORWARD and planted
     *  flat, slid forward so the paws show past the chest and past the muzzle (the left a little further than the right); the hind legs folded forward
     *  flat on the floor and slid outward, so they lie beside the haunch. REST: the head up over the paws, level, facing forward. SLEEP: the head
     *  lowered until its lowest corner sits on the paws, the nose a little down, turned a little toward the tail's side, the ears lowered. The tail
     *  lies flat on the floor from the haunch's rear corner round the camera-side flank ({@link #TAIL_SIDE}); its tip ends beside the forepaw, behind
     *  the muzzle's front and outside the paw, and the sleeper curls the tip one notch further in. Nothing is scaled; every part is on the floor or above it. */
    private void lie(float sleep,float breath,float flick) {
        float up=-(breath*.5F+.5F)*.1F;
        torso.y+=bottom(cub?"body":"chest")+up;
        if(haunch!=null) haunch.y+=bottom("haunch")+up;
        plant(fl,"fore_l",FORE_L);plant(fr,"fore_r",FORE_R);
        fl.z-=cub?CUB_PAW_FORWARD:PAW_FORWARD;fr.z-=(cub?CUB_PAW_FORWARD:PAW_FORWARD)-.5F;
        if(cub) {fl.x+=CUB_PAW_OUT;fr.x-=CUB_PAW_OUT;}
        plant(hl,"hind_l",HIND_L);plant(hr,"hind_r",HIND_R);
        float out=cub?CUB_HIND_OUT:HIND_OUT;hl.x+=out;hr.x-=out;
        // the top of the planted forepaw: the leg lies along the floor, its upper face half its depth above its axis
        float pawTop=24F-row("fore_l").d();
        if(sleep>0) {
            float pitch=SLEEP_PITCH*sleep,yaw=-TAIL_SIDE*(cub?CUB_SLEEP_YAW:SLEEP_YAW)*sleep;
            head.xRot+=pitch;head.yRot+=yaw;
            head.y=pawTop-headDepth(pitch,yaw,0F)+(cub?CUB_CHIN_IN:.2F)*sleep-(cub?.25F:.9F)*(1-sleep);
        } else {
            head.y=pawTop-headDepth(0F,0F,0F)-(cub?.25F:.9F);
        }
        P tail=row("tail0");
        float half=(cub?row("body").w():row("haunch").w())/2F;
        t0.y=24F-tail.h()/2F;t0.x=TAIL_SIDE*half;if(!cub) t0.z+=.5F;
        t0.xRot=0F;t1.xRot=0F;t2.xRot=0F;
        float[] rest=cub?CUB_TAIL_REST:TAIL_REST,deep=cub?CUB_TAIL_SLEEP:TAIL_SLEEP;
        t0.yRot=TAIL_SIDE*rest[0];
        t1.yRot=TAIL_SIDE*mix(rest[1],deep[1],sleep);
        t2.yRot=TAIL_SIDE*mix(rest[2],deep[2],sleep);
        earL.zRot+=flick*(1-sleep);earR.zRot-=flick*.6F*(1-sleep);
    }

    private static float mix(float a,float b,float t) {return a*(1-t)+b*t;}

    /** Lower from the breathing idle. Replant each rotating paw instead of interpolating its height. */
    private void settle(float t,float breath,float look,float twitch) {
        float up=-(breath*.5F+.5F)*.12F;
        torso.y=mix(torso.getInitialPose().y()+up,torso.y,t);
        if(haunch!=null)haunch.y=mix(haunch.getInitialPose().y()+up,haunch.y,t);
        head.y=mix(head.getInitialPose().y(),head.y,t);
        head.xRot=mix(look*.03F,head.xRot,t);
        head.yRot=mix(look*.3F,head.yRot,t);
        fold(fl,"fore_l",t);fold(fr,"fore_r",t);fold(hl,"hind_l",t);fold(hr,"hind_r",t);
        t0.x*=t;
        t0.y=mix(t0.getInitialPose().y(),t0.y,t);
        t0.z=mix(t0.getInitialPose().z(),t0.z,t);
        swing(t0,twitch*.06F,t);swing(t1,twitch*.08F,t);swing(t2,twitch*.1F,t);
    }
    private void fold(ModelPart paw,String name,float t) {
        paw.x=mix(paw.getInitialPose().x(),paw.x,t);
        paw.z=mix(paw.getInitialPose().z(),paw.z,t);
        plant(paw,name,paw.xRot*t);
    }
    private static void swing(ModelPart link,float yaw,float t) {
        link.xRot=link.getInitialPose().xRot()*(1-t);
        link.yRot=mix(yaw,link.yRot,t);
    }
    /** The lie's hinges. The forelegs forward (the right a little more upright), the hind legs folded forward flat. */
    public static final float FORE_L=-1.5F,FORE_R=-1.4F,HIND_L=-1.55F,HIND_R=-1.46F;
    /** How far the planted forelegs slide forward (so the paws show ahead of the muzzle) and the hind legs outward (so they lie beside the haunch);
     *  the cub's forepaws also sit a quarter unit out, so its head (as wide as its paw span) never shares a side plane with them. */
    private static final float PAW_FORWARD=1.5F,CUB_PAW_FORWARD=1.5F,CUB_PAW_OUT=.25F,HIND_OUT=.75F,CUB_HIND_OUT=.25F;
    /** The sleeper's head: nose a little down, turned a little toward the tail's side (the yaw's sign is the model's own: the face turns to the flank the tail lies on). Both small: the face still shows. */
    private static final float SLEEP_PITCH=.15F,SLEEP_YAW=.35F,CUB_SLEEP_YAW=.25F;
    /** The cub's rest chin is already on its paws, so its sleeper settles the chin this far down between them (the paws sit a quarter unit out, so no side plane is shared). */
    private static final float CUB_CHIN_IN=.75F;
    /** The side of the animal the tail curls round: +1 is its left (+x); -1, its right, is the flank the studio three-quarter view looks at. */
    private static final float TAIL_SIDE=-1F;
    /** The tail's three yaws (root, middle, tip), set by eye on the lie sheet from the three-quarter, the side and the front. */
    private static final float[] TAIL_REST={2.2F,.85F,.5F},TAIL_SLEEP={2.2F,.9F,.75F},CUB_TAIL_REST={2.2F,.7F,.5F},CUB_TAIL_SLEEP={2.2F,.8F,.7F};
}
