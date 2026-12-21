package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.CuttlefishRules.Mode;
import org.realisticworldgen.fabric.fauna.CuttlefishRules.Skin;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.CuttlefishWatch.*;

class CuttlefishWatchTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final CuttlefishWatch watch=new CuttlefishWatch();
    private final Vec3 centre=new Vec3(14.5,20.5,5.5),eye=centre.add(4,0,0),look=new Vec3(-1,0,0);
    private final UUID diver=new UUID(4,5);
    private int missing=99,reads;
    private BlockPos wall;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4);
                    reads++;
                    yield (p.equals(wall)?Blocks.STONE:Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    @Test void eitherHandCanShowRawFishWithoutSpendingIt() {
        var cod=new ItemStack(Holder.direct(Items.COD),3);
        var cooked=new ItemStack(Holder.direct(Items.COOKED_COD));
        assertTrue(offered(cod,ItemStack.EMPTY));
        assertTrue(offered(cooked,new ItemStack(Holder.direct(Items.TROPICAL_FISH))));
        assertFalse(offered(ItemStack.EMPTY,cooked));
        assertFalse(offered(new ItemStack(Holder.direct(Items.COD_BUCKET)),new ItemStack(Holder.direct(Items.PUFFERFISH))));
        assertFalse(offered(new ItemStack(Holder.direct(Items.SALMON)),new ItemStack(Holder.direct(Items.FISHING_ROD))));
        assertEquals(3,cod.getCount());
        cod.setCount(0);
        assertFalse(offered(cod,ItemStack.EMPTY));
    }

    @Test void turnsByAtMostFiveDegreesBeforeTheBandsAndNeverRenewsMidDisplay() {
        float yaw=-28;
        for(int t=0;t<WAIT+SHOW;t++) {
            if(t%CuttlefishRules.SCAN_EVERY==0) watch.notice(t,diver);
            int before=reads;
            float next=watch.step(sea,t,centre,yaw,eye,look);
            assertTrue(Math.abs(Mth.wrapDegrees(next-yaw))<=5);
            assertEquals(t>=WAIT,watch.showing());
            if(watch.showing()) assertEquals(-90,next,.01);
            assertTrue(reads-before<=8);
            yaw=next;
        }
        watch.step(sea,WAIT+SHOW,centre,yaw,eye,look);
        assertNull(watch.diver());
        watch.notice(WAIT+SHOW+20,diver);
        assertNull(watch.diver());
        watch.notice(WAIT+SHOW+REST,diver);
        assertEquals(diver,watch.diver());
    }

    @Test void followingTheGazeAcrossTheYawSeamTakesTheShortTurn() {
        watch.notice(0,diver);
        var d=Vec3.directionFromRotation(0,-178);
        float yaw=watch.step(sea,0,centre,179,centre.add(d.scale(4)),d.reverse());
        assertEquals(3,Mth.wrapDegrees(yaw-179),.02);
    }

    private void showing() {
        watch.notice(0,diver);
        for(int t=0;t<=WAIT;t++) watch.step(sea,t,centre,-90,eye,look);
        assertTrue(watch.showing());
    }

    @Test void theArmsNeedHeadroomAndADiverFarAboveDoesNotCount() {
        watch.notice(0,diver);
        watch.step(sea,0,centre,-90,eye.add(0,1.7,0),look);
        assertNull(watch.diver());
        assertEquals(0,reads);
        watch.notice(0,diver);
        wall=new BlockPos(14,21,5);
        watch.step(sea,0,centre.add(0,.4,0),-90,eye,look);
        assertNull(watch.diver());
        assertTrue(reads>0);
    }

    @Test void aReefClosingTheViewStopsTheDisplay() {
        showing();
        wall=new BlockPos(16,20,5);
        watch.step(sea,WAIT+1,centre,-90,eye,look);
        assertFalse(watch.showing());
        assertNull(watch.diver());
    }

    @Test void noBlindTurnsThroughUnloadedWaterOrWhileLookingAway() {
        for(double x:new double[]{2.9,5.6}) {
            watch.notice(0,diver);
            watch.step(sea,0,centre,-90,centre.add(x,0,0),look);
            assertNull(watch.diver());
        }
        watch.notice(0,diver);
        watch.step(sea,0,centre,-90,eye,look.reverse());
        assertNull(watch.diver());
        watch.notice(0,diver);
        watch.step(sea,0,centre,90,eye,look);
        assertNull(watch.diver());
        assertEquals(0,reads);
        missing=1;
        watch.notice(0,diver);
        watch.step(sea,0,centre,-90,eye,look);
        assertNull(watch.diver());
    }

    @Test void removeFoodChangeDiverMoveAwayOrSkipATickAndTheArmsFall() {
        for(int mode=0;mode<4;mode++) {
            var w=new CuttlefishWatch();
            w.notice(0,diver);
            for(int t=0;t<=WAIT;t++) w.step(sea,t,centre,-90,eye,look);
            assertTrue(w.showing());
            switch(mode) {
                case 0->w.notice(WAIT+1,null);
                case 1->w.notice(WAIT+1,new UUID(9,1));
                case 2->w.step(sea,WAIT+1,centre,-90,eye.add(.08,0,0),look);
                case 3->w.step(sea,WAIT+2,centre,-90,eye,look);
            }
            assertFalse(w.showing());
            assertNull(w.diver());
        }
    }

    @Test void hungerCourtshipRealHuntsAndEscapeKeepTheirPriorities() {
        for(var mode:Mode.values()) assertEquals(mode==Mode.HOVER,available(mode,true,false,false));
        assertFalse(available(Mode.HOVER,false,false,false));
        assertFalse(available(Mode.HOVER,true,true,false));
        assertFalse(available(Mode.HOVER,true,false,true));
        assertTrue(CuttlefishRules.threatened(20,2.5,0,false));
        assertTrue(CuttlefishRules.threatened(20,4,.2,false));
        assertTrue(CuttlefishRules.threatened(20,4,0,true));
        float lift=0;
        for(int t=0;t<SHOW;t++) lift=arms(lift,Mode.HOVER,Skin.CLOUDS);
        assertEquals(.6F,lift);
        assertEquals(.75F,arms(lift,Mode.STALK,Skin.CLOUDS),.001F);
        for(int t=0;t<5;t++) lift=arms(lift,Mode.DEIMATIC,Skin.PALE);
        assertEquals(0,lift);
        assertEquals(0,arms(0,Mode.HOVER,Skin.SAND));
    }
}
