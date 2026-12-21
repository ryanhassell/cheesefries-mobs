package org.realisticworldgen.client;

import net.minecraft.util.Mth;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SailfishPassPoseTests {
    @Test void bothBanksFoldAllThreePanelsBeforeTheDash() {
        var model=new SailfishRenderer.Model(SailfishRenderer.Model.layer().bakeRoot());
        var s=new SailfishRenderer.State();
        for(int side:new int[]{-1,1}) {
            s.fan=1;
            s.bank=side;
            for(int tick=0;tick<=8;tick++) {
                s.ageInTicks=140+tick;
                model.setupAnim(s);
                assertEquals(model.sail.yScale,model.sheet.yScale);
                assertEquals(model.sail.yScale,model.canvas.yScale);
                if(tick==0) assertTrue(model.body.zRot*side<-.3);
                if(tick<8) assertTrue(model.sail.yScale>.12F);
                s.fan=Mth.approach(s.fan,0,.13F);
                s.bank=Mth.approach(s.bank,0,.09F);
            }
            assertEquals(.12F,model.sail.yScale,.00001F);
            assertTrue(Math.abs(model.body.zRot)<.17F);
        }
    }

    @Test void foldingRestoresTheFullTailStroke() {
        var model=new SailfishRenderer.Model(SailfishRenderer.Model.layer().bakeRoot());
        var s=new SailfishRenderer.State();
        s.ageInTicks=149;
        s.fan=1;
        model.setupAnim(s);
        float fanned=Math.abs(model.upper.yRot);
        s.fan=0;
        model.setupAnim(s);
        assertTrue(Math.abs(model.upper.yRot)>fanned*1.8F);
        assertEquals(model.upper.yRot,model.lower.yRot);
    }
}
