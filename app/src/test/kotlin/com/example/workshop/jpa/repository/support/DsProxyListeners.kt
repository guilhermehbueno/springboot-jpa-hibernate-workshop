package com.example.workshop.jpa.repository.support

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean

@TestConfiguration
open class DsProxyListeners {
    @Bean
    open fun captureBatchListener() = CaptureBatchListener()
}
