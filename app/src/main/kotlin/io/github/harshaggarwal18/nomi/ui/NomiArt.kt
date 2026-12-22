package io.github.harshaggarwal18.nomi.ui

import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.harshaggarwal18.nomi.R
import io.github.harshaggarwal18.nomi.core.Flavour
import io.github.harshaggarwal18.nomi.core.Kind
import io.github.harshaggarwal18.nomi.core.Moment
import io.github.harshaggarwal18.nomi.core.RestingFace
import io.github.harshaggarwal18.nomi.data.Avatar

/** The shelves of the outfit picker. */
enum class OutfitGroup(val title: String) {
    CLASSICS("Classics"),
    DRESS_UP("Dress-up"),
    ONESIES("Onesies"),
    DESI("Desi"),
}

/**
 * One outfit: its picture, its name for the picker and for TalkBack, and its shelf.
 * Outfits are saved by their place in the list, so new ones only ever go at the end.
 */
class Outfit(@DrawableRes val picture: Int, val name: String, val group: OutfitGroup = OutfitGroup.CLASSICS)

/**
 * Every picture of one avatar. Classic is the first Sparkle Cloud art and lacks a few faces,
 * so it borrows the closest one it has.
 */
class ArtSet(
    @DrawableRes val happy: Int,
    @DrawableRes val surprised: Int,
    @DrawableRes val thinking: Int,
    @DrawableRes val excited: Int,
    @DrawableRes val wink: Int,
    @DrawableRes val sleepy: Int,
    @DrawableRes val sad: Int,
    @DrawableRes val worried: Int,
    @DrawableRes val love: Int,
    /** Half hidden behind the right edge of its picture. Null: Classic slides its whole face instead. */
    @DrawableRes val peek: Int?,
    @DrawableRes val shh: Int,
    @DrawableRes val listening: Int,
    @DrawableRes val confused: Int,
    @DrawableRes val proud: Int,
    @DrawableRes val hungry: Int,
    @DrawableRes val full: Int,
    @DrawableRes val eating: Int,
    @DrawableRes val empty: Int,
    val flavours: Map<Flavour, Int>,
    /** Animations this avatar has. A moment missing here shows its still picture. */
    val animations: Map<Moment, Int>,
    /** Outfit 1 is the first entry; outfit 0 is no outfit. */
    val outfits: List<Outfit>,
    /** The round background behind the floating buddy, when it is switched on: its app icon's background. */
    @DrawableRes val backdrop: Int,
)

/** Which picture or animation goes with each state, for the avatar chosen in settings. */
object NomiArt {

    val classic = ArtSet(
        happy = R.drawable.nomi_face_happy,
        surprised = R.drawable.nomi_face_surprised,
        thinking = R.drawable.nomi_face_thinking,
        excited = R.drawable.nomi_face_excited,
        wink = R.drawable.nomi_face_wink,
        sleepy = R.drawable.nomi_face_sleepy,
        sad = R.drawable.nomi_face_sad,
        worried = R.drawable.nomi_face_sad,
        love = R.drawable.nomi_face_love,
        peek = null,
        shh = R.drawable.nomi_face_wink,
        listening = R.drawable.nomi_face_excited,
        confused = R.drawable.nomi_face_thinking,
        proud = R.drawable.nomi_face_love,
        hungry = R.drawable.nomi_task_hungry,
        full = R.drawable.nomi_task_full,
        eating = R.drawable.nomi_task_eating,
        empty = R.drawable.nomi_task_empty,
        flavours = mapOf(
            Flavour.FOOD to R.drawable.nomi_task_food,
            Flavour.SHOPPING to R.drawable.nomi_task_shopping,
            Flavour.CALL to R.drawable.nomi_task_call,
            Flavour.STUDY to R.drawable.nomi_task_study,
            Flavour.EXERCISE to R.drawable.nomi_task_exercise,
            Flavour.MONEY to R.drawable.nomi_task_money,
            Flavour.TRAVEL to R.drawable.nomi_task_travel,
            Flavour.SLEEP to R.drawable.nomi_task_sleep,
            // Classic has no pictures for these three: the nearest faces stand in.
            Flavour.HEALTH to R.drawable.nomi_task_exercise,
            Flavour.WORK to R.drawable.nomi_face_thinking,
            Flavour.GIFT to R.drawable.nomi_face_love,
        ),
        animations = mapOf(
            Moment.HUNGRY to R.raw.nomi_anim_hungry,
            Moment.EATING to R.raw.nomi_anim_eating,
            Moment.EXCITED to R.raw.nomi_anim_excited,
            Moment.FULL to R.raw.nomi_anim_full,
            Moment.SAD to R.raw.nomi_anim_sad,
        ),
        outfits = emptyList(),
        backdrop = R.drawable.ic_launcher_background,
    )

