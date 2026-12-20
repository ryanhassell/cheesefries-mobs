package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Meat;
import org.realisticworldgen.fabric.mob.ScavengeChecks;

/** Scenarios invoked independently in a temporary GameTest world. */
public final class InterruptedWildlifeChecks {
    private InterruptedWildlifeChecks() {}

    public static void wolfStopsForRuleChange(GameTestHelper helper) {ScavengeChecks.interrupted(helper,"rule");}
    public static void wolfLeavesNamedMeat(GameTestHelper helper) {ScavengeChecks.interrupted(helper,"name");}
    public static void wolfRespectsReturningOwner(GameTestHelper helper) {ScavengeChecks.interrupted(helper,"owner");}
    public static void wolfRestartsOnNextItem(GameTestHelper helper) {ScavengeChecks.interrupted(helper,"next");}
    public static void wolfFinishesOnlyHeldBite(GameTestHelper helper) {ScavengeChecks.interrupted(helper,"eat");}
    public static void wolfEatsOrdinaryMeat(GameTestHelper helper) {ScavengeChecks.meal(helper,"ordinary");}

    public static void vultureLeavesProtectedBone(GameTestHelper helper) {bone(helper,"collect");}
    public static void vultureStopsCrackingProtectedBone(GameTestHelper helper) {bone(helper,"impact");}
    public static void vultureRespectsBoneOwner(GameTestHelper helper) {bone(helper,"owner");}
    public static void vultureCracksItsOwnBone(GameTestHelper helper) {bone(helper,"crack");}

    private static void bone(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var rules=level.getGameRules();
        var previous=rules.get(GameRules.MOB_GRIEFING);
        var stone=helper.absolutePos(new BlockPos(3,18,3));
        var old=level.getBlockState(stone);
        var at=Vec3.atBottomCenterOf(stone.above());
        var bird=VultureContent.TYPE.create(level,EntitySpawnReason.NATURAL);
        bird.snapTo(at);
        bird.setOnGround(true);
        bird.setHealth(5);
        var goal=bird.displayGoal();
        var bone=new ItemEntity(level,at.x,at.y,at.z,new ItemStack(Items.BONE));
        bone.setOnGround(true);
        try {
            rules.set(GameRules.MOB_GRIEFING,true,level.getServer());
            level.setBlockAndUpdate(stone,Blocks.STONE.defaultBlockState());
            helper.assertTrue(level.addFreshEntity(bone)&&goal.canUse(),"bird found bone and stone");
            goal.start();
            if(change.equals("collect"))rules.set(GameRules.MOB_GRIEFING,false,level.getServer());
            goal.tick();
            if(change.equals("collect")) {
                helper.assertTrue(bone.isAlive()&&bird.getMainHandItem().isEmpty(),"no bone taken after rule change");
            } else {
                helper.assertTrue(bird.action()==Vulture.LIFT&&bone.isRemoved(),"bone collected");
                bird.snapTo(Vec3.atBottomCenterOf(stone.above(11)));
                bird.setOnGround(false);
                goal.tick();
                bone=level.getEntitiesOfClass(ItemEntity.class,bird.getBoundingBox().inflate(2),
                        item->item.getItem().is(Items.BONE)).getFirst();
                bone.snapTo(at);
                bone.setOnGround(true);
                bone.setNoPickUpDelay();
                if(change.equals("impact"))rules.set(GameRules.MOB_GRIEFING,false,level.getServer());
                if(change.equals("owner")) {
                    var player=helper.makeMockPlayer(GameType.SURVIVAL);
                    player.snapTo(at);
                    bone.setThrower(player);
                }
                goal.tick();
                if(change.equals("crack"))helper.assertTrue(bone.getItem().is(Items.BONE_MEAL)&&bird.getHealth()==8,"normal impact");
                else helper.assertTrue(bone.getItem().is(Items.BONE)&&bird.getHealth()==5,"protected bone intact");
            }
        } finally {
            rules.set(GameRules.MOB_GRIEFING,previous,level.getServer());
            goal.stop();
            bone.discard();
            level.setBlockAndUpdate(stone,old);
        }
        helper.succeed();
    }

    public static void wolverineLeavesNewlyNamedFood(GameTestHelper helper) {
        var animal=WolverineContent.TYPE.create(helper.getLevel(),EntitySpawnReason.COMMAND);
        animal.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3))));
        var beef=new ItemStack(Items.BEEF);
        animal.setItemSlot(EquipmentSlot.MAINHAND,beef);
        var goal=animal.getGoalSelector().getAvailableGoals().stream().filter(g->g.getPriority()==2)
                .findFirst().orElseThrow().getGoal();
        helper.assertTrue(goal.canUse(),"carried beef recognised");
        goal.start();
        animal.getNavigation().stop();
        for(int i=0;i<100&&animal.activity()==Wolverine.Activity.CARRY;i++)goal.tick();
        helper.assertTrue(animal.activity()==Wolverine.Activity.TEAR,"tearing the meat");
        for(int i=1;i<Meat.EAT_TICKS;i++)goal.tick();
        beef.set(DataComponents.CUSTOM_NAME,Component.literal("Lunch"));
        goal.tick();
        goal.stop();
        helper.assertTrue(animal.getMainHandItem()==beef&&!goal.canUse(),"named food left alone");
        helper.succeed();
    }
}
