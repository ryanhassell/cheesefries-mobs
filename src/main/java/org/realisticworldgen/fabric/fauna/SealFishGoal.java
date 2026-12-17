package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;

import java.util.Set;
import java.util.function.BooleanSupplier;

/** BIG FAUNA BF-B4 (1.5). THE SEAL'S CATCH: a {@link SnapPreyGoal} that takes the mod's herring by the {@link FoodWeb} (the seal's
 *  mouth and list) and, by the LEGACY rule the web keeps for animals it has no row for, the game's own cod and salmon.
 *
 *  <p>The vanilla fish are the one place the strict rule is widened, and only for them: {@link #VANILLA_FISH} names the two types, a
 *  kept fish (custom name, persistence) and a player are still refused, and the seal must be hungry. A catch tells the seal
 *  ({@code onCatch}) so its mind is fed and the model can show the CATCH state. The cooldown is long: a seal eats a handful of fish a day. */
public final class SealFishGoal extends SnapPreyGoal {
    /** The game's own fish a seal takes, by the legacy rule. */
    public static final Set<String> VANILLA_FISH=Set.of("minecraft:cod","minecraft:salmon");
    /** How far past the body a fish is taken, and the pause after a strike, ticks. */
    public static final double REACH=1.6;
    public static final int COOLDOWN_MIN=300,COOLDOWN_MAX=700;

    private final Runnable onCatch;
    private final BooleanSupplier hungry;

    public SealFishGoal(PathfinderMob seal,BooleanSupplier hungry,Runnable onCatch) {
        super(seal,fish->hungry.getAsBoolean(),REACH,COOLDOWN_MIN,COOLDOWN_MAX,false);
        this.onCatch=onCatch;this.hungry=hungry;
    }

    /** Pure: whether an entity type id is one of the vanilla fish the legacy rule gives a seal. */
    public static boolean vanilla(String typeId) {return VANILLA_FISH.contains(typeId);}

    @Override protected boolean accepts(LivingEntity target) {
        if(vanilla(typeId(target))) {
            return !(target instanceof Player)&&FoodWeb.edible(target)&&!FoodWeb.kept(target)&&hungry.getAsBoolean();
        }
        return super.accepts(target);
    }

    @Override protected void eat(LivingEntity target) {
        boolean takes=accepts(target);
        super.eat(target);
        if(takes) onCatch.run();
    }
}
