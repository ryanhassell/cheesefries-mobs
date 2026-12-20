package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.RaidNestGoal;

import java.util.List;

import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** Server-side interactions use the actual item components, vanilla ownership and stock save filter. */
public class BearCompanionGameTests {
    private static final List<EntityType<BrownBear>> SPECIES=List.of(BrownBearContent.BROWN_BEAR,BrownBearContent.BLACK_BEAR);
    private static final BlockPos CENTER=new BlockPos(3,3,3);

    private static Vec3 floor(GameTestHelper helper) {
        for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++)
            helper.setBlock(CENTER.offset(x,-1,z),Blocks.STONE);
        return Vec3.atBottomCenterOf(helper.absolutePos(CENTER));
    }

    private static boolean use(BrownBear bear,Player player,InteractionHand hand) {
        return bear.interact(player,hand,Vec3.ZERO).consumesAction();
    }

    private static CompoundTag save(BrownBear bear) {
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,bear.level().registryAccess());
        if(!bear.shouldBeSaved()||!bear.save(out)) throw new AssertionError("unsavable bear");
        return out.buildResult();
    }

    private static BrownBear load(GameTestHelper helper,EntityType<BrownBear> type,CompoundTag data) {
        var level=helper.getLevel();
        var copy=type.create(level,EntitySpawnReason.LOAD);
        copy.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
        return copy;
    }

    @GameTest
    public void tameBothAgesKeepOwnershipAndSleep(GameTestHelper helper) {
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        var stranger=helper.makeMockPlayer(GameType.SURVIVAL);
        var at=floor(helper);
        owner.snapTo(at);
        stranger.snapTo(at);
        for(var type:SPECIES) for(boolean cub:new boolean[]{false,true})
            for(var food:List.of(Items.SALMON,Items.COOKED_SALMON,Items.HONEYCOMB,Items.SWEET_BERRIES,Items.GLOW_BERRIES)) {
                var bear=type.create(helper.getLevel(),EntitySpawnReason.NATURAL);
                bear.setBaby(cub);
                bear.snapTo(at);
                bear.addTag(LandStock.TAG);
                helper.assertFalse(bear.shouldBeSaved(),"temporary wild stock");
                if(!cub) {
                    helper.assertTrue(bear.provoked(owner)==BrownBear.Provocation.SURPRISE,"wild surprise");
                    bear.hurtServer(helper.getLevel(),owner.damageSources().playerAttack(owner),1);
                    helper.assertTrue(bear.blackBear()?bear.retreating():bear.angry(),"wild response to hit");
                }
                owner.setItemInHand(MAIN_HAND,new ItemStack(food,2));
                helper.assertTrue(use(bear,owner,MAIN_HAND)&&owner.getMainHandItem().getCount()==1,"one "+food);
                helper.assertTrue(bear.isTame()&&bear.isOwnedBy(owner)&&bear.isPersistenceRequired()&&!LandStock.stocked(bear),"persistent owner");
                helper.assertFalse(bear.isInLove()||bear.angry()||bear.retreating()||bear.canAttack(owner)
                        ||bear.provoked(owner)!=null||bear.getTarget()!=null,"no lingering wild behavior");
                helper.assertFalse(bear.getGoalSelector().getAvailableGoals().stream()
                        .anyMatch(goal->goal.getGoal() instanceof RaidNestGoal),"tamed bear leaves apiaries alone");
                stranger.setItemInHand(MAIN_HAND,new ItemStack(food));
                helper.assertFalse(use(bear,stranger,MAIN_HAND)||stranger.getMainHandItem().isEmpty(),"no retaming");
                stranger.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                stranger.setShiftKeyDown(true);
                helper.assertFalse(use(bear,stranger,MAIN_HAND)||bear.isOrderedToSit(),"owner-only commands");
                stranger.setShiftKeyDown(false);
                helper.assertFalse(use(bear,stranger,MAIN_HAND)||bear.isVehicle()||bear.onShoulder(),"owner-only rides");
                owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                owner.setShiftKeyDown(true);
                helper.assertTrue(use(bear,owner,MAIN_HAND)&&bear.asleep()&&bear.doing()==MobBehaviour.Doing.SLEEP,"sleep on stay");
                var restored=load(helper,type,save(bear));
                helper.assertTrue(restored.isTame()&&restored.getOwnerReference().matches(owner)&&restored.isBaby()==cub
                        &&restored.isOrderedToSit()&&restored.asleep()&&restored.getUUID().equals(bear.getUUID()),"save and reload");
                helper.assertTrue(use(bear,owner,MAIN_HAND)&&!bear.isOrderedToSit()&&!bear.asleep()
                        &&bear.doing()==MobBehaviour.Doing.IDLE,"wake");
                owner.setShiftKeyDown(false);
            }
        helper.succeed();
    }

    @GameTest
    public void denSleeperBecomesCompanionAndWashesInWater(GameTestHelper helper) {
        var at=floor(helper);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(at);
        for(var type:SPECIES) {
            var bear=type.create(helper.getLevel(),EntitySpawnReason.NATURAL);
            bear.snapTo(at);
            bear.adoptDen(bear.blockPosition(),true);
            bear.aiStep();
            helper.assertTrue(bear.asleep(),"wild den sleep");
            owner.setItemInHand(MAIN_HAND,new ItemStack(Items.HONEYCOMB));
            helper.assertTrue(use(bear,owner,MAIN_HAND)&&bear.isOwnedBy(owner)&&!bear.asleep()
                    &&bear.den()==null&&!bear.ownsDen(),"tamed in the den");
            owner.setItemInHand(MAIN_HAND,new ItemStack(Items.HONEY_BOTTLE));
            helper.assertTrue(use(bear,owner,MAIN_HAND)&&bear.honeyed(),"coated");
            helper.setBlock(CENTER,Blocks.WATER);
            bear.tick();
            helper.assertTrue(!bear.honeyed()&&bear.isOwnedBy(owner),"washed clean");
            helper.setBlock(CENTER,Blocks.AIR);
        }
        helper.succeed();
    }

    @GameTest
    public void bottledHoneyAndRemainders(GameTestHelper helper) {
        var at=floor(helper);
        for(var type:SPECIES) for(boolean cub:new boolean[]{false,true}) {
            var bear=type.create(helper.getLevel(),EntitySpawnReason.SPAWN_ITEM_USE);
            // Only ServerPlayer implements the extra remainder callback used by stacked bottles.
            var player=helper.makeMockServerPlayer(GameType.SURVIVAL);
            bear.setBaby(cub);
            bear.snapTo(at);
            player.setPos(at);
            player.setItemInHand(MAIN_HAND,new ItemStack(Items.HONEY_BOTTLE));
            helper.assertTrue(use(bear,player,MAIN_HAND)&&bear.honeyed()&&!bear.isTame(),"bottle coats wild muzzle");
            helper.assertTrue(player.getMainHandItem().is(Items.GLASS_BOTTLE),"last bottle in hand");
            player.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            bear.tame(player);
            player.setItemInHand(OFF_HAND,new ItemStack(Items.HONEY_BOTTLE,2));
            helper.assertTrue(!use(bear,player,MAIN_HAND)&&use(bear,player,OFF_HAND),"offhand takes priority over mounting");
            helper.assertTrue(player.getOffhandItem().getCount()==1&&player.getInventory().countItem(Items.GLASS_BOTTLE)==1,
                    "one consumed, one remainder");
            var tag=save(bear);
            var copy=load(helper,type,tag);
            helper.assertTrue(copy.honeyed()&&copy.getOwnerReference().matches(player),"honey preserved");
            tag.putInt("HoneyTicks",1);
            copy=load(helper,type,tag);
            copy.aiStep();
            helper.assertFalse(copy.honeyed(),"honey expires");
            var creative=helper.makeMockServerPlayer(GameType.CREATIVE);
            creative.setItemInHand(MAIN_HAND,new ItemStack(Items.HONEY_BOTTLE));
            helper.assertTrue(use(copy,creative,MAIN_HAND)&&copy.honeyed()&&creative.getMainHandItem().is(Items.HONEY_BOTTLE)
                    &&creative.getInventory().countItem(Items.GLASS_BOTTLE)==0,"creative leaves stack intact");
            helper.assertTrue(copy.getOwnerReference().matches(player),"bottles cannot transfer ownership");
        }
        helper.succeed();
    }

    @GameTest
    public void fullInventoryReturnsBottle(GameTestHelper helper) {
        var player=helper.makeMockServerPlayer(GameType.SURVIVAL);
        var bear=BrownBearContent.BLACK_BEAR.create(helper.getLevel(),EntitySpawnReason.COMMAND);
        var at=floor(helper);
        player.setPos(at);
        bear.snapTo(at);
        for(int i=0;i<Inventory.INVENTORY_SIZE;i++) player.getInventory().setItem(i,new ItemStack(Items.STONE,64));
        player.setItemInHand(MAIN_HAND,new ItemStack(Items.HONEY_BOTTLE,2));
        helper.assertTrue(use(bear,player,MAIN_HAND)&&player.getMainHandItem().getCount()==1,"one honey consumed");
        var drops=helper.getLevel().getEntitiesOfClass(ItemEntity.class,player.getBoundingBox().inflate(2),
                item->item.getItem().is(Items.GLASS_BOTTLE));
        helper.assertTrue(drops.size()==1&&drops.getFirst().getItem().getCount()==1,"one empty bottle dropped");
        drops.getFirst().discard();
        helper.succeed();
    }

    @GameTest
    public void shoulderReleaseGrowthAndOwnerLoss(GameTestHelper helper) {
        var at=floor(helper);
        for(var type:SPECIES) {
            var owner=helper.makeMockPlayer(GameType.SURVIVAL);
            owner.snapTo(at,0,0);
            var cub=type.create(helper.getLevel(),EntitySpawnReason.SPAWN_ITEM_USE);
            cub.snapTo(at.add(1,0,0));
            cub.setBaby(true);
            cub.tame(owner);
            helper.assertTrue(helper.getLevel().addFreshEntity(cub),"cub added");
            helper.assertTrue(use(cub,owner,MAIN_HAND)&&cub.onShoulder()&&!cub.isPickable(),"cub perches");
            owner.snapTo(at.add(0,0,1));
            owner.yBodyRot=90;
            cub.aiStep();
            helper.assertTrue(cub.position().distanceTo(BearMount.shoulderOf(owner,1))<.001,"follows turning owner");
            helper.setBlock(CENTER.south(2).above(),Blocks.STONE);
            var saved=load(helper,type,save(cub));
            helper.assertTrue(saved.isBaby()&&saved.getOwnerReference().matches(owner)&&!saved.noPhysics
                    &&!saved.onShoulder()&&saved.getUUID().equals(cub.getUUID()),"live cub survives reload normally");
            saved.tick();
            helper.assertTrue(saved.getY()==at.y&&saved.level().noCollision(saved),"reload clears the wall");
            helper.setBlock(CENTER.south(2).above(),Blocks.AIR);
            var other=type.create(helper.getLevel(),EntitySpawnReason.SPAWN_ITEM_USE);
            other.setBaby(true);
            other.tame(owner);
            helper.assertFalse(use(other,owner,MAIN_HAND)||other.onShoulder(),"one cub per player");
            owner.setShiftKeyDown(true);
            cub.aiStep();
            helper.assertTrue(!cub.onShoulder()&&cub.isPickable()&&!cub.noPhysics&&cub.getY()==at.y,"sneak to set down");
            owner.setShiftKeyDown(false);
            cub.setAge(-1);
            helper.assertTrue(use(cub,owner,MAIN_HAND)&&cub.onShoulder(),"remount");
            cub.aiStep();
            helper.assertTrue(!cub.isBaby()&&!cub.onShoulder()&&cub.isOwnedBy(owner)&&cub.getY()==at.y,"grows onto ground");
            helper.assertTrue(use(cub,owner,MAIN_HAND)&&cub.getControllingPassenger()==owner,"now rideable");
            cub.setBaby(true);
            helper.assertTrue(!owner.isPassenger()&&!cub.isVehicle(),"cub cannot carry rider");
            helper.assertTrue(use(cub,owner,MAIN_HAND)&&cub.onShoulder(),"shoulder again");
            owner.discard();
            cub.aiStep();
            helper.assertTrue(!cub.onShoulder()&&!cub.noPhysics&&cub.shouldBeSaved(),"owner left level");
            cub.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void followAndDefendUnlessStaying(GameTestHelper helper) {
        var at=floor(helper);
        for(var type:SPECIES) for(boolean cub:new boolean[]{false,true}) {
            var owner=helper.makeMockPlayer(GameType.SURVIVAL);
            var bear=type.create(helper.getLevel(),EntitySpawnReason.SPAWN_ITEM_USE);
            var attacker=EntityTypes.ZOMBIE.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            owner.snapTo(at.add(7,0,0));
            bear.snapTo(at);
            bear.setBaby(cub);
            bear.tame(owner);
            var follow=bear.getGoalSelector().getAvailableGoals().stream().map(goal->goal.getGoal())
                    .filter(FollowOwnerGoal.class::isInstance).findFirst().orElseThrow();
            helper.assertTrue(follow.canUse(),"far owner starts follow");
            bear.setOrderedToSit(true);
            helper.assertFalse(follow.canUse(),"stay overrides follow");
            owner.snapTo(at);
            attacker.snapTo(at.add(1,0,0));
            owner.tickCount=5;
            helper.assertTrue(owner.hurtServer(helper.getLevel(),attacker.damageSources().mobAttack(attacker),1),
                    "owner took a real hit");
            bear.aiStep();
            helper.assertTrue(bear.getTarget()==null&&bear.asleep(),"stay overrides defense");
            bear.setOrderedToSit(false);
            bear.aiStep();
            helper.assertTrue(bear.getTarget()==attacker,"defends owner");
            var friend=type.create(helper.getLevel(),EntitySpawnReason.SPAWN_ITEM_USE);
            friend.tame(owner);
            helper.assertFalse(bear.canAttack(owner)||bear.canAttack(friend),"owner and pets are safe");
            owner.snapTo(at.add(14,0,0));
            helper.assertTrue(!bear.canAttack(attacker)&&follow.canUse(),"distant owner breaks the chase");
            bear.setOrderedToSit(true);
            helper.assertTrue(bear.getTarget()==null&&bear.getNavigation().isDone(),"stay interrupts a chase");
        }
        helper.succeed();
    }
}
