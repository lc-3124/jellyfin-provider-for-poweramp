// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import me.ishan.jellyfin_saf.ContentState
import org.jellyfin.sdk.model.UUID

data class TrackPath(val id: UUID, val path: String)

@Dao
interface TrackDao {
    // track_metadata
    @Query("SELECT * FROM track_metadata WHERE id = :id")
    fun getTrackById(id: UUID): TrackEntity?

    /**
     * 必须是 UPSERT（UPDATE on conflict），不能用 INSERT OR REPLACE：
     * REPLACE 会先 DELETE 父行，触发 track_state / track_lyrics 的
     * ON DELETE CASCADE，把缓存位图整条删掉，只留下孤儿 .cache 文件。
     */
    @Upsert
    fun insertTrack(track: TrackEntity)

    /** 一张专辑/一页变更一次性写入，避免 18k 次独立事务。 */
    @Upsert
    fun insertTracks(tracks: List<TrackEntity>)

    @Query("SELECT COUNT(*) FROM track_metadata")
    fun getTrackCount(): Int

    /** 与 LocalLibrary 分组一致：album_id 为空的孤儿曲目归入同一个 Unknown Album。 */
    @Query("SELECT COUNT(DISTINCT COALESCE(album_id, '')) FROM track_metadata")
    fun getAlbumCount(): Int

    @Query("DELETE FROM track_metadata WHERE id IN (:ids)")
    fun deleteTracksByIds(ids: List<UUID>)

    @Update
    fun updateTrack(track: TrackEntity)

    @Query("DELETE FROM track_metadata")
    fun deleteAllMetadata()

    @Query("SELECT id FROM track_metadata")
    fun getAllTrackIds(): List<UUID>

    @Query("SELECT id FROM track_metadata WHERE is_favourite = 0")
    fun getTrackIdsExcludingFav(): List<UUID>

    @Query("DELETE FROM track_metadata WHERE is_favourite = 0")
    fun deleteTracksExcludingFav()

    @Query("SELECT COUNT(*) FROM track_metadata WHERE is_favourite = 1")
    fun getFavouriteCount(): Int

    @Query("SELECT id FROM track_metadata WHERE is_favourite = 1")
    fun getFavouriteTrackIds(): List<UUID>

    @Query("DELETE FROM track_metadata WHERE is_favourite = 1")
    fun deleteFavouriteTracks()

    @Query("SELECT * FROM track_metadata")
    fun getAllTracks(): List<TrackEntity>

    @Query("SELECT * FROM track_metadata WHERE album_id = :albumId")
    fun getTracksByAlbum(albumId: UUID): List<TrackEntity>

    @Query("SELECT id, path FROM track_metadata WHERE path IS NOT NULL AND path != ''")
    fun getAllPaths(): List<TrackPath>

    @Query("SELECT COUNT(*) FROM track_metadata WHERE path IS NOT NULL AND path != ''")
    fun getPathCount(): Int

    @Query("DELETE FROM track_metadata WHERE id = :id")
    fun deleteTrackById(id: UUID)

    // track_state
    @Query("SELECT * FROM track_state WHERE id = :id")
    fun getTrackStateById(id: UUID): TrackStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertTrackState(state: TrackStateEntity)

    @Update
    fun updateTrackState(state: TrackStateEntity)

    @Query("DELETE FROM track_state")
    fun deleteAllStates()

    @Query("DELETE FROM track_state WHERE id = :id")
    fun deleteTrackStateById(id: UUID)

    @Query("SELECT id FROM track_state WHERE state = :state")
    fun getTrackIdsByState(state: ContentState): List<UUID>

    @Query("SELECT s.id FROM track_state s INNER JOIN track_metadata m ON s.id = m.id WHERE s.state = :state AND m.is_favourite = 0")
    fun getTrackIdsByStateExcludingFav(state: ContentState): List<UUID>

    @Query("DELETE FROM track_state WHERE id IN (SELECT s.id FROM track_state s INNER JOIN track_metadata m ON s.id = m.id WHERE s.state = :state AND m.is_favourite = 0)")
    fun deleteTracksByStateExcludingFav(state: ContentState)

    @Query("DELETE FROM track_state WHERE state = :state")
    fun deleteTracksByState(state: ContentState)

    @Query("SELECT * FROM track_state")
    fun getAllTrackStates(): List<TrackStateEntity>

    @Query("SELECT s.* FROM track_state s INNER JOIN track_metadata m ON s.id = m.id WHERE m.is_favourite = 0")
    fun getOldestAccessedTrackStatesExcludingFav(): List<TrackStateEntity>

    // track_lyrics
    @Query("SELECT * FROM track_lyrics WHERE id = :id")
    fun getTrackLyricsById(id: UUID): TrackLyricsEntity?

    @Query("SELECT * FROM track_lyrics")
    fun getAllLyrics(): List<TrackLyricsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertTrackLyrics(lyrics: TrackLyricsEntity)

    @Query("DELETE FROM track_lyrics")
    fun deleteAllLyrics()

    @Query("DELETE FROM track_lyrics WHERE id = :id")
    fun deleteTrackLyricsById(id: UUID)
}