package seamain.org.typhooneyecn.domain.repository

import seamain.org.typhooneyecn.domain.model.EmergencyAlert
import seamain.org.typhooneyecn.domain.model.Typhoon
import seamain.org.typhooneyecn.domain.model.UserLocation

interface WarningRepository {
    /**
     * @param userLocation when non-null, official alerts are queried primarily at this point
     * (device location). Falls back to coastal watchpoints if null.
     */
    suspend fun fetchTyphoonAlerts(
        activeTyphoons: List<Typhoon>,
        userLocation: UserLocation? = null
    ): Result<List<EmergencyAlert>>

    fun demoAlerts(): List<EmergencyAlert>
}
