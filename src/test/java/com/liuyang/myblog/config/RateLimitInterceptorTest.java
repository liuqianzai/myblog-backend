package com.liuyang.myblog.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

class RateLimitInterceptorTest {

    @Test
    @DisplayName("登录接口超过每分钟 10 次阈值后返回 429")
    void testLoginRateLimitExceeded() throws Exception {
        RateLimitInterceptor interceptor = new RateLimitInterceptor(new ObjectMapper());

        for (int i = 0; i < 10; i++) {
            MockHttpServletRequest req = post("/auth/login", "10.0.0.1");
            MockHttpServletResponse resp = new MockHttpServletResponse();
            assertTrue(interceptor.preHandle(req, resp, new Object()));
        }

        MockHttpServletRequest blockedReq = post("/auth/login", "10.0.0.1");
        MockHttpServletResponse blockedResp = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(blockedReq, blockedResp, new Object()));
        assertEquals(429, blockedResp.getStatus());

        // 不同 IP 互不影响
        MockHttpServletRequest otherIpReq = post("/auth/login", "10.0.0.2");
        assertTrue(interceptor.preHandle(otherIpReq, new MockHttpServletResponse(), new Object()));
    }

    private MockHttpServletRequest post(String path, String ip) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setServletPath(path);
        request.setRemoteAddr(ip);
        return request;
    }
}
