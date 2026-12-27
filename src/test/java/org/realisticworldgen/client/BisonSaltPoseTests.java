package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Bison;

import static org.junit.jupiter.api.Assertions.*;

class BisonSaltPoseTests {
    @Test void fullStrokeReachesOneTopAndHoovesRemainPlantedAcrossBothTransitions() {
        stroke(Bison.Work.LICK,0);
    }

    @Test void shallowPileRaisesMuzzleByOneLayerAtEitherAdultScale() {
        stroke(Bison.Work.LICK_PILE,.125F);
    }

    private void stroke(Bison.Work work,float surface) {
        var root=BisonModel.createBodyLayer().bakeRoot();
        var model=new BisonModel(root,false);
        var s=new BisonRenderState();
        var stack=new PoseStack();
        var v=new Vector3f();
        for(float scale:new float[]{1,(float)Bison.BULL_SCALE}) {
            s.male=scale>1;
            s.scale=scale;
            int touches=0;
            for(int frame=0;frame<=180;frame++) {
                float t=frame*.5F;
                s.ageInTicks=t;
                s.work=t<76?work:Bison.Work.IDLE;
                s.lickHeight=surface;
                s.lick=Math.clamp(Math.min(.08F*t,1F-(t-76)*.08F),0,1);
                model.setupAnim(s);
                float[] lowest={0,0};
                root.visit(stack,(m,path,i,cube)->{
                    boolean lip=path.endsWith("/muzzle");
                    for(var face:cube.polygons)for(var corner:face.vertices()) {
                        m.pose().transformPosition(corner.worldX(),corner.worldY(),corner.worldZ(),v);
                        assertTrue(v.y<=1.5002F,"ground overlap");
                        if(path.contains("leg_"))lowest[0]=Math.max(lowest[0],v.y);
                        if(!lip)continue;
                        lowest[1]=Math.max(lowest[1],v.y);
                        assertTrue((1.5F-v.y)*scale>=surface-.0003F,"lip below salt");
                        if(v.y>=1.48F-surface/scale)assertTrue(Math.hypot(v.x,v.z+.96)<.27,"lip crossed an edge");
                    }
                });
                assertEquals(1.5F,lowest[0],.001F);
                if(s.lick==1) {
                    assertTrue((1.5F-lowest[1])*scale-surface<.022F,"muzzle out of reach");
                    if((1.5F-lowest[1])*scale-surface<.005F)touches++;
                }
                if(s.lick==0)assertTrue(lowest[1]<1.1F);
            }
            assertTrue(touches>=10);
        }
    }
}
