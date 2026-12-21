package org.realisticworldgen.client;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.DecoratorCrab;

import static org.junit.jupiter.api.Assertions.*;

final class WildlifePropStateTests {
    @Test void noUnconditionalLayersOnArrival() {
        var h=new HornbillRenderer.State();
        var b=new BowerbirdRenderer.State();
        assertNull(h.mud);assertNull(h.shade);assertNull(h.fruit);
        assertNull(b.twig);assertNull(b.hint);
        assertNull(new PuffinRenderer.State().meal);
        assertNull(new ThornyDevilRenderer.State().drop);
        assertNull(new DecoratorCrabRenderer.State().sprig);
        assertNull(new SquirrelRenderState().seed);
    }

    @Test void hornbillNestAndFruitAreIndependent() {
        var h=new HornbillRenderer.State();
        h.prepareNest(null,true);
        assertTrue(h.carrying);assertNull(h.fruit);assertNull(h.mud);assertNull(h.shade);
        h.prepareNest(BlockPos.ZERO,false);
        assertNotNull(h.mud);assertNotNull(h.shade);assertNotSame(h.mud,h.shade);assertNull(h.fruit);
        h.prepareNest(BlockPos.ZERO,true);
        assertNotNull(h.fruit);assertNotSame(h.mud,h.fruit);assertNotSame(h.shade,h.fruit);
        h.prepareNest(null,false);
        assertNull(h.fruit);assertNull(h.mud);assertNull(h.shade);
    }

    @Test void hintAppearsWithEighthTwigAndRequiresAStone() {
        var b=new BowerbirdRenderer.State();
        for(var base:new BlockPos[]{null,BlockPos.ZERO})for(int n:new int[]{0,1,7,8,12})
            for(int stone=0;stone<=5;stone++) {
                b.prepareSite(base,n,stone);
                assertEquals(n,b.twigs);assertEquals(stone,b.stone);assertEquals(base,b.base);
                assertEquals(base!=null&&n>0,b.twig!=null);
                assertEquals(base!=null&&n>=8&&stone!=0,b.hint!=null);
                if(b.hint!=null)assertNotSame(b.twig,b.hint);
            }
    }

    @Test void noSharedMealsOrStaleCarry() {
        var a=new PuffinRenderer.State();
        var b=new PuffinRenderer.State();
        a.prepareMeal(3);b.prepareMeal(1);
        assertEquals(3,a.count);assertNotNull(a.meal);assertNotNull(b.meal);assertNotSame(a.meal,b.meal);
        a.prepareMeal(0);assertNull(a.meal);assertNotNull(b.meal);
        var s=new SquirrelRenderState();
        for(int carry:new int[]{1,2,0}) {
            s.prepareCarry(carry);
            assertEquals(carry,s.carry);assertEquals(carry!=0,s.seed!=null);
        }
    }

    @Test void coverAndDropRespectExistingBoundaries() {
        var c=new DecoratorCrabRenderer.State();
        for(int cover:new int[]{DecoratorCrab.GRASS,DecoratorCrab.KELP,DecoratorCrab.BARE}) {
            c.prepareCover(cover);
            assertEquals(cover,c.cover);assertEquals(cover!=DecoratorCrab.BARE,c.sprig!=null);
        }
        var t=new ThornyDevilRenderer.State();
        for(float flow:new float[]{0,Math.nextUp(0F),.5F,Math.nextDown(1F),1}) {
            t.prepareFlow(flow);
            assertEquals(flow,t.flow);assertEquals(flow>0&&flow<1,t.drop!=null);
        }
    }
}
