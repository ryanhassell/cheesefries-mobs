package org.realisticworldgen.fabric;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.planet.BeaverColonies;

/** R301. The blocks of a colony the world starts with ({@link BeaverColonies}), laid after the surface pass, before the
 *  carvers (shielded from all of it) and before every feature, one column at a time from the rule's answer for that
 *  column alone, so a chunk lays exactly its own part of a colony and its neighbour lays the rest to the same plan.
 *
 *  BV-5: the dam is an arch with a stepped foot, the lodge is built INTO the dam foot (a ring of dam blocks, one door in
 *  the upstream face, the plunge column and the dry chamber inside, the vent on top), and the colony leaves no cut logs
 *  (the gnawed stumps and drowned poles of the earlier colonies are gone; vanilla's fallen trees are BV-6's).
 *
 *  Every column the rule shapes is given its EXACT floor, cut down or built up to it, because the noise fill leaves a
 *  surface a block or two off the model's and the rule's promise -- water beside water at its own level, or ground --
 *  is a promise about blocks. A rim is only ever built up. Everything under a floor down to the rule's seal is made
 *  solid, so no void the noise left there can drain the pond. */
final class BeaverColonyBlocks {
    private BeaverColonyBlocks() {}
    interface Store {
        BlockState get(int x,int y,int z);
        void set(int x,int y,int z,BlockState state);
        /** The lodge's vent just set here, with the family the world starts it with. */
        default void family(int x,int y,int z,int beavers,boolean kit) {}
    }
    /** R301, from play: "beaver dams should behave like beehives". A colony the world starts with is at home in its
     *  lodge, as a wild bee nest is made with its bees: a pair, and in 3 lodges in 7 this spring's kit. From the colony's
     *  own seed, so every chunk agrees. */
    static int family(BeaverColonies.Colony colony) {return 2;}
    static boolean kit(BeaverColonies.Colony colony) {return Math.floorMod(colony.id*0x9E3779B1,7)<3;}

    /** The block of dam at a height of a column: toward the pond, the keystone where it is the keystone, wet where the
     *  stream's own water stands. Laid into the stream's water it keeps that water and gives it back if it ever comes out. */
    private static BlockState dam(BeaverColonies.Colony colony,BeaverColonies.Cell cell,Direction toward,int x,int y,int z) {
        boolean keystone=x==colony.keyX&&z==colony.keyZ&&y==colony.keyY;
        boolean wet=cell.stream()!=Integer.MIN_VALUE&&y<=cell.stream();
        return StreamLife.BEAVER_DAM.defaultBlockState().setValue(BeaverDamBlock.TOWARD,toward)
                .setValue(BeaverDamBlock.KEYSTONE,keystone).setValue(BeaverDamBlock.FAILING,false)
                .setValue(BeaverDamBlock.LOGS,0).setValue(BeaverDamBlock.WATERLOGGED,wet);
    }

