package com.question.seckillagent.interceptor;

import com.question.seckillagent.exception.BusinessException;
import com.question.seckillagent.util.JwtUtil;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtInterceptorRoleTest {

    private final JwtUtil jwtUtil = mock(JwtUtil.class);
    private final JwtInterceptor interceptor = new JwtInterceptor(jwtUtil);

    @Test
    void operatorCanAccessOperatorButNotOps() {
        mockToken("OPERATOR");

        assertTrue(hasAccess("/operator/activities"));
        assertThrows(BusinessException.class, () -> hasAccess("/ops/metrics"));
    }

    @Test
    void adminCanAccessBoth() {
        mockToken("ADMIN");

        assertTrue(hasAccess("/operator/activities"));
        assertTrue(hasAccess("/ops/metrics"));
    }

    @Test
    void userCannotAccessOperatorOrOps() {
        mockToken("USER");

        assertThrows(BusinessException.class, () -> hasAccess("/operator/activities"));
        assertThrows(BusinessException.class, () -> hasAccess("/ops/metrics"));
    }

    private void mockToken(String role) {
        Claims claims = mock(Claims.class);
        when(claims.get("role", String.class)).thenReturn(role);
        when(jwtUtil.getUserId("token")).thenReturn(1L);
        when(jwtUtil.parseToken("token")).thenReturn(claims);
    }

    private boolean hasAccess(String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI(uri);
        request.addHeader("Authorization", "Bearer token");
        try {
            return interceptor.preHandle(request, new MockHttpServletResponse(), new Object());
        } finally {
            com.question.seckillagent.context.UserContext.clear();
        }
    }
}
