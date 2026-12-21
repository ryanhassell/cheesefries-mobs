package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LyrebirdNoteTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void remembersTheFirstInstrumentPitchAndDirectionAfterRetuning() {
        var at=new Vec3(7.5,68.5,9.5);
        var block=Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.INSTRUMENT,NoteBlockInstrument.FLUTE);
        var first=Lyrebird.Echo.note(block.setValue(NoteBlock.NOTE,0),at);
        var next=Lyrebird.Echo.note(block.setValue(NoteBlock.NOTE,24),at);
        assertSame(NoteBlockInstrument.FLUTE.getSoundEvent().value(),first.sound());
        assertEquals(.5F,first.pitch());
        assertEquals(2F,next.pitch());
        assertEquals(at,first.source());
    }

    @Test void skipsMobHeadsCustomSoundsAndReplacedBlocks() {
        assertNull(Lyrebird.Echo.note(Blocks.STONE.defaultBlockState(),Vec3.ZERO));
        for(var instrument:NoteBlockInstrument.values()) {
            var state=Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.INSTRUMENT,instrument)
                    .setValue(NoteBlock.NOTE,12);
            var note=Lyrebird.Echo.note(state,Vec3.ZERO);
            if(!instrument.isTunable())assertNull(note);
            else {
                assertSame(instrument.getSoundEvent().value(),note.sound());
                assertEquals(1F,note.pitch());
            }
        }
    }
}
