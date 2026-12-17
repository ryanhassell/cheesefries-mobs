package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.realisticworldgen.fabric.mob.MobSpawns;

/** R362, pkg/penguin2. THE ADELIE PENGUIN of the cold rocky coasts: a summer breeder on ice-free rock, a thief of
 *  pebbles, a common tobogganer. Everything it does is in {@link Penguin}; this is which penguin it is, how big and quick
 *  it is, and where it is put down. */
public final class AdeliePenguin extends Penguin {
    public AdeliePenguin(EntityType<? extends AdeliePenguin> type,Level level) {super(type,level);}
    @Override public Species species() {return Species.ADELIE;}
    /** A small bird, quick on its feet: ten health, a brisk waddle. */
    public static AttributeSupplier.Builder createAttributes() {return attributes(10,.14);}

    /** R202, R362. ICE-FREE ROCK over a cold productive sea ({@link PenguinContent#adelieCoastColumn}), standing on stone
     *  or shingle -- the ground a pebble nest is made of. */
    public static boolean checkSpawnRules(EntityType<AdeliePenguin> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        var planet=MobSpawns.planet(level);
        if(planet==null||!level.getBlockState(pos).isAir()) return false;
        if(!isPebbleGround(level.getBlockState(pos.below()))) return false;
        return PenguinContent.adelieCoastColumn(planet,pos.getX(),pos.getZ());
    }
}
