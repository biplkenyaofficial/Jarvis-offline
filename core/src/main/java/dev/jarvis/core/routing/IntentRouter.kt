package dev.jarvis.core.routing

import android.content.Intent
import android.provider.AlarmClock
import android.net.Uri
import dev.jarvis.core.memory.VoiceTrigger
import java.util.Calendar
import java.util.Locale

sealed interface RouteResult {
    data class Handled(val response: String, val intent: Intent? = null, val actionLabel: String? = null) : RouteResult
    data object NotHandled : RouteResult
}

class IntentRouter {
    fun route(text: String, triggers: List<VoiceTrigger> = emptyList()): RouteResult {
        val normalized = text.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return RouteResult.NotHandled

        triggers.firstOrNull { normalized.contains(it.phrase.lowercase(Locale.ROOT)) }?.let {
            return RouteResult.Handled(it.response, actionLabel = "Voice trigger")
        }

        if (normalized.contains("alarm") || normalized.contains("wake me")) {
            if (listOf("disable", "turn off", "cancel", "toggle").any(normalized::contains)) {
                return RouteResult.Handled(
                    "Android does not allow Jarvis to toggle or disable alarms created by other apps.",
                    actionLabel = "Unsupported action"
                )
            }
            if (listOf("show", "view", "list", "what are").any(normalized::contains)) {
                return RouteResult.Handled(
                    "Opening the clock app to view alarms.",
                    Intent(AlarmClock.ACTION_SHOW_ALARMS),
                    "View alarms"
                )
            }
            val time = TIME_PATTERN.find(normalized)
            if (time == null || (time.groupValues[2].isEmpty() && time.groupValues[3].isEmpty())) {
                return RouteResult.Handled(
                    "Tell me a time, for example “Set an alarm for 7:30 AM.”",
                    actionLabel = "Alarm"
                )
            }
            var hour = time.groupValues[1].toInt()
            val minute = time.groupValues[2].toInt()
            val meridiem = time.groupValues[3].lowercase(Locale.ROOT)
            if (minute !in 0..59 ||
                (meridiem.isNotEmpty() && hour !in 1..12) ||
                (meridiem.isEmpty() && hour !in 0..23)
            ) {
                return RouteResult.Handled("That time is not valid. Please try another alarm time.", actionLabel = "Alarm")
            }
            if (meridiem == "pm" && hour < 12) hour += 12
            if (meridiem == "am" && hour == 12) hour = 0
            val intent = Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "Jarvis alarm")
                .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            val displayHour = if (hour % 12 == 0) 12 else hour % 12
            val suffix = if (hour < 12) "AM" else "PM"
            return RouteResult.Handled(
                "Opening the clock app to set an alarm for %d:%02d %s.".format(displayHour, minute, suffix),
                intent,
                "Set alarm"
            )
        }

        if (normalized.contains("email") || normalized.contains("e-mail")) {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
                .putExtra(Intent.EXTRA_SUBJECT, "")
                .putExtra(Intent.EXTRA_TEXT, "")
            return RouteResult.Handled(
                "Opening your email app to draft a message.",
                intent,
                "Draft email"
            )
        }
        return RouteResult.NotHandled
    }

    private companion object {
        val TIME_PATTERN = Regex("""(?:at\s+)?(\d{1,2})(?::(\d{2}))?\s*(am|pm)?\b""")
    }
}
