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
        int surface=320;
        BlockState floor=Blocks.STONE.defaultBlockState();
        @Override public int getMinY() {return -64;}
        @Override public int getHeight() {return 384;}
        @Override public BlockEntity getBlockEntity(BlockPos p) {return null;}
        @Override public FluidState getFluidState(BlockPos p) {return getBlockState(p).getFluidState();}
        @Override public BlockState getBlockState(BlockPos p) {
            if(audit) assertTrue(reads.add(p.immutable()),"duplicate block read at "+p);
            if(p.getY()>=surface) return Blocks.AIR.defaultBlockState();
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

    @Test void divingJawClearsColumnsBetweenItsCornersAcrossChunkSeams() {
        var terrain=new Shelf();
        terrain.audit=true;
        var probe=new OrcaSeabed();
        var root=OrcaModel.createBodyLayer().bakeRoot();
        var model=new OrcaModel(root);
        var s=new OrcaRenderState();
        s.y=64;s.work=Orca.Work.DIVE;s.phase=.48F;s.effort=1;
        s.stroke=.375F*net.minecraft.util.Mth.TWO_PI;
        for(int edge:new int[]{16,-16}) for(int yaw:new int[]{0,90,180,-90}) {
            double angle=Math.toRadians(yaw),cos=Math.cos(angle),sin=Math.sin(angle);
            s.bodyRot=yaw;
            s.x=edge+.5+1.645*sin;
            s.z=edge+.5-1.645*cos;
            terrain.rock=new BlockPos(edge,63,edge);
            terrain.reads.clear();
            s.floorDistance=probe.distance(terrain,s);
            model.setupAnim(s);
            var jaw=new Vector3f();
            root.visit(new PoseStack(),(pose,path,id,cube)->{
                if(path.endsWith("/jaw"))
                    pose.pose().transformPosition(.5F/16,cube.maxY/16,(cube.minZ+3.5F)/16,jaw);
            });
            // Centre of an opaque underside texel, inside this column in every orientation.
            assertEquals(terrain.rock,BlockPos.containing(s.x+jaw.x*cos+jaw.z*sin,63,s.z+jaw.x*sin-jaw.z*cos));
            double gap=s.y+1.501-jaw.y-64;
            assertTrue(gap>=0,"jaw buried at "+terrain.rock+" yaw "+yaw);
            assertTrue(gap<.12,"the deeper nose over open water must not set this column's lift");
            assertTrue(terrain.reads.contains(terrain.rock));
        }
    }

    @Test void aBankedDiveDoesNotRaiseTheHeadOutOfTheWaterForTheJawEdge() {
        var terrain=new Shelf();
        terrain.rock=new BlockPos(16,60,16);
        terrain.surface=63;
        terrain.audit=true;
        var probe=new OrcaSeabed();
        var s=new OrcaRenderState();
        s.x=16.469762;s.z=14.906978;s.y=60.8;
        s.work=Orca.Work.DIVE;s.phase=.48F;s.turn=-1;s.effort=1;
        s.floorDistance=probe.distance(terrain,s);
        var root=OrcaModel.createBodyLayer().bakeRoot();
        new OrcaModel(root).setupAnim(s);
        terrain.reads.clear();
        var top=new BlockPos(16,terrain.surface-1,16);
        double waterline=top.getY()+(double)terrain.getFluidState(top).getHeight(terrain,top);
        var point=new Vector3f();
        root.visit(new PoseStack(),(pose,path,id,cube)->{
            if(!path.endsWith("/head")) return;
            for(var face:cube.polygons) for(var v:face.vertices()) {
                pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                assertTrue(s.y+1.501-point.y<=waterline-.001);
            }
        });
    }

    @Test void lowerEdgeOfAnIsolatedShelfReleasesTheAddedJawLift() {
        var terrain=new Shelf();
        terrain.rock=new BlockPos(16,60,16);
        var probe=new OrcaSeabed();
        var s=new OrcaRenderState();
        s.x=16.5;s.z=14.855;s.work=Orca.Work.DIVE;s.phase=.48F;s.effort=1;
        s.stroke=.375F*net.minecraft.util.Mth.TWO_PI;
        var root=OrcaModel.createBodyLayer().bakeRoot();
        var model=new OrcaModel(root);
        s.floorDistance=Float.POSITIVE_INFINITY;
        model.setupAnim(s);
        var body=root.getChild("body");
        float free=body.y,previous=0;
        for(int step=-1;step<=20;step++) {
            s.y=60+step*.05;
            s.floorDistance=probe.distance(terrain,s);
            model.setupAnim(s);
            float lift=(free-body.y)/16;
            assertTrue(lift>=previous-.0001F&&lift-previous<.05F);
            previous=lift;
        }
        assertTrue(previous>.7F);
    }

    @Test void crossingTheLipWithTheJawEdgeDoesNotPopTheWholeAnimalUpOrDown() {
        var terrain=new Shelf();
        terrain.audit=true;
        var probe=new OrcaSeabed();
        var root=OrcaModel.createBodyLayer().bakeRoot();
        var model=new OrcaModel(root);
        var s=new OrcaRenderState();
        s.y=64;s.bodyRot=15;s.work=Orca.Work.DIVE;s.phase=.47F;s.effort=1;
        s.stroke=.25F*net.minecraft.util.Mth.TWO_PI;
        s.floorDistance=Float.POSITIVE_INFINITY;
        model.setupAnim(s);
        var body=root.getChild("body");
        float free=body.y;
        for(int edge:new int[]{-16,16}) for(int direction:new int[]{-1,1}) {
            terrain.rock=new BlockPos(edge,63,edge);
            float previous=0;
            for(int i=-20;i<=20;i++) {
                double d=i*direction*.025;
                s.x=edge+.1833201-Math.sin(Math.toRadians(15))*d;
                s.z=edge-2.6648008+Math.cos(Math.toRadians(15))*d;
                terrain.reads.clear();
                s.floorDistance=probe.distance(terrain,s);
                model.setupAnim(s);
                float lift=(free-body.y)/16;
                if(i>-20) assertTrue(Math.abs(lift-previous)<.09F,"jump at "+d);
                if(i*direction==-20) assertEquals(0,lift,.0001,"clear of ledge");
                if(i*direction==1) assertEquals(.95F,lift,.005,"clear the submerged jaw edge");
                previous=lift;
            }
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
