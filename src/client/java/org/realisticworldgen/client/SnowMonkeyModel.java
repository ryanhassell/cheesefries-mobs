package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.UvPack;

import java.util.List;

/** SMALL FAUNA 2.33 (SF2-61). The snow monkey (Japanese macaque), picked look B installed on the game's classes. FOURTEEN PARTS: head
 *  (with a flat muzzle plane, two ears), a deep chunky barrel, two arms and two forearms, two legs and two shins, a stub of a tail; with
 *  three thin overlays that are not the body: a snow CAP on the head, a snow MANTLE on the shoulders (grown by {@code snow}, their own
 *  white texel rows) and a flat EYELID over the painted eyes (so a bather's half-closed eyes are a texel layer). The eyes, the red face
 *  and the red rump patch are painted flush on the skin, never parts. One addition the look did not draw: the juvenile's SNOWBALL, a
 *  three-unit white cube on the ground in front of it (design 2.33), grown by {@code snowball}.
 *
 *  The posing is the look's: a primate's diagonal-sequence four-beat walk solved onto the ground, a sit upright on the rump (bathing,
 *  grooming, huddling) blended in by the entity's eased {@code sit}, the stand with its weight shifting, the bark overlay (head up, tail
 *  cocked, the muzzle opening), the shake overlay and the snow cap that builds on the head and then the shoulders. */
