package com.example.configserver;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "encrypt.key=test-dummy-key")
class ConfigServerApplicationTests {

	@Test
	void contextLoads() {
	}

}
