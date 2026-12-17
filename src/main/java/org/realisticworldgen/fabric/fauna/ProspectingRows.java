package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.entity.MobCategory;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.Pool;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.Rules;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.Spot;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.Species;
import org.realisticworldgen.fabric.mob.MobSpawns;

import java.util.List;

/** PROSPECTING FAUNA. The small-fauna stock rows of the prospecting animals that are stocked entities, joined to the table after
 *  {@link MoreFaunaRows} by the one
 *  {@code SmallFaunaStock.TABLE=addRows(addRows(addRows(P1_TABLE,FaunaTwoRows.ROWS),MoreFaunaRows.liveRows()),ProspectingRows.ROWS)} line.
 *  Each card adds ONLY its own {@code // SLOT <id> (PF-<n>)} line. A row's animal is bound by its content class's {@code register()}. Each row is in the SHARED small-land pool (32 bodies, already in {@code SmallFaunaBudget}), so no stock cap moves.
 *
 *  <p>THE CANARY (PF-CAN-B): the {@code fynbos} and {@code hedge} domains (the island scrub it stands in for), by day and a week of at least
 *  {@link Canary#ACTIVE_FROM} C, at most 3 within the pool's radius, 1 a look, singly or a pair. It is common and it is never a flock. */
public final class ProspectingRows {
    private ProspectingRows() {}

    private static final MobCategory MC=MobCategory.MISC;

    /** Fynbos scrub or a hedge (column half). */
    public static boolean canaryColumn(org.realisticworldgen.planet.PlanetModel planet,int x,int z) {
        return MobSpawns.fynbosColumn(planet,x,z)||MobSpawns.hedgeColumn(planet,x,z);
    }
    /** Fynbos scrub or a hedge (block half). */
    public static boolean inCanary(net.minecraft.server.level.ServerLevel level,net.minecraft.core.BlockPos pos) {
        return MobSpawns.inFynbos(level,pos)||MobSpawns.inHedge(level,pos);
    }

    public static final List<Species> ROWS=List.of(

            // SLOT dipper (PF-W1B)
            DipperContent.row(),

            // SLOT canary (PF-CAN-B)
            new Species("canary","canary",MC,Pool.SHARED,Spot.LAND,ProspectingRows::canaryColumn,ProspectingRows::inCanary,
                    FaunaTwoRows.Gate.and(Rules.DAY,FaunaTwoRows.Gate.weekAtLeast(Canary.ACTIVE_FROM)),
                    3,1,1,2,SmallFaunaStock.NEAREST,SmallFaunaStock.STOCK_RADIUS,0));
}
