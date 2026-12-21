package org.realisticworldgen.fabric.mob;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RiverOtter;
import org.realisticworldgen.fabric.StreamLife;
import static org.realisticworldgen.fabric.mob.MobBehaviour.Doing;

/** A real catch, the parent's jaws, the pup's jaws and one swallow. */
public class OtterProvisionGameTests {
    private static ChaseFishGoal fishing(RiverOtter otter) {
        return otter.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(ChaseFishGoal.class::isInstance).map(ChaseFishGoal.class::cast).findFirst().orElseThrow();
    }

    @GameTest public void aFreshCatchChangesMouthsAndFeedsOnlyThePup(GameTestHelper helper) {
        var level=helper.getLevel();
        for(int x=1;x<=6;x++) for(int z=1;z<=6;z++) {
            helper.setBlock(x,1,z,Blocks.STONE);
            helper.setBlock(x,2,z,Blocks.WATER);
            helper.setBlock(x,3,z,Blocks.WATER);
        }
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3)));
        var parent=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
        var mate=StreamLife.RIVER_OTTER.create(level,EntitySpawnReason.COMMAND);
        var pup=(RiverOtter)parent.getBreedOffspring(level,mate);
        var cod=EntityTypes.COD.create(level,EntitySpawnReason.NATURAL);
        try {
            pup.setBaby(true);
            parent.snapTo(at.add(0,.55,0));
            pup.snapTo(at.add(1.25,.72,0));
            cod.snapTo(at.add(-.55,.42,0));
            for(var mob:new net.minecraft.world.entity.Mob[]{parent,pup,cod}) {
                mob.setNoAi(true);
                mob.tick();
                mob.setNoAi(false);
                helper.assertTrue(level.addFreshEntity(mob),"fixture joined");
            }
            var data=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            parent.addAdditionalSaveData(data);
            parent.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data.buildResult()));
            helper.assertTrue(parent.pupForMeal()==pup,"remembered the bred pup");
            var hunt=fishing(parent);
            var eat=fishing(pup);
            helper.assertFalse(eat.canUse(),"dependent pup does not hunt");
            helper.assertTrue(hunt.canUse(),"adult can take the cod");
            hunt.start();
            hunt.tick();
            var fish=parent.getMainHandItem();
            helper.assertTrue(fish.is(Items.COD)&&cod.isRemoved(),"adult holds the catch");
            var saved=TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
            saved.child("leash").store("UUID",UUIDUtil.CODEC,mate.getUUID());
            for(var tied:new RiverOtter[]{parent,pup}) {
                tied.readLeashData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),saved.buildResult()));
                var pending=tied.getLeashData();
                helper.assertTrue(pending!=null&&!tied.isLeashed(),"waiting for the saved leash holder");
                var offer=new OtterProvision(fish,pup.getUUID(),pup.blockPosition());
                helper.assertTrue(offer.offer(parent,fish.copy(),true)==OtterProvision.Result.KEEP
                        &&parent.getMainHandItem()==fish&&pup.getMainHandItem().isEmpty()&&tied.getLeashData()==pending,
                        "a pending lead on either otter prevents the handoff");
                tied.setLeashData(null);
            }
            hunt.tick();
            helper.assertTrue(parent.getMainHandItem().isEmpty()&&pup.getMainHandItem()==fish,"only pup holds it");
            hunt.stop();
            helper.assertTrue(eat.canUse(),"the pup can eat");
            eat.start();
            for(int i=0;i<109;i++) eat.tick();
            helper.assertTrue(pup.doing()==Doing.BROWSE&&pup.getMainHandItem()==fish,"chewing the same catch");
            eat.tick();
            eat.stop();
            helper.assertTrue(pup.getMainHandItem().isEmpty()&&parent.pupForMeal()==null,"swallowed and full");
            var fedPup=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            pup.addAdditionalSaveData(fedPup);
            helper.assertTrue(Math.abs(fedPup.buildResult().getFloatOr("Fed",-1)-(.5F+OtterPrey.WORTH_COD))<.001F,
                    "pup received exactly one cod");
            var adult=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            parent.addAdditionalSaveData(adult);
            helper.assertTrue(Math.abs(adult.buildResult().getFloatOr("Fed",-1)-.5F)<.001F,"parent did not eat");
        } finally {
            parent.discard();mate.discard();pup.discard();cod.discard();
        }
        helper.succeed();
    }
}
