package com.xingchen.coffeeshop.controller;

import com.xingchen.coffeeshop.common.LoginUser;
import com.xingchen.coffeeshop.common.Result;
import com.xingchen.coffeeshop.service.AuthService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

//    @PostMapping("/login")
//    public Result<LoginUser>
}
