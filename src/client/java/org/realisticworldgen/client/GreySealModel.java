package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.GreySealRenderState.Pose;
import org.realisticworldgen.fabric.fauna.GreySeal;

import java.util.Objects;

import static org.realisticworldgen.client.SealClips.HEAD;
import static org.realisticworldgen.client.SealClips.SIZE;
import static org.realisticworldgen.client.SealClips.TORSO;

/** The bull and cow share a rig. The pup follows the same seven tracks from its own rest pose. */
public final class GreySealModel extends EntityModel<GreySealRenderState> {
    private static final StudioRig.Rig ADULT=StudioRig.read("grey_seal");
    private static final StudioRig.Rig PUP=StudioRig.read("grey_seal_pup");
    private static final float[] REST=adultRest();
    public static final float GALUMPH_PER_POS=.35F;

    public static LayerDefinition createBodyLayer() {return StudioRig.bake(ADULT);}
    public static LayerDefinition createPupLayer() {return StudioRig.bake(PUP);}

    private final ModelPart[] bones=new ModelPart[SIZE/6];
    private final float[] frame=new float[SIZE],other=new float[SIZE];

    public GreySealModel(ModelPart root) {
        super(root);
        var parts=root.createPartLookup();
        for(int b=0;b<bones.length;b++) {
            String name=SealClips.bone(b);
            bones[b]=Objects.requireNonNull(parts.apply(name),name);
        }
    }

    private static float[] adultRest() {
        float[] rest=new float[SIZE];
        for(int b=0;b<SIZE/6;b++) {
            for(var part:ADULT.parts()) {
                if(part.name().equals(SealClips.bone(b))&&part.rotation()!=null)
                    System.arraycopy(part.rotation(),0,rest,b*6,3);
            }
        }
        return rest;
    }

    /** Pass elapsed work ticks for the one-shot catch, entity ticks for loops and corrected travel for galumph. */
    public static float phaseFor(Pose pose,float ticks,float own,float walkPos) {
        if(pose==Pose.CATCH) return Math.clamp(ticks/GreySeal.CATCH_SHOWN,0F,1F);
        float phase=pose==Pose.GALUMPH?walkPos*GALUMPH_PER_POS:ticks/SealClips.length(pose)+own;
        return phase-(float)Math.floor(phase);
    }

    private static float smooth(float t) {
        t=Math.clamp(t,0F,1F);
        return t*t*(3-2*t);
    }

    private static float fadeTicks(Pose from,Pose to) {
        if(to==Pose.CATCH||to==Pose.FLEE) return 4;
        if(from==Pose.SLEEP||to==Pose.SLEEP) return 12;
        return GreySeal.RenderClock.BLEND_TICKS;
    }

    @Override public void setupAnim(GreySealRenderState st) {
        super.setupAnim(st);
        float walk=BabyWalk.pos(st.walkAnimationPos,st.isBaby);
        Pose base=st.pose==Pose.BOTTLE?Pose.SWIM:st.pose;
        sample(base,phaseFor(base,base==Pose.CATCH?st.poseAge:st.ageInTicks,st.individual,walk),st.isBaby,frame);
        if(st.previous!=null&&st.previous!=base) {
            float duration=fadeTicks(st.previous,base);
            float elapsed=st.poseAge+st.swimLead;
            if(elapsed<duration) {
                float ticks=st.previous==Pose.CATCH?st.previousAge:st.ageInTicks;
                sample(st.previous,phaseFor(st.previous,ticks,st.individual,walk),st.isBaby,other);
                blend(1-smooth(elapsed/duration));
            }
        }
        // A separate lift clock keeps the stroke moving during both entry and release.
        if(st.bottle>0) {
            sample(Pose.BOTTLE,phaseFor(Pose.BOTTLE,st.ageInTicks,st.individual,walk),st.isBaby,other);
            blend(smooth(st.bottle));
        }
        apply(st.isBaby);
    }

    /** Drive a clip directly at its normalized phase for a pose sheet or inspection. */
    public void pose(Pose pose,float t,float age,float own,boolean pup) {
        sample(pose,t,pup,frame);
        apply(pup);
    }

    private static void sample(Pose pose,float phase,boolean pup,float[] out) {
        SealClips.sample(pose,phase,out);
        if(pose==Pose.NURSE&&pup) {
            // The cow looks down and sideways. Her pup reaches up with a much shorter turn.
            out[HEAD]*=-.8F;
            out[HEAD+1]*=.15F;
            out[HEAD+2]*=.4F;
        } else if(pose==Pose.BOTTLE&&!pup) {
            // The adult's low muzzle needs extra clearance above the breathing waterline.
            out[TORSO+4]+=1.25F;
            out[HEAD+5]-=.375F;
        }
    }

    private void blend(float weight) {
        for(int i=0;i<SIZE;i++) frame[i]=Mth.lerp(weight,frame[i],other[i]);
    }

    private void apply(boolean pup) {
        float size=pup?.5F:1;
        for(int b=0;b<bones.length;b++) {
            int i=b*6;
            ModelPart part=bones[b];
            PartPose start=part.getInitialPose();
            // Studio angles are absolute. Transfer their change from adult rest to each baked joint.
            part.xRot=start.xRot()-(frame[i]-REST[i])*Mth.DEG_TO_RAD;
            part.yRot=start.yRot()-(frame[i+1]-REST[i+1])*Mth.DEG_TO_RAD;
            part.zRot=start.zRot()+(frame[i+2]-REST[i+2])*Mth.DEG_TO_RAD;
            part.x=start.x()-size*frame[i+3];
            part.y=start.y()-size*frame[i+4];
            part.z=start.z()+size*frame[i+5];
        }
    }
}
