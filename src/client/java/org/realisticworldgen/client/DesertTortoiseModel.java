package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.client.mob.MobAnimations;

import java.util.ArrayList;
import java.util.List;

/** MF-I7 (design/more-fauna/desert_tortoise.md 9 and 10; the art plan plans/desert_tortoise.md). THE DESERT TORTOISE: look B "caliche
 *  gold bull" for the adult (TWELVE boxes) and look A's hatchling for the juvenile (SEVEN), both copied from the picked look
 *  (mf/l7 c80264342): every box, pivot and rest pose is the candidate's.
 *
 *  <p>Adult: {@code shell} 4x1x5 (the rim, its underside the plastron), {@code dome} 3x1x4 laid OVER it inset .5, {@code gular} 1x1x2 (the
 *  male's horn, a child of the shell, hidden on the female), {@code neck}, {@code head} 1x1x2 (the small-head floor: the eye has skin
 *  beside it), {@code leg_fl/fr} 1x1x1 upper links ending in {@code spade_fl/fr} 2x1x1 (the digging forefeet), {@code leg_hl/hr}
 *  1x2x1 columns, {@code tail}. The juvenile is {@code shell} 3x1x3, {@code dome} 2x1x2, {@code head} 1x1x2 and four 1x1x1 legs, built in
 *  its own local units and DRAWN at the age scale .5 by the renderer. Eyes are painted on the head, never parts.
 *
 *  <p>THE STATES (every one of design 9): IDLE (breath that pumps the neck .2 with pauses, a slow look, a foreleg held forward, each on its
 *  own clock and shifted by the individual), WALK (a four-beat lateral-sequence PLOD at duty .75, the feet solved onto the ground, the shell
 *  lifted, the head bobbing twice a cycle behind the shoulders), GRAZE (the neck and head down until the mouth is at the ground, a bite by
 *  the phase), DIG (the shell pitched nose-down 12 degrees and held, the spades scraping half a cycle apart), WITHDRAW (the head, then
 *  the forelegs, then the hind legs drawn in under a closed shell, the plastron dropped to .25, the gular left out by design),
 *  BURROW_REST (the shell low, the head half in at the mouth), BRUMATE (drawn in, breathing very slowly), SWIM (head up, the four
 *  legs paddling badly in diagonal pairs). The eased channels come in the render state ({@link DesertTortoiseEase}). */
public final class DesertTortoiseModel extends EntityModel<DesertTortoiseRenderState> {
    public static final int TEX_W=32,TEX_H=32;
    /** The juvenile is drawn at vanilla's age scale. */
    public static final float AGE_SCALE=.5F;
    /** The plod's duty: the page says .70 +-.05 AND at least three feet planted at every frame; four evenly spaced landings need a duty of at
     *  least .75 for the second (at .70 two feet are up together for .05 of every beat), so the plod takes the upper edge of the first. */
    public static final float PLOD=.75F;
    /** The plod: a lateral-sequence four-beat walk; the ground per cycle is 1.3 times the hip height (FAUNA-STANDARD A3 1.1 to 1.6). */
    public static final Gait.Cycle WALK=new Gait.Cycle(Gait.Pattern.WALK,PLOD,2.6F);
    /** The juvenile's plod: its legs are 1 long, and a baby's walk position is advanced three times as fast ({@link Gait#babyGround}). */
    public static final Gait.Cycle WALK_YOUNG=new Gait.Cycle(Gait.Pattern.WALK,PLOD,1.3F).scaled(Gait.babyGround(AGE_SCALE));
    /** Idle clocks, ticks (breath 150 to 300; their least common multiple is far over 400). */
    public static final int BREATH=190,LOOK=270,SHIFT=310,BRUMATE_BREATH=470;
    /** The shell pitch of the dig, degrees (Must 6: 8 to 20). */
    public static final float DIG_PITCH=12F;
    /** The scrape of the dig: ticks per cycle of one spade. */
    public static final int SCRAPE=22;
    /** How far the pitched shell is lifted, units (the gular is a unit forward of the rim). */
    static final float DIG_LIFT=.3F;
    /** The swim's paddle: ticks per stroke of a leg. */
    public static final int SWIM_PERIOD=20;

    static final float RIM_Y=22.4F,GROUND=Gait.GROUND;