    val nomi = ArtSet(
        happy = R.drawable.boy_face_happy,
        surprised = R.drawable.boy_face_surprised,
        thinking = R.drawable.boy_face_thinking,
        excited = R.drawable.boy_face_excited,
        wink = R.drawable.boy_face_wink,
        sleepy = R.drawable.boy_face_sleepy,
        sad = R.drawable.boy_face_sad,
        worried = R.drawable.boy_face_worried,
        love = R.drawable.boy_face_love,
        peek = R.drawable.boy_face_peek,
        shh = R.drawable.boy_face_shh,
        listening = R.drawable.boy_face_listening,
        confused = R.drawable.boy_face_confused,
        proud = R.drawable.boy_face_proud,
        hungry = R.drawable.boy_face_hungry,
        full = R.drawable.boy_task_full,
        eating = R.drawable.boy_task_eating,
        empty = R.drawable.boy_task_empty,
        flavours = mapOf(
            Flavour.FOOD to R.drawable.boy_task_food,
            Flavour.SHOPPING to R.drawable.boy_task_shopping,
            Flavour.CALL to R.drawable.boy_task_call,
            Flavour.STUDY to R.drawable.boy_task_study,
            Flavour.EXERCISE to R.drawable.boy_task_exercise,
            Flavour.MONEY to R.drawable.boy_task_money,
            Flavour.TRAVEL to R.drawable.boy_task_travel,
            Flavour.SLEEP to R.drawable.boy_task_sleep,
            Flavour.HEALTH to R.drawable.boy_task_health,
            Flavour.WORK to R.drawable.boy_task_work,
            Flavour.GIFT to R.drawable.boy_task_gift,
        ),
        animations = mapOf(
            Moment.HUNGRY to R.raw.boy_anim_hungry,
            Moment.EATING to R.raw.boy_anim_eating,
            Moment.EXCITED to R.raw.boy_anim_excited,
            Moment.FULL to R.raw.boy_anim_full,
            Moment.SAD to R.raw.boy_anim_sad,
            Moment.PEEK_IN to R.raw.boy_anim_peek_in,
            Moment.PEEK_OUT to R.raw.boy_anim_peek_out,
            Moment.WAVE to R.raw.boy_anim_wave,
            Moment.POP_IN to R.raw.boy_anim_pop_in,
            Moment.SLEEP to R.raw.boy_anim_sleep,
            Moment.SEND to R.raw.boy_anim_send,
            Moment.COIN to R.raw.boy_anim_coin,
            Moment.SAVED to R.raw.boy_anim_saved,
        ),
        outfits = listOf(
            Outfit(R.drawable.boy_outfit_1, "Superhero cape"),
            Outfit(R.drawable.boy_outfit_2, "Denim vest"),
            Outfit(R.drawable.boy_outfit_3, "Winter beanie"),
            Outfit(R.drawable.boy_outfit_4, "Pirate hat"),
            Outfit(R.drawable.boy_outfit_5, "Astronaut helmet"),
            Outfit(R.drawable.boy_outfit_6, "Chef hat"),
            Outfit(R.drawable.boy_outfit_7, "Rain hood"),
            Outfit(R.drawable.boy_outfit_8, "Festive turban"),
            Outfit(R.drawable.boy_outfit_9, "Rubber duck"),
            Outfit(R.drawable.boy_outfit_10, "Octopus hat"),
            Outfit(R.drawable.boy_outfit_11, "Traffic cone"),
            Outfit(R.drawable.boy_outfit_12, "UFO hat"),
            Outfit(R.drawable.boy_outfit_13, "Rainbow rocker", OutfitGroup.DRESS_UP),
            Outfit(R.drawable.boy_outfit_14, "Angry volcano", OutfitGroup.DRESS_UP),
            Outfit(R.drawable.boy_outfit_15, "Sumo champion", OutfitGroup.DRESS_UP),
            Outfit(R.drawable.boy_outfit_16, "Banana clown", OutfitGroup.DRESS_UP),
            Outfit(R.drawable.boy_outfit_17, "Neon skater", OutfitGroup.DRESS_UP),
            Outfit(R.drawable.boy_outfit_18, "Rickshaw raja", OutfitGroup.DRESS_UP),
            Outfit(R.drawable.boy_outfit_19, "Cactus cowboy", OutfitGroup.DRESS_UP),
            Outfit(R.drawable.boy_outfit_20, "Disco king", OutfitGroup.DRESS_UP),
            Outfit(R.drawable.boy_outfit_21, "Samurai", OutfitGroup.DRESS_UP),
            Outfit(R.drawable.boy_outfit_22, "Mad scientist", OutfitGroup.DRESS_UP),
            Outfit(R.drawable.boy_outfit_23, "Frog", OutfitGroup.ONESIES),
            Outfit(R.drawable.boy_outfit_24, "Burger", OutfitGroup.ONESIES),
            Outfit(R.drawable.boy_outfit_25, "Grumpy penguin", OutfitGroup.ONESIES),
            Outfit(R.drawable.boy_outfit_26, "Robot", OutfitGroup.ONESIES),
            Outfit(R.drawable.boy_outfit_27, "Dinosaur", OutfitGroup.ONESIES),
            Outfit(R.drawable.boy_outfit_28, "Ice cream", OutfitGroup.ONESIES),
            Outfit(R.drawable.boy_outfit_29, "Panda", OutfitGroup.ONESIES),
            Outfit(R.drawable.boy_outfit_30, "Rocket", OutfitGroup.ONESIES),
            Outfit(R.drawable.boy_outfit_31, "Ghost", OutfitGroup.ONESIES),
            Outfit(R.drawable.boy_outfit_32, "Kulhad chai", OutfitGroup.ONESIES),
            Outfit(R.drawable.boy_outfit_33, "Pahadi Garhwali", OutfitGroup.DESI),
            Outfit(R.drawable.boy_outfit_34, "Pahadi Kumaoni", OutfitGroup.DESI),
            Outfit(R.drawable.boy_outfit_35, "Marwari Seth", OutfitGroup.DESI),
        ),
        backdrop = R.drawable.ic_launcher_boy_background,
    )

