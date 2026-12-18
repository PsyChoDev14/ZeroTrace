package lk.novalink.zerotrace.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Asks for a rating only after the app has clearly been working: 5 connections that passed the
 * internet check, on 3 different days. It is triggered by a passing check, so it never follows a failure.
 */
object RatePrompt {
    const val MIN_GOOD_CONNECTIONS = 5
    const val MIN_GOOD_DAYS = 3
    const val MAX_ASKS = 3
    const val DAYS_BETWEEN_ASKS = 30L
    private const val PREFS = "zerotrace_rate_prompt"
    private const val DAY_MS = 86_400_000L

    data class Stats(
        val goodConnections: Int = 0,
        val goodDays: Int = 0,
        val lastGoodDay: Long = -1,
        val asks: Int = 0,
        val lastAskDay: Long = -1,
        val finished: Boolean = false
    ) {
        fun afterGoodConnection(day: Long) = copy(
            goodConnections = goodConnections + 1,
            goodDays = if (day != lastGoodDay) goodDays + 1 else goodDays,
            lastGoodDay = day
        )

        fun shouldAsk(day: Long) = !finished && asks < MAX_ASKS &&
            goodConnections >= MIN_GOOD_CONNECTIONS && goodDays >= MIN_GOOD_DAYS &&
            (lastAskDay < 0 || day - lastAskDay >= DAYS_BETWEEN_ASKS)
    }

    private val _visible = MutableStateFlow(false)
    val visible: StateFlow<Boolean> = _visible.asStateFlow()

    fun recordGoodConnection(context: Context) {
        val day = today()
        val stats = load(context).afterGoodConnection(day)
        save(context, stats)
        if (stats.shouldAsk(day)) _visible.value = true
    }

    /** Called when the dialog is really on screen, so a prompt raised in the background is not used up. */
    fun markShown(context: Context) = load(context).let { save(context, it.copy(asks = it.asks + 1, lastAskDay = today())) }

    fun close() { _visible.value = false }

    /** Rated, or asked not to be asked again. */
    fun finish(context: Context) {
        save(context, load(context).copy(finished = true))
        close()
    }

    private fun today() = System.currentTimeMillis() / DAY_MS

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun load(context: Context) = prefs(context).run {
        Stats(
            getInt("good", 0), getInt("days", 0), getLong("lastGoodDay", -1),
            getInt("asks", 0), getLong("lastAskDay", -1), getBoolean("finished", false)
        )
    }

    private fun save(context: Context, s: Stats) = prefs(context).edit()
        .putInt("good", s.goodConnections).putInt("days", s.goodDays).putLong("lastGoodDay", s.lastGoodDay)
        .putInt("asks", s.asks).putLong("lastAskDay", s.lastAskDay).putBoolean("finished", s.finished)
        .apply()
}
