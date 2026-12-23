package com.fincore.gateway.logging;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class TraceIdFilterTest {

    private final TraceIdFilter filter = new TraceIdFilter();

    @Test
    void propagatesGeneratedTraceHeadersToDownstreamRequest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/accounts/1/top-ups");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        HttpServletRequest forwarded = (HttpServletRequest) chain.getRequest();
        assertThat(forwarded).isNotNull();
        String traceId = forwarded.getHeader(TraceContext.TRACE_ID_HEADER);
        String spanId = forwarded.getHeader(TraceContext.SPAN_ID_HEADER);

        assertThat(traceId).isNotBlank().isEqualTo(response.getHeader(TraceContext.TRACE_ID_HEADER));
        assertThat(spanId).isNotBlank().isEqualTo(response.getHeader(TraceContext.SPAN_ID_HEADER));
        assertThat(Collections.list(forwarded.getHeaders(TraceContext.TRACE_ID_HEADER))).containsExactly(traceId);
        assertThat(Collections.list(forwarded.getHeaders(TraceContext.SPAN_ID_HEADER))).containsExactly(spanId);
        assertThat(Collections.list(forwarded.getHeaderNames()))
                .contains(TraceContext.TRACE_ID_HEADER, TraceContext.SPAN_ID_HEADER);
    }

    @Test
    void preservesIncomingTraceHeaders() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/profiles/me");
        request.addHeader(TraceContext.TRACE_ID_HEADER, "incoming-trace-id");
        request.addHeader(TraceContext.SPAN_ID_HEADER, "incoming-span-id");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        HttpServletRequest forwarded = (HttpServletRequest) chain.getRequest();
        assertThat(forwarded).isNotNull();
        assertThat(forwarded.getHeader(TraceContext.TRACE_ID_HEADER)).isEqualTo("incoming-trace-id");
        assertThat(forwarded.getHeader(TraceContext.SPAN_ID_HEADER)).isEqualTo("incoming-span-id");
        assertThat(response.getHeader(TraceContext.TRACE_ID_HEADER)).isEqualTo("incoming-trace-id");
        assertThat(response.getHeader(TraceContext.SPAN_ID_HEADER)).isEqualTo("incoming-span-id");
    }
}
