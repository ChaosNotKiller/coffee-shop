package com.xingchen.coffeeshop.service;

import com.xingchen.coffeeshop.common.LoginUser;
import com.xingchen.coffeeshop.common.PasswordUtil;
import com.xingchen.coffeeshop.mapper.UserMapper;
import org.springframework.stereotype.Service;
import com.xingchen.coffeeshop.entity.User;
import com.xingchen.coffeeshop.common.BizException;
import com.xingchen.coffeeshop.dto.RegisterRequest;
import java.time.LocalDateTime;

import java.util.Set;

@Service
public class AuthService {
    private static final Set<String> ROLES = Set.of("CUSTOMER", "ADMIN", "STAFF");
    private final UserMapper userMapper;

    public AuthService(UserMapper userMapper) {
        this.userMapper = userMapper;
    }


    public LoginUser login(String username, String password) {
        //username.trim().isEmpty()判断是否为空白字符串
        if (username == null || username.trim().isEmpty()
                || password == null || password.isEmpty()) {
            throw new BizException("请输入账号和密码");
        }
        User user = userMapper.findByUsername(username.trim());
        if (user == null || !PasswordUtil.matches(password, user.getPassword())) {
            throw new BizException("账号或密码错误");
        }
        return new LoginUser(user.getId(), user.getUsername(), user.getNickname(), user.getPhone(), user.getRole());
    }

    public void register(RegisterRequest req) {
        if (req.getUsername() == null || req.getUsername().trim().length() < 3) {
            throw new BizException("账号至少 3 个字符");
        }
        if (req.getPassword() == null || req.getPassword().length() < 6) {
            throw new BizException("密码至少 6 位");
        }
        if (req.getNickname() == null || req.getNickname().trim().isEmpty()) {
            throw new BizException("请填写昵称");
        }
        String username = req.getUsername().trim();
        if (userMapper.findByUsername(username) != null) {
            throw new BizException("该账号已被注册");
        }
        User user = new User();
        user.setUsername(username);
        user.setPassword(PasswordUtil.encode(req.getPassword()));
        user.setNickname(req.getNickname().trim());
        user.setPhone(req.getPhone());
        user.setRole("CUSTOMER");
        user.setCreatedAt(LocalDateTime.now());
        userMapper.insert(user);
    }



    public void updateProfile(LoginUser loginUser, String nickname, String phone) {
        if (nickname == null || nickname.trim().isEmpty()) {
            throw new BizException("昵称不能为空");
        }
        User user = userMapper.findById(loginUser.getId());
        if (user == null) {
            throw new BizException("用户不存在");
        }
        user.setNickname(nickname.trim());
        user.setPhone(phone);
        userMapper.updateProfile(user);
    }
}
