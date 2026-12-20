package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Whale;

import static org.junit.jupiter.api.Assertions.*;

class WhaleBubblePoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void ventStaysJustAboveTheHeadAndBothFlippersBraceWithoutChangingTheStroke() {
        var root=WhaleModel.createBodyLayer().bakeRoot();
        var model=new WhaleModel(root);
        var body=root.getChild("body");
        var head=body.getChild("head");
        var flukes=body.getChild("mid").getChild("stock").getChild("peduncle").getChild("flukes");
        var stack=new PoseStack();
        var s=new WhaleRenderState();
        s.effort=.8F;
        for(int side:new int[]{-1,1}) for(int i=0;i<=34;i++) {
            s.phase=i/34F;
            s.stroke=i*.08F;
            s.turn=side*.7F;
            s.pitch=side*.25F;
            s.work=Whale.Work.CRUISE;
            model.setupAnim(s);
            float left=body.getChild("pec_left").yRot,right=body.getChild("pec_right").yRot;
            float beat=flukes.xRot;
            s.work=Whale.Work.BUBBLES;
            model.setupAnim(s);
            assertEquals(beat,flukes.xRot);
            if(i==11) {
                assertTrue(body.getChild("pec_left").yRot>left+.18F);
                assertTrue(body.getChild("pec_right").yRot<right-.18F);
            }
            var point=new Vector3f();
            model.vent(stack,point);
            assertTrue(stack.isEmpty());
            stack.pushPose();
            body.translateAndRotate(stack);
            head.translateAndRotate(stack);
            var crown=stack.last().pose().transformPosition(0,-6F/16,-3.6F/16,new Vector3f());
            stack.popPose();
            assertTrue(point.y<crown.y);
            assertEquals(.55F/6,point.distance(crown),.001F);
        }
    }

    @Test void curtainSpreadsFromASingleFixedReleaseOnEitherHeading() {
        var from=new Vec3(3.8,-16.3,-7.4);
        for(int yaw=0;yaw<360;yaw+=15) {
            var forward=Vec3.directionFromRotation(0,yaw);
            var plume=new WhaleThrows.Plume(from,forward,40);
            assertEquals(from,plume.column(1,0));
            double previous=0;
            for(int i=1;i<=34;i++) {
                double rise=i/34D;
                var left=plume.column(1,rise);
                var right=plume.column(-1,rise);
                var centre=plume.column(0,rise);
                assertTrue(left.distanceTo(right)>previous&&left.distanceTo(right)-previous<.16);
                assertTrue(left.subtract(centre).dot(forward)>0);
                assertEquals(left.distanceTo(from),right.distanceTo(from),.001);
                previous=left.distanceTo(right);
            }
            assertTrue(previous>4.9&&previous<5.2);
        }
    }

    @Test void columnsRequireLoadedWaterUpToTheRealSurface() {
        var reads=new AtomicInteger();
        var ocean=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},
                (proxy,m,args)->{
                    var p=(BlockPos)args[0];
                    return switch(m.getName()) {
                        case "hasChunkAt"->p.getX()>=0;
                        case "getBlockState"->{
                            reads.incrementAndGet();
                            if(p.getX()==1&&p.getY()==12||p.getX()==2&&p.getY()==21)
                                yield Blocks.ICE.defaultBlockState();
                            yield (p.getY()<=20?Blocks.WATER:Blocks.AIR).defaultBlockState();
                        }
                        default->throw new AssertionError(m);
                    };
                });
        double top=20+8D/9;
        assertFalse(WhaleThrows.Plume.open(ocean,new Vec3(-1,5,0),top));
        assertFalse(WhaleThrows.Plume.open(ocean,new Vec3(0,5,0),Double.NaN));
        assertEquals(0,reads.get());
        assertTrue(WhaleThrows.Plume.open(ocean,new Vec3(0,5,0),top));
        assertFalse(WhaleThrows.Plume.open(ocean,new Vec3(1,5,0),top));
        assertFalse(WhaleThrows.Plume.open(ocean,new Vec3(2,5,0),top));
    }
}
