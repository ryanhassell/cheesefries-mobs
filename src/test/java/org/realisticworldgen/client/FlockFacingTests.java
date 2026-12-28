package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.BirdFlock.Mode;
import org.realisticworldgen.fabric.fauna.BuntingFlock;
import org.realisticworldgen.fabric.fauna.BuntingPlan;

import static org.junit.jupiter.api.Assertions.*;

class FlockFacingTests {
    private final FlockRenderState state=new FlockRenderState();

    // LivingEntityRenderer rotates the flock once, then mirrors X and Y.
    private PoseStack worldPose() {
        var stack=new PoseStack();
        stack.rotateDegrees(Axis.YP,180-FlockDraw.bodyRot(state.bodyRot));
        stack.scale(-1,-1,1);
        return stack;
    }

    // Measure the actual head and bill cubes after the group, body and neck rotations.
    private Vector3f bill(ModelPart group) {
        var head=new Vector3f(Float.NaN);
        var beak=new Vector3f(Float.NaN);
        group.visit(worldPose(),(pose,path,index,box)->{
            Vector3f point;
            if(path.endsWith("/head"))point=index==0?head:beak;
            else if(path.endsWith("/bill_upper"))point=beak;
            else return;
            pose.pose().transformPosition((box.minX+box.maxX)/32,(box.minY+box.maxY)/32,(box.minZ+box.maxZ)/32,point);
        });
        beak.sub(head);
        beak.y=0;
        return beak.normalize();
    }

    private void checkFlight(EntityModel<FlockRenderState> model,Mode mode,float speed) {
        for(float yaw:new float[]{0,90,-90,179.99F,-179.99F}) {
            FlockRenderer.fill(state,mode,20,847,4,Direction.UP,yaw,0,speed);
            state.bodyRot=yaw;
            state.ageInTicks=17.25F;
            model.setupAnim(state);
            float[] x=new float[state.count],z=new float[state.count];
            for(int i=0;i<state.count;i++) {
                var g=model.root().getChild("m"+i);
                x[i]=g.x;
                z[i]=g.z;
            }
            double vx=-Math.sin(Math.toRadians(yaw))*speed,vz=Math.cos(Math.toRadians(yaw))*speed;
            state.ageInTicks+=.25F;
            model.setupAnim(state);
            for(int i=0;i<state.count;i++) {
                var g=model.root().getChild("m"+i);
                // A quarter tick of centre travel plus the member's own movement, in blocks per tick.
                double dx=vx+(g.x-x[i])/4,dz=vz-(g.z-z[i])/4;
                var facing=bill(g);
                double alignment=(facing.x*dx+facing.z*dz)/Math.hypot(dx,dz);
                assertTrue(alignment>.93,mode+" bird "+i+" yaw "+yaw+" speed "+speed+" alignment "+alignment);
            }
        }
    }

    @Test void buntingsFlyBillFirst() {
        var model=new BuntingFlockModel(BuntingFlockModel.createBodyLayer().bakeRoot());
        checkFlight(model,Mode.WHEEL,.28F);
        checkFlight(model,Mode.STREAM,.32F);
        checkFlight(model,Mode.STREAM,.06F);
    }

    @Test void swiftletsFlyBillFirst() {
        var model=new SwiftletFlockModel(SwiftletFlockModel.createBodyLayer().bakeRoot());
        checkFlight(model,Mode.WHEEL,.28F);
        checkFlight(model,Mode.STREAM,.32F);
        checkFlight(model,Mode.STREAM,.06F);
    }

    @Test void aRoostingSwiftletKeepsItsBellyAgainstTheWall() {
        var model=new SwiftletFlockModel(SwiftletFlockModel.createBodyLayer().bakeRoot());
        state.mode=Mode.ROOST;
        for(var wall:Direction.Plane.HORIZONTAL) {
            state.face=wall;
            model.setupAnim(state);
            var pose=worldPose();
            model.root().getChild("m0").translateAndRotate(pose);
            var belly=pose.last().pose().transformDirection(new Vector3f(0,1,0));
            assertEquals(wall.getStepX(),belly.x,1e-5);
            assertEquals(wall.getStepZ(),belly.z,1e-5);
        }
    }

