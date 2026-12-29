package org.realisticworldgen.fabric.fauna;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdContent;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdSeason;
import org.realisticworldgen.fabric.bird.NestClaims;
import org.realisticworldgen.fabric.bird.NestLedger;
import org.realisticworldgen.fabric.bird.WallNestBlock;

/** MB-54. A side-lit karst lip, a sealed cup and a Survival player's sheltered cup.
 *  Only the flock clock is stepped by hand. All blocks, claims, movement and interactions use the test level. */
public class SwiftletRoostGameTests {
    @GameTest(skyAccess=true,maxTicks=440)
    public void swiftletsReturnToTheOpenCup(GameTestHelper h) {
        var level=h.getLevel();
        // Above the stock template. One stone ceiling, six free cells below and open sky four east.
        var home=h.absolutePos(new BlockPos(3,62,3));
        var east=home.east(2).below(2);
        var west=home.west(2).below(2);
        var floor=home.south().below(4);
        var cells=List.of(home.above(),east.above(3),west.above(3),floor,east.east(),west.west(),
                west.east(),west,east,east.west());
        for(var p:cells) h.assertTrue(level.getBlockState(p).isAir(),"clear fixture at "+p);
        for(var p:List.of(home.above(),east.east(),west.west())) level.setBlockAndUpdate(p,Blocks.CALCITE.defaultBlockState());
        for(var p:List.of(east.above(3),west.above(3),floor,west.east())) level.setBlockAndUpdate(p,Blocks.CLAY.defaultBlockState());
        level.setBlockAndUpdate(west,BirdContent.WALL_NEST.defaultBlockState().setValue(WallNestBlock.FACING,Direction.WEST));
        awaitRoof(h,home,cells,100);
    }

    private static void awaitRoof(GameTestHelper h,BlockPos home,List<BlockPos> cells,int left) {
        var level=h.getLevel();
        var cup=home.east(2).below(2);
        var closed=home.west(2).below(2);
        // The test server can run many ticks between light updates, especially on a chunk edge.
        boolean ready=!level.canSeeSky(home)&&!level.canSeeSky(cup)&&!level.canSeeSky(closed)&&level.canSeeSky(home.east(4));
        if(!ready&&left>0) {
            level.getChunkSource().getLightEngine().tryScheduleUpdate();
            h.runAfterDelay(4,()->awaitRoof(h,home,cells,left-1));
            return;
        }
        try {
            h.assertTrue(ready,"sky at ceiling, east cup, west cup, mouth: "+level.canSeeSky(home)+", "
                    +level.canSeeSky(cup)+", "+level.canSeeSky(closed)+", "+level.canSeeSky(home.east(4)));
            h.assertTrue(BirdSeason.nesting(level,home),"breeding season");
            visit(h,home,cup,closed);
        } finally {
            for(var p:cells.reversed()) level.setBlockAndUpdate(p,Blocks.AIR.defaultBlockState());
        }
        h.succeed();
    }

    private static void visit(GameTestHelper h,BlockPos home,BlockPos cup,BlockPos closed) {
        var level=h.getLevel();
        // makeMockServerPlayerInLevel always reports Creative, even after changing its abilities.
        var server=level.getServer();
        var players=server.getPlayerList();
        var profile=new GameProfile(UUID.randomUUID(),"CupWatcher");
        var login=CommonListenerCookie.createInitial(profile,false);
        var player=new ServerPlayer(server,level,profile,login.clientInformation());
        var connection=new Connection(PacketFlow.SERVERBOUND);
        var channel=new EmbeddedChannel(connection);
        try {
            players.placeNewPlayer(connection,player,login);
            player.setGameMode(GameType.SURVIVAL);
            h.assertTrue(level.players().contains(player)&&player.gameMode()==GameType.SURVIVAL
                    &&!player.getAbilities().instabuild,"ordinary Survival observer");
            clutch(h,home,cup,closed,player);
        } finally {
            try {if(players.getPlayer(player.getUUID())==player) players.remove(player);}
            finally {channel.finishAndReleaseAll();}
        }
    }

