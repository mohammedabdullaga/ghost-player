package com.eliteprime.app.data.local.entity

import io.objectbox.annotation.Entity
import io.objectbox.annotation.Id
import io.objectbox.annotation.Index

/**
 * Local ObjectBox cache for Sports Radar match windows returned by
 * `GET /api/v1/sports-radar` (Cloudflare Worker D1 cache).
 */
@Entity
data class SportsRadarCacheEntity(
    @Id var id: Long = 0,
    @Index var dateRangeKey: String = "",
    var payloadJson: String = "",
    var provider: String = "api_football_v3",
    var updatedAtMs: Long = 0L
)
