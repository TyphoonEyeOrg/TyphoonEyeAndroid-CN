package seamain.org.typhooneyecn.domain.repository

import seamain.org.typhooneyecn.domain.model.Typhoon
import seamain.org.typhooneyecn.domain.model.TyphoonFeed

/**
 * Single source of truth for typhoon list / detail.
 * Implementations combine the remote APIs with the local JSON cache.
 */
interface TyphoonRepository {
    /**
     * Active list. Served from cache while it is younger than the list TTL (10 min);
     * [forceRefresh] (pull-to-refresh) shortens that to the minimum force interval (60 s).
     * A relay `Retry-After` suppresses both until it expires.
     */
    suspend fun getActiveTyphoons(forceRefresh: Boolean = false): Result<TyphoonFeed>

    /** Cache-only read for instant first paint; never touches the network. */
    suspend fun getCachedFeed(): TyphoonFeed?

    suspend fun getTyphoonDetail(id: String): Result<Typhoon>
}
