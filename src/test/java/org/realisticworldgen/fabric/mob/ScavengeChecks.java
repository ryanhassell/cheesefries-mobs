package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

/** Exercise the live meat index in the isolated GameTest level, outside the normal planet generator. */
public final class ScavengeChecks {
    private ScavengeChecks() {}

    public static void interrupted(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var rules=level.getGameRules();
        var previous=rules.get(GameRules.MOB_GRIEFING);
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3)));
        var wolf=EntityTypes.WOLF.create(level,EntitySpawnReason.NATURAL);
        wolf.snapTo(at);
        var food=new ItemEntity(level,at.x,at.y,at.z,new ItemStack(Items.BEEF,2));
        var next=new ItemEntity(level,at.x,at.y,at.z,new ItemStack(Items.CHICKEN));
        var eat=new ScavengeGoal(wolf,1,10,true,()->!wolf.isTame(),null);
        helper.assertTrue(level.addFreshEntity(food),"beef on ground");
        Meat.track(level,food);
        try {
            rules.set(GameRules.MOB_GRIEFING,true,level.getServer());
            helper.assertTrue(eat.canUse(),"beef available");
            eat.start();
            for(int i=1;i<ScavengeGoal.PICK_UP;i++)eat.tick();
            switch(change) {
                case "rule"->rules.set(GameRules.MOB_GRIEFING,false,level.getServer());
                case "name"->food.getItem().set(DataComponents.CUSTOM_NAME,Component.literal("Lunch"));
                case "owner"->{
                    var owner=helper.makeMockPlayer(GameType.SURVIVAL);
                    owner.snapTo(at);
                    food.setThrower(owner);
                }
                case "next"->{
                    food.discard();
                    helper.assertTrue(level.addFreshEntity(next),"next drop present");
                    Meat.track(level,next);
                }
                case "eat"->{}
                default->throw new IllegalArgumentException(change);
            }
            eat.tick();
            if(change.equals("next")) {
                helper.assertTrue(next.isAlive()&&!eat.carrying(),"different item needs its own pickup");
                for(int i=1;i<ScavengeGoal.PICK_UP;i++)eat.tick();
                helper.assertTrue(next.isRemoved()&&eat.carrying(),"replacement taken after full stoop");
            } else if(change.equals("eat")) {
                helper.assertTrue(eat.carrying()&&food.getItem().getCount()==1,"one bite taken");
                rules.set(GameRules.MOB_GRIEFING,false,level.getServer());
                for(int i=0;i<Meat.EAT_TICKS+ScavengeGoal.PICK_UP;i++)eat.tick();
                helper.assertTrue(wolf.getMainHandItem().isEmpty()&&food.isAlive()&&food.getItem().getCount()==1,
                        "finish held bite and leave second portion alone");
            } else helper.assertTrue(!eat.carrying()&&food.isAlive()&&food.getItem().getCount()==2,
                    "protected stack left intact");
        } finally {
            rules.set(GameRules.MOB_GRIEFING,previous,level.getServer());
            eat.stop();
            for(var item:java.util.List.of(food,next)) {Meat.untrack(level,item);item.discard();}
        }
        helper.succeed();
    }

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
