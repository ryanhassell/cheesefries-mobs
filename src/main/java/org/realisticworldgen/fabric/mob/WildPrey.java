package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Player;

/** BIG FAUNA BF-G1 (2.8, 1.0 "wild prey only"). The one question every predator asks before it targets an animal: is this
 *  wild? A tamed, owned, name-tagged or leashed animal and any villager is somebody's, and no predator of the mod (a stalking cat,
 *  an ambushing reptile, a chasing whale, and every other hunter the mod has) ever takes one.
 *
 *  <p>A player is never "wild prey" either: the player rules (a tell, a hit first, a calf to defend) stay with each animal's
 *  own design and never go through here.
 *
 *  <p>The rule is pure on {@link Traits} ({@link #ok(Traits)}); {@link #traits(LivingEntity)} reads the traits off a real
 *  entity. Generic: no animal is named here. */
public final class WildPrey {
    private WildPrey() {}

    /** What makes an animal somebody's. {@code tamed}: a pet or a horse that has been tamed. {@code owned}: any entity with
     *  an owner reference. {@code named}: a custom name (a name tag). {@code leashed}: on a lead. {@code villager}: a villager
     *  or a wandering trader. {@code player}: a player (never prey). */
    public record Traits(boolean tamed,boolean owned,boolean named,boolean leashed,boolean villager,boolean player) {
        public static final Traits WILD=new Traits(false,false,false,false,false,false);
    }

    /** Whether an animal with these traits is fair game. */
    public static boolean ok(Traits traits) {
        return traits!=null&&!traits.tamed()&&!traits.owned()&&!traits.named()&&!traits.leashed()&&!traits.villager()
                &&!traits.player();
    }

    /** Whether this entity is wild prey: false for null, a player, a villager, and a tamed, owned, name-tagged or leashed
     *  animal. */
    public static boolean ok(LivingEntity entity) {return entity!=null&&ok(traits(entity));}

    /** The traits of a real entity. */
    public static Traits traits(LivingEntity e) {
        boolean tamed=e instanceof TamableAnimal t&&t.isTame()||e instanceof AbstractHorse h&&h.isTamed();
        boolean owned=e instanceof OwnableEntity o&&o.getOwnerReference()!=null
                ||e instanceof net.minecraft.world.entity.Mob mob&&org.realisticworldgen.fabric.fauna.WildCompanions.bonded(mob);
        // Keep the lead protection while the saved holder is still loading.
        boolean leashed=e instanceof Leashable l&&l.mayBeLeashed();
        return new Traits(tamed,owned,e.hasCustomName(),leashed,e instanceof AbstractVillager,e instanceof Player);
    }
}
