package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;

/** GOLD PASS (2026-11-10), the FENNEC FOX REMODEL (harness design/gold-pass/fennec-detail.md). A small, low, slim sand fox with a wedge
 *  face and ears taller than its head: 14 parts at DOUBLE texel density (every box twice its size in texels under a root scaled .5, as
 *  the pocket gopher and the vanilla rabbit do), on a typed 128 x 128 skin.
 *  <pre>
 *   body 5x4x7 (+ the throat 5x3x1 on its front, box [1]) > neck 4x1.5x4 > head 6x5x5 (snout 3x2x3, ear_l / ear_r two solid boxes: slab 5x5x1, tip 3x2x1 centred on it)
 *              , tail 3x3x3 > tail_end 4x4x5 , haunch_l / haunch_r 2x4x4 , leg0..leg3 2x5x2
 *  </pre>
 *  THE JOIN: the rear of the neck is 1 unit inside the body and its front 2 inside the head; the hinge of the head is on the axis of
 *  the neck, 1 inside its end and 1 inside the rear face of the head, so no pitch, yaw or roll opens daylight. Neck and head share
 *  every pitch and yaw 35 / 65. Numbers in this class are in UNITS (1/16 block); {@link #K} turns them into texels where a part is
 *  placed. Every state of the installed model is kept: idle, walk, trot, ear swivel, dig, sit, sleep and pounce. */
