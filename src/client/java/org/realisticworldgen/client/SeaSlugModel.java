package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.fauna.SeaSlug;

/** SMALL FAUNA 2.22 (SF2-56). The sea slug, the picked look B (user, 2026-10-20: "B fix the dark spots", sf2/look-sea_slug, r2b
 *  01aa4e1c5: no dark front patches on the head, one soft dark texel a side only), in the game. EIGHT parts, six long and three wide
 *  at the foot and the head, nothing wider than 4 (the rows flare to the width of the foot):
 *
 *  <pre>
 *   body       the foot (3 x 1 x 3) and the mantle on it (2 x 1 x 3), two boxes in one part
 *   head       a 3 x 2 x 1 plate hinged at the body's front: it noses, it turns
 *   horn_l/r   two rhinophores, planes 1 x 2 yawed out about 45 degrees, a texel apart on the head's top corners; each pulls in on its own beat
 *   row_l/r    the two cerata rows: planes 3 x 2 standing on the mantle's top edges, cut to three fingers, flared outwards
 *   tail       the foot's tail, 2 x 1 x 2 hinged at the rear: the glide's wave passes down the body and the tail answers late
 *   gill       the plume, two planes crossed (3 x 2)
 *  </pre>
 *
 *  <p>UV sheet 32 x 32 (the drawing is the top 24 rows; nativeTextures wants a power of two), four skins on ONE layout:
 *  {@code textures/entity/sea_slug/<kind>.png} for SPANISH_SHAWL, LEMON, OPALESCENT and ROSE (the entity's {@code variant}). The
 *  contract (2.22): {@code withdraw} pulls in the rhinophores and the plume, nothing else; {@code sway} swings the cerata rows;
 *  {@code glide} and {@code wave} ripple the foot. */
public final class SeaSlugModel extends EntityModel<SeaSlugRenderState> {
    static final float BODY_Y=24F,GILL_LEAN=.20F,FLARE=.42F,ROW_Y=.66F,GILL_Y=.66F;
    /** The skin file of each variant, in the entity's variant order. */
    public static final String[] KINDS={"spanish_shawl","lemon","opalescent","rose"};

    private final ModelPart body,head,hornL,hornR,rowL,rowR,tail,gill;

