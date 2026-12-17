package org.realisticworldgen.fabric.fauna;

/** SMALL FAUNA 2 (SF2-26). A flat sprite that comes in more than one strip (the starfish's four colours): the one renderer
 *  ({@code client/FlatSpriteRenderer}) asks for the index of the strip to draw, 0-based; a sprite that does not implement this
 *  draws strip 0 (the earthworm, the lizard tail and the burrow mouth never do). */
public interface FlatSpriteVariant {
    /** The index of the strip this sprite is drawn from. */
    int spriteVariant();
}
