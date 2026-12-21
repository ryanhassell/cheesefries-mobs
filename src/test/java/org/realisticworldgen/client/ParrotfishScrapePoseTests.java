package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.ParrotfishScrape;

import static org.junit.jupiter.api.Assertions.*;

class ParrotfishScrapePoseTests {
    @BeforeAll static void init() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void theBeakMakesTwoContactsAndTheBodyClearsTheReef() {
        var root=ParrotfishRenderer.Model.layer().bakeRoot();
        var model=new ParrotfishRenderer.Model(root);
        var s=new ParrotfishRenderer.State();
        float min=10,max=0,other=10;
        for(int i=0;i<8;i++) {
            s.phase=i*Mth.TWO_PI/8;
            s.bite=0;
            s.press=0;
            var at=new Vec3(0,.13,0);
            int contacts=0;
            boolean touching=false;
            for(int t=1;t<=30;t++) {
                var next=at.add(ParrotfishScrape.stroke(new Vec3(0,.13,0).subtract(at),i*45,t));
                float press=Mth.approach(s.press,ParrotfishScrape.press(t),1F/3);
                float bite=Mth.approach(s.bite,1,.12F);
                float old=s.press,previous=s.bite;
                for(int k=1;k<=4;k++) {
                    s.press=Mth.lerp(k*.25F,old,press);
                    s.bite=Mth.lerp(k*.25F,previous,bite);
                    s.ageInTicks=t-1+k*.25F;
                    model.setupAnim(s);
                    float[] low={0,0};
                    root.visit(new PoseStack(),(pose,path,index,cube)->{
                        for(var face:cube.polygons)for(var v:face.vertices()) {
                            var p=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                            int slot=path.endsWith("face")?0:1;
                            low[slot]=Math.max(low[slot],p.y);
                        }
                    });
                    float surface=1.5F+(float)Mth.lerp(k*.25,at.y,next.y);
                    float gap=surface-low[0];
                    min=Math.min(min,gap);
                    other=Math.min(other,surface-low[1]);
                    if(s.press>.999F)max=Math.max(max,gap);
                    if(gap<.012F&&!touching)contacts++;
                    touching=gap<.012F;
                    if(t==18||t==29)assertTrue(gap>.08F);
                }
                at=next;
            }
            assertEquals(2,contacts);
        }
        assertTrue(min>=0&&max<.012F&&other>.04F,
                "beak minimum "+min+", maximum contact gap "+max+", body clearance "+other);
    }
}
