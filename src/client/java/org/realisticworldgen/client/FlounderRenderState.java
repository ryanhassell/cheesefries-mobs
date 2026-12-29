package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA SF-29 (the flounder installed). What the flounder model needs of one flounder this frame: the render contract
 *  of design 2.4 ({@code settled}, {@code buried}, {@code ripple}) and the swim, the flight and the strike. Every scalar is the
 *  value the entity has eased to; {@link FlounderRenderer#fill} is the one place they are copied in. */
public final class FlounderRenderState extends LivingEntityRenderState {
    /** 0..1 how flat it lies on the bed: 0 hovering and swimming, 1 settled. */
    public float settled;
    /** 0..0.4 the fraction of its thickness sunk into the sand (the model lowers itself by this much of its 2 units). */
    public float buried;
    /** The fin wave phase, in radians; the entity advances it faster the harder it swims. */
    public float ripple;
    /** 0..1 how far it is gliding off low over the bed. */
    public float glide;
    /** Eased descent from deep water to the ordinary settling range. */
    public float dive;
    /** 0..1 how hard it is fleeing (the fringes beat harder). */
    public float flee;
    /** 0..1 through ONE strike (twenty ticks): the head cocks up, the body lunges forward, it falls flat again. */
    public float strike;
    /** A number of its own, 0 to 1 (from the UUID), that puts its sway out of step with the next flounder's. */
    public float individual;
    public float bucketSizeSample=-1;
    public boolean inWater;
}
