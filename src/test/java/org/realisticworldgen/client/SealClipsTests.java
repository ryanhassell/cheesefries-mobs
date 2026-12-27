package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;

import java.io.StringReader;

import static org.junit.jupiter.api.Assertions.*;

class SealClipsTests {
    private static final String FIXTURE = """
            {
              "poses": {
                "a": {
                  "torso":{"rotation":[0,170,1],"offset":[1,2,3]}, "hind":{"rotation":[2,3,4]},
                  "head":{"rotation":[-4,0,11]}, "ff_l":{"rotation":[5,6,7]}, "ff_r":{"rotation":[-5,-6,-7]},
                  "hf_l":{"rotation":[8,9,10]}, "hf_r":{"rotation":[-8,-9,-10],"offset":[4,6,8]}
                },
                "b": {
                  "torso":{"rotation":[6,-170,-1]}, "hind":{"rotation":[0,0,0]},
                  "head":{"rotation":[0,0,0]}, "ff_l":{"rotation":[0,0,0]}, "ff_r":{"rotation":[0,0,0]},
                  "hf_l":{"rotation":[0,0,0]}, "hf_r":{"rotation":[0,0,0]}
                },
                "c": {
                  "torso":{"rotation":[12,0,3]}, "hind":{"rotation":[0,0,0]},
                  "head":{"rotation":[0,0,0]}, "ff_l":{"rotation":[0,0,0]}, "ff_r":{"rotation":[0,0,0]},
                  "hf_l":{"rotation":[0,0,0]}, "hf_r":{"rotation":[0,0,0]}
                }
              },
              "clips": {
                "idle":{"length":8,"loop":"once","keyposes":[
                  {"t":0,"pose":"a","i":"step"},{"t":2,"pose":"b"},{"t":8,"pose":"a"}]},
                "haul":{"length":6,"loop":"once","keyposes":[
                  {"t":0,"pose":"a","i":"smooth"},{"t":2,"pose":"b","i":"smooth"},{"t":6,"pose":"c"}]},
                "swim":{"length":8,"loop":"loop","keyposes":[
                  {"t":0,"pose":"a","i":"smooth"},{"t":2,"pose":"b","i":"smooth"},
                  {"t":6,"pose":"c","i":"smooth"},{"t":8,"pose":"a"}]}
              }
            }
            """;

    private final float[] out = new float[SealClips.SIZE];

    @Test void stepSwitchesOnTheKeyAndLinearUsesRawEulerDegreesAndOffsets() {
        var clip = SealClips.read(new StringReader(FIXTURE)).get("idle");
        clip.sample(Math.nextDown(.25F), out);
        assertArrayEquals(new float[]{
                0,170,1,1,2,3, 2,3,4,0,0,0, -4,0,11,0,0,0, 5,6,7,0,0,0,
                -5,-6,-7,0,0,0, 8,9,10,0,0,0, -8,-9,-10,4,6,8
        }, out);
        clip.sample(.25F, out);
        assertEquals(6, out[SealClips.TORSO]);
        assertEquals(0, out[SealClips.HF_R + 5]);
        clip.sample(.625F, out);
        assertEquals(0, out[SealClips.TORSO + 1]);
        assertEquals(1.5F, out[SealClips.TORSO + 5]);
        assertEquals(-2, out[SealClips.HEAD]);
        assertEquals(4, out[SealClips.HF_R + 5]);
    }

    @Test void onceClampsAndHasFlatEndsWithUnevenlySpacedKeys() {
        var clip = SealClips.read(new StringReader(FIXTURE)).get("haul");
        clip.sample(-1, out);
        assertEquals(0, out[SealClips.TORSO]);
        clip.sample(1 / 6F, out);
        assertEquals(2.5F, out[SealClips.TORSO], .00001F);
        clip.sample(4 / 6F, out);
        assertEquals(10, out[SealClips.TORSO], .00001F);
        clip.sample(2, out);
        assertEquals(12, out[SealClips.TORSO]);
    }

    @Test void loopWrapsBothTimeAndTheTangentAcrossTheSharedEndKey() {
        var clip = SealClips.read(new StringReader(FIXTURE)).get("swim");
        // At frames 0, 2, 6 and 8 the slopes are -1.5, 2, -1 and -1.5 degrees per frame.
        clip.sample(1.125F, out);
        assertEquals(2.125F, out[SealClips.TORSO]);
        clip.sample(.5F, out);
        assertEquals(10.5F, out[SealClips.TORSO]);
        clip.sample(-.125F, out);
        assertEquals(6.125F, out[SealClips.TORSO]);
        clip.sample(1F, out);
        assertEquals(0, out[SealClips.TORSO]);
    }

    @Test void invalidLayoutsIdentifyTheProblem() {
        invalid("ff_l", "other", "a.ff_l");
        invalid("[2,3,4]", "[2,3]", "a.hind.rotation");
        invalid("\"pose\":\"b\"", "\"pose\":\"unknown\"", "unknown pose");
        invalid("\"t\":2", "\"t\":0", "key 1");
        invalid("\"t\":8", "\"t\":7", "frame 0 to 8");
        invalid("smooth", "spline", "interpolation");
        invalid("\"once\"", "\"loop\"", "haul loop endpoints");
    }

    private static void invalid(String before, String after, String message) {
        var ex = assertThrows(IllegalArgumentException.class,
                () -> SealClips.read(new StringReader(FIXTURE.replace(before, after))));
        assertTrue(ex.getMessage().contains(message), ex::getMessage);
    }
}
