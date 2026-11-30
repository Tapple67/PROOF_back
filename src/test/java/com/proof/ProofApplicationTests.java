package com.proof;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "jwt.secret=" + com.proof.support.IntegrationTestSupport.TEST_JWT_SECRET)
class ProofApplicationTests {

	@Test
	void contextLoads() {
	}

}
