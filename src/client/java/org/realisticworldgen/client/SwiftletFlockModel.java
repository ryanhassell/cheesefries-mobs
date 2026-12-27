package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.BirdFlock;

/** SMALL FAUNA 2 (SF2-54). THE CAVE SWIFTLET FLOCK: {@link BirdFlock#COUNT_MAX} members, each the picked look B on the woodpecker's part names
 *  ({@link SwiftletMember}), replacing the temporary cube-and-quads {@link FlockModel} for this species. Where every member sits is still
 *  {@link FlockDraw}; this class only says how each one is posed there. A member WHEELING or STREAMING flaps, glides or banks (the way it is
 *  turning is read off its own place a few ticks on, so a bird banks INTO its circle), and a member CLINGING (ROOST) puts its wings away over
 *  its back and hangs belly to the surface. One 32 x 32 sheet. */
public final class SwiftletFlockModel extends EntityModel<FlockRenderState> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"swiftlet_flock"),"main");
    public static final int MEMBERS=BirdFlock.COUNT_MAX;
    /** The way round a wheeling bird banks for a given turn of its heading: dyaw is taken in the model frame (yaw = PI - world yaw), where a positive turn is to the bird's RIGHT, and a positive body zRot drops the +x wing, which is the bird's LEFT, so a right turn needs the negative roll. */
    static final float BANK_SIGN=-1F;
    /** How far ahead (ticks) a member's own heading is compared to find which way it is turning. */
    static final float LOOK_AHEAD=3F;

    private final ModelPart[] groups=new ModelPart[MEMBERS];
    private final SwiftletMember.Rig[] rigs=new SwiftletMember.Rig[MEMBERS];
    private final float[] out=new float[FlockDraw.SIZE],ahead=new float[FlockDraw.SIZE];

    public SwiftletFlockModel(ModelPart root) {
        super(root);
        for(int i=0;i<MEMBERS;i++) {
            groups[i]=root.getChild("m"+i);
            rigs[i]=new SwiftletMember.Rig(groups[i].getChild("body"));
        }
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        for(int i=0;i<MEMBERS;i++) {
            var group=root.addOrReplaceChild("m"+i,CubeListBuilder.create(),PartPose.ZERO);
            SwiftletMember.build(group,0F);
        }
        return LayerDefinition.create(mesh,SwiftletMember.TEX_W,SwiftletMember.TEX_H);
    }

    /** Which of the look's poses a member is in, and the phase of its cycle. Pure. {@code dyaw} is how far its heading turned over
     *  {@link #LOOK_AHEAD} ticks, signed. */
    static String stateOf(BirdFlock.Mode mode,float[] out,float dyaw,float age,float offset,float[] phaseOut) {
        if(out[FlockDraw.CLING]>.5F) {phaseOut[0]=BuntingMotion.frac(age/80F+offset);return "fold";}
        if(mode==BirdFlock.Mode.STREAM) {phaseOut[0]=BuntingMotion.frac(age/16F+offset);return "stream";}
        float bank=Math.clamp(dyaw*10F*BANK_SIGN,-1F,1F);
        if(Math.abs(bank)>.35F) {phaseOut[0]=BuntingMotion.frac(age/50F+offset);return bank>0?"wheel":"wheel-r";}
        // a straight stretch: beats and glides, each member at its own point of the cycle
        float c=BuntingMotion.frac(age/90F+offset);
        if(c<.45F) {phaseOut[0]=BuntingMotion.frac(age/6F+offset);return "flap";}
        phaseOut[0]=BuntingMotion.frac(age/60F+offset);return "glide";
    }

    static float memberTurn(FlockRenderState state,int i,float[] out,float[] ahead) {
        // Fold and stream select their own poses before stateOf reads the turn.
        if(out[FlockDraw.CLING]>.5F||state.mode==BirdFlock.Mode.STREAM)return 0F;
        FlockDraw.place(state.mode,state.seed,i,state.ageInTicks+LOOK_AHEAD,state.fx,state.fz,state.speed,state.turn,state.patchSide,state.face,ahead);
        FlockDraw.toModel(ahead);
        return SwiftletFlockModel.turn(ahead[FlockDraw.YAW]-out[FlockDraw.YAW]);
    }

    @Override public void setupAnim(FlockRenderState state) {
        super.setupAnim(state);
        int shown=FlockDraw.members(state.count,state.distanceToCameraSq);
        var phase=new float[1];
        for(int i=0;i<MEMBERS;i++) {
            groups[i].visible=i<shown;
            if(i>=shown) continue;
            FlockDraw.place(state.mode,state.seed,i,state.ageInTicks,state.fx,state.fz,state.speed,state.turn,state.patchSide,state.face,out);
            FlockDraw.toModel(out);
            float dyaw=memberTurn(state,i,out,ahead);
            float offset=FlockDraw.flapPhase(state.seed,i)/Mth.TWO_PI;
            String pose=stateOf(state.mode,out,dyaw,state.ageInTicks,offset,phase);
            rigs[i].apply(SwiftletMember.pose(pose,phase[0],offset),0F);
            place(groups[i],out,state.face);
        }
    }

    /** An angle difference wrapped to (-PI, PI]. */
    static float turn(float d) {return (float)Math.atan2(Math.sin(d),Math.cos(d));}

    /** The members group: where it is, which way it faces, and (clinging) belly to the surface it holds. */
    static void place(ModelPart group,float[] out,Direction face) {
        group.x=out[FlockDraw.X]*16F;
        group.y=24F-out[FlockDraw.Y]*16F;
        group.z=out[FlockDraw.Z]*16F;
        boolean cling=out[FlockDraw.CLING]>.5F;
        // The bill points down local -Z. A roost keeps its surface orientation.
        group.yRot=out[FlockDraw.YAW]-(cling?0F:Mth.PI);
        group.zRot=cling&&face==Direction.UP?Mth.PI:0F;
        group.xRot=cling&&face.getAxis()!=Direction.Axis.Y?-Mth.HALF_PI:0F;
    }
}
