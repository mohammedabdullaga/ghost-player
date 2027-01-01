package com.eliteprime.app.data.remote

import retrofit2.http.GET
import retrofit2.http.Path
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

    @GET("movie/{movie_id}/images")
    suspend fun getMovieImages(
        @Path("movie_id") movieId: Int,
        @Query("api_key") apiKey: String,
        @Query("include_image_language") includeImageLanguage: String = "en,null,ar"
    ): TmdbImagesResponse

    @GET("tv/{series_id}/images")
    suspend fun getTvImages(
        @Path("series_id") seriesId: Int,
        @Query("api_key") apiKey: String,
        @Query("include_image_language") includeImageLanguage: String = "en,null,ar"
    ): TmdbImagesResponse

    @GET("movie/{movie_id}/recommendations")
    suspend fun getMovieRecommendations(
        @Path("movie_id") movieId: Int,
        @Query("api_key") apiKey: String,
        @Query("language") language: String = "en-US",
        @Query("page") page: Int = 1
    ): TmdbTrendingResponse

    @GET("tv/{series_id}/recommendations")
    suspend fun getTvRecommendations(
        @Path("series_id") seriesId: Int,
        @Query("api_key") apiKey: String,
        @Query("language") language: String = "en-US",
        @Query("page") page: Int = 1
    ): TmdbTrendingResponse

    @GET("movie/{movie_id}/similar")
    suspend fun getSimilarMovies(
        @Path("movie_id") movieId: Int,
        @Query("api_key") apiKey: String,
        @Query("language") language: String = "en-US",
        @Query("page") page: Int = 1
    ): TmdbTrendingResponse

    @GET("tv/{series_id}/similar")
    suspend fun getSimilarTv(
        @Path("series_id") seriesId: Int,
        @Query("api_key") apiKey: String,
        @Query("language") language: String = "en-US",
        @Query("page") page: Int = 1
    ): TmdbTrendingResponse

    @GET("discover/movie")
    suspend fun discoverMovies(
        @Query("api_key") apiKey: String,
        @Query("with_genres") withGenres: String? = null,
        @Query("with_original_language") withOriginalLanguage: String? = null,
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("vote_count.gte") voteCountGte: Int = 20,
        @Query("language") language: String = "en-US",
        @Query("page") page: Int = 1
    ): TmdbTrendingResponse

    @GET("discover/tv")
    suspend fun discoverTv(
        @Query("api_key") apiKey: String,
        @Query("with_genres") withGenres: String? = null,
        @Query("with_original_language") withOriginalLanguage: String? = null,
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("vote_count.gte") voteCountGte: Int = 10,
        @Query("language") language: String = "en-US",
        @Query("page") page: Int = 1
    ): TmdbTrendingResponse

    @GET("movie/{movie_id}")
    suspend fun getMovieDetails(
        @Path("movie_id") movieId: Int,
        @Query("api_key") apiKey: String,
        @Query("language") language: String = "en-US"
    ): TmdbMediaDetailsResponse

    @GET("tv/{series_id}")
    suspend fun getTvDetails(
        @Path("series_id") seriesId: Int,
        @Query("api_key") apiKey: String,
        @Query("language") language: String = "en-US"
    ): TmdbMediaDetailsResponse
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
    val results: List<TmdbTrendingResult> = emptyList()
)

data class TmdbTrendingResult(
    val id: Int = 0,
    val title: String? = null,
    val name: String? = null,
    val original_title: String? = null,
    val original_name: String? = null,
    val original_language: String? = null,
    val overview: String? = null,
    val backdrop_path: String? = null,
    val poster_path: String? = null,
    val genre_ids: List<Int> = emptyList(),
    val release_date: String? = null,
    val first_air_date: String? = null,
    val vote_average: Double = 0.0,
    val vote_count: Int = 0,
    val popularity: Double = 0.0
)

data class TmdbSearchResult(
    val id: Int = 0,
    val title: String? = null,
    val name: String? = null,
    val original_language: String? = null,
    val overview: String? = null,
    val backdrop_path: String? = null,
    val poster_path: String? = null,
    val genre_ids: List<Int> = emptyList(),
    val release_date: String? = null,
    val first_air_date: String? = null,
    val vote_average: Double = 0.0,
    val vote_count: Int = 0,
    val popularity: Double = 0.0
)

data class TmdbMediaDetailsResponse(
    val id: Int = 0,
    val title: String? = null,
    val name: String? = null,
    val original_title: String? = null,
    val original_name: String? = null,
    val original_language: String? = null,
    val genres: List<TmdbGenre> = emptyList(),
    val vote_average: Double = 0.0,
    val vote_count: Int = 0,
    val popularity: Double = 0.0
)

data class TmdbImagesResponse(
    val id: Int = 0,
    val logos: List<TmdbImageLogo> = emptyList()
)

data class TmdbImageLogo(
    val file_path: String? = null,
    val iso_639_1: String? = null,
    val vote_average: Double = 0.0,
    val width: Int = 0,
    val height: Int = 0
)
