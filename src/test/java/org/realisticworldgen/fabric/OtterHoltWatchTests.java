package org.realisticworldgen.fabric;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Lodging;
import org.realisticworldgen.fabric.mob.SwimControl;

import static org.junit.jupiter.api.Assertions.*;

class OtterHoltWatchTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void watchingFromThreeBlocksAwayOnlyWorksWhileSneaking() {
        assertTrue(OtterHoltBlockEntity.disturbs(9,false));
        assertFalse(OtterHoltBlockEntity.disturbs(9,true));
        assertTrue(OtterHoltBlockEntity.disturbs(9,false),"stood up before departure");
        assertTrue(OtterHoltBlockEntity.disturbs(3.99,true));
        assertFalse(OtterHoltBlockEntity.disturbs(4,true));
        assertTrue(OtterHoltBlockEntity.disturbs(15.99,false));
        assertFalse(OtterHoltBlockEntity.disturbs(16,false));
    }

    @Test void quietBanksDoNotShortenRestOrReentryDelay() {
        assertTrue(OtterHoltBlockEntity.outHours(.05F));
        assertFalse(OtterHoltBlockEntity.outHours(RiverOtter.REST_FROM));
        assertFalse(OtterHoltBlockEntity.outHours(.25F));
        assertFalse(OtterHoltBlockEntity.outHours(RiverOtter.REST_TO));
        assertTrue(OtterHoltBlockEntity.outHours(.48F));
        assertTrue(OtterHoltBlockEntity.outHours(.8F));
        assertEquals(600,OtterHoltBlockEntity.LIE);
        assertEquals(400,Lodging.STAY_OUT);
    }

    private static final BlockPos DOOR=new BlockPos(15,68,8);
    private BlockPos changed;
    private BlockState replacement;
    private boolean missing;
    private int reads;

    private BlockState state(BlockPos pos) {
        assertFalse(missing&&pos.getX()>=16,"read in missing chunk");
        reads++;
        if(pos.equals(changed)) return replacement;
        return pos.getY()==68?Blocks.WATER.defaultBlockState():Blocks.AIR.defaultBlockState();
    }

    private final LevelReader river=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk"->!missing||(int)args[0]!=1;
                case "getHeight"->384;
                case "getMinY"->-64;
                case "getBlockState"->state((BlockPos)args[0]);
                case "getFluidState"->state((BlockPos)args[0]).getFluidState();
                default->{
                    if(m.isDefault()) yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    private static AABB body(double width,double height) {
        var p=Vec3.atBottomCenterOf(DOOR).add(0,.05,0);
        return AABB.ofSize(p.add(0,height/2,0),width,height,width);
    }

    @Test void oneOutwardStrokeFitsAdultAndPupInAllMouthDirections() {
        for(var face:Direction.Plane.HORIZONTAL) for(int bank:new int[]{0,4}) for(double scale:new double[]{1,.5}) {
            var home=DOOR.relative(face.getOpposite(),bank==0?1:3).above(bank);
            var body=body(.8*scale,.55*scale);
            reads=0;
            var push=OtterHoltBlockEntity.stroke(river,home,DOOR,face,body);
            assertNotNull(push);
            assertTrue(reads<=6);
            var dir=new Vec3(face.getStepX(),0,face.getStepZ());
            assertEquals(.10,push.dot(dir),1e-8);
            Vec3 drift=Vec3.ZERO;
            for(int tick=0;tick<80;tick++) {
                drift=drift.add(push);
                push=push.scale(SwimControl.DRAG);
            }
            assertEquals(1,drift.dot(dir),.001);
            assertEquals(.35,drift.y,.001);
            assertTrue(body.expandTowards(dir.x,.35,dir.z).contains(body.getCenter().add(drift)));
        }
    }

    @Test void bothWaterCellsAndTheirBreathingSpaceMustStillBeClear() {
        for(var at:new BlockPos[]{DOOR,DOOR.east()}) {
            changed=at;
            for(var block:new BlockState[]{Blocks.STONE.defaultBlockState(),Blocks.AIR.defaultBlockState(),
                    Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,4),
                    Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,8)}) {
                replacement=block;
                assertNull(stroke());
            }
            changed=at.above();
            replacement=Blocks.ICE.defaultBlockState();
            assertNull(stroke());
        }
        changed=null;
        assertNotNull(stroke());
        missing=true;
        assertNull(stroke());
    }

    @Test void sideExitsAndOversizedResidentsDoNotGetAForcedStroke() {
        for(var home:new BlockPos[]{DOOR.east(),DOOR.south(),DOOR.west(4),DOOR.west().above(5),DOOR.west().below()})
            assertNull(OtterHoltBlockEntity.stroke(river,home,DOOR,Direction.EAST,body(.8,.55)));
        assertNull(OtterHoltBlockEntity.stroke(river,DOOR.west(),DOOR,Direction.EAST,body(1.2,.8)));
        assertEquals(0,reads);
    }

    private Vec3 stroke() {
        return OtterHoltBlockEntity.stroke(river,DOOR.west(),DOOR,Direction.EAST,body(.8,.55));
    }
}
