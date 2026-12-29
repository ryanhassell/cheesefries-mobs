package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.realisticworldgen.fabric.BlindCaveFish;
import org.realisticworldgen.fabric.CaveOlm;
import org.realisticworldgen.fabric.CaveWaterLife;
import org.realisticworldgen.fabric.GreatWhales;
import org.realisticworldgen.fabric.PackIceLife;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.RouseToPreyGoal;
import org.realisticworldgen.fabric.mob.Shoal;

import java.lang.reflect.Proxy;

/** Force a vanilla ocean biome without changing the saved test biome palette. All water and
 * block queries, including the complete spawn column, still use the real level. */
public class OceanSpawnGameTests {
    @GameTest
    public void bucketKeepsFishSizeAcrossNewIdsAndRecapture(GameTestHelper h) {
        var types=java.util.List.of(SmallFaunaContent.MINNOW,SculpinContent.SCULPIN,HerringContent.HERRING,
                SmallFaunaContent.FLOUNDER,BrookTroutContent.BROOK_TROUT);
        var low=new java.util.UUID(0x4000L,0x8000400000000000L);
        var high=new java.util.UUID(0xffffff0000004000L,0x8000bf000000ffffL);
        for(var type:types) {
            AbstractFish original=type.create(h.getLevel(),EntitySpawnReason.COMMAND);
            original.setUUID(low);
            var bucket=original.getBucketItemStack();
            original.saveToBucketTag(bucket);
            var data=bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag();
            h.assertTrue(data.getFloatOr(BucketFishSize.KEY,-1)==0,"captures the smallest draw");
            AbstractFish released=type.create(h.getLevel(),EntitySpawnReason.BUCKET);
            released.setUUID(high);
            released.loadFromBucketTag(data);
            released.setFromBucket(true);
            h.assertTrue(released.getUUID().equals(high)&&BucketFishSize.captured(released)==0,
                    "release keeps its new UUID and the original body size");
            var next=released.getBucketItemStack();
            released.saveToBucketTag(next);
            h.assertTrue(next.get(DataComponents.BUCKET_ENTITY_DATA).copyTag().getFloatOr(BucketFishSize.KEY,-1)==0,
                    "recapture does not resample the new UUID");
            data.remove(BucketFishSize.KEY);
            AbstractFish legacy=type.create(h.getLevel(),EntitySpawnReason.BUCKET);
            legacy.loadFromBucketTag(data);
            legacy.setFromBucket(true);
            h.assertTrue(BucketFishSize.captured(legacy)<0,"old buckets retain their original size fallback");
        }
        h.succeed();
    }

    @GameTest
    public void namedAndBucketedFishLeaveTheBaitBall(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        var hand=InteractionHand.MAIN_HAND;
        var at=helper.absolutePos(new BlockPos(2,2,2));
        level.setBlock(at,Blocks.WATER.defaultBlockState(),18);
        player.snapTo(net.minecraft.world.phys.Vec3.atCenterOf(at));
        for(var type:java.util.List.of(HerringContent.HERRING,EntityTypes.COD)) {
            var school=Shoal.start(level,player.getX(),player.getY(),player.getZ(),3,123L,type);
            helper.assertTrue(school!=null&&school.size()==3,"school formed "+type);
            var named=school.fish().get(0);
            var caught=(AbstractFish)school.fish().get(1);
            var wild=school.fish().get(2);
            try {
                helper.assertFalse(named.shouldBeSaved(),"ordinary event fish stays transient");
                var tag=new ItemStack(Items.NAME_TAG);
                tag.set(DataComponents.CUSTOM_NAME,Component.literal("Reed"));
                player.setItemInHand(hand,tag);
                helper.assertTrue(tag.interactLivingEntity(player,named,hand).consumesAction()&&tag.isEmpty()
                        &&named.hasCustomName()&&named.shouldBeSaved()&&school.size()==2,"name tag saves one fish");
                player.setItemInHand(hand,new ItemStack(Items.WATER_BUCKET));
                helper.assertTrue(caught.interact(player,hand,net.minecraft.world.phys.Vec3.ZERO).consumesAction()
                        &&caught.isRemoved()&&player.getMainHandItem().is(caught.getBucketItemStack().getItem()),"caught one fish");
                helper.assertTrue(school.take(null,named.getX(),named.getY(),named.getZ(),4,3)==1
                        &&school.eaten()==1&&wild.isRemoved(),"only the remaining wild fish can be eaten");
                school.vanish();
                helper.assertTrue(named.isAlive()&&named.shouldBeSaved(),"event cleanup leaves the named fish");
            } finally {
                school.vanish();
                if(!named.isRemoved()) named.discard();
            }
        }
        helper.succeed();
    }

