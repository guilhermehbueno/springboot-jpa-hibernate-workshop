package com.example.workshop.jpa.repository

import com.example.workshop.jpa.model.UserSequence
import com.example.workshop.jpa.repository.support.BatchCapture
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

class UserSequenceBatchTest @Autowired constructor(
    private val repo: UserSequenceRepo
) : BaseBatchTest() {

    @Test
    fun `SEQUENCE enables batched inserts`() {
        val users = (1..53).map { i -> UserSequence(name = "U$i", email = "u$i@example.com") }
        repo.saveAll(users)
        repo.flush()

        val batches = if (BatchCapture.insertBatches.isNotEmpty())
            BatchCapture.insertBatches
        else
            BatchCapture.multiRowInsertGroups

        assertEquals(listOf(25, 25, 3), batches, "Unexpected insert batching: $batches")
    }
}