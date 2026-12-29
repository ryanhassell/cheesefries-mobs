package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.GroundForage;
import org.realisticworldgen.fabric.season.FaunaClimate;
import org.realisticworldgen.planet.season.SeasonCalendar.Season;
import org.realisticworldgen.planet.season.SeasonLaws;

public class DuckThawGameTests {
    @GameTest
    public void mallardSkimsAnOpenDuckweedMatAtEitherSurfaceHeight(GameTestHelper h) {
        var level=h.getLevel();
        var water=h.absolutePos(new BlockPos(3,18,3));
        var mat=water.above();
        var film=WorldgenContent.DUCKWEED.defaultBlockState();
        h.assertTrue(level.isEmptyBlock(water)&&level.isEmptyBlock(mat)&&level.isEmptyBlock(mat.above()),"empty column");
        try {
            level.setBlock(water,Blocks.WATER.defaultBlockState(),18);
            level.setBlock(mat,film,18);
            var low=Duck.surfaceFood(level,water,.68);
            var high=Duck.surfaceFood(level,mat,.34);
            h.assertTrue(low!=null&&low.plant()==film&&low.equals(high),"same floating meal through a bob");
            h.assertTrue(low.height()>mat.getY()&&low.height()<mat.getY()+.2,"flecks above the mat");
            h.assertTrue(Duck.surfaceFood(level,mat,.35)==null,"out of reach");
            level.setBlock(mat.above(),Blocks.GLASS.defaultBlockState(),18);
            h.assertTrue(Duck.surfaceFood(level,water,.68)==null,"no covered mat");
            level.setBlock(mat.above(),Blocks.AIR.defaultBlockState(),18);
            level.setBlock(water,Blocks.ICE.defaultBlockState(),18);
            h.assertTrue(Duck.surfaceFood(level,mat,.08)==null,"no feeding through ice");
        } finally {
            for(int i=2;i>=0;i--)level.setBlock(water.above(i),Blocks.AIR.defaultBlockState(),18);
        }
        h.succeed();
    }

    @GameTest
    public void mallardTestsOpenSpringMudWithoutTakingFood(GameTestHelper h) {
        var level=h.getLevel();
        var mud=h.absolutePos(new BlockPos(3,18,3));
        var pond=mud.east();
        h.assertTrue(level.isEmptyBlock(mud)&&level.isEmptyBlock(pond),"empty test bank");
        try {
            level.setBlock(mud,Blocks.MUD.defaultBlockState(),18);
            observe(h,mud,pond,false);
            level.setBlock(pond,Blocks.AIR.defaultBlockState(),18);
            observe(h,mud,pond,true);
        } finally {
            level.setBlock(pond,Blocks.AIR.defaultBlockState(),18);
            level.setBlock(mud,Blocks.AIR.defaultBlockState(),18);
        }
        h.succeed();
    }

    private static void observe(GameTestHelper h,BlockPos mud,BlockPos pond,boolean freeze) {
        var level=h.getLevel();
        var duck=DuckContent.DUCK.create(level,EntitySpawnReason.NATURAL);
        var spring=new FaunaClimate.Reading(.1F,Season.SPRING,false,6,5,3,SeasonLaws.TEMPERATE,7);
        var autumn=new FaunaClimate.Reading(.6F,Season.AUTUMN,false,6,5,3,SeasonLaws.TEMPERATE,7);
        try {
            var floor=level.getBlockState(mud).getCollisionShape(level,mud).max(net.minecraft.core.Direction.Axis.Y);
            duck.getGoalSelector().removeAllGoals(g->true);
            var feet=Vec3.atBottomCenterOf(mud).add(0,floor,-.23);
            duck.snapTo(feet,0,0);
            h.assertTrue(level.addFreshEntity(duck),"duck on the bank");
            // Let the normal paddle timer expire on dry land. The flat test level has no planet calendar.
            for(int i=0;i<=Duck.PADDLE_MAX&&duck.working()==Duck.Work.PADDLE;i++)step(duck);
            h.assertTrue(duck.working()==Duck.Work.LOAF&&duck.onGround(),"ashore");
            level.setBlock(pond,Blocks.WATER.defaultBlockState(),18);
            // Even a warm spring bank cannot prompt an extra look. Replay the first scheduled
            // empty search with controlled climates, using the real prey scan and ground checks.
            duck.startOnLand((l,p)->{throw new AssertionError("unscheduled weather check");});
            for(int i=1;i<GroundForage.LOOK_EVERY;i++)step(duck);
            duck.startOnLand((l,p)->autumn);
            h.assertTrue(duck.phase()==0,"warm autumn control");
            duck.setBaby(true);
            duck.startOnLand((l,p)->{throw new AssertionError("duckling weather check");});
            h.assertTrue(duck.phase()==0,"duckling stays free to follow");
            duck.setBaby(false);
            level.setBlock(pond,Blocks.ICE.defaultBlockState(),18);
            duck.startOnLand((l,p)->{throw new AssertionError("ice weather check");});
            h.assertTrue(duck.phase()==0,"no probing through ice");
            level.setBlock(pond,Blocks.WATER.defaultBlockState(),18);
            duck.startOnLand((l,p)->spring);
            if(freeze) {
                h.assertTrue(duck.phase()>0,"probe began");
                for(int i=0;i<6;i++)step(duck);
                h.assertTrue(Math.abs(duck.phase()-.07F)<.001F,"first contact");
                level.setBlock(pond,Blocks.ICE.defaultBlockState(),18);
                step(duck);
                h.assertTrue(duck.phase()==0,"freeze cuts off the stroke");
                return;
            }
            for(int age=1;age<=27;age++) {
                h.assertTrue(duck.working()==Duck.Work.LOAF&&Math.abs(duck.phase()-age*.01F)<.001F,"probe tick "+age);
                step(duck);
            }
            h.assertTrue(duck.phase()==0&&!duck.forageState().busy()&&duck.forageState().taken()==0,"empty bill");
            h.assertTrue(level.getBlockState(mud).is(Blocks.MUD)&&level.getBlockState(pond).is(Blocks.WATER),"intact margin");
        } finally {duck.discard();}
    }

    private static void step(Duck duck) {
        // Leave gravity intact so the movement step detects the mud's collision surface.
        duck.setYBodyRot(0);
        duck.aiStep();
    }
}
