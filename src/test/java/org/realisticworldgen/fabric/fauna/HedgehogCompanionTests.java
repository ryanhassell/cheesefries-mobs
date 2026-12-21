package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.HedgehogShoulder;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class HedgehogCompanionTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void onlyVisibleGroundSpinesTouchActualFeet() {
        var animal=new AABB(-.225,64,-.225,.225,64.35,.225);
        var feet=new AABB(-.3,64,-.3,.3,65.8,.3);
        assertTrue(Hedgehog.touchesSpines(true,1,false,true,animal,feet));
        assertTrue(Hedgehog.touchesSpines(true,Hedgehog.PEEK,false,true,animal,feet.move(.5,0,0)));
        assertFalse(Hedgehog.touchesSpines(true,.3F,false,true,animal,feet));
        assertFalse(Hedgehog.touchesSpines(false,1,false,true,animal,feet));
        assertFalse(Hedgehog.touchesSpines(true,1,true,true,animal,feet));
        assertFalse(Hedgehog.touchesSpines(true,1,false,false,animal,feet));
        assertFalse(Hedgehog.touchesSpines(true,1,false,true,animal,feet.move(.6,0,0)));
        assertFalse(Hedgehog.touchesSpines(true,1,false,true,animal,feet.move(0,0,-.6)));
        assertFalse(Hedgehog.touchesSpines(true,1,false,true,animal,feet.move(0,1,0)));
        assertFalse(Hedgehog.touchesSpines(true,1,false,true,animal,feet.move(0,-1,0)));
    }

    @Test void onePrickPerContactAndSeparateCooldownsForEachPlayer() {
        var contacts=new Hedgehog.StepContacts();
        var a=new UUID(1,1);
        var b=new UUID(2,2);
        assertTrue(contacts.touch(a,0));
        assertTrue(contacts.touch(b,0));
        for(int tick=1;tick<=80;tick++) assertFalse(contacts.touch(a,tick));
        assertTrue(contacts.touch(b,80));
        assertFalse(contacts.touch(a,99));
        assertTrue(contacts.touch(b,100));
        assertTrue(contacts.touch(a,119));
        assertEquals(1F,Hedgehog.THORNS_DAMAGE);
    }

    @Test void aPetThatCanCatchUpStillOccupiesTheSeat() {
        assertTrue(HedgehogShoulder.inRange(5*5+1.36*1.36));
        assertTrue(HedgehogShoulder.inRange(8*8));
        assertFalse(HedgehogShoulder.inRange(8*8+.01));
    }

    @Test void aShelterRemovedDuringTheApproachNoLongerCountsAsANest() {
        var cell=new net.minecraft.core.BlockPos(15,64,0);
        var bush=cell.east();
        var cover=new java.util.concurrent.atomic.AtomicBoolean(true);
        var loaded=new java.util.concurrent.atomic.AtomicBoolean(true);
        var reader=net.minecraft.world.level.LevelReader.class;
        var level=(net.minecraft.world.level.LevelReader)java.lang.reflect.Proxy.newProxyInstance(
                reader.getClassLoader(),new Class<?>[]{reader},(proxy,method,args)->switch(method.getName()) {
                    case "hasChunkAt"->!bush.equals(args[0])||loaded.get();
                    case "getFluidState"->net.minecraft.world.level.material.Fluids.EMPTY.defaultFluidState();
                    case "getBlockState"->{
                        var pos=(net.minecraft.core.BlockPos)args[0];
                        if(pos.getY()==cell.getY()-1) yield net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
                        if(pos.getX()>=16) assertTrue(loaded.get(),"read an unloaded neighbour");
                        if(pos.equals(bush)&&cover.get()) yield net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH.defaultBlockState();
                        yield net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
                    }
                    default->throw new AssertionError(method);
                });
        assertTrue(Hedgehog.nest(level,cell));
        assertTrue(Hedgehog.sheltered(level,cell,cell));
        assertTrue(Hedgehog.standable(level,cell.west(2)));
        assertFalse(Hedgehog.sheltered(level,cell,cell.west(2)),"bare ground near an intact nest");
        loaded.set(false);
        assertFalse(Hedgehog.nest(level,cell));
        assertFalse(Hedgehog.sheltered(level,cell,cell));
        loaded.set(true);
        cover.set(false);
        assertFalse(Hedgehog.nest(level,cell));
        assertFalse(Hedgehog.sheltered(level,cell,cell));
    }

    @Test void aWinterTuckIsSlowerThanDefenseAndNeverFlashesTheSyncedPeek() {
        float curl=0;
        for(int tick=1;tick<=40;tick++) {
            curl=Hedgehog.easeRest(curl);
            assertNotEquals(Math.round(Hedgehog.PEEK*100),Math.round(curl*100));
            if(tick==Hedgehog.CLOSE_TICKS) assertTrue(curl<.2F);
            if(tick>=29) assertEquals(.87F,curl,.0001F);
            float waking=curl;
            for(int step=0;step<Hedgehog.OPEN_TICKS;step++) {
                waking=Hedgehog.easeBall(waking,0);
                assertNotEquals(Math.round(Hedgehog.PEEK*100),Math.round(waking*100));
            }
            assertEquals(0F,waking);
        }
    }

    @Test void theSeatStaysOnThePlayersRightThroughTurnsAndScaling() {
        var south=HedgehogShoulder.offset(0,1,false);
        var west=HedgehogShoulder.offset(90,1,false);
        var north=HedgehogShoulder.offset(180,1,false);
        assertEquals(-.4,south.x,.0001);
        assertEquals(1.36,south.y,.0001);
        assertEquals(-.4,west.z,.0001);
        assertEquals(.4,north.x,.0001);
        assertEquals(.53,HedgehogShoulder.offset(0,.5F,true).y,.0001);
    }
}
