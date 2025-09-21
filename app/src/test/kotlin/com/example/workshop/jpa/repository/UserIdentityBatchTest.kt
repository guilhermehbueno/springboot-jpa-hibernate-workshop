package com.example.workshop.jpa.repository

import com.example.workshop.jpa.model.UserIdentity
import com.example.workshop.jpa.repository.support.BatchCapture
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

class UserIdentityBatchTest @Autowired constructor(
    private val repo: UserIdentityRepo
) : BaseBatchTest() {

    @Test
    fun `IDENTITY disables insert batching`() {
        val users = (1..53).map { i -> UserIdentity(name = "U$i", email = "u$i@example.com") }
        repo.saveAll(users)
        repo.flush()

        // Hibernate must insert row-by-row to get generated keys
        assertTrue(BatchCapture.insertBatches.isEmpty(), "Expected no JDBC insert batching with IDENTITY")
        assertTrue(BatchCapture.multiRowInsertGroups.isEmpty(), "Driver should not rewrite IDENTITY inserts")
    }
}