package com.xingchen.coffeeshop.service;

import com.xingchen.coffeeshop.common.LoginUser;
import com.xingchen.coffeeshop.common.PasswordUtil;
import com.xingchen.coffeeshop.mapper.UserMapper;
import org.springframework.stereotype.Service;
import com.xingchen.coffeeshop.entity.User;

import java.util.Set;

@Service
public class AuthService {
    private static final Set<String> ROLES = Set.of("CUSTOMER", "ADMIN", "STAFF");
    private final UserMapper userMapper;

    public AuthService(UserMapper userMapper) {
        this.userMapper = userMapper;
    }


    public LoginUser login(String username, String password){
        User user = userMapper.findByUsername(username);
        if(username == null || password == null){
            throw new RuntimeException("请输入用户名或密码");
        }if(user == null || !PasswordUtil.matches(password, user.getPassword())){
            throw new RuntimeException("用户名或密码错误");
        }
       return new LoginUser(user.getId(), user.getUsername(), user.getNickname(), user.getPhone(), user.getRole());
    }

//    public void register(RegisterRequest reg){
//
//    }



    public void updateProfile(LoginUser loginUser, String nickname, String phone){
        User user = userMapper.findById(loginUser.getId());
        if(user == null){
            throw new RuntimeException("用户不存在");
        }
        if (nickname == null || nickname.isBlank()){
            throw new RuntimeException("昵称不能为空");
        }
        user.setNickname(nickname);
        user.setPhone(phone);
        userMapper.updateProfile(user);
    }
}
