package com.arflix.tv.data.repository

import com.arflix.tv.data.model.MediaType
import com.arflix.tv.data.model.IptvVodSourceIds
import com.arflix.tv.data.model.SportsAddonCapabilities
import com.arflix.tv.util.Constants
import java.time.Instant

/** Kept where the source goes: these entries were watched on the server itself, not played by ARVIO. */
private const val HOME_SERVER_PROGRESS_KEY = "home_server_progress"

/** Says nothing new about an entry of this device when it is this little later: ARVIO reports its own plays. */
private const val HOME_SERVER_LAG_MS = 2 * 60_000L

/** An entry that mirrors what a home server remembers, see `HomeServerWatchSync`. */
internal val ContinueWatchingItem.isHomeServerProgress: Boolean get() = streamKey == HOME_SERVER_PROGRESS_KEY

/** Null when there is too little progress to resume, or so much that it counts as watched. */
internal fun HomeServerWatchEntry.toContinueWatchingItem(): ContinueWatchingItem? {
    val isUpNext = positionMs <= 0L
    val progress = if (durationMs > 0L) (positionMs * 100 / durationMs).toInt() else 0
    if (!isUpNext && (progress >= Constants.WATCHED_THRESHOLD ||
            (progress < Constants.MIN_PROGRESS_THRESHOLD && positionMs < 60_000L))) return null
    return ContinueWatchingItem(
        id = tmdbId,
        title = title,
        mediaType = mediaType,
        progress = progress,
        resumePositionSeconds = positionMs / 1000L,
        durationSeconds = durationMs / 1000L,
        season = season,
        episode = episode,
        episodeTitle = episodeTitle,
        year = year?.toString().orEmpty(),
        isUpNext = isUpNext,
        streamKey = HOME_SERVER_PROGRESS_KEY,
        streamAddonId = HomeServerRepository.ADDON_ID,
        updatedAtMs = lastPlayedAtMs
    )
}

/** Combines tracker results with profile-scoped resume data. */
internal object ContinueWatchingMerge {
    private fun ContinueWatchingItem.showKey() = "${mediaType}:${id}"

    private fun ContinueWatchingItem.exactKey() =
        "${mediaType}:${id}:${season ?: -1}:${episode ?: -1}"

    private val localRecency = compareBy<ContinueWatchingItem> { it.updatedAtMs }
        .thenBy { it.resumePositionSeconds }
        .thenBy { it.progress }

