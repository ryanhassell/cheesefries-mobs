package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.VicunaRenderState.Pose;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;

import java.util.HashMap;

/** MORE FAUNA MF-I10 (design/more-fauna/vicuna.md 9 and 10; the picked look is look A of MF-L10, {@code mf/l10} d9204ad2d, adult and cria,
 *  COPIED: every box, pivot and rest pose below is the candidate's {@code VicunaCandidates} A and A_YOUNG row for row).
 *  The VICUNA: a light cinnamon camelid, ten parts in vanilla's box economy, ONE leaning neck.
 *  <pre>
 *   body 6x6x14 (h7..h13, the whole back line, level)      neck 3x8x3 (rooted 2 into the chest, leans 27 degrees) > head 4x4x6 (10 down) > ears 4x3x1 (ONE
 *   alpha-cut plane through the head, two points)           bib 4x7x1 (the only fur plane)      fore_l fore_r hind_l hind_r 2x9x2 (hips buried 2)    tail 2x3x1
 *  </pre>
 *  The cria is its own build (64 x 32): body 4x3x6, neck 2x4x2, head 3x3x4, ears 3x3x1, bib 2x3x1, legs 2x6x2, tail 1x2x1; the same part names.
 *  Zero-thick parts: none (the plane parts are one unit thick: ears, bib, tail), so the flat-part rule has nothing to fix.
 *
 *  Every {@link Pose} of the render contract is drawn here, from the pose alone (the contract carries no eased amounts, so a change of pose
 *  is a cut): IDLE (the breath, the cud chewed, an ear flick), WALK (lateral sequence), PACE (lateral pairs, rolling a little),
 *  GALLOP, GRAZE, DRINK, WATCH (head up, ears forward, still), ALARM (neck up, head thrown high, ears forward, held), DUST_ROLL (kneel, roll
 *  onto the side, kick, rise, looped on the clock because the pose has no start time), KUSH (legs folded under), SLEEP (kush, the neck lowered
 *  forward, the head down). Every part rides the body as one rigid group ({@link #put}); the legs are solved by {@link Gait#solveOne} with their
 *  hips buried in the body, so a planted foot is dead still. */
public final class VicunaModel extends EntityModel<VicunaRenderState> {
    public static final float G=24F;
    public static final int TEX_W=64,ADULT_TEX_H=64,CRIA_TEX_H=32;

    /** One rig's numbers, written once for the layer and the animation (model units, y runs DOWN, the ground is y 24). */
    public record Rig(boolean cria,float neckY,float neckZ,float neckLen,float headY,float legLen,float hipY,float hipX,float foreZ,float hindZ,
                      float bodyTop,float bodyBottom,float halfLen,float bibY,float tailY,float tailZ,float scale) {
        public float centerY() {return (bodyTop+bodyBottom)/2F;}
    }
    /** The adult: body y 11..17 (h13..h7), neck pivot h11, legs 9 from h9. */
    public static final Rig ADULT=new Rig(false,G-11,-5.5F,8,-8,9,G-9,1.75F,-5,5,11,17,7,G-13,G-12.5F,6.5F,1F);
    /** The cria: body y 16..19, neck pivot h7, legs 6 from h6. */
    public static final Rig CRIA=new Rig(true,G-7,-2,4,-4,6,G-6,1.25F,-2,2,16,19,3,G-8,G-7.5F,2.5F,6F/9F);

    /** The rest lean of the neck (27 degrees forward of vertical) and the head's pitch on the neck (-17 degrees: 10 down in the world). */
    public static final float LEAN=27F*Mth.DEG_TO_RAD,HEAD=-17F*Mth.DEG_TO_RAD,TAIL=15F*Mth.DEG_TO_RAD;

