package com.xingchen.coffeeshop.controller;

import com.xingchen.coffeeshop.common.LoginUser;
import com.xingchen.coffeeshop.common.Result;
import com.xingchen.coffeeshop.common.WebConfig;
import com.xingchen.coffeeshop.dto.LoginRequest;
import com.xingchen.coffeeshop.dto.RegisterRequest;
import com.xingchen.coffeeshop.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

//1. 浏览器 POST /api/auth/login  {username,password}
//2. AuthController调用AuthService.login
//3. AuthService调用UserMapper.findByUsername按用户名查User
//4. PasswordUtil.matches比较密码
//5. 成功：构造LoginUser放进Session
//6. 返回{code:0,data:LoginUser}浏览器拿到JSESSIONID Cookie
//7. 之后浏览器自动带 ookie请求/api/auth/me、/api/orders等
//8. AuthInterceptor从Session取LoginUser 取不到401 角色不对403





@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public Result<LoginUser> login(@RequestBody LoginRequest req, HttpServletRequest request) {
        LoginUser user = authService.login(req.getUsername(), req.getPassword());
        //登录成功后把用户放进 session
        request.getSession(true).setAttribute(WebConfig.SESSION_KEY, user);
        return Result.ok(user);
    }

    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return Result.ok();
    }

    @GetMapping("/me")
    public Result<LoginUser> me(HttpServletRequest request) {
        return Result.ok((LoginUser) request.getSession(false).getAttribute(WebConfig.SESSION_KEY));
    }

    @PostMapping("/register")
    public Result<Void> register(@RequestBody RegisterRequest req) {
        authService.register(req);
        return Result.ok();
    }

    @PutMapping("/profile")
    public Result<Void> updateProfile(@RequestBody Map<String, String> body, HttpServletRequest request) {
        LoginUser user = (LoginUser) request.getSession(false).getAttribute(WebConfig.SESSION_KEY);
        authService.updateProfile(user, body.get("nickname"), body.get("phone"));
        user.setNickname(body.get("nickname") == null ? null : body.get("nickname").trim());
        user.setPhone(body.get("phone"));
        return Result.ok();
    }
}
