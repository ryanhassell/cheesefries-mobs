package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.ShinyCharm.FieldWire;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class GeneratedCoatTests {
    private static final String KEY = AttachmentTarget.NBT_ATTACHMENT_KEY;
    private static final UUID ID = new UUID(0x7123, 5301);

    private static CompoundTag row(UUID id) {
        var tag = new CompoundTag();
        tag.store("UUID", UUIDUtil.CODEC, id);
        return tag;
    }

    @Test void finalizedHerdUsesOrdinarySlotsAndOnlyUnboostedRarity() {
        assertEquals(1, ShinyCharm.generatedChoice("minecraft_horse", ID, false));
        assertEquals(2, ShinyCharm.generatedChoice("minecraft_horse", new UUID(0x7123, 5364), false));
        assertEquals(0, ShinyCharm.generatedChoice("minecraft_horse", new UUID(0x7123, 5000), false));
        for (int low : new int[]{5000, 5001, 5002, 5003, 5010, 5150}) {
            var id = new UUID(97473, low);
            assertEquals(low == 5000 ? 3 : ShinyCharm.fieldOrdinary("minecraft_cow", id),
                    ShinyCharm.generatedChoice("minecraft_cow", id, true));
            assertEquals(ShinyCharm.fieldOrdinary("minecraft_horse", id),
                    ShinyCharm.generatedChoice("minecraft_horse", id, false));
        }
    }

    @Test void horseRoanHasNoHistoricalByteAlias() {
        assertEquals(0, FieldWire.HORSE.decode(null));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++) {
            byte value = (byte) raw;
            assertEquals(raw == 10 ? 2 : raw == 6 ? 0 : ShinyCharm.fieldResult(value),
                    FieldWire.HORSE.decode(value), "horse byte " + raw);
            assertEquals(ShinyCharm.fieldResult(value), FieldWire.STANDARD.decode(value));
        }
        assertEquals(6, FieldWire.STANDARD.encode((byte) 2));
        for (byte slot = 0; slot <= 2; slot++) {
            var rows = new ArrayList<CompoundTag>();
            ShinyCharm.appendGenerated(rows, ID, FieldWire.HORSE.encode(slot), () -> rows.add(row(ID)));
            byte actual = rows.getFirst().getCompoundOrEmpty(KEY).getByteOr(ShinyCharm.COAT_KEY, (byte) -1);
            assertEquals(slot == 2 ? 10 : 4 + slot, actual);
            assertEquals(slot, FieldWire.HORSE.decode(actual));
        }
    }

    @Test void traderSecondSlotCannotInheritDomesticSpotsOrRoan() {
        String species = "minecraft_trader_llama";
        boolean active = WildlifeMorphs.forms().get(species).contains("real_b");
        assertEquals(1, ShinyCharm.generatedChoice(species, new UUID(0x4c4c414d41L, 21), false));
        assertEquals(active ? 2 : 0, ShinyCharm.generatedChoice(species, new UUID(0x4c4c414d41L, 15), false));
        assertEquals(0, ShinyCharm.generatedChoice(species, new UUID(0x4c4c414d41L, 2), false));
        assertEquals(0, FieldWire.TRADER.decode(null));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++) {
            assertEquals(raw == 5 ? 1 : raw == 11 ? 2 : 0, FieldWire.TRADER.decode((byte) raw),
                    "trader byte " + raw);
        }
        for (byte slot = 0; slot <= 2; slot++) {
            var rows = new ArrayList<CompoundTag>();
            ShinyCharm.appendGenerated(rows, ID, FieldWire.TRADER.encode(slot), () -> rows.add(row(ID)));
            byte actual = rows.getFirst().getCompoundOrEmpty(KEY).getByteOr(ShinyCharm.COAT_KEY, (byte) -1);
            assertEquals(slot == 2 ? 11 : 4 + slot, actual);
            assertEquals(slot, FieldWire.TRADER.decode(actual));
        }
        assertEquals(2, FieldWire.STANDARD.decode((byte) 6));
        assertEquals(2, FieldWire.HORSE.decode((byte) 10));
    }

    @Test void onlyTheNewRecordReceivesThePersistentFieldByte() {
        for (byte slot = 0; slot <= 3; slot++) {
            var prior = row(ID);
            var rows = new ArrayList<>(List.of(prior));
            var next = row(ID);
            var data = new CompoundTag();
            data.putInt("another:decision", 9);
            next.put(KEY, data);
            ShinyCharm.appendGenerated(rows, ID, FieldWire.STANDARD.encode(slot), () -> rows.add(next));
            assertEquals(2, rows.size());
            assertEquals(row(ID), prior);
            var stored = next.getCompoundOrEmpty(KEY);
            assertEquals(9, stored.getIntOr("another:decision", -1));
            byte value = stored.getByteOr(ShinyCharm.COAT_KEY, (byte) -1);
            assertEquals(4 + slot, value);
            assertEquals(slot, ShinyCharm.fieldResult(value));
        }
        var empty = new ArrayList<CompoundTag>();
        ShinyCharm.appendGenerated(empty, ID, (byte) 5, () -> empty.add(row(ID)));
        assertEquals(5, empty.getFirst().getCompoundOrEmpty(KEY).getByteOr(ShinyCharm.COAT_KEY, (byte) -1));
    }

    @Test void cancelledAmbiguousOrAlreadyDecidedWritesAreUntouched() {
        var old = row(ID);
        var rows = new ArrayList<>(List.of(old));
        ShinyCharm.appendGenerated(rows, ID, (byte) 7, () -> {});
        assertEquals(List.of(row(ID)), rows);
        var other = new UUID(1, 2);
        ShinyCharm.appendGenerated(rows, ID, (byte) 7, () -> rows.add(row(other)));
        ShinyCharm.appendGenerated(rows, ID, (byte) 7, () -> rows.addAll(List.of(row(ID), row(other))));
        assertEquals(List.of(row(ID), row(other), row(ID), row(other)), rows);
        for (int raw = -1; raw <= 11; raw++) {
            var tag = row(ID);
            if (raw < 0) tag.putString(KEY, "unknown");
            else {
                var data = new CompoundTag();
                data.putByte(ShinyCharm.COAT_KEY, (byte) raw);
                tag.put(KEY, data);
            }
            var before = tag.copy();
            ShinyCharm.appendGenerated(rows, ID, (byte) 5, () -> rows.add(tag));
            assertEquals(before, tag);
        }
    }
}
