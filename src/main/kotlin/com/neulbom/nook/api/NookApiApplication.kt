package com.neulbom.nook.api

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication

@SpringBootApplication
@ConfigurationPropertiesScan
class NookApiApplication

fun main(args: Array<String>) {
    runApplication<NookApiApplication>(*args)
}
