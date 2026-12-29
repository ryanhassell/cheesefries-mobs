package org.realisticworldgen.fabric;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.LiquidBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.GroundForage;
import org.realisticworldgen.fabric.season.FaunaClimate;
import org.realisticworldgen.planet.season.SeasonCalendar.Season;
import org.realisticworldgen.planet.season.SeasonLaws;
import static org.junit.jupiter.api.Assertions.*;

class DuckThawTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static boolean spring(Season season,boolean south,byte mode,double air,double day,double week) {
        return Duck.springMud(new FaunaClimate.Reading(0,season,south,air,day,week,mode,5));
    }

    @Test void localSpringNeedsOpenWaterTemperatures() {
        for(boolean south:new boolean[]{false,true})for(var season:Season.values())
            assertEquals(season==Season.SPRING,spring(season,south,SeasonLaws.TEMPERATE,4,3,2));
        assertFalse(spring(Season.SPRING,false,SeasonLaws.TEMPERATE,0,3,4));
        assertFalse(spring(Season.SPRING,false,SeasonLaws.TEMPERATE,5,0,4));
        assertFalse(spring(Season.SPRING,false,SeasonLaws.TEMPERATE,5,3,1.99));
        assertFalse(spring(Season.SPRING,true,SeasonLaws.TROPICAL,18,19,20));
        assertFalse(spring(Season.SPRING,true,SeasonLaws.ASEASONAL,5,5,5));
    }

    private static final BlockPos BILL=new BlockPos(15,64,-1);

    private static boolean probe(Map<BlockPos,BlockState> patch,BlockPos absent) {
        int[] count={0};
        var world=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},
                (self,method,args)->switch(method.getName()) {
                    case "hasChunkAt"->!args[0].equals(absent);
                    case "getBlockState"->{
                        var p=(BlockPos)args[0];
                        assertNotEquals(absent,p);
                        assertNotEquals(absent,p.below());
                        assertTrue(++count[0]<=10);
                        assertTrue(p.distManhattan(BILL)<=2&&(p.getY()==64||p.getY()==65));
                        yield patch.getOrDefault(p,Blocks.AIR.defaultBlockState());
                    }
                    default->throw new AssertionError(method);
                });
        return Duck.exposedMud(world,BILL);
    }

    @Test void onlyExposedMudRightBesideLoadedOpenStillWater() {
        var patch=new HashMap<BlockPos,BlockState>();
        patch.put(BILL,Blocks.MUD.defaultBlockState());
        var water=BILL.east();
        assertFalse(probe(patch,null));
        patch.put(water,Blocks.ICE.defaultBlockState());
        assertFalse(probe(patch,null));
        patch.put(water,Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,2));
        assertFalse(probe(patch,null));
        patch.put(water,Blocks.WATER.defaultBlockState());
        assertFalse(probe(patch,BILL));
        assertFalse(probe(patch,water));
        assertTrue(probe(patch,null));
        patch.put(water.above(),Blocks.LILY_PAD.defaultBlockState());
        assertFalse(probe(patch,null));
        patch.remove(water.above());
        patch.put(BILL.above(),Blocks.SNOW.defaultBlockState());
        assertFalse(probe(patch,null));
        patch.remove(BILL.above());
        patch.put(BILL,Blocks.PACKED_MUD.defaultBlockState());
        assertFalse(probe(patch,null));
    }

    @Test void emptyBillUsesExactlyTheTwoGroundedStrokesAndNoDisplayCode() {
        float actual=0,expected=0;
        int touches=0;
        for(int age=1;age<=28;age++) {
            byte peck=Duck.foragePhase((age%GroundForage.PECK_TICKS)/(float)GroundForage.PECK_TICKS,true,false);
            expected=Duck.shorePeck(expected,Duck.Work.FORAGE,peck);
            actual=Duck.shorePeck(actual,Duck.Work.LOAF,(byte)(age==28?0:age));
            assertEquals(expected,actual);
            if(actual>.99F)touches++;
        }
        assertEquals(2,touches);
        assertEquals(0,actual,.001F);
        for(int c:new int[]{-50,0,28,100,101,102})
            assertEquals(0,Duck.shorePeck(0,Duck.Work.LOAF,(byte)c));
        for(var work:Duck.Work.values())if(work!=Duck.Work.LOAF)
            assertEquals(0,Duck.shorePeck(0,work,(byte)7));
        assertFalse(Duck.tips(Duck.Work.LOAF,(byte)7));
    }
}
