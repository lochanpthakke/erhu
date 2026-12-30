package com.erhu.erhu.feature.library

import com.erhu.erhu.core.common.result.AppError
import com.erhu.erhu.core.common.result.AppResult
import com.erhu.erhu.core.database.repository.AnimatedArtworkRepository
import com.erhu.erhu.core.database.repository.ArtworkCompressionOperations
import com.erhu.erhu.core.database.repository.LiveCoverCheck
import com.erhu.erhu.core.model.Album
import com.erhu.erhu.core.model.AnimatedArtOrientation
import com.erhu.erhu.core.model.AnimatedArtStatus
import com.erhu.erhu.core.model.ArtworkCompressionState
import com.erhu.erhu.core.model.LocalAnimatedArtwork
import com.erhu.erhu.core.network.apple.EditorialVideoUrls
import com.erhu.erhu.core.network.apple.HlsVariantStream
import com.erhu.erhu.core.network.apple.ResolveOutcome
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LiveCoverViewModelTest {
    private val album = Album(id = 7, title = "SOS", artist = "SZA", artistId = 1, songCount = 23, year = 2022)
    private val offer = LiveCoverCheck.Downloadable(AnimatedArtOrientation.SQUARE_1_1, 1080, 1080, 28_189_727)
    private val saved = LiveCoverCheck.Downloaded(AnimatedArtOrientation.SQUARE_1_1, "/covers/SOS.mp4", 28_189_727)
    private val repository = FakeRepository()

    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun reset() = Dispatchers.resetMain()

    private fun viewModel() = LiveCoverViewModel(repository).also { it.bind(album) }

    @Test
    fun `eligible saved artwork compresses only after explicit action and supports cancel`() =
        runTest {
            repository.check = AppResult.Success(saved)
            repository.compressionState.value = ArtworkCompressionState(available = true, originalBytes = saved.bytes)
            val viewModel = viewModel()
            assertTrue(repository.compressionStarts.isEmpty())
            viewModel.compress()
            assertEquals(listOf(album.id), repository.compressionStarts)
            viewModel.cancelCompression()
            assertEquals(listOf(album.id), repository.compressionCancels)
        }

    @Test
    fun `ineligible or unsaved artwork never starts compression`() =
        runTest {
            repository.check = AppResult.Success(saved)
            val viewModel = viewModel()
            viewModel.compress()
            assertTrue(repository.compressionStarts.isEmpty())
            repository.check = AppResult.Success(offer)
            repository.compressionState.value = ArtworkCompressionState(available = true)
            viewModel().compress()
            assertTrue(repository.compressionStarts.isEmpty())
        }

    @Test
    fun `completed compression refreshes actual saved bytes without starting another encoding`() =
        runTest {
            repository.check = AppResult.Success(saved)
            val viewModel = viewModel()
            val compressed = 11_188_275L
            repository.check = AppResult.Success(saved.copy(bytes = compressed))
            repository.compressionState.value =
                ArtworkCompressionState(progress = 100, originalBytes = saved.bytes, compressedBytes = compressed)
            assertEquals(compressed, (viewModel.state.value as LiveCoverUi.Saved).saved.bytes)
            assertTrue(repository.compressionStarts.isEmpty())
        }

    @Test
    fun `not found is shown for an album without a live cover`() =
        runTest {
            repository.check = AppResult.Success(LiveCoverCheck.None)

            assertEquals(LiveCoverUi.NotFound(), viewModel().state.value)
        }

    @Test
    fun `not found state shows error message when check fails`() =
        runTest {
            repository.check = AppResult.Error(AppError.NetworkError("offline"))

            assertEquals(LiveCoverUi.NotFound(message = "offline"), viewModel().state.value)
        }

    @Test
    fun `403 and 503 check errors map to NotFound with specific messages and status codes`() =
        runTest {
            repository.check = AppResult.Error(AppError.NetworkError("HTTP 403 Forbidden"))
            val forbidden = viewModel().state.value as LiveCoverUi.NotFound
            assertEquals(403, forbidden.statusCode)
            assertTrue(forbidden.message.contains("403"))

            repository.check = AppResult.Error(AppError.NetworkError("HTTP 503 Service Unavailable"))
            val unavailable = viewModel().state.value as LiveCoverUi.NotFound
            assertEquals(503, unavailable.statusCode)
            assertTrue(unavailable.message.contains("503"))
        }

    @Test
    fun `a live cover is offered, then saved by Download`() =
        runTest {
            repository.check = AppResult.Success(offer)
            val viewModel = viewModel()
            assertEquals(LiveCoverUi.Offer(offer), viewModel.state.value)

            repository.check = AppResult.Success(saved)
            viewModel.download()

            assertEquals(LiveCoverUi.Saved(saved), viewModel.state.value)
            assertEquals(listOf(AnimatedArtOrientation.SQUARE_1_1), repository.fetches)
        }

    @Test
    fun `an already saved cover shows as saved`() =
        runTest {
            repository.check = AppResult.Success(saved)

            assertEquals(LiveCoverUi.Saved(saved), viewModel().state.value)
        }

    @Test
    fun `repeated taps while downloading start one download`() =
        runTest {
            repository.check = AppResult.Success(offer)
            repository.gate = CompletableDeferred()
            val viewModel = viewModel()

            repeat(3) { viewModel.download() }

            assertEquals(LiveCoverUi.Downloading(offer), viewModel.state.value)
            assertEquals(1, repository.fetches.size)
            repository.gate!!.complete(Unit)
        }

    @Test
    fun `a failed download says so and can be retried`() =
        runTest {
            repository.check = AppResult.Success(offer)
            repository.fetchResult = AppResult.Error(AppError.NetworkError("timeout"))
            val viewModel = viewModel()

            viewModel.download()

            val failed = viewModel.state.value as LiveCoverUi.Failed
            assertEquals(offer, failed.offer)
            assertTrue(failed.message.isNotBlank())
        }

    @Test
    fun `a download that finds no cover after all is not reported as saved`() =
        runTest {
            repository.check = AppResult.Success(offer)
            val viewModel = viewModel()
            repository.check = AppResult.Success(LiveCoverCheck.None)

            viewModel.download()

            assertTrue(viewModel.state.value is LiveCoverUi.Failed)
        }

    @Test
    fun `cancelling stops the download and offers the cover again`() =
        runTest {
            repository.check = AppResult.Success(offer)
            repository.gate = CompletableDeferred()
            val viewModel = viewModel()
            viewModel.download()

            viewModel.cancel()

            assertEquals(listOf(album.id), repository.cancelled)
            assertEquals(LiveCoverUi.Offer(offer), viewModel.state.value)
        }

    @Test
    fun `removing a saved cover deletes it and offers it again`() =
        runTest {
            repository.check = AppResult.Success(saved)
            val viewModel = viewModel()
            repository.check = AppResult.Success(offer)

            viewModel.remove()

            assertEquals(listOf(album.id), repository.deleted)
            assertEquals(LiveCoverUi.Offer(offer), viewModel.state.value)
        }

    @Test
    fun `binding the same album again does not check again`() =
        runTest {
            repository.check = AppResult.Success(offer)
            val viewModel = viewModel()

            viewModel.bind(album)

            assertEquals(1, repository.checks)
        }

    private class FakeRepository : AnimatedArtworkRepository {
        val compressionState = MutableStateFlow(ArtworkCompressionState())
        val compressionStarts = mutableListOf<Long>()
        val compressionCancels = mutableListOf<Long>()
        override val compression =
            object : ArtworkCompressionOperations {
                override fun observe(albumId: Long) = compressionState

                override suspend fun prepare(albumId: Long) = Unit

                override suspend fun start(albumId: Long) {
                    compressionStarts += albumId
                }

                override fun cancel(albumId: Long) {
                    compressionCancels += albumId
                }
            }

        var check: AppResult<LiveCoverCheck> = AppResult.Success(LiveCoverCheck.None)
        var fetchResult: AppResult<LocalAnimatedArtwork>? = null
        var gate: CompletableDeferred<Unit>? = null
        var checks = 0
        val fetches = mutableListOf<AnimatedArtOrientation>()
        val cancelled = mutableListOf<Long>()
        val deleted = mutableListOf<Long>()
        var preferredResolution = "1080p"

        override fun observePreferredResolution(): Flow<String> = flowOf(preferredResolution)

        override suspend fun setPreferredResolution(resolution: String) {
            preferredResolution = resolution
        }

        override suspend fun checkLiveCover(
            albumId: Long,
            albumArtist: String,
            album: String,
            trackCount: Int?,
        ): AppResult<LiveCoverCheck> {
            checks++
            return check
        }

        override suspend fun fetchAndStoreArtwork(
            albumId: Long,
            albumArtist: String,
            album: String,
            trackCount: Int?,
            orientation: AnimatedArtOrientation,
            forceRefresh: Boolean,
        ): AppResult<LocalAnimatedArtwork> {
            fetches += orientation
            gate?.await()
            return fetchResult ?: AppResult.Success(
                LocalAnimatedArtwork(albumId, "/covers/SOS.mp4", null, true, null, AnimatedArtStatus.AVAILABLE, "1", "us", 0),
            )
        }

        override fun cancelDownload(albumId: Long) {
            cancelled += albumId
            gate?.cancel()
        }

        override suspend fun deleteArtwork(albumId: Long) {
            deleted += albumId
        }

        override fun observeAnimatedArtwork(albumId: Long): Flow<LocalAnimatedArtwork?> = flowOf(null)

        override suspend fun resolveAlbum(
            albumArtist: String,
            album: String,
            trackCount: Int?,
        ): AppResult<ResolveOutcome> = error("unused")

        override suspend fun fetchMasterUrls(
            catalogAlbumId: String,
            storefront: String,
        ): AppResult<EditorialVideoUrls> = error("unused")

        override suspend fun fetchVariantsForMasterUrl(masterUrl: String): AppResult<List<HlsVariantStream>> = error("unused")

        override suspend fun downloadAndSaveVariant(
            albumId: Long,
            albumArtist: String,
            album: String,
            catalogAlbumId: String,
            storefront: String,
            orientation: AnimatedArtOrientation,
            variantUrl: String,
        ): AppResult<LocalAnimatedArtwork> = error("unused")

        override suspend fun fetchAndStoreArtworkByUrl(
            albumId: Long,
            albumArtist: String,
            album: String,
            catalogAlbumId: String,
            storefront: String,
            orientation: AnimatedArtOrientation,
            forceRefresh: Boolean,
        ): AppResult<LocalAnimatedArtwork> = error("unused")

        override suspend fun deleteAllArtwork() = Unit

        override suspend fun totalStorageBytes(): Long = 0

        override fun observePreferredOrientation(): Flow<AnimatedArtOrientation> = flowOf(AnimatedArtOrientation.SQUARE_1_1)

        override suspend fun setPreferredOrientation(orientation: AnimatedArtOrientation) = Unit

        override suspend fun importCustomLiveCover(
            albumId: Long,
            albumArtist: String,
            album: String,
            sourceFile: java.io.File,
        ): AppResult<LocalAnimatedArtwork> = error("unused")

        override suspend fun cleanupOnStartup() = Unit
    }
}
