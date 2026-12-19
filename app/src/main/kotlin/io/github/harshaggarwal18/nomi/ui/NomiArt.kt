package io.github.harshaggarwal18.nomi.ui

import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import io.github.harshaggarwal18.nomi.R
import io.github.harshaggarwal18.nomi.core.Flavour
import io.github.harshaggarwal18.nomi.core.Kind
import io.github.harshaggarwal18.nomi.core.Moment
import io.github.harshaggarwal18.nomi.core.RestingFace

/** Which Sparkle Cloud picture or animation goes with each state. */
object NomiArt {
    val faceHappy = R.drawable.nomi_face_happy
    val faceSurprised = R.drawable.nomi_face_surprised
    val faceThinking = R.drawable.nomi_face_thinking
    val faceExcited = R.drawable.nomi_face_excited
    val faceWink = R.drawable.nomi_face_wink
    val faceSleepy = R.drawable.nomi_face_sleepy
    val faceSad = R.drawable.nomi_face_sad
    val hungry = R.drawable.nomi_task_hungry
    val full = R.drawable.nomi_task_full

    @DrawableRes
    fun resting(face: RestingFace): Int = when (face) {
        RestingFace.HAPPY -> R.drawable.nomi_face_happy
        RestingFace.WORRIED -> R.drawable.nomi_face_sad
        RestingFace.FULL -> R.drawable.nomi_task_full
        RestingFace.SLEEPY -> R.drawable.nomi_face_sleepy
    }

    /** The animation for a moment. Each plays once, then Nomi rests again. */
    @RawRes
    fun animation(moment: Moment): Int = when (moment) {
        Moment.HUNGRY -> R.raw.nomi_anim_hungry
        Moment.EATING -> R.raw.nomi_anim_eating
        Moment.EXCITED -> R.raw.nomi_anim_excited
        Moment.FULL -> R.raw.nomi_anim_full
        Moment.SAD -> R.raw.nomi_anim_sad
    }

    /** A still stand-in when motion is off, battery saver is on, or Android is older than 9. */
    @DrawableRes
    fun still(moment: Moment): Int = when (moment) {
        Moment.HUNGRY -> R.drawable.nomi_task_hungry
        Moment.EATING -> R.drawable.nomi_task_eating
        Moment.EXCITED -> R.drawable.nomi_face_excited
        Moment.FULL -> R.drawable.nomi_task_full
        Moment.SAD -> R.drawable.nomi_task_empty
    }

    @DrawableRes
    fun flavour(flavour: Flavour): Int = when (flavour) {
        Flavour.FOOD -> R.drawable.nomi_task_food
        Flavour.SHOPPING -> R.drawable.nomi_task_shopping
        Flavour.CALL -> R.drawable.nomi_task_call
        Flavour.STUDY -> R.drawable.nomi_task_study
        Flavour.EXERCISE -> R.drawable.nomi_task_exercise
        Flavour.MONEY -> R.drawable.nomi_task_money
        Flavour.TRAVEL -> R.drawable.nomi_task_travel
        Flavour.SLEEP -> R.drawable.nomi_task_sleep
    }

    /** Icon for a row in the list: its flavour, or a plain face. */
    @DrawableRes
    fun icon(flavour: Flavour?, kind: Kind): Int = when {
        flavour != null -> flavour(flavour)
        kind == Kind.NOTE -> R.drawable.nomi_face_thinking
        else -> R.drawable.nomi_face_happy
    }

    fun label(flavour: Flavour): String = flavour.name.lowercase().replaceFirstChar { it.uppercase() }
}
