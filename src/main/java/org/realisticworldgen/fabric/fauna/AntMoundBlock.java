package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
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
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.realisticworldgen.fabric.mob.MobSpawns;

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

    // The roof records the ants' collection at generation. Even a barren pipe can
    // supply grains. Never query buried rock or treat the count as an assay.
    enum Reading {
        PLAIN,GRAINS;

        static Reading at(long seed,BlockPos pos,int grains) {
            var hill=AntHills.candidate(seed,pos.getX()&~15,pos.getZ()&~15);
            if(hill==null||hill.x()!=pos.getX()||hill.z()!=pos.getZ())return null;
            return grains==0?PLAIN:GRAINS;
        }
    }

    @Override protected InteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
            Player player,InteractionHand hand,BlockHitResult hit) {
        if(hand!=InteractionHand.MAIN_HAND||hit.getDirection()!=Direction.UP||level.dimension()!=Level.OVERWORLD
                ||!FaunaLens.held(stack)||player.isShiftKeyDown()
                ||player.isSpectator()||!player.isAlive()||player.isUsingItem()||player.level()!=level
                ||player.getCooldowns().isOnCooldown(stack))
            return super.useItemOn(stack,state,level,pos,player,hand,hit);
        if(level.isClientSide())return InteractionResult.SUCCESS;
        if(!(player instanceof ServerPlayer server)||hit.getType()!=HitResult.Type.BLOCK
                ||!hit.getBlockPos().equals(pos)||!ItemStack.matches(stack,server.getMainHandItem()))return InteractionResult.PASS;
        var roof=FaunaLens.roof(server,pos);
        if(roof==null||!server.level().mayInteract(server,pos)
                ||level.getBlockState(pos)!=state||!level.getBlockState(pos.above()).isAir()
                ||!level.getBlockState(pos.below()).is(Blocks.COARSE_DIRT))
            return InteractionResult.PASS;
        var planet=MobSpawns.planet(level);
        if(planet==null)return InteractionResult.PASS;
        // A carried reference must never turn this trace into an identification test.
        var reading=Reading.at(planet.seed,pos,state.getValue(GARNETS));
        if(reading==null||!FaunaLens.mound(server,roof,reading==Reading.GRAINS))return InteractionResult.PASS;
        server.getCooldowns().addCooldown(stack,12);
        return InteractionResult.SUCCESS;
    }

    @Override public void stepOn(Level level,BlockPos pos,BlockState state,Entity entity) {
        if(level instanceof ServerLevel server&&level.getDifficulty()!=Difficulty.PEACEFUL
                &&entity instanceof Player player&&!player.isSpectator()&&!player.isCreative()&&player.tickCount%20==0)
            player.hurtServer(server,level.damageSources().cactus(),1F);
        super.stepOn(level,pos,state,entity);
    }
}
