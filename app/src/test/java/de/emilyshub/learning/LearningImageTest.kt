package de.emilyshub.learning

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import de.emilyshub.TestApplication
import de.emilyshub.vault.Vault
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LearningImageTest {

    private val app get() = RuntimeEnvironment.getApplication() as TestApplication

    @Test
    fun `pixel-bomb guard rejects dimensions over 12000 px or 60 megapixels`() {
        assertTrue(LearningImageProcessor.checkBounds(12_000, 5_000))
        assertFalse("edge > 12000 rejected", LearningImageProcessor.checkBounds(12_001, 100))
        assertFalse("edge > 12000 rejected", LearningImageProcessor.checkBounds(100, 12_001))
        assertFalse("> 60 MP rejected", LearningImageProcessor.checkBounds(8_000, 8_000))
        assertFalse("non-positive rejected", LearningImageProcessor.checkBounds(0, 100))
    }

    @Test
    fun `transparent PNG is flattened onto white background and scaled to at most 1200 px`() {
        val raw = transparentPng(width = 1_600, height = 800)
        val processed = LearningImageProcessor.process(raw)
        assertTrue("Expected Ready, got $processed", processed is ProcessedLearningImage.Ready)
        val ready = processed as ProcessedLearningImage.Ready
        assertEquals(1_200, ready.width)
        assertEquals(600, ready.height)
        assertTrue(ready.webpBytes.size > 12)
        assertEquals("RIFF", String(ready.webpBytes.copyOfRange(0, 4), Charsets.US_ASCII))
        assertEquals("WEBP", String(ready.webpBytes.copyOfRange(8, 12), Charsets.US_ASCII))
        assertEquals(64, ready.sha256.length)
        assertEquals(64, ready.sourceSha256.length)
    }

    @Test
    fun `flattenOnWhite replaces transparent pixels with opaque white`() {
        val src = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.TRANSPARENT)
        src.setPixel(1, 1, Color.RED)

        val flat = LearningImageProcessor.flattenOnWhite(src)
        assertEquals(Color.WHITE, flat.getPixel(0, 0))
        assertEquals(Color.RED, flat.getPixel(1, 1))
        src.recycle()
        flat.recycle()
    }

    @Test
    fun `importing the same image twice deduplicates by source hash and shares one Vault file`() = runBlocking {
        val png = solidPng(400, 300, Color.BLUE)
        val first = app.learning.importLearningImageBytes(png)
        val second = app.learning.importLearningImageBytes(png)

        assertTrue(first is LearningImageImportResult.Imported)
        assertTrue(second is LearningImageImportResult.Imported)
        val img1 = first as LearningImageImportResult.Imported
        val img2 = second as LearningImageImportResult.Imported
        assertFalse(img1.deduplicated)
        assertTrue(img2.deduplicated)
        assertEquals(img1.image.id, img2.image.id)
        assertEquals(img1.image.file, img2.image.file)
        assertEquals(1, app.testDatabase.learning().allImages().size)
        assertNotNull(app.learning.readLearningImageBytes(img1.image.id))
    }

    @Test
    fun `combined cap enforces 500 images, 25 MB total, and exposes 7x backup estimate`() = runBlocking {
        val storageEmpty = app.learning.imageStorage()
        assertEquals(0, storageEmpty.count)
        assertEquals(0L, storageEmpty.totalBytes)
        assertEquals(0L, storageEmpty.estimatedBackupBytes)
        assertTrue(storageEmpty.canAddMore)

        // Seed 500 metadata rows to test count cap enforcement without encoding 500 bitmaps.
        val dao = app.testDatabase.learning()
        repeat(Vault.MAX_LEARNING_IMAGES) { idx ->
            dao.insertImage(
                LearningImage(
                    sha256 = idx.toString().padStart(64, 'a'),
                    sourceSha256 = idx.toString().padStart(64, 'b'),
                    file = "00000000-0000-0000-0000-${idx.toString().padStart(12, '0')}.att",
                    bytes = 1_000L,
                    width = 100,
                    height = 100,
                    createdAt = app.clock.now,
                ),
            )
        }
        val atCap = app.learning.observeImageStorage().first()
        assertEquals(Vault.MAX_LEARNING_IMAGES, atCap.count)
        assertEquals(500_000L, atCap.totalBytes)
        assertEquals(3_500_000L, atCap.estimatedBackupBytes)
        assertFalse(atCap.canAddMore)

        val blocked = app.learning.importLearningImageBytes(solidPng(120, 120, Color.GREEN))
        assertEquals(LearningImageImportResult.CountLimitReached, blocked)
    }

    @Test
    fun `storage cap rejects new image when total bytes would exceed 25 MB`() = runBlocking {
        val dao = app.testDatabase.learning()
        // Insert 50 images totaling 25 MB - 10 bytes.
        val almostFull = Vault.MAX_LEARNING_IMAGES_TOTAL_BYTES - 10L
        val perImage = almostFull / 50L
        val remainder = almostFull % 50L
        repeat(50) { idx ->
            dao.insertImage(
                LearningImage(
                    sha256 = idx.toString().padStart(64, 'c'),
                    sourceSha256 = idx.toString().padStart(64, 'd'),
                    file = "10000000-0000-0000-0000-${idx.toString().padStart(12, '0')}.att",
                    bytes = perImage + if (idx == 0) remainder else 0L,
                    width = 100,
                    height = 100,
                    createdAt = app.clock.now,
                ),
            )
        }
        val blocked = app.learning.importLearningImageBytes(solidPng(200, 200, Color.MAGENTA))
        assertEquals(LearningImageImportResult.StorageLimitReached, blocked)
    }

    @Test
    fun `deleting the last card referencing a Lernbild cleans up the DB row and encrypted Vault file`() = runBlocking {
        val subjectId = (app.learning.createSubject("Anatomie") as SubjectSaveResult.Saved).id
        val imported = app.learning.importLearningImageBytes(solidPng(300, 200, Color.CYAN)) as LearningImageImportResult.Imported
        val image = imported.image
        val rects = listOf(
            OcclusionRect("r1", 0.1f, 0.1f, 0.3f, 0.2f, group = "o1", label = "Aorta"),
            OcclusionRect("r2", 0.5f, 0.5f, 0.2f, 0.2f, group = "o2", label = "V. cava"),
            OcclusionRect("r3", 0.2f, 0.6f, 0.2f, 0.1f, group = "o1", label = "Aortenbogen"),
        )
        val card1 = (app.learning.saveCard(
            cardId = null,
            draft = LearningCardDraft(
                subjectId = subjectId,
                text = "Herzgefäße",
                imageId = image.id,
                occlusions = rects,
            ),
        ) as CardSaveResult.Saved).id
        val card2 = (app.learning.saveCard(
            cardId = null,
            draft = LearningCardDraft(
                subjectId = subjectId,
                text = "Herzgefäße (Kopie)",
                imageId = image.id,
                occlusions = listOf(OcclusionRect("r1", 0.1f, 0.1f, 0.3f, 0.2f, group = "o1")),
            ),
        ) as CardSaveResult.Saved).id

        // Card 1 created 2 grouped Teilfragen ("o1", "o2").
        val subs = app.testDatabase.learning().subquestionsOfCard(card1)
        assertEquals(listOf("o1", "o2"), subs.map { it.subquestionKey })

        val attFile = File(app.filesDir, "attachments/${image.file}")
        assertTrue("encrypted file exists in Ablage", attFile.isFile)

        // Delete card1: card2 still references the image, so image and file MUST stay!
        app.learning.deleteCard(card1)
        assertNotNull(app.testDatabase.learning().image(image.id))
        assertTrue(attFile.isFile)

        // Delete card2 (last referencing card): image row and encrypted file MUST be cleaned up!
        app.learning.deleteCard(card2)
        assertNull(app.testDatabase.learning().image(image.id))
        assertFalse("orphan file deleted from Ablage", attFile.isFile)
    }

    private fun solidPng(width: Int, height: Int, color: Int): ByteArray {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    private fun transparentPng(width: Int, height: Int): ByteArray {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)
        bmp.setPixel(width / 2, height / 2, Color.BLACK)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }
}
