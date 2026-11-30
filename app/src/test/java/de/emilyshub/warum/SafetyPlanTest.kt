package de.emilyshub.warum

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.data.Saving
import de.emilyshub.data.inMemoryDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The plan for hard moments of Mein Warum (SPEC.md §18; #177): six sections in their order, each to be renamed and hidden,
 * with short entries in the user's own words, added, changed, moved and deleted; nothing in it but what she wrote.
 */
@RunWith(AndroidJUnit4::class)
class SafetyPlanTest {

    private val database = inMemoryDatabase()
    private val plan = SafetyPlan({ database }, Dispatchers.Unconfined)

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun `at first the plan has its six sections in their order, shown under the app's headings, and nothing in them`() = runBlocking {
        val parts = plan.parts().first()

        assertEquals(PlanSection.entries, parts.map { it.section })
        assertTrue(parts.all { it.title == null && !it.hidden && it.entries.isEmpty() })
        assertTrue(parts.none { it.shown })
    }

    @Test
    fun `an entry is kept on one line, without spaces at its edges, at the end of its section`() = runBlocking {
        plan.add(PlanSection.Coping, "  Duschen, kalt  ")
        plan.add(PlanSection.Coping, "Spazieren\num den Block")
        plan.add(PlanSection.Helpers, "Lina anrufen")

        assertEquals(listOf("Duschen, kalt", "Spazieren um den Block"), texts(PlanSection.Coping))
        assertEquals(listOf("Lina anrufen"), texts(PlanSection.Helpers))
        assertTrue(plan.parts().first().any { it.shown })
    }

    @Test
    fun `an entry needs a text, and at most 300 characters of it`() = runBlocking {
        assertEquals(Saving.Refused(setOf(PlanProblem.Empty)), plan.add(PlanSection.Coping, " ​ "))
        assertEquals(Saving.Refused(setOf(PlanProblem.TooLong)), plan.add(PlanSection.Coping, "a".repeat(301)))
        // Characters as people count them: an emoji is one.
        assertTrue(plan.add(PlanSection.Coping, "🌊".repeat(300)) is Saving.Saved)
        assertEquals(1, texts(PlanSection.Coping).size)
    }

    @Test
    fun `an entry is changed where it is, and not once it is gone`() = runBlocking {
        val first = saved(plan.add(PlanSection.Coping, "Duschen"))
        plan.add(PlanSection.Coping, "Spazieren")

        assertTrue(plan.change(first, "Kalt duschen") is Saving.Saved)
        assertEquals(listOf("Kalt duschen", "Spazieren"), texts(PlanSection.Coping))
        assertEquals(Saving.Refused(setOf(PlanProblem.Empty)), plan.change(first, ""))

        plan.delete(first)
        assertEquals(listOf("Spazieren"), texts(PlanSection.Coping))
        assertEquals(Saving.Refused(setOf(PlanProblem.Gone)), plan.change(first, "Wieder da"))
    }

    @Test
    fun `entries move forward and back within their section, the first and the last staying where they are`() = runBlocking {
        val shower = saved(plan.add(PlanSection.Coping, "Duschen"))
        val walk = saved(plan.add(PlanSection.Coping, "Spazieren"))
        val tea = saved(plan.add(PlanSection.Coping, "Tee"))
        plan.add(PlanSection.Helpers, "Lina anrufen")

        plan.forward(tea)
        assertEquals(listOf("Duschen", "Tee", "Spazieren"), texts(PlanSection.Coping))
        plan.forward(shower)
        plan.back(walk)
        assertEquals(listOf("Duschen", "Tee", "Spazieren"), texts(PlanSection.Coping))
        plan.back(shower)
        assertEquals(listOf("Tee", "Duschen", "Spazieren"), texts(PlanSection.Coping))
        assertEquals(listOf("Lina anrufen"), texts(PlanSection.Helpers))
    }

    @Test
    fun `an entry dragged to another place in its section takes it, past the end the last, leaving the other sections`() = runBlocking {
        val shower = saved(plan.add(PlanSection.Coping, "Duschen"))
        saved(plan.add(PlanSection.Coping, "Spazieren"))
        val tea = saved(plan.add(PlanSection.Coping, "Tee"))
        plan.add(PlanSection.Helpers, "Lina anrufen")

        plan.move(tea, 0)
        assertEquals(listOf("Tee", "Duschen", "Spazieren"), texts(PlanSection.Coping))
        plan.move(shower, 99)
        assertEquals(listOf("Tee", "Spazieren", "Duschen"), texts(PlanSection.Coping))
        plan.move(shower, -1)
        assertEquals(listOf("Duschen", "Tee", "Spazieren"), texts(PlanSection.Coping))
        assertEquals(listOf("Lina anrufen"), texts(PlanSection.Helpers))
    }

    @Test
    fun `a section is renamed in the user's words, back to the app's heading when blank, and at most 100 characters`() = runBlocking {
        assertTrue(plan.rename(PlanSection.Professionals, "  Meine Ärztin  "))
        assertEquals("Meine Ärztin", part(PlanSection.Professionals).title)

        assertFalse(plan.rename(PlanSection.Professionals, "a".repeat(101)))
        assertEquals("Meine Ärztin", part(PlanSection.Professionals).title)

        assertTrue(plan.rename(PlanSection.Professionals, "  "))
        assertNull(part(PlanSection.Professionals).title)
    }

    @Test
    fun `a section is hidden and shown again, keeping its entries and its heading`() = runBlocking {
        plan.add(PlanSection.Safety, "Tabletten bei Lina lassen")
        plan.rename(PlanSection.Safety, "Sicherer")

        plan.hide(PlanSection.Safety, hidden = true)
        assertTrue(part(PlanSection.Safety).hidden)
        assertTrue(plan.parts().first().none { it.shown })

        plan.hide(PlanSection.Safety, hidden = false)
        with(part(PlanSection.Safety)) {
            assertFalse(hidden)
            assertEquals("Sicherer", title)
            assertEquals(listOf("Tabletten bei Lina lassen"), entries.map { it.text })
        }
    }

    @Test
    fun `looked at, the plan shows only the sections with entries that are not hidden`() = runBlocking {
        plan.add(PlanSection.WarningSigns, "Ich ziehe mich zurück")
        plan.add(PlanSection.Coping, "Duschen")
        plan.hide(PlanSection.Coping, hidden = true)

        assertEquals(listOf(PlanSection.WarningSigns), plan.parts().first().filter { it.shown }.map { it.section })
    }

    private suspend fun part(section: PlanSection) = plan.parts().first().single { it.section == section }

    private suspend fun texts(section: PlanSection) = part(section).entries.map { it.text }

    private fun saved(saving: Saving<PlanProblem>) = (saving as Saving.Saved).id
}
