package java.time.temporal

enum class ChronoUnit(val millis: Long) {
    MILLIS(1L), SECONDS(1000L), MINUTES(60_000L), HOURS(3_600_000L), HALF_DAYS(43_200_000L), DAYS(86_400_000L)
}
