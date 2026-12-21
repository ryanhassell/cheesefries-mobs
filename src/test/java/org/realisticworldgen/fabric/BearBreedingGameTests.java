package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static net.minecraft.world.InteractionHand.MAIN_HAND;

public class BearBreedingGameTests {
    private static final List<EntityType<BrownBear>> SPECIES=List.of(BrownBearContent.BROWN_BEAR,BrownBearContent.BLACK_BEAR);
    private static final BlockPos CENTER=new BlockPos(3,3,3);

    private static BrownBear bear(GameTestHelper helper,EntityType<BrownBear> type,int dx) {
        var bear=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
        var pos=CENTER.offset(dx,0,0);
        helper.setBlock(pos.below(),Blocks.STONE);
        bear.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(pos)));
        bear.setOnGround(true);
        return bear;
    }

    private static boolean feed(BrownBear bear,Player player,Item item) {
        player.setItemInHand(MAIN_HAND,new ItemStack(item));
        return bear.interact(player,MAIN_HAND,Vec3.ZERO).consumesAction();
    }

    @GameTest
    public void tamingAndBreedingTakeSeparateMeals(GameTestHelper helper) {
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        var stranger=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(CENTER.south())));
        stranger.snapTo(owner.position());
        for(var type:SPECIES) for(var food:List.of(Items.SALMON,Items.COOKED_SALMON,Items.SWEET_BERRIES,
                Items.GLOW_BERRIES,Items.HONEYCOMB,Items.HONEY_BOTTLE)) {
            var bear=bear(helper,type,0);
            helper.assertTrue(feed(bear,owner,food)&&!bear.isInLove(),"first meal never breeds "+food);
            if(food==Items.HONEY_BOTTLE) {
                helper.assertTrue(!bear.isTame()&&bear.honeyed()&&owner.getMainHandItem().is(Items.GLASS_BOTTLE),
                        "wild honey bottle leaves the bear wild and returns the glass");
                bear.tame(owner);
            } else {
                helper.assertTrue(bear.isOwnedBy(owner)&&owner.getMainHandItem().isEmpty(),"one item to tame "+food);
            }
            feed(bear,stranger,food);
            helper.assertTrue(!bear.isInLove()&&bear.isOwnedBy(owner),"stranger cannot breed "+food);
            helper.assertTrue(feed(bear,owner,food)&&bear.isInLove(),"owner can breed with "+food);
            helper.assertTrue(food==Items.HONEY_BOTTLE?owner.getMainHandItem().is(Items.GLASS_BOTTLE)
                    :owner.getMainHandItem().isEmpty(),"breeding consumes one meal "+food);
        }
        helper.succeed();
    }

    @GameTest
    public void aCloserNeighbourCannotClaimACub(GameTestHelper helper) {
        var level=helper.getLevel();
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        var guest=helper.makeMockPlayer(GameType.SURVIVAL);
        guest.setUUID(java.util.UUID.randomUUID());
        owner.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(CENTER.south())));
        guest.snapTo(owner.position());
        for(var type:SPECIES) {
            var first=bear(helper,type,-1);
            var neighbour=bear(helper,type,0);
            var second=bear(helper,type,1);
            for(var pet:List.of(first,neighbour,second)) {
                helper.assertTrue(level.addFreshEntity(pet),"bear added");
                pet.tame(pet==neighbour?guest:owner);
            }
            helper.assertTrue(feed(first,owner,Items.SALMON)&&feed(neighbour,guest,Items.SWEET_BERRIES)
                    &&first.isInLove()&&neighbour.isInLove(),"independent meals");
            var goal=first.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                    .filter(BreedGoal.class::isInstance).findFirst().orElseThrow();
            helper.assertFalse(first.canMate(neighbour)||neighbour.canMate(first)||goal.canUse(),
                    "different keepers in either order");
            helper.assertTrue(first.getBreedOffspring(level,neighbour)==null
                    &&neighbour.getBreedOffspring(level,first)==null,"neither parent can claim the cub");
            helper.assertTrue(feed(second,owner,Items.GLOW_BERRIES)&&goal.canUse(),"farther compatible partner");
            goal.start();
            helper.assertTrue(goal.canContinueToUse(),"pair in progress");
            var returning=helper.makeMockPlayer(GameType.SURVIVAL);
            returning.setUUID(owner.getUUID());
            returning.snapTo(owner.position());
            second.setOwner(returning);
            helper.assertTrue(second.isInLove()&&goal.canContinueToUse(),"same UUID preserves the meal");
            second.setOwner(guest);
            helper.assertFalse(second.isInLove()||goal.canContinueToUse(),"a transfer cancels the old meal");
            goal.stop();
            second.setOwnerReference(first.getOwnerReference());
            helper.assertFalse(goal.canUse(),"returning does not reuse the previous meal");
            helper.assertTrue(feed(second,owner,Items.HONEY_BOTTLE)&&owner.getMainHandItem().is(Items.GLASS_BOTTLE)
                    &&goal.canUse(),"new meal returns the bottle and restores pairing");
            goal.start();
            for(int tick=0;tick<60&&goal.canContinueToUse();tick++) goal.tick();
            goal.stop();
            var cubs=level.getEntitiesOfClass(BrownBear.class,first.getBoundingBox().inflate(3),BrownBear::isBaby);
            helper.assertTrue(cubs.size()==1&&cubs.getFirst().isOwnedBy(owner)&&first.getAge()==6000
                    &&second.getAge()==6000,"one cub for the intended pair");
            helper.assertTrue(neighbour.isInLove()&&neighbour.getAge()==0&&neighbour.isOwnedBy(guest),
                    "guest keeps their chance to pair");
            neighbour.setOwnerReference(first.getOwnerReference());
            helper.assertFalse(neighbour.isInLove(),"a reference transfer also needs a fresh meal");
            cubs.getFirst().discard();
            first.discard();neighbour.discard();second.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void aNewWallSeparatesCourtingBears(GameTestHelper helper) {
        var level=helper.getLevel();
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(CENTER.south())));
        for(var type:SPECIES) {
            var first=bear(helper,type,-1);
            var second=bear(helper,type,1);
            for(var parent:List.of(first,second)) {
                helper.assertTrue(level.addFreshEntity(parent),"parent added");
                parent.tame(owner);
                helper.assertTrue(feed(parent,owner,Items.SALMON),"feed parent");
            }
            var goal=first.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                    .filter(BreedGoal.class::isInstance).findFirst().orElseThrow();
            helper.assertTrue(goal.canUse(),"clear path at start");
            goal.start();
            goal.tick();
            for(int y=0;y<3;y++) helper.setBlock(CENTER.above(y),Blocks.STONE);
            helper.assertFalse(first.hasLineOfSight(second),"stone separates the pair");
            for(int i=0;i<60&&goal.canContinueToUse();i++) goal.tick();
            goal.stop();
            helper.assertTrue(first.isInLove()&&second.isInLove()
                    &&level.getEntitiesOfClass(BrownBear.class,first.getBoundingBox().inflate(3),BrownBear::isBaby).isEmpty(),
                    "no cub or cooldown through a wall");
            for(int y=0;y<3;y++) helper.setBlock(CENTER.above(y),Blocks.AIR);
            first.discard();second.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void breedingGoalProducesOneOwnedCubAndBothParentsRest(GameTestHelper helper) {
        var level=helper.getLevel();
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(CENTER.south())));
        for(var type:SPECIES) {
            var first=bear(helper,type,0);
            var second=bear(helper,type,1);
            helper.assertTrue(level.addFreshEntity(first)&&level.addFreshEntity(second),"pair added");
            for(var parent:List.of(first,second)) {
                parent.tame(owner);
                helper.assertTrue(feed(parent,owner,parent==first?Items.SALMON:Items.GLOW_BERRIES),"feed pair");
            }
            helper.assertTrue(first.canMate(second)&&second.canMate(first)&&!first.canMate(first),"same species pair");
            var goal=first.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                    .filter(BreedGoal.class::isInstance).findFirst().orElseThrow();
            helper.assertTrue(goal.canUse(),"registered breeding goal finds partner");
            goal.start();
            for(int tick=0;tick<60&&goal.canContinueToUse();tick++) goal.tick();
            goal.stop();
            var cubs=level.getEntitiesOfClass(BrownBear.class,first.getBoundingBox().inflate(3),BrownBear::isBaby);
            helper.assertTrue(cubs.size()==1,"one cub per pair");
            var cub=cubs.getFirst();
            helper.assertTrue(cub.getType()==type&&cub.isTame()&&cub.isOwnedBy(owner)&&cub.isPersistenceRequired(),
                    "cub keeps species and shared owner");
            for(var parent:List.of(first,second)) {
                helper.assertTrue(parent.getAge()==6000&&!parent.isInLove(),"vanilla breeding cooldown");
                feed(parent,owner,Items.SWEET_BERRIES);
                helper.assertFalse(parent.isInLove(),"feeding cannot bypass cooldown");
                parent.discard();
            }
            cub.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void crossSpeciesStayAndCubRestrictions(GameTestHelper helper) {
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(CENTER.south())));
        for(var type:SPECIES) {
            var first=bear(helper,type,0);
            var partner=bear(helper,type,1);
            var other=bear(helper,type==BrownBearContent.BLACK_BEAR?BrownBearContent.BROWN_BEAR:BrownBearContent.BLACK_BEAR,-1);
            for(var bear:List.of(first,partner,other)) {
                bear.tame(owner);
                helper.assertTrue(feed(bear,owner,Items.SALMON)&&bear.isInLove(),"adult ready");
            }
            helper.assertFalse(first.canMate(other)||other.canMate(first),"no mixed pair");
            helper.assertTrue(first.canMate(partner),"pair ready before stay");
            partner.setOrderedToSit(true);
            helper.assertFalse(first.canMate(partner)||partner.canMate(first),"stay interrupts pairing");
            partner.resetLove();
            feed(partner,owner,Items.SALMON);
            helper.assertTrue(partner.asleep()&&!partner.isInLove(),"stay survives feeding");
            partner.setOrderedToSit(false);
            partner.setBaby(true);
            feed(partner,owner,Items.SWEET_BERRIES);
            helper.assertTrue(partner.isBaby()&&!partner.isInLove()&&!first.canMate(partner),"cub meal cannot breed");
        }
        helper.succeed();
    }
}
