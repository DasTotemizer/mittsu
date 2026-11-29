package app.mittsu.settings

import app.mittsu.domain.model.SrsGroup
import app.mittsu.domain.model.SubjectType
import app.mittsu.quiz.PracticeFilters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PracticeFiltersStoreTest {
    @Test fun roundTrips() {
        val f = PracticeFilters(minLevel = 3, maxLevel = 9, types = setOf(SubjectType.KANJI), srsGroups = setOf(SrsGroup.APPRENTICE), weakOnly = true, size = 50)
        assertEquals(f, PracticeFiltersStore.decode(PracticeFiltersStore.encode(f)))
    }

    @Test fun repairsBadOrOldValues() {
        val repaired = PracticeFiltersStore.decode("""{"minLevel":70,"maxLevel":2,"types":["NOPE"],"srsGroups":[],"weakOnly":false,"size":7,"extra":1}""")!!
        assertEquals(60, repaired.minLevel)
        assertEquals(60, repaired.maxLevel)
        assertEquals(SubjectType.entries.toSet(), repaired.types)
        assertEquals(SrsGroup.entries.toSet(), repaired.srsGroups)
        assertEquals(PracticeFilters().size, repaired.size)
        assertNull(PracticeFiltersStore.decode("garbage"))
    }
}
