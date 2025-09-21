package com.example.workshop.jpa.repository


import com.example.workshop.jpa.repository.support.BatchCapture
import com.example.workshop.jpa.repository.support.DsProxyListeners
import org.junit.jupiter.api.BeforeEach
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
abstract class BaseBatchTest {
    companion object {
        @Container
        @JvmStatic
        val postgres = PostgreSQLContainer("postgres:16").apply {
            withDatabaseName("testdb"); withUsername("test"); withPassword("test")
        }

        @JvmStatic
        @DynamicPropertySource
        fun props(reg: DynamicPropertyRegistry) {
            reg.add("spring.datasource.url") { postgres.jdbcUrl + "?reWriteBatchedInserts=true" }
            reg.add("spring.datasource.username", postgres::getUsername)
            reg.add("spring.datasource.password", postgres::getPassword)

            reg.add("spring.jpa.hibernate.ddl-auto") { "create-drop" }
            reg.add("spring.jpa.properties.hibernate.jdbc.batch_size") { "25" }
            reg.add("spring.jpa.properties.hibernate.order_inserts") { "true" }
            reg.add("spring.jpa.properties.hibernate.order_updates") { "true" }
            reg.add("spring.jpa.properties.hibernate.jdbc.batch_versioned_data") { "true" }
            // Optional (SEQUENCE case): pooled optimizer preference
            reg.add("spring.jpa.properties.hibernate.id.optimizer.pooled.preferred") { "pooled-lo" }
        }
    }

    @BeforeEach
    fun resetCapture() = BatchCapture.reset()
}