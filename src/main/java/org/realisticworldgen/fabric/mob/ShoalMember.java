package org.realisticworldgen.fabric.mob;

/** R349, R335. A vanilla fish that can be one fish of a {@link Shoal}.
 *
 *  Implemented on vanilla's cod by {@code ShoalCodMixin}, and that is the whole of what the shoal asks of the animal: a
 *  field that says which shoal it belongs to, if any. While it is null the cod is vanilla's cod to the last goal; while it
 *  is set the fish runs NO AI of its own -- no goal selector, no target selector, no sensing, no navigation, no move or
 *  look control and no pushing -- and is moved, with its own collision, along the velocity its shoal gave it this tick.
 *  That is the difference between sixty fish costing sixty fishes' worth of goal ticks and costing one shoal's. */
public interface ShoalMember {
    Shoal realisticWorldgen$shoal();
    void realisticWorldgen$setShoal(Shoal shoal);
}