    private final boolean young;
    private final ModelPart shell,dome,gular,neck,head,tail;
    private final ModelPart[] leg=new ModelPart[4],spade=new ModelPart[2];
    private final List<ModelPart> all=new ArrayList<>();
    private final Gait.Foot foot=new Gait.Foot();
    /** The head's pivot against the neck's front end at rest, so a pitched neck carries the head with it. */
    private final float headDy,headDz;

    public DesertTortoiseModel(ModelPart root,boolean young) {
        super(root);
        this.young=young;
        shell=root.getChild("shell");
        dome=shell.getChild("dome");
        gular=shell.hasChild("gular")?shell.getChild("gular"):null;
        head=root.getChild("head");
        neck=root.hasChild("neck")?root.getChild("neck"):null;
        tail=root.hasChild("tail")?root.getChild("tail"):null;
        leg[0]=root.getChild("leg_fl");leg[1]=root.getChild("leg_fr");leg[2]=root.getChild("leg_hl");leg[3]=root.getChild("leg_hr");
        spade[0]=root.hasChild("spade_fl")?root.getChild("spade_fl"):null;
        spade[1]=root.hasChild("spade_fr")?root.getChild("spade_fr"):null;
        all.addAll(root.getAllParts());
        if(neck!=null) {
            headDy=head.y-(neck.y+Mth.sin(neck.xRot));
            headDz=head.z-(neck.z-Mth.cos(neck.xRot));
        } else {headDy=0;headDz=0;}
    }

    // ---------------------------------------------------------------------------------------------------- the layers

