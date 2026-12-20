package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** Exercise the live meat index in the isolated GameTest level, outside the normal planet generator. */
public final class ScavengeChecks {
    private ScavengeChecks() {}

    public static void meal(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3)));
        var wolf=EntityTypes.WOLF.create(level,EntitySpawnReason.NATURAL);
        wolf.snapTo(at);
        wolf.setHealth(2);
        int count=change.equals("occupied")?2:1;
        var other=new ItemStack(Items.BEEF,count);
        if(change.equals("occupied"))wolf.setItemSlot(EquipmentSlot.MAINHAND,other);
        var food=new ItemEntity(level,at.x,at.y,at.z,new ItemStack(Items.BEEF));
        food.setNoPickUpDelay();
        helper.assertTrue(level.addFreshEntity(food),"beef on ground");
        Meat.track(level,food);
        int[] fed={0};
        var eat=new ScavengeGoal(wolf,1,10,true,()->!wolf.isTame(),()->fed[0]++);
        try {
            helper.assertTrue(eat.canUse(),"wild wolf found beef");
            eat.start();
            for(int i=1;i<ScavengeGoal.PICK_UP;i++)eat.tick();
            if(change.equals("pickup")) {
                var player=helper.makeMockPlayer(GameType.SURVIVAL);
                player.snapTo(at);
                food.playerTouch(player);
                helper.assertTrue(food.isRemoved(),"player collected the meat");
            }
            if(change.equals("tamed"))wolf.tame(helper.makeMockPlayer(GameType.SURVIVAL));
            eat.tick();
            if(change.equals("tamed")||change.equals("pickup")) {
                helper.assertTrue(!eat.carrying()&&wolf.getMainHandItem().isEmpty()&&fed[0]==0,"no pickup by wolf");
                if(change.equals("tamed"))helper.assertTrue(food.isAlive(),"beef left for player");
            } else {
                helper.assertTrue(eat.carrying()&&food.isRemoved(),"piece taken");
                for(int i=1;i<Meat.EAT_TICKS;i++)eat.tick();
                switch(change) {
                    case "removed"->wolf.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
                    case "replacement"->wolf.setItemSlot(EquipmentSlot.MAINHAND,other);
                    case "dead"->wolf.setHealth(0);
                    case "occupied","ordinary"->{}
                    default->throw new IllegalArgumentException(change);
                }
                eat.tick();
                eat.stop();
                if(change.equals("occupied")||change.equals("replacement"))
                    helper.assertTrue(wolf.getMainHandItem()==other&&other.getCount()==count,"unrelated stack preserved");
                boolean ate=change.equals("occupied")||change.equals("ordinary");
                helper.assertTrue(fed[0]==(ate?1:0),"only an actual meal triggers feeding");
                if(wolf.isAlive())helper.assertTrue(wolf.getHealth()==(ate?3:2),"only an actual meal heals");
            }
        } finally {
            eat.stop();
            Meat.untrack(level,food);
            if(!food.isRemoved())food.discard();
        }
        helper.succeed();
    }
}