    public SeaSlugModel(ModelPart root) {
        super(root);
        body=root.getChild("body");
        head=body.getChild("head");
        hornL=head.getChild("horn_l");
        hornR=head.getChild("horn_r");
        rowL=body.getChild("row_l");
        rowR=body.getChild("row_r");
        tail=body.getChild("tail");
        gill=body.getChild("gill");
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create()
                        .texOffs(0,0).addBox(-1.5F,-1,-2,3,1,3)      // foot
                        .texOffs(0,4).addBox(-1,-2,-2,2,1,3),        // mantle
                PartPose.offset(0,BODY_Y,0));
        var head=body.addOrReplaceChild("head",CubeListBuilder.create()
                        .texOffs(0,8).addBox(-1.5F,-1,-1,3,2,1),
                PartPose.offset(0,-1,-2));
        head.addOrReplaceChild("horn_l",CubeListBuilder.create().texOffs(16,0).addBox(-.5F,-2,0,1,2,0),
                PartPose.offsetAndRotation(-1,-1,-.5F,0,.75F,0));
        head.addOrReplaceChild("horn_r",CubeListBuilder.create().texOffs(20,0).addBox(-.5F,-2,0,1,2,0),
                PartPose.offsetAndRotation(1,-1,-.5F,0,-.75F,0));
        body.addOrReplaceChild("row_l",CubeListBuilder.create().texOffs(0,16).addBox(0,-3,-1.5F,0,3,3),
                PartPose.offsetAndRotation(-.7F,-2,-.5F,0,0,-FLARE));
        body.addOrReplaceChild("row_r",CubeListBuilder.create().texOffs(8,16).addBox(0,-3,-1.5F,0,3,3),
                PartPose.offsetAndRotation(.7F,-2,-.5F,0,0,FLARE));
        body.addOrReplaceChild("tail",CubeListBuilder.create()
                        .texOffs(0,12).addBox(-1,-.5F,0,2,1,1)
                        .texOffs(0,14).addBox(-.5F,0F,1,1,.5F,1),
                PartPose.offset(0,-.5F,1));
        body.addOrReplaceChild("gill",CubeListBuilder.create()
                        .texOffs(16,4).addBox(-1.5F,-3,0,3,3,0)
                        .texOffs(16,8).addBox(0,-3,-1.5F,0,3,3),
                PartPose.offsetAndRotation(0,-2,.5F,GILL_LEAN,0,0));
        return LayerDefinition.create(mesh,32,32);
    }

    @Override public void setupAnim(SeaSlugRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI,g=st.glide,w=st.withdraw,sw=st.sway,wave=st.wave;
        float breath=MobAnimations.breathe(t,.12F,own);

        // ---- THE BODY, then the head leading it and the tail answering late: the wave passes down the slug ----
        body.y=BODY_Y-.12F*g*(.5F+.5F*Mth.sin(wave))-.05F*(1-g)*(.5F+.5F*breath);
        body.xRot=.04F*g*Mth.sin(wave+1F)+.02F*Mth.sin(t*.05F+own);
        body.yRot=.07F*g*Mth.sin(wave*.5F+own)+.03F*Mth.sin(t*.031F+own);
        body.zRot=.03F*Mth.sin(t*.043F+own*2)+.02F*breath*(1-g);
        body.zScale=1+.04F*g*Mth.sin(wave);
        head.xRot=-.05F+.05F*Mth.sin(t*.09F+own)+g*.12F*Mth.sin(wave-.6F);
        head.yRot=.14F*Mth.sin(t*.05F+own*2)*(1-.5F*w)+g*.12F*Mth.sin(wave*.5F+own+.5F);
        head.zRot=.03F*Mth.sin(t*.037F+own+2F);
        tail.yRot=.06F*Mth.sin(t*.06F+own+1F)+g*.30F*Mth.sin(wave-1.3F);
        tail.xRot=.04F*Mth.sin(t*.05F+own)+g*.07F*Mth.sin(wave-2F);

        // ---- THE HORNS: two stalks, never alike -- different tilts, different beats, the right a beat late to draw in ----
        float wl=w,wr=Math.clamp(w*1.25F-.12F,0,1);
        hornL.xRot=-.12F+.12F*Mth.sin(t*.12F+own)-.16F*g;
        hornL.yRot=.75F+.10F*Mth.sin(t*.06F+own+1.3F)*(1-wl);
        hornL.zRot=-.20F+.06F*Mth.sin(t*.08F+own+1F);
        hornL.yScale=1-.85F*wl;
        hornR.xRot=-.10F+.10F*Mth.sin(t*.10F+own+2.2F)-.16F*g;
        hornR.yRot=-.75F+.12F*Mth.sin(t*.05F+own+.4F)*(1-wr);
        hornR.zRot=.24F+.05F*Mth.sin(t*.07F+own+3F);
        hornR.yScale=1-.85F*wr;

        // ---- THE TWO ROWS of cerata: flared, rocking out of step ----
        rowL.zRot=-FLARE+.09F*Mth.sin(t*.13F+own)+sw*.28F*Mth.sin(t*.4F+own);
        rowR.zRot=FLARE+.09F*Mth.sin(t*.11F+own+1.9F)+sw*.28F*Mth.sin(t*.4F+own+2.3F);
        rowL.xRot=.08F*Mth.sin(t*.10F+own+.7F)+sw*.14F*Mth.sin(t*.35F+own+2F);
        rowR.xRot=.08F*Mth.sin(t*.09F+own+2.6F)+sw*.14F*Mth.sin(t*.33F+own+4F);
        rowL.yScale=rowR.yScale=ROW_Y;
        rowL.yRot=.05F*Mth.sin(t*.07F+own);
        rowR.yRot=.05F*Mth.sin(t*.08F+own+1.4F);

        // ---- THE GILL: answers the rows a beat late; folds in on the withdraw ----
        gill.zRot=.10F*Mth.sin(t*.14F+own+.5F)+sw*.24F*Mth.sin(t*.38F+own-.4F);
        gill.xRot=GILL_LEAN+.07F*Mth.cos(t*.1F+own)+sw*.10F*Mth.sin(t*.3F+own+1F)-.12F*w;
        gill.yRot=.18F*Mth.sin(t*.045F+own);
        gill.yScale=GILL_Y*(1-.88F*w);
        gill.xScale=gill.zScale=1-.4F*w;
        if(st.graze>0&&st.graze<SeaSlug.GRAZE_TICKS&&w==0) graze(st.graze);
        else if(st.holdfast!=0&&w==0) investigate(st.holdfast);
    }

    private void investigate(float turn) {
        float f=Math.abs(turn);
        // Keep the sole planted. The head lifts and turns while both rhinophores fan forward.
        body.y=Mth.lerp(f,body.y,BODY_Y);
        body.xRot*=1-f;
        body.zRot*=1-f;
        body.zScale=Mth.lerp(f,body.zScale,1F);
        tail.xRot*=1-f;
        head.z+=.35F*f;
        head.xRot=Mth.lerp(f,head.xRot,-.54F);
        head.yRot=head.yRot*(1-f)-.72F*turn;
        head.zRot*=1-f;
        hornL.xRot=Mth.lerp(f,hornL.xRot,1.06F);
        hornR.xRot=Mth.lerp(f,hornR.xRot,1.06F);
        hornL.yRot*=1-f;
        hornR.yRot*=1-f;
        hornL.zRot-=.08F*f;
        hornR.zRot+=.08F*f;
    }

    private void graze(float tick) {
        float settle=Math.min(1F,Math.min(tick,SeaSlug.GRAZE_TICKS-tick)/4F);
        settle=settle*settle*(3F-2F*settle);
        // Plant the sole. Two slow lifts and rasps, with a small sideways sweep of the rhinophores.
        float phase=Math.clamp((tick-4F)/(SeaSlug.GRAZE_TICKS-8F),0F,1F)*Mth.TWO_PI;
        float press=.5F-.5F*Mth.cos(phase*2F);
        float sweep=Mth.sin(phase);
        body.y=Mth.lerp(settle,body.y,BODY_Y);
        body.xRot*=1-settle;
        body.zRot*=1-settle;
        body.zScale=Mth.lerp(settle,body.zScale,1F);
        tail.xRot*=1-settle;
        head.yRot=Mth.lerp(settle,head.yRot,.14F*sweep);
        head.zRot*=1-settle;
        head.xRot=Mth.lerp(settle,head.xRot,-.34F+.62F*press);
        // A 2 by 1 plate pivoted at its rear centre. Lift the hinge as the lip presses down.
        float floor=Mth.cos(head.xRot)+Math.max(0F,Mth.sin(head.xRot));
        head.y=Mth.lerp(settle,head.y,-floor-.02F);
        hornL.zRot-=settle*(.23F*press+.10F*sweep);
        hornR.zRot+=settle*(.23F*press-.10F*sweep);
    }
}
