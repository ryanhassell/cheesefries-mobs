package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

/** Real goal selectors and level ticks. Only the landing point of each throw is fixed. */
public class BearTreatGameTests {
    private static final BlockPos START=new BlockPos(1,3,2);
    private static final int STACK=3;

    private static Vec3 feet(GameTestHelper helper,BlockPos pos) {
        return Vec3.atBottomCenterOf(helper.absolutePos(pos));
    }

    private static ServerPlayer player(GameTestHelper helper,BlockPos pos) {
        var player=helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.snapTo(feet(helper,pos));
        return player;
    }

    private static ServerPlayer pen(GameTestHelper helper) {
        helper.assertTrue(helper.getLevel().getGameRules().get(GameRules.MOB_GRIEFING),"treats require mobGriefing");
        // Even at the far end of the pen the keeper stays outside the wild surprise radius.
        for(int x=1;x<=6;x++) for(int z=1;z<=6;z++)
            helper.setBlock(new BlockPos(x,2,z),Blocks.STONE);
        for(int x=-1;x<=2;x++) for(int z=-1;z<=1;z++) for(int y=0;y<2;y++)
            if(z!=0||x==-1||x==2) helper.setBlock(START.offset(x,y,z),Blocks.STONE);
        return player(helper,new BlockPos(6,3,6));
    }

    private static BrownBear spawn(GameTestHelper helper,EntityType<BrownBear> species,ServerPlayer owner) {
        var bear=species.create(helper.getLevel(),EntitySpawnReason.COMMAND);
        bear.snapTo(feet(helper,START));
        bear.setOnGround(true);
        if(owner!=null) bear.tame(owner);
        helper.assertTrue(helper.getLevel().addFreshEntity(bear)&&!bear.isNoAi(),"live bear with AI");
        return bear;
    }

    private static ItemEntity toss(GameTestHelper helper,ServerPlayer player,Item food,Vec3 landing) {
        var item=player.drop(new ItemStack(food,STACK),true,Prediction.SERVER_ONLY);
        helper.assertTrue(item!=null&&item.getOwner()==player
                &&helper.getLevel().getEntity(item.getUUID())==item,"player throw must resolve in level");
        item.snapTo(landing.add(0,.12,0));
        item.setDeltaMovement(Vec3.ZERO);
        return item;
    }

    @GameTest(maxTicks=400)
    public void sweetBerries(GameTestHelper helper) { meals(helper,Items.SWEET_BERRIES,true); }

    @GameTest(maxTicks=400)
    public void glowBerries(GameTestHelper helper) { meals(helper,Items.GLOW_BERRIES,false); }

    @GameTest(maxTicks=400)
    public void honeycomb(GameTestHelper helper) { meals(helper,Items.HONEYCOMB,true); }

    @GameTest(maxTicks=400)
    public void salmon(GameTestHelper helper) { meals(helper,Items.SALMON,false); }

    @GameTest(maxTicks=400)
    public void cookedSalmon(GameTestHelper helper) { meals(helper,Items.COOKED_SALMON,true); }

    private static void meals(GameTestHelper helper,Item food,boolean brownTame) {
        var keeper=pen(helper);
        boolean honey=food==Items.HONEYCOMB;
        boolean berries=food==Items.SWEET_BERRIES||food==Items.GLOW_BERRIES;
        // Serial encounters keep the bears from sharing a stack or each other's residue.
        helper.onEachTick(new Runnable() {
            private boolean black;
            private BrownBear bear;
            private ItemEntity item;
            private int eating;

            @Override public void run() {
                boolean tame=black?!brownTame:brownTame;
                if(bear==null) {
                    bear=spawn(helper,black?BrownBearContent.BLACK_BEAR:BrownBearContent.BROWN_BEAR,tame?keeper:null);
                    item=toss(helper,keeper,food,bear.position());
                    return;
                }
                String label=(black?"black ":"brown ")+food;
                helper.assertTrue(bear.isAlive()&&!bear.isInLove()&&!bear.isOrderedToSit()
                        &&bear.isTame()==tame&&(!tame||bear.isOwnedBy(keeper)),label+" changed bond or orders");
                helper.assertTrue(item.isAlive()&&item.getItem().is(food)&&item.getItem().getCount()>=STACK-1,
                        label+" consumed more than one");
                if(bear.isEatingComb()) {
                    eating++;
                    helper.assertTrue(item.getItem().getCount()==STACK-1&&!bear.asleep(),label+" seated meal");
                    helper.assertTrue(bear.seatedFood().is(food)&&bear.seatedFood().getCount()==1
                            &&bear.getMainHandItem().isEmpty(),label+" shows one correct item without equipping it");
                    helper.assertTrue(bear.honeyed()==honey&&bear.hasHoneyPaws()==honey
                            &&bear.hasBerryFace()==berries&&bear.hasBerryPaws()==berries,label+" muzzle and paws");
                } else if(eating>0) {
                    helper.assertTrue(bear.seatedFood().isEmpty(),label+" finished the visible bite");
                    helper.assertTrue(eating>1&&item.getItem().getCount()==STACK-1,label+" sustained one meal");
                    item.discard();
                    bear.discard();
                    if(black) {helper.succeed();return;}
                    black=true;
                    bear=null;
                    eating=0;
                } else if(helper.getTick()>380) helper.fail(label+" never started eating");
            }
        });
    }

