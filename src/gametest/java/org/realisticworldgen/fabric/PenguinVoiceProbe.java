package org.realisticworldgen.fabric;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;

/** Exercise the actual voice hooks of both species without adding birds to the world. */
public final class PenguinVoiceProbe {
    private PenguinVoiceProbe() {}

    public static void check(ServerLevel level) {
        check(new AdeliePenguin(PenguinContent.ADELIE_PENGUIN,level), "penguin", "bray");
        check(new EmperorPenguin(PenguinContent.EMPEROR_PENGUIN,level), "emperor_penguin", "trumpet");
        System.out.println("PENGUIN_VOICES_OK species=2 adult=2 chick=2 quiet=4");
    }

    private static void check(Penguin bird, String species, String display) {
        expect(bird.displaySound(),species,display);
        expect(bird.getAmbientSound(),species,display);
        expect(bird.alarmSound(),species,"alarm");
        expect(bird.getHurtSound(bird.damageSources().generic()),species,"hurt");
        expect(bird.getDeathSound(),species,"death");
        bird.setWork(Penguin.Work.HUDDLE);
        if (bird.getAmbientSound()!=null) throw new AssertionError("Calling in a huddle");
        bird.setWork(Penguin.Work.STAND);
        bird.setBaby(true);
        expect(bird.peepSound(),species,"chick.peep");
        expect(bird.getAmbientSound(),species,"chick.peep");
        float pitch = bird.getVoicePitch();
        if (pitch<.94F || pitch>1.06F) throw new AssertionError("Chick pitch "+pitch);
        bird.setWork(Penguin.Work.SHELTER);
        if (bird.getAmbientSound()!=null) throw new AssertionError("Calling under a parent");
    }

    private static void expect(SoundEvent event, String species, String part) {
        String key = "realistic_worldgen:mob."+species+"."+part;
        if (event==null || !event.location().toString().equals(key)) throw new AssertionError(key);
    }
}
