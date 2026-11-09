package com.team404.passlog

import org.junit.Assert.assertEquals
import org.junit.Test

class ParticipationTest {
    @Test fun unrecordedIsNotAbsent() {
        val row = summarizeParticipation(Member("me", "나"), emptyList(), emptyList(),
            listOf("PRESENT", "LATE", "ABSENT", null, "UNRECORDED"))
        assertEquals(1, row.present)
        assertEquals(1, row.late)
        assertEquals(1, row.absent)
        assertEquals(2, row.unrecorded)
    }

    @Test fun countOnlyMembersOwnWorkAndMaterials() {
        val tasks = listOf(
            StudyTask("1", "w", "완료", "me", "나", 0, true),
            StudyTask("2", "w", "미완료", "me", "나", 0, false),
            StudyTask("3", "w", "타인", "other", "타인", 0, true),
        )
        val materials = listOf(
            MaterialLink("1", "w", 1, "내 자료", "https://example.com", "me"),
            MaterialLink("2", "w", 1, "타인 자료", "https://example.com", "other"),
        )
        val row = summarizeParticipation(Member("me", "나"), tasks, materials, emptyList())
        assertEquals(1, row.done)
        assertEquals(2, row.assigned)
        assertEquals(1, row.materials)
        assertEquals(0, row.unrecorded)
    }
}
