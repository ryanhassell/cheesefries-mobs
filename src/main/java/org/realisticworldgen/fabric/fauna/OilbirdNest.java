package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.realisticworldgen.fabric.bird.BirdSeason;
import org.realisticworldgen.fabric.mob.NaturalSite;

/** One shelf per colony. The block itself remembers a brood across unloads.
 *  Only an empty, fledged nest contains a single chance at a scrap of fat. */
public final class OilbirdNest extends Block {
    public static final int EGG=0,CRACK=1,CHICK=2,FLEDGED=3,SPENT=4;
    public static final IntegerProperty STAGE=IntegerProperty.create("stage",EGG,SPENT);
    private static final NaturalSite.Quota QUOTA=new NaturalSite.Quota("oilbird",1,8);
    private static final VoxelShape SHAPE=box(2,0,2,14,4,14);
    public OilbirdNest(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(STAGE,EGG));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(STAGE);
    }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return SHAPE;
    }
    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP);
    }
    @Override protected BlockState updateShape(BlockState state,LevelReader level,ScheduledTickAccess ticks,
            BlockPos pos,Direction side,BlockPos neighbourPos,BlockState neighbour,RandomSource random) {
        return state.canSurvive(level,pos)?state:Blocks.AIR.defaultBlockState();
    }
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        int stage=state.getValue(STAGE);
        if(stage==FLEDGED||!level.hasChunkAt(pos)||level.getBlockState(pos)!=state)return;
        boolean changed=stage==SPENT?level.removeBlock(pos,false)
                :level.setBlockAndUpdate(pos,state.setValue(STAGE,stage+1));
        if(!changed) {
            // A denied transition leaves the same brood waiting. Only a committed one can add a bird.
            if(level.getBlockState(pos)==state)level.scheduleTick(pos,this,2000);
            return;
        }
        if(stage==SPENT)return;
        if(stage==CHICK) {
            var nearby=level.getEntitiesOfClass(CaveColony.class,new net.minecraft.world.phys.AABB(pos).inflate(16),
                    c->!c.bats()&&c.mode()==BirdFlock.Mode.ROOST);
            if(!nearby.isEmpty())nearby.getFirst().fledge(1);
        } else level.scheduleTick(pos,this,stage==EGG?2000:12000);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if(state.getValue(STAGE)!=FLEDGED||!player.mayBuild()||player.isSpectator()||!player.isAlive()
                ||player.level()!=level||!level.hasChunkAt(pos)||level.getBlockState(pos)!=state)return InteractionResult.PASS;
        if(level instanceof ServerLevel server) {
            if(!server.mayInteract(player,pos)||!server.setBlockAndUpdate(pos,state.setValue(STAGE,SPENT)))return InteractionResult.PASS;
            server.scheduleTick(pos,this,24000);
            // A successful scrape belongs to the player even when block drops are disabled.
            if(server.getRandom().nextBoolean())player.getInventory().placeItemBackInInventory(
                    new ItemStack(CaveColonyContent.FAT),true,Prediction.SERVER_ONLY);
        }
        return InteractionResult.SUCCESS;
    }

    /** Look from inside the room outwards. A shelf has rock behind and open air off its lip. */
    static BlockPos shelf(ServerLevel level,BlockPos center) {
        BlockPos best=null;
        int checks=0;
        for(var p:BlockPos.withinManhattan(center,18)) {
            if(!level.hasChunkAt(p))continue;
            var state=level.getBlockState(p);
            if(state.is(CaveColonyContent.NEST))return p.immutable();
            if(best!=null||!state.isAir()||!level.isEmptyBlock(p.above())||!level.getBlockState(p.below()).isFaceSturdy(level,p.below(),Direction.UP))continue;
            boolean ledge=false;
            for(var dir:Direction.Plane.HORIZONTAL) {
                var front=p.relative(dir);
                var back=p.relative(dir.getOpposite());
                if(level.hasChunkAt(front)&&level.hasChunkAt(back)&&level.isEmptyBlock(front.below())&&level.isEmptyBlock(front)
                        &&level.getBlockState(back.below()).isFaceSturdy(level,back.below(),Direction.UP)) {ledge=true;break;}
            }
            if(ledge&&++checks<=32&&NaturalSite.check(level,p,QUOTA).ok())best=p.immutable();
        }
        return best;
    }
    public static BlockPos tend(ServerLevel level,BlockPos center) {
        if(!NaturalSite.griefing(level)||!BirdSeason.nesting(level,center))return null;
        var p=shelf(level,center);
        if(p==null||level.getBlockState(p).is(CaveColonyContent.NEST))return p;
        if(!NaturalSite.claim(level,p,QUOTA).ok()||!level.setBlockAndUpdate(p,CaveColonyContent.NEST.defaultBlockState()))return null;
        level.scheduleTick(p,CaveColonyContent.NEST,10000);
        return p;
    }
}