public final class SnowMonkeyModel extends EntityModel<SnowMonkeyRenderState> {
    public static final int TEX_W=64,TEX_H=64;
    /** The walk: a primate's DIAGONAL-SEQUENCE four-beat -- each hind foot lands, then the fore foot of the opposite side. */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.WALK_DUTY,8);
    /** The belly line of the body pivot and where the buried hips are (body-relative y); a leg is seven long from there. */
    static final float BELLY=19,HIP_Y=-2,LEN=7;
    static final float ARM_X=2.5F,ARM_Z=-3.5F,LEG_X=2F,LEG_Z=3.5F;
    /** The head of a juvenile against its body (a bigger head ratio). */
    static final float BABY_HEAD=1.28F;

    final ModelPart body,head,muzzle,lid,cap,mantle,earL,earR,tail,ball;
    final ModelPart[] arm=new ModelPart[2],fore=new ModelPart[2],leg=new ModelPart[2],shin=new ModelPart[2];
    private final List<ModelPart> all;
    private final List<ModelPart> blended;
    private final float[][] standPose,sitPose;
    private final Gait.Foot foot=new Gait.Foot();

    public SnowMonkeyModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        head=body.getChild("head");
        muzzle=head.getChild("muzzle");
        lid=head.getChild("lid");
        cap=head.getChild("cap");
        mantle=body.getChild("mantle");
        earL=head.getChild("ear_l");
        earR=head.getChild("ear_r");
        tail=body.getChild("tail");
        ball=root.getChild("ball");
        for(int s=0;s<2;s++) {
            String t=s==0?"_l":"_r";
            arm[s]=body.getChild("arm"+t);fore[s]=arm[s].getChild("fore"+t);
            leg[s]=body.getChild("leg"+t);shin[s]=leg[s].getChild("shin"+t);
        }
        all=root.getAllParts();
        blended=List.of(body,head,muzzle,tail,arm[0],arm[1],fore[0],fore[1],leg[0],leg[1],shin[0],shin[1]);
        standPose=new float[blended.size()][6];
        sitPose=new float[blended.size()][6];
    }

    public static LayerDefinition createBodyLayer() {
        var uv=new UvPack(TEX_W,TEX_H);
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        // THE BARREL: seven across, five deep, ten long -- chunky, and short for its width beside the fox's 6 x 6 x 11.
        var body=root.addOrReplaceChild("body",uv.box(-3.5F,-5,-5,7,5,10),PartPose.offset(0,BELLY,0));
        // A HEAD AS WIDE AS THE SHOULDERS, carried a half unit proud of the back, with a flat face on its front.
        var head=body.addOrReplaceChild("head",uv.box(-3.5F,-2.5F,-4,7,5,4),PartPose.offset(0,-3,-5));
        head.addOrReplaceChild("muzzle",uv.box(-2.5F,0,-1,5,2,1),PartPose.offset(0,.5F,-4));
        // The eyelid: a flat plane over the eye row, hung from the top of the row so scaling it down closes the eye.
        head.addOrReplaceChild("lid",uv.box(-2.5F,0,-4.06F,5,1,0),PartPose.offset(0,-.5F,0));
        // Two ears, set differently (never a mirrored pair): small round discs on the sides of the head.
        head.addOrReplaceChild("ear_l",uv.box(-.5F,-1,-1,1,2,2),PartPose.offsetAndRotation(4F,-1.2F,-1.5F,0,.30F,.30F));
        head.addOrReplaceChild("ear_r",uv.box(-.5F,-1,-1,1,2,2),PartPose.offsetAndRotation(-4F,-1.0F,-1.3F,0,-.25F,-.24F));
        // THE SNOW: a cap on the head and a mantle across the shoulders. Thin slabs, the white is theirs.
        head.addOrReplaceChild("cap",uv.box(-4,-1,-2.5F,8,1,5),PartPose.offset(0,-2.5F,-2));
        body.addOrReplaceChild("mantle",uv.box(-4,-1,-2.5F,8,1,5),PartPose.offset(0,-5,-2));
        // A STUB OF A TAIL.
        body.addOrReplaceChild("tail",uv.box(-1,-1,0,2,2,3),PartPose.offsetAndRotation(0,-3.5F,5,-.10F,.08F,0));
        // THE LIMBS hang from hips buried two units inside the barrel, so the lever is seven and a stride of eight can be
        // reached with feet that stay planted. The box stops at the elbow / the knee; the forearm and the shin hang from it.
        for(int s=0;s<2;s++) {
            float side=s==0?1:-1;
            String t=s==0?"_l":"_r";
            var arm=body.addOrReplaceChild("arm"+t,uv.box(-1,0,-1,2,4,2),
                    PartPose.offsetAndRotation(side*ARM_X,HIP_Y,ARM_Z+(s==0?0:.3F),0,side*.04F,0));
            arm.addOrReplaceChild("fore"+t,uv.box(-1,0,-1,2,3,2),PartPose.offset(0,4,0));
            var leg=body.addOrReplaceChild("leg"+t,uv.box(-1.5F,0,-1.5F,3,4,3),
                    PartPose.offsetAndRotation(side*LEG_X,HIP_Y,LEG_Z-(s==0?0:.2F),0,-side*.05F,0));
            leg.addOrReplaceChild("shin"+t,uv.box(-1,0,-1,2,3,2),PartPose.offset(0,4,0));
        }
        // THE SNOWBALL (juveniles): a white cube on the ground ahead of the hands; its net is the free block at 0,40 of the sheet.
        root.addOrReplaceChild("ball",CubeListBuilder.create().texOffs(0,40).addBox(-1.5F,-1.5F,-1.5F,3,3,3),PartPose.offset(0,22.5F,-9.5F));
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }

    private static float drop(float length,float back) {return length-Mth.sqrt(Math.max(.01F,length*length-back*back));}

    /** Which of the four feet is which in the pattern: the fore feet are swapped so a hind foot lands, then the OPPOSITE hand. */
    private static float footPhase(float pos,int leg) {return WALK.phase(pos,leg<2?1-leg:leg,4);}

    private static float smooth(float a,float b,float x) {float t=Math.clamp((x-a)/(b-a),0,1);return t*t*(3-2*t);}

    private void save(float[][] into) {
        for(int i=0;i<blended.size();i++) {
            var p=blended.get(i);
            into[i][0]=p.y;into[i][1]=p.z;into[i][2]=p.xRot;into[i][3]=p.yRot;into[i][4]=p.zRot;into[i][5]=p.x;
        }
    }

    @Override public void setupAnim(SnowMonkeyRenderState s) {
        super.setupAnim(s);
        all.forEach(ModelPart::resetPose);
        cap.visible=false;mantle.visible=false;lid.visible=false;ball.visible=false;
        float t=s.ageInTicks,own=s.individual*Mth.TWO_PI;
        float breath=Mth.sin(t*.075F+own);
        float speed=Math.min(1,s.walkAnimationSpeed);
        float drive=Gait.settle(speed),still=1-drive;
        float sit=Math.clamp(s.sit,0,1);
        float pos=s.walkAnimationPos;

        // ---- THE STAND / THE WALK (always computed; the sit is blended over it) ----
        walkOrStand(pos,drive,t,own,breath);
        // the bark and the shake lay over a standing animal
        float bark=0;
        if(s.alarm) {
            bark=Math.max(0,Mth.sin(t*.55F+own))*Math.max(0,Mth.sin(t*.09F+.3F));
            body.xRot+=-.16F*still;
            body.y+=-.5F*still;
            head.xRot+=-.34F+.05F*bark;
            tail.xRot=.9F;
            muzzle.yScale=1+.6F*bark;
            muzzle.y+=.7F*bark;
        }
        float ph=1-Math.clamp(s.shake,0,1);
        float snow=Math.clamp(s.snow,0,1);
        if(s.shake>.001F) {
            float decay=1-smooth(.1F,.9F,ph);
            float rattle=Mth.sin(ph*Mth.TWO_PI*5)*decay;
            body.yRot+=.30F*rattle;
            body.zRot+=.06F*Mth.sin(ph*Mth.TWO_PI*5+.7F)*decay;
            head.yRot=-.45F*rattle;
            head.zRot=.12F*Mth.sin(ph*Mth.TWO_PI*5+1.2F)*decay;
            body.y+=.5F*decay*Math.abs(Mth.sin(ph*Mth.TWO_PI*5));
            tail.yRot+=.5F*rattle;
            snow=Math.max(snow,1-smooth(.12F,.62F,ph));
        }

        // ---- THE SNOWBALL pushed along: the hands reach to it ----
        float ballSize=Math.clamp(s.snowball,0,1);
        if(ballSize>.02F) {
            float sz=.35F+.65F*ballSize;
            ball.visible=true;
            ball.xScale=ball.yScale=ball.zScale=sz;
            ball.y=24-1.5F*sz;
            ball.z=-9.5F-sz*.5F;
            ball.xRot=-pos*1.1F;
            arm[0].xRot-=.55F*ballSize;arm[1].xRot-=.45F*ballSize;
            fore[0].xRot-=.3F*ballSize;fore[1].xRot-=.35F*ballSize;
            head.xRot+=.18F*ballSize;
        }

        // ---- THE SIT: bathing, grooming, huddling, blended in over the stand ----
        float lidShut=0;
        if(sit>.001F) {
            save(standPose);
            all.forEach(ModelPart::resetPose);
            boolean cold=s.huddle||s.warmth>0&&!s.grooming&&s.bathe==0;
            float lean=cold?.55F:s.grooming?.85F:.9F;
            sit(lean,breath);
            if(cold) {
                arm[0].xRot=-1.15F;arm[1].xRot=-1.05F;
                arm[0].zRot=-.35F;arm[1].zRot=.35F;
                fore[0].xRot=-1.0F;fore[1].xRot=-1.15F;
                head.xRot=.65F;head.yRot=.2F*Mth.sin(t*.021F+own);
                float shiver=.012F*Mth.sin(t*1.9F);
                body.zRot+=shiver;head.zRot+=shiver*2;
                tail.xRot=-.4F;
                if(s.warmth>0) shelter(s.isBaby,s.warmth);
                lidShut=1;
            } else if(s.grooming) {
                tail.xRot=.75F;
                float turn=Math.clamp(s.groom,0,1)*Mth.TWO_PI*3;
                float pick=Mth.sin(turn*3);
                arm[0].xRot=-.45F+.30F*pick;
                fore[0].xRot=-.55F+.50F*pick;
                arm[1].xRot+=.08F*Mth.sin(turn+1.0F);
                head.xRot+=.22F+.05F*Mth.sin(turn*3+.4F);
                head.yRot=.30F+.08F*Mth.sin(turn);
            } else {
                tail.xRot=.75F;
                // hands resting under the surface, the head nodding slowly, never both alike
                arm[0].xRot+=.08F*Mth.sin(t*.05F);
                arm[1].xRot-=.06F*Mth.sin(t*.043F+1.2F);
                head.xRot+=.07F+.06F*Mth.sin(t*.021F+own);
                head.yRot=.16F*Mth.sin(t*.017F+own);
                lidShut=Math.clamp(s.bathe,0,1);
            }
            save(sitPose);
            for(int i=0;i<blended.size();i++) {
                var p=blended.get(i);
                p.y=Mth.lerp(sit,standPose[i][0],sitPose[i][0]);
                p.z=Mth.lerp(sit,standPose[i][1],sitPose[i][1]);
                p.xRot=Mth.lerp(sit,standPose[i][2],sitPose[i][2]);
                p.yRot=Mth.lerp(sit,standPose[i][3],sitPose[i][3]);
                p.zRot=Mth.lerp(sit,standPose[i][4],sitPose[i][4]);
                p.x=Mth.lerp(sit,standPose[i][5],sitPose[i][5]);
            }
            lidShut*=sit;
            if(cold&&s.warmth>0) {
                float lift=.72F*Mth.sin(Mth.PI*s.warmth);
                arm[0].y-=lift;
                arm[1].y-=lift;
            }
            // the overlays that are not blended stay where the stand left them: the cap and the lid are re-applied below
            muzzle.yScale=1;
        }

        // The ear flick is a thing every pose has: one ear at a time, never both.
        earL.zRot+=.3F*Mth.sin(t*.19F)*Math.max(0,Mth.sin(t*.043F+own));
        earR.zRot-=.24F*Mth.sin(t*.17F+1.7F)*Math.max(0,Mth.sin(t*.037F+2.4F));

        if(snow>.02F) {
            cap.visible=true;mantle.visible=true;
            // The cap builds first and the mantle follows; both spread as they thicken.
            float c=smooth(0,.55F,snow),m=smooth(.25F,1F,snow);
            cap.yScale=.5F+c*1.5F;cap.xScale=.55F+.45F*c;cap.zScale=.55F+.45F*c;
            mantle.visible=m>.02F;
            mantle.yScale=.5F+m*1.5F;mantle.xScale=.5F+.5F*m;mantle.zScale=.5F+.5F*m;
        }
        if(lidShut>.02F) {lid.visible=true;lid.yScale=lidShut;}
        // A juvenile has the head of a bigger animal.
        if(s.isBaby) {head.xScale=head.yScale=head.zScale=BABY_HEAD;}
    }

    /** Both face the same way. The adult uncurls its left arm beside the smaller
     * barrel while the youngster tucks its chin and leans into that arm. */
    private void shelter(boolean young,float warmth) {
        float t=smooth(0,1,warmth);
        head.yRot=Mth.lerp(t,head.yRot,young?.20F:-.12F);
        head.zRot+=t*(young?-.12F:.08F);
        if(young) {
            body.zRot-=.045F*t;
            body.y-=.16F*t;
            head.xRot+=.10F*t;
        } else {
            arm[0].xRot=Mth.lerp(t,arm[0].xRot,.68F);
            // Unfold across the youngster only after the elbow has passed its ear.
            arm[0].zRot=Mth.lerp(t*t*t,arm[0].zRot,-1.40F);
            fore[0].xRot=Mth.lerp(t,fore[0].xRot,-.06F);
            fore[0].zRot=1.45F*t;
        }
    }

    /** Stood on all fours and walking: the diagonal-sequence four-beat solved onto the ground, with the idle's life when it stops. */
    private void walkOrStand(float pos,float drive,float t,float own,float breath) {
        float still=1-drive;
        float turn=pos/WALK.stride()*Mth.TWO_PI;
        // The body sinks onto whichever leg can hold it highest, read from the footfalls (the fore feet are swapped for the sequence).
        float least=Float.MAX_VALUE,first=0,second=0;
        for(int i=0;i<4;i++) {
            float p=footPhase(pos,i);p-=Mth.floor(p);
            if(p>=WALK.duty()) continue;
            least=Math.min(least,drop(LEN,WALK.reach()*(p/WALK.duty()-.5F)));
            float load=Mth.sin(p/WALK.duty()*Mth.PI);
            if(i%2==0) first+=load; else second+=load;
        }
        if(least==Float.MAX_VALUE) least=drop(LEN,WALK.reach()/2);
        float sway=Mth.sin(t*.028F+own);
        body.y=BELLY+least*drive-breath*.14F*still;
        body.xRot=.03F;
        body.zRot=(first-second)/Math.max(.7F,first+second)*.035F*drive+sway*.015F*still;
        for(int l=0;l<4;l++) {
            boolean f=l<2;int s=l%2;
            ModelPart up=f?arm[s]:leg[s];
            float side=s==0?1:-1;
            float stand=Gait.toGround(body.y,side*(f?ARM_X:LEG_X),HIP_Y,f?ARM_Z:LEG_Z,body.xRot,body.zRot,0);
            Gait.path(foot,footPhase(pos,l),WALK.duty(),WALK.reach()*drive,stand,1.9F*drive);
            Gait.intoBody(foot,body.xRot);
            Gait.solve(foot,4,3,!f);
            up.xRot=foot.upper;
            (f?fore:shin)[s].xRot=foot.lower;
            up.zRot=Gait.againstRoll(body.zRot,HIP_Y,LEN);
        }
        // The stand's jitter, so the pose is never a mirror, and the weight shifting from hand to hand.
        arm[0].xRot+=.05F*still;arm[1].xRot-=.04F*still;leg[0].xRot-=.03F*still;leg[1].xRot+=.05F*still;
        fore[0].xRot-=.04F*still;fore[1].xRot+=.06F*still;shin[0].xRot+=.12F*still;shin[1].xRot+=.06F*still;
        arm[0].xRot+=Math.max(0,sway)*.14F*still;
        arm[1].xRot-=Math.max(0,-sway)*.12F*still;
        // The head is carried and nods against the body's step; the tail stub swings the other way.
        head.xRot=.05F+.07F*Mth.sin((turn/Mth.TWO_PI*2+.15F)*Mth.TWO_PI)*drive
                +still*(.04F+.12F*Mth.sin(t*.019F)+breath*.02F);
        head.yRot=.10F*Mth.sin(turn+own)*drive+still*.42F*Mth.sin(t*.024F-.9F+own);
        tail.xRot+=.10F*Mth.sin(turn*2-.8F)*drive+still*.10F*Mth.sin(t*.057F);
        tail.yRot+=.18F*Mth.sin(turn+1.0F)*drive+still*.25F*Mth.sin(t*.041F+own);
    }

    /** SAT UP on the rump: the body pitched about its rear-bottom edge so that edge stays on the floor, the legs folded forward and the
     *  hands hanging at the chest. {@code lean} is how upright (1 is about sixty degrees). */
    private void sit(float lean,float breath) {
        float s=.95F*lean;
        body.xRot=-s;
        // The rear-bottom edge of the barrel (z +5) is the part of the animal that sits on the floor.
        body.y=24-5*Mth.sin(s)-breath*.10F;
        // The feet are put ON THE FLOOR, forward of the hips and a little different each side: the knees come up, solved from where
        // the hip really is after the pitch.
        for(int k=0;k<2;k++) {
            float hipY=body.y+HIP_Y*Mth.cos(body.xRot)-LEG_Z*Mth.sin(body.xRot);
            foot.back=-(4.0F+.7F*k);foot.down=Math.max(.5F,24-hipY-.5F);
            Gait.intoBody(foot,body.xRot);
            Gait.solve(foot,4,3,true);
            leg[k].xRot=foot.upper;shin[k].xRot=foot.lower;
            leg[k].zRot=k==0?-.18F:.14F;
        }
        // The hands hang at the chest, a little forward of the body line.
        arm[0].xRot=s-.35F;arm[1].xRot=s-.20F;
        arm[0].zRot=.05F;arm[1].zRot=-.07F;
        fore[0].xRot=-.35F;fore[1].xRot=-.55F;
        // The head comes up off the body's pitch so it looks forward, not at the sky.
        head.xRot=s*.55F;
    }
}
