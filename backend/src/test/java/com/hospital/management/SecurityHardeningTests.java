package com.hospital.management;

import com.hospital.management.security.AuthRateLimitInterceptor;
import com.hospital.management.security.RequestIdFilter;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class SecurityHardeningTests {

    @Test
    void rateLimiterBlocksBurstPerIpAndIsolatesScopes() throws Exception {
        AuthRateLimitInterceptor limiter = new AuthRateLimitInterceptor(true, 2, 1);

        // Login allows 2 requests then returns 429 with Retry-After
        MockHttpServletRequest loginReq1 = post("/api/auth/login", "203.0.113.10");
        MockHttpServletResponse loginRes1 = new MockHttpServletResponse();
        assertTrue(limiter.preHandle(loginReq1, loginRes1, new Object()));

        MockHttpServletResponse loginRes2 = new MockHttpServletResponse();
        assertTrue(limiter.preHandle(post("/api/auth/login", "203.0.113.10"), loginRes2, new Object()));

        MockHttpServletResponse loginRes3 = new MockHttpServletResponse();
        assertFalse(limiter.preHandle(post("/api/auth/login", "203.0.113.10"), loginRes3, new Object()));
        assertEquals(429, loginRes3.getStatus());
        assertNotNull(loginRes3.getHeader("Retry-After"));
        assertTrue(loginRes3.getContentAsString().contains("Too many requests"));

        // Different IP gets its own fresh bucket
        MockHttpServletResponse otherIpRes = new MockHttpServletResponse();
        assertTrue(limiter.preHandle(post("/api/auth/login", "203.0.113.20"), otherIpRes, new Object()));

        // OTP bucket is separate from login bucket and stricter (1/min)
        MockHttpServletResponse otpRes1 = new MockHttpServletResponse();
        assertTrue(limiter.preHandle(post("/api/auth/otp/send", "203.0.113.10"), otpRes1, new Object()));

        MockHttpServletResponse otpRes2 = new MockHttpServletResponse();
        assertFalse(limiter.preHandle(post("/api/auth/otp/verify", "203.0.113.10"), otpRes2, new Object()));
        assertEquals(429, otpRes2.getStatus());

        // Non-auth path is untouched
        MockHttpServletResponse healthRes = new MockHttpServletResponse();
        assertTrue(limiter.preHandle(post("/api/health", "203.0.113.10"), healthRes, new Object()));
    }

    @Test
    void rateLimiterUsesRealIpOnlyFromLoopbackProxy() throws Exception {
        AuthRateLimitInterceptor limiter = new AuthRateLimitInterceptor(true, 1, 1);

        MockHttpServletRequest proxied1 = post("/api/auth/login", "127.0.0.1");
        proxied1.addHeader("X-Real-IP", "198.51.100.5");
        assertTrue(limiter.preHandle(proxied1, new MockHttpServletResponse(), new Object()));

        MockHttpServletRequest proxied2 = post("/api/auth/login", "127.0.0.1");
        proxied2.addHeader("X-Real-IP", "198.51.100.6");
        assertTrue(limiter.preHandle(proxied2, new MockHttpServletResponse(), new Object()));

        MockHttpServletRequest proxied3 = post("/api/auth/login", "127.0.0.1");
        proxied3.addHeader("X-Real-IP", "198.51.100.5");
        MockHttpServletResponse blocked = new MockHttpServletResponse();
        assertFalse(limiter.preHandle(proxied3, blocked, new Object()));
        assertEquals(429, blocked.getStatus());
    }

    @Test
    void requestIdFilterPropagatesValidAndReplacesInvalidHeader() throws Exception {
        RequestIdFilter filter = new RequestIdFilter();

        MockHttpServletRequest validReq = new MockHttpServletRequest("GET", "/api/health");
        validReq.addHeader(RequestIdFilter.HEADER_NAME, "req-abc_123.test");
        MockHttpServletResponse validRes = new MockHttpServletResponse();
        AtomicReference<String> seenInMdc = new AtomicReference<>();

        filter.doFilter(validReq, validRes, (req, res) -> seenInMdc.set(MDC.get(RequestIdFilter.MDC_KEY)));
        assertEquals("req-abc_123.test", validRes.getHeader(RequestIdFilter.HEADER_NAME));
        assertEquals("req-abc_123.test", seenInMdc.get());
        assertNull(MDC.get(RequestIdFilter.MDC_KEY), "MDC must be cleared after request");

        MockHttpServletRequest badReq = new MockHttpServletRequest("GET", "/api/health");
        badReq.addHeader(RequestIdFilter.HEADER_NAME, "bad\r\ninjected header!");
        MockHttpServletResponse badRes = new MockHttpServletResponse();
        filter.doFilter(badReq, badRes, new MockFilterChain());
        String generated = badRes.getHeader(RequestIdFilter.HEADER_NAME);
        assertNotNull(generated);
        assertNotEquals("bad\r\ninjected header!", generated);
        assertFalse(generated.isBlank());
    }

    private static MockHttpServletRequest post(String uri, String remoteAddr) {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", uri);
        req.setRemoteAddr(remoteAddr);
        return req;
    }
}
