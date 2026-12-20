package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.GreySealContent;
import org.realisticworldgen.fabric.mob.OrcaSealChaseGoal;
import org.realisticworldgen.fabric.mob.WhaleRouteGoal;

/** Exercises real water, movement and collision checks on the server. */
public class CetaceanGameTests {
    @GameTest
    public void whalesTurnOffShoalsAndAvoidIce(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,3,3)).above(35);
        // A narrow eastbound channel. The only clear course is east of the initial heading.
        var box=BlockPos.betweenClosed(at.offset(-2,-2,-2),at.offset(17,4,2));
        try {
            for(var p:box) level.setBlock(p,Blocks.WATER.defaultBlockState(),18);
            var whale=GreatWhales.WHALE.create(level,EntitySpawnReason.COMMAND);
            whale.setNoAi(true);
            whale.snapTo(Vec3.atBottomCenterOf(at));
            whale.tick();
            whale.setYRot(0);
            whale.setNoAi(false);
            var route=new WhaleRouteGoal(whale,1);
            helper.assertTrue(route.canUse()&&whale.getMoveControl().getWantedX()>at.getX()+20,
                    "turn into the only deep channel on a vanilla world");
            helper.assertTrue(whale.canBreach(),"open air over whale");
            level.setBlock(at.above(5),Blocks.ICE.defaultBlockState(),18);
            helper.assertFalse(whale.canBreach(),"no breaching through the ice");
            route.stop();
            level.setBlock(at.east(8).below(2),Blocks.STONE.defaultBlockState(),18);
            helper.assertFalse(route.canUse(),"avoid the shoal after a dive");
        } finally {
            level.setBlock(at.above(5),Blocks.AIR.defaultBlockState(),18);
            for(var p:box) level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
        }
        helper.succeed();
    }

    @GameTest
    public void sealRefugeAndLastMomentProtection(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(2,3,3));
        var pool=BlockPos.betweenClosed(at.offset(-1,-1,-1),at.offset(4,1,1));
        try {
            for(var p:pool) level.setBlock(p,Blocks.WATER.defaultBlockState(),18);
            for(int scenario=0;scenario<4;scenario++) {
                var orca=GreatWhales.ORCA.create(level,EntitySpawnReason.COMMAND);
                var seal=GreySealContent.GREY_SEAL.create(level,EntitySpawnReason.COMMAND);
                orca.setNoAi(true);
                seal.setNoAi(true);
                orca.snapTo(Vec3.atBottomCenterOf(at));
                seal.snapTo(Vec3.atBottomCenterOf(at.east(4)));
                level.addFreshEntity(seal);
                orca.tick();
                seal.tick();
                orca.setNoAi(false);
                var tag=new CompoundTag();
                var mind=new CompoundTag();
                mind.putFloat("Hunger",1);
                tag.put("Mind",mind);
                orca.mind().load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),tag));
                var chase=chase(orca);
                helper.assertTrue(chase.canUse(),"hungry orca spots seal");
                chase.start();
                seal.setDeltaMovement(0,0,.1);
                chase.tick();
                helper.assertTrue(orca.getMoveControl().getWantedZ()>seal.getZ(),"leads moving seal");
                seal.snapTo(Vec3.atBottomCenterOf(at.east(2)));
                if(scenario==0) seal.setCustomName(Component.literal("Safe"));
                if(scenario==1) level.setBlock(at.east(2).below(),Blocks.STONE.defaultBlockState(),18);
                if(scenario==2) for(int i=0;i<2;i++)
                    level.setBlock(at.east().above(i),Blocks.STONE.defaultBlockState(),18);
                chase.tick();
                helper.assertTrue(seal.isAlive()==(scenario!=3)&&!chase.pursuing(),"seal protection "+scenario);
                chase.stop();
                long until=OrcaSealChaseGoal.stampAfter(scenario==3,level.getGameTime());
                var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
                orca.addAdditionalSaveData(out);
                var reloaded=GreatWhales.ORCA.create(level,EntitySpawnReason.LOAD);
                reloaded.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult()));
                helper.assertTrue(chase(reloaded).satedUntil()==until,"cooldown survives reload");
                seal.discard();
                for(var p:pool) level.setBlock(p,Blocks.WATER.defaultBlockState(),18);
            }
        } finally {
            for(var p:pool) level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
        }
        helper.succeed();
    }

    private static OrcaSealChaseGoal chase(Orca orca) {
        return orca.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(OrcaSealChaseGoal.class::isInstance).map(OrcaSealChaseGoal.class::cast).findFirst().orElseThrow();
    }
}
