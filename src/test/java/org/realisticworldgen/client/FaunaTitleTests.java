package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.WildlifeDiscoveries.Entry;

import static org.junit.jupiter.api.Assertions.*;

class FaunaTitleTests {
    @Test void undersizedGuiKeepsTheBookAndItsTargetsOnScreen() {
        // 1280x720 at auto scale 3 can become scale 4 with the Unicode font enabled.
        assertEquals(.75f, FaunaMinecraftiaScreen.bookScale(320, 180));
        assertEquals(1f, FaunaMinecraftiaScreen.bookScale(304, 232));
        assertEquals(1f, FaunaMinecraftiaScreen.bookScale(639, 479));
        assertEquals(2f, FaunaMinecraftiaScreen.bookScale(640, 480));
        for (int[] view : new int[][]{{160,120}, {256,144}, {320,180}, {342,192}, {480,270}, {1920,1080}}) {
            float scale = FaunaMinecraftiaScreen.bookScale(view[0], view[1]);
            int left = (view[0] - Math.round(304 * scale)) / 2;
            int top = (view[1] - Math.round(232 * scale)) / 2;
            assertTrue(left >= 0 && top >= 0);
            assertTrue(top + Math.round(232 * scale) <= view[1]);
            assertTrue(left + Math.round(304 * scale) <= view[0]);
            assertTrue(Math.round(19 * scale) > 0);
        }
    }

    @Test void longNamesClearTheClickableHeartAndLoupe() {
        var jerboa = new Entry("lesser_egyptian_jerboa", "base", true, "", 0, 0);
        // The English Folio name is 118 px. Include odd widths and longer translations.
        for (int width : new int[]{72, 74, 75, 90, 105, 118, 211}) {
            var slot = FaunaMinecraftiaScreen.profileName(jerboa, width);
            int span = Math.min(width, slot.limit());
            int left = slot.center() - Math.round(span / 2f);
            assertTrue(left >= 182 && left + span <= 272, "title width " + width);
            assertEquals(Math.min(width, 90), span);
        }
        assertEquals(219, FaunaMinecraftiaScreen.profileName(jerboa, 72).center());
    }

    @Test void absentHeartKeepsTheOriginalNameArea() {
        var hidden = new Entry("lesser_egyptian_jerboa", "base", false, "", 0, 0);
        var wild = new Entry("spider_monkey", "base", true, "", 0, 0);
        for (var row : java.util.List.of(hidden, wild)) {
            var slot = FaunaMinecraftiaScreen.profileName(row, 140);
            assertEquals(219, slot.center());
            assertEquals(105, slot.limit());
        }
    }

    @Test void treatTooltipReservesTheFrameEvenAtTheTopOfTheHeart() {
        // A 138 px label fits exactly to the right of x=170, leaving no room for the frame.
        for (int width = 320; width <= 325; width++) {
            int x = (width - 304) / 2 + 162;
            var pos = FaunaMinecraftiaScreen.FIELD_NOTE_POSITION.positionTooltip(width, 240, x, 15, 138, 70);
            assertTrue(pos.x() >= 4 && pos.x() + 138 <= width - 4);
            assertTrue(pos.y() >= 4 && pos.y() + 70 <= 236);
        }
    }

    @Test void compactTooltipCanUseBothPagesAndClearTheHeartOrCaption() {
        for (int limit : new int[]{195, 220}) {
            assertEquals(148, FaunaMinecraftiaScreen.noteWidth(85, limit));
            assertEquals(150, FaunaMinecraftiaScreen.noteWidth(170, limit));
            assertEquals(limit, FaunaMinecraftiaScreen.noteWidth(500, limit));
        }
        var position = FaunaMinecraftiaScreen.FIELD_NOTE_POSITION;
        var heart = position.positionTooltip(160, 120, 85, 10, 148, 70);
        var caption = position.positionTooltip(160, 120, 98, 87, 148, 70);
        assertTrue(heart.x() >= 4 && heart.x() + 148 <= 156);
        assertTrue(heart.y() > 14 && heart.y() + 70 <= 116);
        assertTrue(caption.y() >= 4 && caption.y() + 70 < 83);
    }
}
