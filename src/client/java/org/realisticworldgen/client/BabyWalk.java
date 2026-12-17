package org.realisticworldgen.client;

/** BIG FAUNA baby walk rate sweep. Vanilla's {@code LivingEntity.updateWalkAnimation} hands a baby {@code 3} as the position scale of its
 *  {@code WalkAnimationState}, so for the same ground speed a young animal's {@code walkAnimationPos} runs three times an adult's. Every install
 *  turns that position into a leg cycle at one rate per animal, drawn for the adult's position; a young animal's model divides its position by
 *  {@link #SCALE} first, so its legs cycle at the rate the model's own constants name. The test class {@code BabyWalkSweepTests} reads the 3 off
 *  vanilla's bytecode and drives every model through vanilla's own {@code WalkAnimationState}. */
public final class BabyWalk {
    private BabyWalk() {}

    /** Vanilla's baby position scale (the constant in {@code LivingEntity.updateWalkAnimation}). */
    public static final float SCALE=3F;

    /** The walk position a model reads: the render state's, with a baby's vanilla scale taken out. */
    public static float pos(float walkAnimationPos,boolean baby) {return baby?walkAnimationPos/SCALE:walkAnimationPos;}

    /** The inverse, for the studios and tests that set the position a model should see: what vanilla's state would hold for a baby that has walked {@code truePos}. */
    public static float vanilla(float truePos,boolean baby) {return baby?truePos*SCALE:truePos;}
}