    /** Lays one column of a colony. {@code was} is the column's top solid block as generated, before this. */
    static void build(BeaverColonies.Colony colony,BeaverColonies.Cell cell,int x,int z,int bottom,int top,int was,Store store) {
        int crest=colony.crest,floor=cell.floor();
        if(floor<bottom||crest>=top-6) return;
        var dirt=Blocks.DIRT.defaultBlockState();var air=Blocks.AIR.defaultBlockState();var water=Blocks.WATER.defaultBlockState();
        boolean rim=cell.role()==BeaverColonies.RIM;
        // Solid from the seal: to the floor under the water or the dam, to the crest round it. Voids, fluids and loose
        // plants are filled; ground is never cut here.
        int solid=rim?Math.max(floor,crest):floor;
        for(int y=Math.max(bottom,cell.seal());y<=solid;y++) {
            var state=store.get(x,y,z);
            if(!state.isAir()&&state.getFluidState().isEmpty()&&!state.canBeReplaced()) continue;
            store.set(x,y,z,rim&&y==solid&&y>was?Blocks.GRASS_BLOCK.defaultBlockState():dirt);
        }
        if(rim) return;
        // Nothing of the valley's own ground stands over the floor: the water or the dam does.
        for(int y=crest+1;y<=Math.min(top-1,was);y++) if(!store.get(x,y,z).isAir()) store.set(x,y,z,air);
        var toward=Direction.getNearest(colony.towardX,0,colony.towardZ,Direction.NORTH);
        if(cell.role()==BeaverColonies.FOOT) {
            // A step of the dam's downstream face: dam blocks from the bed to its top (a block or two under the crest).
            for(int y=floor+1;y<=cell.arg();y++) store.set(x,y,z,dam(colony,cell,toward,x,y,z));
            return;
        }
        if(cell.role()==BeaverColonies.DAM) {
            switch(cell.feature()) {
                case BeaverColonies.LODGE_HOLE -> {
                    // The plunge column, inside the dam: mud floor, water to the crest, the dry chamber over it, and the
                    // vent the colony lives in on top (BeaverWorks.lodgeBlocks, the same shape a colony builds).
                    mud(store,x,floor,z);
                    for(int y=floor+1;y<=crest;y++) {
                        var state=store.get(x,y,z);
                        if(state.is(Blocks.WATER)&&state.getFluidState().isSource()) continue;
                        store.set(x,y,z,water);
                    }
                    for(int y=crest+1;y<=crest+2;y++) store.set(x,y,z,air);
                    store.set(x,crest+3,z,StreamLife.BEAVER_LODGE_VENT.defaultBlockState().setValue(BeaverLodgeVentBlock.HOME,true));
                    store.family(x,crest+3,z,family(colony),kit(colony));
                }
                case BeaverColonies.LODGE_WALL,BeaverColonies.LODGE_DOOR -> {
                    // The ring and the hump over it: dam blocks to a block over the crest, the four sides a block higher
                    // over the chamber. The door is the one entrance block, in the upstream face, under the surface.
                    boolean side=Math.abs(x-colony.lodgeX)+Math.abs(z-colony.lodgeZ)==1;
                    int doorY=Math.max(colony.lodgeY+1,crest-1);
                    for(int y=floor+1;y<=crest+(side?2:1);y++) {
                        if(cell.feature()==BeaverColonies.LODGE_DOOR&&y==doorY)
                            store.set(x,y,z,StreamLife.BEAVER_LODGE_ENTRANCE.defaultBlockState().setValue(BeaverLodgeEntranceBlock.FACING,toward));
                        else store.set(x,y,z,dam(colony,cell,toward,x,y,z));
                    }
                }
                case BeaverColonies.CAP -> {
                    // The uneven crest (BV-3's cap, as DamArc marks it): the dam to the crest as ever, and a bundle of sticks on
                    // top. It is decoration, not a course: the water level stays the crest. The notch columns never get one.
                    for(int y=floor+1;y<=crest;y++) store.set(x,y,z,dam(colony,cell,toward,x,y,z));
                    if(crest+1<top) store.set(x,crest+1,z,StreamLife.BEAVER_DAM_CAP.defaultBlockState());
                }
                default -> {for(int y=floor+1;y<=crest;y++) store.set(x,y,z,dam(colony,cell,toward,x,y,z));}
            }
            return;
        }
        // THE POND: a mud floor, water to the crest.
        mud(store,x,floor,z);
        for(int y=floor+1;y<=crest;y++) {
            var state=store.get(x,y,z);
            if(state.is(Blocks.WATER)&&state.getFluidState().isSource()) continue;
            store.set(x,y,z,water);
        }
        if(cell.feature()==BeaverColonies.RAFT) store.set(x,crest,z,StreamLife.BRANCH_RAFT.defaultBlockState()
                .setValue(BranchRaftBlock.BRANCHES,Math.max(1,Math.min(BranchRaftBlock.MOST,cell.arg())))
                .setValue(BranchRaftBlock.WATERLOGGED,true));
    }
    private static void mud(Store store,int x,int floor,int z) {
        var floorState=store.get(x,floor,z);
        if(floorState.is(Blocks.GRASS_BLOCK)||floorState.is(Blocks.DIRT)||floorState.is(Blocks.PODZOL)||floorState.is(Blocks.COARSE_DIRT))
            store.set(x,floor,z,Blocks.MUD.defaultBlockState());
    }
}
