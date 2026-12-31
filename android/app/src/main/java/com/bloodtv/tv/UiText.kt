package com.bloodtv.tv

import android.content.Context
import android.view.View
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/** A message kept as its meaning, so it is worded in whichever language is on screen when it is drawn. */
sealed interface UiText {
    /** `args` may hold other messages. */
    data class Words(@StringRes val id: Int, val args: List<Any>) : UiText

    /** Text that is the same in every language, such as `HTTP 404`. */
    data class Raw(val text: String) : UiText

    fun say(context: Context): String = when (this) {
        is Raw -> text
        is Words -> context.words(id, *args.toTypedArray())
    }

    companion object {
        fun of(@StringRes id: Int, vararg args: Any): UiText = Words(id, args.toList())
    }
}

/** An error whose message is meant for the person watching. */
class UiException(val text: UiText, cause: Throwable? = null) : Exception(cause)

fun Context.words(@StringRes id: Int, vararg args: Any): String {
    if (args.isEmpty()) return getString(id)
    val rtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    val said = args.map { arg ->
        val text = if (arg is UiText) arg.say(this) else arg.toString()
        // Keeps a name or address from reordering the Arabic sentence around it
        if (rtl) "\u2068$text\u2069" else text
    }
    return getString(id, *said.toTypedArray())
}

@Composable
fun words(@StringRes id: Int, vararg args: Any): String = LocalContext.current.words(id, *args)

@Composable
fun words(text: UiText): String = text.say(LocalContext.current)

/** A group name as shown: the ones Blood core makes up are translated, the provider's are not. */
@Composable
fun groupLabel(group: String): String = when {
    group == "All Channels" -> words(R.string.all_channels)
    group == "Test Streams" -> words(R.string.test_streams)
    group.startsWith("Movies · ") -> words(R.string.movies_in, group.removePrefix("Movies · "))
    group.startsWith("Series · ") -> words(R.string.series_in, group.removePrefix("Series · "))
    else -> group
}
