package org.realisticworldgen.fabric;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.mob.SlideGoal;
import org.realisticworldgen.planet.OtterHolts;

/** R365. The blocks of a holt and slide the world starts with ({@link OtterHolts}), laid after the surface pass and
 *  before the features, one column at a time: the slide worn into the top of the bank the way down to the water, and
 *  the holt cut into the bank at the waterline, looking out over it -- exactly what {@code SlideGoal} and
 *  {@code HoltGoal} leave when the animals make them. Neither touches water. */
final class OtterHoltBlocks {
    private OtterHoltBlocks() {}
    interface Store {
        BlockState get(int x,int y,int z);
        void set(int x,int y,int z,BlockState state);
        /** Whether a column is in the chunk being built, so its blocks may be read. */
        boolean inside(int x,int z);
    }

    static void build(OtterHolts.Holt holt,int x,int z,int bottom,int top,Store store) {
        var down=Direction.getNearest(holt.faceX(),0,holt.faceZ(),Direction.NORTH);
        for(int k=0;k<holt.slideLength();k++) {
            if(holt.slideX()[k]!=x||holt.slideZ()[k]!=z) continue;
            // The bank's own top, found in the column itself: the first block over the holt's height that is ground.
            int y=Integer.MIN_VALUE;
            for(int h=Math.min(top-3,holt.bankTop()+OtterHolts.SLIDE*OtterHolts.SLIDE_STEP+3);h>holt.y();h--) {
                var b=store.get(x,h,z);
                if(b.isAir()||b.canBeReplaced()||!b.getFluidState().isEmpty()) continue;
                y=h;break;
            }
            if(y<=bottom) continue;
            var ground=store.get(x,y,z);
            // Worn into soil as the animals wear it, and laid as mud over a rocky bank: years of wet otters on a limestone
            // bank leave a mud slide on it all the same.
            if(!SlideGoal.wearable(ground)&&!BeaverPond.naturalFloor(ground)) continue;
            store.set(x,y,z,Blocks.MUD.defaultBlockState());
            // The turf over a chute goes: that is what worn means.
            var over=store.get(x,y+1,z);
            if(!over.isAir()&&over.canBeReplaced()&&over.getFluidState().isEmpty()) store.set(x,y+1,z,Blocks.AIR.defaultBlockState());
        }
        if(holt.x()!=x||holt.z()!=z) return;
        int y=holt.y();
        if(y<=bottom||y>=top-2) return;
        // Ground at the waterline with more ground over it, as the animal chooses its own: here, while the chunk is being
        // generated and nothing in it is anybody's, any solid block of the bank.
        var bank=store.get(x,y,z);
        if(!bank.isSolid()||!bank.getFluidState().isEmpty()||!store.get(x,y+1,z).isSolid()) return;
        // And the bank behind it, which is what holds a holt up (OtterHoltBlock#canSurvive): read where it is in this
        // chunk, and taken from the rule, which asked it of the model, where it is not.
        int bx=x-holt.faceX(),bz=z-holt.faceZ();
        if(store.inside(bx,bz)&&!store.get(bx,y,bz).isSolid()) return;
        store.set(x,y,z,StreamLife.OTTER_HOLT.defaultBlockState().setValue(OtterHoltBlock.FACING,down));
    }
}
