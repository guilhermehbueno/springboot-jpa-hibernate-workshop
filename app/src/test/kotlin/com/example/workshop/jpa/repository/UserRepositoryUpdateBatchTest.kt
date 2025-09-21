package com.example.workshop.jpa.repository

import com.example.workshop.jpa.model.User
import com.example.workshop.jpa.repository.support.BatchCapture
import com.example.workshop.jpa.repository.support.DsProxyListeners
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.context.annotation.Import
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers

@DataJpaTest(properties = ["spring.test.database.replace=NONE"])
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(DsProxyListeners::class)
open class UserRepositoryUpdateBatchTest(@Autowired val repo: UserRepository) {

    companion object {
        @Container
        val postgres = PostgreSQLContainer("postgres:16").apply {
            withDatabaseName("testdb"); withUsername("test"); withPassword("test")
        }
        @JvmStatic
        @DynamicPropertySource
        fun props(reg: DynamicPropertyRegistry) {
            val base = postgres.jdbcUrl              // e.g. jdbc:postgresql://.../testdb
            val sep = if (base.contains("?")) "&" else "?"
            val logFile = java.nio.file.Paths.get("build/pgjdbc.log").toAbsolutePath()

            reg.add("spring.datasource.url") {
                "$base${sep}reWriteBatchedInserts=true&loggerLevel=TRACE&loggerFile=$logFile"
            }

            reg.add("spring.datasource.username", postgres::getUsername)
            reg.add("spring.datasource.password", postgres::getPassword)
            reg.add("spring.jpa.hibernate.ddl-auto") { "create-drop" }
            reg.add("spring.jpa.properties.hibernate.jdbc.batch_size") { "25" }
            reg.add("spring.jpa.properties.hibernate.order_inserts") { "true" }
            reg.add("spring.jpa.properties.hibernate.order_updates") { "true" }
        }
    }

    @BeforeEach
    fun reset() = BatchCapture.reset()

    @Test
    fun `should batch updates with size 25`() {
        // seed 53 rows
        val users = (1..53).map { i -> User(name = "U$i", email = "u$i@example.com") }
        repo.saveAll(users)
        repo.flush()

        // mutate all rows (same columns changed -> same SQL shape)
        val toUpdate = repo.findAll()
        toUpdate.forEach { it.name = it.name + "x" }

        // clear previous insert captures
        BatchCapture.reset()

        // dirty checking will issue UPDATEs on flush
        repo.flush()

        // Expect JDBC executeBatch chunks: 25, 25, 3
        assertEquals(listOf(25, 25, 3), BatchCapture.updateBatches, "Unexpected update batching: ${BatchCapture.updateBatches}")
    }
}