    /** The gaits (ground in model units a cycle). A walk is a lateral sequence, a pace has the two legs of a side together, a gallop is the
     *  transverse one. The hips are buried 2, so a stride's hip slide stays under 2 units. */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,Gait.WALK_DUTY,16F),
            PACE=new Gait.Cycle(Gait.Pattern.PACE,.5F,22F),
            GALLOP=new Gait.Cycle(Gait.Pattern.GALLOP,.35F,32F);
    /** The pace in use: a field so a test can break it (a diagonal trot in PACE fails Must 8). */
    Gait.Cycle paceCycle=PACE;

    private final Rig rig;
    private final ModelPart body,neck,head,ears,bib,tail;
    private final ModelPart[] leg=new ModelPart[4];
    private final Gait.Foot foot=new Gait.Foot();
    /** The parts that ride the body, in {@link #put} order. */
    private final ModelPart[] group;

    public VicunaModel(ModelPart root,boolean cria) {
        super(root);
        rig=cria?CRIA:ADULT;
        body=root.getChild("body");
        neck=root.getChild("neck");
        head=neck.getChild("head");
        ears=head.getChild("ears");
        bib=root.getChild("bib");
        tail=root.getChild("tail");
        leg[0]=root.getChild("fore_l");
        leg[1]=root.getChild("fore_r");
        leg[2]=root.getChild("hind_l");
        leg[3]=root.getChild("hind_r");
        group=new ModelPart[]{body,neck,bib,tail,leg[0],leg[1],leg[2],leg[3]};
    }

    // ---------------------------------------------------------------- the boxes (the candidate's rows)

    private record P(String name,String parent,int u,int v,float x,float y,float z,int w,int h,int d,float px,float py,float pz,float rx) {}

    private static final P[] ADULT_ROWS={
        new P("body","",0,0, -3,11,-7,6,6,14, 0,0,0, 0),
        new P("neck","",20,20, -1.5F,-8,-1.5F,3,8,3, 0,G-11,-5.5F, 27),
        new P("head","neck",0,20, -2,-2,-5,4,4,6, 0,-8,0, -17),
        new P("ears","head",32,20, -2,-4,-.5F,4,3,1, 0,0,0, 0),
        new P("bib","",42,20, -2,G-13,-8,4,7,1, 0,0,0, 0),
        new P("fore_l","",0,32, -1,0,-1,2,9,2, 1.75F,G-9,-5, 0),
        new P("fore_r","",8,32, -1,0,-1,2,9,2, -1.75F,G-9,-5, 0),
        new P("hind_l","",16,32, -1,0,-1,2,9,2, 1.75F,G-9,5, 0),
        new P("hind_r","",24,32, -1,0,-1,2,9,2, -1.75F,G-9,5, 0),
        new P("tail","",52,20, -1,0,0,2,3,1, 0,G-12.5F,6.5F, 15)};
    private static final P[] CRIA_ROWS={
        new P("body","",0,0, -2,16,-3,4,3,6, 0,0,0, 0),
        new P("neck","",34,0, -1,-4,-1,2,4,2, 0,G-7,-2, 27),
        new P("head","neck",20,0, -1.5F,-2,-4,3,3,4, 0,-4,0, -17),
        new P("ears","head",42,0, -1.5F,-3.5F,-1.5F,3,3,1, 0,0,0, 0),
        new P("bib","",50,0, -1,G-8,-4,2,3,1, 0,0,0, 0),
        new P("fore_l","",0,9, -1,0,-1,2,6,2, 1.25F,G-6,-2, 0),
        new P("fore_r","",8,9, -1,0,-1,2,6,2, -1.25F,G-6,-2, 0),
        new P("hind_l","",16,9, -1,0,-1,2,6,2, 1.25F,G-6,2, 0),
        new P("hind_r","",24,9, -1,0,-1,2,6,2, -1.25F,G-6,2, 0),
        new P("tail","",56,0, -.5F,0,0,1,2,1, 0,G-7.5F,2.5F, 15)};

    public static LayerDefinition createBodyLayer() {return layer(ADULT_ROWS,ADULT_TEX_H);}
    public static LayerDefinition createCriaLayer() {return layer(CRIA_ROWS,CRIA_TEX_H);}

    private static LayerDefinition layer(P[] rows,int texH) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        defs.put("",mesh.getRoot());
        for(P r:rows) {
            var cubes=CubeListBuilder.create().texOffs(r.u(),r.v()).addBox(r.x(),r.y(),r.z(),r.w(),r.h(),r.d());
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offsetAndRotation(r.px(),r.py(),r.pz(),r.rx()*Mth.DEG_TO_RAD,0,0)));
        }
        return LayerDefinition.create(mesh,TEX_W,texH);
    }

    // ---------------------------------------------------------------- the animation

    /** Puts a root part where the rest rig has it, carried by the body's rigid group: pitched {@code phi} and rolled {@code theta} about the
     *  body's centre, then moved down {@code dy}. {@code yr} only with phi and theta 0. */
    private void put(ModelPart p,float x,float y,float z,float xr,float yr,float phi,float theta,float dy) {
        float cy=rig.centerY(),ey=y-cy;
        float y1=ey*Mth.cos(phi)-z*Mth.sin(phi),z1=ey*Mth.sin(phi)+z*Mth.cos(phi);
        float x2=x*Mth.cos(theta)-y1*Mth.sin(theta),y2=x*Mth.sin(theta)+y1*Mth.cos(theta);
        p.x=x2;p.y=cy+y2+dy;p.z=z1;p.xRot=xr+phi;p.yRot=yr;p.zRot=theta;
    }

    /** An ear flick: mostly nothing, now and then a quick one. */
    private static float flick(float t,float rate,float ph) {
        float v=Mth.sin(t*rate+ph)*Mth.sin(t*rate*.37F+ph*2.1F+1F);
        return Math.max(0,v-.45F)/.55F;
    }

    /** How a leg lies when folded under (kush): flat, pointing along the body; a fore leg points back and a hind leg forward. */
    private static float foldAngle(boolean fore) {return fore?Mth.HALF_PI:-Mth.HALF_PI;}

    // At full reach the low corner of the muzzle meets the surface at 24 minus two units per layer.
    private static float saltPitch(int layers) {
        return switch(layers) {
            case 1->118.23F;
            case 2->101.35F;
            case 3->88.11F;
            default->135.11F;
        };
    }

    @Override public void setupAnim(VicunaRenderState s) {
        super.setupAnim(s);
        Pose pose=s.pose==null?Pose.IDLE:s.pose;
        float t=s.ageInTicks,own=s.individual*Mth.TWO_PI,side=s.individual>=.5F?1F:-1F;
        float k=rig.scale();
        boolean walking=pose==Pose.WALK||pose==Pose.PACE||pose==Pose.GALLOP;
        Gait.Cycle cycle=(pose==Pose.PACE?paceCycle:pose==Pose.GALLOP?GALLOP:WALK).scaled(k);
        float pos=rig.cria()?s.walkAnimationPos/3F:s.walkAnimationPos;     // a baby's walk position runs three times as fast
        float drive=walking?Gait.settle(Math.min(1F,s.walkAnimationSpeed)):0F;
        float cyc=pos/cycle.stride(),wp=cyc*Mth.TWO_PI;
        float breath=MobAnimations.breathe(t,.12F,own);

        // ---- the targets of the upright pose
        float n=LEAN,h=HEAD,earX=0,tailX=TAIL,tailYaw=0,headYaw=0,headRoll=0;
        float phi=0,theta=0,dy=0,fold=0,foldFore=0,foldHind=0;
        boolean look=true;
        switch(pose) {
            case IDLE -> {
                n+=.02F*breath;h+=.03F*Mth.sin(t*.9F+own)+.02F*breath;            // the cud chewed: a small quick nod
                headYaw=.05F*Mth.sin(t*.45F+own);
                earX=-.35F*flick(t,.083F,own);
            }
            case WALK, PACE, GALLOP -> {
                n+=drive*(.05F*Mth.sin(wp*2-.9F)+(pose==Pose.GALLOP?.28F:0F));        // the neck answers each beat a little late
                h+=drive*(.04F*Mth.sin(wp*2-1.6F)-(pose==Pose.GALLOP?.12F:0F));
                tailX=TAIL-(pose==Pose.GALLOP?.5F:.1F)*drive+.08F*Mth.sin(wp-1.2F);
                earX=pose==Pose.GALLOP?.25F:0F;
                if(pose==Pose.PACE) theta=.035F*Mth.sin(wp-.3F)*drive;             // the lateral pairs roll it like a ship
                if(pose==Pose.GALLOP) {phi=.05F*Mth.sin(wp*2)*drive;dy=-.7F*Math.abs(Mth.sin(wp))*drive*k;}
                if(pose==Pose.WALK) dy=.12F*Mth.sin(wp*2)*drive;
            }
            case GRAZE -> {
                n=128F*Mth.DEG_TO_RAD+.02F*breath;h=-30F*Mth.DEG_TO_RAD+.05F*Mth.sin(t*.7F+own);
                tailX=TAIL+.1F*Mth.sin(t*.15F+own);earX=-.1F+.08F*Mth.sin(t*.2F+own);look=false;
                headYaw=.06F*Mth.sin(t*.7F+own);
            }
            case DRINK -> {
                n=136F*Mth.DEG_TO_RAD;h=-34F*Mth.DEG_TO_RAD+.03F*Mth.sin(t*.5F+own);
                earX=-.1F;look=false;
            }
            case WATCH -> {
                n=14F*Mth.DEG_TO_RAD+.01F*breath;h=-18F*Mth.DEG_TO_RAD;           // head up, ears forward, still
                earX=-.3F;headYaw=.5F*Mth.sin(t*.04F+own);
            }
            case ALARM -> {
                n=6F*Mth.DEG_TO_RAD;h=-26F*Mth.DEG_TO_RAD;                          // the whistle pose: held, no sway
                earX=-.38F;tailX=TAIL-.55F;
                headYaw=0;look=false;
            }
            case DUST_ROLL -> {
                look=false;
                float c=((t/120F+s.individual)%1F+1F)%1F;                          // looped on the clock: the pose has no start time
                float kneel=MobAnimations.ease(c/.18F)*(1F-MobAnimations.ease((c-.88F)/.12F));
                float roll=MobAnimations.ease((c-.18F)/.14F)*(1F-MobAnimations.ease((c-.78F)/.12F));
                float kick=Mth.sin((c-.3F)*Mth.TWO_PI*4F)*Math.clamp((c-.3F)/.05F,0,1)*Math.clamp((.78F-c)/.05F,0,1);
                foldFore=kneel;foldHind=roll*.8F;
                theta=side*(roll*1.45F+.3F*kick*roll);
                n=Mth.lerp(roll,LEAN,.6F)+.15F*kick;h=Mth.lerp(roll,HEAD,-.25F);
                tailX=TAIL-.4F*roll;earX=.2F*roll;
            }
            case KUSH -> {fold=1;foldFore=1;foldHind=1;n=LEAN-.05F+.02F*breath;h=HEAD+.05F;tailX=TAIL+.1F;earX=-.05F+-.25F*flick(t,.05F,own);}
            case SLEEP -> {
                fold=1;foldFore=1;foldHind=1;look=false;tailX=TAIL+.1F;
                n=82F*Mth.DEG_TO_RAD+.015F*breath;h=-.1F;headYaw=side*.3F;     // the vanilla-style rest: the neck lowered forward, the head down on the ground ahead of the knees
                earX=.15F;
            }
        }

        float dip=pose==Pose.IDLE&&!rig.cria()?s.lick:0;
        if(dip>0) {
            dip=dip*dip*(3-2*dip);
            float lap=.5F+.5F*Mth.cos(t*.56F+own);
            n=Mth.lerp(dip,n,(saltPitch(s.saltLayers)-3.6F*lap*lap)*Mth.DEG_TO_RAD);
            h=Mth.lerp(dip,h,-34F*Mth.DEG_TO_RAD);
            headYaw*=1-dip;
            earX-=.14F*dip;
            tailYaw+=.12F*dip*Mth.sin(t*.13F+own);
        }

        // ---- the body's drop (kush) and the rigid group
        float drop=fold*((G-rig.bodyBottom())-1F);
        float rollDrop=0;
        if(theta!=0) {                                                              // lying on the side: the lowest corner touches the ground
            float half=rig.centerY()-rig.bodyTop();
            rollDrop=(G-half*(Math.abs(Mth.sin(theta))+Math.abs(Mth.cos(theta))))-rig.centerY();
        }
        float onSide=Math.min(1F,Math.abs(theta)/.9F);
        float kneelDrop=pose==Pose.DUST_ROLL?foldFore*((G-rig.bodyBottom())-1F)*.7F*(1F-onSide):0F;
        float down=dy+drop+kneelDrop+onSide*rollDrop;
        put(body,0,0,0,0,0,phi,theta,down);
        put(bib,0,0,0,0,0,phi,theta,down);
        // ---- the neck and head
        put(neck,0,rig.neckY(),rig.neckZ(),n,0,phi,theta,down);
        float look_x=look?Math.clamp(s.xRot,-35F,35F)*Mth.DEG_TO_RAD:0F,look_y=look?Math.clamp(s.yRot,-60F,60F)*Mth.DEG_TO_RAD:0F;
        head.xRot=h+look_x*.7F*(1-dip);head.yRot=headYaw+look_y*.7F*(1-dip);head.zRot=headRoll;
        ears.xRot=earX;ears.zRot=.07F*Mth.sin(t*.05F+own+1F)*(pose==Pose.ALARM?0F:1F);
        put(tail,0,rig.tailY(),rig.tailZ(),tailX,tailYaw,phi,theta,down);
        if(pose==Pose.IDLE||pose==Pose.WATCH||pose==Pose.GRAZE) tail.zRot+=.12F*Mth.sin(t*.058F+own);

        // ---- the legs: each foot solved to the ground from a buried hip, then blended to the fold
        float legLen=rig.legLen();
        for(int i=0;i<4;i++) {
            boolean fore=i<2;
            float hipX=(i%2==0?1F:-1F)*rig.hipX(),hipZ=fore?rig.foreZ():rig.hindZ();
            float stand=legLen-down*(theta==0?1F:0F);
            Gait.path(foot,cycle.phase(pos,i,4),cycle.duty(),cycle.reach()*drive,stand,(pose==Pose.GALLOP?3F:pose==Pose.PACE?2.2F:1.8F)*k*drive);
            Gait.solveOne(foot,legLen,0);
            float rx=foot.upper-phi,ry=rig.hipY()+foot.slideY,rz=hipZ+foot.slideZ;
            float f=fore?foldFore:foldHind;
            if(f>0) {
                float ang=foldAngle(fore);
                float py=G-(legLen*Mth.cos(ang)+Math.abs(Mth.sin(ang)))-(fore?0F:2F);   // the folded leg lies on the ground, the hind pair a leg's thickness above the fore (inside the body)
                float pz=fore?Math.min(-rig.halfLen()+.25F,rig.halfLen()-legLen):Math.max(rig.halfLen()-.25F,legLen-rig.halfLen());
                float kickA=pose==Pose.DUST_ROLL&&theta!=0F?(fore?.9F:-.9F)*Mth.sin(wp+t*.45F+i*1.7F)*Math.min(1F,Math.abs(theta)):0F;
                if(pose==Pose.DUST_ROLL&&theta!=0F) {                              // rolled: the legs hang free and kick
                    rx=Mth.lerp(f,rx,(fore?.5F:-.5F)+kickA);ry=Mth.lerp(f,ry,rig.hipY());rz=Mth.lerp(f,rz,hipZ);
                } else {
                    rx=Mth.lerp(f,rx,ang-phi);ry=Mth.lerp(f,ry,py);rz=Mth.lerp(f,rz,pz);
                }
            }
            if(f>0&&!(pose==Pose.DUST_ROLL&&theta!=0F)) put(leg[i],hipX,ry,rz,rx,0,0,0,0);   // folded legs are placed in the world
            else put(leg[i],hipX,ry,rz,rx,0,phi,theta,down);
        }
        if(pose==Pose.DUST_ROLL) {                                                  // rolling: nothing goes under the ground
            float low=G;
            for(var l:leg) low=Math.max(low,l.y+legLen*Mth.cos(l.xRot)*Mth.cos(l.zRot)+Math.abs(Mth.sin(l.xRot)));
            float excess=low-G;
            if(excess>0) {for(var p:group) p.y-=excess;}
        }
    }

    // ---------------------------------------------------------------- accessors for the install tests

    public ModelPart neckPart() {return neck;}
    public ModelPart headPart() {return head;}
    public ModelPart earsPart() {return ears;}
    public ModelPart bodyPart() {return body;}
    public ModelPart bibPart() {return bib;}
    public ModelPart tailPart() {return tail;}
    public ModelPart legPart(int i) {return leg[i];}
    public Rig rig() {return rig;}
}
