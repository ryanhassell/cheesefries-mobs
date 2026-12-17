package org.realisticworldgen.fabric.mob;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

public final class RabbitHunters {
    private RabbitHunters() {}

    /** The entity type tag of everything a rabbit avoids by this rule. */
    public static final TagKey<EntityType<?>> TAG=TagKey.create(Registries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath("realistic_worldgen","rabbit_hunters"));

    /** How far a rabbit sees a hunter in each pose, in blocks. */
    public static final double MOVING_SEEN=8,STALKING_SEEN=5,CROUCHED_SEEN=3;
    /** How far a rabbit looks to run: the avoid goal's radius is the largest of the three. */
    public static final float AVOID_RADIUS=(float)MOVING_SEEN;

    public enum Pose {MOVING,STALKING,CROUCHED}

    /** A hunter that can say it is creeping up on something. */
    public interface Stalker {boolean stalking();}

    /** Whether a rabbit at {@code distance} blocks sees a hunter in this pose. */
    public static boolean seenAt(Pose pose,double distance) {
        return distance<=switch(pose) {
            case MOVING->MOVING_SEEN;
            case STALKING->STALKING_SEEN;
            case CROUCHED->CROUCHED_SEEN;
        };
    }

    /** The pose of a real hunter: crouched when it is {@link Concealed} and hidden, stalking when it is a {@link Stalker} that is. */
    public static Pose poseOf(Entity hunter) {
        if(hunter instanceof Concealed c&&c.concealed()) return Pose.CROUCHED;
        if(hunter instanceof Stalker s&&s.stalking()) return Pose.STALKING;
        return Pose.MOVING;
    }

    /** Whether the rabbit should run from this entity now: a member of the tag that is seen at this range in its pose. */
    public static boolean runsFrom(Entity hunter,double distance) {
        return hunter.is(TAG)&&seenAt(poseOf(hunter),distance);
    }
}
