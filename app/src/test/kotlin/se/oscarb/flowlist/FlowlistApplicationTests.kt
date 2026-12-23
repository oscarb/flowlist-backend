package se.oscarb.flowlist

import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import

@SpringBootTest
@Import(TestcontainersConfiguration::class)
class FlowlistApplicationTests {

	@Test
	fun contextLoads() {
	}

}
