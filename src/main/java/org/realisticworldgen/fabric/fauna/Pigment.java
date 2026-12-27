package org.realisticworldgen.fabric.fauna;

/** Common coats share gentle color ramps. Rare coats have their own authored markings. */
enum Pigment {
    // Directly painted pixels. No ramp or fallback tint.
    INK(0, 0, 0, 0),
    // Fur, feathers and scales
    CHESTNUT(0x2f1511, 0x984527, 0xffcc94, 59),
    MAHOGANY(0x170f11, 0x592820, 0xd79165, 62),
    UMBER(0x1a120e, 0x64402a, 0xd5ab76, 68),
    CINNAMON(0x471d14, 0xc26b39, 0xffdfa2, 60),
    TAWNY(0x36190d, 0xbd7836, 0xffda92, 60),
    HONEY(0x573712, 0xda9636, 0xffebac, 66),
    RUSSET(0x421715, 0xb14c21, 0xffae67, 60),
    BRONZE(0x281b0c, 0x975a23, 0xebc475, 65),
    BUFF(0x65422e, 0xd9b57b, 0xfff4d2, 62),
    SAND(0x6b4f32, 0xceb885, 0xfff6d7, 60),
    FAWN(0x624432, 0xbb906d, 0xffe6bc, 61),
    DOVE(0x443f49, 0xb7b0ae, 0xf3ebe3, 63),
    ASH(0x2c2729, 0x82766e, 0xe3d8c8, 68),
    SLATE(0x151824, 0x475067, 0xa8b5c4, 67),
    SMOKE(0x131417, 0x3d3b40, 0x969796, 66),
    PEWTER(0x303742, 0x939fac, 0xe9f5f8, 64),
    FROST(0x42576a, 0xadc8d9, 0xf4ffff, 60),
    MOSS(0x18230f, 0x5c6c2c, 0xcfdf81, 60),
    SAGE(0x33452c, 0x9ead79, 0xeaf4c2, 64),
    OLIVE(0x1e1e0e, 0x7d742c, 0xdfda89, 63),
    // Water, wing iridescence and mineral hues
    INDIGO(0x131127, 0x343681, 0xb9c5f5, 65),
    COBALT(0x0c1c36, 0x2b5f9a, 0x96dbff, 63),
    TEAL(0x04252b, 0x14717b, 0x91e4d1, 64),
    SEA_GLASS(0x234f50, 0x81cdc1, 0xdffff0, 63),
    SILVER(0x38485c, 0xbcc8cb, 0xf1fcff, 68),
    CORAL(0x521b29, 0xda6052, 0xffc898, 66),
    BLUSH(0x593339, 0xd69893, 0xffede2, 59),
    LILAC(0x463050, 0xb193c6, 0xffefff, 63),
    LAVENDER(0x443964, 0x978ae0, 0xe6e4ff, 70),
    EMBER(0x4c0d0c, 0xd0401c, 0xffb037, 68),
    AMBER(0x4f290a, 0xe0871c, 0xffeb8a, 71),
    SULFUR(0x4e410c, 0xf0c945, 0xffffcd, 66);

    final WildlifeMorphs.Palette palette;
    Pigment(int shadow, int mid, int light, int strength) {
        palette = new WildlifeMorphs.Palette(shadow, mid, light, strength);
    }
}
