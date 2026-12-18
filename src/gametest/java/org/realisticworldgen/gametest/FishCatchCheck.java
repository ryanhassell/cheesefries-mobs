package org.realisticworldgen.gametest;

import java.util.Objects;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import org.realisticworldgen.fabric.fauna.AnglerfishContent;
import org.realisticworldgen.fabric.fauna.SculpinContent;
import org.realisticworldgen.fabric.mob.Meat;
import org.realisticworldgen.fabric.mob.OtterPrey;

/** Run on the level thread of a disposable integrated test world, before the next AI tick. */
final class FishCatchCheck {
    private FishCatchCheck() {}

    static void verify(ServerLevel level) {
        var otter=(LivingEntity)Objects.requireNonNull(BuiltInRegistries.ENTITY_TYPE
                .getValue(Identifier.fromNamespaceAndPath("realistic_worldgen","river_otter"))
                .create(level,EntitySpawnReason.COMMAND));
        var player=level.players().getFirst();
        otter.setPos(player.position());
        try {
            for(int scenario=0;scenario<4;scenario++) {
                var fish=Objects.requireNonNull(SculpinContent.SCULPIN.create(level,EntitySpawnReason.COMMAND));
                fish.setPos(player.getX(),player.getY()+3,player.getZ());
                if(!level.addFreshEntity(fish))throw new AssertionError("Sculpin spawn");
                var area=fish.getBoundingBox().inflate(2);
                var before=level.getEntitiesOfClass(ItemEntity.class,area);
                try {
                    var catchItem=OtterPrey.item(fish);
                    if(!catchItem.is(SculpinContent.RAW_SCULPIN)||!Meat.is(catchItem)
                            ||!OtterPrey.isMeal(catchItem)||OtterPrey.eatTicks(catchItem)!=40
                            ||!fish.getBucketItemStack().is(SculpinContent.BUCKET_OF_SCULPIN))
                        throw new AssertionError("Sculpin prey or bucket changed");
                    if(scenario==3) {
                        if(!fish.hurtServer(level,level.damageSources().playerAttack(player),.1F)||!fish.isAlive())
                            throw new AssertionError("Wounded sculpin setup");
                    }
                    var cause=switch(scenario) {
                        case 0 -> level.damageSources().playerAttack(player);
                        case 1 -> level.damageSources().generic();
                        default -> level.damageSources().mobAttack(otter);
                    };
                    if(!fish.hurtServer(level,cause,100F)||fish.isAlive())throw new AssertionError("Sculpin kill "+scenario);
                    var drops=level.getEntitiesOfClass(ItemEntity.class,area,item->!before.contains(item)
                            &&item.getItem().is(SculpinContent.RAW_SCULPIN));
                    int count=drops.stream().mapToInt(item->item.getItem().getCount()).sum();
                    drops.forEach(ItemEntity::discard);
                    if(count!=(scenario==0?1:0))throw new AssertionError("Sculpin scenario "+scenario+" dropped "+count);
                } finally {
                    fish.discard();
                }
            }
        } finally {
            otter.discard();
        }
        cook(level,RecipeType.SMELTING,200);
        cook(level,RecipeType.SMOKING,100);
        cook(level,RecipeType.CAMPFIRE_COOKING,600);
        System.out.println("FISH_CATCH_OK player=1 environment=0 otter=0 assisted=0 meal=40 recipes=3");
    }

    private static <T extends AbstractCookingRecipe> void cook(ServerLevel level,RecipeType<T> type,int ticks) {
        var input=new SingleRecipeInput(new ItemStack(AnglerfishContent.RAW_ANGLERFISH));
        var recipe=level.getServer().getRecipeManager().getRecipeFor(type,input,level).orElseThrow().value();
        var result=recipe.assemble(input);
        if(!result.is(AnglerfishContent.COOKED_ANGLERFISH)||result.getCount()!=1||recipe.cookingTime()!=ticks)
            throw new AssertionError("Anglerfish cooking "+type);
    }
}
