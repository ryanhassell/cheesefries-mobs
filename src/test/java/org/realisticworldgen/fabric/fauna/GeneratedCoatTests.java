package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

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
        assertEquals(0, ShinyCharm.fieldResult(null, true));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++) {
            byte value = (byte) raw;
            assertEquals(raw == 10 ? 2 : raw == 6 ? 0 : ShinyCharm.fieldResult(value),
                    ShinyCharm.fieldResult(value, true), "horse byte " + raw);
            assertEquals(ShinyCharm.fieldResult(value), ShinyCharm.fieldResult(value, false));
        }
        assertEquals(6, ShinyCharm.encodedField((byte) 2, false));
        for (byte slot = 0; slot <= 2; slot++) {
            var rows = new ArrayList<CompoundTag>();
            ShinyCharm.appendGenerated(rows, ID, ShinyCharm.encodedField(slot, true), () -> rows.add(row(ID)));
            byte actual = rows.getFirst().getCompoundOrEmpty(KEY).getByteOr(ShinyCharm.COAT_KEY, (byte) -1);
            assertEquals(slot == 2 ? 10 : 4 + slot, actual);
            assertEquals(slot, ShinyCharm.fieldResult(actual, true));
        }
    }

    @Test void onlyTheNewRecordReceivesThePersistentFieldByte() {
        for (byte slot = 0; slot <= 3; slot++) {
            var prior = row(ID);
            var rows = new ArrayList<>(List.of(prior));
            var next = row(ID);
            var data = new CompoundTag();
            data.putInt("another:decision", 9);
            next.put(KEY, data);
            ShinyCharm.appendGenerated(rows, ID, ShinyCharm.encodedField(slot, false), () -> rows.add(next));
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
        for (int raw = -1; raw <= 10; raw++) {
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
