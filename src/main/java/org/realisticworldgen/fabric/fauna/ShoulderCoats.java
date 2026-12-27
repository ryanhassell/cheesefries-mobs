package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.player.Player;

/** A perched parrot no longer exists as an entity. Vanilla syncs its native variant,
 * so send only two bits per bird to the player and observers, never the shoulder NBT. */
public final class ShoulderCoats {
    private static AttachmentType<Byte> occupied;

    private ShoulderCoats() {}

    public static void install() {
        occupied = AttachmentRegistry.create(Identifier.parse("realistic_worldgen:shiny_parrots"),
                builder -> builder.syncWith(ByteBufCodecs.BYTE, AttachmentSyncPredicate.all()));
        // Rebuild the transient flags after loading an existing player and both birds.
        ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> refresh(listener.player));
    }

    public static void refresh(ServerPlayer player) {
        if (occupied == null) return;
        byte next = mask(player.getShoulderEntityLeft(), player.getShoulderEntityRight());
        if (next == mask(player)) return;
        var target = (AttachmentTarget) player;
        if (next == 0) target.removeAttached(occupied);
        else target.setAttached(occupied, next);
    }

    public static byte mask(Player player) {
        return occupied == null ? 0 : ((AttachmentTarget) player).getAttachedOrElse(occupied, (byte) 0);
    }

    public static byte result(byte mask, boolean left) {
        return (byte) ((mask >> (left ? 0 : 2)) & 3);
    }

    public static boolean shiny(byte mask, boolean left) {
        return result(mask, left) == ShinyCharm.SHINY;
    }

    static byte mask(CompoundTag left, CompoundTag right) {
        return (byte) (choice(left) | (choice(right) << 2));
    }

    private static byte choice(CompoundTag bird) {
        if (!bird.getStringOr("id", "").equals("minecraft:parrot")) return 0;
        // A missing or invalid Variant must not default to red-blue (ID zero).
        if (!IntTag.valueOf(Parrot.Variant.RED_BLUE.getId()).equals(bird.get("Variant"))) return 0;
        byte raw = bird.getCompoundOrEmpty(AttachmentTarget.NBT_ATTACHMENT_KEY)
                .getByteOr(ShinyCharm.COAT_KEY, (byte) -1);
        return ShinyCharm.fieldResult(raw);
    }
}
