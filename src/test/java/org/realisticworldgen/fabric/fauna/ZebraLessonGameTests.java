package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public class ZebraLessonGameTests {
    private static PlainsZebra zebra(GameTestHelper h, boolean foal) {
        var level=h.getLevel();
        var z=PlainsZebraContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        z.setBaby(foal);
        z.setSilent(true);
        z.snapTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2,2,3))).add(foal?2.0:-.5,0,0));
        // An entity spawns with a random head yaw. Body control turns a stationary
        // animal towards it, moving the muzzle outside the intended test lane.
        z.setYHeadRot(0);
        z.setYRot(0);
        z.yBodyRot=0;
        z.move(MoverType.SELF,new Vec3(0,-.08,0));
        z.setDeltaMovement(0,-.08,0);
        h.assertTrue(z.onGround()&&level.addFreshEntity(z),"zebra standing on the grass");
        return z;
    }

    private static Goal graze(PlainsZebra z) {
        return z.getGoalSelector().getAvailableGoals().stream().map(w->w.getGoal())
                .filter(g->g.getClass().getEnclosingClass()==PlainsZebra.class
                        &&g.getClass().getSimpleName().equals("Graze")).findFirst().orElseThrow();
    }

    @GameTest(maxTicks=60)
    public void foalCopiesAnAdultThenRaisesItsHeadAtAnObstruction(GameTestHelper h) {
        for(int x=0;x<=6;x++) for(int z=0;z<=6;z++) {
            h.setBlock(x,0,z,Blocks.STONE);
            h.setBlock(x,1,z,Blocks.GRASS_BLOCK);
            if(x==0||x==6||z==0||z==6)
                for(int y=2;y<=4;y++)h.setBlock(x,y,z,Blocks.STONE);
        }
        var adult=zebra(h,false);
        var young=zebra(h,true);
        var demo=graze(adult);
        var copy=graze(young);
        // Isolate the graze goals from wandering. Only the adult's random start is scripted.
        adult.getGoalSelector().removeAllGoals(g->true);
        young.getGoalSelector().removeAllGoals(g->g!=copy);
        h.assertFalse(copy.canUse(),"a foal does not graze on its own");
        adult.getRandom().setSeed(847);
        boolean ready=false;
        for(int attempt=0;attempt<1024&&!ready;attempt++) ready=demo.canUse();
        h.assertTrue(ready,"adult can graze on a vanilla grass block");
        demo.start();
        h.runAfterDelay(10,()->h.assertTrue(adult.grazing()&&!young.grazing(),"pause before copying"));
        h.runAfterDelay(22,()->{
            h.assertTrue(young.grazing(),"the foal's own selector starts the lesson, yaw "+young.yBodyRot+" position "+young.position()+" ticks "+young.tickCount+" adult "+adult.grazing());
            // A clear solid obstruction preserves the light level on the grass below.
            h.setBlock(4,2,4,Blocks.GLASS);
            h.assertFalse(copy.canContinueToUse(),"solid block in muzzle path interrupts the lesson");
        });
        h.runAfterDelay(26,()->{
            h.assertTrue(adult.grazing()&&!young.grazing(),"only the obstructed foal stops grazing");
            h.assertTrue(h.getBlockState(new BlockPos(4,1,4)).is(Blocks.GRASS_BLOCK),"no grass consumed");
            demo.stop();
            adult.discard();
            young.discard();
            h.succeed();
        });
    }
}
