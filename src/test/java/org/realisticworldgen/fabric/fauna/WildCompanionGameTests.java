package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrackingIceBlock;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.GeyserContent;
import org.realisticworldgen.fabric.PowderSnowLayerBlock;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.WildPrey;
import java.util.Map;
import java.util.UUID;

import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

public class WildCompanionGameTests {
    private static Mob create(GameTestHelper h,String id) {
        var type=BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.parse("realistic_worldgen:"+id)).orElseThrow();
        Mob mob=(Mob)type.create(h.getLevel(),EntitySpawnReason.COMMAND);
        mob.snapTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3,3,3))));
        mob.setOnGround(true);
        return mob;
    }

    private static Mob reload(GameTestHelper h,Mob original) {
        var level=h.getLevel();
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        original.saveWithoutId(out);
        var restored=(Mob)original.getType().create(level,EntitySpawnReason.COMMAND);
        restored.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult()));
        restored.setOnGround(true);
        return restored;
    }

    @GameTest
    public void bothShouldersKeepOrdersAndReleaseOnTheNextCrouch(GameTestHelper h) {
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        var use=net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.invoker();
        for(int x=0;x<=7;x++)for(int z=0;z<=7;z++)h.setBlock(new BlockPos(x,2,z),Blocks.STONE);
        var barn=create(h,"barn_owl");
        var squirrel=create(h,"squirrel");
        var spare=create(h,"stoat");
        player.snapTo(barn.position());
        for(var pet:java.util.List.of(barn,squirrel,spare)) {
            WildCompanions.bond(pet,player);
            h.getLevel().addFreshEntity(pet);
        }
        use.interact(player,h.getLevel(),MAIN_HAND,barn,null);
        h.assertTrue(WildCompanions.staying(barn),"ordinary right-click stays");
        player.setShiftKeyDown(true);
        for(var pet:java.util.List.of(barn,squirrel,spare)) use.interact(player,h.getLevel(),MAIN_HAND,pet,null);
        h.assertTrue(CompanionShoulder.occupies(barn,player,true)&&CompanionShoulder.occupies(squirrel,player,false),
                "the owl and squirrel get separate shoulders");
        h.assertFalse(CompanionShoulder.riding(spare),"a third pet cannot evict either rider");
        barn.aiStep();
        squirrel.aiStep();
        h.assertTrue(barn.noPhysics&&squirrel.noPhysics&&barn.distanceToSqr(squirrel)>.5,"pickup crouch is safe");
        player.setShiftKeyDown(false);
        player.yBodyRot=90;
        player.setPos(player.position().add(1,0,0));
        barn.aiStep();
        squirrel.aiStep();
        h.assertTrue(barn.position().equals(CompanionShoulder.position(barn,player,1))
                &&squirrel.position().equals(CompanionShoulder.position(squirrel,player,1)),"follow a turn");
        player.setShiftKeyDown(true);
        barn.aiStep();
        squirrel.aiStep();
        h.assertTrue(!barn.noPhysics&&!squirrel.noPhysics&&!CompanionShoulder.riding(barn)
                &&!CompanionShoulder.riding(squirrel)&&!barn.blockPosition().equals(squirrel.blockPosition()),
                "second crouch puts both down on separate blocks");
        h.assertTrue(WildCompanions.staying(barn)&&!WildCompanions.staying(squirrel),"retain separate orders");
        h.succeed();
    }

    @GameTest
    public void smallCompanionsRideOnlyForTheirOwnerAndLandAfterReload(GameTestHelper h) {
        var owner=h.makeMockPlayer(GameType.SURVIVAL);
        var guest=h.makeMockPlayer(GameType.SURVIVAL);
        guest.setUUID(UUID.randomUUID());
        owner.setShiftKeyDown(true);
        guest.setShiftKeyDown(true);
        h.setBlock(new BlockPos(3,2,3),Blocks.STONE);
        for(String id:java.util.List.of("barn_owl","snowy_owl","squirrel","sable","stoat","american_pika",
                "lesser_egyptian_jerboa","red_panda","snowshoe_hare")) {
            var pet=create(h,id);
            owner.snapTo(pet.position());
            guest.snapTo(pet.position());
            WildCompanions.bond(pet,owner);
            WildCompanions.offer(guest,MAIN_HAND,pet);
            h.assertFalse(CompanionShoulder.riding(pet),id+" ignores guests");
            owner.setItemInHand(OFF_HAND,new ItemStack(Items.LEAD));
            WildCompanions.offer(owner,MAIN_HAND,pet);
            h.assertFalse(CompanionShoulder.riding(pet),id+" respects offhand");
            owner.setItemInHand(OFF_HAND,ItemStack.EMPTY);
            WildCompanions.offer(owner,MAIN_HAND,pet);
            if(id.equals("red_panda")||id.equals("snowshoe_hare")) {
                h.assertFalse(CompanionShoulder.riding(pet),id+" stays on the ground");
                continue;
            }
            pet.aiStep();
            h.assertTrue(CompanionShoulder.riding(pet)&&!pet.isPickable()&&!pet.isPushable()
                    &&!pet.canBeLeashed()&&!pet.canUsePortal(false),id+" rides without blocking the player");
            var restored=reload(h,pet);
            h.assertTrue(CompanionShoulder.riding(restored),id+" saved pending dismount");
            restored.aiStep();
            h.assertTrue(!CompanionShoulder.riding(restored)&&!restored.noPhysics&&restored.isPickable()
                    &&owner.getUUID().equals(WildCompanions.ownerId(restored))&&restored.getY()==owner.getY(),
                    id+" safely back on the floor after a reload");
            owner.setPos(owner.position().add(100,0,0));
            pet.aiStep();
            h.assertTrue(!CompanionShoulder.riding(pet)&&pet.distanceToSqr(owner)>6400,id+" lands locally");
        }
        h.succeed();
    }

    @GameTest
    public void savedShoulderLandsBeforeSuffocation(GameTestHelper h) {
        var level=h.getLevel();
        var start=h.absolutePos(new BlockPos(3,3,3));
        for(int x=1;x<=6;x++)for(int z=1;z<=5;z++)h.setBlock(new BlockPos(x,2,z),Blocks.STONE);
        var wall=start.east().above();
        level.setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
        var owner=h.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(start).add(.15,0,0));
        owner.yBodyRot=owner.yBodyRotO=0;
        var pet=create(h,"stoat");
        WildCompanions.bond(pet,owner);
        WildCompanions.offer(owner,MAIN_HAND,pet);
        pet.setHealth(1);
        owner.setShiftKeyDown(true);
        WildCompanions.offer(owner,MAIN_HAND,pet);
        owner.setShiftKeyDown(false);
        pet.aiStep();
        var stone=new net.minecraft.world.phys.AABB(wall);
        h.assertTrue(CompanionShoulder.occupies(pet,owner,true)&&pet.getBoundingBox().intersects(stone)
                &&!owner.getBoundingBox().intersects(stone),"only the occupied shoulder overlaps stone");
        var restored=reload(h,pet);
        pet.discard();
        owner.discard();
        var control=create(h,"stoat");
        control.snapTo(restored.position());
        h.assertTrue(level.addFreshEntity(control),"ordinary stoat loaded");
        try {
            h.assertTrue(!control.noPhysics&&control.isInWall(),"ordinary eyes inside stone still detect the wall");
        } finally {control.discard();}
        h.assertTrue(level.addFreshEntity(restored),"saved rider loaded");
        try {
            h.assertTrue(CompanionShoulder.riding(restored),"waiting for local release");
            // baseTick checks for suffocation before aiStep can release the saved shoulder.
            restored.tick();
            h.assertTrue(restored.isAlive()&&restored.getHealth()==1&&!restored.noPhysics
                    &&!CompanionShoulder.riding(restored)&&!restored.isInWall()&&restored.getY()==start.getY(),
                    "land on the first full tick without losing the last hit point");
            h.assertTrue(level.getEntity(pet.getUUID())==restored&&WildCompanions.staying(restored)
                    &&owner.getUUID().equals(WildCompanions.ownerId(restored)),"same pet, keeper and stay order");
        } finally {restored.discard();}
        h.succeed();
    }

    @GameTest
    public void shoulderCompanionsAvoidQuicksandOnReleaseAndReload(GameTestHelper h) {
        var level=h.getLevel();
        var owner=h.makeMockPlayer(GameType.SURVIVAL);
        var start=h.absolutePos(new BlockPos(3,3,3));
        var trap=start.east();
        for(int x=1;x<=5;x++)for(int z=1;z<=5;z++)h.setBlock(new BlockPos(x,2,z),Blocks.STONE);
        level.setBlockAndUpdate(trap,WorldgenContent.QUICKSAND.defaultBlockState());
        // Feet stay on dry ground. The left shoulder projects just over the adjacent bank.
        owner.snapTo(Vec3.atBottomCenterOf(start).add(.15,0,0));
        owner.yBodyRot=owner.yBodyRotO=0;
        for(String id:java.util.List.of("barn_owl","snowy_owl","squirrel","sable","stoat","american_pika",
                "lesser_egyptian_jerboa")) {
            var pet=create(h,id);
            WildCompanions.bond(pet,owner);
            owner.setShiftKeyDown(false);
            WildCompanions.offer(owner,MAIN_HAND,pet);
            owner.setShiftKeyDown(true);
            WildCompanions.offer(owner,MAIN_HAND,pet);
            owner.setShiftKeyDown(false);
            pet.aiStep();
            h.assertTrue(CompanionShoulder.occupies(pet,owner,true)&&pet.blockPosition().equals(trap.above()),
                    id+" carried above the bank");
            var restored=reload(h,pet);
            owner.setShiftKeyDown(true);
            for(var rider:java.util.List.of(pet,restored)) {
                rider.aiStep();
                var pos=rider.blockPosition();
                h.assertTrue(!CompanionShoulder.riding(rider)&&!rider.noPhysics&&WildCompanions.staying(rider)
                        &&owner.getUUID().equals(WildCompanions.ownerId(rider)),id+" released with stay order");
                h.assertTrue(level.getBlockState(pos).isAir()&&level.getBlockState(pos.below()).is(Blocks.STONE),
                        id+" needs clear feet on dry ground, landed at "+pos);
            }
        }
        h.succeed();
    }

    @GameTest
    public void savedLeadProtectsTrustUntilTheHolderReturns(GameTestHelper h) {
        var keeper=h.makeMockPlayer(GameType.SURVIVAL);
        var guest=h.makeMockPlayer(GameType.SURVIVAL);
        var pet=create(h,"stoat");
        keeper.snapTo(pet.position());
        guest.snapTo(pet.position());
        keeper.setItemInHand(MAIN_HAND,new ItemStack(Items.LEAD,2));
        keeper.interactOn(pet,MAIN_HAND,Vec3.ZERO);
        h.assertTrue(pet.getLeashHolder()==keeper&&keeper.getMainHandItem().getCount()==1,"one paid lead");
        guest.setItemInHand(OFF_HAND,new ItemStack(Items.RABBIT,3));
        h.assertTrue(WildCompanions.offer(guest,OFF_HAND,pet)==InteractionResult.FAIL,"live lead protects trust");
        keeper.setItemInHand(MAIN_HAND,new ItemStack(Items.RABBIT,3));
        for(int i=0;i<2;i++) {
            h.assertTrue(WildCompanions.offer(keeper,MAIN_HAND,pet)==InteractionResult.SUCCESS,"keeper feeds");
            pet=reload(h,pet);
        }
        h.assertTrue(!WildCompanions.bonded(pet)&&pet.mayBeLeashed()&&!pet.isLeashed(),"two meals, holder pending");
        h.assertTrue(WildCompanions.offer(guest,OFF_HAND,pet)==InteractionResult.FAIL
                &&guest.getOffhandItem().getCount()==3&&!WildCompanions.eating(pet),"guest cannot replace saved progress");
        var returned=h.makeMockPlayer(GameType.SURVIVAL);
        returned.setUUID(keeper.getUUID());
        returned.snapTo(pet.position());
        returned.setItemInHand(MAIN_HAND,keeper.getMainHandItem().split(1));
        WildCompanions.offer(returned,MAIN_HAND,pet);
        var saved=reload(h,pet);
        h.assertTrue(returned.getMainHandItem().isEmpty()&&keeper.getUUID().equals(WildCompanions.ownerId(saved))
                &&keeper.getUUID().equals(saved.getLeashData().delayedLeashInfo.left().orElseThrow()),
                "returning holder finishes the third meal and keeps the lead");
        h.succeed();
    }

    @GameTest
    public void pendingLeadBlocksBoardingAndCatchUpUntilReleased(GameTestHelper h) {
        var owner=h.makeMockPlayer(GameType.SURVIVAL);
        var holder=h.makeMockPlayer(GameType.SURVIVAL);
        holder.setUUID(UUID.randomUUID());
        var center=new BlockPos(3,5,3);
        var home=Vec3.atBottomCenterOf(h.absolutePos(center));
        var landing=center.west(2);
        h.setBlock(landing.below(),Blocks.STONE);
        for(String id:java.util.List.of("barn_owl","snowy_owl","squirrel","sable","stoat","american_pika",
                "lesser_egyptian_jerboa")) {
            var pet=create(h,id);
            pet.snapTo(home.add(15,0,0));
            owner.snapTo(pet.position());
            holder.snapTo(pet.position());
            WildCompanions.bond(pet,owner);
            pet.setLeashedTo(holder,false);
            var loaded=reload(h,pet);
            // The saved holder is absent during the first leash tick, before the follow goal runs.
            net.minecraft.world.entity.Leashable.tickLeash(h.getLevel(),loaded);
            owner.setShiftKeyDown(true);
            WildCompanions.offer(owner,MAIN_HAND,loaded);
            h.assertTrue(!CompanionShoulder.riding(loaded)&&loaded.mayBeLeashed()&&!loaded.isLeashed()
                    &&holder.getUUID().equals(loaded.getLeashData().delayedLeashInfo.left().orElseThrow()),
                    id+" respects a saved lead before the holder loads");
            owner.setShiftKeyDown(false);
            owner.snapTo(home);
            var before=loaded.position();
            h.assertTrue(!WildCompanions.catchUp(loaded,owner)&&loaded.position().equals(before)
                    &&loaded.getUUID().equals(pet.getUUID())&&owner.getUUID().equals(WildCompanions.ownerId(loaded)),
                    id+" keeps its identity and position while the lead resolves");
            loaded.setLeashedTo(holder,false);
            h.assertTrue(!WildCompanions.catchUp(loaded,owner)&&loaded.getLeashHolder()==holder,
                    id+" respects a restored lead");
            loaded.removeLeash();
            h.assertTrue(WildCompanions.catchUp(loaded,owner)&&loaded.blockPosition().equals(h.absolutePos(landing)),
                    id+" can reach the dry landing once released");
        }
        h.succeed();
    }

    @GameTest
    public void leashedOwlWaitsAndDisconnectReleasesIt(GameTestHelper h) {
        var owner=h.makeMockPlayer(GameType.SURVIVAL);
        var owl=create(h,"barn_owl");
        owner.snapTo(owl.position());
        WildCompanions.bond(owl,owner);
        owner.setShiftKeyDown(true);
        owl.setLeashedTo(owner,false);
        WildCompanions.offer(owner,MAIN_HAND,owl);
        h.assertFalse(CompanionShoulder.riding(owl),"lead remains intact");
        owl.removeLeash();
        WildCompanions.offer(owner,MAIN_HAND,owl);
        h.assertTrue(CompanionShoulder.riding(owl),"can board after unleashing");
        owner.discard();
        owl.aiStep();
        h.assertTrue(!CompanionShoulder.riding(owl)&&!owl.noPhysics&&WildCompanions.bonded(owl),"lands on logout");
        h.succeed();
    }

    @GameTest
    public void threeMealsRememberOnlyTheirFeederAcrossSaves(GameTestHelper h) {
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        var other=h.makeMockPlayer(GameType.SURVIVAL);
        other.setUUID(UUID.randomUUID());
        for(var entry:Map.of("barn_owl",Items.CHICKEN,"snowy_owl",Items.RABBIT,"sable",Items.SWEET_BERRIES,
                "stoat",Items.RABBIT,"red_panda",Items.BAMBOO,"squirrel",Items.PUMPKIN_SEEDS,
                "snowshoe_hare",Items.CARROT,"american_pika",Items.DANDELION,
                "lesser_egyptian_jerboa",Items.WHEAT_SEEDS).entrySet()) {
            var id=entry.getKey();
            Mob pet=create(h,id);
            pet.addTag(LandStock.TAG);
            if(pet instanceof SmallFauna small)small.setStocked(true);
            var food=new ItemStack(entry.getValue(),3);
            player.setItemInHand(OFF_HAND,food);
            for(int n=1;n<=3;n++) {
                h.assertTrue(WildCompanions.offer(player,OFF_HAND,pet)==InteractionResult.SUCCESS,id+" takes treat "+n);
                WildCompanions.offer(player,OFF_HAND,pet);
                h.assertTrue(food.getCount()==3-n&&WildCompanions.eating(pet),id+" one bite per meal");
                h.assertTrue(WildCompanions.bonded(pet)==(n==3),id+" bonds on third meal");
                pet=reload(h,pet);
            }
            h.assertTrue(pet.shouldBeSaved()&&pet.isPersistenceRequired()&&!LandStock.stocked(pet)
                    &&!WildPrey.ok(pet)&&player.getUUID().equals(WildCompanions.ownerId(pet)),id+" owned after reload");
            other.setItemInHand(MAIN_HAND,new ItemStack(entry.getValue()));
            h.assertTrue(WildCompanions.offer(other,MAIN_HAND,pet)==InteractionResult.FAIL
                    &&other.getMainHandItem().getCount()==1,id+" cannot be reclaimed");
            other.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            WildCompanions.offer(other,MAIN_HAND,pet);
            h.assertFalse(WildCompanions.staying(pet),id+" ignores other players");
            WildCompanions.offer(player,MAIN_HAND,pet);
            pet=reload(h,pet);
            h.assertTrue(WildCompanions.staying(pet)&&WildCompanions.rest(pet,0)==1,id+" stays after load");
            WildCompanions.offer(player,MAIN_HAND,pet);
            h.assertFalse(WildCompanions.staying(pet),id+" follows again");
        }
        h.succeed();
    }

    @GameTest
    public void savedRightSideLeavesRoomForALiveHedgehog(GameTestHelper h) {
        var owner=h.makeMockPlayer(GameType.SURVIVAL);
        owner.setUUID(UUID.randomUUID());
        var left=create(h,"barn_owl");
        var right=create(h,"squirrel");
        for(int x=1;x<=5;x++)for(int z=1;z<=5;z++)h.setBlock(new BlockPos(x,2,z),Blocks.STONE);
        owner.snapTo(left.position());
        owner.setShiftKeyDown(true);
        WildCompanions.bond(left,owner);
        WildCompanions.bond(right,owner);
        h.assertTrue(h.getLevel().addFreshEntity(left),"left pet added");
        WildCompanions.offer(owner,MAIN_HAND,left);
        WildCompanions.offer(owner,MAIN_HAND,right);
        h.assertTrue(CompanionShoulder.occupies(left,owner,true)&&CompanionShoulder.occupies(right,owner,false),
                "live riders claim opposite shoulders");

        // Only the restored squirrel enters the level. Its stored side is for landing on its first tick.
        var loaded=reload(h,right);
        h.assertTrue(h.getLevel().addFreshEntity(loaded),"restored pet added");
        h.assertTrue(CompanionShoulder.riding(loaded)&&!CompanionShoulder.occupies(loaded,owner,false),
                "pending landing must not claim the right shoulder");
        owner.setShiftKeyDown(false);
        var hog=FaunaTwoContent.HEDGEHOG.create(h.getLevel(),EntitySpawnReason.NATURAL);
        hog.snapTo(owner.position().add(1,0,0));
        hog.setOnGround(true);
        h.assertTrue(h.getLevel().addFreshEntity(hog),"hedgehog added");
        hog.tame(owner);
        hog.interact(owner,MAIN_HAND,Vec3.ZERO);
        h.assertTrue(hog.onShoulder(),"a saved side must not block a live hedgehog");
        loaded.aiStep();
        h.assertTrue(!CompanionShoulder.riding(loaded)&&!loaded.noPhysics&&loaded.getY()==owner.getY()
                &&hog.onShoulder()&&CompanionShoulder.occupies(left,owner,true),
                "the old rider lands without evicting either live pet");
        h.succeed();
    }

    @GameTest
    public void shoulderReleaseKeepsShallowSnowButAvoidsFreezingDepth(GameTestHelper h) {
        var level=h.getLevel();
        var owner=h.makeMockPlayer(GameType.SURVIVAL);
        for(int x=1;x<=5;x++)for(int z=1;z<=5;z++)h.setBlock(new BlockPos(x,2,z),Blocks.STONE);
        var start=h.absolutePos(new BlockPos(3,3,3));
        owner.snapTo(Vec3.atBottomCenterOf(start));
        for(int depth:new int[]{4,5,8}) {
            var drift=WorldgenContent.POWDER_SNOW_LAYER.defaultBlockState().setValue(PowderSnowLayerBlock.LAYERS,depth);
            level.setBlock(start.east(),drift,18);
            var pet=create(h,"stoat");
            WildCompanions.bond(pet,owner);
            owner.setShiftKeyDown(true);
            WildCompanions.offer(owner,MAIN_HAND,pet);
            owner.setShiftKeyDown(false);
            pet.aiStep();
            h.assertTrue(CompanionShoulder.riding(pet),"stoat boarded");
            owner.setShiftKeyDown(true);
            pet.aiStep();
            h.assertTrue(!CompanionShoulder.riding(pet)&&!pet.noPhysics
                    &&(pet.blockPosition().equals(start.east())==(depth==4))
                    &&level.getBlockState(pet.blockPosition().below()).is(Blocks.STONE),"release at depth "+depth);
        }
        h.succeed();
    }

    @GameTest
    public void recallAndOwlPerchNeedSupportThatWillHold(GameTestHelper h) {
        var level=h.getLevel();
        var owner=h.makeMockPlayer(GameType.SURVIVAL);
        var near=h.absolutePos(new BlockPos(3,5,3));
        owner.snapTo(Vec3.atBottomCenterOf(near));
        var owl=(HuntingOwl)create(h,"barn_owl");
        WildCompanions.bond(owl,owner);
        var floor=near.east(2).below();
        var lid=Blocks.BRITTLE_ICE.defaultBlockState().setValue(CrackingIceBlock.AGE,CrackingIceBlock.MAX_AGE);
        var powder=WorldgenContent.POWDER_SNOW_LAYER.defaultBlockState().setValue(PowderSnowLayerBlock.LAYERS,8);
        for(var state:java.util.List.of(Blocks.MAGMA_BLOCK.defaultBlockState(),Blocks.POWDER_SNOW.defaultBlockState(),
                powder,lid,Blocks.ICE.defaultBlockState())) {
            level.setBlock(floor.below(),state==powder?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),18);
            level.setBlock(floor,state,18);
            owl.snapTo(owner.position().add(15,0,0));
            boolean safe=state.is(Blocks.ICE)||state==lid&&!level.getGameRules().get(GameRules.MOB_GRIEFING);
            h.assertTrue((owl.landing(level,near)!=null)==safe,"owl perch on "+state);
            h.assertTrue(WildCompanions.catchUp(owl,owner)==safe,"recall onto "+state);
        }
        h.succeed();
    }

    @GameTest
    public void onlyDryLandBesideOwnerAndNeverWhenWaiting(GameTestHelper h) {
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        var center=new BlockPos(3,5,3);
        player.snapTo(Vec3.atBottomCenterOf(h.absolutePos(center)));
        Mob pet=create(h,"stoat");
        pet.snapTo(player.position().add(15,0,0));
        WildCompanions.bond(pet,player);
        h.setBlock(center.east(2).below(),Blocks.MAGMA_BLOCK);
        h.assertFalse(WildCompanions.catchUp(pet,player),"no safe spot");
        h.setBlock(center.west(2).below(),Blocks.STONE);
        WildCompanions.offer(player,MAIN_HAND,pet);
        h.assertFalse(WildCompanions.catchUp(pet,player),"ordered stay");
        WildCompanions.offer(player,MAIN_HAND,pet);
        h.assertTrue(WildCompanions.catchUp(pet,player)&&pet.blockPosition().equals(h.absolutePos(center.west(2))),
                "safe catch up");
        h.succeed();
    }

    @GameTest
    public void catchUpSkipsGeyserVentsAcrossWater(GameTestHelper h) {
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        var center=new BlockPos(3,3,3);
        for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++) {
            h.setBlock(center.offset(x,-2,z),Blocks.STONE);
            h.setBlock(center.offset(x,-1,z),Math.abs(x)==3||Math.abs(z)==3?Blocks.STONE:Blocks.WATER);
        }
        h.setBlock(center.below(),Blocks.STONE);
        h.setBlock(center.east(2).below(),GeyserContent.GEYSER_VENT);
        player.snapTo(Vec3.atBottomCenterOf(h.absolutePos(center)));
        var pet=create(h,"stoat");
        var start=player.position().add(15,0,0);
        pet.snapTo(start);
        WildCompanions.bond(pet,player);
        h.assertTrue(!WildCompanions.catchUp(pet,player)&&pet.position().equals(start),
                "A geyser vent is unsafe even between eruptions");

        var bank=center.west(2);
        h.setBlock(bank.below(),GeyserContent.SILICEOUS_SINTER);
        h.assertTrue(WildCompanions.catchUp(pet,player)&&pet.blockPosition().equals(h.absolutePos(bank)),
                "The dry sinter beside the water is safe for recall");
        h.succeed();
    }

    @GameTest(maxTicks=125)
    public void threeLiveMealsUseTheRealInteractionRoute(GameTestHelper h) {
        var feeder=h.makeMockPlayer(GameType.SURVIVAL);
        var pet=create(h,"red_panda");
        pet.setNoAi(true);
        h.setBlock(new BlockPos(3,2,3),Blocks.STONE);
        h.getLevel().addFreshEntity(pet);
        feeder.snapTo(pet.position().add(1,0,0));
        var food=new ItemStack(Items.BAMBOO,4);
        feeder.setItemInHand(MAIN_HAND,food);
        Runnable click=()->net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.invoker()
                .interact(feeder,h.getLevel(),MAIN_HAND,pet,null);
        click.run();
        h.runAfterDelay(24,()->{
            click.run();
            float phase=WildCompanions.treat(pet,0);
            h.assertTrue(food.getCount()==3&&phase>.4F&&phase<.6F,"one meal, halfway");
        });
        h.runAfterDelay(50,click);
        h.runAfterDelay(100,()->{
            click.run();
            h.assertTrue(food.getCount()==1&&feeder.getUUID().equals(WildCompanions.ownerId(pet)),
                    "the third meal tames without love mode");
            h.assertFalse(WildlifeCourtship.seeking(pet,h.getLevel().getGameTime()),"no courtship on tame");
            h.succeed();
        });
    }

    @GameTest
    public void companionsBreedOnlyForTheirOwnerAndTheYoungStayInTheFamily(GameTestHelper h) {
        var owner=h.makeMockPlayer(GameType.SURVIVAL);
        var guest=h.makeMockPlayer(GameType.SURVIVAL);
        guest.setUUID(UUID.randomUUID());
        var first=create(h,"stoat");
        var second=create(h,"stoat");
        var visitor=create(h,"stoat");
        WildCompanions.bond(first,owner);
        WildCompanions.bond(second,owner);
        WildCompanions.bond(visitor,guest);
        owner.setShiftKeyDown(true);
        guest.setShiftKeyDown(true);
        owner.setItemInHand(MAIN_HAND,new ItemStack(Items.CHICKEN,2));
        guest.setItemInHand(MAIN_HAND,new ItemStack(Items.RABBIT,2));
        var use=net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.invoker();
        use.interact(guest,h.getLevel(),MAIN_HAND,first,null);
        h.assertTrue(guest.getMainHandItem().getCount()==2,"cannot feed somebody else's pet");
        use.interact(owner,h.getLevel(),MAIN_HAND,first,null);
        use.interact(owner,h.getLevel(),MAIN_HAND,second,null);
        use.interact(guest,h.getLevel(),MAIN_HAND,visitor,null);
        h.assertTrue(owner.getMainHandItem().isEmpty()&&guest.getMainHandItem().getCount()==1,"one portion each");
        h.assertFalse(WildlifeCourtship.birth(h.getLevel(),first,visitor),"no cross-owner pairing");
        h.assertTrue(WildlifeCourtship.birth(h.getLevel(),first,second),"paired companions");
        var young=h.getLevel().getEntitiesOfClass(Stoat.class,first.getBoundingBox().inflate(1));
        h.assertTrue(young.size()==1&&owner.getUUID().equals(WildCompanions.ownerId(young.getFirst())),
                "same owner at birth");
        h.succeed();
    }

    @GameTest(maxTicks=75)
    public void allGroundCompanionsWalkToTheirOwnerAndWait(GameTestHelper h) {
        var owner=h.makeMockServerPlayerInLevel();
        for(int x=0;x<=7;x++)for(int z=0;z<=7;z++)h.setBlock(new BlockPos(x,2,z),Blocks.STONE);
        var start=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(0,3,0)));
        owner.snapTo(start.add(7,0,3));
        owner.setOnGround(true);
        var followers=new java.util.ArrayList<Mob>();
        for(String id:new String[]{"sable","stoat","snowshoe_hare","squirrel","red_panda","american_pika","lesser_egyptian_jerboa"}) {
            var pet=create(h,id);
            pet.snapTo(start.add(0,0,followers.size()));
            WildCompanions.bond(pet,owner);
            h.getLevel().addFreshEntity(pet);
            followers.add(pet);
        }
        h.runAfterDelay(23,()->{
            for(var pet:followers) {
                h.assertTrue(pet.getX()>start.x+.5,WildlifeCourtship.species(pet)+" walks to owner");
                WildCompanions.offer(owner,MAIN_HAND,pet);
                h.assertTrue(WildCompanions.staying(pet),"can wait");
            }
            owner.snapTo(start.add(20,0,3));
        });
        h.runAfterDelay(54,()->{
            for(var pet:followers)h.assertTrue(pet.getNavigation().isDone()&&pet.getX()<start.x+9
                    &&WildCompanions.rest(pet,0)==1,WildlifeCourtship.species(pet)+" stays behind");
            h.succeed();
        });
    }

    @GameTest
    public void aquaticWildlifeAndUnrelatedItemsPassThrough(GameTestHelper h) {
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(MAIN_HAND,new ItemStack(Items.CHICKEN));
        for(String species:new String[]{"reef_shark","squirrel","red_panda"}) {
            var mob=create(h,species);
            h.assertTrue(WildCompanions.offer(player,MAIN_HAND,mob)==InteractionResult.PASS
                    &&!WildCompanions.bonded(mob)&&!WildCompanions.eating(mob),species+" untouched");
        }
        h.succeed();
    }
}
