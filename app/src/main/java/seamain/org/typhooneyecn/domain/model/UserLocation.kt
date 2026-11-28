package seamain.org.typhooneyecn.domain.model

/**
 * Cached / last-known device position used for distance and local weather alerts.
 * Place names are not resolved; the UI shows coordinates from [latitude] / [longitude].
 */
data class UserLocation(
    val latitude: Double,
    val longitude: Double,
    /** Epoch millis when this fix was obtained. */
    val updatedAtEpochMs: Long = System.currentTimeMillis()
) {
    val isValid: Boolean
        get() = latitude in -90.0..90.0 &&
            longitude in -180.0..180.0 &&
            !(latitude == 0.0 && longitude == 0.0)
}
