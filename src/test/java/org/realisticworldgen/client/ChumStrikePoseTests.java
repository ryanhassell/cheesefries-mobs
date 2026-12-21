package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.ReefShark;
import org.realisticworldgen.fabric.mob.Tell;

import static org.junit.jupiter.api.Assertions.*;

class ChumStrikePoseTests {
    @Test void warningAndJawReadAtAllFivePublishOffsetsThenReturnToCruise() {
        for(int offset=0;offset<ReefShark.ACT_EVERY;offset++) {
            var model=new ReefSharkModel(ReefSharkModel.createBodyLayer().bakeRoot(),false);
            var st=new ReefSharkRenderState();
            var motion=new ReefSharkMotion();
            float peak=0;
            st.idle=0;
            for(int t=-5;t<60;t++) {
                boolean telling=t>=0&&t<Tell.MIN,lunging=t>=Tell.MIN&&t<Tell.MIN+6;
                if(Math.floorMod(t,ReefShark.ACT_EVERY)==offset)
                    st.act=ReefShark.actOf(true,false,telling,lunging,t>=16&&t<26,false,.05);
                st.tell=ReefSharkRenderer.tellStrength(Tell.progress(telling?t+2:0,Tell.MIN));
                motion.tick(st.act,ReefShark.beatOf(st.act));
                st.weight=motion.weight;
                st.stroke=motion.stroke;
                st.ageInTicks=t;
                model.setupAnim(st);
                if(t==8)assertTrue(model.jaw().xRot>.07F&&model.jaw().xRot<.12F);
                if(st.act==ReefShark.Act.STRIKE)peak=Math.max(peak,model.jaw().xRot);
            }
            assertTrue(peak>.48F,"unreadable gape at offset "+offset);
            assertEquals(0,model.jaw().xRot,.005);
        }
    }
}