    @Test void theInnerWingDropsWhenCirclingAStationaryCentre() {
        state.mode=Mode.WHEEL;
        state.ageInTicks=17.25F;
        for(var model:java.util.List.of(new BuntingFlockModel(BuntingFlockModel.createBodyLayer().bakeRoot()),
                                        new SwiftletFlockModel(SwiftletFlockModel.createBodyLayer().bakeRoot()))) {
            model.setupAnim(state);
            for(int i=0;i<state.count;i++) {
                var group=model.root().getChild("m"+i);
                var body=group.getChild("body");
                var pose=new PoseStack();
                group.translateAndRotate(pose);
                body.translateAndRotate(pose);
                // Compare shoulder pivots so the wingbeat itself cannot change the result.
                var right=shoulder(pose,body.getChild("wing_right"));
                var left=shoulder(pose,body.getChild("wing_left"));
                double distance=Math.hypot(right.x,right.z)-Math.hypot(left.x,left.z);
                assertTrue(distance*(right.y-left.y)<0,"the closer shoulder must be lower (larger model Y)");
            }
        }
    }

    private static Vector3f shoulder(PoseStack pose,ModelPart wing) {
        return pose.last().pose().transformPosition(wing.x/16,wing.y/16,wing.z/16,new Vector3f());
    }

    @Test void buntingsFaceTheirOwnLandingAsThePatchRollsAndStops() {
        var model=new BuntingFlockModel(BuntingFlockModel.createBodyLayer().bakeRoot());
        var start=new BuntingFlock.Roll(137,Vec3.ZERO);
        var step=BuntingPlan.ROLL_SPEED;
        // All 20 birds are in their second hop here. The short glide stops at tick 22.
        for(int k=0;k<8;k++)for(int stop:new int[]{22,40}) {
            double x=Math.cos(k*Math.PI/4),z=Math.sin(k*Math.PI/4);
            FlockRenderer.fill(state,Mode.FEED,20,847,5,Direction.UP,179,0,stop==22?0:(float)step);
            var before=new Vec3[state.count];
            int moving=0;
            for(float t:new float[]{23.375F,23.625F}) {
                state.ageInTicks=start.tick()+t;
                state.x=x*step*Math.min(t,stop);
                state.z=z*step*Math.min(t,stop);
                BuntingFlockModel.roll(state,start);
                model.setupAnim(state);
                for(int i=0;i<state.count;i++) {
                    var g=model.root().getChild("m"+i);
                    assertTrue(g.y<23);
                    var at=new Vec3(state.x+g.x/16,0,state.z-g.z/16);
                    if(before[i]==null)before[i]=at;
                    else {
                        var travel=at.subtract(before[i]);
                        if(travel.length()<.0025)continue;
                        var facing=bill(g);
                        double dot=(facing.x*travel.x+facing.z*travel.z)/travel.length();
                        assertTrue(dot>.6,"landing bird "+i+" heading "+k+" stop "+stop+" dot "+dot);
                        moving++;
                    }
                }
            }
            assertTrue(moving>0);
        }
    }

    @Test void buntingsHopTowardsTheNextFeedingSpot() {
        var model=new BuntingFlockModel(BuntingFlockModel.createBodyLayer().bakeRoot());
        state.count=1;
        var g=model.root().getChild("m0");
        int hops=0;
        for(int i=0;i<200;i++) {
            float x=g.x,z=g.z;
            state.ageInTicks=i;
            model.setupAnim(state);
            if(i==0||g.y>=23)continue;
            var facing=bill(g);
            assertTrue(facing.x*(g.x-x)-facing.z*(g.z-z)>0);
            hops++;
        }
        assertTrue(hops>0);
    }
}
