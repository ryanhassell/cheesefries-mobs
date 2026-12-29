package org.realisticworldgen.fabric.fauna;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Preserve the visual size of a caught fish across release UUIDs. Animation, AI and hitboxes keep their own inputs. */
public final class BucketFishSize {
    private BucketFishSize() {}

    static final String KEY = "realistic_worldgen:bucket_size_sample";
    private static AttachmentType<Float> size;

    static void install() {
        size = AttachmentRegistry.create(Identifier.parse(KEY), builder -> builder
                .persistent(Codec.floatRange(0, 1)).syncWith(ByteBufCodecs.FLOAT, AttachmentSyncPredicate.all()));
    }

    /** A negative result leaves the renderer on its original individual, including for old buckets. */
    public static float captured(AbstractFish fish) {
        if (size == null || !fish.fromBucket()) return -1;
        Float value = ((AttachmentTarget) fish).getAttached(size);
        return value != null && value >= 0 && value <= 1 ? value : -1;
    }

    static void save(Mob mob, ItemStack stack) {
        if (size == null || !(mob instanceof AbstractFish fish)) return;
        float sample = switch (fish) {
            case Minnow m -> m.individual();
            case Sculpin s -> s.individual();
            case Herring h -> h.individual();
            case Flounder f -> f.individual();
            // Same high 24 bits as the brook trout renderer's MobAnimations.individual.
            case BrookTrout t -> (t.getUUID().getMostSignificantBits() >>> 40) / (float) (1 << 24);
            default -> -1;
        };
        if (sample < 0) return;
        float prior = captured(fish);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, stack, tag -> tag.putFloat(KEY, prior >= 0 ? prior : sample));
    }

    static void load(Mob mob, CompoundTag tag) {
        if (size == null || !(tag.get(KEY) instanceof FloatTag)
                || !(mob instanceof Minnow || mob instanceof Sculpin || mob instanceof Herring
                || mob instanceof Flounder || mob instanceof BrookTrout)) return;
        float value = tag.getFloatOr(KEY, -1);
        if (value >= 0 && value <= 1) ((AttachmentTarget) mob).setAttached(size, value);
    }
}