    val poni = ArtSet(
        happy = R.drawable.poni_face_happy,
        surprised = R.drawable.poni_face_surprised,
        thinking = R.drawable.poni_face_thinking,
        excited = R.drawable.poni_face_excited,
        wink = R.drawable.poni_face_wink,
        sleepy = R.drawable.poni_face_sleepy,
        sad = R.drawable.poni_face_sad,
        worried = R.drawable.poni_face_worried,
        love = R.drawable.poni_face_love,
        peek = R.drawable.poni_face_peek,
        shh = R.drawable.poni_face_shh,
        listening = R.drawable.poni_face_listening,
        confused = R.drawable.poni_face_confused,
        proud = R.drawable.poni_face_proud,
        hungry = R.drawable.poni_face_hungry,
        full = R.drawable.poni_task_full,
        eating = R.drawable.poni_task_eating,
        empty = R.drawable.poni_task_empty,
        flavours = mapOf(
            Flavour.FOOD to R.drawable.poni_task_food,
            Flavour.SHOPPING to R.drawable.poni_task_shopping,
            Flavour.CALL to R.drawable.poni_task_call,
            Flavour.STUDY to R.drawable.poni_task_study,
            Flavour.EXERCISE to R.drawable.poni_task_exercise,
            Flavour.MONEY to R.drawable.poni_task_money,
            Flavour.TRAVEL to R.drawable.poni_task_travel,
            Flavour.SLEEP to R.drawable.poni_task_sleep,
            Flavour.HEALTH to R.drawable.poni_task_health,
            Flavour.WORK to R.drawable.poni_task_work,
            Flavour.GIFT to R.drawable.poni_task_gift,
        ),
        animations = mapOf(
            Moment.HUNGRY to R.raw.poni_anim_hungry,
            Moment.EATING to R.raw.poni_anim_eating,
            Moment.EXCITED to R.raw.poni_anim_excited,
            Moment.FULL to R.raw.poni_anim_full,
            Moment.SAD to R.raw.poni_anim_sad,
            Moment.PEEK_IN to R.raw.poni_anim_peek_in,
            Moment.PEEK_OUT to R.raw.poni_anim_peek_out,
            Moment.WAVE to R.raw.poni_anim_wave,
            Moment.POP_IN to R.raw.poni_anim_pop_in,
            Moment.SLEEP to R.raw.poni_anim_sleep,
            Moment.SEND to R.raw.poni_anim_send,
            Moment.COIN to R.raw.poni_anim_coin,
            Moment.SAVED to R.raw.poni_anim_saved,
        ),
        outfits = listOf(
            Outfit(R.drawable.poni_outfit_1, "Heart sunglasses"),
            Outfit(R.drawable.poni_outfit_2, "Cherry clips"),
            Outfit(R.drawable.poni_outfit_3, "Bow crown"),
            Outfit(R.drawable.poni_outfit_4, "Lace and pearls"),
            Outfit(R.drawable.poni_outfit_5, "Flower crown"),
            Outfit(R.drawable.poni_outfit_6, "Bunny ears"),
            Outfit(R.drawable.poni_outfit_7, "Pearl tiara"),
            Outfit(R.drawable.poni_outfit_8, "Angel halo"),
            Outfit(R.drawable.poni_outfit_9, "Rainbow unicorn", OutfitGroup.DRESS_UP),
            Outfit(R.drawable.poni_outfit_10, "Chilli queen", OutfitGroup.DRESS_UP),
            Outfit(R.drawable.poni_outfit_11, "Bubblegum pop star", OutfitGroup.DRESS_UP),
            Outfit(R.drawable.poni_outfit_12, "Mermaid", OutfitGroup.DRESS_UP),
            Outfit(R.drawable.poni_outfit_13, "Ladybug garden", OutfitGroup.DRESS_UP),
            Outfit(R.drawable.poni_outfit_14, "Roller disco", OutfitGroup.DRESS_UP),
            Outfit(R.drawable.poni_outfit_15, "Detective diva", OutfitGroup.DRESS_UP),
            Outfit(R.drawable.poni_outfit_16, "Peacock royal", OutfitGroup.DRESS_UP),
            Outfit(R.drawable.poni_outfit_17, "Sleepy moon witch", OutfitGroup.DRESS_UP),
            Outfit(R.drawable.poni_outfit_18, "Bunny", OutfitGroup.ONESIES),
            Outfit(R.drawable.poni_outfit_19, "Strawberry", OutfitGroup.ONESIES),
            Outfit(R.drawable.poni_outfit_20, "Cat", OutfitGroup.ONESIES),
            Outfit(R.drawable.poni_outfit_21, "Butterfly", OutfitGroup.ONESIES),
            Outfit(R.drawable.poni_outfit_22, "Cupcake", OutfitGroup.ONESIES),
            Outfit(R.drawable.poni_outfit_23, "Owl", OutfitGroup.ONESIES),
            Outfit(R.drawable.poni_outfit_24, "Grumpy bee", OutfitGroup.ONESIES),
            Outfit(R.drawable.poni_outfit_25, "Snowman", OutfitGroup.ONESIES),
            Outfit(R.drawable.poni_outfit_26, "Jellyfish", OutfitGroup.ONESIES),
            Outfit(R.drawable.poni_outfit_27, "Jalebi", OutfitGroup.ONESIES),
            Outfit(R.drawable.poni_outfit_28, "Pahadi gulabi", OutfitGroup.DESI),
            Outfit(R.drawable.poni_outfit_29, "Pahadi Garhwali", OutfitGroup.DESI),
            Outfit(R.drawable.poni_outfit_30, "Pahadi Kumaoni", OutfitGroup.DESI),
            Outfit(R.drawable.poni_outfit_31, "Marwari Sethani", OutfitGroup.DESI),
        ),
        backdrop = R.drawable.ic_launcher_poni_background,
    )

