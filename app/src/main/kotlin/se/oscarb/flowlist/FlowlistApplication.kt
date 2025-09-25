package se.oscarb.flowlist

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

@SpringBootApplication
class FlowlistApplication

fun main(args: Array<String>) {
	runApplication<FlowlistApplication>(*args)
}
