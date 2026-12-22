package org.realisticworldgen.fabric.fauna;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.SiteLedger;
import static org.junit.jupiter.api.Assertions.*;

class WoodratMiddenTests {
    private static final BlockPos DEN=new BlockPos(-1,-32,15);

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static WoodratMidden reload(WoodratMidden previous) {
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,RegistryAccess.EMPTY);
        previous.save(out);
        var restored=new WoodratMidden();
        restored.load(TagValueInput.create(ProblemReporter.DISCARDING,RegistryAccess.EMPTY,out.buildResult()));
        return restored;
    }

    @Test void aClaimSurvivesReloadAndReentryWhileAnUnsuccessfulAttemptCostsNothing() {
        var den=new WoodratMidden();
        den.spawned(EntitySpawnReason.NATURAL);
        assertEquals(DEN,reload(den).update(DEN,true));
        den.update(DEN,true);
        var active=reload(den);
        var ledger=new SiteLedger();
        var contents=List.of(Items.BONE,Items.STICK,Items.GOLD_NUGGET);
        var bag=new ArrayList<Item>();
        assertFalse(active.claim(DEN,ledger,1,contents,2,bag::add));
        assertFalse(active.claim(DEN.west(),ledger,1,contents,3,bag::add));
        assertTrue(bag.isEmpty());
        assertTrue(active.claim(DEN,ledger,1,contents,3,item->{
            assertFalse(active.claim(DEN,new SiteLedger(),1,contents,3,bag::add));
            bag.add(item);
        }));
        assertEquals(contents,bag);
        assertNull(reload(active).update(DEN,true));
        assertFalse(den.claim(DEN,ledger,2,contents,3,bag::add));
        assertTrue(den.claim(DEN,ledger,SiteLedger.DAY_TICKS,List.of(),0,bag::add));
        assertNull(reload(den).update(DEN,true));
        assertEquals(contents,bag);
    }

    @Test void onlyNaturalRatsGetOneHome() {
        for(var reason:EntitySpawnReason.values()) {
            var den=new WoodratMidden();
            den.spawned(reason);
            assertNull(den.update(DEN,false));
            assertEquals(reason==EntitySpawnReason.NATURAL?DEN:null,den.update(DEN,true));
            assertNull(den.update(DEN.east(),true));
            assertNull(den.update(DEN,false));
            assertEquals(reason==EntitySpawnReason.NATURAL?DEN:null,den.update(DEN,true));
        }
    }
    @Test void onlyTheVisiblePartOfTheTopFaceIsSearchable() {
        var point=Vec3.atBottomCenterOf(DEN.above());
        for(var face:Direction.values())
            assertEquals(face==Direction.UP,WoodratMidden.aimed(new BlockHitResult(point,face,DEN,false)));
        assertFalse(WoodratMidden.aimed(new BlockHitResult(point.add(.4,0,0),Direction.UP,DEN,false)));
        assertFalse(WoodratMidden.aimed(new BlockHitResult(point.add(0,-.1,0),Direction.UP,DEN,false)));
        assertFalse(WoodratMidden.aimed(BlockHitResult.miss(point,Direction.UP,DEN)));
    }

    @Test void onlyRecognizedIronGoldAndCopperOreKeysGiveNuggets() {
        assertEquals(Items.COPPER_NUGGET,WoodratMidden.oreFind("minecraft:copper_ore"));
        assertEquals(Items.COPPER_NUGGET,WoodratMidden.oreFind("minecraft:deepslate_copper_ore"));
        assertEquals(Items.COPPER_NUGGET,WoodratMidden.oreFind("realistic_worldgen:shale_copper_ore"));
        assertEquals(Items.IRON_NUGGET,WoodratMidden.oreFind("minecraft:iron_ore"));
        assertEquals(Items.IRON_NUGGET,WoodratMidden.oreFind("realistic_worldgen:basalt_iron_ore"));
        assertEquals(Items.GOLD_NUGGET,WoodratMidden.oreFind("minecraft:deepslate_gold_ore"));
        assertEquals(Items.GOLD_NUGGET,WoodratMidden.oreFind("realistic_worldgen:blackstone_gold_ore"));
        for(String block:List.of("minecraft:gold_block","minecraft:raw_iron_block","minecraft:chest",
                "minecraft:copper_block","minecraft:raw_copper_block","example:copper_ore",
                "minecraft:diamond_ore","example:iron_ore"))assertNull(WoodratMidden.oreFind(block));
    }

    @Test void onlyNearbyOreCanLeaveOneCopperSampleAndRemovingItRemovesTheClue() {
        var near=DEN.below();
        var edge=DEN.offset(3,2,-3);
        var ore=Blocks.DEEPSLATE_COPPER_ORE.defaultBlockState();
        var stone=Blocks.STONE.defaultBlockState();
        int close=0,far=0;
        for(int i=0;i<1000;i++) {
            long seed=i*0x9E3779B97F4A7C15L;
            var local=WoodratMidden.finds(DEN,seed,p->p.equals(near)?ore:stone);
            var distant=WoodratMidden.finds(DEN,seed,p->{
                assertTrue(p.distSqr(DEN)<=22);
                return p.equals(edge)?ore:stone;
            });
            var removed=WoodratMidden.finds(DEN,seed,p->p.equals(near)?null:stone);
            assertEquals(local.size(),removed.size());
            assertTrue(local.size()<=3);
            assertTrue(removed.stream().allMatch(item->WoodratMidden.hint(item)==null));
            if(distant.contains(Items.COPPER_NUGGET))far++;
            if(local.contains(Items.COPPER_NUGGET)) {
                close++;
                assertEquals(1,local.stream().filter(item->item==Items.COPPER_NUGGET).count());
                // A second, more distant source cannot add or displace a sample.
                assertEquals(local,WoodratMidden.finds(DEN,seed,p->p.equals(near)?ore:
                        p.equals(edge)?Blocks.GOLD_ORE.defaultBlockState():stone));
            }
        }
        assertTrue(close>far&&far>0&&close<1000);
    }

    @Test void aClaimGivesOneReadableClueWithoutLeakingItOnFailureOrReload() {
        java.util.Map.of(Items.COPPER_NUGGET,"Copper Nugget",Items.GOLD_NUGGET,"Gold Nugget",
                Items.IRON_NUGGET,"Iron Nugget",Items.AMETHYST_SHARD,"Amethyst Shard").forEach((item,name)->{
            var line=WoodratMidden.hint(item).getString();
            assertTrue(line.contains(name)&&line.contains("within 5 blocks"),line);
        });
        var den=new WoodratMidden();
        den.spawned(EntitySpawnReason.NATURAL);
        den.update(DEN,true);
        var book=new SiteLedger();
        var loot=List.of(Items.COPPER_NUGGET,Items.STICK,Items.WHEAT_SEEDS);
        var shown=new ArrayList<Item>();
        java.util.function.Consumer<Item> give=item->{if(WoodratMidden.hint(item)!=null)shown.add(item);};
        assertFalse(den.claim(DEN,book,1,loot,2,give));
        assertTrue(shown.isEmpty());
        assertTrue(den.claim(DEN,book,2,loot,3,give));
        assertFalse(reload(den).claim(DEN,new SiteLedger(),3,loot,3,give));
        assertEquals(List.of(Items.COPPER_NUGGET),shown);
    }
}
