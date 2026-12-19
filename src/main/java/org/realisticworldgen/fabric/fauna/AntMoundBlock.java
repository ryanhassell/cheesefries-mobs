package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class AntMoundBlock extends Block {
    public static final IntegerProperty GARNETS=IntegerProperty.create("garnets",0,3);
    private static final VoxelShape SHAPE=Block.box(0,0,0,16,2,16);

    public AntMoundBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(GARNETS,0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {builder.add(GARNETS);}
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {return SHAPE;}
    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP);
    }
    @Override protected BlockState updateShape(BlockState state,LevelReader level,ScheduledTickAccess ticks,BlockPos pos,
            Direction direction,BlockPos neighbourPos,BlockState neighbour,RandomSource random) {
        return state.canSurvive(level,pos)?state:Blocks.AIR.defaultBlockState();
    }
    @Override public void stepOn(Level level,BlockPos pos,BlockState state,Entity entity) {
        if(level instanceof ServerLevel server&&level.getDifficulty()!=Difficulty.PEACEFUL
                &&entity instanceof Player player&&!player.isSpectator()&&!player.isCreative()&&player.tickCount%20==0)
            player.hurtServer(server,level.damageSources().cactus(),1F);
        super.stepOn(level,pos,state,entity);
    }
}
