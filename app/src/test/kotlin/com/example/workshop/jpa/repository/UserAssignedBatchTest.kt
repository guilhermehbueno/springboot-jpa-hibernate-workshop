package com.example.workshop.jpa.repository

import com.example.workshop.jpa.model.UserAssigned
import com.example.workshop.jpa.repository.support.BatchCapture
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

class UserAssignedBatchTest @Autowired constructor(
    private val repo: UserAssignedRepo
) : BaseBatchTest() {

    @Test
    fun `assigned IDs enable batched inserts`() {
        val users = (1..53).map { i -> UserAssigned(id = i.toLong(), name = "U$i", email = "u$i@example.com") }
        // Optional: users.forEach { it.markNew() }  // default is new=true
        repo.saveAll(users)
        repo.flush()

        val batches = if (BatchCapture.insertBatches.isNotEmpty())
            BatchCapture.insertBatches
        else
            BatchCapture.multiRowInsertGroups

        assertEquals(listOf(25, 25, 3), batches, "Unexpected insert batching: $batches")
    }
}