    fun merge(
        remoteItems: List<ContinueWatchingItem>,
        localItems: List<ContinueWatchingItem>,
        historyItems: List<ContinueWatchingItem> = emptyList()
    ): List<ContinueWatchingItem> {
        val freshestLocal = (localItems + historyItems)
            .groupBy { it.exactKey() }
            .mapValues { (_, candidates) ->
                candidates.sortedWith(localRecency.reversed()).reduce(::mergeVisuals)
            }

        val mergedRemote = remoteItems.map { remote ->
            val local = freshestLocal[remote.exactKey()]
            when {
                local == null -> remote
                // The tracker has moved this episode on well after anything was
                // saved here, which means another client watched it and wrote no
                // position — only a percentage. Taking the fields apart with
                // maxOf would pair that new percentage with the old position and
                // resume from the stale one, minutes behind what every other
                // client shows. Let the tracker's record stand whole instead.
                isLocalPositionStale(remote, local) -> mergeVisuals(
                    preferred = remote,
                    fallback = local
                )
                else -> mergeVisuals(
                    preferred = remote.copy(
                        resumePositionSeconds = maxOf(remote.resumePositionSeconds, local.resumePositionSeconds),
                        durationSeconds = maxOf(remote.durationSeconds, local.durationSeconds),
                        progress = maxOf(remote.progress, local.progress)
                    ),
                    fallback = local
                )
            }
        }

        // Trackers can omit IPTV VOD playback entirely. Keep these saved sessions,
        // but never replace a tracker's next-episode pointer with an older episode.
        val remoteShows = remoteItems.mapTo(hashSetOf()) { it.showKey() }
        val localVod = freshestLocal.values.groupBy { it.showKey() }.values
            .map { it.maxWithOrNull(localRecency)!! }
            .filter { item ->
                // A tracker does not hear of what was watched on the server itself.
                val onServer = item.isHomeServerProgress
                item.showKey() !in remoteShows &&
                    (IptvVodSourceIds.isIptvVodAddonId(item.streamAddonId) || !item.addonNativeId.isNullOrBlank() || onServer) &&
                    !SportsAddonCapabilities.isLiveStreamOrSportsItem(
                        mediaType = item.mediaType, id = item.id,
                        streamAddonId = item.streamAddonId, title = item.title,
                        isAddonNative = !item.addonNativeId.isNullOrBlank()
                    ) &&
                    item.progress < Constants.WATCHED_THRESHOLD &&
                    (item.durationSeconds <= 0L ||
                        item.resumePositionSeconds.toDouble() / item.durationSeconds < Constants.WATCHED_THRESHOLD / 100.0) &&
                    (item.progress >= Constants.MIN_PROGRESS_THRESHOLD || item.resumePositionSeconds >= 60L ||
                        (item.isUpNext && (!item.addonNativeId.isNullOrBlank() || onServer)))
            }
        // Watched further on the server than the tracker knows: that episode is where they are.
        val aheadOnServer = freshestLocal.values
            .filter { item ->
                item.isHomeServerProgress && item.showKey() in remoteShows && remoteItems.none { remote ->
                    remote.showKey() == item.showKey() &&
                        (remote.exactKey() == item.exactKey() || remote.updatedAtMs + HOME_SERVER_LAG_MS >= item.updatedAtMs)
                }
            }
            .associateBy { it.showKey() }
        return (mergedRemote.filterNot { it.showKey() in aheadOnServer } + aheadOnServer.values + localVod)
            .sortedByDescending { it.updatedAtMs }
    }

    /**
     * [local] with what the home servers remember. A server entry only replaces one of this device
     * when it was watched later. [finishedAtMs] tells when a title was finished on a server. With
     * [isComplete], every server answered in full: an earlier server entry that is no longer among
     * [server] was finished or removed there, and goes.
     */
    fun mergeHomeServerProgress(
        local: List<ContinueWatchingItem>,
        server: List<ContinueWatchingItem>,
        finishedAtMs: Map<WatchedTitle, Long>,
        isComplete: Boolean
    ): List<ContinueWatchingItem> {
        val listed = server.mapTo(HashSet()) { it.exactKey() }
        val merged = local.filterNot { item ->
            val finishedAt = finishedAtMs[WatchedTitle(item.mediaType, item.id, item.season, item.episode)]
            (finishedAt != null && finishedAt >= item.updatedAtMs) ||
                (isComplete && item.isHomeServerProgress && item.exactKey() !in listed)
        }.associateByTo(LinkedHashMap()) { it.showKey() }
        server.sortedBy { it.updatedAtMs }.forEach { item ->
            val existing = merged[item.showKey()]
            if (existing == null || existing.isHomeServerProgress) {
                merged[item.showKey()] = if (existing?.exactKey() == item.exactKey()) mergeVisuals(item, existing) else item
            } else if (item.updatedAtMs > existing.updatedAtMs + HOME_SERVER_LAG_MS) {
                merged[item.showKey()] = if (existing.exactKey() != item.exactKey()) item else mergeVisuals(
                    // Resuming goes on with the source it was started with here.
                    preferred = item.copy(
                        streamKey = existing.streamKey,
                        streamAddonId = existing.streamAddonId,
                        streamTitle = existing.streamTitle
                    ),
                    fallback = existing
                )
            }
        }
        if (merged.values.toList() == local) return local
        return merged.values.sortedByDescending { it.updatedAtMs }.take(Constants.MAX_CONTINUE_WATCHING)
    }

    data class WatchedTitle(val mediaType: MediaType, val id: Int, val season: Int?, val episode: Int?)