    private enum Barrier { WILD_LOOT, OWNED_LOOT, STRANGER, GLASS }

    @GameTest(maxTicks=220)
    public void wildBearLeavesFloorLoot(GameTestHelper helper) { refusal(helper,Barrier.WILD_LOOT); }

    @GameTest(maxTicks=220)
    public void companionLeavesFloorLoot(GameTestHelper helper) { refusal(helper,Barrier.OWNED_LOOT); }

    @GameTest(maxTicks=220)
    public void companionRefusesStrangers(GameTestHelper helper) { refusal(helper,Barrier.STRANGER); }

    @GameTest(maxTicks=220)
    public void noBiteThroughGlass(GameTestHelper helper) { refusal(helper,Barrier.GLASS); }

    private static void refusal(GameTestHelper helper,Barrier barrier) {
        var keeper=pen(helper);
        var divider=START.east();
        boolean glass=barrier==Barrier.GLASS;
        if(glass) for(int y=0;y<2;y++) helper.setBlock(divider.above(y),Blocks.GLASS_PANE);
        boolean wild=barrier==Barrier.WILD_LOOT;
        var bear=spawn(helper,BrownBearContent.BLACK_BEAR,wild?null:keeper);
        var at=glass?feet(helper,divider).lerp(feet(helper,divider.east()),.3):bear.position();
        ItemEntity refused;
        if(wild||barrier==Barrier.OWNED_LOOT) {
            refused=new ItemEntity(helper.getLevel(),at.x,at.y,at.z,new ItemStack(Items.HONEYCOMB,STACK));
            refused.setDeltaMovement(Vec3.ZERO);
            helper.assertTrue(helper.getLevel().addFreshEntity(refused)&&refused.getOwner()==null,"floor loot");
        } else {
            var thrower=glass?keeper:player(helper,new BlockPos(6,3,4));
            refused=toss(helper,thrower,Items.HONEYCOMB,at);
        }
        helper.assertTrue(bear.hasLineOfSight(refused)!=glass,"only the pane blocks sight");
        helper.onEachTick(new Runnable() {
            private ItemEntity control;
            @Override public void run() {
                helper.assertTrue(bear.isAlive()&&!bear.isInLove()&&(wild?!bear.isTame():bear.isOwnedBy(keeper)),
                        barrier+" changed bond");
                if(control==null) {
                    helper.assertTrue(!bear.isEatingComb()&&!bear.honeyed()&&!bear.hasHoneyPaws()
                            &&refused.isAlive()&&refused.getItem().getCount()==STACK,barrier+" forbidden meal");
                    if(helper.getTick()<90) return;
                    helper.assertTrue(bear.tickCount>0&&refused.getAge()>0&&!refused.hasPickUpDelay(),"active encounter");
                    // Same bear, same location, same food. Rule out an idle bear or an unreachable target.
                    refused.discard();
                    if(glass) for(int y=0;y<2;y++) helper.setBlock(divider.above(y),Blocks.AIR);
                    control=toss(helper,keeper,Items.HONEYCOMB,at);
                    helper.assertTrue(bear.hasLineOfSight(control),"clear path to fresh offer");
                } else if(bear.isEatingComb()) {
                    helper.assertTrue(control.isAlive()&&control.getItem().getCount()==STACK-1
                            &&bear.honeyed()&&bear.hasHoneyPaws(),barrier+" valid throw accepted");
                    control.discard();
                    bear.discard();
                    helper.succeed();
                }
            }
        });
    }
}
