package com.question.seckillagent.interceptor;

import com.question.seckillagent.context.UserContext;
import com.question.seckillagent.domain.user.UserRole;
import com.question.seckillagent.exception.BusinessException;
import com.question.seckillagent.util.JwtUtil;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@Component
public class JwtInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;

    public JwtInterceptor(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String auth = request.getHeader("Authorization");
        if (auth == null || !auth.startsWith("Bearer ")) {
            throw new BusinessException("请先登录");
        }
        String token = auth.substring(7);
        try {
            Long userId = jwtUtil.getUserId(token);
            UserContext.setUserId(userId);
            String roleValue = jwtUtil.parseToken(token).get("role", String.class);
            UserRole role = UserRole.parse(roleValue);
            UserContext.setRole(role == null ? roleValue : role.name());
            String uri = request.getRequestURI();
            if (uri.startsWith("/ops/") && (role == null || !role.canAdmin())) {
                throw new BusinessException("权限不足");
            }
            if (uri.startsWith("/operator/") && (role == null || !role.canOperate())) {
                throw new BusinessException("权限不足");
            }
            return true;
        } catch (ExpiredJwtException e) {
            throw new BusinessException("登录已过期，请重新登录");
        } catch (JwtException | IllegalArgumentException e) {
            throw new BusinessException("登录已过期，请重新登录");
        }
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        // 必须清！线程池会复用线程，不清会把上一个请求的用户信息漏给下一个请求（串号）
        UserContext.clear();
    }
}
