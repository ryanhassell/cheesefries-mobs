package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.SwimWave;
import org.realisticworldgen.fabric.fauna.ReefShark;

import java.util.HashMap;

/** MORE FAUNA MF-I13. The installed blacktip reef shark: look A, the pick (user, 2026-11-02: "reef shark a looks so good", mf/l13 408d46969),
 *  copied box for box from {@code ReefSharkCandidates}. One unit is 1/16 block; x across, y down (the belly stands on y 24), z back (a model
 *  faces -z). Every part is given by its ABSOLUTE box corner and ABSOLUTE pivot, and the offsets are derived, so the numbers read as they
 *  were picked. Eyes are painted on the head, never a part.
 *
 *  <pre>
 *  ADULT, 8 parts, L 24:  body_front 4x5x7 (the root link)   head 4x3x5 (child of body_front)   jaw 2x1x4 (child of head, hinged at its
 *  rear, 1 behind the snout)   body_back 3x3x6 (child of body_front)   caudal 0x6x6 (child of body_back, ONE vertical plane, the upper
 *  lobe long and the lower short, the notch cut by alpha)   dorsal 0x3x5 (child of body_front)   pectoral_l/_r 4x0x4 (children of
 *  body_front, 20 degrees down, with a grey top and white underside)
 *  PUP, 8 parts, L 10: the same parts, head 4x2x3 wider than the 3-wide body.
 *  </pre>
 *
 *  THE SWIM is the lateral wave of {@link SwimWave#lateral}: one wave head to tail, written to YAW and never to pitch, whose chord is every
 *  link's yaw (so the front third is nearly still and the tail tip runs about a quarter cycle behind). Each act (reef_shark.md 9) is a pose of
 *  a few numbers, {@link #POSE}; the renderer eases how much of each is in ({@code weight}), and the model mixes them. A pose is SET from the
 *  rest values read at construction, never added to the last frame's. All zero weights is the straight, level rest pose. */
public final class ReefSharkModel extends EntityModel<ReefSharkRenderState> {
    public static final int TEX_W=64,TEX_H=32,PUP_TEX_H=16;

    /** The wave: its amplitude at the snout, at the node and at the tail tip (shares of the length), where the node is, and the wave's length as a
     *  share of the animal. The wavelength puts the tail's yaw about .3 of a cycle behind body_front's (reef_shark.md 10 Must 6: .2 to .35). */
    public static final SwimWave.Shape SHAPE=new SwimWave.Shape(.035F,.006F,.15F,.25F,2.1F);
    /** The spine of the adult and of the pup: the snout, the head's hinge, body_back's, the caudal's, the tail tip (z, units). Links: head,
     *  body_front, body_back, caudal. */
    public static final SwimWave.Spine SPINE=new SwimWave.Spine(new float[]{-12,-7,0,6,12},new float[]{1.5F,2.5F,2F,1F,0},
            new float[]{2,2,1.5F,.5F,0},1,-3.5F);
    public static final SwimWave.Spine PUP_SPINE=new SwimWave.Spine(new float[]{-5,-2,0,2,5},new float[]{1,1.5F,1,.5F,0},
            new float[]{2,1.5F,1,.5F,0},1,-1F);
    /** How far a hard turn bends the spine (radians over the whole arc) and how far it banks the body. */
    public static final float BEND=.6F,BANK=.18F;
    /** The idle channels' periods in ticks: the gills' gape, the pectoral trim, the head's look, the body's slow sway. */
    public static final int[] IDLE_PERIODS={70,110,170,230};

