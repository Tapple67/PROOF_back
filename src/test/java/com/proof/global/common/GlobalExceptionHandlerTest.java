package com.proof.global.common;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;

class GlobalExceptionHandlerTest {

	@RestController
	static class StreamController {
		@GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
		public String stream() throws AsyncRequestNotUsableException {
			throw new AsyncRequestNotUsableException("연결 끊김");
		}
	}

	@Test
	void 화면을_닫아_끊긴_연결에는_오류_응답을_쓰지_않는다() throws Exception {
		MockMvcBuilders.standaloneSetup(new StreamController())
				.setControllerAdvice(new GlobalExceptionHandler())
				.build()
				.perform(get("/stream"))
				.andExpect(status().isOk())
				.andExpect(content().string(""));
	}
}