    private static PartDefinition add(PartDefinition parent,String name,int u,int v,float x,float y,float z,int w,int h,int d,
                                      float px,float py,float pz,float rxDeg,float ryDeg,float rzDeg) {
        return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v).addBox(x,y,z,w,h,d),
                PartPose.offsetAndRotation(px,py,pz,rxDeg*Mth.DEG_TO_RAD,ryDeg*Mth.DEG_TO_RAD,rzDeg*Mth.DEG_TO_RAD));
    }

    /** The adult: look B, twelve boxes. Ground at y 24, z forward negative; heights above the ground in the header of the candidate. */
    public static LayerDefinition createAdultLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var shell=add(root,"shell",0,0,-2,0,-2.5F,4,1,5,0,RIM_Y,0,0,0,0);
        add(shell,"dome",0,6,-1.5F,-1,-2,3,1,4,0,0,0,0,0,0);
        add(shell,"gular",12,16,-.5F,-.5F,-2,1,1,2,0,.7F,-1.5F,0,0,0);
        add(root,"head",18,0,-.5F,-.5F,-2,1,1,2,0,22.1F,-2.75F,0,6,0);
        add(root,"neck",20,12,-.5F,-.5F,-1,1,1,1,0,22.5F,-1.9F,-15,0,0);
        add(root,"leg_fl",8,12,-.5F,-.5F,-.5F,1,1,1,1,22.5F,-1.4F,0,0,0);
        add(root,"leg_fr",12,12,-.5F,-.5F,-.5F,1,1,1,-1,22.5F,-1.4F,0,0,0);
        add(root,"spade_fl",0,16,0,-.5F,-.5F,2,1,1,.75F,23.5F,-1.4F,0,10,0);
        add(root,"spade_fr",6,16,-2,-.5F,-.5F,2,1,1,-.75F,23.5F,-1.4F,0,-10,0);
        add(root,"leg_hl",0,12,-.5F,0,-.5F,1,2,1,1,22,1.4F,0,0,-6);
        add(root,"leg_hr",4,12,-.5F,0,-.5F,1,2,1,-1,22,1.4F,0,0,6);
        add(root,"tail",16,12,-.5F,-.5F,0,1,1,1,0,23.25F,2.25F,0,0,0);
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }

    /** The juvenile: look A's hatchling, seven boxes, in local units (the renderer draws it at {@link #AGE_SCALE}). */
    public static LayerDefinition createYoungLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var shell=add(root,"shell",0,0,-1.5F,0,-1.5F,3,1,3,0,22.6F,0,0,0,0);
        add(shell,"dome",0,4,-1,-1,-1,2,1,2,0,0,0,0,0,0);
        add(root,"head",12,0,-.5F,-.5F,-2,1,1,2,0,23.2F,-1.25F,0,6,0);
        add(root,"leg_fl",0,8,-.5F,0,-.5F,1,1,1,.9F,23,-.9F,-8,0,-8);
        add(root,"leg_fr",4,8,-.5F,0,-.5F,1,1,1,-.9F,23,-.9F,-8,0,8);
        add(root,"leg_hl",8,8,-.5F,0,-.5F,1,1,1,.9F,23,.9F,0,0,-4);
        add(root,"leg_hr",12,8,-.5F,0,-.5F,1,1,1,-.9F,23,.9F,0,0,4);
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }

    // ---------------------------------------------------------------------------------------------------- helpers

    private static void set(ModelPart p,float x,float y,float z,float rx,float ry,float rz) {
        p.x=x;p.y=y;p.z=z;p.xRot=rx;p.yRot=ry;p.zRot=rz;
    }
    /** Moves a part toward an ABSOLUTE pose by {@code w} (0 stays, 1 arrives); angles in radians. */
    private static void toward(ModelPart p,float w,float x,float y,float z,float rx,float ry,float rz) {
        if(w<=0) return;
        p.x=Mth.lerp(w,p.x,x);p.y=Mth.lerp(w,p.y,y);p.z=Mth.lerp(w,p.z,z);
        p.xRot=Mth.lerp(w,p.xRot,rx);p.yRot=Mth.lerp(w,p.yRot,ry);p.zRot=Mth.lerp(w,p.zRot,rz);
    }
    private static float smooth(float x) {return MobAnimations.ease(x);}
    /** A breath with its pause: 0 for the first part of the cycle, then a rise and fall (so the animal rests between breaths). */
    private static float breathe(float ticks,float period,float phase) {
        float s=Mth.sin(ticks*Mth.TWO_PI/period+phase);
        return Math.clamp(s*1.25F-.25F,0F,1F);
    }
    /** Pitches a part about the ground point under the shell's centre, nose down for positive {@code a}. */
    private static void pitch(ModelPart p,float a) {
        float dy=p.y-GROUND,dz=p.z,c=Mth.cos(a),s=Mth.sin(a);
        p.y=GROUND+dy*c-dz*s;
        p.z=dy*s+dz*c;
        p.xRot+=a;
    }

    // ---------------------------------------------------------------------------------------------------- setupAnim

    @Override public void setupAnim(DesertTortoiseRenderState s) {
        super.setupAnim(s);
        for(var p:all) p.resetPose();
        float t=s.ageInTicks,ind=s.individual,own=ind*Mth.TWO_PI;
        var state=s.state;
        boolean walking=state==org.realisticworldgen.fabric.fauna.DesertTortoise.State.WALK;
        var cycle=young?WALK_YOUNG:WALK;
        float amount=walking?Gait.settle(s.walkAnimationSpeed):0F;
        float pos=s.walkAnimationPos;
        float cyc=pos/cycle.stride();
        float legLen=young?1F:2F;
        float hipY=young?23F:22F;

        // ---- the idle life, always on: breath with its pauses, a slow look, the foreleg held forward ----
        float breath=breathe(t,BREATH*(1+.12F*(ind-.5F)),own);
        float lookYaw=.17F*Mth.sin(t*Mth.TWO_PI/(LOOK*(1+.1F*(ind-.5F)))+own*1.7F);
        float quiet=1F-Math.max(Math.max(s.dig,s.graze),Math.max(amount,s.swim));

        // ---- the shell: lifted while it walks, a little bob at each fore-foot contact, a breath ----
        float bob=amount*Math.abs(Mth.sin(cyc*Mth.PI*2))*.05F;
        shell.y=RIM_Y-breath*.05F*quiet+bob;
        shell.zRot=amount*.012F*Mth.sin(cyc*Mth.TWO_PI);
        shell.xRot=-s.swim*.12F;
        shell.y+=s.swim*.05F*Mth.sin(t*Mth.TWO_PI/SWIM_PERIOD*2F+own);

        // ---- the neck and head: breath pumps the neck .2 in and out; the head follows its front end ----
        float headBob=amount*.052F*-Mth.cos(Mth.TWO_PI*2F*Gait.lagPos(pos,cycle,.08F)/cycle.stride());
        if(neck!=null) {
            neck.z+=.2F*breath*quiet;
            neck.xRot+=s.graze*.38F+s.swim*-.45F+.04F*Mth.sin(t*.07F+own)*quiet;
            neck.y-=s.swim*.3F;
            head.y=neck.y+Mth.sin(neck.xRot)+headDy;
            head.z=neck.z-Mth.cos(neck.xRot)+headDz;
        }
        float graze=s.graze;
        // a bite: the head dips on the phase, holding down between bites
        float bite=graze*(.05F+.10F*Mth.sin(s.phase*Mth.PI));
        head.xRot+=headBob+(young?graze*.12F:graze*.30F+bite)+s.swim*-.35F;
        head.yRot+=lookYaw*quiet+amount*.08F*Mth.sin(cyc*Mth.TWO_PI);
        if(young) head.y+=breath*.04F*quiet;

        // ---- the tail ----
        if(tail!=null) {
            tail.yRot+=amount*.12F*Mth.sin(cyc*Mth.TWO_PI+.8F)+.03F*Mth.sin(t*.05F+own)*quiet;
            tail.xRot+=s.swim*.2F;
        }

        // ---- the legs ----
        for(int i=0;i<4;i++) {
            boolean fore=i<2;
            if(fore&&spade[i]!=null) {
                // THE FOREFOOT IS THE SPADE: it is placed, not swung, so a planted spade does not slide (the foot path IS the plant)
                Gait.path(foot,cycle.phase(pos,i,4),cycle.duty(),cycle.reach()*amount,0F,.7F*amount);
                float restZ=spade[i].z;
                spade[i].z=restZ+foot.back;
                spade[i].y-=foot.clearance;
                leg[i].z+=foot.back;
                // the idle: one foreleg held a little forward, which one by the individual (never mirror-symmetric at rest)
                int held=ind<.5F?0:1;
                float shift=quiet*(1-s.swim)*(i==held?-.3F*(.7F+.3F*Mth.sin(t*Mth.TWO_PI/SHIFT+own)):0F);
                spade[i].z+=shift;leg[i].z+=shift;
            } else {
                Gait.path(foot,cycle.phase(pos,i,4),cycle.duty(),cycle.reach()*amount,legLen,.6F*amount);
                Gait.solveOne(foot,legLen,0F);
                float swing=foot.upper;
                // the foot is out of reach by 'over': slide the whole leg along its own line (the hip is buried in the shell)
                leg[i].xRot+=swing;
                leg[i].z+=foot.over*Mth.sin(foot.upper);
                leg[i].y+=foot.over*Mth.cos(foot.upper);
                if(young&&fore) {
                    int held=ind<.5F?0:1;
                    leg[i].z+=quiet*(i==held?-.2F*(.7F+.3F*Mth.sin(t*Mth.TWO_PI/SHIFT+own)):0F);
                }
            }
        }

        // ---- the dig: the shell pitched nose-down and held, the spades scraping half a cycle apart ----
        if(s.dig>0) {
            float a=DIG_PITCH*Mth.DEG_TO_RAD*smooth(s.dig);
            pitch(shell,a);
            if(neck!=null) pitch(neck,a);
            pitch(head,a);
            if(tail!=null) pitch(tail,a);
            // the assembly rides up a little so the male's gular (a unit forward of the rim) does not dig in with the nose
            float lift=DIG_LIFT*smooth(s.dig);
            shell.y-=lift;head.y-=lift;
            if(neck!=null) neck.y-=lift;
            if(tail!=null) tail.y-=lift;
            float ph=t/SCRAPE+ind;
            for(int i=0;i<2;i++) {
                float cyl=ph+(i==0?0F:.5F);
                float sn=Mth.sin(cyl*Mth.TWO_PI),cs=Mth.cos(cyl*Mth.TWO_PI);
                float w=smooth(s.dig);
                if(spade[i]!=null) {
                    // pull back on the downstroke, lift and reach forward on the return
                    spade[i].z+=w*(.45F*sn-.2F);
                    spade[i].y-=w*.45F*Math.max(0F,-cs);
                    spade[i].yRot+=w*(i==0?1F:-1F)*.3F*sn;
                    leg[i].z+=w*(.45F*sn-.2F);
                    leg[i].xRot+=w*.25F*sn;
                } else {
                    leg[i].xRot+=w*(.5F*sn-.15F);
                }
            }
            // the head works with the dig
            head.xRot+=s.dig*.06F*Mth.sin(ph*Mth.TWO_PI*2);
        }

        // ---- swim: head up, the four legs paddling badly in diagonal pairs ----
        if(s.swim>0) {
            float w=smooth(s.swim);
            float pad=t*Mth.TWO_PI/SWIM_PERIOD+own;
            for(int i=0;i<4;i++) {
                float phase=pad+((i==0||i==3)?0F:Mth.PI);
                if(spade[i<2?i:0]!=null&&i<2) {
                    spade[i].yRot+=w*.6F*Mth.sin(phase);
                    spade[i].y-=w*.5F*(1F+Mth.cos(phase))*.5F;
                    spade[i].z+=w*.5F*Mth.sin(phase);
                } else leg[i].xRot+=w*.9F*Mth.sin(phase);
                leg[i].zRot+=(i%2==0?1F:-1F)*w*.25F;
            }
        }

        // ---- burrow rest: the shell low on the floor of the cell, the head half in at the mouth, the legs gathered ----
        if(s.burrow>0) {
            float w=smooth(s.burrow);
            shell.y+=w*.25F;
            if(neck!=null) {neck.z+=w*.55F;neck.y+=w*.2F;}
            head.y+=w*.2F;
            head.z+=w*.9F;
            head.xRot+=w*.08F;
            for(int i=0;i<2;i++) if(spade[i]!=null) {spade[i].z+=w*.5F;leg[i].z+=w*.5F;}
            if(spade[0]==null) {leg[0].z+=w*.3F;leg[1].z+=w*.3F;}
        }

        // ---- brumation: drawn in, a very slow breath ----
        if(s.brumate>0) {
            float w=smooth(s.brumate);
            float b=breathe(t,BRUMATE_BREATH,own);
            drawIn(.9F*w,.9F*w,.8F*w,.4F*w);
            shell.y+=-b*.04F*w;
        }

        // ---- withdraw: the head, then the forelegs, then the hind legs (the three eased channels), the shell dropping with the head ----
        if(s.shut>0||s.shutFore>0||s.shutHind>0) {
            drawIn(smooth(s.shut),smooth(s.shutFore),smooth(s.shutHind),smooth(s.shut));
        }

        if(gular!=null) gular.visible=s.male&&!young;
    }

    /** Blends the head and neck, the forelegs, the hind legs and tail, and the shell toward the shut pose (the candidate's withdrawn
     *  table: the plastron .25 off the ground, the head's front .75 behind the rim, every leg inside the footprint, no splay). */
    private void drawIn(float head_,float fore,float hind,float shellW) {
        if(young) {
            toward(shell,shellW,0,22.9F,0,0,0,0);
            toward(head,head_,0,23.55F,1F,0,0,0);
            toward(leg[0],fore,.8F,23F,-.9F,0,0,0);toward(leg[1],fore,-.8F,23F,-.9F,0,0,0);
            toward(leg[2],hind,.8F,23F,.9F,0,0,0);toward(leg[3],hind,-.8F,23F,.9F,0,0,0);
            return;
        }
        toward(shell,shellW,0,22.75F,0,0,0,0);
        toward(head,head_,0,23F,.25F,0,0,0);
        toward(neck,head_,0,23.1F,1.25F,0,0,0);
        toward(leg[0],fore,.75F,22.5F,-1.4F,0,0,0);toward(leg[1],fore,-.75F,22.5F,-1.4F,0,0,0);
        toward(spade[0],fore,.75F,23.5F,.25F,0,Mth.PI/2,0);toward(spade[1],fore,-.75F,23.5F,.25F,0,-Mth.PI/2,0);
        toward(leg[2],hind,.75F,22F,1.4F,0,0,0);toward(leg[3],hind,-.75F,22F,1.4F,0,0,0);
        toward(tail,hind,0,23.2F,.75F,0,0,0);
    }

    /** The parts, for the tests and the studio. */
    public ModelPart shell() {return shell;}
    public ModelPart dome() {return dome;}
    public ModelPart head() {return head;}
    public ModelPart gular() {return gular;}
    public ModelPart neck() {return neck;}
    public ModelPart tail() {return tail;}
    public ModelPart leg(int i) {return leg[i];}
    public ModelPart spade(int i) {return spade[i];}
}
