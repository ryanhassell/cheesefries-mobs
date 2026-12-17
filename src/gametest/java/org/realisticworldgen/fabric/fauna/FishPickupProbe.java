package org.realisticworldgen.fabric.fauna;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Use the actual survival interaction and ensure invalid items remain untouched. */
public final class FishPickupProbe {
    private FishPickupProbe() {}

    private static void attempt(ServerPlayer player,AbstractFish fish,Item held,Item expected) {
        var hand=InteractionHand.MAIN_HAND;
        var stack=new ItemStack(held);
        player.setItemInHand(hand,stack);
        boolean success=fish.interact(player,hand,net.minecraft.world.phys.Vec3.ZERO).consumesAction();
        var result=player.getItemInHand(hand);
        if(expected==null) {
            if(success||fish.isRemoved()||result!=stack||result.getCount()!=1)
                throw new AssertionError("Unexpected pickup "+fish.getType()+" with "+held);
        } else if(!success||!fish.isRemoved()||!result.is(expected))
            throw new AssertionError("Failed pickup "+fish.getType()+" with "+held);
    }

    private static void check(ServerPlayer player,AbstractFish fish,Item expected) {
        fish.setNoAi(true);
        fish.setPos(player.getX()+1,player.getY(),player.getZ());
        if(!player.level().addFreshEntity(fish)) throw new AssertionError("Fish spawn");
        try {
            if(fish instanceof Catfish catfish) {
                catfish.setSize(CatfishRules.GIANT_MIN);
                attempt(player,fish,Items.WATER_BUCKET,null);
                catfish.setSize(1F);
            }
            if(fish instanceof Sturgeon sturgeon) {
                sturgeon.setSize(SturgeonRules.OLD_SCALE);
                attempt(player,fish,Items.WATER_BUCKET,null);
                sturgeon.setSize(.8F);
            }
            attempt(player,fish,Items.BUCKET,null);
            attempt(player,fish,Items.STICK,null);
            attempt(player,fish,Items.WATER_BUCKET,expected);
        } finally {
            if(!fish.isRemoved()) fish.discard();
        }
    }

    public static void check(ServerPlayer player) {
        var original=player.getItemInHand(InteractionHand.MAIN_HAND);
        var level=player.level();
        try {
            check(player,CatfishContent.CATFISH.create(level,EntitySpawnReason.COMMAND),CatfishContent.BUCKET_OF_CATFISH);
            check(player,PikeContent.PIKE.create(level,EntitySpawnReason.COMMAND),PikeContent.BUCKET_OF_PIKE);
            check(player,SturgeonContent.STURGEON.create(level,EntitySpawnReason.COMMAND),SturgeonContent.BUCKET_OF_STURGEON);
        } finally {
            player.setItemInHand(InteractionHand.MAIN_HAND,original);
        }
    }
}
