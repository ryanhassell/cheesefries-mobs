package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.*;
import org.realisticworldgen.fabric.mob.NaturalSite;

/** A shallow scrape. Stage zero is unoccupied. Stages one through three hold a single buried egg. */
public final class MaleoNestBlock extends Block {
    public static final IntegerProperty STAGE=IntegerProperty.create("stage",0,3);
    static final NaturalSite.Quota QUOTA=new NaturalSite.Quota("maleo_scrape",2,16);

    public MaleoNestBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(STAGE,0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {builder.add(STAGE);}
    @Override protected boolean isRandomlyTicking(BlockState state) {return state.getValue(STAGE)>0;}

    static boolean bury(ServerLevel level,BlockPos pos) {
        if(!MaleoGround.empty(level,pos)||!NaturalSite.claim(level,pos,QUOTA).ok())return false;
        return level.setBlock(pos,level.getBlockState(pos).setValue(STAGE,1),3);
    }

    @Override protected InteractionResult useItemOn(ItemStack hand,BlockState state,Level level,BlockPos pos,
            Player player,InteractionHand slot,BlockHitResult hit) {
        // The soil holds a single egg. Returning one starts the same clock as a fresh clutch.
        if(hand.is(BirdContent.BIRD_EGG)&&BirdEggs.speciesOf(hand)==BirdEggs.Species.MALEO) {
            if(state.getValue(STAGE)!=0||!level.hasChunkAt(pos)||level.getBlockState(pos)!=state
                    ||!level.isEmptyBlock(pos.above()))return InteractionResult.FAIL;
            if(level instanceof ServerLevel server) {
                if(!NestEggInteraction.canDeposit(server,pos,player,slot,hand)||!MaleoGround.empty(server,pos)
                        ||!server.setBlock(pos,state.setValue(STAGE,1),3))return InteractionResult.FAIL;
                hand.consume(1,player);
                server.playSound(null,pos,net.minecraft.sounds.SoundEvents.GRAVEL.placeSound().orElseThrow().value(),
                        net.minecraft.sounds.SoundSource.BLOCKS,.35F,.9F);
                server.gameEvent(player,net.minecraft.world.level.gameevent.GameEvent.BLOCK_CHANGE,pos);
            }
            return InteractionResult.SUCCESS;
        }
        if(!hand.is(Items.BRUSH)||state.getValue(STAGE)==0
                ||!level.hasChunkAt(pos)||level.getBlockState(pos)!=state)return InteractionResult.PASS;
        if(level instanceof ServerLevel server&&server.setBlock(pos,state.setValue(STAGE,0),3)) {
            var egg=BirdEggs.egg(BirdEggs.Species.MALEO);
            // This is a direct harvest. Inventory.add can void overflow in creative.
            player.getInventory().placeItemBackInInventory(egg,true,Prediction.SERVER_ONLY);
            hand.hurtAndBreak(1,player,slot);
            server.playSound(null,pos,net.minecraft.sounds.SoundEvents.GRAVEL.breakSound().orElseThrow().value(),
                    net.minecraft.sounds.SoundSource.BLOCKS,.35F,.9F);
        }
        return InteractionResult.SUCCESS;
    }

    @Override protected void randomTick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        if(state.getValue(STAGE)==0||!level.hasChunkAt(pos)||level.getBlockState(pos)!=state
                ||!level.isEmptyBlock(pos.above()))return;
        var site=new EggClock.Site() {
            @Override public BirdEggs.Species species() {return BirdEggs.Species.MALEO;}
            @Override public BirdNestBlock.Kind kind() {return BirdNestBlock.Kind.SCRAPE;}
            @Override public int eggs() {return 1;}
            @Override public int hatch() {return state.getValue(STAGE)-1;}
            @Override public void setHatch(int hatch) {level.setBlock(pos,state.setValue(STAGE,hatch+1),3);}
            @Override public void empty() {level.setBlock(pos,state.setValue(STAGE,0),3);}
            @Override public Vec3 chickSpot(int index,RandomSource random) {return Vec3.atBottomCenterOf(pos.above());}
        };
        if(site.hatch()==EggClock.VERY_CRACKED)
            MaleoHatch.tick(level,pos,state.setValue(STAGE,0),()->LevelClock.tickBuried(level,pos,random,site));
        else LevelClock.tickBuried(level,pos,random,site);
    }
}
