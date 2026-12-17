package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.animal.fish.Cod;
import net.minecraft.world.entity.animal.fish.Pufferfish;
import net.minecraft.world.entity.animal.fish.Salmon;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.realisticworldgen.fabric.Crayfish;
import org.realisticworldgen.fabric.CrayfishContent;
import org.realisticworldgen.fabric.fauna.FoodWeb;

public final class OtterPrey {
    private OtterPrey() {}

    /** What a meal feeds, by item: salmon .45, cod .34, a tropical fish .20, a crayfish .20 (CRAYFISH 2.6). */
    public static final float WORTH_SALMON=.45F,WORTH_COD=.34F,WORTH_TROPICAL=.20F,WORTH_CRAYFISH=.20F;
    /** Ticks it takes to eat one: a crayfish and a tropical fish are a few bites, a cod more, a salmon a proper meal. */
    public static final int EAT_CRAYFISH=50,EAT_TROPICAL=50,EAT_COD=80,EAT_SALMON=140;
    /** One mouthful's crumbs and sound every this many ticks. */
    public static final int CHEW_EVERY=20;

    /** SMALL FAUNA 2.0.3. A new small animal an otter eats registers the raw item it becomes in the jaws, from its own
     *  content class (one call, no edit here): the type id, the item, how many ticks it takes. What a meal feeds is NOT
     *  passed: it is read from the food web ({@link FoodWeb#worth(String,String)} for the otter), the one table that holds
     *  those numbers, so the table's worth is what the otter eats. */
    public record Raw(String preyTypeId,net.minecraft.world.item.Item item,int eatTicks) {
        /** What a meal feeds, from the food web's otter row. */
        public float worth() {return FoodWeb.worth(FoodWeb.OTTER,preyTypeId);}
    }
    private static final java.util.Map<String,Raw> RAW=new java.util.concurrent.ConcurrentHashMap<>();
    public static void registerRaw(String preyTypeId,net.minecraft.world.item.Item item,int eatTicks) {
        RAW.put(preyTypeId,new Raw(preyTypeId,item,eatTicks));
    }
    /** The old four-argument form: the worth passed is IGNORED, the food web's number is what feeds. */
    @Deprecated
    public static void registerRaw(String preyTypeId,net.minecraft.world.item.Item item,float ignoredWorth,int eatTicks) {
        registerRaw(preyTypeId,item,eatTicks);
    }
    /** Removes a registration (the tests; the game never does). */
    public static void unregisterRaw(String preyTypeId) {RAW.remove(preyTypeId);}
    /** The registration of a type, or null (the tests save it before they replace it and put it back after). */
    public static Raw rawFor(String preyTypeId) {return RAW.get(preyTypeId);}
    private static Raw rawOf(ItemStack stack) {
        if(RAW.isEmpty()||stack.isEmpty()) return null;
        for(var raw:RAW.values()) if(stack.is(raw.item())) return raw;
        return null;
    }

    /** The raw item a catch becomes in the mouth. A registered small animal is its own raw item; any other fish is a cod;
     *  anything that is no prey at all is empty. */
    public static ItemStack item(LivingEntity prey) {
        if(prey instanceof Salmon) return new ItemStack(Items.SALMON);
        if(prey instanceof Cod) return new ItemStack(Items.COD);
        if(prey instanceof TropicalFish) return new ItemStack(Items.TROPICAL_FISH);
        if(prey instanceof Crayfish) return new ItemStack(CrayfishContent.RAW_CRAYFISH);
        if(!RAW.isEmpty()) {
            var own=RAW.get(FoodWeb.id(prey));
            if(own!=null) return new ItemStack(own.item());
        }
        if(prey instanceof AbstractFish) return new ItemStack(Items.COD);
        return ItemStack.EMPTY;
    }

    /** Whether the stack is something the otter carries off a kill (so a held one is a meal to finish, nothing else is). */
    public static boolean isMeal(ItemStack stack) {
        return !stack.isEmpty()&&(stack.is(Items.SALMON)||stack.is(Items.COD)||stack.is(Items.TROPICAL_FISH)
                ||stack.is(CrayfishContent.RAW_CRAYFISH)||rawOf(stack)!=null);
    }

    /** What a meal of it feeds. */
    public static float worth(ItemStack meal) {
        if(meal.is(Items.SALMON)) return WORTH_SALMON;
        if(meal.is(Items.COD)) return WORTH_COD;
        if(meal.is(Items.TROPICAL_FISH)) return WORTH_TROPICAL;
        if(meal.is(CrayfishContent.RAW_CRAYFISH)) return WORTH_CRAYFISH;
        var own=rawOf(meal);
        return own==null?0F:own.worth();
    }

    /** Whether it eats this treading water (small prey) rather than carrying it to a perch (a salmon is a big meal). */
    public static boolean eatsAtSurface(ItemStack meal) {
        return meal.is(CrayfishContent.RAW_CRAYFISH)||meal.is(Items.TROPICAL_FISH)||meal.is(Items.COD)||rawOf(meal)!=null;
    }

    /** Whether a mouthful of this meal crunches with the crayfish's own shell sound (Crayfish.crunchSound) rather than the
     *  generic eat sound: decided from the item, so it holds for a meal finished after a reload as well. */
    public static boolean crunchesLikeCrayfish(ItemStack meal) {return meal.is(CrayfishContent.RAW_CRAYFISH);}

    /** How many ticks the meal takes. */
    public static int eatTicks(ItemStack meal) {
        if(meal.is(Items.SALMON)) return EAT_SALMON;
        if(meal.is(Items.COD)) return EAT_COD;
        if(meal.is(Items.TROPICAL_FISH)) return EAT_TROPICAL;
        if(meal.is(CrayfishContent.RAW_CRAYFISH)) return EAT_CRAYFISH;
        var own=rawOf(meal);
        return own==null?0:own.eatTicks();
    }

    /** The fish an otter will chase: everything but a pufferfish (it is poisonous, and no otter eats one). */
    public static boolean fairFish(AbstractFish fish) {
        return !(fish instanceof Pufferfish);
    }
}
