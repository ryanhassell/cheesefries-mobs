package org.realisticworldgen.fabric.fauna;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** The same event names drive nearby action sounds and the client's idle calls. */
public enum BigFaunaCall {
    BISON_BELLOW("mob.bison.bellow"),
    BISON_GRUNT("mob.bison.grunt"),
    BISON_CALF_BLEAT("mob.bison.calf.bleat"),
    BISON_ROLL("mob.bison.roll"),
    MOOSE_MOAN("mob.moose.moan"),
    MOOSE_CROAK("mob.moose.croak"),
    MOOSE_CALF_BLEAT("mob.moose.calf.bleat"),
    MOOSE_CHEW_SPLASH("mob.moose.chew_splash"),
    SAIGA_NASAL_GRUNT("mob.saiga.nasal_grunt"),
    SAIGA_ROAR("mob.saiga.roar"),
    SAIGA_LAMB_BLEAT("mob.saiga.lamb.bleat"),
    SNOW_LEOPARD_CHUFF("mob.snow_leopard.chuff"),
    SNOW_LEOPARD_MEW("mob.snow_leopard.mew"),
    SNOW_LEOPARD_YOWL("mob.snow_leopard.yowl"),
    SNOW_LEOPARD_HISS("mob.snow_leopard.hiss"),
    GREY_SEAL_MOAN("mob.grey_seal.moan"),
    GREY_SEAL_PUP_WAIL("mob.grey_seal.pup.wail"),
    GREY_SEAL_SNORT("mob.grey_seal.snort"),
    ELEPHANT_RUMBLE("mob.elephant.rumble"),
    ELEPHANT_TRUMPET("mob.elephant.trumpet"),
    ELEPHANT_CALF_SQUEAL("mob.elephant.calf.squeal"),
    ELEPHANT_DIG("mob.elephant.dig"),
    ELEPHANT_EAR_FLAP("mob.elephant.ear_flap"),
    HIPPO_HONK("mob.hippo.honk"),
    HIPPO_GRUNT("mob.hippo.grunt"),
    HIPPO_YAWN("mob.hippo.yawn"),
    HIPPO_CALF_SQUEAK("mob.hippo.calf.squeak"),
    CROCODILE_BELLOW("mob.crocodile.bellow"),
    CROCODILE_HATCHLING_CHIRP("mob.crocodile.hatchling.chirp"),
    CROCODILE_SNAP("mob.crocodile.snap"),
    ANDEAN_CONDOR_HISS("mob.andean_condor.hiss"),
    ANDEAN_CONDOR_CLACK("mob.andean_condor.clack"),
    ANDEAN_CONDOR_WHOOSH("mob.andean_condor.whoosh"),
    MARINE_IGUANA_SNEEZE("mob.marine_iguana.sneeze"),
    MARINE_IGUANA_HISS("mob.marine_iguana.hiss"),
    CROCODILE_HISS("mob.crocodile.hiss"),
    GIRAFFE_SNORT("mob.giraffe.snort"),
    GIRAFFE_HUM("mob.giraffe.hum"),
    GIRAFFE_CALF_BLEAT("mob.giraffe.calf.bleat"),
    GIRAFFE_NECK_THUD("mob.giraffe.neck_thud"),
    WHITE_RHINOCEROS_SNORT("mob.white_rhinoceros.snort"),
    WHITE_RHINOCEROS_PANT("mob.white_rhinoceros.pant"),
    WHITE_RHINOCEROS_CALF_SQUEAL("mob.white_rhinoceros.calf.squeal"),
    WHITE_RHINOCEROS_WALLOW("mob.white_rhinoceros.wallow"),
    WILDEBEEST_GNU("mob.wildebeest.gnu"),
    WILDEBEEST_SNORT("mob.wildebeest.snort"),
    WILDEBEEST_CALF_BLEAT("mob.wildebeest.calf.bleat"),
    WILDEBEEST_SPLASH_RUSH("mob.wildebeest.splash_rush"),
    LION_ROAR("mob.lion.roar"),
    LION_GROWL("mob.lion.growl"),
    LION_HUFF("mob.lion.huff"),
    LION_CUB_MEW("mob.lion.cub.mew"),
    LION_PURR_BREATH("mob.lion.purr_breath"),
    OSTRICH_BOOM("mob.ostrich.boom"),
    OSTRICH_HISS("mob.ostrich.hiss"),
    OSTRICH_CHICK_PEEP("mob.ostrich.chick.peep"),
    OSTRICH_FOOTFALL_RUN("mob.ostrich.footfall_run"),
    GORILLA_CHEST_BEAT("mob.gorilla.chest_beat"),
    GORILLA_HOOT("mob.gorilla.hoot"),
    GORILLA_GRUNT("mob.gorilla.grunt"),
    GORILLA_BARK("mob.gorilla.bark"),
    GORILLA_INFANT_WHIMPER("mob.gorilla.infant.whimper"),
    CHIMPANZEE_TREE("mob.chimpanzee.tree"),
    CHIMPANZEE_PANT("mob.chimpanzee.pant"),
    CHIMPANZEE_CHATTER("mob.chimpanzee.chatter"),
    CHIMPANZEE_SHRIEK("mob.chimpanzee.shriek"),
    SPIDER_MONKEY_WHINNY("mob.spider_monkey.whinny"),
    SPIDER_MONKEY_YELP("mob.spider_monkey.yelp"),
    PLAINS_ZEBRA_BARK("mob.plains_zebra.bark"),
    PLAINS_ZEBRA_SNORT("mob.plains_zebra.snort"),
    PLAINS_ZEBRA_BRAY("mob.plains_zebra.bray"),
    SPRINGBOK_BLEAT("mob.springbok.bleat"),
    SPRINGBOK_CRY("mob.springbok.cry"),
    SPRINGBOK_HUFF("mob.springbok.huff"),
    GERENUK_NIP("mob.gerenuk.nip"),
    GERENUK_WHISTLE("mob.gerenuk.whistle"),
    GERENUK_BLEAT("mob.gerenuk.bleat"),
    GEMSBOK_GRUNT("mob.gemsbok.grunt"),
    GEMSBOK_SNORT("mob.gemsbok.snort"),
    SECRETARYBIRD_CROAK("mob.secretarybird.croak"),
    SECRETARYBIRD_CRY("mob.secretarybird.cry"),
    SECRETARYBIRD_STAMP("mob.secretarybird.stamp"),
    SPOTTED_HYENA_WHOOP("mob.spotted_hyena.whoop"),
    SPOTTED_HYENA_LAUGH("mob.spotted_hyena.laugh"),
    SPOTTED_HYENA_GROWL("mob.spotted_hyena.growl"),
    AARDVARK_SNIFF("mob.aardvark.sniff"),
    AARDVARK_GRUNT("mob.aardvark.grunt"),
    AARDVARK_SCRAPE("mob.aardvark.scrape"),
    CRESTED_PORCUPINE_RATTLE("mob.crested_porcupine.rattle"),
    CRESTED_PORCUPINE_SNORT("mob.crested_porcupine.snort"),
    CRESTED_PORCUPINE_HUFF("mob.crested_porcupine.huff"),
    AFRICAN_WILD_DOG_HOO("mob.african_wild_dog.hoo"),
    AFRICAN_WILD_DOG_TWITTER("mob.african_wild_dog.twitter"),
    AFRICAN_WILD_DOG_YIP("mob.african_wild_dog.yip"),
    MANED_WOLF_BARK("mob.maned_wolf.bark"),
    MANED_WOLF_TAP("mob.maned_wolf.tap"),
    MANED_WOLF_GROWL("mob.maned_wolf.growl"),
    GRASS_MOUSE_RUSTLE("mob.grass_mouse.rustle"),
    GRASS_MOUSE_SQUEAK("mob.grass_mouse.squeak"),
    SATIN_BOWERBIRD_BURR("mob.satin_bowerbird.burr"),
    SATIN_BOWERBIRD_CHATTER("mob.satin_bowerbird.chatter"),
    SATIN_BOWERBIRD_CLICK("mob.satin_bowerbird.click"),
    SUPERB_LYREBIRD_SONG("mob.superb_lyrebird.song"),
    SUPERB_LYREBIRD_CLUCK("mob.superb_lyrebird.cluck"),
    SUPERB_LYREBIRD_RUSTLE("mob.superb_lyrebird.rustle"),
    THREE_TOED_SLOTH_WHISTLE("mob.three_toed_sloth.whistle"),
    THREE_TOED_SLOTH_SQUEAK("mob.three_toed_sloth.squeak"),
    THREE_TOED_SLOTH_GRIP("mob.three_toed_sloth.grip"),
    MALAYAN_COLUGO_CHIRP("mob.malayan_colugo.chirp"),
    MALAYAN_COLUGO_SQUEAL("mob.malayan_colugo.squeal"),
    MALAYAN_COLUGO_GLIDE("mob.malayan_colugo.glide"),
    SPECTACLED_FLYING_FOX_CHATTER("mob.spectacled_flying_fox.chatter"),
    SPECTACLED_FLYING_FOX_CRY("mob.spectacled_flying_fox.cry"),
    SPECTACLED_FLYING_FOX_BEATS("mob.spectacled_flying_fox.beats"),
    SOUTHERN_CASSOWARY_BOOM("mob.southern_cassowary.boom"),
    SOUTHERN_CASSOWARY_GRUNT("mob.southern_cassowary.grunt"),
    SOUTHERN_CASSOWARY_PEEP("mob.southern_cassowary.peep"),
    KAKAPO_CHINK("mob.kakapo.chink"),
    KAKAPO_SQUAWK("mob.kakapo.squawk"),
    KAKAPO_SCRAPE("mob.kakapo.scrape"),
    RHINOCEROS_HORNBILL_HONK("mob.rhinoceros_hornbill.honk"),
    RHINOCEROS_HORNBILL_CROAK("mob.rhinoceros_hornbill.croak"),
    RHINOCEROS_HORNBILL_CLACK("mob.rhinoceros_hornbill.clack"),
    JAGUAR_SAW("mob.jaguar.saw"),
    JAGUAR_SNARL("mob.jaguar.snarl"),
    JAGUAR_SPLASH("mob.jaguar.splash"),
    LEAFCUTTER_ANT_CLICK("mob.leafcutter_ant.click"),
    LEAFCUTTER_ANT_CUT("mob.leafcutter_ant.cut"),
    LEAFCUTTER_ANT_RUSTLE("mob.leafcutter_ant.rustle"),
    SHOEBILL_CLATTER("mob.shoebill.clatter"),
    SHOEBILL_GRUNT("mob.shoebill.grunt"),
    SHOEBILL_SNAP("mob.shoebill.snap"),
    COMMON_BASILISK_HISS("mob.common_basilisk.hiss"),
    COMMON_BASILISK_SCURRY("mob.common_basilisk.scurry"),
    COMMON_BASILISK_PATTER("mob.common_basilisk.patter"),
    GHARIAL_EXHALE("mob.gharial.exhale"),
    GHARIAL_HUFF("mob.gharial.huff"),
    GHARIAL_SWISH("mob.gharial.swish"),
    AMERICAN_WHITE_PELICAN_GRUMBLE("mob.american_white_pelican.grumble"),
    AMERICAN_WHITE_PELICAN_CROAK("mob.american_white_pelican.croak"),
    AMERICAN_WHITE_PELICAN_SPLASH("mob.american_white_pelican.splash"),
    ALLIGATOR_SNAPPING_TURTLE_HISS("mob.alligator_snapping_turtle.hiss"),
    ALLIGATOR_SNAPPING_TURTLE_RATTLE("mob.alligator_snapping_turtle.rattle"),
    ALLIGATOR_SNAPPING_TURTLE_CLACK("mob.alligator_snapping_turtle.clack"),
    AUSTRALIAN_LUNGFISH_BREATH("mob.australian_lungfish.breath"),
    AUSTRALIAN_LUNGFISH_KICK("mob.australian_lungfish.kick"),
    AUSTRALIAN_LUNGFISH_SIGH("mob.australian_lungfish.sigh");

    public final String key;

    private final SoundEvent sound;

    BigFaunaCall(String key) {
        this.key=key;
        this.sound=SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,key));
    }

    public SoundEvent event() {return sound;}

    static void register() {
        for(var call:values()) {
            var id=call.sound.location();
            if(!BuiltInRegistries.SOUND_EVENT.containsKey(id))
                Registry.register(BuiltInRegistries.SOUND_EVENT,id,call.sound);
        }
    }

    public void say(Entity source) {
        if(!source.level().isClientSide()&&!source.isSilent())
            source.playSound(event(),1F,.97F+source.getRandom().nextFloat()*.06F);
    }
}
