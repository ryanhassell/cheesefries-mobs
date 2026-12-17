package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.realisticworldgen.fabric.bird.BirdContent;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdNestBlock;

import java.util.List;
import java.util.Set;

/** R336, BN-5. What colour the eggs in a nest are: the client half of {@link BirdEggs}.
 *
 *  The eggs are ONE authored texture in a neutral grey -- the round of an egg, its lit top, its contact shadow and its
 *  speckling, and no colour of its own -- and the species multiplies it. That is why a gannet's chalky white and a
 *  heron's pale blue-green are one texture and one model per clutch size rather than a texture and four models per
 *  bird, and it is why the next six birds cost a line of an enum each.
 *
 *  ONE TINT INDEX since BN-5 (the cuckoo's odd egg, and with it the second index and the ODD property, are gone). The
 *  crack overlays are untinted quads on top of the tinted eggs. */
public final class BirdNestTints {
    /** 26.3's block tints are ARGB and vanilla's own all carry full alpha (the lily pad's is 0xFF208030). The egg
     *  shells were returned as bare RGB, alpha zero, which a tinted cutout quad multiplies into nothing: the eggs in
     *  every nest -- heron, penguin, the cuckoo's mimic -- were drawn transparent. */
    private static final int OPAQUE=0xFF000000;
    private BirdNestTints() {}

    /** The clutch. Every egg but the last is drawn on this. */
    private static final BlockTintSource CLUTCH=new BlockTintSource() {
        @Override public int color(BlockState state) {return OPAQUE|state.getValue(BirdNestBlock.SPECIES).shell();}
        // Naming the property is what lets the game cache the tint per state instead of asking once a face.
        @Override public Set<Property<?>> relevantProperties() {return Set.of(BirdNestBlock.SPECIES);}
    };
    /** R303, R336. A CLUTCH IN A TREE HOLLOW, and whose it is. Until now this returned the woodpecker's glossy white
     *  whatever had laid the eggs, because the hollow carried no species at all -- so a cuckoo's freckled clutch in an
     *  old hole and a woodpecker's own were the same four white eggs. The hollow has its own species property now
     *  ({@link org.realisticworldgen.fabric.wood.TreeHollowBlock#SPECIES}), carrying the birds that lay in a cavity,
     *  and it is read here exactly as the nest block's is. */
    private static final BlockTintSource HOLLOW=new BlockTintSource() {
        @Override public int color(BlockState state) {
            return OPAQUE|state.getValue(org.realisticworldgen.fabric.wood.TreeHollowBlock.SPECIES).shell();
        }
        @Override public Set<Property<?>> relevantProperties() {
            return Set.of(org.realisticworldgen.fabric.wood.TreeHollowBlock.SPECIES);
        }
    };

    /** BN-8. A clutch in a burrow: the kingfisher's or the burrowing owl's shell. */
    private static final BlockTintSource BURROW=new BlockTintSource() {
        @Override public int color(BlockState state) {
            return OPAQUE|state.getValue(org.realisticworldgen.fabric.bird.BirdBurrowBlock.SPECIES).shell();
        }
        @Override public Set<Property<?>> relevantProperties() {return Set.of(org.realisticworldgen.fabric.bird.BirdBurrowBlock.SPECIES);}
    };
    /** BN-8. A clutch in a swiftlet's cup: always the swiftlet's shell. */
    private static final BlockTintSource WALL=new BlockTintSource() {
        @Override public int color(BlockState state) {return OPAQUE|org.realisticworldgen.fabric.bird.WallNestBlock.SPECIES.shell();}
    };

    public static void register() {
        BlockColorRegistry.register(List.of(BURROW),BirdContent.BIRD_BURROW);
        BlockColorRegistry.register(List.of(WALL),BirdContent.WALL_NEST);
        BlockColorRegistry.register(List.of(CLUTCH),BirdContent.BIRD_NEST);
        BlockColorRegistry.register(List.of(HOLLOW),org.realisticworldgen.fabric.wood.WoodlandContent.TREE_HOLLOW);
    }
}
