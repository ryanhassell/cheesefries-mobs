package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;
import org.realisticworldgen.fabric.mob.Spots;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ElephantSaltTests {
    @BeforeAll static void init() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    // In the plain JVM, two vanilla blocks stand in for the registered rock and layered pile.
    // The live goal looks up halite and salt_pile only if registered.
    private static final class Bank {
        final HashMap<BlockPos,BlockState> changes=new HashMap<>();
        final HashSet<BlockPos> unloaded=new HashSet<>();
        int reads;
        final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                    BlockPos p=(BlockPos)args[0];
                    return switch(method.getName()) {
                        case "hasChunkAt" -> !unloaded.contains(p);
                        case "getBlockState" -> {
                            assertFalse(unloaded.contains(p),"read unloaded cell "+p);
                            reads++;
                            yield changes.getOrDefault(p,(p.getY()<64?Blocks.STONE:Blocks.AIR).defaultBlockState());
                        }
                        default -> throw new AssertionError(method);
                    };
                });
        final Block rock=Blocks.CALCITE,pile=Blocks.SNOW;
        final ElephantSaltGoal.Sites sites=new ElephantSaltGoal.Sites(level,rock,pile);
    }

    private final BlockPos p=new BlockPos(-8,64,14);
    private final Vec3 from=Vec3.atBottomCenterOf(p.west(5));

    @Test void aBroadDryWallCanBeRakedFromEachSideButOnlyFromAStableStand() {
        for(var side:Direction.Plane.HORIZONTAL)for(float scale:new float[]{1,1.15F}) {
            var bank=new Bank();
            var wall=p.above();
            var across=side.getClockWise();
            for(int x=-1;x<=1;x++)for(int y=0;y<=1;y++)
                bank.changes.put(wall.relative(across,x).above(y),bank.rock.defaultBlockState());
            var origin=Vec3.atBottomCenterOf(p.relative(side,5));
            var site=bank.sites.plan(wall,origin,scale);
            assertNotNull(site);
            assertTrue(site.scrape()&&bank.sites.valid(site));
            assertEquals(side,site.side());
            assertEquals(3.2*scale,site.stand().distanceTo(site.contact().multiply(1,0,1).add(0,64,0)),1e-5);
            assertEquals(34,(site.contact().y-64)*16/scale,1e-4);
            var near=site.stand().relative(across,.05);
            assertTrue(site.aligned(near));
            assertEquals(site.contact().relative(across,.05),site.aim(near));
            var off=site.stand().relative(side,.2);
            assertTrue(site.reached(off));
            assertFalse(site.aligned(off));
            assertFalse(new ElephantSaltGoal.Sites(bank.level,null,null).valid(site));
            var corner=wall.relative(across).above();
            bank.unloaded.add(corner);
            assertFalse(bank.sites.intact(site));
            bank.unloaded.clear();
            for(var obstacle:new Block[]{Blocks.AIR,Blocks.WATER,Blocks.STONE}) {
                bank.changes.put(corner,obstacle.defaultBlockState());
                assertFalse(bank.sites.intact(site));
                assertFalse(bank.sites.plan(wall,origin,scale).scrape(),"narrow wall keeps trunk contact");
            }
            bank.changes.put(corner,bank.rock.defaultBlockState());
            bank.changes.put(corner.relative(side),Blocks.STONE.defaultBlockState());
            assertFalse(bank.sites.valid(site),"outer tusk obstructed");
        }
    }

    @Test void wallVisitsUseExistingSaltClaimsAndReleaseThem() {
        var bank=new Bank();
        var claims=new Spots.Claims();
        var first=new UUID(1,2);
        var second=new UUID(1,3);
        var wall=p.above();
        for(int z=-1;z<=1;z++)for(int y=0;y<=1;y++)
            bank.changes.put(wall.offset(0,y,z),bank.rock.defaultBlockState());
        for(var edge:new BlockPos[]{wall.north(),wall.south()})
            assertTrue(claims.claim(edge,LooseSpots.LICK,second,1,0));
        var random=RandomSource.create(10);
        var site=bank.sites.reserve(from,1,claims,first,random,1);
        assertNotNull(site);
        assertTrue(site.scrape());
        var third=new UUID(1,4);
        assertNull(bank.sites.reserve(from,1,claims,third,random,2));
        claims.release(site.salt(),LooseSpots.LICK,first);
        assertTrue(bank.sites.reserve(from,1,claims,third,random,3).scrape());
    }

    @Test void rockShelfLayeredSaltAndVerticalFacesUseDifferentTrunkHeights() {
        var bank=new Bank();
        for(float scale:new float[]{1,1.15F}) {
            bank.changes.clear();
            bank.changes.put(p.below(),bank.rock.defaultBlockState());
            var shelf=bank.sites.plan(p.below(),from,scale);
            assertNotNull(shelf);
            assertEquals(Vec3.atBottomCenterOf(p),shelf.contact());
            assertEquals(2.7*scale,shelf.stand().distanceTo(shelf.contact()),1e-5);
            assertTrue(shelf.reached(shelf.stand()));
            assertFalse(shelf.reached(shelf.stand().add(0,1,0)));
            assertFalse(shelf.reached(shelf.stand().add(.4,0,0)));
            assertEquals(scale==1?3:4,shelf.height());

            for(int n=1;n<=8;n++) {
                bank.changes.put(p,bank.pile.defaultBlockState().setValue(SnowLayerBlock.LAYERS,n));
                var pile=bank.sites.plan(p,from,scale);
                assertNotNull(pile);
                assertEquals(Math.min(.5,n/8D),pile.contact().y-64,.001);
                assertEquals(p.getX(),pile.contact().x,.001);
                assertTrue(bank.sites.valid(pile));
            }
            bank.changes.put(p.above(),bank.rock.defaultBlockState());
            bank.changes.put(p.above(2),Blocks.STONE.defaultBlockState());
            var face=bank.sites.plan(p.above(),from,scale);
            assertNotNull(face);
            assertEquals(65.5,face.contact().y);
            assertEquals(p.getX(),face.contact().x,.001);
            assertEquals(3.4*scale,face.contact().x-face.stand().x,1e-5);
            bank.changes.put(p.above(),Blocks.STONE.defaultBlockState());
            assertFalse(bank.sites.valid(face));
        }
    }

    @Test void noSaltNoVisitAndOnlyLoadedCellsAreRead() {
        var bank=new Bank();
        var claims=new Spots.Claims();
        var id=new UUID(1,2);
        var random=RandomSource.create(36);
        bank.unloaded.add(p);
        bank.changes.put(p,bank.rock.defaultBlockState());
        assertNull(bank.sites.reserve(from,1,claims,id,random,20));
        assertTrue(bank.reads<=4*7*7*3);
        assertEquals(0,claims.size());
        bank.unloaded.clear();
        for(Block other:new Block[]{Blocks.STONE,Blocks.SAND,Blocks.QUARTZ_BLOCK,Blocks.WATER}) {
            bank.changes.put(p,other.defaultBlockState());
            assertNull(bank.sites.reserve(from,1,claims,id,random,80));
        }
    }

    @Test void changedBlockedOrBuriedSitesAndUnsafeFootingCancel() {
        var bank=new Bank();
        bank.changes.put(p,bank.rock.defaultBlockState());
        var target=bank.sites.plan(p,from,1.15F);
        assertNotNull(target);
        var foot=BlockPos.containing(target.stand());
        bank.changes.put(foot.above(3),Blocks.STONE.defaultBlockState());
        assertFalse(bank.sites.valid(target),"bull's headroom");
        bank.changes.remove(foot.above(3));
        bank.changes.put(foot.below(),Blocks.MAGMA_BLOCK.defaultBlockState());
        assertFalse(bank.sites.valid(target));
        bank.changes.remove(foot.below());
        bank.unloaded.add(foot);
        assertFalse(bank.sites.valid(target));
        bank.unloaded.clear();
        bank.changes.put(p.west(),Blocks.STONE.defaultBlockState());
        assertFalse(bank.sites.valid(target),"trunk blocked");
        bank.changes.clear();
        bank.changes.put(p.below(),bank.rock.defaultBlockState());
        bank.changes.put(p,Blocks.STONE.defaultBlockState());
        assertNull(bank.sites.plan(p.below(),from,1));
        bank.changes.put(p,Blocks.WATER.defaultBlockState());
        assertNull(bank.sites.plan(p.below(),from,1));
    }

    @Test void sharedLickCanBeClaimedOnceAndBlockedApproachesDoNotLeakClaims() {
        var bank=new Bank();
        bank.changes.put(p,bank.pile.defaultBlockState());
        var claims=new Spots.Claims();
        var a=new UUID(1,2);
        var b=new UUID(1,3);
        var random=RandomSource.create(438);
        assertNotNull(bank.sites.reserve(from,1,claims,a,random,0));
        assertNull(bank.sites.reserve(from,1,claims,b,random,1));
        assertTrue(claims.refresh(p,LooseSpots.LICK,a,20));
        claims.release(p,LooseSpots.LICK,a);
        for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL)
            bank.changes.put(p.relative(side),Blocks.STONE.defaultBlockState());
        assertNull(bank.sites.reserve(from,1,claims,b,random,30));
        assertEquals(0,claims.size());
        bank.changes.remove(p.west());
        assertNotNull(bank.sites.reserve(from,1,claims,b,random,40));
    }

    @Test void unavailableCellsCannotFillTheCandidateListAheadOfAReachablePile() {
        var bank=new Bank();
        var claims=new Spots.Claims();
        var id=new UUID(1,2);
        var other=new UUID(1,3);
        var origin=BlockPos.containing(from);
        for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {
            var salt=origin.offset(x,-1,z);
            bank.changes.put(salt,bank.rock.defaultBlockState());
            claims.claim(salt,LooseSpots.LICK,other,1,0);
        }
        bank.changes.put(p,bank.pile.defaultBlockState());
        var chosen=bank.sites.reserve(from,1,claims,id,RandomSource.create(90),10);
        assertNotNull(chosen);
        assertEquals(p,chosen.salt());
    }

    @Test void lastStepsSettleBesideTheSaltOrGiveUpIfBlocked() {
        var bank=new Bank();
        bank.changes.put(p,bank.pile.defaultBlockState());
        var site=bank.sites.plan(p,from,1.15F);
        assertNotNull(site);
        class Feet implements Spots.Mover {
            Vec3 feet=from;
            boolean stuck;
            @Override public Vec3 position() {return feet;}
            @Override public boolean navigationDone() {return true;}
            @Override public void pathTo(BlockPos b,double speed) {fail("already on the last approach");}
            @Override public void stopPath() {}
            @Override public void steerTo(Vec3 target,double speed) {
                if(!stuck) feet=feet.lerp(target,.25*speed);
            }
        }
        var feet=new Feet();
        var walk=Spots.approach(feet,site.stand(),Elephant.WALK);
        for(int i=0;i<20;i++) walk.tick();
        assertEquals(Spots.State.ARRIVED,walk.state());
        assertTrue(site.reached(feet.position()));
        feet.feet=from;
        feet.stuck=true;
        var blocked=Spots.approach(feet,site.stand(),Elephant.WALK);
        for(int i=0;i<100;i++) blocked.tick();
        assertEquals(Spots.State.GAVE_UP,blocked.state());
        assertFalse(site.reached(feet.position()));
    }

    @Test void activeWorkAndCalvesNeverDisplaySaltEvenWithALateTick() {
        var idle=Elephant.Work.IDLE;
        assertEquals(Elephant.Work.SALT,Elephant.withSalt(idle,0,false));
        assertEquals(idle,Elephant.withSalt(idle,-1,false));
        assertEquals(idle,Elephant.withSalt(idle,ElephantSaltGoal.DURATION,false));
        assertEquals(idle,Elephant.withSalt(idle,16,true));
        for(var work:Elephant.Work.values()) if(work!=idle)
            assertEquals(work,Elephant.withSalt(work,16,false));
    }

    @Test void calvesDistressWaterAndHigherPriorityNeedsPreventLicking() {
        var none=Mind.Need.NONE;
        assertTrue(ElephantSaltGoal.eligible(false,true,true,true,none,Doing.IDLE));
        assertFalse(ElephantSaltGoal.eligible(true,true,true,true,none,Doing.IDLE));
        assertFalse(ElephantSaltGoal.eligible(false,false,true,true,none,Doing.IDLE));
        assertFalse(ElephantSaltGoal.eligible(false,true,false,true,none,Doing.IDLE));
        assertFalse(ElephantSaltGoal.eligible(false,true,true,false,none,Doing.IDLE));
        for(var need:new Mind.Need[]{Mind.Need.SAFETY,Mind.Need.THIRST,Mind.Need.REST})
            assertFalse(ElephantSaltGoal.eligible(false,true,true,true,need,Doing.IDLE));
        for(Doing doing:Doing.values()) if(doing!=Doing.IDLE)
            assertFalse(ElephantSaltGoal.eligible(false,true,true,true,none,doing));
        assertEquals(2,java.util.stream.IntStream.range(0,ElephantSaltGoal.DURATION).filter(ElephantSaltGoal::pulse).count());
    }
}