    /**
     * True when [local] holds a position the tracker has since overtaken, so it
     * describes an older session than [remote] and must not override it.
     *
     * Both timestamps have to be real for this to mean anything: an entry with
     * no timestamp sorts as epoch and would look stale against everything.
     */
    fun isLocalPositionStale(remote: ContinueWatchingItem, local: ContinueWatchingItem): Boolean =
        local.resumePositionSeconds > 0L &&
            local.updatedAtMs > 0L &&
            remote.updatedAtMs > 0L &&
            remote.updatedAtMs - local.updatedAtMs > Constants.TRACKER_OVERRIDES_LOCAL_POSITION_AFTER_MS

    fun fromHistory(entry: WatchHistoryEntry): ContinueWatchingItem {
        val storedPct = (entry.progress * 100f).toInt()
        val progress = when {
            storedPct > 0 -> storedPct
            entry.duration_seconds > 0 && entry.position_seconds > 0 ->
                (entry.position_seconds.toDouble() / entry.duration_seconds * 100).toInt()
            entry.position_seconds > 0 -> 1
            else -> 0
        }
        fun timestamp(value: String?) = value?.let {
            runCatching { Instant.parse(it).toEpochMilli() }.getOrDefault(0L)
        } ?: 0L
        return ContinueWatchingItem(
            id = entry.show_tmdb_id,
            title = entry.title?.trim()?.takeIf { it.isNotEmpty() }
                ?: entry.episode_title?.trim()?.takeIf { it.isNotEmpty() } ?: "Untitled",
            mediaType = if (entry.media_type == "tv") MediaType.TV else MediaType.MOVIE,
            progress = progress.coerceIn(0, 100),
            resumePositionSeconds = entry.position_seconds.coerceAtLeast(0L),
            durationSeconds = entry.duration_seconds.coerceAtLeast(0L),
            season = entry.season,
            episode = entry.episode,
            episodeTitle = entry.episode_title,
            backdropPath = entry.backdrop_path,
            posterPath = entry.poster_path,
            streamKey = entry.stream_key,
            streamAddonId = entry.stream_addon_id,
            streamTitle = entry.stream_title,
            updatedAtMs = maxOf(timestamp(entry.updated_at), timestamp(entry.paused_at))
        )
    }

    fun mergeVisuals(
        preferred: ContinueWatchingItem,
        fallback: ContinueWatchingItem
    ): ContinueWatchingItem {
        val sameEpisode = preferred.season == fallback.season && preferred.episode == fallback.episode
        return preferred.copy(
            title = preferred.title.ifBlank { fallback.title },
            episodeTitle = preferred.episodeTitle ?: fallback.episodeTitle,
            backdropPath = preferred.backdropPath ?: fallback.backdropPath,
            episodeStillPath = preferred.episodeStillPath ?: fallback.episodeStillPath.takeIf { sameEpisode },
            posterPath = preferred.posterPath ?: fallback.posterPath,
            streamKey = preferred.streamKey ?: fallback.streamKey,
            streamAddonId = preferred.streamAddonId ?: fallback.streamAddonId,
            streamTitle = preferred.streamTitle ?: fallback.streamTitle,
            addonNativeId = preferred.addonNativeId ?: fallback.addonNativeId,
            addonNativeAddonId = preferred.addonNativeAddonId ?: fallback.addonNativeAddonId,
            addonNativeType = preferred.addonNativeType ?: fallback.addonNativeType,
            year = preferred.year.ifBlank { fallback.year },
            releaseDate = preferred.releaseDate.ifBlank { fallback.releaseDate },
            overview = preferred.overview.ifBlank { fallback.overview },
            imdbRating = preferred.imdbRating.ifBlank { fallback.imdbRating },
            duration = preferred.duration.ifBlank { fallback.duration },
            durationSeconds = maxOf(preferred.durationSeconds, fallback.durationSeconds),
            budget = preferred.budget ?: fallback.budget,
            totalEpisodes = if (preferred.totalEpisodes > 0) preferred.totalEpisodes else fallback.totalEpisodes,
            watchedEpisodes = if (preferred.watchedEpisodes > 0) preferred.watchedEpisodes else fallback.watchedEpisodes,
            updatedAtMs = maxOf(preferred.updatedAtMs, fallback.updatedAtMs)
        )
    }
}
