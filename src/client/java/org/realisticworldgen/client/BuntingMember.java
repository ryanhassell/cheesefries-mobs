package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.ModelShapes;
import org.realisticworldgen.fabric.fauna.BirdFlock;

public final class BuntingMember {
    private BuntingMember() {}
    public static final int TEX_W=32,TEX_H=16;
    /** The chest pivot's height in the studio (ground at 24); a flock member is built with its feet at its own origin, so its chest is 2.5 above it. */
    public static final float STUDIO_Y=21.5F,FLOCK_Y=-2.5F;
    /** ModelParts under the root of one bird: body, neck0, head, two wings. */
    public static final int PARTS=5;

    public static PartDefinition build(PartDefinition parent,float restY) {
        var body=parent.addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,0).addBox(-1.5F,-1.5F,-2.5F,3,3,4)
                .texOffs(0,8).addBox(-1.5F,-1.5F,1.5F,3,1,2)
                .texOffs(10,8).addBox(-1.5F,1.5F,-1F,1,1,1)
                .texOffs(14,8).addBox(.5F,1.5F,-1F,1,1,1),
                PartPose.offset(0,restY,.5F));
        var neck=body.addOrReplaceChild("neck0",CubeListBuilder.create(),PartPose.offset(0,-2,-2));
        neck.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(14,0).addBox(-1.5F,-1.5F,-1.5F,3,3,3)
                .texOffs(26,0).addBox(-.5F,-.5F,-2.5F,1,1,1),PartPose.ZERO);
        // the +x wing is the look's wing_l
        body.addOrReplaceChild("wing_right",ModelShapes.plane(0,12,ModelShapes.Axis.Y,0,0,-1,5,3),PartPose.offset(1.65F,.2F,-1F));
        body.addOrReplaceChild("wing_left",ModelShapes.plane(16,12,ModelShapes.Axis.Y,-5,0,-1,5,3),PartPose.offset(-1.65F,.2F,-1F));
        return body;
    }

    /** The parts of one bird in a baked model, and the one place a {@link BuntingMotion.P} turns into rotations. */
    public static final class Rig {
        final ModelPart body,neck,wingR,wingL;
        final float neckY,neckZ,bodyY;
        public Rig(ModelPart body) {
            this.body=body;
            neck=body.getChild("neck0");
            wingR=body.getChild("wing_right");wingL=body.getChild("wing_left");
            neckY=neck.y;neckZ=neck.z;bodyY=body.y;
        }
        /** A wing hangs by zRot (+ down on the +x wing) and is swept back by yRot BEFORE it hangs, so the swept wing lies along the flank;
         *  opened, it swings out level and the flap is the same zRot about the body's own axis. */
        public void apply(BuntingMotion.P p) {
            body.y=bodyY+p.crouch+p.breathe;
            body.xRot=p.pitch;body.zRot=p.roll;
            neck.y=neckY+p.peck*.8F;
            neck.z=neckZ-p.peck*.6F;
            neck.xRot=p.headPitch+p.peck*1.1F-p.pitch*.6F;
            neck.yRot=p.headYaw;neck.zRot=p.headRoll;
            float s=p.spread,hang=1.57F*(1-s),sweep=1.5F*(1-s)+p.sweep*s;
            wingR.zRot=hang-p.flapL;wingR.yRot=-sweep;wingR.zScale=wingL.zScale=.68F+.32F*s;
            wingL.zRot=-(hang-p.flapR);wingL.yRot=sweep;
        }
    }

    /** How a member of the flock is posed, from where {@link FlockDraw} put it: standing and pecking (FEED), hopping between spots, or in the
     *  air (wing effort 1). {@code dyaw} is how far it turned over the last few ticks (radians): it banks into the turn; a turn that flashes
     *  throws the wings out level (the white patches). Pure. */
    public static BuntingMotion.P memberPose(BirdFlock.Mode mode,float[] out,float dyaw,float age,float phaseOffset,float individual) {
        float fly=out[FlockDraw.FLY];
        BuntingMotion.P p;
        if(fly>.99F) {
            p=BuntingMotion.fly(BuntingMotion.frac(age/14F+phaseOffset),individual,0F);
            float bank=Mth.clamp(dyaw*10F,-1F,1F);
            p.roll=.8F*bank;
            if(out[FlockDraw.FLASH]>.5F) {p.spread=1F;p.sweep=.15F;p.flapL*=.4F;p.flapR*=.4F;}
        } else if(fly>.01F) {
            // a hop between two feeding spots: the arc is the lift FlockDraw drew, the wings flicked as in the look's hop
            float arc=Mth.clamp(out[FlockDraw.Y]/FlockDraw.HOP_HEIGHT,0F,1F);
            p=BuntingMotion.stand(BuntingMotion.frac(age/100F+phaseOffset),individual);
            p.spread=.5F*arc;p.flapL=.55F*arc;p.flapR=.4F*arc*(1+.2F*individual);
            p.pitch=-.10F-.25F*arc;
        } else {
            p=BuntingMotion.stand(BuntingMotion.frac(age/100F+phaseOffset),individual);
            float peck=out[FlockDraw.PECK];
            p.peck=Math.max(p.peck*.5F,.9F*peck);
            p.pitch=-.10F+.3F*peck;
        }
        return p;
    }
}
