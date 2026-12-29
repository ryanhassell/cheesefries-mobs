package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SettEdgeTests {
    /** One bank or one pair of patches of diggable ground. Any access outside the loaded half fails. */
    private static final class Ground implements Sett.Ground {
        final BlockPos origin;
        final boolean bank;
        boolean complete;
        BlockPos water;

        Ground(int x,boolean bank) {
            origin=new BlockPos(x,64,8);
            this.bank=bank;
        }

        @Override public boolean loaded(BlockPos p) {return complete||p.getX()<16;}
        void check(BlockPos p) {assertTrue(loaded(p),()->"read beyond loaded edge at "+p);}
        @Override public boolean earth(BlockPos p) {
            check(p);
            if(bank) return p.equals(origin.east())||p.equals(origin.east(2));
            return p.equals(origin.below())||p.equals(origin.east(3).below());
        }
        @Override public boolean solid(BlockPos p) {
            check(p);
            return p.getY()<64||bank&&p.getY()<=66&&p.getZ()==8
                    &&(p.getX()==origin.getX()+1||p.getX()==origin.getX()+2);
        }
        @Override public boolean passable(BlockPos p) {return !solid(p)&&!water(p);}
        @Override public boolean sky(BlockPos p) {check(p);return true;}
        @Override public boolean water(BlockPos p) {check(p);return p.equals(water);}
        @Override public boolean otherMouth(BlockPos p,int within) {check(p);return false;}
        @Override public double topY(BlockPos p) {throw new AssertionError();}
        @Override public boolean openAt(double x,double y,double z) {throw new AssertionError();}
    }

    @Test void aLoadedStandAloneDoesNotProveTheBankOrItsBacking() {
        for(int x:new int[]{14,15}) {
            var g=new Ground(x,true);
            var p=new Sett.Params();
            assertNull(Sett.bankFace(g,p,g.origin));
            g.complete=true;
            assertEquals(Direction.EAST,Sett.bankFace(g,p,g.origin));
        }
    }

    @Test void aSecondaryHoleRequiresItsOwnDryRim() {
        var g=new Ground(12,false);
        var p=new Sett.Params().faces(Sett.FaceKind.GROUND).flat(true,3,1).mouths(4,6);
        assertTrue(Sett.flatAt(g,p,g.origin));
        assertEquals(g.origin,Sett.flatSite(g,p,g.origin,RandomSource.create(21)).cells().getFirst());
        g.complete=true;
        assertEquals(g.origin.east(3),Sett.flatSite(g,p,g.origin,RandomSource.create(21)).cells().getFirst());
        g.water=g.origin.east(4);
        assertEquals(g.origin,Sett.flatSite(g,p,g.origin,RandomSource.create(21)).cells().getFirst());
    }

    @Test void topOptionsStayOnKnownGroundEvenWhenTheBankItselfFits() {
        var g=new Ground(13,true);
        var p=new Sett.Params();
        assertEquals(Direction.EAST,Sett.bankFace(g,p,g.origin));
        var site=Sett.bankSite(g,p,g.origin,Direction.EAST,RandomSource.create(21));
        assertEquals(g.origin,site.cells().getFirst());
        assertTrue(site.mouths().stream().allMatch(m->g.loaded(m.solid())));
    }
}
