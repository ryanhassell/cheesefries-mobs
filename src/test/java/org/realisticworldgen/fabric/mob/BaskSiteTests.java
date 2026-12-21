package org.realisticworldgen.fabric.mob;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BaskSiteTests {
    @BeforeAll static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final BlockPos START=new BlockPos(-5,63,-8);
    private static final BlockPos PLACE=START.east(2);
    private static final BaskGoal.Rules ROCK=BaskGoal.Rules.lizard(s->s.is(Blocks.STONE));
    private static final BaskGoal.Rules BANK=BaskGoal.Rules.turtle(s->s.is(Blocks.STONE)||s.is(Blocks.MUD));

    private static final class Row implements BaskGoal.Env {
        BlockPos missing;
        boolean open=true,sunny=true,wet=true;
        double height=1;
        @Override public BlockState state(BlockPos p) {
            if(p.equals(missing)||p.getY()!=63||p.getZ()!=-8||p.getX()<-5||p.getX()>-3)
                return Blocks.AIR.defaultBlockState();
            return (height==1?Blocks.STONE:Blocks.MUD).defaultBlockState();
        }
        @Override public boolean sky(BlockPos p) {return sunny;}
        @Override public boolean water(BlockPos p) {return wet&&p.getZ()==-7;}
        @Override public boolean passable(BlockPos p) {return open;}
        @Override public double topY(BlockPos p) {return p.getY()+height;}
    }

    private static BaskGoal.Spot end(Row row,BaskGoal.Rules rules) {
        var spot=BaskGoal.spots(row,rules,START).getLast();
        assertEquals(START.asLong(),spot.key().runStart());
        assertEquals(Direction.Axis.X.ordinal(),spot.key().axis());
        assertEquals(PLACE.getX(),(int)Math.floor(spot.x()));
        assertTrue(BaskGoal.stillFits(row,rules,spot));
        return spot;
    }

    @Test void supportIsCheckedUnderTheAnimalNotAtTheRowOrigin() {
        var row=new Row();
        var spot=end(row,ROCK);
        row.missing=PLACE;
        assertTrue(BaskGoal.site(row,ROCK,START));
        assertFalse(BaskGoal.stillFits(row,ROCK,spot));
    }

    @Test void blockedAndShadedSpotsAreNoLongerUsable() {
        var row=new Row();
        var spot=end(row,ROCK);
        row.open=false;
        assertFalse(BaskGoal.stillFits(row,ROCK,spot));
        row.open=true;
        row.sunny=false;
        assertFalse(BaskGoal.stillFits(row,ROCK,spot));
    }

    @Test void drainingTheBankOnlyDisqualifiesWaterDependentBaskers() {
        var row=new Row();
        var spot=end(row,BANK);
        row.wet=false;
        assertFalse(BaskGoal.stillFits(row,BANK,spot));
        assertTrue(BaskGoal.stillFits(row,ROCK,spot));
    }

    @Test void changingTheTopHeightInvalidatesAnOtherwiseValidSpot() {
        var row=new Row();
        row.height=.875;
        var spot=end(row,BANK);
        row.height=1;
        assertTrue(BaskGoal.site(row,BANK,PLACE));
        assertFalse(BaskGoal.stillFits(row,BANK,spot));
    }
}