    @GameTest
    public void bedFishCheckRolledSizeBeforeJoining(GameTestHelper helper) {
        var level=helper.getLevel();
        var site=helper.absolutePos(new BlockPos(2,2,2));
        var corner=site.east().south();
        var saved=new java.util.HashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
        var reason=EntitySpawnReason.NATURAL;
        try {
            for(var cell:BlockPos.betweenClosed(site.west().north().below(),corner.above())) {
                saved.put(cell.immutable(),level.getBlockState(cell));
                level.setBlock(cell,(cell.getY()<site.getY()?Blocks.DIRT:Blocks.WATER).defaultBlockState(),18);
            }
            for(var type:java.util.List.of(CatfishContent.CATFISH,SturgeonContent.STURGEON)) {
                level.setBlock(corner,Blocks.STONE.defaultBlockState(),18);
                var fish=type.create(level,reason);
                fish.snapTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(site));
                helper.assertTrue(level.noCollision(fish.getBoundingBox()),"initial box fits "+type);
                // A giant catfish or old sturgeon, both wider than one block.
                fish.getRandom().setSeed(5128);
                helper.assertFalse(fish.checkSpawnRules(level,reason),"large fish clipped the corner "+type);
                float scale=fish.getScale();
                helper.assertTrue(fish.getBbWidth()>1&&!level.noCollision(fish.getBoundingBox()),"rolled width "+type);
                var small=type.create(level,reason);
                small.snapTo(fish.position());
                small.getRandom().setSeed(847);
                helper.assertTrue(small.checkSpawnRules(level,reason)&&small.getBbWidth()<1,"small fish fits "+type);
                level.setBlock(corner,Blocks.WATER.defaultBlockState(),18);
                helper.assertTrue(fish.checkSpawnRules(level,reason),"open bed "+type);
                fish.finalizeSpawn(level,level.getCurrentDifficultyAt(site),reason,null);
                helper.assertTrue(fish.getScale()==scale&&level.noCollision(fish.getBoundingBox()),"one size roll "+type);
            }
        } finally {
            saved.forEach((pos,state)->level.setBlock(pos,state,18));
        }
        helper.succeed();
    }

    @GameTest
    public void sturgeonBucketPreservesCompletedSpringRun(GameTestHelper helper) {
        var level=helper.getLevel();
        float spring=.125F,autumn=.625F;
        for(boolean completed:new boolean[]{false,true}) {
            var fish=SturgeonContent.STURGEON.create(level,EntitySpawnReason.COMMAND);
            fish.setSize(.8F);
            helper.assertTrue(fish.canBePickedUpWithBucket(new ItemStack(Items.WATER_BUCKET)),"small enough to collect");
            if(completed) fish.run().spawnedThisYear(true);
            else helper.assertTrue(fish.run().begin(spring,true),"incomplete run started");
            var bucket=fish.getBucketItemStack();
            fish.saveToBucketTag(bucket);
            var released=SturgeonContent.STURGEON.create(level,EntitySpawnReason.BUCKET);
            released.loadFromBucketTag(bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag());
            released.setFromBucket(true);
            var run=released.run();
            helper.assertTrue(released.getScale()==.8F&&run.stage()==SturgeonRules.Stage.IDLE,"size retained, old route cleared");
            run.season(spring);
            helper.assertTrue(run.begin(spring,true)!=completed,"only an unfinished run can restart this spring");
            run.abort();
            run.season(autumn);
            helper.assertTrue(!run.begin(autumn,true)&&run.begin(spring,true),"next spring opens normally");
        }
        helper.succeed();
    }

    @GameTest
    public void largeCetaceansNeedRoomInVanillaOceans(GameTestHelper helper) {
        var level=helper.getLevel();
        var view=oceanView(level,Biomes.DEEP_OCEAN);
        var cold=oceanView(level,Biomes.DEEP_COLD_OCEAN);
        var bottom=helper.absolutePos(new BlockPos(2,15,2));
        var saved=new java.util.HashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
        try {
            for(int i=-1;i<=22;i++) {
                var site=bottom.above(i);
                saved.put(site,level.getBlockState(site));
                level.setBlock(site,(i==-1?Blocks.STONE:Blocks.AIR).defaultBlockState(),2);
            }
            for(int depth=1;depth<=22;depth++) {
                level.setBlock(bottom.above(depth-1),Blocks.WATER.defaultBlockState(),2);
                for(int y:new int[]{0,depth/2,depth-1}) {
                    var site=bottom.above(y);
                    helper.assertTrue(allowed(view,GreatWhales.WHALE,site)==(depth>=22),
                            "whale at depth "+depth+" offset "+y);
                    helper.assertTrue(allowed(cold,PackIceLife.NARWHAL,site)==(depth>=16),
                            "narwhal at depth "+depth+" offset "+y);
                    helper.assertTrue(allowed(view,GreatWhales.ORCA,site)==(depth>=12),
                            "orca at depth "+depth+" offset "+y);
                }
            }
            level.setBlock(bottom.above(11),Blocks.OAK_SLAB.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED,true),2);
            helper.assertFalse(allowed(view,GreatWhales.WHALE,bottom.above(14)),"a waterlogged slab splits the column");
            helper.assertFalse(allowed(cold,PackIceLife.NARWHAL,bottom.above(14)),"shallow water over a slab");
            helper.assertFalse(allowed(view,GreatWhales.ORCA,bottom.above(6)),"shallow water under a slab");
        } finally {
            saved.forEach((site,state)->level.setBlock(site,state,2));
        }
        helper.succeed();
    }

    @GameTest
    public void caveOlmSparesNamedLure(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(2,2,2));
        var old=level.getBlockState(at);
        var hand=InteractionHand.MAIN_HAND;
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        var center=net.minecraft.world.phys.Vec3.atBottomCenterOf(at);
        player.snapTo(center);
        var fish=CaveWaterLife.BLIND_CAVE_FISH.create(level,EntitySpawnReason.NATURAL);
        var olm=CaveWaterLife.CAVE_OLM.create(level,EntitySpawnReason.NATURAL);
        // Keep the search inside this test. Unnamed bucket releases are intentional olm lures.
        var hunt=new RouseToPreyGoal(olm,BlindCaveFish.class,RouseToPreyGoal.AT,CaveOlm.ROUSE_SPEED);
        BlindCaveFish released=null;
        try {
            level.setBlock(at,Blocks.WATER.defaultBlockState(),18);
            fish.snapTo(center);
            player.setItemInHand(hand,new ItemStack(Items.WATER_BUCKET));
            helper.assertTrue(fish.interact(player,hand,net.minecraft.world.phys.Vec3.ZERO).consumesAction()
                    &&fish.isRemoved(),"player collected the cave fish");
            var bucket=player.getMainHandItem();
            ((net.minecraft.world.item.MobBucketItem)bucket.getItem()).checkExtraContent(player,level,bucket,at);
            var occupants=level.getEntitiesOfClass(BlindCaveFish.class,new net.minecraft.world.phys.AABB(at));
            helper.assertTrue(occupants.size()==1,"one cave fish released");
            released=occupants.getFirst();
            olm.snapTo(released.position().add(.95,0,0));
            helper.assertTrue(released.fromBucket()&&hunt.canUse(),"ordinary released fish still attracts an olm");
            hunt.start();
            for(int i=1;i<RouseToPreyGoal.TAKE;i++)hunt.tick();
            var tag=new ItemStack(Items.NAME_TAG);
            tag.set(DataComponents.CUSTOM_NAME,Component.literal("Reed"));
            player.setItemInHand(hand,tag);
            helper.assertTrue(tag.interactLivingEntity(player,released,hand).consumesAction()
                    &&tag.isEmpty()&&released.hasCustomName(),"name just before the strike");
            float health=released.getHealth();
            helper.assertFalse(hunt.canContinueToUse(),"naming cancels pursuit");
            hunt.tick();
            helper.assertTrue(released.isAlive()&&released.getHealth()==health,"no bite from a queued tick");
            hunt.stop();
            for(int i=0;i<MobBehaviour.SEARCH_EVERY;i++)
                helper.assertFalse(hunt.canUse(),"do not reacquire named fish");
        } finally {
            hunt.stop();
            if(released!=null)released.discard();
            if(!fish.isRemoved())fish.discard();
            olm.discard();
            level.setBlock(at,old,18);
        }
        helper.succeed();
    }

    @GameTest
    public void vanillaCaveLobstersNeedSafePoolSpace(GameTestHelper helper) {
        var level=helper.getLevel();
        var cave=oceanView(level,Biomes.DRIPSTONE_CAVES);
        var type=SquatLobsterContent.SQUAT_LOBSTER;
        var site=helper.absolutePos(new BlockPos(2,15,2));
        var saved=new java.util.HashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
        var members=new java.util.IdentityHashMap<SquatLobster,SquatLobsterPool>();
        try {
            for(var pos:java.util.List.of(site.below(),site,site.above(),site.east()))
                saved.put(pos,level.getBlockState(pos));
            level.setBlock(site.below(),Blocks.STONE.defaultBlockState(),2);
            level.setBlock(site,Blocks.WATER.defaultBlockState(),2);
            level.setBlock(site.above(),Blocks.WATER.defaultBlockState(),2);
            helper.assertTrue(allowed(cave,type,site),"still pool bed");
            helper.assertFalse(allowed(cave,type,site.above()),"off the pool bed");
            level.setBlock(site.east(),Blocks.WATER.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,2),2);
            helper.assertFalse(allowed(cave,type,site),"adjacent current");
            level.setBlock(site.east(),Blocks.MAGMA_BLOCK.defaultBlockState(),2);
            helper.assertFalse(allowed(cave,type,site),"magma beside pool");
            level.setBlock(site.east(),Blocks.AIR.defaultBlockState(),2);
            for(int i=0;i<SquatLobsterPool.MAX_MEMBERS;i++) {
                var member=type.create(level,EntitySpawnReason.COMMAND);
                member.snapTo(site.getX()+.5,site.getY(),site.getZ()+.5);
                members.put(member,SquatLobsterPool.join(level,member));
            }
            helper.assertFalse(allowed(cave,type,site),"full colony");
            var first=members.keySet().iterator().next();
            SquatLobsterPool.leave(level,members.remove(first),first);
            helper.assertTrue(allowed(cave,type,site),"vacated colony slot");
        } finally {
            members.forEach((member,pool)->SquatLobsterPool.leave(level,pool,member));
            saved.forEach((pos,state)->level.setBlock(pos,state,2));
        }
        helper.succeed();
    }

    private static ServerLevelAccessor oceanView(ServerLevelAccessor level,
            net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome> biome) {
        var ocean=level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(biome);
        return (ServerLevelAccessor) Proxy.newProxyInstance(ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[]{ServerLevelAccessor.class},(proxy,method,args)->{
                    if(method.getName().equals("getBiome")) return ocean;
                    if(biome==Biomes.DRIPSTONE_CAVES&&method.getName().equals("canSeeSky")) return false;
                    return method.invoke(level,args);
                });
    }

    private static boolean allowed(ServerLevelAccessor view,EntityType<?> type,BlockPos pos) {
        return VanillaWildlife.rules(type,view,EntitySpawnReason.NATURAL,pos,view.getLevel().getRandom(),()->false);
    }
}
