package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Orca;

import static org.junit.jupiter.api.Assertions.*;

class OrcaSeabedTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final class Shelf implements BlockGetter {
        final java.util.Set<BlockPos> reads=new java.util.HashSet<>();
        boolean audit;
        BlockPos rock;
        BlockState floor=Blocks.STONE.defaultBlockState();
        @Override public int getMinY() {return -64;}
        @Override public int getHeight() {return 384;}
        @Override public BlockEntity getBlockEntity(BlockPos p) {return null;}
        @Override public FluidState getFluidState(BlockPos p) {return getBlockState(p).getFluidState();}
        @Override public BlockState getBlockState(BlockPos p) {
            if(audit) assertTrue(reads.add(p.immutable()),"duplicate block read at "+p);
            return p.equals(rock)?floor:Blocks.WATER.defaultBlockState();
        }
    }

    @Test void divingJawAndPaddlesClearIsolatedLedgesInEveryDirection() {
        var terrain=new Shelf();
        var probe=new OrcaSeabed();
        var root=OrcaModel.createBodyLayer().bakeRoot();
        var model=new OrcaModel(root);
        var s=new OrcaRenderState();
        s.x=-6.82;s.y=64;s.z=10.33;
        s.work=Orca.Work.DIVE;s.phase=.5F;s.stroke=2.8F;s.effort=1;
        for(float age:new float[]{1,.5F}) for(float scale:new float[]{1,1.25F})
            for(float turn:new float[]{0,1,-1}) for(int yaw:new int[]{0,90,-90,135}) {
                s.ageScale=age;s.scale=scale;s.turn=turn;s.bodyRot=yaw;
                s.floorDistance=Float.POSITIVE_INFINITY;
                model.setupAnim(s);
                var body=root.getChild("body");
                float free=body.y;
                double angle=Math.toRadians(yaw),cos=Math.cos(angle),sin=Math.sin(angle);
                var ledges=new java.util.HashMap<BlockPos,Float>();
                root.visit(new PoseStack(),(pose,path,id,cube)->{
                    if(!path.endsWith("/jaw")&&!path.contains("/tip_")) return;
                    var point=new Vector3f();
                    for(var face:cube.polygons) for(var v:face.vertices()) {
                        pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                        if(point.y<=1.501F) continue;
                        var rock=BlockPos.containing(s.x+(point.x*cos+point.z*sin)*scale,s.y-1,
                                s.z+(point.x*sin-point.z*cos)*scale);
                        ledges.merge(rock,(point.y-1.501F)*scale,Math::max);
                    }
                });
                assertFalse(ledges.isEmpty());
                for(var e:ledges.entrySet()) {
                    terrain.rock=e.getKey();
                    s.floorDistance=probe.distance(terrain,s);
                    model.setupAnim(s);
                    float raised=(free-body.y)*scale/16;
                    assertTrue(raised>=e.getValue(),"buried at "+terrain.rock+" yaw "+yaw+" scale "+age*scale);
                }
                terrain.rock=null;
                terrain.reads.clear();
                terrain.audit=true;
                s.floorDistance=probe.distance(terrain,s);
                model.setupAnim(s);
                assertEquals(free,body.y,.001,"open water retains the pose");
                assertTrue(terrain.reads.size()<=60,"bounded local column probes");
                terrain.audit=false;
            }
    }

    @Test void aLowerSlabTakesHalfABlockLessLiftThanStone() {
        var terrain=new Shelf();
        terrain.rock=new BlockPos(0,63,2);
        var probe=new OrcaSeabed();
        var s=new OrcaRenderState();
        s.x=.1;s.y=64;s.z=.1;s.work=Orca.Work.DIVE;s.phase=.5F;s.effort=1;s.stroke=2.8F;
        float stone=probe.distance(terrain,s);
        assertTrue(Float.isFinite(stone),"head over solid rock");
        terrain.floor=Blocks.STONE_SLAB.defaultBlockState();
        assertEquals(.5F,probe.distance(terrain,s)-stone,.001);
    }
}
