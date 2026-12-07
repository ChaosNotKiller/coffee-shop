package com.xingchen.coffeeshop.service;

import com.xingchen.coffeeshop.common.LoginUser;
import org.springframework.stereotype.Service;
import com.xingchen.coffeeshop.entity.User;

import java.util.Set;

@Service
public class AuthService {
    private static final Set<String> ROLES = Set.of("CUSTOMER", "ADMIN", "STAFF");





    public LoginUser login(String username, String password){
        if(username == null || password == null){
            throw new RuntimeException("请输入用户名或密码");
        }
        User user = userMapper.findByUsername(username);
        if(user == null || !user.getPassword().equals(password)){
            throw new RuntimeException("用户名或密码错误");
        }
       return new LoginUser(user.getId(), user.getUsername(), user.getNickname(), user.getPhone(), user.getRole());
    }
}
