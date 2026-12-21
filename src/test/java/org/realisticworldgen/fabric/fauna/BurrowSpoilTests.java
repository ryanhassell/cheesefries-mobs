package org.realisticworldgen.fabric.fauna;

import io.netty.buffer.Unpooled;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.CosmeticDig;
import org.realisticworldgen.fabric.mob.Sett;

import static org.junit.jupiter.api.Assertions.*;

class BurrowSpoilTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos dirt=new BlockPos(15,64,-16);
    private final Map<BlockPos,Block> column=new HashMap<>();
    private int minY=-64,reads;
    private BlockPos missing;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                case "getMinY"->minY;
                case "hasChunkAt"->!args[0].equals(missing);
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p);
                    assertTrue(p.getY()>=minY);
                    reads++;
                    yield column.getOrDefault(p,Blocks.AIR).defaultBlockState();
                }
                default->throw new AssertionError(method);
            });

    @Test void theFirstRockControlsTheChipsAndTheyEmergeOnTheOpenFace() {
        column.put(dirt.below(),Blocks.DIRT);
        column.put(dirt.below(2),Blocks.CLAY);
        column.put(dirt.below(3),Blocks.CALCITE);
        for(var side:List.of(Direction.UP,Direction.EAST,Direction.WEST,Direction.SOUTH,Direction.NORTH)) {
            reads=0;
            var spoil=BurrowSpoil.sample(level,dirt,side);
            assertSame(Blocks.CALCITE,spoil.chips().getState().getBlock());
            assertEquals(3,reads);
            assertEquals(dirt.relative(side),BlockPos.containing(spoil.point()));
        }
        column.put(dirt.below(2),Blocks.RED_SANDSTONE);
        assertSame(Blocks.RED_SANDSTONE,BurrowSpoil.sample(level,dirt,Direction.UP).chips().getState().getBlock());
    }

    @Test void theSameBlockAndBankFaceReachBothViewers() {
        column.put(dirt.below(),Blocks.RED_SANDSTONE);
        var spoil=BurrowSpoil.sample(level,dirt,Direction.EAST);
        var p=spoil.point();
        var registries=new RegistryAccess.ImmutableRegistryAccess(List.of(BuiltInRegistries.PARTICLE_TYPE,BuiltInRegistries.BLOCK));
        var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),registries);
        try {
            var codec=ClientboundLevelParticlesPacket.STREAM_CODEC;
            codec.encode(buf,new ClientboundLevelParticlesPacket(spoil.chips(),false,false,p.x,p.y,p.z,.09F,.045F,.09F,.045F,6));
            for(int i=0;i<2;i++) {
                buf.readerIndex(0);
                var packet=codec.decode(buf);
                assertSame(Blocks.RED_SANDSTONE,((BlockParticleOption)packet.particle()).getState().getBlock());
                assertEquals(dirt.east(),BlockPos.containing(packet.x(),packet.y(),packet.z()));
                assertEquals(6,packet.count());
                assertFalse(packet.alwaysShow()||packet.overrideLimiter());
            }
        } finally {buf.release();}
    }

    @Test void noHintAcrossABarrierOrBeyondTheDepthLimit() {
        column.put(dirt.below(2),Blocks.CALCITE);
        for(var stop:List.of(Blocks.WATER,Blocks.LAVA,Blocks.AIR,Blocks.FARMLAND,Blocks.GLASS,
                Blocks.OAK_PLANKS,Blocks.CHEST,Blocks.GOLD_ORE,Blocks.DIAMOND_ORE)) {
            column.put(dirt.below(),stop);
            reads=0;
            assertNull(BurrowSpoil.sample(level,dirt,Direction.UP),stop.toString());
            assertEquals(1,reads);
        }
        for(int i=1;i<=3;i++)column.put(dirt.below(i),Blocks.DIRT);
        column.put(dirt.below(4),Blocks.CALCITE);
        reads=0;
        assertNull(BurrowSpoil.sample(level,dirt,Direction.UP));
        assertEquals(3,reads);
        reads=0;
        minY=64;
        assertNull(BurrowSpoil.sample(level,dirt,Direction.UP));
        minY=-64;
        missing=dirt;
        assertNull(BurrowSpoil.sample(level,dirt,Direction.UP));
        assertEquals(0,reads);
    }

    @Test void aStaleOrBlockedSettCannotThrowSpoilAtTheOldOpening() {
        var mouth=new Sett.Mouth(dirt,Direction.EAST);
        var site=new Sett.Site(dirt,List.of(mouth),false);
        var feet=Vec3.atBottomCenterOf(mouth.cell());
        column.put(dirt,Blocks.GRASS_BLOCK);
        assertTrue(BurrowSpoil.atMouth(level,site,mouth,feet));
        assertFalse(BurrowSpoil.atMouth(level,null,mouth,feet));
        assertFalse(BurrowSpoil.atMouth(level,site,mouth,feet.add(2,0,0)));
        assertFalse(BurrowSpoil.atMouth(level,site,new Sett.Mouth(dirt,Direction.UP),feet));
        missing=mouth.cell();
        assertFalse(BurrowSpoil.atMouth(level,site,mouth,feet));
        missing=null;
        for(var obstruction:List.of(Blocks.WATER,Blocks.STONE)) {
            column.put(mouth.cell(),obstruction);
            assertFalse(BurrowSpoil.atMouth(level,site,mouth,feet));
        }
        column.clear();
        assertFalse(BurrowSpoil.atMouth(level,site,mouth,feet));
    }

    @Test void onlyTwoVisibleStrokesChangeAndInterruptedDigsStop() {
        var chips=new ArrayList<Block>();
        class Dust implements CosmeticDig.Stage {
            int count;
            boolean near=true;
            @Override public boolean playerNear() {return near;}
            @Override public void breakParticles(BlockPos at) {count++;}
        }
        var soil=new Dust();
        var stage=BurrowSpoil.settDig(level,Direction.UP,soil,s->chips.add(s.chips().getState().getBlock()));
        var dig=new CosmeticDig(60);
        dig.start();
        column.put(dirt.below(),Blocks.CALCITE);
        for(int i=0;i<60;i++) {
            if(i==20)column.put(dirt.below(),Blocks.SANDSTONE);
            dig.tick(stage,dirt);
        }
        assertEquals(List.of(Blocks.CALCITE,Blocks.SANDSTONE),chips);
        assertEquals(9,soil.count+chips.size());
        assertEquals(2,reads);
        soil.near=false;
        stage=BurrowSpoil.settDig(level,Direction.UP,soil,s->fail());
        dig.start();
        for(int i=0;i<60;i++)dig.tick(stage,dirt);
        assertEquals(2,reads);
        soil.near=true;
        column.clear();
        dig.start();
        for(int i=0;i<9;i++)dig.tick(stage,dirt);
        assertEquals(9,soil.count);
        dig.stop();
        for(int i=0;i<60;i++)assertFalse(dig.tick(stage,dirt));
        assertEquals(3,reads);
    }
}
