package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AlbatrossRigTests {
    private static float edge(int axis,float sign,ModelPart... parts) {
        var stack=new PoseStack();
        for(int i=0;i<parts.length-1;i++)parts[i].translateAndRotate(stack);
        float[] max={-100};
        parts[parts.length-1].visit(stack,(pose,path,i,cube)->{
            for(var face:cube.polygons)for(var v:face.vertices()) {
                var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                max[0]=Math.max(max[0],sign*p.get(axis));
            }
        });
        return max[0];
    }
    @Test void spreadsFromSea() {
        var m=new AlbatrossRenderer.Model(AlbatrossRenderer.Model.layer().bakeRoot());
        var s=new AlbatrossRenderer.State();
        m.setupAnim(s);
        assertTrue(edge(0,1,m.body)<9);
        s.spread=1;
        m.setupAnim(s);
        assertTrue(edge(0,1,m.body)>23);
        assertTrue(edge(0,-1,m.body)>23);
    }
    @Test void wristsFollowShoulders() {
        var m=new AlbatrossRenderer.Model(AlbatrossRenderer.Model.layer().bakeRoot());
        var s=new AlbatrossRenderer.State();
        s.spread=s.flap=1;
        s.ageInTicks=4;
        m.setupAnim(s);
        assertTrue(m.wing_r.zRot<-.94&&m.wing_l.zRot>.94);
        assertTrue(m.tip_r.zRot>.39&&m.tip_l.zRot<-.39);
        float up=edge(1,-1,m.body,m.wing_r,m.tip_r);
        s.ageInTicks=11;
        m.setupAnim(s);
        assertTrue(up>edge(1,-1,m.body,m.wing_r,m.tip_r)+12);
    }
    @Test void banksTowardsBoat() {
        var m=new AlbatrossRenderer.Model(AlbatrossRenderer.Model.layer().bakeRoot());
        var s=new AlbatrossRenderer.State();
        s.spread=s.bank=1;
        m.setupAnim(s);
        assertTrue(m.body.zRot<-.3&&m.head.zRot>.2);
        assertTrue(edge(1,-1,m.body,m.wing_r)>edge(1,-1,m.body,m.wing_l)+7);
    }
}
