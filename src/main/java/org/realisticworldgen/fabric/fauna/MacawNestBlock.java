package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.realisticworldgen.fabric.bird.*;
import org.realisticworldgen.fabric.mob.NaturalSite;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;
import static org.realisticworldgen.fabric.wood.TreeHollowBlock.*;

/** A single clutch in a vacant tree. Keep brood stages off the general-purpose hollow state table. */
public final class MacawNestBlock extends Block {
    public static final IntegerProperty STAGE=IntegerProperty.create("stage",0,3);
    private static final NaturalSite.Quota QUOTA=new NaturalSite.Quota("macaw_hollow",1,6);
    public MacawNestBlock(Properties properties) {super(properties);}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(FACING,WOOD,BARE,STAGE);
    }
    private static BlockState trunk(BlockState state,BlockState target) {
        return target.setValue(FACING,state.getValue(FACING)).setValue(WOOD,state.getValue(WOOD))
                .setValue(BARE,state.getValue(BARE));
    }
    static BlockState original(BlockState state) {
        return trunk(state,org.realisticworldgen.fabric.wood.WoodlandContent.TREE_HOLLOW.defaultBlockState());
    }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos at,CollisionContext ctx) {
        return original(state).getShape(level,at,ctx);
    }
    public static BlockPos find(ServerLevel level,BlockPos home) {
        var cursor=new BlockPos.MutableBlockPos();
        for(int r=0;r<=10;r++)for(int i=-r;i<=r;i++)for(int j=-r;j<=r;j++) {
            if(Math.max(Math.abs(i),Math.abs(j))!=r)continue;
            if(!level.hasChunkAt(home.offset(i,0,j)))continue;
            for(int y=home.getY()-2;y>=home.getY()-14;y--) {
                cursor.set(home.getX()+i,y,home.getZ()+j);
                if(available(level,cursor))return cursor.immutable();
            }
        }
        return null;
    }
    private static boolean available(ServerLevel level,BlockPos pos) {
        var state=level.getBlockState(pos);
        if(!(state.getBlock() instanceof TreeHollowBlock)||state.getValue(HELD)!=Held.EMPTY)return false;
        var front=pos.relative(state.getValue(FACING));
        return level.hasChunkAt(front)&&level.isEmptyBlock(front);
    }
    public static boolean lay(ServerLevel level,BlockPos pos) {
        if(!level.hasChunkAt(pos)||!available(level,pos)||!NaturalSite.claim(level,pos,QUOTA).ok())return false;
        return level.setBlock(pos,trunk(level.getBlockState(pos),MacawContent.CLUTCH.defaultBlockState()).setValue(STAGE,0),3);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if(state.getValue(STAGE)==3
                ||!level.hasChunkAt(pos)||level.getBlockState(pos)!=state)return InteractionResult.PASS;
        if(level instanceof ServerLevel server&&server.setBlock(pos,original(state),3)) {
            var egg=BirdEggs.egg(BirdEggs.Species.MACAW);
            // Return the harvested egg even when creative inventory is full or block drops are off.
            player.getInventory().placeItemBackInInventory(egg,true,Prediction.SERVER_ONLY);
        }
        return InteractionResult.SUCCESS;
    }
    @Override protected boolean isRandomlyTicking(BlockState state) {return true;}
    @Override protected void randomTick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        var front=pos.relative(state.getValue(FACING));
        if(!level.hasChunkAt(front)||!level.isEmptyBlock(front))return;
        LevelClock.tickBuried(level,pos,random,new EggClock.Site() {
            @Override public BirdEggs.Species species() {return BirdEggs.Species.MACAW;}
            @Override public BirdNestBlock.Kind kind() {return BirdNestBlock.Kind.HOLLOW;}
            @Override public int eggs() {return 1;}
            @Override public int hatch() {return state.getValue(STAGE);}
            @Override public void setHatch(int h) {level.setBlock(pos,state.setValue(STAGE,h),3);}
            @Override public void empty() {level.setBlock(pos,original(state),3);}
            @Override public Vec3 chickSpot(int i,RandomSource random) {return Vec3.atCenterOf(front);}
        });
    }
}
