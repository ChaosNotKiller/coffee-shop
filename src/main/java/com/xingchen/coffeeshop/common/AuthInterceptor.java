package com.xingchen.coffeeshop.common;

import com.xingchen.coffeeshop.entity.User;
import com.xingchen.coffeeshop.mapper.UserMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

@Component
public class AuthInterceptor implements HandlerInterceptor {

    private final UserMapper userMapper;

    public AuthInterceptor(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        HttpSession session = request.getSession(false);
        LoginUser user = session == null ? null : (LoginUser) session.getAttribute(WebConfig.SESSION_KEY);

        if (user == null) {
            writeJson(response, 401, "请先登录");
            return false;
        }

        //每次受保护请求都回查数据库，避免账号被删除或角色被修改后旧session
        User dbUser = userMapper.findById(user.getId());
        if (dbUser == null) {
            session.invalidate();
            writeJson(response, 401, "账号不存在或已被删除，请重新登录");
            return false;
        }
        //逻辑删除
        if (!Objects.equals(dbUser.getEnabled(), 1)) {
            session.invalidate();
            writeJson(response, 401, "账号已停用，请联系管理员");
            return false;
        }
        // 即使停用期间没有访问过，重新启用也不能让旧会话恢复。
        if (dbUser.getSessionVersion() != user.getSessionVersion()) {
            session.invalidate();
            writeJson(response, 401, "账号状态已变更，请重新登录");
            return false;
        }
        if (!dbUser.getRole().equals(user.getRole())) {
            session.invalidate();
            writeJson(response, 401, "账号角色已变更，请重新登录");
            return false;
        }

        // 同一浏览器的标签页共享 Cookie。旧页面不能拿新登录人的会话查单或提交。
        String pageUser = request.getHeader("X-Page-User");
        if (pageUser != null && !pageUser.equals(user.getId().toString())) {
            writeJson(response, 401, "其他页面已切换账号，请重新核对当前账号");
            return false;
        }

        String uri = request.getRequestURI();
        if (uri.startsWith("/api/admin/") && !"ADMIN".equals(user.getRole())) {
            writeJson(response, 403, "只有管理员才能操作");
            return false;
        }
        if (uri.startsWith("/api/staff/") && !"STAFF".equals(user.getRole())) {
            writeJson(response, 403, "只有店员才能操作");
            return false;
        }
        if ((uri.equals("/api/orders") || uri.startsWith("/api/orders/"))
                && !"CUSTOMER".equals(user.getRole())) {
            writeJson(response, 403, "只有顾客才能操作");
            return false;
        }
        return true;
    }

    public static void writeJson(HttpServletResponse response, int code, String msg) throws Exception {
        response.setStatus(code);
        response.setContentType("application/json;charset=UTF-8");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"code\":" + code + ",\"msg\":\"" + msg + "\",\"data\":null}");
    }
}