    fun set(avatar: Avatar): ArtSet = when (avatar) {
        Avatar.CLASSIC -> classic
        Avatar.NOMI -> nomi
        Avatar.PONI -> poni
    }

    private class Look(val avatar: Avatar, val outfit: Int)

    // Compose state, so every screen that shows Nomi redraws when the avatar or outfit changes.
    private var look by mutableStateOf(Look(Avatar.CLASSIC, 0))

    /** Called by the app whenever settings change, before anything else reacts to them. */
    fun use(avatar: Avatar, outfit: Int) {
        if (look.avatar != avatar || look.outfit != outfit) look = Look(avatar, outfit)
    }

    val avatar: Avatar get() = look.avatar

    /** What the buddy is called on screen. The app is Nomi either way. */
    val name: String get() = if (look.avatar == Avatar.PONI) "Poni" else "Nomi"
    val art: ArtSet get() = set(look.avatar)

    /** The outfit worn now, or null for none (or one this avatar does not have). */
    val outfit: Outfit? get() = art.outfits.getOrNull(look.outfit - 1)

    /** Nomi smiling, in the outfit it wears. Used wherever Nomi just says hello. */
    @get:DrawableRes val portrait: Int get() = outfit?.picture ?: art.happy

    @get:DrawableRes val faceHappy: Int get() = art.happy
    @get:DrawableRes val faceSurprised: Int get() = art.surprised
    @get:DrawableRes val faceThinking: Int get() = art.thinking
    @get:DrawableRes val faceExcited: Int get() = art.excited
    @get:DrawableRes val faceWink: Int get() = art.wink
    @get:DrawableRes val faceSleepy: Int get() = art.sleepy
    @get:DrawableRes val faceSad: Int get() = art.sad
    @get:DrawableRes val faceWorried: Int get() = art.worried
    @get:DrawableRes val faceShh: Int get() = art.shh
    @get:DrawableRes val faceListening: Int get() = art.listening
    @get:DrawableRes val faceConfused: Int get() = art.confused
    @get:DrawableRes val faceProud: Int get() = art.proud
    /**
     * The half-hidden picture for resting at the screen edge. Only the plain buddy has one, so
     * with an outfit on there is none: the outfit picture itself slides half out of sight instead.
     */
    @get:DrawableRes val facePeek: Int? get() = if (outfit != null) null else art.peek
    @get:DrawableRes val hungry: Int get() = art.hungry
    @get:DrawableRes val full: Int get() = art.full

