package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/** A page bookmark (and its note), by chapter link so it survives new ids after a restore. */
@Serializable
data class BackupMugiPageMark(
    @ProtoNumber(1) var chapterUrl: String,
    @ProtoNumber(2) var page: Int = 0,
    @ProtoNumber(3) var at: Long = 0,
    @ProtoNumber(4) var note: String = "",
)

/** One of MugiVerse's own settings files (reader look, Smart Collection choices, …). Top-level field 8100. */
@Serializable
data class BackupMugiStore(
    @ProtoNumber(1) var name: String,
    @ProtoNumber(2) var values: List<BackupPreference> = emptyList(),
)