public final class FennecModel extends EntityModel<FennecRenderState> {
    public static final int TEX_W=128,TEX_H=128;
    /** Texels to the unit: the mesh is built twice the size under a root scaled 1/K. */
    public static final float K=2F;
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.WALK_DUTY,7F),
            TROT=new Gait.Cycle(Gait.Pattern.TROT,Gait.TROT_DUTY,10F);

    static final float BODY_Y=18.0F,HIP_Y=1.0F,LEG=5F,CLEAR=1.3F;
    /** Where the four hips are, fore-first-side, fore-second-side, hind-first-side, hind-second-side. Never a mirrored pair. */
    static final float[] HIP_X={1.3F,-1.35F,1.75F,-1.8F},HIP_Z={-2.3F,-2.25F,2.05F,2.0F};
    static final float NECK_Y=-.5F,NECK_Z=-2.5F,NECK_REST=-.5F,HEAD_Z=-3F,NECK_SHARE=.35F,HEAD_SHARE=.65F;
    static final float EAR_X=1.6F,EAR_Y=-3.75F,EAR_Z=-.9F;
    /** Redo round 17 (fresh judge on -v2-r4): the ears open into a V (yaw SPLAY, the cup turned out) and lean outward (ROLL), with a
     *  small forward rest PITCH so the backs face up and back, not down: from the right the two ears no longer line up into one
     *  cluster of four boards, and the backs catch the light. Was yaw .10, roll .20, pitch 0. */
    static final float EAR_SPLAY=.30F,EAR_ROLL=.27F,EAR_PITCH=-.08F;
    /** Redo round 15 (fresh judge round 3): the haunch top is SUNK 0.5 under the back (top at -1.4 against the body's -2) and the
     *  haunch pulled forward so its rear face is .05 inside the rump (z -.55 to 3.45 against the body's 3.5). At -.9 / 1 its top
     *  stood .1 under the back and half a unit out behind the rump and beside the flank: a pale outlined plate and a line across the
     *  back in every rear view. Now it shows only as a thigh on the flank, under the back line. */
    static final float HAUNCH_Y=-.4F,HAUNCH_Z=.45F;
    /** Round 3: the tail root is sunk so its top leaves the REAR face of the body just under the back line (at -1 its front edge stood
     *  half a unit through the back), and the brush is dropped so its top is level with the top of the root, not a step above it:
     *  from above the two were an outlined square between the rump and the tail. */
    /** Round 16 (fresh judge round 4): the brush DROOPED .25 off the root's line, so the last unit of the root, inside the brush, rose
     *  through the brush top and its rear face drew as a dark (then grey) stroke across the top in the back and rear three-quarter
     *  views. The brush now droops .10 off the root (BRUSH_DROOP) and its pivot is .15 higher, so the root's top stays a tenth of a
     *  unit under the brush top all the way to its end, and the step from the root's top to the brush's front edge is under .2. */
    static final float TAIL_Y=-.45F,BRUSH_Y=.30F,BRUSH_DROOP=-.10F;
    static final float SIT_DROP=.9F,SLEEP_DROP=3.8F;

    private final ModelPart rig,body,neck,head,snout,tail,tailEnd;
    private final ModelPart[] ear=new ModelPart[2],leg=new ModelPart[4],haunch=new ModelPart[2];
    private final Gait.Foot foot=new Gait.Foot();

    public FennecModel(ModelPart root) {
        super(root);
        rig=root.getChild("r");
        body=rig.getChild("body");
        neck=body.getChild("neck");
        head=neck.getChild("head");
        snout=head.getChild("snout");
        tail=body.getChild("tail");
        tailEnd=tail.getChild("tail_end");
        ear[0]=head.getChild("ear_l");
        ear[1]=head.getChild("ear_r");
        haunch[0]=body.getChild("haunch_l");
        haunch[1]=body.getChild("haunch_r");
        for(int i=0;i<4;i++) leg[i]=body.getChild("leg"+i);
    }

    /** Follow the animated muzzle, including the kit's larger head and longer snout. */
    void translateToMouth(PoseStack pose) {
        rig.translateAndRotate(pose);
        body.translateAndRotate(pose);
        neck.translateAndRotate(pose);
        head.translateAndRotate(pose);
        snout.translateAndRotate(pose);
        pose.translate(0F,K/16F,-3F*K/16F);
    }

    /** One box given in units and laid at double density; u, v are texels on the skin. */
    private static CubeListBuilder box(CubeListBuilder to,int u,int v,float x,float y,float z,float w,float h,float d) {
        return to.texOffs(u,v).addBox(x*K,y*K,z*K,w*K,h*K,d*K);
    }
    private static CubeListBuilder box(int u,int v,float x,float y,float z,float w,float h,float d) {
        return box(CubeListBuilder.create(),u,v,x,y,z,w,h,d);
    }
    private static PartPose at(float x,float y,float z) {return PartPose.offset(x*K,y*K,z*K);}
    private static PartPose at(float x,float y,float z,float rx,float ry,float rz) {return PartPose.offsetAndRotation(x*K,y*K,z*K,rx,ry,rz);}

    public static LayerDefinition createBodyLayer() {return layer(1F);}

    /** scale: 1 for the game (the renderer scales a kit itself); the studio draws the kit with its .55 in here. */
    public static LayerDefinition layer(float scale) {
        var mesh=new MeshDefinition();
        var rig=mesh.getRoot().addOrReplaceChild("r",CubeListBuilder.create(),PartPose.offset(0,24,0).withScale(scale/K));
        // REDO ROUND 8 (sheets -v2-r5), THE THROAT: the neck is pitched up .5, so its underside faces down AND forward; where it left
        // the chest under the chin (a third of a unit between the chest and the head's lower edge) it drew, in full shadow, as a hard
        // line across the chest from the front and as a dark slab at yaw 60. A skin cannot light a face turned down. The body now
        // carries a second box, the THROAT: 5 x 3 x 1, standing 1 proud of the chest, flush with the flanks and with the belly, its
        // top a tenth of a unit inside the neck's underside at its front edge and its front face under the rear of the head, so
        // that underside never faces open air at rest. Its own underside is the belly's plane carried a unit forward. (Rejected on
        // their sheets: 4.5 wide and sunk 1 in the chest: with the head turned 60 the neck swings three quarters of a unit to the
        // side and a dark triangle of its underside showed beside the box; 2 high, ending at hip height: in the sit the body is
        // pitched up and the box's own underside faced the front as a dark band across the chest. Considered and not built: the
        // neck deepened to 3.5. The neck is pitched, so its underside would still face the front, two units tall under the chin
        // instead of a third.) It is a box of the body, not a part: no pivot, share or animation changes.
        var body=rig.addOrReplaceChild("body",box(box(0,0,-2.5F,-2,-3.5F,5,4,7),0,38,-2.5F,-1,-4.5F,5,3,1),at(0,BODY_Y-24,0));
        // THE NECK: pivoted at its rear centre, 1 inside the front face of the body, rising forward
        // (Round 2: 2 high, not 4. At 4 its rear top corner stood through the back as an outlined rectangle and its underside hung
        // below the chin as a tilted plate in shadow; at 2 the rear is under the back and the underside is above the chin line, so the chest shows under the chin.)
        // (Round 3: 1.5 high and .75 lower. At 2 its top face left the BACK half a unit behind the shoulders and climbed to the head as
        // a pointed wedge over the back line in the side views; now the top leaves the FRONT face of the body just under the back line,
        // and the underside still ends at the chin line.)
        var neck=body.addOrReplaceChild("neck",box(0,22,-2,-.9F,-4,4,1.5F,4),at(0,NECK_Y,NECK_Z,NECK_REST,0,0));
        // THE HEAD: hinge 3 along the neck (1 inside its end), 1 inside the rear face of the head. The cheek ruff is typed on its sides
        // (round 2: the two cheek boxes read as pale slabs bolted to the head, so they are gone).
        var hd=box(48,0,-3,-3.75F,-4,6,5,5);
        var head=neck.addOrReplaceChild("head",hd,at(0,0,HEAD_Z,-NECK_REST,0,0));
        head.addOrReplaceChild("snout",box(32,22,-1.5F,-1,-3,3,2,3),at(0,-.25F,-3.5F));
        // THE EARS (round 5): a LEAF of three SOLID boxes in one plane, 1 thick, every texel opaque and every 1-wide edge face typed in
        // the coat, so an ear is a slab from the side. (Round 4 cut the outline of two boxes with alpha: a 1-thick box has no edge
        // face where its skin is cut, so from the side each ear drew as loose slivers.) Base 5 x 2, its lower half unit sunk in the
        // skull and its outer 2 units OVER THE SIDE of the head; mid 4 x 2, stepped in a unit on the inner side; tip 2 x 2, a unit in
        // from both sides. 5.5 units stand over a head 5 high (a unit shorter than round 4); the pair is still 10 wide over a head of 6.
        // (Rejected on its sheet: base 4, blade 5, tip 3. Wider in the middle than at the root, each ear drew as a plus sign.)
        // They stand UPRIGHT on the head and yawed .10 (round 4: laid .10 back and yawed .15): laid back, the backs faced the ground and
        // drew grey-olive from behind while the head beside them drew sand; raked .08 forward the cups faced the ground and drew dusky.
        // REDO ROUND 6: the three-box leaf (5, 4 stepped on one side, 2) drew as a tower with a 4-to-2 notch: antlers from the right,
        // the back and the rear three-quarter. Each ear is now TWO solid boxes, 1 thick: a slab 5 wide and 5 high (its lower half unit
        // sunk in the skull, its outer 2 units over the side of the head) and a tip 3 wide and 2 high centred on it: one step of one
        // unit a side and no notch. 6.5 units stand over the head; the pair is still 10 wide. Box order is the skin's: [0] slab, [1] tip.
        var el=box(box(0,68,-1.5F,-4.5F,-.5F,5,5,1),24,68,-.5F,-6.5F,-.5F,3,2,1);
        var er=box(box(0,80,-3.5F,-4.5F,-.5F,5,5,1),24,80,-2.5F,-6.5F,-.5F,3,2,1);
        head.addOrReplaceChild("ear_l",el,at(EAR_X,EAR_Y,EAR_Z,EAR_PITCH,-EAR_SPLAY,EAR_ROLL));
        head.addOrReplaceChild("ear_r",er,at(-EAR_X,EAR_Y,EAR_Z+.15F,EAR_PITCH,EAR_SPLAY,-EAR_ROLL));
        var tail=body.addOrReplaceChild("tail",box(56,22,-1.5F,-1.5F,0,3,3,3),at(0,TAIL_Y,3.0F,-.2F,0,0));
        tail.addOrReplaceChild("tail_end",box(92,0,-2,-2,0,4,4,5),at(0,BRUSH_Y,2,BRUSH_DROOP,0,0));
        body.addOrReplaceChild("haunch_l",box(80,22,-1,-1,-1,2,4,4),at(2,HAUNCH_Y,HAUNCH_Z));
        body.addOrReplaceChild("haunch_r",box(104,22,-1,-1,-1,2,4,4),at(-2,HAUNCH_Y,HAUNCH_Z));
        for(int i=0;i<4;i++) body.addOrReplaceChild("leg"+i,box(i*16,52,-1,0,-1,2,LEG,2),at(HIP_X[i],HIP_Y,HIP_Z[i]));
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }

    private static float c(float v) {return Math.clamp(v,0,1);}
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
        float pY=0,pPitch=0,pHead=0,pTail=0,pFore=0,pHind=0,air=0,pTuck=0;
        if(pounce>0) {
            pY=key(p, 0,0, .14F,.6F, .30F,.9F, .42F,-1.6F, .56F,-6.0F, .70F,-5.4F, .82F,-5.0F, .92F,-2.2F, 1,0);
            pPitch=Math.clamp(key(p, 0,0, .14F,.06F, .30F,.10F, .42F,-.30F, .56F,.05F, .70F,.60F, .82F,.9F, .92F,.35F, 1,0),-.4F,1.0F);
            pFore=key(p, 0,0, .30F,.20F, .42F,-.85F, .56F,-1.15F, .70F,-1.0F, .82F,-1.2F, .92F,-.3F, 1,0);
            pHind=key(p, 0,0, .30F,0, .42F,.95F, .56F,.95F, .70F,.55F, .82F,-.2F, .92F,0, 1,0);
            pHead=key(p, 0,0, .30F,.12F, .42F,-.30F, .56F,.10F, .70F,.40F, .82F,.50F, .92F,.15F, 1,0);
            pTail=key(p, 0,0, .3F,.2F, .42F,-.3F, .6F,.6F, .8F,.2F, 1,0);
            // Round 4: the legs stay the pounce's own until the body is back down (.94 gave them to the gait while the body was still 2
            // units up, and the gait slid both fore legs out of the body to reach the ground: two loose sticks under the animal at .92).
            air=key(p, 0,0, .34F,0, .46F,1, .97F,1, 1,0);
            // Redo round 6, THE DIVE: at .82 the body is pitched nose-down and the head, held level on its raised neck, met it at one
            // corner from the right. In the dive the neck drops into the line of the body and the head slides back along it, so the
            // rear of the head is 2 units inside the front of the body.
            pTuck=key(p, 0,0, .56F,0, .70F,.5F, .82F,1, .92F,.3F, 1,0);
        }
        float scrape=Mth.sin(turns*3);

        // ---- the body (by is in units, model space: the ground is 24) ----
        float sink=Gait.sink(cycle,pos,4,LEG)*drive;
        float by=BODY_Y+sink+.10F*breath*still+sit*SIT_DROP+sleep*SLEEP_DROP+dig*.5F+pounce*pY;
        body.y=(by-24)*K;
        body.xRot=-sit*.62F+dig*(.28F+.05F*scrape)+pounce*pPitch;
        body.zRot=Gait.roll(cycle,pos,4)*.045F*drive;
        body.yRot=.06F*Mth.sin(t*.02F+own)*calm+side*.05F*(1-pose);

        // ---- the legs ----
        for(int i=0;i<4;i++) {
            boolean hind=i>=2;
            float stand=Gait.toGround(by,HIP_X[i],HIP_Y,HIP_Z[i],body.xRot,body.zRot,0);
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
            float ly=Mth.lerp(free,ry,HIP_Y),lz=Mth.lerp(free,rz,HIP_Z[i]);
            leg[i].zRot=sleep*(i%2==0?.14F:-.14F);
            if(free>0) {
                float ang=leg[i].xRot+body.xRot;
                float hipWorld=by+ly*Mth.cos(body.xRot)*Mth.cos(body.zRot)-lz*Mth.sin(body.xRot)
                        +HIP_X[i]*Mth.sin(body.zRot);
                if(sleep>0) {
                    // The folded paw rolls onto its outer edge. Plant that corner through the whole fold.
                    double roll=leg[i].zRot;
                    double depth=(LEG*Math.cos(ang)+Math.abs(Math.sin(ang)))*Math.cos(roll)+Math.abs(Math.sin(roll));
                    ly-=(float)Math.max(0,hipWorld+depth-Gait.GROUND);
                } else {
                    float sole=hipWorld+LEG*Mth.cos(ang)+Math.abs(Mth.sin(ang));
                    ly-=free*Math.max(0,sole-Gait.GROUND)/Math.max(.3F,Mth.cos(body.xRot));
                }
            }
            leg[i].y=ly*K;
            leg[i].z=lz*K;
        }
        // ---- the haunches: they carry the tops of the hind legs ----
        for(int e=0;e<2;e++) {
            haunch[e].xRot=-sit*.35F+pounce*air*.3F*pHind;
            haunch[e].zRot=sleep*(e==0?.14F:-.14F);
            // Compress the curled thigh around its mount so its top stays tucked under the back.
            haunch[e].yScale=1F-.2F*sleep;
        }

        // ---- the neck and the head: counter the body, look about, carry the tilt, tuck into the flank ----
        float level=-body.xRot*.8F;
        float lookOn=(1-sleep)*(1-pounce);
        // The ears still swivel in sleep, but the resting chin no longer tips down with them.
        float headListen=listen*(1-sleep);
        // (Redo round 6: carried level, not .05 nose-down. A face tipped down is in shadow, in the game as in the studio, and drew
        // the whole front of the head grey-brown and darker than the chest. Rejected on its sheet: -.04, the underside of the head
        // showed from the front as a grey bar under the chin.)
        float pitch=.03F*breath+level+dig*.20F+pounce*pHead+sleep*.18F+headListen*.05F+.04F*Mth.sin(wp*2)*drive
                +Math.clamp(s.xRot,-40F,40F)*Mth.DEG_TO_RAD*lookOn;
        float yaw=.20F*Mth.sin(t*.031F+own)*calm+headListen*.28F*Mth.sin(turns)+side*.10F*(1-pose)
                +Math.clamp(s.yRot,-60F,60F)*Mth.DEG_TO_RAD*lookOn;
        neck.xRot=NECK_REST+NECK_SHARE*pitch+dig*.35F+sleep*.30F+pounce*pTuck*.45F;
        neck.yRot=NECK_SHARE*yaw+side*sleep*.5F;
        head.xRot=-NECK_REST+HEAD_SHARE*pitch-sleep*.15F;
        head.yRot=HEAD_SHARE*yaw+side*sleep*.5F;
        head.x=side*sleep*.8F*K;
        head.y=-sleep*.3F*K;
        head.z=(HEAD_Z+sleep*.4F+pounce*pTuck*3F)*K;
        // THE TILT: the head held a little over to one side, drifting a touch, and straightening as it moves off
        head.zRot=side*(.15F*(1-drive*.7F)*(1-pounce))+.05F*Mth.sin(t*.027F+own+1)*calm+headListen*.12F*Mth.sin(turns+.6F)
                +side*sleep*.2F;
        // Tuck the adult muzzle into the pale cheek fur. The kit keeps its original profile.
        snout.z=(s.isBaby?-3.5F:-2.75F)*K;
        snout.xRot=.06F*Mth.sin(t*.35F+own)*(1-pose)+dig*.14F*Mth.sin(turns*6);

        // ---- the ears: the whole point of the animal ----
        for(int e=0;e<2;e++) {
            ModelPart er=ear[e];
            float sgn=e==0?1:-1,ph=own+e*2.3F;
            float fl=flick(t,.083F+e*.011F,ph)*calm;
            float sw=.14F*Mth.sin(t*.045F+ph)*(1-listen)*(1-sleep);
            float lag=e==0?0:.5F;
            er.zRot=sgn*(EAR_ROLL+sleep*.15F+dig*.2F+.05F*Mth.sin(t*.05F+ph)*calm+.10F*fl);
            er.yRot=-sgn*EAR_SPLAY*(1-sleep)+sgn*(sw+.35F*fl)+listen*.7F*Mth.sin(turns-lag)+sleep*Mth.PI;
            float root=-.40F*fl-listen*.25F+sleep*1.2F+.09F*Mth.sin(wp+e)*drive+pounce*.25F*(1-air);
            er.xRot=EAR_PITCH*(1-dig)*(1-sleep)+root-dig*.80F;
            if(s.atDen&&!s.isBaby) {
                // Unfold the near ear first. Keep the chin tucked and the paws planted.
                float lift=sleep*(1-pounce)*(1-dig)*c(e==0?s.denLeft:s.denRight);
                er.xRot-=.88F*lift;
                er.zRot-=sgn*.13F*lift;
            }
        }

        // ---- the tail and its brush: the end follows, half as far and a quarter cycle late ----
        float tMove=.07F*breath+drive*.2F+sleep*.45F+dig*.2F+pounce*pTail;
        tail.xRot=-.20F+tMove+sit*.5F;
        tailEnd.xRot=BRUSH_DROOP+.5F*tMove+sit*.5F;
        tail.yRot=.16F*Mth.sin(t*.058F+own)*calm+.20F*Mth.sin(wp)*drive+side*sleep*1.2F+dig*.35F*Mth.sin(turns*3-.7F);
        tailEnd.yRot=.6F*(.16F*Mth.sin(t*.058F+own-.8F)*calm+.20F*Mth.sin(wp-Mth.HALF_PI)*drive+dig*.35F*Mth.sin(turns*3-1.5F))
                +side*sleep*1.0F;

        // ---- the kit: a big soft head, smaller ears and brush (the renderer scales the whole animal) ----
        if(s.isBaby) {
            head.xScale=head.yScale=head.zScale=1.25F;
            for(int e=0;e<2;e++) ear[e].xScale=ear[e].yScale=ear[e].zScale=.85F;
            tailEnd.xScale=tailEnd.yScale=tailEnd.zScale=.85F;
            // Round 16: shrunk about its pivot the brush's top fell under the root's top, which drew as a stroke across the brush
            // from behind; the kit's brush pivot is lifted .3 so the root stays inside it (the brush still covers the root below).
            tailEnd.y=BRUSH_Y-.30F;
        }
    }
}
