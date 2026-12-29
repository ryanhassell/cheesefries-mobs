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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdContent;
import org.realisticworldgen.fabric.bird.BirdSeason;
import org.realisticworldgen.fabric.bird.EggClock;
import org.realisticworldgen.fabric.bird.LevelClock;
import org.realisticworldgen.fabric.bird.NestClaims;
import org.realisticworldgen.fabric.bird.NestGen;
import org.realisticworldgen.fabric.bird.NestLedger;
import org.realisticworldgen.fabric.bird.WallNestBlock;

/** MB-54. A kept swiftlet cup and a neighbouring wild clutch share one small ceiling. */
public class SwiftletClutchGameTests {
    @GameTest(skyAccess=true,maxTicks=1240)
    public void roostingParentsHelpOnlyTheirOwnOpenCup(GameTestHelper h) {
        var level=h.getLevel();
        // A south-backed cup one down, east and north of a calcite roost, as in the Medium 847 cave.
        var roost=h.absolutePos(new BlockPos(3,26,3));
        var cup=roost.east().north().below();
        var wild=roost.west().north().below();
        var floor=cup.north(2).below(2);
        var cells=List.of(roost.above(),cup.south(),wild.south(),floor,cup.above(2),wild.above(2),cup.north(),cup,wild);
        for(var p:cells) h.assertTrue(level.getBlockState(p).isAir(),"clear fixture "+p);
        for(var p:List.of(roost.above(),cup.south(),wild.south()))
            h.assertTrue(level.setBlockAndUpdate(p,Blocks.CALCITE.defaultBlockState()),"calcite at "+p);
        for(var p:List.of(floor,cup.above(2),wild.above(2)))
            h.assertTrue(level.setBlockAndUpdate(p,Blocks.CLAY.defaultBlockState()),"clay at "+p);
        waitForLight(h,roost,cells,300);
    }

    private static void waitForLight(GameTestHelper h,BlockPos home,List<BlockPos> cells,int left) {
        var level=h.getLevel();
        var cup=home.east().north().below();
        var wild=home.west().north().below();
        boolean ready=!level.canSeeSky(home)&&!level.canSeeSky(cup)&&!level.canSeeSky(wild)
                &&level.canSeeSky(home.east(4));
        if(!ready&&left>0) {
            var light=level.getChunkSource().getLightEngine();
            if(left%20==0) for(var p:List.of(home,cup.above(),wild.above())) {
                light.checkBlock(p.above());
                light.checkBlock(p);
            }
            light.tryScheduleUpdate();
            h.runAfterDelay(4,()->waitForLight(h,home,cells,left-1));
            return;
        }
        try {
            h.assertTrue(ready,"skylight at roost, adopted cup, wild cup and opening: "+level.canSeeSky(home)
                    +", "+level.canSeeSky(cup)+", "+level.canSeeSky(wild)+", "+level.canSeeSky(home.east(4)));
            h.assertTrue(BirdSeason.nesting(level,home),"breeding season");
            checkClutch(h,home,cup,wild);
        } finally {
            for(var p:cells.reversed()) level.setBlockAndUpdate(p,Blocks.AIR.defaultBlockState());
            for(var p:List.of(cup,wild)) NestLedger.of(level).remove(p);
        }
        h.succeed();
    }

    // Draw between the lone and attended thresholds for the requested stage.
    private static void tick(GameTestHelper h,BlockPos cup,int stage,int expected) {
        var level=h.getLevel();
        var state=level.getBlockState(cup);
        h.assertTrue(state.isRandomlyTicking()&&state.getValue(WallNestBlock.HATCH)==stage,"live cup stage "+stage);
        boolean young=stage==EggClock.NESTLINGS;
        long seed=young?5412L:4640L;
        double scale=young?EggClock.FLEDGE_SHARE:1;
        double roll=RandomSource.create(seed).nextDouble();
        h.assertTrue(roll>=EggClock.P_LONE*scale&&roll<EggClock.P_SAT*scale,"attended-only roll");
        state.randomTick(level,cup,RandomSource.create(seed));
        h.assertTrue(level.getBlockState(cup).getValue(WallNestBlock.HATCH)==expected,
                "swiftlet attendance expected stage "+expected+" from "+stage+" at "+cup+" on roll "+roll);
    }

