package lk.novalink.zerotrace.core

import lk.novalink.zerotrace.data.model.SubscriptionInfo
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Same rules as the desktop app: warn 3 days before expiry and at 90% data used. */
object PlanAlerts {
    const val EXPIRY_WARN_DAYS = 3L
    const val DATA_WARN_PERCENT = 90

    data class Alert(val key: String, val text: String)

    /** Percent of the data limit used, or null for unlimited plans. */
    fun usagePercent(sub: SubscriptionInfo): Int? {
        val u = sub.usage
        if (u.limitGb <= 0.0) return null
        val pct = if (u.usedPercentage > 0) u.usedPercentage else u.totalGb / u.limitGb * 100
        return min(100, max(0, pct.roundToInt()))
    }

    fun alerts(subs: List<SubscriptionInfo>): List<Alert> = buildList {
        for (sub in subs) {
            if (!sub.isActive) continue
            val plan = sub.planName.ifBlank { sub.packageName }
            if (!sub.expiry.neverExpires && sub.expiry.daysRemaining <= EXPIRY_WARN_DAYS) {
                val n = max(0L, sub.expiry.daysRemaining)
                add(Alert("exp-${sub.id}-$n", if (n == 0L) "$plan expires today" else "$plan expires in ${n}d"))
            }
            val pct = usagePercent(sub)
            if (pct != null && pct >= DATA_WARN_PERCENT) add(Alert("data-${sub.id}", "$plan: $pct% of data used"))
        }
    }
}