    // ---- the numbers of an act's pose, by index
    public static final int AMP=0,JAW=1,DROP=2,SWEEP=3,HEAD_TURN=4,SHAKE=5,ROLL=6,LIFT=7,RAISE=8,N=9;
    /** One pose per {@link ReefShark.Act} (CRUISE, GLIDE, SHALLOWS, TELL, STRIKE, SHAKE, BOLT, STRANDED):
     *  AMP the stroke's size (1 is the cruise's), JAW the gape in radians (positive opens), DROP the pectorals' extra roll down in radians
     *  (negative spreads them level), SWEEP how far they are swept back (pinned), HEAD_TURN how far the head is turned to the fish, SHAKE the head
     *  shake's amplitude, ROLL how far it lies on its side, LIFT how far a flop throws it up and RAISE how far it is held up, constantly (units: a flank
     *  on its side stands its pectoral tips below the belly line, which the box floor must not let sink). */
    public static final float[][] POSE=new float[ReefShark.Act.values().length][];
    static {
        //                                          AMP    JAW   DROP   SWEEP  TURN   SHAKE  ROLL   LIFT   RAISE
        POSE[ReefShark.Act.CRUISE.ordinal()]   =new float[]{1.00F, 0F,    0F,     0F,    0F,    0F,    0F,    0F, 0F};
        POSE[ReefShark.Act.GLIDE.ordinal()]    =new float[]{.45F,  0F,   -.17F,  -.15F,  0F,    0F,    0F,    0F, 0F};
        POSE[ReefShark.Act.SHALLOWS.ordinal()] =new float[]{.85F,  0F,    0F,     0F,    0F,    0F,    0F,    0F, 0F};
        POSE[ReefShark.Act.TELL.ordinal()]     =new float[]{.75F,  .08F,  .35F,   0F,    .45F,  0F,    0F,    0F, 0F};
        POSE[ReefShark.Act.STRIKE.ordinal()]   =new float[]{.20F,  .62F,  .10F,   0F,    0F,    0F,    0F,    0F, 0F};
        POSE[ReefShark.Act.SHAKE.ordinal()]    =new float[]{.50F,  .28F,  0F,     0F,    0F,    .45F,  0F,    0F, 0F};
        POSE[ReefShark.Act.BOLT.ordinal()]     =new float[]{1.35F, 0F,   -.15F,   .55F,  0F,    0F,    0F,    0F, 0F};
        POSE[ReefShark.Act.STRANDED.ordinal()] =new float[]{1.30F, .12F,  0F,     1.25F, 0F,    0F,    1.45F, 3F, 2.6F};
    }

    /** name, parent, box corner (x,y,z), size (w,h,d), pivot, roll in degrees. */
    private record P(String name,String parent,int w,int h,int d,float bx,float by,float bz,float px,float py,float pz,float rz) {}
    private static P p(String n,String par,int w,int h,int d,float bx,float by,float bz,float px,float py,float pz) {
        return new P(n,par,w,h,d,bx,by,bz,px,py,pz,0F);
    }
    private static P pec(String n,String par,int w,int h,int d,float bx,float by,float bz,float px,float py,float pz,float rz) {
        return new P(n,par,w,h,d,bx,by,bz,px,py,pz,rz);
    }

    private static final P[] ADULT={
        p("body_front","",4,5,7, -2,19,-7, 0,21.5F,-3.5F),
        p("head","body_front",4,3,5, -2,20,-12, 0,21.5F,-7),
        p("jaw","head",2,1,4, -1,23,-11, 0,23.5F,-7),
        p("body_back","body_front",3,3,6, -1.5F,19,0, 0,20.5F,0),
        p("caudal","body_back",0,6,6, 0,17,6, 0,20.5F,6),
        p("dorsal","body_front",0,3,5, 0,16,-4, 0,21.5F,-3.5F),
        pec("pectoral_l","body_front",4,0,4, 0,23,-8, 2,23,-6, 20F),
        pec("pectoral_r","body_front",4,0,4, -4,23,-8, -2,23,-6, -20F)};
    private static final P[] PUP={
        p("body_front","",3,3,2, -1.5F,21,-2, 0,22.5F,-1),
        p("head","body_front",4,2,3, -2,21,-5, 0,22,-2),
        p("jaw","head",2,1,2, -1,23,-4, 0,23.5F,-2),
        p("body_back","body_front",2,2,2, -1,21,0, 0,22,0),
        p("caudal","body_back",0,4,3, 0,19,2, 0,22,2),
        p("dorsal","body_front",0,2,2, 0,19,-1, 0,22.5F,-1),
        pec("pectoral_l","body_front",2,0,2, 0,23,-3, 1.5F,23,-2, 20F),
        pec("pectoral_r","body_front",2,0,2, -2,23,-3, -1.5F,23,-2, -20F)};