    private static void clutch(GameTestHelper h,BlockPos home,BlockPos cup,BlockPos closed,ServerPlayer player) {
        var level=h.getLevel();
        player.snapTo(Vec3.atBottomCenterOf(home.south().below(3)));
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(BirdContent.WALL_NEST));
        use(h,player,cup.east(),Vec3.atCenterOf(cup.east()));
        var empty=level.getBlockState(cup);
        h.assertTrue(player.getMainHandItem().isEmpty()&&SwiftletCups.emptyCup(empty)
                &&empty.getValue(WallNestBlock.FACING)==Direction.EAST,"one cup placed against the east wall");
        var flock=SwiftletContent.CAVE_SWIFTLET.create(level,EntitySpawnReason.NATURAL);
        h.assertTrue(flock!=null,"registered swiftlet flock");
        flock.setKind(SwiftletPlan.Kind.DAY);
        flock.setCount(SwiftletPlan.DAY_MIN);
        flock.snapTo(Vec3.atBottomCenterOf(home));
        flock.getRandom().setSeed(847L);
        try {
            h.assertTrue(level.addFreshEntity(flock),"flock added");
            flock.serverStep();
            h.assertTrue(home.equals(flock.roostCell())&&flock.way()!=null&&flock.mode()==BirdFlock.Mode.ROOST,"found ceiling and mouth");
            h.assertFalse(flock.nests().contains(closed),"flock adopted the cup behind the clay barrier");
            h.assertTrue(level.getBlockState(cup)==empty&&flock.nests().equals(List.of(cup))&&NestClaims.claimed(level,cup)
                    &&!NestClaims.claimed(level,closed),"only the open cup was adopted");

            advance(flock,SwiftletCups.EVERY-1);
            h.assertTrue(level.getBlockState(cup)==empty,"adoption alone must not add an egg");
            advance(flock,1);
            var single=level.getBlockState(cup);
            h.assertTrue(single==empty.setValue(WallNestBlock.EGGS,1),"first egg at the first laying duty");
            h.assertTrue(level.setBlockAndUpdate(cup.west(),Blocks.CLAY.defaultBlockState()),"sealed front");
            advance(flock,SwiftletCups.EVERY);
            h.assertTrue(level.getBlockState(cup)==single&&flock.nests().equals(List.of(cup)),"no second egg through clay");

            flock.startWheel(player.getX(),player.getZ());
            h.assertTrue(flock.mode()==BirdFlock.Mode.STREAM,"startle flight");
            double far=0;
            var anchor=Vec3.atBottomCenterOf(home);
            for(int i=0;i<320&&flock.mode()==BirdFlock.Mode.STREAM;i++) {
                advance(flock,1);
                far=Math.max(far,flock.position().distanceToSqr(anchor));
            }
            h.assertTrue(far>1&&flock.mode()==BirdFlock.Mode.ROOST&&flock.position().equals(anchor)
                    &&flock.roostClaimsHeld(home),"left and returned to the same ceiling");
            h.assertTrue(level.getBlockState(cup)==single,"clutch stayed intact");

            h.assertTrue(level.setBlockAndUpdate(cup.west(),Blocks.AIR.defaultBlockState()),"cleared front");
            advance(flock,SwiftletCups.EVERY);
            h.assertTrue(level.getBlockState(cup)==empty.setValue(WallNestBlock.EGGS,2)
                    &&SwiftletCups.emptyCup(level.getBlockState(closed)),"second egg only after reopening");
            use(h,player,cup,Vec3.atBottomCenterOf(cup).add(.3,.32,0));
            var egg=player.getMainHandItem();
            h.assertTrue(level.getBlockState(cup)==single&&player.getInventory().countItem(BirdContent.BIRD_EGG)==1
                    &&egg.is(BirdContent.BIRD_EGG)&&BirdEggs.speciesOf(egg)==BirdEggs.Species.CAVE_SWIFTLET,
                    "one swiftlet egg in hand and one still in the cup");
            h.assertTrue(flock.nests().contains(cup)&&leavesSiteBehind(flock,level.getServer().getLevel(Level.NETHER)),
                    "transfer kept the flock but left its ceiling and cups in the original level");
            h.assertTrue(flock.roostClaimsHeld(home)&&NestClaims.claimed(level,cup),"copying did not release the original claims");
        } finally {
            for(var p:flock.nests()) {
                NestClaims.release(level,p,flock.getUUID(),null);
                NestLedger.of(level).remove(p);
            }
            flock.discard();
            player.getInventory().clearContent();
        }
    }

    // Exercise the engine's transfer copy without inserting another entity or loading a destination chunk.
    static boolean leavesSiteBehind(SwiftletFlock flock,ServerLevel away) {
        if(away==null) return false;
        var moved=SwiftletContent.CAVE_SWIFTLET.create(away,EntitySpawnReason.DIMENSION_TRAVEL);
        if(moved==null) return false;
        moved.restoreFrom(flock);
        return moved.getUUID().equals(flock.getUUID())&&moved.kind()==flock.kind()&&moved.count()==flock.count()
                &&moved.mode()==BirdFlock.Mode.WHEEL&&moved.roostCell()==null&&moved.nests().isEmpty()&&!moved.planned();
    }

    private static void advance(SwiftletFlock flock,int steps) {
        for(int i=0;i<steps;i++) {
            flock.tickCount++;
            flock.serverStep();
        }
    }

    private static void use(GameTestHelper h,ServerPlayer player,BlockPos target,Vec3 point) {
        var level=h.getLevel();
        player.lookAt(EntityAnchorArgument.Anchor.EYES,point);
        var hit=level.clip(new ClipContext(player.getEyePosition(),point,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
        h.assertTrue(hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK&&target.equals(hit.getBlockPos())
                &&player.isWithinBlockInteractionRange(target,0),"first hit in reach at "+target);
        h.assertTrue(player.gameMode.useItemOn(player,level,player.getMainHandItem(),InteractionHand.MAIN_HAND,hit)
                .consumesAction(),"Survival use at "+target);
    }
}
