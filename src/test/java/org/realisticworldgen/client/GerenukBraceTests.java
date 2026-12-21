package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Gerenuk;
import static org.junit.jupiter.api.Assertions.*;

class GerenukBraceTests {
    @Test void threeBitesReachTheChosenBlockWithBothForefeetOnBark() {
        var root=GerenukRenderer.Model.layer().bakeRoot();
        var model=new GerenukRenderer.Model(root);
        var s=new GerenukRenderer.State();
        s.reach=1;
        for(int aim:new int[]{0,Gerenuk.CROWN,1,-1})for(float bark:new float[]{23,24,25})for(int tick:new int[]{22,42,62}) {
            s.aim=aim;
            s.bark=bark;
            s.feeding=tick;
            model.setupAnim(s);
            boolean[] contact=new boolean[3];
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                int part=path.endsWith("/arm_r")?0:path.endsWith("/arm_l")?1:path.endsWith("/nose")?2:-1;
                if(part<0)return;
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                    float forward=-p.z,up=24-p.y;
                    if(part<2) {
                        assertTrue(forward<=bark+.15F);
                        contact[part]|=forward>=bark-.15F&&up>=0&&up<=16&&Math.abs(p.x)<8;
                    } else {
                        // One vertex must meet all three dimensions of the same leaf block.
                        float centre=Math.abs(aim)==1?16*aim:0;
                        float front=aim==Gerenuk.CROWN?bark:bark-16;
                        contact[2]|=up>=32&&up<48&&Math.abs(p.x-centre)<8&&forward>=front&&forward<front+16;
                    }
                }
            });
            assertArrayEquals(new boolean[]{true,true,true},contact,"aim "+aim+" bark "+bark+" tick "+tick);
        }
    }

    @Test void hindFeetAlternateSupportAndSettleBeforeTheBites() {
        var root=GerenukRenderer.Model.layer().bakeRoot();
        var model=new GerenukRenderer.Model(root);
        var s=new GerenukRenderer.State();
        s.bark=24;
        for(int i=0;i<=100;i++) {
            s.reach=i/100F;
            model.setupAnim(s);
            float[] bottom={0,0};
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                int hoof=path.endsWith("/shin_r")?0:path.endsWith("/shin_l")?1:-1;
                if(hoof<0)return;
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ()));
                    bottom[hoof]=Math.max(bottom[hoof],16*p.y);
                }
            });
            assertEquals(24,Math.max(bottom[0],bottom[1]),.025);
            if(i==25)assertTrue(bottom[0]<23.1F);
            if(i==75)assertTrue(bottom[1]<23.1F);
            if(i==0||i==100)assertEquals(24,Math.min(bottom[0],bottom[1]),.025);
        }
    }
}