    /** Shelf-packs the boxes' UV nets into the texture's width: the u,v of each part (the picked look's layout, so the picked skin fits). */
    private static int[][] pack(P[] rows) {
        int[][] uv=new int[rows.length][];
        int x=0,y=0,shelf=0;
        for(int i=0;i<rows.length;i++) {
            P r=rows[i];
            int nw=2*(r.d()+r.w()),nh=r.d()+r.h();
            if(x+nw>TEX_W) {x=0;y+=shelf;shelf=0;}
            uv[i]=new int[]{x,y};
            x+=nw;shelf=Math.max(shelf,nh);
        }
        return uv;
    }
    private static LayerDefinition layer(P[] rows,int texH) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        var abs=new HashMap<String,float[]>();
        defs.put("",mesh.getRoot());
        abs.put("",new float[]{0,0,0});
        int[][] uv=pack(rows);
        for(int i=0;i<rows.length;i++) {
            P r=rows[i];
            float[] par=abs.get(r.parent());
            var cubes=CubeListBuilder.create().texOffs(uv[i][0],uv[i][1])
                    .addBox(r.bx()-r.px(),r.by()-r.py(),r.bz()-r.pz(),r.w(),r.h(),r.d());
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offsetAndRotation(r.px()-par[0],r.py()-par[1],r.pz()-par[2],0F,0F,(float)Math.toRadians(r.rz()))));
            abs.put(r.name(),new float[]{r.px(),r.py(),r.pz()});
        }
        return LayerDefinition.create(mesh,TEX_W,texH);
    }
    public static LayerDefinition createBodyLayer() {return layer(ADULT,TEX_H);}
    public static LayerDefinition createPupLayer() {return layer(PUP,PUP_TEX_H);}

    private final boolean pup;
    private final SwimWave.Spine spine;
    private final ModelPart body,head,jaw,back,caudal,dorsal,pecL,pecR;
    private final ModelPart[] all;
    private final float[][] rest;
    private final float[] mix=new float[N],yaw=new float[4],yawTurn=new float[4],pitchOut=new float[4];

    public ReefSharkModel(ModelPart root,boolean pup) {
        super(root,RenderTypes::entityCutoutCull);
        this.pup=pup;
        this.spine=pup?PUP_SPINE:SPINE;
        body=root.getChild("body_front");
        head=body.getChild("head");
        jaw=head.getChild("jaw");
        back=body.getChild("body_back");
        caudal=back.getChild("caudal");
        dorsal=body.getChild("dorsal");
        pecL=body.getChild("pectoral_l");
        pecR=body.getChild("pectoral_r");
        all=new ModelPart[]{body,head,jaw,back,caudal,dorsal,pecL,pecR};
        rest=new float[all.length][];
        for(int i=0;i<all.length;i++) {var q=all[i];rest[i]=new float[]{q.x,q.y,q.z,q.xRot,q.yRot,q.zRot};}
    }
    public boolean pup() {return pup;}
    public ModelPart body() {return body;}
    public ModelPart head() {return head;}
    public ModelPart jaw() {return jaw;}
    public ModelPart bodyBack() {return back;}
    public ModelPart caudal() {return caudal;}
    public ModelPart dorsal() {return dorsal;}
    public ModelPart pectoralL() {return pecL;}
    public ModelPart pectoralR() {return pecR;}

    /** The mix of the acts' poses at these weights (all zero gives the rest pose), into {@code out}. A null weight means exactly {@code act}. */
    public static void mix(float[] weight,ReefShark.Act act,float[] out) {
        java.util.Arrays.fill(out,0,N,0F);
        var acts=ReefShark.Act.values();
        for(int a=0;a<acts.length;a++) {
            float w=weight==null?(a==act.ordinal()?1F:0F):weight[a];
            if(w<=.001F) continue;
            for(int k=0;k<N;k++) out[k]+=POSE[a][k]*w;
        }
    }

    @Override public void setupAnim(ReefSharkRenderState st) {
        super.setupAnim(st);
        for(int i=0;i<all.length;i++) {var p=all[i];var q=rest[i];p.x=q[0];p.y=q[1];p.z=q[2];p.xRot=q[3];p.yRot=q[4];p.zRot=q[5];}
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        mix(st.weight,st.act,mix);
        float stranded=weightOf(st,ReefShark.Act.STRANDED);
        // the tell holds its pose for as long as it runs: its progress, not the (synced every 5 ticks) act, says how far it is in
        float tell=Math.max(Math.clamp(st.tell,0F,1F),weightOf(st,ReefShark.Act.TELL));
        float held=Math.max(0F,tell-weightOf(st,ReefShark.Act.TELL));
        for(int k:new int[]{JAW,DROP,HEAD_TURN}) mix[k]+=POSE[ReefShark.Act.TELL.ordinal()][k]*held;

        // A glance tips the snout toward the diver and eases the fins out, with no attack gape.
        // Let any residual tell or attack blend finish before looking.
        float glance=!pup&&st.tell<=0&&tell<.01F&&(st.act==ReefShark.Act.CRUISE||st.act==ReefShark.Act.GLIDE||st.act==ReefShark.Act.SHALLOWS)
                ?st.glance*(weightOf(st,ReefShark.Act.CRUISE)+weightOf(st,ReefShark.Act.GLIDE)+weightOf(st,ReefShark.Act.SHALLOWS)):0;
        mix[DROP]-=.09F*Math.abs(glance);

        // ---- THE STROKE: one wave head to tail in yaw (SwimWave.lateral), the chord of the sway between each link's two stations
        float size=Math.max(0F,mix[AMP])*(1F+.10F*(st.individual-.5F));
        float phase=st.stroke+own*.5F;
        SwimWave.lateral(spine,SwimWave.stroke(spine,SHAPE,phase,size),yaw,pitchOut);
        // a turn bends the spine into an arc (the head into the turn, the tail swept round behind) and banks the body into it
        float turn=Math.clamp(st.turn,-1F,1F)*(1F-stranded);
        SwimWave.bends(spine,turn,BEND,yawTurn);
        for(int i=0;i<4;i++) yaw[i]+=yawTurn[i];

        // ---- idle life: the gills' gape, the pectoral trim, the head's look, the body's slow sway (IDLE_PERIODS, each moved by the UUID)
        float still=(1F-Math.min(1F,mix[AMP]*.5F+Math.abs(mix[SHAKE])*2F))*Math.clamp(st.idle,0F,1F);
        float gape=Math.max(0F,Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[0]+own));
        float trim=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[1]+own*1.7F);
        float look=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[2]+own*2.3F);
        float sway=Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[3]+own*3.1F);
        float u=pup?.5F:1F;                    // the pup's units are smaller; the angles are not

        // ---- body_front is the root link: the whole animal yaws about it, banks into a turn, pitches as the entity does, rolls onto its side
        // when stranded and is thrown up by a flop
        body.yRot=rest[0][4]+yaw[1]+(1F-stranded)*.02F*sway*Math.clamp(st.idle,0F,1F);
        body.zRot=rest[0][5]-BANK*turn+mix[ROLL]*(1F+.18F*Mth.sin(st.stroke*2F+own))*(own>Mth.PI?-1F:1F);
        body.xRot=rest[0][3]+Math.clamp(st.pitch,-.5F,.5F)*(1F-stranded);
        float flop=Math.max(0F,Mth.sin(st.stroke+own));
        // an open jaw is held up by the lunge (its tip must not sink below the box floor); a stranded shark is held up off its side's pectoral tips
        body.y=rest[0][1]-(mix[LIFT]*flop+mix[RAISE]+mix[JAW]*2.2F)*u;
        // ---- the head: the wave's own link, the look, the turn to the fish, the shake of a take
        float side=st.individual<.5F?-1F:1F;
        head.yRot=rest[1][4]+yaw[0]-yaw[1]+mix[HEAD_TURN]*side+mix[SHAKE]*Mth.sin(t*Mth.TWO_PI/5F+own)+still*.05F*look;
        head.yRot+=.21F*glance;
        head.xRot=rest[1][3]-.5F*mix[JAW];   // a gape lifts the snout, as a shark's does: the open jaw does not sink below its box
        jaw.xRot=rest[2][3]+mix[JAW]+still*.05F*gape;
        // ---- body_back and the caudal: the wave's next links, each relative to the one it hangs from
        back.yRot=rest[3][4]+yaw[2]-yaw[1];
        caudal.yRot=rest[4][4]+yaw[3]-yaw[2];
        // ---- the fins: the dorsal rides body_front (it leans a little into the wake), the pectorals trim, drop for the tell, spread level in a
        // glide and are pinned back in a bolt
        dorsal.yRot=rest[5][4]+.4F*(yaw[2]-yaw[1]);
        // the two sides are never the same: the right trims a beat later, and each shark carries a little lean of its own
        float trimL=still*.06F*trim,trimR=still*.06F*Mth.sin(t*Mth.TWO_PI/IDLE_PERIODS[1]+own*1.7F+1.1F);
        float lean=(st.individual-.5F)*.08F*Math.clamp(st.idle,0F,1F);
        pecL.zRot=rest[6][5]+mix[DROP]+trimL;
        pecR.zRot=rest[7][5]-mix[DROP]-trimR+lean;
        pecL.yRot=rest[6][4]-mix[SWEEP]+.03F*sway*still;
        pecR.yRot=rest[7][4]+mix[SWEEP]-.03F*sway*still;
    }

    private static float weightOf(ReefSharkRenderState st,ReefShark.Act act) {
        return st.weight==null?(st.act==act?1F:0F):st.weight[act.ordinal()];
    }

}
