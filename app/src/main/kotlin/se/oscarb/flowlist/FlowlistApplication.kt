package se.oscarb.flowlist

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

@SpringBootApplication
@EnableScheduling
class FlowlistApplication

fun main(args: Array<String>) {
	runApplication<FlowlistApplication>(*args)
}
