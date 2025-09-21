package com.example.workshop.jpa.repository

import com.example.workshop.jpa.model.User
import com.example.workshop.jpa.repository.support.BatchCapture
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers


@DataJpaTest
@Testcontainers
open class UserRepositoryTest(
    @Autowired val repo: UserRepository
) {

    companion object {
        @Container
        val postgres = PostgreSQLContainer("postgres:16").apply {
            withDatabaseName("testdb")
            withUsername("test")
            withPassword("test")
        }

        @JvmStatic
        @DynamicPropertySource
        fun props(reg: DynamicPropertyRegistry) {
            reg.add("spring.datasource.url", postgres::getJdbcUrl)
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
    fun `should save and find user`() {
        val user = repo.save(User(name = "Test User", email = "test@example.com"))
        val found = repo.findByEmail("test@example.com")
        assertEquals(user.id, found?.id)
    }
}