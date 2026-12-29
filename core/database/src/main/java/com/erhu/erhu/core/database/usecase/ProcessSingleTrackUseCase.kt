@file:Suppress("detekt:All")

package com.erhu.erhu.core.database.usecase

import com.erhu.erhu.core.common.result.AppResult
import com.erhu.erhu.core.common.result.getOrDefault
import com.erhu.erhu.core.database.dao.LearnedWatermarkDao
import com.erhu.erhu.core.database.dao.MetadataProcessingDao
import com.erhu.erhu.core.database.entity.CURRENT_METADATA_PROCESSING_VERSION
import com.erhu.erhu.core.database.entity.MetadataFailureReason
import com.erhu.erhu.core.database.entity.MetadataProcessingEntity
import com.erhu.erhu.core.database.entity.ProcessingStatus
import com.erhu.erhu.core.database.repository.RemoteLibraryRepository
import com.erhu.erhu.core.model.MetadataFixAction
import com.erhu.erhu.core.model.RemoteProvider
import com.erhu.erhu.core.model.RemoteRef
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.core.network.cleaner.FilenameCleaner
import com.erhu.erhu.core.network.cleaner.TitleCandidateGenerator
import com.erhu.erhu.core.network.remote.smb.SmbLibrary
import com.erhu.erhu.core.network.repository.MetadataRepository
import com.erhu.erhu.core.network.scorer.HIGH_CONFIDENCE_THRESHOLD
import com.erhu.erhu.core.network.scorer.UNCERTAIN_THRESHOLD
import com.erhu.erhu.core.network.tagger.FileRenamer
import com.erhu.erhu.core.network.tagger.TagWriteRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jaudiotagger.tag.FieldKey
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProcessSingleTrackUseCase
    @Inject
    constructor(
        private val metadataRepository: MetadataRepository,
        private val metadataProcessingDao: MetadataProcessingDao,
        private val learnedWatermarkDao: LearnedWatermarkDao,
        private val filenameCleaner: FilenameCleaner,
        private val fileRenamer: FileRenamer,
        private val titleCandidateGenerator: TitleCandidateGenerator,
        private val smbLibrary: SmbLibrary,
        private val remoteLibraryRepository: RemoteLibraryRepository,
    ) {
        suspend operator fun invoke(
            song: Song,
            filePath: String,
            forceScan: Boolean = false,
            customBlocklist: List<String> = emptyList(),
            sourceProvider: String = "ALL",
            fixAction: MetadataFixAction = MetadataFixAction.ALL_FIELDS,
        ): MetadataProcessingEntity {
            val smbRef = RemoteRef.parseStream(song.uri)?.takeIf { it.provider == RemoteProvider.SMB }
            val file = File(filePath)
            if (smbRef == null && !file.exists()) {
                val failedEntity =
                    MetadataProcessingEntity(
                        filePath = filePath,
                        fileSize = 0L,
                        dateModified = 0L,
                        processingVersion = CURRENT_METADATA_PROCESSING_VERSION,
                        status = ProcessingStatus.FAILED.name,
                        lastProcessedTimestamp = System.currentTimeMillis(),
                        failureReason = MetadataFailureReason.FILE_NOT_FOUND.name,
                    )
                metadataProcessingDao.upsertProcessingRecord(failedEntity)
                return failedEntity
            }

            val trackingKey = smbRef?.streamUri() ?: filePath
            val fileSize = if (smbRef != null) 0L else file.length()
            val dateModified = if (smbRef != null) 0L else file.lastModified()

            if (!forceScan && smbRef == null) {
                val existingRecord = metadataProcessingDao.getProcessingRecord(trackingKey)
                if (existingRecord != null &&
                    existingRecord.status == ProcessingStatus.SUCCESS.name &&
                    existingRecord.processingVersion == CURRENT_METADATA_PROCESSING_VERSION &&
                    existingRecord.dateModified == dateModified &&
                    existingRecord.fileSize == fileSize
                ) {
                    return existingRecord
                }
            }

            val rawFilename = smbRef?.remoteId?.substringAfterLast('/') ?: file.name
            val activeLearnedTokens = learnedWatermarkDao.getAllActiveTokensSync()
            val cleanerResult = filenameCleaner.cleanFilenameAndExtractJunk(rawFilename, customBlocklist + activeLearnedTokens)

            // Auto-persist extracted junk tokens from filename cleaning
            cleanerResult.extractedJunkTokens.forEach { junkToken ->
                learnedWatermarkDao.insertOrIncrement(junkToken)
            }

            val searchTitle = cleanerResult.cleaned.title.ifBlank { song.title }
            val rawArtist = cleanerResult.cleaned.artistGuess ?: song.artist.takeIf { it != "Unknown Artist" }
            val searchArtist =
                com.erhu.erhu.core.database.library.PrimaryArtistExtractor
                    .extractPrimaryArtist(rawArtist)

            val candidateTitles =
                titleCandidateGenerator.generateCandidates(
                    song.title.ifBlank { rawFilename },
                    customBlocklist + activeLearnedTokens,
                )
            var bestCandidate: com.erhu.erhu.core.model.MetadataCandidate? = null
            var successfulTitleQuery: String? = null

            for (index in candidateTitles.indices) {
                val queryTitle = candidateTitles[index]
                var queryArtist =
                    if (!searchArtist.isNullOrBlank() &&
                        queryTitle.equals(searchArtist, ignoreCase = true)
                    ) {
                        null
                    } else {
                        searchArtist
                    }
                var searchResult =
                    metadataRepository.searchAndScoreTrack(
                        title = queryTitle,
                        artist = queryArtist,
                        album = song.album,
                        durationMs = song.durationMs,
                        sourceProvider = sourceProvider,
                    )

                var candidates = searchResult.getOrDefault(emptyList())
                if (candidates.isEmpty() && queryArtist != null) {
                    queryArtist = null
                    searchResult =
                        metadataRepository.searchAndScoreTrack(
                            title = queryTitle,
                            artist = null,
                            album = song.album,
                            durationMs = song.durationMs,
                            sourceProvider = sourceProvider,
                        )
                    candidates = searchResult.getOrDefault(emptyList())
                }

                if (candidates.isNotEmpty()) {
                    val top = candidates.first()
                    if (bestCandidate == null || top.confidenceScore >= bestCandidate!!.confidenceScore + 0.08f) {
                        bestCandidate = top
                        successfulTitleQuery = if (index > 0) "$queryTitle (Attempt ${index + 1})" else queryTitle
                    }
                    if (bestCandidate!!.confidenceScore >= HIGH_CONFIDENCE_THRESHOLD) {
                        break
                    }
                }
            }

            val record =
                if (bestCandidate != null && bestCandidate.confidenceScore >= HIGH_CONFIDENCE_THRESHOLD) {
                    val fetchedGenre =
                        if (fixAction == MetadataFixAction.ALL_FIELDS || fixAction == MetadataFixAction.GENRE_ONLY) {
                            bestCandidate.genre
                                ?: (
                                    metadataRepository.lookupGenre(
                                        bestCandidate,
                                    ) as? com.erhu.erhu.core.network.repository.GenreLookup.Found
                                )?.genre
                        } else {
                            null
                        }

                    val writeRequest =
                        TagWriteRequest(
                            contentUri = song.uri,
                            filePath = filePath,
                            title =
                                bestCandidate.title.takeIf {
                                    fixAction == MetadataFixAction.ALL_FIELDS ||
                                        fixAction == MetadataFixAction.TITLE_ONLY
                                },
                            artist =
                                bestCandidate.artist.takeIf {
                                    fixAction == MetadataFixAction.ALL_FIELDS ||
                                        fixAction == MetadataFixAction.ARTIST_ONLY
                                },
                            album =
                                bestCandidate.album.takeIf {
                                    fixAction == MetadataFixAction.ALL_FIELDS ||
                                        fixAction == MetadataFixAction.ALBUM_ONLY
                                },
                            genre = fetchedGenre,
                            bpm =
                                bestCandidate.bpm.takeIf {
                                    fixAction == MetadataFixAction.ALL_FIELDS ||
                                        fixAction == MetadataFixAction.BPM_ONLY
                                },
                        )
                    val writeResult =
                        if (smbRef != null) {
                            val updates =
                                buildMap {
                                    writeRequest.title?.let { put(FieldKey.TITLE, it) }
                                    writeRequest.artist?.let { put(FieldKey.ARTIST, it) }
                                    writeRequest.album?.let { put(FieldKey.ALBUM, it) }
                                    writeRequest.genre?.let { put(FieldKey.GENRE, it) }
                                    writeRequest.bpm?.let { put(FieldKey.BPM, it.toString()) }
                                }
                            if (updates.isEmpty()) {
                                AppResult.Success(Unit)
                            } else {
                                runCatching {
                                    withContext(Dispatchers.IO) {
                                        smbLibrary.editTags(smbRef, updates)
                                        val ext = smbRef.remoteId.substringAfterLast('.', "mp3")
                                        val targetFileName = fileRenamer.buildTargetFileName(bestCandidate.title, ext)
                                        val renamedRef = runCatching { smbLibrary.renameFile(smbRef, targetFileName) }.getOrNull()
                                        remoteLibraryRepository.syncWrittenTags(
                                            songId = song.id,
                                            title = writeRequest.title,
                                            artist = writeRequest.artist,
                                            album = writeRequest.album,
                                            genre = writeRequest.genre,
                                            bpm = writeRequest.bpm,
                                        )
                                        if (renamedRef != null) {
                                            remoteLibraryRepository.syncRenamedTrack(song.id, renamedRef)
                                        }
                                    }
                                }.fold(
                                    onSuccess = { AppResult.Success(Unit) },
                                    onFailure = { AppResult.Error(com.erhu.erhu.core.common.result.AppError.Unknown(it.message ?: "SMB write failed")) },
                                )
                            }
                        } else if (writeRequest.hasChanges) {
                            metadataRepository.writeTagsToFile(
                                writeRequest,
                            )
                        } else {
                            AppResult.Success(Unit)
                        }

                    if (writeResult is AppResult.Success<*>) {
                        // Extract title difference between raw local title and verified clean API title
                        extractAndLearnJunkFromTitles(song.title, bestCandidate.title)

                        if (smbRef != null) {
                            MetadataProcessingEntity(
                                filePath = trackingKey,
                                fileSize = 0L,
                                dateModified = 0L,
                                processingVersion = CURRENT_METADATA_PROCESSING_VERSION,
                                status = ProcessingStatus.SUCCESS.name,
                                lastProcessedTimestamp = System.currentTimeMillis(),
                                confidenceScore = bestCandidate.confidenceScore,
                                matchedSource = bestCandidate.sourceName,
                            )
                        } else {
                            val ext = file.extension.ifBlank { "mp3" }
                            val targetFileName = fileRenamer.buildTargetFileName(bestCandidate.title, ext)
                            val renameResult = fileRenamer.renameAudioFile(song.uri, filePath, targetFileName)
                            val finalFilePath = (renameResult as? AppResult.Success)?.data?.newFilePath ?: filePath
                            val finalFile = File(finalFilePath)

                            MetadataProcessingEntity(
                                filePath = finalFilePath,
                                fileSize = finalFile.length(),
                                dateModified = finalFile.lastModified(),
                                processingVersion = CURRENT_METADATA_PROCESSING_VERSION,
                                status = ProcessingStatus.SUCCESS.name,
                                lastProcessedTimestamp = System.currentTimeMillis(),
                                confidenceScore = bestCandidate.confidenceScore,
                                matchedSource = bestCandidate.sourceName,
                            )
                        }
                    } else {
                        MetadataProcessingEntity(
                            filePath = trackingKey,
                            fileSize = fileSize,
                            dateModified = dateModified,
                            processingVersion = CURRENT_METADATA_PROCESSING_VERSION,
                            status = ProcessingStatus.FAILED.name,
                            lastProcessedTimestamp = System.currentTimeMillis(),
                            confidenceScore = bestCandidate.confidenceScore,
                            matchedSource = bestCandidate.sourceName,
                            failureReason = MetadataFailureReason.WRITE_ERROR.name,
                        )
                    }
                } else if (bestCandidate != null && bestCandidate.confidenceScore >= UNCERTAIN_THRESHOLD) {
                    MetadataProcessingEntity(
                        filePath = filePath,
                        fileSize = fileSize,
                        dateModified = dateModified,
                        processingVersion = CURRENT_METADATA_PROCESSING_VERSION,
                        status = ProcessingStatus.NEEDS_REVIEW.name,
                        lastProcessedTimestamp = System.currentTimeMillis(),
                        confidenceScore = bestCandidate.confidenceScore,
                        matchedSource = bestCandidate.sourceName,
                        failureReason = MetadataFailureReason.LOW_CONFIDENCE.name,
                    )
                } else {
                    MetadataProcessingEntity(
                        filePath = filePath,
                        fileSize = fileSize,
                        dateModified = dateModified,
                        processingVersion = CURRENT_METADATA_PROCESSING_VERSION,
                        status = ProcessingStatus.FAILED.name,
                        lastProcessedTimestamp = System.currentTimeMillis(),
                        confidenceScore = bestCandidate?.confidenceScore ?: 0.0f,
                        matchedSource = bestCandidate?.sourceName,
                        failureReason = MetadataFailureReason.NO_MATCH.name,
                    )
                }

            metadataProcessingDao.upsertProcessingRecord(record)
            return record
        }

        private suspend fun extractAndLearnJunkFromTitles(
            rawTitle: String,
            cleanTitle: String,
        ) {
            if (rawTitle.equals(cleanTitle, ignoreCase = true)) return
            val featRegex = Regex("(?i)[(\\[]?(feat|ft|featuring|with)\\.?\\s+[^)\\]]+[)\\]]?")
            val titleWithoutFeat = rawTitle.replace(featRegex, "").trim()

            var remainder = titleWithoutFeat
            cleanTitle.split(" ").forEach { word ->
                if (word.length >= 3) {
                    remainder = remainder.replace(word, "", ignoreCase = true)
                }
            }
            remainder = remainder.replace('_', ' ').replace('-', ' ').trim()
            val ignoredWords =
                setOf(
                    "feat",
                    "featuring",
                    "with",
                    "official",
                    "video",
                    "audio",
                    "radio",
                    "edit",
                    "live",
                    "remastered",
                    "single",
                    "album",
                    "version",
                    "clean",
                    "explicit",
                    "deluxe",
                )
            remainder.split(" ", "(", ")", "[", "]").forEach { token ->
                val cleanedToken = token.trim(' ', '.', '-', '_', '[', ']', '(', ')')
                if (cleanedToken.length >= 4 &&
                    !cleanedToken.equals(cleanTitle, ignoreCase = true) &&
                    !ignoredWords.contains(cleanedToken.lowercase())
                ) {
                    learnedWatermarkDao.insertOrIncrement(cleanedToken)
                }
            }
        }
    }
