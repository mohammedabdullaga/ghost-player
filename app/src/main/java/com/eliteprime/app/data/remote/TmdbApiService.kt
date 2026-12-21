package com.eliteprime.app.data.remote

import retrofit2.http.GET
import retrofit2.http.Query

interface TmdbApiService {
    @GET("search/movie")
    suspend fun searchMovie(
        @Query("api_key") apiKey: String,
        @Query("query") query: String,
        @Query("year") year: Int? = null,
        @Query("language") language: String? = null
    ): TmdbSearchResponse

    @GET("search/tv")
    suspend fun searchTv(
        @Query("api_key") apiKey: String,
        @Query("query") query: String,
        @Query("first_air_date_year") firstAirDateYear: Int? = null,
        @Query("language") language: String? = null
    ): TmdbSearchResponse

    @GET("trending/movie/week")
    suspend fun getTrendingMovies(
        @Query("api_key") apiKey: String,
        @Query("language") language: String? = null
    ): TmdbTrendingResponse

    @GET("trending/tv/week")
    suspend fun getTrendingTv(
        @Query("api_key") apiKey: String,
        @Query("language") language: String? = null
    ): TmdbTrendingResponse

    @GET("genre/movie/list")
    suspend fun getMovieGenres(
        @Query("api_key") apiKey: String,
        @Query("language") language: String? = null
    ): TmdbGenreResponse

    @GET("genre/tv/list")
    suspend fun getTvGenres(
        @Query("api_key") apiKey: String,
        @Query("language") language: String? = null
    ): TmdbGenreResponse
}

data class TmdbGenreResponse(
    val genres: List<TmdbGenre>
)

data class TmdbGenre(
    val id: Int,
    val name: String
)

data class TmdbSearchResponse(
    val results: List<TmdbSearchResult>
)

data class TmdbTrendingResponse(
    val results: List<TmdbTrendingResult>
)

data class TmdbTrendingResult(
    val id: Int,
    val title: String? = null,
    val name: String? = null,
    val original_title: String? = null,
    val original_name: String? = null,
    val overview: String? = null,
    val backdrop_path: String?,
    val poster_path: String?,
    val genre_ids: List<Int>,
    val release_date: String? = null,
    val first_air_date: String? = null,
    val vote_average: Double = 0.0
)

data class TmdbSearchResult(
    val id: Int = 0,
    val title: String? = null,
    val name: String? = null,
    val overview: String? = null,
    val backdrop_path: String? = null,
    val poster_path: String? = null,
    val genre_ids: List<Int> = emptyList(),
    val release_date: String? = null,
    val first_air_date: String? = null,
    val vote_average: Double = 0.0
)