    @DrawableRes
    fun resting(face: RestingFace): Int = if (outfit != null) portrait else when (face) {
        RestingFace.HAPPY -> portrait
        RestingFace.WORRIED -> art.worried
        RestingFace.FULL -> art.full
        RestingFace.SLEEPY -> art.sleepy
    }

    /** The animation for a moment, or null if this avatar has none. Each plays once, then Nomi rests again. */
    @RawRes
    fun animation(moment: Moment): Int? =
        // The outfits are still pictures; these moments would show the buddy without its outfit
        // while it rests, so with an outfit on it just stays dressed.
        if (outfit != null && moment in DRESSED_MOMENTS) null else art.animations[moment]

    private val DRESSED_MOMENTS = setOf(Moment.PEEK_IN, Moment.PEEK_OUT, Moment.POP_IN)

    /** A still stand-in when motion is off, battery saver is on, or Android is older than 9. */
    @DrawableRes
    fun still(moment: Moment): Int {
        val a = art
        return when (moment) {
            Moment.HUNGRY -> a.hungry
            Moment.EATING -> a.eating
            Moment.EXCITED -> a.excited
            Moment.FULL -> a.full
            Moment.SAD -> a.empty
            Moment.PEEK_IN -> facePeek ?: if (outfit != null) portrait else a.wink
            Moment.PEEK_OUT, Moment.WAVE, Moment.POP_IN -> portrait
            Moment.SLEEP -> a.sleepy
            Moment.SEND -> a.wink
            Moment.COIN -> a.flavours.getValue(Flavour.MONEY)
            Moment.SAVED -> a.proud
        }
    }

    @DrawableRes
    fun flavour(flavour: Flavour): Int = art.flavours[flavour] ?: art.happy

    /** Icon for a row in the list: its flavour, or a plain face. */
    @DrawableRes
    fun icon(flavour: Flavour?, kind: Kind): Int = when {
        flavour != null -> flavour(flavour)
        kind == Kind.NOTE -> art.thinking
        else -> art.happy
    }

    fun label(flavour: Flavour): String = flavour.name.lowercase().replaceFirstChar { it.uppercase() }
}
