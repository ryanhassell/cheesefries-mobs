package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.WildlifeGround;

/** pkg/penguin2. THE EMPEROR PENGUIN of the winter sea ice: the biggest penguin there is, a slow upright walker that
 *  breeds through the polar winter with its egg on its feet, huddles in a turning mass, and dives long and deep. Its
 *  life is in {@link Penguin}; this is which penguin it is, how big and slow, and where it is put down. */
public final class EmperorPenguin extends Penguin {
    public EmperorPenguin(EntityType<? extends EmperorPenguin> type,Level level) {super(type,level);}
    @Override public Species species() {return Species.EMPEROR;}
    /** A big heavy bird that walks slowly: sixteen health, a measured walk. */
    public static AttributeSupplier.Builder createAttributes() {return attributes(16,.10);}

    // The colony walks into powder pockets on the shelf after placement.
    // Keep explicit Freezing and every check outside powder on the vanilla path.
    @Override public boolean canFreeze() {
        return (!isInPowderSnow||hasEffect(net.minecraft.world.effect.MobEffects.FREEZING))&&super.canFreeze();
    }

    // The resident selector bypasses the registered predicate. Both vanilla paths and
    // LandStock check the actual bird here after positioning it and before adding it.
    @Override public boolean checkSpawnRules(LevelAccessor level,EntitySpawnReason reason) {
        if(!super.checkSpawnRules(level,reason))return false;
        if(reason!=EntitySpawnReason.NATURAL&&reason!=EntitySpawnReason.CHUNK_GENERATION)return true;
        var feet=blockPosition();
        return !WildlifeGround.brittleDrop(level,feet,level.getBlockState(feet.below()));
    }

    /** THE FAST ICE: standing on the frozen sea itself, over a shelf with a productive sea under it
     *  ({@link PenguinContent#emperorIceColumn}). Not the shore -- an emperor colony stands out on the ice. */
    public static boolean checkSpawnRules(EntityType<EmperorPenguin> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        var planet=MobSpawns.planet(level);
        if(planet==null||!level.getBlockState(pos).isAir()&&!level.getBlockState(pos).is(Blocks.SNOW)) return false;
        var under=level.getBlockState(pos.below());
        if(!under.is(BlockTags.ICE)&&!under.is(Blocks.SNOW_BLOCK)) return false;
        return PenguinContent.emperorIceColumn(planet,pos.getX(),pos.getZ());
    }
}
