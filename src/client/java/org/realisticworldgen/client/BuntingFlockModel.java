package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.BirdFlock;
import org.realisticworldgen.fabric.fauna.BuntingFlock;
import org.realisticworldgen.fabric.fauna.BuntingPlan;

import static org.realisticworldgen.client.FlockDraw.*;

/** SMALL FAUNA 2 (SF2-54). THE SNOW BUNTING FLOCK: {@link BirdFlock#COUNT_MAX} members, each the picked look A ({@link BuntingMember}, four parts),
 *  replacing the temporary cube-and-quads {@link FlockModel} for this species. Where every member sits is still {@link FlockDraw}; the plumage
 *  (winter or breeding) is the skin the renderer binds, never a model change. */
public final class BuntingFlockModel extends EntityModel<FlockRenderState> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"bunting_flock"),"main");
    public static final int MEMBERS=BirdFlock.COUNT_MAX;
    static final float BANK_SIGN=-1F,LOOK_AHEAD=3F;

    private final ModelPart[] groups=new ModelPart[MEMBERS];
    private final BuntingMember.Rig[] rigs=new BuntingMember.Rig[MEMBERS];
    private final float[] out=new float[FlockDraw.SIZE],ahead=new float[FlockDraw.SIZE];

    public BuntingFlockModel(ModelPart root) {
        super(root);
        for(int i=0;i<MEMBERS;i++) {
            groups[i]=root.getChild("m"+i);
            rigs[i]=new BuntingMember.Rig(groups[i].getChild("body"));
        }
    }

    public static LayerDefinition createBodyLayer() {
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        for(int i=0;i<MEMBERS;i++) {
            var group=root.addOrReplaceChild("m"+i,CubeListBuilder.create(),PartPose.ZERO);
            BuntingMember.build(group,BuntingMember.FLOCK_Y);
        }
        return LayerDefinition.create(mesh,BuntingMember.TEX_W,BuntingMember.TEX_H);
    }

    static float memberTurn(FlockRenderState state,int i,float[] out,float[] ahead) {
        // Only the full flight branch of BuntingMember.memberPose uses bank, never a hop or twitch.
        if(out[FlockDraw.FLY]<=.99F)return 0F;
        FlockDraw.place(state.mode,state.seed,i,state.ageInTicks+LOOK_AHEAD,state.fx,state.fz,state.speed,state.turn,state.patchSide,state.face,ahead);
        FlockDraw.toModel(ahead);
        return SwiftletFlockModel.turn(ahead[FlockDraw.YAW]-out[FlockDraw.YAW])*BANK_SIGN;
    }

    static final int ROLL_TICKS=32;

    /** A glide doesn't turn the server body. Follow actual interpolated travel, never its yaw. */
    static void roll(FlockRenderState s,BuntingFlock.Roll start) {
        s.rollAge=0;
        if(start==null||s.mode!=BirdFlock.Mode.FEED)return;
        float age=s.ageInTicks-start.tick();
        if(age<=0||age>=ROLL_TICKS)return;
        double dx=s.x-start.from().x,dz=s.z-start.from().z;
        double d=Math.hypot(dx,dz);
        if(!(d>.001&&d<=BuntingPlan.ROLL_BY_MAX+.1&&d<=age*BuntingPlan.ROLL_SPEED+.35))return;
        s.rollAge=age;
        s.rollDistance=(float)d;
        s.rollX=(float)(dx/d);
        s.rollZ=(float)(dz/d);
        // Keep the same world heading convention as ordinary hops and flight.
        s.rollFacing=(float)Math.atan2(dx,dz);
    }

    /** Hold the old spots in world space. The back row bounds past the waiting
     *  front row, then both hop onto their ordinary feeding spots at the end.
     *  Reuse the flight prediction buffer, which is idle during a ground hop. */
    static void leapfrog(FlockRenderState s,int i,float[] out,float[] end) {
        float t=s.rollAge,when=s.ageInTicks-t;
        place(s.mode,s.seed,i,when,s.fx,s.fz,s.speed,s.turn,s.patchSide,s.face,out);
        place(s.mode,s.seed,i,when+ROLL_TICKS,s.fx,s.fz,s.speed,s.turn,s.patchSide,s.face,end);
        float along=out[X]*s.rollX+out[Z]*s.rollZ;
        float phase=flapPhase(s.seed,i)/Mth.TWO_PI;
        boolean rear=along<0;
        float first=rear?Math.clamp((t-4*phase)/11,0F,1F):0;
        float delay=rear?18:12,duration=rear?11:15;
        float elapsed=t-delay-3*phase;
        float last=Math.clamp(elapsed/duration,0F,1F);
        float bound=4*first*(1-first),hop=4*last*(1-last);
        float advance=first*(1.1F+.23F*s.patchSide+.3F*phase-along)-s.rollDistance;
        float fromX=out[X]+advance*s.rollX,fromZ=out[Z]+advance*s.rollZ;
        out[X]=Mth.lerp(last,fromX,end[X]);
        out[Z]=Mth.lerp(last,fromZ,end[Z]);
        float up=1-Math.clamp(t/4,0F,1F),down=Math.clamp((t-29)/3,0F,1F);
        out[Y]=out[Y]*up+end[Y]*down+.84F*bound+.45F*hop;
        out[PECK]=out[PECK]*up+end[PECK]*down;
        out[FLY]=Math.max(Math.max(out[FLY]*up,end[FLY]*down),.64F*(bound+hop));
        float face=s.rollFacing;
        // The rear turns before its staggered takeoff. Keep the waiting front's turn.
        float takeoff=rear?Math.max(1F,4*phase):4;
        if(t<takeoff)face+=(1-t/takeoff)*SwiftletFlockModel.turn(out[YAW]-face);
        if(elapsed>-3) {
            // The second hop can run back or across the roll. Its world velocity, scaled by
            // the hop duration, includes the moving target's share of the centre's glide.
            // While waiting, aim at the expected takeoff heading.
            float drift=Math.min(Math.abs(elapsed),duration)*s.speed;
            float dx=end[X]-fromX+drift*s.rollX,dz=end[Z]-fromZ+drift*s.rollZ;
            if(dx*dx+dz*dz>1e-6F) {
                // A straight reversal must always turn the same way despite float roundoff.
                float across=dx*s.rollZ-dz*s.rollX;
                float turn=(float)Math.atan2(Math.abs(across)<1e-5F?0:across,dx*s.rollX+dz*s.rollZ);
                face+=Math.min(1F,1+elapsed/3)*turn;
            }
            // Turn on the ground when possible. Leave at least one tick to resume feeding.
            float rest=Math.clamp(ROLL_TICKS-delay-3*phase-duration,1F,3F);
            if(t>ROLL_TICKS-rest)face+=(1-(ROLL_TICKS-t)/rest)*SwiftletFlockModel.turn(end[YAW]-face);
        }
        out[YAW]=face;
    }

    @Override public void setupAnim(FlockRenderState state) {
        super.setupAnim(state);
        int shown=FlockDraw.members(state.count,state.distanceToCameraSq);
        for(int i=0;i<MEMBERS;i++) {
            groups[i].visible=i<shown;
            if(i>=shown) continue;
            if(state.rollAge>0&&state.mode==BirdFlock.Mode.FEED)leapfrog(state,i,out,ahead);
            else FlockDraw.place(state.mode,state.seed,i,state.ageInTicks,state.fx,state.fz,state.speed,state.turn,state.patchSide,state.face,out);
            FlockDraw.toModel(out);
            float dyaw=memberTurn(state,i,out,ahead);
            float offset=FlockDraw.flapPhase(state.seed,i)/Mth.TWO_PI;
            rigs[i].apply(BuntingMember.memberPose(state.mode,out,dyaw,state.ageInTicks,offset,offset));
            // a bunting stands with its feet on the ground: the group is its feet, the chest rides 2.5 units above them
            var g=groups[i];
            g.x=out[FlockDraw.X]*16F;g.y=24F-out[FlockDraw.Y]*16F;g.z=out[FlockDraw.Z]*16F;
            // FlockDraw aims local +Z along the path. The bill is on -Z, including during a feeding roll.
            g.yRot=out[YAW]-Mth.PI;
            g.xRot=0;g.zRot=0;
        }
    }
}
