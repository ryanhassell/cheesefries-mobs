package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.BirdFlock.Mode;
import org.realisticworldgen.fabric.fauna.BuntingFlock;

import static org.junit.jupiter.api.Assertions.*;

class BirdFlockBoundsTests {
    private static AABB body(boolean bunting,float scale) {
        double r=(bunting?1.25:1)*scale;
        return new AABB(-r,0,-r,r,(bunting?.8:1)*scale,r);
    }

    @Test void aVisibleTrailingBirdKeepsItsFlockButTheDistanceLimitStays() {
        float fov=(float)Math.toRadians(70),aspect=16F/9;
        var view=new Matrix4f().rotationY(-(float)Math.atan(Math.tan(fov/2)*aspect));
        var frustum=new Frustum(view,new Matrix4f().perspective(fov,aspect,.05F,256,false));
        frustum.prepare(0,0,0);
        for(var mode:new Mode[]{Mode.WHEEL,Mode.STREAM,Mode.FEED}) {
            boolean bunting=mode!=Mode.STREAM;
            float speed=mode==Mode.WHEEL?.28F:bunting?0:.32F;
            double x=bunting?1.85:1.65;
            var box=body(bunting,1).move(x,-.6,-12);
            var fixed=BirdFlockRenderer.visualBounds(box,1,mode,5,Direction.UP,-90,speed,false).inflate(.5);
            var p=new float[FlockDraw.SIZE];
            FlockDraw.place(mode,mode==Mode.FEED?864:847,mode==Mode.FEED?5:2,
                    mode==Mode.FEED?137:17.25F,1,0,speed,0,5,Direction.UP,p);
            assertTrue(x+p[FlockDraw.X]<0,"member origin in view");
            assertFalse(frustum.isVisible(box.inflate(.5)));
            assertTrue(frustum.isVisible(fixed));
            assertFalse(frustum.isVisible(fixed.move(6,0,0)));
            assertTrue(fixed.maxX<x+3,"lag must not extend ahead");
        }
        assertEquals(20,FlockDraw.members(20,48*48));
        assertEquals(0,FlockDraw.members(20,48*48+.01));
    }

    @Test void coversBakedFlightFeedingAndCeilingPosesAtPartialTicks() {
        check(new BuntingFlockModel(BuntingFlockModel.createBodyLayer().bakeRoot()),true);
        check(new SwiftletFlockModel(SwiftletFlockModel.createBodyLayer().bakeRoot()),false);
    }

    private static void check(EntityModel<FlockRenderState> model,boolean bunting) {
        var s=new FlockRenderState();
        var v=new Vector3f();
        for(int k=0;k<32;k++)for(int scenario=0;scenario<3;scenario++) {
            var mode=scenario==0?Mode.WHEEL:bunting?Mode.FEED:scenario==1?Mode.STREAM:Mode.ROOST;
            float yaw=k*45-180,age=k+.25F,scale=.5F+.5F*(k%3);
            float speed=mode==Mode.WHEEL?.28F:mode==Mode.STREAM?.32F:0;
            var face=mode==Mode.ROOST&&k%2==0?Direction.WEST:Direction.UP;
            FlockRenderer.fill(s,mode,bunting?20:40,847+k,3+k%3,face,yaw,4,speed);
            s.ageInTicks=137+age;
            if(bunting) {
                s.x=s.fx*age*.09;s.z=s.fz*age*.09;
                BuntingFlockModel.roll(s,scenario==2?new BuntingFlock.Roll(137,Vec3.ZERO):null);
                assertEquals(scenario==2,s.rollAge>0);
            }
            model.setupAnim(s);
            var stack=new PoseStack();
            stack.scale(scale,scale,scale);
            stack.rotateDegrees(Axis.YP,180-FlockDraw.bodyRot(yaw));
            stack.scale(-1,-1,1);
            stack.translate(0,-1.501F,0);
            var bounds=BirdFlockRenderer.visualBounds(body(bunting,scale),scale,mode,s.patchSide,s.face,yaw,speed,s.rollAge>0).inflate(.5);
            for(int i=0;i<s.count;i++)model.root().getChild("m"+i).visit(stack,(pose,path,id,cube)->{
                for(int corner=0;corner<8;corner++) {
                    v.set((corner&1)==0?cube.minX:cube.maxX,(corner&2)==0?cube.minY:cube.maxY,
                            (corner&4)==0?cube.minZ:cube.maxZ).mul(1F/16);
                    pose.pose().transformPosition(v);
                    if(!bounds.contains(v.x,v.y,v.z))fail(mode+" "+path+" "+v+" outside "+bounds);
                }
            });
        }
    }
}
