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

class OrcaGravelPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }
    private final BlockGetter gravel=new BlockGetter() {
        @Override public int getMinY() {return -64;}
        @Override public int getHeight() {return 384;}
        @Override public BlockEntity getBlockEntity(BlockPos p) {return null;}
        @Override public FluidState getFluidState(BlockPos p) {return getBlockState(p).getFluidState();}
        @Override public BlockState getBlockState(BlockPos p) {
            return (p.getY()<10?Blocks.GRAVEL:Blocks.WATER).defaultBlockState();
        }
    };

    @Test void theBellyContactsFirstWhileChinPaddlesAndTailStayClear() {
        var probe=new OrcaSeabed();
        var root=OrcaModel.createBodyLayer().bakeRoot();
        var model=new OrcaModel(root);
        var s=new OrcaRenderState();
        s.scale=1;
        s.work=Orca.Work.GRAVEL_RUB;
        s.gravelRub=1;
        for(float size:new float[]{1,.5F})for(float gap:new float[]{0,.11F,.22F})for(int i=0;i<72;i++) {
            s.y=10+gap*size;
            s.ageScale=size;
            s.isBaby=size<1;
            s.effort=i%2;
            s.stroke=i*.08726646F;
            s.bodyRot=i*5;
            s.turn=(i%3-1)*.18F;
            s.pitch=(i%5-2)*.04F;
            s.floorDistance=probe.distance(gravel,s);
            model.setupAnim(s);
            float[] lowest={10,10};
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                int group=path.equals("/body")||path.equals("/body/mid")?0:1;
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                    float y=gap+(1.5F-p.y)/size;
                    lowest[group]=Math.min(lowest[group],y);
                    assertTrue(y>=.05F&&y<=4.1F,()->path+" outside clearance "+y);
                }
            });
            assertTrue(lowest[0]<.09F,"belly floating "+lowest[0]);
            assertTrue(lowest[1]>lowest[0],"scraping jaw or fins "+lowest[1]);
        }
    }

    @Test void entryAndExitClearTheBedAtEveryStroke() {
        var probe=new OrcaSeabed();
        var root=OrcaModel.createBodyLayer().bakeRoot();
        var model=new OrcaModel(root);
        var s=new OrcaRenderState();
        s.scale=1;
        s.work=Orca.Work.GRAVEL_RUB;
        for(float size:new float[]{1,.5F})for(int phase=0;phase<8;phase++)for(int tick=1;tick<=36;tick++) {
            s.ageScale=size;
            s.isBaby=size<1;
            s.y=10+.08*size;
            s.z=tick*.13;
            s.effort=.85F;
            s.stroke=phase*.7854F+tick*.18F;
            s.turn=(phase%3-1)*.18F;
            s.pitch=(phase%3-1)*.08F;
            s.gravelRub=Math.min(1,Math.min(tick*.14F,(37-tick)/7F));
            s.floorDistance=probe.distance(gravel,s);
            model.setupAnim(s);
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                    float y=.08F+(1.5F-p.y)/size;
                    assertTrue(y>=0&&y<=4.1F,()->path+" clipped at pressure "+s.gravelRub+" height "+y);
                    assertTrue(Math.abs(p.x)<=2.5*size&&p.z>=-3.45*size&&p.z<=5.3*size,path);
                }
            });
        }
    }

    @Test void theFoldIsBilateralAndReleasesForOtherActions() {
        var root=OrcaModel.createBodyLayer().bakeRoot();
        var m=new OrcaModel(root);
        var body=root.getChild("body");
        var left=body.getChild("pec_left");
        var right=body.getChild("pec_right");
        var s=new OrcaRenderState();
        s.ageScale=s.scale=1;
        s.work=Orca.Work.GRAVEL_RUB;
        s.floorDistance=0;
        s.gravelRub=1;
        s.stroke=1.57F;
        m.setupAnim(s);
        assertTrue(left.zRot<0&&right.zRot>0);
        assertTrue(body.zRot>.14F);
        s.stroke=4.71F;
        m.setupAnim(s);
        assertTrue(body.zRot<-.14F);
        for(var w:Orca.Work.values())if(w!=Orca.Work.CRUISE&&w!=Orca.Work.GRAVEL_RUB) {
            s.work=w;
            s.gravelRub=1;
            m.setupAnim(s);
            float lift=body.y,fold=right.yRot;
            s.gravelRub=0;
            m.setupAnim(s);
            assertEquals(lift,body.y);
            assertEquals(fold,right.yRot);
        }
    }
}
