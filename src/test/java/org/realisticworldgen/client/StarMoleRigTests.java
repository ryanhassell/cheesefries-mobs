package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StarMoleRigTests {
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
    @Test void feelsWithTheStar() {
        var m=new StarMoleRenderer.Model(StarMoleRenderer.Model.layer().bakeRoot());
        var s=new StarMoleRenderer.State();
        s.feel=1;
        s.grounded=true;
        m.setupAnim(s);
        float first=m.star.zRot;
        s.ageInTicks=1;
        m.setupAnim(s);
        assertTrue(Math.abs(first-m.star.zRot)>.19);
        assertTrue(m.star.hasChild("ray1")&&m.star.hasChild("ray2"));
    }
    @Test void paddlesAlternate() {
        var m=new StarMoleRenderer.Model(StarMoleRenderer.Model.layer().bakeRoot());
        var s=new StarMoleRenderer.State();
        s.dig=1;
        s.ageInTicks=2;
        m.setupAnim(s);
        assertTrue(m.scoop_r.xRot<0&&m.scoop_l.xRot>.6);
        s.ageInTicks=6;
        m.setupAnim(s);
        assertTrue(m.scoop_l.xRot<0&&m.scoop_r.xRot>.6);
    }
    @Test void raisesMuzzleForWorm() {
        var m=new StarMoleRenderer.Model(StarMoleRenderer.Model.layer().bakeRoot());
        var s=new StarMoleRenderer.State();
        s.grounded=true;
        s.feel=1;
        m.setupAnim(s);
        float before=edge(1,-1,m.body,m.head,m.muzzle,m.star);
        s.feel=0;
        s.chew=true;
        m.setupAnim(s);
        float after=edge(1,-1,m.body,m.head,m.muzzle,m.star);
        assertTrue(after-before>1,"lift "+before+" "+after);
    }
}
