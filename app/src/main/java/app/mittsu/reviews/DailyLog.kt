package app.mittsu.reviews

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object DailyLog {
    fun dayOf(epochMillis: Long, zone: ZoneId): String = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate().toString()
    fun today(nowMillis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
}
