package com.eliteprime.app.data.remote

import android.util.Log
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.local.entity.LiveStream_
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Movie_
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.local.entity.Series_
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.JsonSyntaxException
import com.google.gson.Strictness
import com.google.gson.TypeAdapter
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter
import io.objectbox.Box
import io.objectbox.BoxStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.perf.FirebasePerformance

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class XtreamStreamParser @Inject constructor(
    private val boxStore: BoxStore,
    private val gson: Gson
) {
    private val TAG = "XtreamStreamParser"
    private val BATCH_SIZE = 5000 // Increased batch size for performance

    suspend fun parseLiveStreams(inputStream: InputStream, categoryId: String?, onProgress: (Int) -> Unit) = coroutineScope {
        val trace = FirebasePerformance.getInstance().newTrace("parse_live_streams")
        trace.start()
        val reader = JsonReader(InputStreamReader(BufferedInputStream(inputStream, 1024 * 256), "UTF-8"))
        reader.strictness = Strictness.LENIENT
        val liveBox: Box<LiveStream> = boxStore.boxFor(LiveStream::class.java)
        var count = 0
        val writeChannel = Channel<List<LiveStream>>(capacity = 50) // More headroom for writes
        
        val favoriteLiveIds = runCatching {
            liveBox.query().equal(LiveStream_.isFavorite, true).build().use { q ->
                q.property(LiveStream_.id).findLongs().toSet()
            }
        }.getOrDefault(emptySet())

        val writerJob = launch(Dispatchers.IO) {
            for (batch in writeChannel) {
                try {
                    // Preserve user data (favorites, last watched) that would be overwritten by sync
                    val existingIds = batch.map { it.id }.toLongArray()
                    val existing = runCatching {
                        liveBox.get(existingIds).filterNotNull()
                    }.getOrDefault(emptyList())
                    val existingMap = existing.associateBy { it.id }
                    batch.forEach { newLive ->
                        val isFav = favoriteLiveIds.contains(newLive.id) || existingMap[newLive.id]?.isFavorite == true
                        newLive.isFavorite = isFav
                        existingMap[newLive.id]?.let { old ->
                            newLive.lastWatchedAt = old.lastWatchedAt
                        }
                    }
                    liveBox.put(batch)
                } catch (e: Exception) {
                    Log.e(TAG, "Error putting batch of live streams: ${e.message}")
                }
            }
        }
        
        val seenIds = HashSet<Long>(16384)
        var hadFatalParseError = false
        try {
            val batch = mutableListOf<LiveStream>()
            if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                reader.beginArray()
            }
            while (reader.hasNext()) {
                val element = try {
                    JsonParser.parseReader(reader)
                } catch (e: Exception) {
                    hadFatalParseError = true
                    Log.e(TAG, "Syntax error in live stream array at count $count. Error: ${e.message}")
                    FirebaseCrashlytics.getInstance().recordException(e)
                    break
                }

                try {
                    if (element.isJsonObject) {
                        val live: LiveStream? = gson.fromJson(element, LiveStream::class.java)
                        if (live != null && live.id != 0L) {
                            if (seenIds.contains(live.id)) {
                                if (count % 1000 == 0) Log.w(TAG, "Duplicate live stream ID: ${live.id}")
                            } else {
                                seenIds.add(live.id)
                                live.order = count
                                if (categoryId == null || live.remoteCategoryId == categoryId) {
                                    batch.add(live)
                                }
                                count++
                            }
                        }
                    } else if (element.isJsonPrimitive) {
                        // Some providers send weird primitives in the middle of the array
                        Log.w(TAG, "Skipping non-object element at count $count: $element")
                    }
                    
                    if (batch.size >= BATCH_SIZE) {
                        writeChannel.send(batch.toList())
                        batch.clear()
                        onProgress(count)
                        if (count % 5000 == 0) Log.i(TAG, "Live Streams Progress: Captured $count channels so far...")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Mapping error for live stream at count $count: ${e.message}")
                }
            }
            if (batch.isNotEmpty()) {
                writeChannel.send(batch)
            }
            Log.i(TAG, "Finished parsing live streams. Total count: $count")
            trace.putAttribute("count", count.toString())
        } catch (e: Exception) {
            hadFatalParseError = true
            Log.e(TAG, "Critical error in parseLiveStreams: ${e.message}")
            FirebaseCrashlytics.getInstance().recordException(e)
        } finally {
            writeChannel.close()
            writerJob.join()
            if (categoryId == null && !hadFatalParseError && seenIds.isNotEmpty()) {
                val existingIds = runCatching {
                    liveBox.query().build().use { it.property(LiveStream_.id).findLongs() }
                }.getOrDefault(LongArray(0))
                pruneStaleIds(existingIds, seenIds, { chunk -> liveBox.remove(*chunk) }, "live streams")
            }
            onProgress(count)
            try { reader.close() } catch (_: Exception) {}
            trace.stop()
        }
    }

    suspend fun parseMovies(inputStream: InputStream, categoryId: String?, onProgress: (Int) -> Unit) = coroutineScope {
        val trace = FirebasePerformance.getInstance().newTrace("parse_movies")
        trace.start()
        val reader = JsonReader(InputStreamReader(BufferedInputStream(inputStream, 1024 * 128), "UTF-8"))
        reader.strictness = Strictness.LENIENT
        val movieBox: Box<Movie> = boxStore.boxFor(Movie::class.java)
        var count = 0
        val writeChannel = Channel<List<Movie>>(capacity = 50)
        
        val favoriteMovieIds = runCatching {
            movieBox.query().equal(Movie_.isFavorite, true).build().use { q ->
                q.property(Movie_.id).findLongs().toSet()
            }
        }.getOrDefault(emptySet())

        val writerJob = launch(Dispatchers.IO) {
            for (batch in writeChannel) {
                try {
                    // Preserve user data (favorites, progress) that would be overwritten by sync
                    val existingIds = batch.map { it.id }.toLongArray()
                    val existing = runCatching {
                        movieBox.get(existingIds).filterNotNull()
                    }.getOrDefault(emptyList())
                    val existingMap = existing.associateBy { it.id }
                    batch.forEach { newMovie ->
                        val isFav = favoriteMovieIds.contains(newMovie.id) || existingMap[newMovie.id]?.isFavorite == true
                        newMovie.isFavorite = isFav
                        existingMap[newMovie.id]?.let { old ->
                            newMovie.watchProgress = old.watchProgress
                            newMovie.totalDuration = old.totalDuration
                            newMovie.lastWatchedAt = old.lastWatchedAt
                            if (newMovie.tmdbId == 0L && old.tmdbId > 0L) {
                                newMovie.tmdbId = old.tmdbId
                            }
                            // Preserve previously enriched poster/metadata when provider list omits them
                            if (newMovie.streamIcon.isNullOrBlank() && !old.streamIcon.isNullOrBlank()) {
                                newMovie.streamIcon = old.streamIcon
                            } else if (!old.streamIcon.isNullOrBlank() && old.streamIcon!!.contains("image.tmdb.org", ignoreCase = true)) {
                                // Keep verified TMDB fallback poster if provider keeps serving the same broken/missing URL
                                newMovie.streamIcon = old.streamIcon
                            }
                            if (newMovie.backdropUrl.isNullOrBlank() && !old.backdropUrl.isNullOrBlank()) {
                                newMovie.backdropUrl = old.backdropUrl
                            }
                            if (newMovie.plot.isNullOrBlank() && !old.plot.isNullOrBlank()) {
                                newMovie.plot = old.plot
                            }
                            if (newMovie.genre.isNullOrBlank() && !old.genre.isNullOrBlank()) {
                                newMovie.genre = old.genre
                            }
                            if (newMovie.releaseDate.isNullOrBlank() && !old.releaseDate.isNullOrBlank()) {
                                newMovie.releaseDate = old.releaseDate
                            }
                            if (newMovie.director.isNullOrBlank() && !old.director.isNullOrBlank()) {
                                newMovie.director = old.director
                            }
                            if (newMovie.cast.isNullOrBlank() && !old.cast.isNullOrBlank()) {
                                newMovie.cast = old.cast
                            }
                            if (newMovie.duration.isNullOrBlank() && !old.duration.isNullOrBlank()) {
                                newMovie.duration = old.duration
                            }
                            if (newMovie.rating <= 0.0 && old.rating > 0.0) {
                                newMovie.rating = old.rating
                            }
                        }
                    }
                    movieBox.put(batch)
                } catch (e: Exception) {
                    Log.e(TAG, "Error putting batch of movies: ${e.message}")
                }
            }
        }
        
        val seenIds = HashSet<Long>(16384)
        var hadFatalParseError = false
        try {
            val batch = mutableListOf<Movie>()
            if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                reader.beginArray()
            }
            while (reader.hasNext()) {
                val element = try {
                    JsonParser.parseReader(reader)
                } catch (e: Exception) {
                    hadFatalParseError = true
                    Log.e(TAG, "Syntax error in movie array at count $count. Error: ${e.message}")
                    FirebaseCrashlytics.getInstance().recordException(e)
                    break
                }

                try {
                    if (element.isJsonObject) {
                        val jsonObj = element.asJsonObject
                        val movie: Movie? = gson.fromJson(jsonObj, Movie::class.java)
                        if (movie != null && movie.id != 0L) {
                            seenIds.add(movie.id)
                            if (movie.tmdbId == 0L) {
                                movie.tmdbId = extractTmdbId(jsonObj)
                            }
                            movie.order = count
                            if (categoryId == null || movie.remoteCategoryId == categoryId) {
                                batch.add(movie)
                            }
                            count++
                        }
                    }
                    
                    if (batch.size >= BATCH_SIZE) {
                        writeChannel.send(batch.toList())
                        batch.clear()
                        onProgress(count)
                        if (count % 5000 == 0) Log.i(TAG, "Movies Progress: Captured $count movies so far...")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Mapping error for movie at count $count: ${e.message}")
                }
            }
            if (batch.isNotEmpty()) {
                writeChannel.send(batch)
            }
            trace.putAttribute("count", count.toString())
        } catch (e: Exception) {
            hadFatalParseError = true
            Log.e(TAG, "Critical error in parseMovies: ${e.message}")
            FirebaseCrashlytics.getInstance().recordException(e)
        } finally {
            writeChannel.close()
            writerJob.join()
            if (categoryId == null && !hadFatalParseError && seenIds.isNotEmpty()) {
                val existingIds = runCatching {
                    movieBox.query().build().use { it.property(Movie_.id).findLongs() }
                }.getOrDefault(LongArray(0))
                pruneStaleIds(existingIds, seenIds, { chunk -> movieBox.remove(*chunk) }, "movies")
            }
            onProgress(count)
            try { reader.close() } catch (_: Exception) {}
            trace.stop()
        }
    }

    suspend fun parseSeries(inputStream: InputStream, categoryId: String?, onProgress: (Int) -> Unit) = coroutineScope {
        val trace = FirebasePerformance.getInstance().newTrace("parse_series")
        trace.start()
        val reader = JsonReader(InputStreamReader(BufferedInputStream(inputStream, 1024 * 128), "UTF-8"))
        reader.strictness = Strictness.LENIENT
        val seriesBox: Box<Series> = boxStore.boxFor(Series::class.java)
        var count = 0
        val writeChannel = Channel<List<Series>>(capacity = 50)
        
        val favoriteSeriesIds = runCatching {
            seriesBox.query().equal(Series_.isFavorite, true).build().use { q ->
                q.property(Series_.id).findLongs().toSet()
            }
        }.getOrDefault(emptySet())

        val writerJob = launch(Dispatchers.IO) {
            for (batch in writeChannel) {
                try {
                    // Preserve user data (favorites) that would be overwritten by sync
                    val existingIds = batch.map { it.id }.toLongArray()
                    val existing = runCatching {
                        seriesBox.get(existingIds).filterNotNull()
                    }.getOrDefault(emptyList())
                    val existingMap = existing.associateBy { it.id }
                    batch.forEach { newSeries ->
                        val isFav = favoriteSeriesIds.contains(newSeries.id) || existingMap[newSeries.id]?.isFavorite == true
                        newSeries.isFavorite = isFav
                        existingMap[newSeries.id]?.let { old ->
                            newSeries.lastWatchedAt = old.lastWatchedAt
                            if (newSeries.tmdbId == 0L && old.tmdbId > 0L) {
                                newSeries.tmdbId = old.tmdbId
                            }
                            if (newSeries.cover.isNullOrBlank() && !old.cover.isNullOrBlank()) {
                                newSeries.cover = old.cover
                            } else if (!old.cover.isNullOrBlank() && old.cover!!.contains("image.tmdb.org", ignoreCase = true)) {
                                newSeries.cover = old.cover
                            }
                            if (newSeries.backdropUrl.isNullOrBlank() && !old.backdropUrl.isNullOrBlank()) {
                                newSeries.backdropUrl = old.backdropUrl
                            }
                            if (newSeries.plot.isNullOrBlank() && !old.plot.isNullOrBlank()) {
                                newSeries.plot = old.plot
                            }
                            if (newSeries.genre.isNullOrBlank() && !old.genre.isNullOrBlank()) {
                                newSeries.genre = old.genre
                            }
                            if (newSeries.releaseDate.isNullOrBlank() && !old.releaseDate.isNullOrBlank()) {
                                newSeries.releaseDate = old.releaseDate
                            }
                            if (newSeries.director.isNullOrBlank() && !old.director.isNullOrBlank()) {
                                newSeries.director = old.director
                            }
                            if (newSeries.cast.isNullOrBlank() && !old.cast.isNullOrBlank()) {
                                newSeries.cast = old.cast
                            }
                            if (newSeries.rating <= 0.0 && old.rating > 0.0) {
                                newSeries.rating = old.rating
                            }
                        }
                    }
                    seriesBox.put(batch)
                } catch (e: Exception) {
                    Log.e(TAG, "Error putting batch of series: ${e.message}")
                }
            }
        }
        
        val seenIds = HashSet<Long>(8192)
        var hadFatalParseError = false
        try {
            val batch = mutableListOf<Series>()
            if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                reader.beginArray()
            }
            while (reader.hasNext()) {
                val element = try {
                    JsonParser.parseReader(reader)
                } catch (e: Exception) {
                    hadFatalParseError = true
                    Log.e(TAG, "Syntax error in series array at count $count. Error: ${e.message}")
                    FirebaseCrashlytics.getInstance().recordException(e)
                    break
                }

                try {
                    if (element.isJsonObject) {
                        val jsonObj = element.asJsonObject
                        val series: Series? = gson.fromJson(jsonObj, Series::class.java)
                        if (series != null && series.id != 0L) {
                            seenIds.add(series.id)
                            if (series.tmdbId == 0L) {
                                series.tmdbId = extractTmdbId(jsonObj)
                            }
                            series.order = count
                            if (categoryId == null || series.remoteCategoryId == categoryId) {
                                batch.add(series)
                            }
                            count++
                        }
                    }
                    
                    if (batch.size >= BATCH_SIZE) {
                        writeChannel.send(batch.toList())
                        batch.clear()
                        onProgress(count)
                        if (count % 5000 == 0) Log.i(TAG, "Series Progress: Captured $count series so far...")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Mapping error for series at count $count: ${e.message}")
                }
            }
            if (batch.isNotEmpty()) {
                writeChannel.send(batch)
            }
            trace.putAttribute("count", count.toString())
        } catch (e: Exception) {
            hadFatalParseError = true
            Log.e(TAG, "Critical error in parseSeries: ${e.message}")
            FirebaseCrashlytics.getInstance().recordException(e)
        } finally {
            writeChannel.close()
            writerJob.join()
            if (categoryId == null && !hadFatalParseError && seenIds.isNotEmpty()) {
                val existingIds = runCatching {
                    seriesBox.query().build().use { it.property(Series_.id).findLongs() }
                }.getOrDefault(LongArray(0))
                pruneStaleIds(existingIds, seenIds, { chunk -> seriesBox.remove(*chunk) }, "series")
            }
            onProgress(count)
            try { reader.close() } catch (_: Exception) {}
            trace.stop()
        }
    }

    private fun pruneStaleIds(
        existingIds: LongArray,
        seenIds: Set<Long>,
        removeChunk: (LongArray) -> Unit,
        label: String
    ) {
        if (existingIds.isEmpty() || seenIds.isEmpty()) return
        val stale = ArrayList<Long>()
        for (id in existingIds) {
            if (id !in seenIds) stale.add(id)
        }
        if (stale.isEmpty()) return
        val chunkSize = 2000
        var offset = 0
        while (offset < stale.size) {
            val end = minOf(offset + chunkSize, stale.size)
            val chunk = LongArray(end - offset) { idx -> stale[offset + idx] }
            runCatching { removeChunk(chunk) }
                .onFailure { Log.e(TAG, "Failed pruning stale $label chunk: ${it.message}") }
            offset = end
        }
        Log.i(TAG, "Pruned ${stale.size} stale $label no longer present on server")
    }

    private fun extractTmdbId(obj: com.google.gson.JsonObject): Long {
        val raw = obj.get("tmdb_id") ?: obj.get("tmdb") ?: return 0L
        if (raw.isJsonNull || !raw.isJsonPrimitive) return 0L
        return runCatching {
            val str = raw.asString.trim()
            str.toLongOrNull() ?: str.toDoubleOrNull()?.toLong() ?: 0L
        }.getOrDefault(0L).coerceAtLeast(0L)
    }
}
