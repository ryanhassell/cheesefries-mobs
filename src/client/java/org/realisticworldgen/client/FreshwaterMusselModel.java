package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;

/** MORE FAUNA MF-I19. The installed freshwater mussel: look A, the pick (mf/l19 c4d485e0d, the post-judge redo with the shell closed),
 *  copied box for box from {@code FreshwaterMusselCandidates}. Model units (16 to the block), y down, the bed line at y = 24. One rig
 *  and two skins ({@code pearl.png} and {@code swan.png}, 32 x 16): the redo retired the outline cut, so the kinds share one outline.
 *
 *  <pre>
 *  THREE boxes (the cap for a bivalve is 6, A at most 3; no part named or doing the job of an eye: a mussel has none)
 *    valve_left   5x3x1   x -2.5..2.5, y -1.5..1.5, z -1..0   the root part; carries the stand
 *    valve_right  5x3x1   z 0..1                              child of valve_left: both valves, shut, are 5 x 3 x 2
 *    siphon       2x1x1   x 1.5..3.5, y -.5..-.5+1, z -.5..+.5  child of valve_left, its tip 1 unit proud of the valve's posterior end
 *  STAND (the pick): the long axis {@link #TILT_DEG} degrees above horizontal, the umbo (anterior, -x) end lowest and the siphon
 *  highest, leaning {@link #LEAN_DEG} degrees to one side; the pivot is the shell's middle, on the bed line, so about three units
 *  of the shell are under the bed. {@code bury} moves it deeper (4 shut, one more in the local winter).
 *  </pre>
 *
 *  THE STATES. OPEN: the siphon out; three idle channels on different parts and different periods ({@link #IDLE_PERIODS}): the
 *  breath (the shell rocking on its lean, the siphon sliding with it {@link #SIPHON_LAG} of a cycle behind), the siphon's twitch, and
 *  a rare clap (the shell jerking down). CLAMPED: the renderer has eased {@code siphon} to 0 (in within 3 ticks) and {@code bury} to 4,
 *  so the shell sinks a unit and the siphon is gone: a stone with a chalk beak. PLOUGH: the shell rocks over onto its ventral edge
 *  ({@code rock}) and sways on the foot cycle ({@code plough}). Every angle is SET from the rest value, never added to last frame's.
 *  The pick has no foot box (the page's look B has one): in a plough the shell itself is what moves. */
public final class FreshwaterMusselModel extends EntityModel<FreshwaterMusselRenderState> {
    public static final int TEX_W=32,TEX_H=16;
    /** The stand: the long axis above horizontal and the lean to one side (degrees), the bed line (model y) the pivot sits on. */
    public static final float TILT_DEG=55F,LEAN_DEG=10F,BED_Y=24F;
    /** Units the siphon slides into the shell when drawn in (its tip ends up inside the valve). */
    public static final float SIPHON_SLIDE=1.25F;
    /** The idle channels' periods in ticks: the breath, the siphon's twitch, the rare clap. Their least common multiple is 3960. */
    public static final int[] IDLE_PERIODS={72,110,330};
    /** The siphon trails the shell's breath by this fraction of a cycle (A1: .05 to .25). */
    public static final float SIPHON_LAG=.15F;
    /** The plough pose the shell rocks over to (degrees and model y), as the pick's clamp-and-plough studio strip drew it. */
    public static final float PLOUGH_TILT_DEG=25F,PLOUGH_LEAN_DEG=50F,PLOUGH_Y=22.2F;

    private final ModelPart left,right,siphon;

    public FreshwaterMusselModel(ModelPart root) {
        super(root);
        left=root.getChild("valve_left");
        right=left.getChild("valve_right");
        siphon=left.getChild("siphon");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var l=root.addOrReplaceChild("valve_left",CubeListBuilder.create().texOffs(0,0).addBox(-2.5F,-1.5F,-1F,5,3,1),
                PartPose.offsetAndRotation(0F,BED_Y,0F,rad(LEAN_DEG),0F,-rad(TILT_DEG)));
        l.addOrReplaceChild("valve_right",CubeListBuilder.create().texOffs(12,0).addBox(-2.5F,-1.5F,0F,5,3,1),PartPose.ZERO);
        l.addOrReplaceChild("siphon",CubeListBuilder.create().texOffs(0,4).addBox(1.5F,-.5F,-.5F,2,1,1),PartPose.ZERO);
        return LayerDefinition.create(mesh,TEX_W,TEX_H);
    }

    private static float rad(float degrees) {return degrees*Mth.DEG_TO_RAD;}

    /** The fraction through a rare window: 0..1 inside it and -1 outside. Pure. */
    static float window(float ticks,int period,float shift,float width) {
        float f=ticks/period+shift;f-=(float)Math.floor(f);
        return f<width?f/width:-1F;
    }

    /** How far the siphon is slid from its rest (negative = into the shell) for a given eased {@code siphon}, plus its breath: it breathes only
     *  OUT from the pick's rest (0 to .3 unit), so the open siphon is never lower than the pick drew it and stays the highest part. Pure. */
    public static float siphonX(float out,float breathLag) {return -SIPHON_SLIDE*(1F-out)+.3F*(.5F+.5F*breathLag)*out;}

    @Override public void setupAnim(FreshwaterMusselRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float tau=Mth.TWO_PI,calm=Math.clamp(st.gape,0F,1F)*Math.clamp(st.siphon,0F,1F);
        float rock=Math.clamp(st.rock,0F,1F);

        // ---- the stand: the pick's pose, sunk by the eased bury (3 open, 4 shut, one more in winter) ----
        float breath=Mth.sin(t*tau/IDLE_PERIODS[0]+own);
        float lag=Mth.sin(t*tau/IDLE_PERIODS[0]+own-SIPHON_LAG*tau);
        float clap=window(t,IDLE_PERIODS[2],st.individual*.31F,.04F);
        float dip=clap<0F?0F:Mth.sin(clap*Mth.PI)*calm;
        float sway=Mth.sin(st.plough*tau);
        float y=BED_Y+(st.bury-3F)+.6F*dip;
        float lean=rad(LEAN_DEG)+rad(1.5F)*breath*calm;                        // the breath channel: the shell rocking on its lean
        float tilt=-rad(TILT_DEG)-rad(2.5F)*dip;                               // the clap channel: it jerks down and straightens
        left.x=0F;left.z=0F;left.yRot=0F;
        left.y=Mth.lerp(rock,y,PLOUGH_Y);
        left.xRot=Mth.lerp(rock,lean,rad(PLOUGH_LEAN_DEG)+.12F*sway);
        left.zRot=Mth.lerp(rock,tilt,-rad(PLOUGH_TILT_DEG)+.05F*sway);
        right.xRot=0F;right.yRot=0F;right.zRot=0F;right.x=0F;right.y=0F;right.z=0F;

        // ---- the siphon: out and breathing a beat behind the shell, a twitch now and then; in when the shell is shut ----
        siphon.x=siphonX(st.siphon,lag);
        siphon.y=0F;siphon.z=0F;
        float tw=window(t,IDLE_PERIODS[1],st.individual*.77F,.1F);
        float wig=tw<0F?0F:Mth.sin(tw*Mth.PI)*Math.clamp(st.siphon,0F,1F)*(1F-rock);
        siphon.yRot=.5F*wig;siphon.zRot=.25F*wig;siphon.xRot=0F;
    }
}
