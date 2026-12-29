package org.realisticworldgen.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.fish.AbstractSchoolingFish;
import net.minecraft.world.entity.animal.fish.Cod;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.realisticworldgen.fabric.mob.Shoal;
import org.realisticworldgen.fabric.mob.ShoalMember;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** R349, R335. Vanilla's cod, EXTENDED so that it can be one fish of a shoal.
 *
 *  R335's rule is that a vanilla animal is extended rather than replaced or shadowed by a copy, and this is the smallest
 *  extension that makes R349's "a shoal of small fish is one thing, not a hundred" true in the server's own accounting:
 *  one field, four hot paths and a name-tag exit.
 *
 *  <ul>
 *  <li>{@code aiStep}: a cod in a shoal does not think. The whole of {@code LivingEntity.aiStep} -- sensing, both goal
 *      selectors, navigation, the move, look and jump controls, fluid travel and entity pushing -- is replaced on the
 *      server by ONE call, {@link Shoal#step}, which moves the fish along the velocity its shoal already chose for it,
 *      with the fish's own block collision. The client is untouched: it interpolates as it always did.</li>
 *  <li>{@code isPushable}: false in a shoal. A baitball is sixty fish packed into a few blocks, and vanilla's entity
 *      cramming hurts anything with more than twenty-four pushable neighbours for six points a time -- a cod has three --
 *      so without this a ball would kill itself before anything came to eat it, and every fish of it would also run a
 *      box query a tick to push its neighbours.</li>
 *  <li>{@code removeWhenFarAway}: false in a shoal. The shoal ends when it is eaten, when its day is over or when nobody is
 *      near enough to watch, and it decides that as ONE thing; vanilla's one-in-eight-hundred despawn would otherwise take
 *      a ball apart fish by fish in front of a player watching it from a boat.</li>
 *  <li>{@code shouldBeSaved}: false in a shoal. A shoal is an event and lives in memory; a fish of it written into a
 *      chunk would come back after a restart as a cod with no shoal, which is exactly the orphan R349 does not want.</li>
 *  <li>{@code setCustomName}: a named fish leaves the event before it can be eaten, discarded or skipped on save.</li>
 *  </ul>
 *
 *  Nothing is removed from the cod: its drops, its bucket, its spawn egg, its schooling and its spawn rules are all
 *  vanilla's, and a cod that is not in a shoal -- which is every cod but the ones a baitball put in the sea -- pays one
 *  field read in each of these places. Listed in docs/COMPATIBILITY.md. */
@Mixin(Cod.class)
public abstract class ShoalCodMixin extends AbstractSchoolingFish implements ShoalMember {
    @Unique private Shoal realisticWorldgen$shoal;

    protected ShoalCodMixin(EntityType<? extends AbstractSchoolingFish> type,Level level) {super(type,level);}

    @Override public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        if(realisticWorldgen$shoal!=null) realisticWorldgen$shoal.releaseNamed(this);
    }

    @Override public Shoal realisticWorldgen$shoal() {return realisticWorldgen$shoal;}
    @Override public void realisticWorldgen$setShoal(Shoal shoal) {realisticWorldgen$shoal=shoal;}

    @Override public void aiStep() {
        var shoal=realisticWorldgen$shoal;
        if(shoal==null||level().isClientSide()) {super.aiStep();return;}
        shoal.step(this);
    }
    @Override public boolean isPushable() {return realisticWorldgen$shoal==null&&super.isPushable();}
    @Override public boolean removeWhenFarAway(double distanceSquared) {
        return realisticWorldgen$shoal==null&&super.removeWhenFarAway(distanceSquared);
    }
    @Override public boolean shouldBeSaved() {return realisticWorldgen$shoal==null&&super.shouldBeSaved();}
}
