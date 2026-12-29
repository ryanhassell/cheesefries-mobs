package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.BrownBearContent;
import org.realisticworldgen.fabric.GliderContent;
import org.realisticworldgen.fabric.HedgehogShoulder.Pickup;
import org.realisticworldgen.fabric.PowderSnowLayerBlock;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.fabric.mob.RideShoulderGoal;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.List;

import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

public class HedgehogCompanionGameTests {
    private static Vec3 floor(GameTestHelper helper) {
        var center=new BlockPos(3,3,3);
        for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++)
            helper.setBlock(center.offset(x,-1,z),Blocks.STONE);
        return Vec3.atBottomCenterOf(helper.absolutePos(center));
    }

    private static Player player(GameTestHelper helper,Vec3 at) {
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(at,0,0);
        player.yBodyRot=0;
        player.setOnGround(true);
        return player;
    }

    private static Hedgehog add(GameTestHelper helper,Vec3 at) {
        var level=helper.getLevel();
        var hog=FaunaTwoContent.HEDGEHOG.create(level,EntitySpawnReason.NATURAL);
        hog.snapTo(at);
        hog.setOnGround(true);
        helper.assertTrue(level.addFreshEntity(hog),"hedgehog added");
        return hog;
    }

    private static void curl(Hedgehog hog) {
        hog.setBallTarget(1);
        for(int i=0;i<Hedgehog.CLOSE_TICKS;i++) hog.tickOwn();
    }

    private static boolean use(Hedgehog hog,Player player,InteractionHand hand) {
        return hog.interact(player,hand,Vec3.ZERO).consumesAction();
    }

    private static Hedgehog carry(GameTestHelper helper,Player owner) {
        var hog=add(helper,owner.position().add(1,0,0));
        hog.tame(owner);
        helper.assertTrue(use(hog,owner,MAIN_HAND)&&hog.onShoulder()&&hog.isOrderedToSit()&&!hog.isPassenger(),
                "owner picks up one live pet that sits out courtship");
        return hog;
    }

    private static void checkLanding(GameTestHelper helper,Hedgehog hog,double floorY) {
        helper.assertTrue(hog.isAlive()&&hog.shouldBeSaved()&&!hog.onShoulder()&&!hog.isOrderedToSit()&&!hog.noPhysics&&hog.isPickable(),
                "released hedgehog remains a normal persistent entity");
        helper.assertTrue(Math.abs(hog.getY()-floorY)<.001&&hog.level().noCollision(hog),"clear landing on the floor");
    }

    @GameTest
    public void ownerUsesOffhandLeadAndNamedTagBeforePickup(GameTestHelper helper) {
        var at=floor(helper);
        var owner=helper.makeMockServerPlayerInLevel();
        owner.snapTo(at);
        for(var mode:List.of(GameType.SURVIVAL,GameType.CREATIVE)) {
            owner.setGameMode(mode);
            for(var item:List.of(Items.LEAD,Items.NAME_TAG)) {
                var hog=add(helper,at.add(1,0,0));
                hog.tame(owner);
                var stack=new ItemStack(item,2);
                if(item==Items.NAME_TAG) stack.set(DataComponents.CUSTOM_NAME,Component.literal("Bramble"));
                owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                owner.setItemInHand(OFF_HAND,stack);
                helper.assertFalse(owner.interactOn(hog,MAIN_HAND,Vec3.ZERO).consumesAction(),"yield to "+item);
                helper.assertTrue(owner.interactOn(hog,OFF_HAND,Vec3.ZERO).consumesAction(),"offhand "+item);
                boolean used=item==Items.LEAD?hog.getLeashHolder()==owner
                        :hog.hasCustomName()&&hog.getCustomName().getString().equals("Bramble");
                helper.assertTrue(used&&!hog.onShoulder()&&owner.getOffhandItem().getCount()==(mode==GameType.CREATIVE?2:1),
                        "one interaction with correct cost for "+mode+" "+item);
                hog.discard();
            }
        }
        helper.succeed();
    }

    @GameTest
    public void eitherFoodTamesCurledStockFromEitherHand(GameTestHelper helper) {
        var at=floor(helper);
        var owner=player(helper,at);
        var stranger=player(helper,at);
        for(var food:List.of(SmallFaunaContent.EARTHWORM_ITEM,Items.COOKED_CHICKEN)) for(var hand:List.of(MAIN_HAND,OFF_HAND)) {
            var hog=add(helper,at.add(1,0,0));
            hog.setStocked(true);
            curl(hog);
            helper.assertTrue(hog.rolled()&&!hog.shouldBeSaved()&&Hedgehog.threat(owner,hog),"curled wild stock");
            owner.setItemInHand(hand,new ItemStack(food,2));
            if(hand==OFF_HAND) helper.assertFalse(use(hog,owner,MAIN_HAND),"empty main hand leaves the offering available");
            helper.assertTrue(use(hog,owner,hand)&&owner.getItemInHand(hand).getCount()==1,"one "+food+" from "+hand);
            helper.assertTrue(hog.isTame()&&hog.isOwnedBy(owner)&&hog.isPersistenceRequired()&&hog.shouldBeSaved(),
                    "taming makes temporary stock persistent");
            helper.assertFalse(Hedgehog.threat(owner,hog),"owner no longer triggers a defensive roll");
            hog.setHealth(hog.getMaxHealth()-2);
            stranger.setItemInHand(MAIN_HAND,new ItemStack(food));
            helper.assertFalse(use(hog,stranger,MAIN_HAND)||stranger.getMainHandItem().isEmpty(),"no retaming");
            helper.assertTrue(use(hog,owner,hand)&&hog.getHealth()==hog.getMaxHealth()
                    &&owner.getItemInHand(hand).isEmpty(),"owner can heal with "+food);
            stranger.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            helper.assertFalse(use(hog,stranger,MAIN_HAND)||hog.onShoulder(),"only the owner can carry it");
            helper.assertTrue(hog.isOwnedBy(owner),"ownership unchanged");
            hog.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void aWaitingPetPeeksAtItsOwnerBesideAFamiliarCub(GameTestHelper helper) {
        var at=floor(helper);
        var level=helper.getLevel();
        var owner=helper.makeMockServerPlayerInLevel();
        owner.setGameMode(GameType.SURVIVAL);
        owner.snapTo(at.add(2,0,0));
        owner.setOnGround(true);
        owner.setShiftKeyDown(true);
        owner.setItemInHand(OFF_HAND,new ItemStack(Items.COOKED_CHICKEN,2));
        var hog=add(helper,at);
        hog.tame(owner);
        hog.setOrderedToSit(true);
        hog.setInSittingPose(true);
        hog.setYRot(0);
        var cub=BrownBearContent.BLACK_BEAR.create(level,EntitySpawnReason.COMMAND);
        cub.setBaby(true);
        cub.snapTo(at.add(-1,0,0));
        helper.assertTrue(Hedgehog.threat(cub,hog),"unknown bear");
        cub.tame(owner);
        helper.assertTrue(level.addFreshEntity(cub)&&!Hedgehog.threat(cub,hog),"calm familiar cub");
        var roll=(Hedgehog.RollGoal)hog.goalOf(Hedgehog.RollGoal.class);
        hog.getRandom().setSeed(28);
        hog.struck();
        roll.start();
        helper.assertTrue(roll.held()>Hedgehog.HOLD_MIN+20,"long defensive hold");
        for(int t=1;t<=Hedgehog.HOLD_MIN+14;t++) {
            roll.tick();
            hog.tickOwn();
            if(t<Hedgehog.HOLD_MIN) helper.assertFalse(roll.peeking(),"wait out minimum hold");
        }
        helper.assertTrue(roll.peeking()&&hog.ball()==Hedgehog.PEEK&&hog.getYRot()<-60,"looks toward owner");
        helper.assertTrue(hog.isOrderedToSit()&&hog.position().equals(at)&&owner.getOffhandItem().getCount()==2,
                "no movement, order change or food cost");
        cub.setAggressive(true);
        for(int i=0;i<Hedgehog.ROLL_LOOK_EVERY;i++) roll.tick();
        helper.assertTrue(!roll.peeking()&&hog.ballTarget()==1,"combat interrupts the greeting");
        roll.stop();
        cub.discard();
        hog.discard();
        helper.succeed();
    }

    @GameTest
    public void unresolvedSavedLeadProtectsOwnershipAndStay(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=floor(helper);
        var keeper=helper.makeMockServerPlayerInLevel();
        keeper.setGameMode(GameType.SURVIVAL);
        keeper.snapTo(at);
        var guest=player(helper,at);
        for(var type:List.of(FaunaTwoContent.HEDGEHOG,BrownBearContent.BROWN_BEAR,BrownBearContent.BLACK_BEAR))
            for(boolean waiting:new boolean[]{true,false}) {
                var original=type.create(level,EntitySpawnReason.COMMAND);
                original.snapTo(at.add(1,0,0));
                original.setBaby(true);
                if(waiting) {
                    original.tame(keeper);
                    original.setOrderedToSit(true);
                    original.setInSittingPose(true);
                }
                original.setLeashedTo(keeper,false);
                var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
                original.saveWithoutId(out);
                var pet=type.create(level,EntitySpawnReason.LOAD);
                pet.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult()));
                pet.setOnGround(true);
                var lead=pet.getLeashData();
                helper.assertTrue(lead!=null&&!pet.isLeashed()&&pet.getUUID().equals(original.getUUID()),"lead awaits holder");
                guest.setItemInHand(OFF_HAND,new ItemStack(Items.LEAD,2));
                helper.assertFalse(guest.interactOn(pet,OFF_HAND,Vec3.ZERO).consumesAction()
                        ||guest.getOffhandItem().getCount()!=2||pet.isLeashed(),"do not replace a saved lead");
                if(waiting) {
                    keeper.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                    keeper.setItemInHand(OFF_HAND,ItemStack.EMPTY);
                    helper.assertFalse(keeper.interactOn(pet,MAIN_HAND,Vec3.ZERO).consumesAction(),"no pickup or wake");
                    if(pet instanceof Hedgehog hog) {
                        keeper.setShiftKeyDown(true);
                        keeper.setItemInHand(OFF_HAND,new ItemStack(Items.STICK));
                        helper.assertFalse(use(hog,keeper,OFF_HAND),"no follow order while tethered");
                        keeper.setShiftKeyDown(false);
                    }
                    helper.assertTrue(pet.isOwnedBy(keeper)&&pet.isOrderedToSit()&&pet.isInSittingPose()
                            &&!pet.noPhysics&&pet.getLeashData()==lead,"preserve waiting pet");
                } else {
                    guest.setItemInHand(OFF_HAND,new ItemStack(pet instanceof Hedgehog?Items.COOKED_CHICKEN:Items.SALMON,2));
                    helper.assertFalse(guest.interactOn(pet,OFF_HAND,Vec3.ZERO).consumesAction()
                            ||pet.isTame()||guest.getOffhandItem().getCount()!=2,"do not claim before lead recovery");
                    pet.setLeashedTo(keeper,false);
                    helper.assertTrue(pet.getLeashHolder()==keeper,"original holder can return");
                    keeper.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                    keeper.interactOn(pet,MAIN_HAND,Vec3.ZERO);
                    helper.assertTrue(!pet.mayBeLeashed()&&guest.interactOn(pet,OFF_HAND,Vec3.ZERO).consumesAction()
                            &&pet.isOwnedBy(guest)&&guest.getOffhandItem().getCount()==1,"normal taming after release");
                }
            }
        helper.succeed();
    }

    @GameTest
    public void stickOrderSurvivesReloadUntilOwnerResumesOrPicksUp(GameTestHelper helper) {
        var at=floor(helper);
        var level=helper.getLevel();
        var owner=helper.makeMockServerPlayerInLevel();
        owner.setGameMode(GameType.SURVIVAL);
        owner.snapTo(at);
        owner.setOnGround(true);
        var guest=player(helper,at);
        var hog=add(helper,at.add(1,0,0));
        hog.tame(owner);
        owner.setShiftKeyDown(true);
        owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        owner.setItemInHand(OFF_HAND,new ItemStack(Items.STICK,3));
        helper.assertTrue(!use(hog,owner,MAIN_HAND)&&use(hog,owner,OFF_HAND)&&hog.isOrderedToSit()
                &&hog.isInSittingPose()&&!hog.onShoulder()&&owner.getOffhandItem().getCount()==3,"offhand stay costs nothing");
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        helper.assertTrue(hog.save(out),"waiting pet saves");
        hog.discard();
        var restored=FaunaTwoContent.HEDGEHOG.create(level,EntitySpawnReason.LOAD);
        restored.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult()));
        helper.assertTrue(level.addFreshEntity(restored)&&restored.isOwnedBy(owner)&&restored.isOrderedToSit()
                &&restored.isInSittingPose()&&!restored.onShoulder(),"ground order and owner survive reload");
        guest.setShiftKeyDown(true);
        guest.setItemInHand(MAIN_HAND,new ItemStack(Items.STICK));
        helper.assertFalse(use(restored,guest,MAIN_HAND)||!restored.isOrderedToSit(),"guest cannot recall");
        helper.assertTrue(use(restored,owner,OFF_HAND)&&!restored.isOrderedToSit()&&!restored.isInSittingPose(),"follow");
        restored.setOnGround(true);
        owner.setItemInHand(OFF_HAND,ItemStack.EMPTY);
        owner.setItemInHand(MAIN_HAND,new ItemStack(Items.STICK));
        helper.assertTrue(use(restored,owner,MAIN_HAND)&&restored.isOrderedToSit(),"main hand stay");
        owner.setShiftKeyDown(false);
        owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        owner.setItemInHand(OFF_HAND,new ItemStack(Items.COOKED_CHICKEN));
        helper.assertTrue(!use(restored,owner,MAIN_HAND)&&restored.isOrderedToSit()
                &&restored.isInSittingPose()&&!restored.onShoulder(),"blocked pickup preserves the stay order");
        owner.setItemInHand(OFF_HAND,ItemStack.EMPTY);
        helper.assertTrue(use(restored,owner,MAIN_HAND)&&restored.onShoulder()&&restored.isOrderedToSit()
                &&!restored.isInSittingPose(),"only the shoulder keeps a carried hedgehog stationary");
        owner.setShiftKeyDown(true);
        restored.aiStep();
        checkLanding(helper,restored,at.y);
        helper.assertFalse(restored.isInSittingPose(),"no ground stay pose after a successful pickup and release");
        restored.discard();
        helper.succeed();
    }

    @GameTest
    public void floodedHedgehogUncurlsWithoutLosingStay(GameTestHelper helper) {
        var at=floor(helper);
        var owner=player(helper,at.add(1,0,0));
        var hog=add(helper,at);
        hog.tame(owner);
        owner.setShiftKeyDown(true);
        owner.setItemInHand(MAIN_HAND,new ItemStack(Items.STICK));
        helper.assertTrue(use(hog,owner,MAIN_HAND)&&hog.isOrderedToSit(),"stay on dry ground");

        var goals=hog.getGoalSelector();
        hog.struck();
        goals.tick();
        for(int i=0;i<Hedgehog.CLOSE_TICKS;i++) hog.tickOwn();
        helper.assertTrue(hog.rolled()&&hog.ball()==1,"waiting pet defends itself");

        var cell=hog.blockPosition();
        helper.assertTrue(helper.getLevel().setBlockAndUpdate(cell,Blocks.WATER.defaultBlockState()),"set water at the hedgehog");
        hog.baseTick();
        goals.tick();
        helper.assertTrue(hog.isInWater()&&!hog.rolled()&&goals.getAvailableGoals().stream()
                .anyMatch(w->w.isRunning()&&w.getGoal() instanceof FloatGoal),"swim before finishing the curl");
        for(int i=0;i<Hedgehog.OPEN_TICKS;i++) hog.tickOwn();
        helper.assertTrue(hog.ball()==0&&hog.isOrderedToSit(),"opens without cancelling stay");

        helper.assertTrue(helper.getLevel().setBlockAndUpdate(cell,Blocks.AIR.defaultBlockState()),"set air at the hedgehog");
        hog.baseTick();
        hog.struck();
        goals.tick();
        helper.assertTrue(!hog.isInWater()&&hog.rolled()&&hog.isOrderedToSit(),"dry defense resumes");
        helper.succeed();
    }

    @GameTest
    public void delayedPickupKeepsTheGroundOrder(GameTestHelper helper) {
        var at=floor(helper);
        var owner=helper.makeMockPlayer(GameType.CREATIVE);
        owner.snapTo(at.add(-1,0,0),0,0);
        var hog=add(helper,at);
        hog.tame(owner);
        owner.setShiftKeyDown(true);
        owner.setItemInHand(MAIN_HAND,new ItemStack(Items.STICK));
        helper.assertTrue(use(hog,owner,MAIN_HAND)&&hog.isOrderedToSit(),"owner ordered stay");
        owner.setShiftKeyDown(false);
        owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        owner.snapTo(at.add(-8.0625,0,0),0,0);
        // The server allows three blocks of latency beyond creative reach, measured to the box.
        helper.assertTrue(hog.getBoundingBox().distanceToSqr(owner.getEyePosition())<64
                &&hog.distanceToSqr(owner)>64,"click can arrive outside carry range");
        helper.assertTrue(!use(hog,owner,MAIN_HAND)&&hog.isOrderedToSit()&&hog.isInSittingPose()
                &&!hog.onShoulder()&&!hog.noPhysics&&hog.position().equals(at),"failed pickup leaves the order intact");
        owner.snapTo(at.add(-8,0,0),0,0);
        helper.assertTrue(use(hog,owner,MAIN_HAND)&&hog.onShoulder()&&!hog.isInSittingPose(),"eight blocks still works");
        hog.discard();
        helper.succeed();
    }

    @GameTest
    public void pickupHintsRespectOwnershipAndOffhandCare(GameTestHelper helper) {
        var at=floor(helper);
        var owner=player(helper,at);
        var guest=player(helper,at);
        var hog=add(helper,at.add(1,0,0));
        hog.tame(owner);
        hog.setHealth(hog.getMaxHealth());
        owner.setShiftKeyDown(true);
        guest.setShiftKeyDown(true);
        helper.assertTrue(hog.pickupStatus(guest).hint()==null,"no instructions for a stranger");
        helper.assertTrue(hog.pickupStatus(owner)==Pickup.CROUCHING&&Pickup.CROUCHING.hint()!=null
                &&!use(hog,owner,MAIN_HAND)&&!hog.onShoulder(),"crouching owner needs to stand up");
        owner.setShiftKeyDown(false);
        owner.setItemInHand(OFF_HAND,new ItemStack(Items.COOKED_CHICKEN,2));
        helper.assertTrue(hog.pickupStatus(owner)==Pickup.FOOD&&!use(hog,owner,MAIN_HAND)
                &&owner.getOffhandItem().getCount()==2,"full health explains the blocked hand without spending food");
        hog.setHealth(hog.getMaxHealth()-2);
        helper.assertTrue(hog.pickupStatus(owner).hint()==null&&!use(hog,owner,MAIN_HAND)
                &&use(hog,owner,OFF_HAND)&&owner.getOffhandItem().getCount()==1,"offhand healing takes priority");
        owner.setItemInHand(OFF_HAND,ItemStack.EMPTY);
        helper.assertTrue(hog.pickupStatus(owner)==Pickup.READY&&use(hog,owner,MAIN_HAND)&&hog.onShoulder(),
                "owner can immediately follow the hint");
        hog.discard();
        helper.succeed();
    }

    @GameTest
    public void bedSettlesBothShouldersInEitherReleaseOrder(GameTestHelper helper) {
        var at=floor(helper);
        var owner=helper.makeMockServerPlayerInLevel();
        owner.setGameMode(GameType.SURVIVAL);
        owner.snapTo(at,0,0);
        owner.setOnGround(true);
        for(var hand:InteractionHand.values()) for(boolean first:new boolean[]{true,false}) {
            owner.setShiftKeyDown(false);
            owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            owner.setItemInHand(OFF_HAND,ItemStack.EMPTY);
            var hog=add(helper,at.add(1,0,0));
            hog.setBaby(first);
            hog.tame(owner);
            helper.assertTrue(use(hog,owner,MAIN_HAND)&&hog.onShoulder(),"hedgehog rides on the right");
            var type=first?BrownBearContent.BROWN_BEAR:BrownBearContent.BLACK_BEAR;
            var cub=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
            cub.snapTo(at.add(-1,0,0));
            cub.setBaby(true);
            cub.tame(owner);
            helper.assertTrue(helper.getLevel().addFreshEntity(cub)&&cub.interact(owner,MAIN_HAND,Vec3.ZERO).consumesAction()
                    &&cub.onShoulder()&&hog.onShoulder(),"cub joins on the left");
            var bed=hand==MAIN_HAND?Items.BED.blue():Items.STRAW_BED;
            owner.setItemInHand(hand,new ItemStack(bed));
            owner.setShiftKeyDown(true);
            if(first) hog.aiStep();
            cub.aiStep();
            if(!first) hog.aiStep();
            helper.assertTrue(!hog.onShoulder()&&hog.isOrderedToSit()&&hog.isInSittingPose()
                    &&!cub.onShoulder()&&cub.isOrderedToSit()&&cub.asleep(),"both pets stay");
            helper.assertTrue(!hog.getBoundingBox().intersects(cub.getBoundingBox())
                    &&!hog.getBoundingBox().intersects(owner.getBoundingBox()),"each has room to rest");
            helper.assertTrue(owner.getItemInHand(hand).is(bed)&&owner.getItemInHand(hand).getCount()==1,"bed kept");
            owner.setItemInHand(hand,new ItemStack(Items.STICK));
            helper.assertTrue(use(hog,owner,hand)&&!hog.isOrderedToSit()&&cub.isOrderedToSit(),"recall only the hedgehog");
            hog.discard();
            cub.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void keeperCanAimABedReleaseAtShelteredLitter(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=floor(helper);
        var spot=BlockPos.containing(at).south(2);
        var target=Vec3.atBottomCenterOf(spot);
        var owner=player(helper,at);
        for(var mode:List.of("adult","young","empty","thin","exposed","occupied","wall","magma","away")) {
            var hand=mode.equals("young")?OFF_HAND:MAIN_HAND;
            var bed=new ItemStack(hand==OFF_HAND?Items.STRAW_BED:Items.BED.blue());
            owner.setShiftKeyDown(false);
            owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            owner.setItemInHand(OFF_HAND,ItemStack.EMPTY);
            owner.snapTo(at,0,0);
            owner.setOnGround(true);
            var hog=add(helper,at.add(1,0,0));
            hog.setBaby(mode.equals("young"));
            hog.tame(owner);
            helper.assertTrue(use(hog,owner,MAIN_HAND)&&hog.onShoulder(),"pickup "+mode);
            var litter=Blocks.LEAF_LITTER.defaultBlockState().setValue(BlockStateProperties.SEGMENT_AMOUNT,
                    mode.equals("thin")?2:3);
            level.setBlockAndUpdate(spot.below(),(mode.equals("magma")?Blocks.MAGMA_BLOCK:Blocks.STONE).defaultBlockState());
            level.setBlockAndUpdate(spot.above(2),(mode.equals("exposed")?Blocks.AIR:Blocks.OAK_LEAVES).defaultBlockState());
            level.setBlockAndUpdate(spot.north(),(mode.equals("wall")?Blocks.GLASS:Blocks.AIR).defaultBlockState());
            level.setBlockAndUpdate(spot,litter);
            var other=mode.equals("occupied")?add(helper,target):null;
            boolean settle=!mode.equals("empty");
            if(settle) owner.setItemInHand(hand,bed);
            owner.setShiftKeyDown(true);
            owner.setYHeadRot(0);
            owner.setXRot(mode.equals("away")?0:(float)Math.toDegrees(Math.atan2(owner.getEyeY()-at.y-.04,2)));
            boolean selected=mode.equals("adult")||mode.equals("young");
            if(selected) helper.assertTrue(owner.pick(3,1,false) instanceof net.minecraft.world.phys.BlockHitResult hit
                    &&(hit.getBlockPos().equals(spot)||hit.getBlockPos().equals(spot.below())),"look at the nest");
            hog.aiStep();
            helper.assertTrue(!hog.onShoulder()&&hog.isOwnedBy(owner)&&hog.isAlive()
                    &&(hog.position().equals(target)==selected),"only the aimed safe nest "+mode);
            helper.assertTrue(hog.isInSittingPose()==settle&&hog.isOrderedToSit()==settle,
                    "usual bed and empty hand orders "+mode);
            helper.assertTrue(level.getBlockState(spot)==litter&&(!settle||owner.getItemInHand(hand)==bed)
                    &&bed.getCount()==1,"keep bed and litter "+mode);
            if(other!=null) other.discard();
            hog.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void aimedBeddingAlsoRequiresClearanceAndStableSupport(GameTestHelper helper) {
        var level=helper.getLevel();
        var origin=helper.absolutePos(new BlockPos(3,5,3));
        var at=Vec3.atBottomCenterOf(origin);
        var spot=origin.south(2);
        var target=Vec3.atBottomCenterOf(spot);
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)
            level.setBlockAndUpdate(origin.offset(x,-1,z),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(spot.above(2),Blocks.OAK_LEAVES.defaultBlockState());
        var owner=player(helper,at);
        for(String mode:List.of("boat","drop","backed")) {
            owner.setShiftKeyDown(false);
            owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            owner.snapTo(at,0,0);
            owner.setOnGround(true);
            var hog=carry(helper,owner);
            var boat=mode.equals("boat")?EntityTypes.OAK_BOAT.create(level,EntitySpawnReason.COMMAND):null;
            if(boat!=null) {
                // Leave the centre in view while the gunwale overlaps one side of the pet.
                boat.snapTo(target.add(boat.getBbWidth()*.5+.1,0,0));
                helper.assertTrue(level.addFreshEntity(boat),"parked boat");
            } else {
                for(int i=2;i<=4;i++)level.setBlockAndUpdate(spot.below(i),
                        (mode.equals("drop")?Blocks.AIR:Blocks.STONE).defaultBlockState());
                level.setBlockAndUpdate(spot.below(),Blocks.BRITTLE_ICE.defaultBlockState());
            }
            var litter=Blocks.LEAF_LITTER.defaultBlockState().setValue(BlockStateProperties.SEGMENT_AMOUNT,3);
            level.setBlockAndUpdate(spot,litter);
            owner.setItemInHand(MAIN_HAND,new ItemStack(Items.STRAW_BED));
            owner.setShiftKeyDown(true);
            owner.setYHeadRot(0);
            owner.setXRot((float)Math.toDegrees(Math.atan2(owner.getEyeY()-at.y-.04,2)));
            boolean stable=mode.equals("backed")||mode.equals("drop")
                    &&!level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING);
            hog.aiStep();
            helper.assertTrue(hog.position().equals(target)==stable&&level.noEntityCollision(hog,hog.getBoundingBox()),
                    "safe bed placement "+mode);
            helper.assertTrue(!hog.onShoulder()&&hog.isOwnedBy(owner)&&hog.isOrderedToSit()
                    &&level.getBlockState(spot)==litter&&owner.getMainHandItem().is(Items.STRAW_BED),"keep order and bed "+mode);
            if(boat!=null)boat.discard();
            hog.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void crouchingInMidairWithABedDoesNotOrderStay(GameTestHelper helper) {
        var at=floor(helper);
        var owner=player(helper,at);
        var hog=carry(helper,owner);
        owner.setItemInHand(OFF_HAND,new ItemStack(Items.STRAW_BED));
        owner.setShiftKeyDown(true);
        owner.setOnGround(false);
        hog.aiStep();
        checkLanding(helper,hog,at.y);
        helper.succeed();
    }

    @GameTest
    public void rightShoulderFollowsTurnsAndCrouchReleases(GameTestHelper helper) {
        var at=floor(helper);
        var owner=player(helper,at);
        var hog=carry(helper,owner);
        helper.assertTrue(hog.getX()<at.x&&hog.getY()>at.y+1,"right shoulder when facing south");
        owner.snapTo(at.add(0,0,1));
        owner.yBodyRot=90;
        hog.aiStep();
        helper.assertTrue(hog.position().distanceTo(Hedgehog.shoulderOf(owner,1))<.001,"follows turning owner");
        var second=add(helper,at.add(-1,0,1));
        second.tame(owner);
        owner.snapTo(at.add(0,0,-4)); // The first pet has not ticked since the wearer moved five blocks.
        second.snapTo(owner.position().add(1,0,0));
        helper.assertTrue(second.pickupStatus(owner)==Pickup.OCCUPIED,"owner is told to free the right shoulder");
        helper.assertFalse(use(second,owner,MAIN_HAND)||second.onShoulder(),"only one pet on the right shoulder");
        owner.snapTo(at);
        helper.assertTrue(hog.onShoulder(),"original pet stays in place");
        second.discard();
        owner.setShiftKeyDown(true);
        hog.aiStep();
        checkLanding(helper,hog,at.y);
        hog.discard();
        helper.succeed();
    }

    @GameTest
    public void tameShoulderPetsAvoidFreezingDriftsOnRelease(GameTestHelper helper) {
        var at=floor(helper);
        var owner=player(helper,at);
        var first=owner.blockPosition().east();
        var level=helper.getLevel();
        for(int depth:new int[]{4,5}) {
            var hog=carry(helper,owner);
            var drift=WorldgenContent.POWDER_SNOW_LAYER.defaultBlockState().setValue(PowderSnowLayerBlock.LAYERS,depth);
            level.setBlock(first,drift,18);
            owner.setShiftKeyDown(true);
            hog.aiStep();
            checkLanding(helper,hog,at.y);
            helper.assertTrue(hog.blockPosition().equals(first)==(depth==4),"hedgehog release at depth "+depth);
            hog.discard();
            owner.setShiftKeyDown(false);
            level.setBlock(first,Blocks.AIR.defaultBlockState(),18);

            var glider=GliderContent.SUGAR_GLIDER.create(level,EntitySpawnReason.COMMAND);
            glider.snapTo(at.add(1,0,0));
            glider.tame(owner);
            helper.assertTrue(level.addFreshEntity(glider),"glider added");
            var goal=glider.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                    .filter(RideShoulderGoal.class::isInstance).findFirst().orElseThrow();
            helper.assertTrue(goal.canUse(),"glider can approach owner");
            goal.start();
            goal.tick();
            helper.assertTrue(glider.onShoulder(),"glider boarded");
            level.setBlock(first,drift,18);
            owner.setShiftKeyDown(true);
            glider.aiStep();
            helper.assertTrue(!glider.onShoulder()&&!glider.noPhysics&&glider.isOwnedBy(owner)
                    &&glider.blockPosition().equals(first)==(depth==4)
                    &&level.getBlockState(glider.blockPosition().below()).is(Blocks.STONE),"glider release at depth "+depth);
            glider.discard();
            owner.setShiftKeyDown(false);
            level.setBlock(first,Blocks.AIR.defaultBlockState(),18);
        }
        helper.succeed();
    }

    @GameTest
    public void avoidMagmaEvenWhenItIsTheNearestFloor(GameTestHelper helper) {
        var at=floor(helper);
        var owner=player(helper,at);
        var hog=carry(helper,owner);
        var center=new BlockPos(3,3,3);
        for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {
            if((x!=0||z!=0)&&(x!=1||z!=-1)) helper.setBlock(center.offset(x,-1,z),Blocks.MAGMA_BLOCK);
        }
        owner.setShiftKeyDown(true);
        hog.aiStep();
        checkLanding(helper,hog,at.y);
        helper.assertTrue(hog.blockPosition().equals(helper.absolutePos(center.offset(1,0,-1))),"chose clear stone beside owner");
        hog.discard();
        helper.succeed();
    }

    @GameTest
    public void carriedSaveRestoresOneGroundedPet(GameTestHelper helper) {
        var at=floor(helper);
        var level=helper.getLevel();
        var owner=player(helper,at);
        var hog=carry(helper,owner);
        var id=hog.getUUID();
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        helper.assertTrue(hog.shouldBeSaved()&&hog.save(out),"carried pet saves independently");
        var data=out.buildResult();
        hog.discard();
        helper.assertTrue(level.getEntity(id)==null,"departing entity released its UUID");
        var restored=FaunaTwoContent.HEDGEHOG.create(level,EntitySpawnReason.LOAD);
        restored.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
        helper.assertTrue(restored.getUUID().equals(id)&&restored.isTame()&&restored.getOwnerReference().matches(owner),
                "save retains identity and owner");
        helper.assertTrue(level.addFreshEntity(restored),"reloaded entity added");
        restored.tick();
        checkLanding(helper,restored,at.y);
        var nearby=level.getEntitiesOfClass(Hedgehog.class,owner.getBoundingBox().inflate(3),
                pet->pet.isAlive()&&pet.getOwnerReference()!=null&&pet.getOwnerReference().matches(owner));
        helper.assertTrue(level.getEntity(id)==restored&&nearby.size()==1&&nearby.getFirst()==restored,"one live pet after reload");
        restored.discard();
        helper.succeed();
    }

    @GameTest
    public void lostCarrierPrefersOpenFloorToSealedPocket(GameTestHelper helper) {
        var at=floor(helper);
        var level=helper.getLevel();
        var pocket=BlockPos.containing(at).east(2).above();
        for(var side:net.minecraft.core.Direction.values())
            level.setBlockAndUpdate(pocket.relative(side),Blocks.STONE.defaultBlockState());
        var owner=player(helper,at);
        var hog=add(helper,at.add(0,0,1));
        hog.tame(owner);
        helper.assertTrue(use(hog,owner,MAIN_HAND)&&hog.onShoulder(),"boards beside the wall");
        var id=hog.getUUID();
        owner.discard();
        hog.aiStep();
        helper.assertFalse(hog.blockPosition().equals(pocket),"release avoids sealed pocket");
        checkLanding(helper,hog,at.y);
        helper.assertTrue(level.getEntity(id)==hog&&hog.getOwnerReference().matches(owner),"same pet and owner");
        hog.discard();
        helper.succeed();
    }

    @GameTest
    public void ownerRemovalAndDeathReleaseTheSamePet(GameTestHelper helper) {
        var at=floor(helper);
        for(boolean death:new boolean[]{false,true}) {
            var owner=player(helper,at);
            var hog=carry(helper,owner);
            var id=hog.getUUID();
            if(death) owner.setHealth(0);
            else owner.discard(); // Simulate the owner leaving the level without a network connection.
            hog.aiStep();
            checkLanding(helper,hog,at.y);
            helper.assertTrue(helper.getLevel().getEntity(id)==hog&&hog.getOwnerReference().matches(owner),
                    "same pet and owner after "+(death?"death":"disconnect"));
            hog.discard();
        }
        helper.succeed();
    }

    @GameTest(maxTicks=Hedgehog.SCAN_EVERY+5)
    public void aBoatInterruptsTheLastBite(GameTestHelper helper) {lastBite(helper,"boat");}

    @GameTest(maxTicks=Hedgehog.SCAN_EVERY+5)
    public void aDefensiveCurlInterruptsTheLastBite(GameTestHelper helper) {lastBite(helper,"curl");}

    @GameTest(maxTicks=Hedgehog.SCAN_EVERY+5)
    public void sittingInterruptsTheLastBite(GameTestHelper helper) {lastBite(helper,"sit");}

    @GameTest(maxTicks=Hedgehog.SCAN_EVERY+5)
    public void twoPlayersAndAPetCannotShareOneWorm(GameTestHelper helper) {lastBite(helper,"pickup");}

    @GameTest(maxTicks=Hedgehog.SCAN_EVERY+5)
    public void uninterruptedBiteFeedsThePetOnce(GameTestHelper helper) {lastBite(helper,"eat");}

    @GameTest(maxTicks=Hedgehog.SCAN_EVERY+5)
    public void anOwnersSnackSparesTheWormOnTheFinalChew(GameTestHelper helper) {lastBite(helper,"feed");}

    @GameTest
    public void waitingInLeafBeddingGreetsOnlyTheReturningOwner(GameTestHelper helper) {
        var at=floor(helper);
        var bed=new BlockPos(3,3,3);
        var owner=helper.makeMockServerPlayerInLevel();
        owner.setGameMode(GameType.SURVIVAL);
        owner.snapTo(at.add(2,0,0));
        var hog=add(helper,at);
        var nap=hog.goalOf(Hedgehog.NestNapGoal.class);
        long clock=helper.getLevel().getDefaultClockTime();
        try {
            helper.setTime(6000);
            helper.setBlock(bed.above(2),Blocks.OAK_LEAVES);
            helper.setBlock(bed,Blocks.LEAF_LITTER.defaultBlockState().setValue(BlockStateProperties.SEGMENT_AMOUNT,3));
            hog.tame(owner);
            owner.setShiftKeyDown(true);
            owner.setItemInHand(MAIN_HAND,new ItemStack(Items.STICK));
            helper.assertTrue(use(hog,owner,MAIN_HAND)&&hog.isOrderedToSit(),"stay on the leaf bed");
            owner.setShiftKeyDown(false);
            helper.assertFalse(nap.canUse(),"awake with the owner nearby");
            owner.snapTo(at.add(4,0,0));
            hog.tickCount+=20;
            helper.assertTrue(nap.canUse(),"settles when left in shelter");
            nap.start();
            for(int i=0;i<40;i++) {hog.tickCount++;nap.tick();hog.tickOwn();}
            helper.assertTrue(hog.ball()==.87F&&!hog.rolled()&&hog.shouldBeSaved(),"soft curl, never a defensive roll");
            helper.setBlock(bed.east(),Blocks.STONE);
            helper.setBlock(bed.east().above(),Blocks.STONE);
            owner.snapTo(at.add(2,0,0));
            for(int i=0;i<10;i++) {hog.tickCount++;nap.tick();hog.tickOwn();}
            helper.assertTrue(hog.ball()==.87F,"no greeting through a wall");
            helper.setBlock(bed.east(),Blocks.AIR);
            helper.setBlock(bed.east().above(),Blocks.AIR);
            int dips=0;
            for(int i=0;i<42;i++) {
                float before=hog.snout();
                hog.tickCount++;
                nap.tick();
                hog.tickOwn();
                if(before<.7F&&hog.snout()>=.7F) dips++;
            }
            helper.assertTrue(dips==2&&hog.ball()==0&&hog.isOrderedToSit()&&hog.position().equals(at)
                    &&hog.isOwnedBy(owner)&&owner.getMainHandItem().getCount()==1,"two sniffs without leaving or spending the stick");
        } finally {
            nap.stop();
            hog.discard();
            helper.setTime(clock);
        }
        helper.succeed();
    }

    @GameTest
    public void handFeedingKeepsStayAndYieldsToDefense(GameTestHelper helper) {
        var at=floor(helper);
        var owner=player(helper,at);
        var hog=add(helper,at.add(1,0,0));
        hog.tame(owner);
        hog.setOrderedToSit(true);
        hog.setInSittingPose(true);
        hog.setHealth(hog.getMaxHealth()-4);
        owner.setItemInHand(MAIN_HAND,new ItemStack(SmallFaunaContent.EARTHWORM_ITEM,2));
        helper.assertTrue(use(hog,owner,MAIN_HAND)&&hog.eating(),"waiting pet accepts a snack");
        int nods=0;
        boolean down=false;
        for(int tick=0;tick<Hedgehog.CHEW_NODS*Hedgehog.NOD_TICKS+8;tick++) {
            hog.tickOwn();
            if(!down&&hog.snout()>.67F) nods++;
            down=hog.snout()>.67F;
        }
        helper.assertTrue(nods==Hedgehog.CHEW_NODS&&!hog.eating()&&hog.snout()==.35F,"three nods then rest");
        helper.assertTrue(use(hog,owner,MAIN_HAND)&&owner.getMainHandItem().isEmpty(),"one item per snack");
        hog.setWithdrawn(true);
        hog.tickOwn();
        helper.assertTrue(hog.rolled()&&!hog.eating()&&hog.isOrderedToSit()&&hog.isInSittingPose(),
                "defense interrupts the nods without losing stay");
        hog.discard();
        helper.succeed();
    }

    private void lastBite(GameTestHelper helper,String event) {
        var level=helper.getLevel();
        var at=floor(helper);
        var owner=player(helper,at);
        var hog=add(helper,at);
        hog.tame(owner);
        hog.setNoAi(true);
        hog.setHealth(hog.getMaxHealth()-(event.equals("feed")?4:2));
        var goal=(Hedgehog.SnuffleGoal)hog.goalOf(Hedgehog.SnuffleGoal.class);
        helper.assertFalse(goal.canUse(),"staggered first search");
        helper.runAfterDelay(Hedgehog.SCAN_EVERY+1,()->{
            var worm=SmallFaunaContent.EARTHWORM.create(level,EntitySpawnReason.COMMAND);
            worm.snapTo(hog.position().add(.3,0,0));
            helper.assertTrue(level.addFreshEntity(worm)&&goal.canUse()&&goal.prey()==worm,"pet found live worm");
            goal.start();
            for(int i=0;i<Hedgehog.CHEW_NODS*Hedgehog.NOD_TICKS;i++) goal.tick();
            helper.assertTrue(worm.isAlive()&&goal.canContinueToUse(),"one chew left");
            var health=hog.getHealth();
            if(event.equals("boat")) {
                var boat=EntityTypes.OAK_BOAT.create(level,EntitySpawnReason.COMMAND);
                boat.snapTo(hog.position());
                helper.assertTrue(hog.startRiding(boat),"pet boarded");
            } else if(event.equals("curl")) hog.setWithdrawn(true);
            else if(event.equals("sit")) hog.setOrderedToSit(true);
            else if(event.equals("feed")) {
                var other=player(helper,at);
                other.setItemInHand(MAIN_HAND,new ItemStack(Items.COOKED_CHICKEN));
                helper.assertTrue(!use(hog,other,MAIN_HAND)&&goal.prey()==worm,"stranger cannot cancel hunt");
                owner.setItemInHand(OFF_HAND,new ItemStack(Items.COOKED_CHICKEN));
                helper.assertTrue(use(hog,owner,OFF_HAND)&&owner.getOffhandItem().isEmpty(),"one owner snack");
                helper.assertTrue(goal.prey()==null&&!goal.canContinueToUse()
                        &&Spots.Claims.of(level).holders(worm.blockPosition(),Hedgehog.CLAIM_PREY,null,level.getGameTime())==0,
                        "worm available immediately");
            } else if(event.equals("pickup")) {
                var other=player(helper,at);
                helper.assertTrue(worm.interact(owner,MAIN_HAND,Vec3.ZERO).consumesAction(),"player picked up worm");
                helper.assertFalse(worm.interact(other,MAIN_HAND,Vec3.ZERO).consumesAction(),"second player too late");
                helper.assertTrue(owner.getInventory().countItem(SmallFaunaContent.EARTHWORM_ITEM)==1
                        &&other.getInventory().countItem(SmallFaunaContent.EARTHWORM_ITEM)==0,"exactly one worm");
            }
            goal.tick(); // The selector may skip canContinueToUse on this tick.
            goal.stop();
            boolean ate=event.equals("eat");
            int heal=ate?1:event.equals("feed")?2:0;
            helper.assertTrue(worm.isAlive()==(!ate&&!event.equals("pickup"))&&hog.getHealth()==health+heal,
                    "at most one meal, event "+event);
            if(worm.isAlive()) worm.discard();
            hog.discard();
            helper.succeed();
        });
    }

    @GameTest(maxTicks=Hedgehog.SCAN_EVERY+5)
    public void rodPrioritizesVisibleBaitOverHiddenWormAndCloserSnail(GameTestHelper helper) {
        baitChoice(helper,true);
    }

    @GameTest(maxTicks=Hedgehog.SCAN_EVERY+5)
    public void withoutRodPetStillChoosesNearestMeal(GameTestHelper helper) {
        baitChoice(helper,false);
    }

    private void baitChoice(GameTestHelper helper,boolean fishing) {
        var level=helper.getLevel();
        var at=floor(helper);
        var owner=player(helper,at.add(0,0,-2));
        var hog=add(helper,at);
        hog.tame(owner);
        hog.setNoAi(true);
        if(fishing) owner.setItemInHand(OFF_HAND,new ItemStack(Items.FISHING_ROD));
        var goal=(Hedgehog.SnuffleGoal)hog.goalOf(Hedgehog.SnuffleGoal.class);
        helper.assertFalse(goal.canUse(),"staggered search");
        helper.runAfterDelay(Hedgehog.SCAN_EVERY+1,()->{
            var wall=BlockPos.containing(at).north();
            level.setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
            var snail=SnailContent.GARDEN_SNAIL.create(level,EntitySpawnReason.COMMAND);
            var hidden=SmallFaunaContent.EARTHWORM.create(level,EntitySpawnReason.COMMAND);
            var visible=SmallFaunaContent.EARTHWORM.create(level,EntitySpawnReason.COMMAND);
            snail.snapTo(at.add(.28,0,0));
            hidden.snapTo(at.add(.75,0,0));
            visible.snapTo(at.add(-1.6,0,0));
            try {
                helper.assertTrue(level.addFreshEntity(snail)&&level.addFreshEntity(hidden)&&level.addFreshEntity(visible),"mixed prey");
                helper.assertTrue(hog.hasLineOfSight(hidden)&&!owner.hasLineOfSight(hidden)
                        &&hog.hasLineOfSight(visible)&&owner.hasLineOfSight(visible),"only the owner has an obstructed view");
                helper.assertTrue(goal.canUse()&&goal.prey()==(fishing?visible:snail)&&goal.scans()==1,"one search");
                var claims=Spots.Claims.of(level);
                var skipped=fishing?snail.blockPosition():visible.blockPosition();
                helper.assertTrue(claims.holders(skipped,Hedgehog.CLAIM_PREY,null,level.getGameTime())==0
                        &&claims.holders(hidden.blockPosition(),Hedgehog.CLAIM_PREY,null,level.getGameTime())==0,"only the chosen cell reserved");
            } finally {
                goal.stop();
                snail.discard();hidden.discard();visible.discard();hog.discard();
                level.setBlockAndUpdate(wall,Blocks.AIR.defaultBlockState());
            }
            helper.succeed();
        });
    }

    @GameTest(maxTicks=Hedgehog.SCAN_EVERY+5)
    public void onlyTheAnglerCanCollectPointedBaitOnce(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=floor(helper);
        var owner=player(helper,at.add(-1,0,0));
        var guest=player(helper,at.add(0,0,1));
        var hog=add(helper,at);
        hog.tame(owner);
        hog.setNoAi(true);
        var goal=(Hedgehog.SnuffleGoal)hog.goalOf(Hedgehog.SnuffleGoal.class);
        helper.assertFalse(goal.canUse(),"staggered search");
        helper.runAfterDelay(Hedgehog.SCAN_EVERY+1,()->{
            var worm=SmallFaunaContent.EARTHWORM.create(level,EntitySpawnReason.COMMAND);
            worm.snapTo(hog.position().add(.35,0,0));
            hog.setOnGround(true);
            owner.setShiftKeyDown(true);
            guest.setShiftKeyDown(true);
            owner.setItemInHand(OFF_HAND,new ItemStack(Items.FISHING_ROD));
            guest.setItemInHand(MAIN_HAND,new ItemStack(Items.FISHING_ROD));
            helper.assertTrue(level.addFreshEntity(worm)&&goal.canUse()&&goal.prey()==worm,"selected worm");
            goal.start();
            for(int i=0;i<6;i++) goal.tick();
            helper.assertTrue(!use(hog,guest,MAIN_HAND)&&worm.isPickable(),"guest cannot take the marked bait through the pet");
            owner.snapTo(at.add(-2.7,0,0));
            helper.assertTrue(use(hog,owner,OFF_HAND)&&worm.isPickable()&&goal.prey()==worm,"no extended reach");
            owner.snapTo(at.add(-1,0,0));
            helper.assertTrue(!use(hog,owner,MAIN_HAND)&&use(hog,owner,OFF_HAND)&&!hog.onShoulder(),"offhand bait request");
            helper.assertTrue(!worm.isAlive()&&goal.prey()==null&&Spots.Claims.of(level).holders(worm.blockPosition(),
                    Hedgehog.CLAIM_PREY,null,level.getGameTime())==0,"worm removed and claim released immediately");
            use(hog,owner,OFF_HAND);
            helper.assertTrue(owner.getInventory().countItem(SmallFaunaContent.EARTHWORM_ITEM)==1
                    &&guest.getInventory().countItem(SmallFaunaContent.EARTHWORM_ITEM)==0
                    &&owner.getOffhandItem().is(Items.FISHING_ROD)&&owner.getOffhandItem().getDamageValue()==0,"one bait, no rod wear");
            hog.discard();
            helper.succeed();
        });
    }

    @GameTest(maxTicks=Hedgehog.SCAN_EVERY+5)
    public void petPointsOutBaitUntilRodIsLowered(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=floor(helper);
        var owner=player(helper,at.add(-1,0,0));
        var hog=add(helper,at);
        hog.tame(owner);
        hog.setNoAi(true);
        hog.setHealth(hog.getMaxHealth()-2);
        var goal=(Hedgehog.SnuffleGoal)hog.goalOf(Hedgehog.SnuffleGoal.class);
        helper.assertFalse(goal.canUse(),"staggered search");
        helper.runAfterDelay(Hedgehog.SCAN_EVERY+1,()->{
            var worm=SmallFaunaContent.EARTHWORM.create(level,EntitySpawnReason.COMMAND);
            worm.snapTo(hog.position().add(.35,0,0));
            hog.setOnGround(true);
            hog.setDeltaMovement(Vec3.ZERO);
            helper.assertTrue(level.addFreshEntity(worm)&&goal.canUse()&&goal.prey()==worm,"selected live worm");
            float health=hog.getHealth();
            goal.start();
            for(int i=0;i<Hedgehog.CHEW_NODS*Hedgehog.NOD_TICKS;i++) goal.tick();
            helper.assertTrue(hog.eating(),"ordinary meal started");
            owner.setItemInHand(OFF_HAND,new ItemStack(Items.FISHING_ROD));
            for(int i=1;i<=32;i++) {
                goal.tick();
                hog.tickOwn();
                if(i==10||i==32) helper.assertTrue(hog.snout()>.9F,"points to the worm");
                if(i==22) helper.assertTrue(hog.snout()<.1F,"looks back at owner");
            }
            helper.assertTrue(worm.isPickable()&&!hog.eating()&&hog.getHealth()==health,"bait left alive");
            owner.setItemInHand(OFF_HAND,ItemStack.EMPTY);
            goal.tick();
            helper.assertTrue(goal.prey()==null&&!goal.canContinueToUse()&&worm.isPickable(),"putting away rod cancels");
            helper.assertTrue(Spots.Claims.of(level).holders(worm.blockPosition(),Hedgehog.CLAIM_PREY,null,
                    level.getGameTime())==0,"claim released");
            helper.assertTrue(worm.interact(owner,MAIN_HAND,Vec3.ZERO).consumesAction()
                    &&owner.getInventory().countItem(SmallFaunaContent.EARTHWORM_ITEM)==1,"one bait pickup");
            hog.discard();
            helper.succeed();
        });
    }

    @GameTest(maxTicks=Hedgehog.SCAN_EVERY+5)
    public void aClosingShellStopsTheFirstNod(GameTestHelper helper) {snailMeal(helper,"inspect");}

    @GameTest(maxTicks=Hedgehog.SCAN_EVERY+5)
    public void aLastBiteRecoilYieldsToDefense(GameTestHelper helper) {snailMeal(helper,"curl");}

    @GameTest(maxTicks=Hedgehog.SCAN_EVERY+5)
    public void aPetCanTakeFoodWhileInspectingAShell(GameTestHelper helper) {snailMeal(helper,"feed");}

    @GameTest(maxTicks=Hedgehog.SCAN_EVERY+5)
    public void shoulderPickupClearsTheShellPose(GameTestHelper helper) {snailMeal(helper,"carry");}

    @GameTest(maxTicks=Hedgehog.SCAN_EVERY+5)
    public void anOpenSnailStillFeedsThePetOnce(GameTestHelper helper) {snailMeal(helper,"eat");}

    private void snailMeal(GameTestHelper helper,String event) {
        var level=helper.getLevel();
        var at=floor(helper);
        var owner=player(helper,at);
        var hog=add(helper,at);
        hog.tame(owner);
        hog.setNoAi(true);
        hog.setHealth(hog.getMaxHealth()-2);
        var goal=(Hedgehog.SnuffleGoal)hog.goalOf(Hedgehog.SnuffleGoal.class);
        helper.assertFalse(goal.canUse(),"staggered search");
        helper.runAfterDelay(Hedgehog.SCAN_EVERY+1,()->{
            hog.setOnGround(true);
            hog.setDeltaMovement(Vec3.ZERO);
            var snail=SnailContent.GARDEN_SNAIL.create(level,EntitySpawnReason.COMMAND);
            snail.snapTo(hog.position().add(.3,0,0));
            helper.assertTrue(level.addFreshEntity(snail)&&goal.canUse()&&goal.prey()==snail,"open snail selected");
            var claims=Spots.Claims.of(level);
            var cell=snail.blockPosition();
            var health=hog.getHealth();
            goal.start();
            int ticks=event.equals("inspect")?1:Hedgehog.CHEW_NODS*Hedgehog.NOD_TICKS;
            for(int i=0;i<ticks;i++) goal.tick();
            helper.assertTrue(hog.eating()&&claims.holders(cell,Hedgehog.CLAIM_PREY,null,level.getGameTime())==1,
                    "held while chewing");
            if(event.equals("eat")) {
                goal.tick();
                helper.assertTrue(!snail.isAlive()&&hog.getHealth()==health+1&&hog.shellTick()==0,"one meal");
            } else {
                helper.assertTrue(snail.interact(owner,MAIN_HAND,Vec3.ZERO).consumesAction()&&snail.withdrawn(),"shell shut");
                goal.tick();
                helper.assertTrue(!hog.eating()&&goal.prey()==null&&hog.shellTick()==1&&hog.getHealth()==health,
                        "reacted instead of taking a bite");
                helper.assertTrue(claims.holders(cell,Hedgehog.CLAIM_PREY,null,level.getGameTime())==0,"immediate release");
                if(event.equals("curl")) hog.setWithdrawn(true);
                else if(event.equals("feed")) {
                    owner.setItemInHand(OFF_HAND,new ItemStack(Items.COOKED_CHICKEN));
                    helper.assertTrue(use(hog,owner,OFF_HAND)&&owner.getOffhandItem().isEmpty(),"one hand-fed meal");
                } else if(event.equals("carry")) {
                    helper.assertTrue(use(hog,owner,MAIN_HAND)&&hog.onShoulder()&&hog.shellTick()==0,"instant pickup");
                } else {
                    for(int i=2;i<=Hedgehog.SHELL_TICKS;i++) {
                        goal.tick();
                        helper.assertTrue(hog.shellTick()==i,"sniff tick "+i);
                    }
                }
                goal.tick();
                helper.assertTrue(hog.shellTick()==0&&!goal.canContinueToUse()&&snail.isAlive()&&snail.withdrawn(),
                        "reaction ended safely");
                helper.assertTrue(hog.getHealth()==health+(event.equals("feed")?2:0),"shell never counts as food");
                snail.discard();
            }
            goal.stop();
            hog.discard();
            helper.succeed();
        });
    }

    @GameTest
    public void sittingCancelsWanderingAndReleasesTheDestination(GameTestHelper helper) {
        var at=floor(helper);
        var hog=add(helper,at);
        hog.tame(player(helper,at));
        var goal=(Hedgehog.WanderGoal)hog.goalOf(Hedgehog.WanderGoal.class);
        hog.getRandom().setSeed(847);
        boolean started=false;
        for(int i=0;i<20&&!started;i++) {
            hog.tickCount+=200;
            if(goal.canUse()) {
                goal.start();
                started=goal.canContinueToUse();
                if(!started) goal.stop();
            }
        }
        helper.assertTrue(started,"walking toward a reserved cell");
        hog.setOrderedToSit(true);
        helper.assertFalse(goal.canContinueToUse(),"sitting cancels walking");
        goal.tick();
        helper.assertTrue(goal.cell()==null&&hog.getNavigation().isDone(),"no delayed move or reservation while sitting");
        hog.tickCount+=200;
        helper.assertFalse(goal.canUse(),"seated pet cannot wander");
        hog.discard();
        helper.succeed();
    }

    @GameTest
    public void aPassengerCannotPrickFeetOnTheGround(GameTestHelper helper) {
        var at=floor(helper);
        var hog=add(helper,at);
        var walker=player(helper,at);
        curl(hog);
        var boat=EntityTypes.OAK_BOAT.create(helper.getLevel(),EntitySpawnReason.COMMAND);
        boat.snapTo(at);
        helper.assertTrue(hog.startRiding(boat),"pet boarded");
        var health=walker.getHealth();
        hog.playerTouch(walker);
        helper.assertTrue(walker.getHealth()==health,"boarded hedgehog is no longer underfoot");
        hog.discard();
        helper.succeed();
    }

    @GameTest
    public void curledOwnerAndStrangerContactsAreIndependent(GameTestHelper helper) {
        var at=floor(helper);
        var hog=add(helper,at);
        var owner=player(helper,at);
        var guest=player(helper,at);
        hog.tame(owner);
        curl(hog);
        for(var walker:List.of(owner,guest)) {
            float health=walker.getHealth();
            hog.playerTouch(walker);
            helper.assertTrue(walker.getHealth()==health-Hedgehog.THORNS_DAMAGE,"one prick per walker");
        }
        hog.discard();
        helper.succeed();
    }

    @GameTest
    public void footfallsWarnWithoutUsingAContactOrWakingACompanion(GameTestHelper helper) {
        var at=floor(helper);
        var owner=player(helper,at.add(.8,0,0));
        var guest=player(helper,at);
        var hog=add(helper,at);
        hog.tame(owner);
        hog.setOrderedToSit(true);
        hog.setInSittingPose(true);
        curl(hog);
        float health=owner.getHealth();
        for(var step:List.of(Vec3.ZERO,new Vec3(.12,0,0),new Vec3(0,0,.12))) {
            owner.setDeltaMovement(step);
            hog.playerTouch(owner);
            helper.assertTrue(hog.bristleTime(.5F)==0,"only approaching footsteps");
        }
        owner.setDeltaMovement(-.12,0,0);
        owner.setShiftKeyDown(true);
        hog.playerTouch(owner);
        helper.assertTrue(hog.bristleTime(.5F)==0,"quiet approach");
        owner.setShiftKeyDown(false);
        hog.playerTouch(owner);
        helper.assertTrue(hog.bristleTime(.5F)==.5F&&owner.getHealth()==health,"warning without injury");
        hog.tickCount+=3;
        owner.snapTo(at);
        owner.setOnGround(true);
        hog.playerTouch(owner);
        hog.playerTouch(guest);
        helper.assertTrue(owner.getHealth()==health-Hedgehog.THORNS_DAMAGE
                &&guest.getHealth()==guest.getMaxHealth()-Hedgehog.THORNS_DAMAGE,"separate contacts");
        helper.assertTrue(hog.bristleTime(.5F)==3.5F,"one uninterrupted warning");
        hog.tickCount+=Hedgehog.BRISTLE_TICKS;
        helper.assertTrue(hog.bristleTime(.5F)==0&&hog.ball()==1&&hog.isOwnedBy(owner)
                &&hog.isOrderedToSit()&&hog.isInSittingPose(),"settles without changing the stay order");
        hog.tickCount+=5;
        owner.snapTo(at.add(.8,0,0));
        owner.setOnGround(true);
        owner.setDeltaMovement(-.12,0,0);
        hog.playerTouch(owner);
        helper.assertTrue(hog.bristleTime(.5F)>0&&use(hog,owner,MAIN_HAND)&&hog.onShoulder()
                &&hog.bristleTime(.5F)==0,"owner can interrupt the warning with a pickup");
        hog.discard();
        helper.succeed();
    }

    @GameTest
    public void onlyFeetOnCurledSpinesHurt(GameTestHelper helper) {
        var at=floor(helper);
        var hog=add(helper,at);
        var walker=player(helper,at);
        var health=walker.getHealth();
        hog.playerTouch(walker);
        helper.assertTrue(walker.getHealth()==health,"open hedgehog is harmless");
        curl(hog);
        walker.snapTo(at.add(.8,0,0));
        walker.setOnGround(true);
        hog.playerTouch(walker);
        helper.assertTrue(walker.getHealth()==health,"proximity alone is harmless");
        walker.snapTo(at);
        walker.setOnGround(false);
        hog.playerTouch(walker);
        helper.assertTrue(walker.getHealth()==health,"airborne player is not stepping");
        walker.setOnGround(true);
        hog.playerTouch(walker);
        var after=walker.getHealth();
        helper.assertTrue(after<health,"grounded step on curled spines hurts");
        hog.playerTouch(walker);
        helper.assertTrue(walker.getHealth()==after,"repeated contact does not hurt twice immediately");
        hog.discard();
        helper.succeed();
    }
}
