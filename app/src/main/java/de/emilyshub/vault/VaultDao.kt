package de.emilyshub.vault

import androidx.room.Dao
import androidx.room.Query

@Dao
interface VaultDao {
    /** The files of the Ablage's owners: the Anhänge of the Sessions, the photos of the Gründe, and the Lernbilder of Lernen. */
    @Query("SELECT file FROM lesson_attachments UNION ALL SELECT photo FROM reasons WHERE photo IS NOT NULL UNION ALL SELECT file FROM lern_bilder")
    suspend fun owned(): List<String>
}