    private static void checkClutch(GameTestHelper h,BlockPos home,BlockPos cup,BlockPos wild) {
        var level=h.getLevel();
        // Place after lighting so no ambient random tick can advance the wild clutch first.
        for(var p:List.of(cup,wild)) {
            var state=NestGen.cup(Direction.SOUTH,RandomSource.create(p.equals(cup)?4128:0),s->LevelClock.chickType(s)!=null);
            level.setBlockAndUpdate(p,state);
        }
        var empty=level.getBlockState(cup);
        h.assertTrue(SwiftletCups.emptyCup(empty)&&level.getBlockState(wild).getValue(WallNestBlock.EGGS)==2,"wild cups");
        var flock=SwiftletContent.CAVE_SWIFTLET.create(level,EntitySpawnReason.NATURAL);
        h.assertTrue(flock!=null,"registered day flock");
        flock.setKind(SwiftletPlan.Kind.DAY);
        flock.setCount(SwiftletPlan.DAY_MIN);
        flock.snapTo(Vec3.atBottomCenterOf(home));
        flock.getRandom().setSeed(847L);
        var id=flock.getUUID();
        try {
            h.assertTrue(level.addFreshEntity(flock),"flock added");
            flock.serverStep();
            h.assertTrue(home.equals(flock.roostCell())&&flock.mode()==BirdFlock.Mode.ROOST
                    &&flock.nests().equals(List.of(cup))&&NestClaims.claimed(level,cup),"day flock adopted the empty cup");
            for(int i=0;i<2;i++) {
                flock.tickCount+=SwiftletCups.EVERY;
                flock.serverStep();
            }
            h.assertTrue(level.getBlockState(cup)==empty.setValue(WallNestBlock.EGGS,2),"two eggs laid");
            // A second clutch in the same parent box has no attendant and still progresses on its own roll.
            tick(h,wild,0,0);
            level.getBlockState(wild).randomTick(level,wild,RandomSource.create(5289L));
            h.assertTrue(level.getBlockState(wild).getValue(WallNestBlock.HATCH)==1,"unattended roll still works");
            level.setBlockAndUpdate(cup.north(),Blocks.CLAY.defaultBlockState());
            tick(h,cup,0,0);
            level.setBlockAndUpdate(cup.north(),Blocks.AIR.defaultBlockState());
            NestClaims.release(level,cup,id,null);
            tick(h,cup,0,0);
            h.assertFalse(NestClaims.claimed(level,cup),"no claim created by the clock");
            var other=UUID.randomUUID();
            h.assertTrue(NestClaims.claim(level,cup,other,null),"another owner");
            try {tick(h,cup,0,0);} finally {NestClaims.release(level,cup,other,null);}
            h.assertTrue(NestClaims.claim(level,cup,id,null),"own cup again");
            tick(h,cup,0,1);
            flock.startWheel(home.getX()+1,home.getZ());
            h.assertTrue(flock.mode()==BirdFlock.Mode.STREAM,"disturbed but still next to the cup");
            tick(h,cup,1,1);
            for(int i=0;i<320&&flock.mode()==BirdFlock.Mode.STREAM;i++) {
                flock.tickCount++;
                flock.serverStep();
            }
            h.assertTrue(flock.mode()==BirdFlock.Mode.ROOST&&home.equals(flock.blockPosition()),"back at the ceiling");
            tick(h,cup,1,2);
            tick(h,cup,2,EggClock.NESTLINGS);
            checkNestlings(h,cup);
            int before=flock.count();
            tick(h,cup,EggClock.NESTLINGS,0);
            h.assertTrue(flock.count()==before+2&&level.getBlockState(cup)==empty&&!empty.isRandomlyTicking(),
                    "both young joined the flock and the cup is reusable");
        } finally {
            for(var p:flock.nests()) {
                NestClaims.release(level,p,id,null);
                NestLedger.of(level).remove(p);
            }
            flock.discard();
        }
    }

    private static void checkNestlings(GameTestHelper h,BlockPos cup) {
        var level=h.getLevel();
        var server=level.getServer();
        var players=server.getPlayerList();
        var profile=new GameProfile(UUID.randomUUID(),"NestWatcher");
        var login=CommonListenerCookie.createInitial(profile,false);
        var player=new ServerPlayer(server,level,profile,login.clientInformation());
        var connection=new Connection(PacketFlow.SERVERBOUND);
        var channel=new EmbeddedChannel(connection);
        try {
            players.placeNewPlayer(connection,player,login);
            player.setGameMode(GameType.SURVIVAL);
            player.snapTo(Vec3.atBottomCenterOf(cup.north(2).below()));
            var target=Vec3.atBottomCenterOf(cup).add(0,.32,.3);
            player.lookAt(EntityAnchorArgument.Anchor.EYES,target);
            var hit=level.clip(new ClipContext(player.getEyePosition(),target,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
            var state=level.getBlockState(cup);
            h.assertTrue(hit.getType()==HitResult.Type.BLOCK&&hit.getBlockPos().equals(cup)
                    &&player.isWithinBlockInteractionRange(cup,0)&&!player.getAbilities().instabuild
                    &&player.getMainHandItem().isEmpty()&&state.getValue(WallNestBlock.EGGS)==2,"Survival reach to both nestlings");
            h.assertTrue(player.gameMode.useItemOn(player,level,player.getMainHandItem(),InteractionHand.MAIN_HAND,hit).consumesAction()
                    &&level.getBlockState(cup)==state&&player.getInventory().countItem(BirdContent.BIRD_EGG)==0,
                    "nestlings cannot be taken as eggs");
        } finally {
            try {if(players.getPlayer(player.getUUID())==player) players.remove(player);}
            finally {channel.finishAndReleaseAll();}
        }
    }
}
