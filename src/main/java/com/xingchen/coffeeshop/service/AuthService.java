package com.xingchen.coffeeshop.service;

import com.xingchen.coffeeshop.common.LoginUser;
import com.xingchen.coffeeshop.common.PasswordUtil;
import com.xingchen.coffeeshop.mapper.UserMapper;
import org.springframework.stereotype.Service;
import org.springframework.dao.DataIntegrityViolationException;
import com.xingchen.coffeeshop.entity.User;
import com.xingchen.coffeeshop.common.BizException;
import com.xingchen.coffeeshop.dto.RegisterRequest;
import java.time.LocalDateTime;
import com.xingchen.coffeeshop.common.PageResult;
import java.util.List;
import java.util.Set;

@Service
public class AuthService {
    private static final Set<String> ROLES = Set.of("CUSTOMER", "ADMIN", "STAFF");
    private final UserMapper userMapper;

    public AuthService(UserMapper userMapper) {
        this.userMapper = userMapper;
    }


    public LoginUser login(String username, String password) {
        //判断是否为空白字符串
        if (username == null || username.trim().isEmpty()
                || password == null || password.isEmpty()) {
            throw new BizException("请输入账号和密码");
        }
        User user = userMapper.findByUsername(username.trim());
        if (user == null || !PasswordUtil.matches(password, user.getPassword())) {
            throw new BizException("账号或密码错误");
        }
        //逻辑删除
        if (user.getEnabled() == null || user.getEnabled() != 1) {
            throw new BizException("账号已停用，请联系管理员");
        }
        LoginUser loginUser = new LoginUser(user.getId(), user.getUsername(), user.getNickname(),
                user.getPhone(), user.getRole());
        loginUser.setSessionVersion(user.getSessionVersion());
        return loginUser;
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
        checkLengths(req.getUsername(), req.getNickname(), req.getPhone());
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
        user.setEnabled(1);
        user.setSessionVersion(0);
        user.setCreatedAt(LocalDateTime.now());
        userMapper.insert(user);
    }




    public void updateProfile(LoginUser loginUser, String nickname, String phone) {
        if (nickname == null || nickname.trim().isEmpty()) {
            throw new BizException("昵称不能为空");
        }
        checkLengths(loginUser.getUsername(), nickname, phone);
        User user = userMapper.findById(loginUser.getId());
        if (user == null) {
            throw new BizException("用户不存在");
        }
        user.setNickname(nickname.trim());
        user.setPhone(phone);
        userMapper.updateProfile(user);
    }


    public PageResult<User> pageUsers(String keyword, String role, int page, int size) {
        int offset = PageResult.offset(page, size);
        List<User> list = userMapper.page(keyword, role, offset, size);
        long total = userMapper.count(keyword, role);
        return PageResult.of(total, list);
    }

    public void createStaff(User form) {
        checkAccountForm(form, true);
        if (userMapper.findByUsername(form.getUsername().trim()) != null) {
            throw new BizException("该账号已存在");
        }
        form.setUsername(form.getUsername().trim());
        form.setPassword(PasswordUtil.encode(form.getPassword()));
        form.setEnabled(1);
        form.setSessionVersion(0);
        form.setCreatedAt(LocalDateTime.now());
        userMapper.insert(form);
    }

    public void updateStaff(User form, Long currentUserId) {
        checkManagedUser(form.getId(), currentUserId);
        checkAccountForm(form, false);
        form.setNickname(form.getNickname().trim());
        userMapper.updateByAdmin(form);
    }

    public void resetPassword(Long id, String password, Long currentUserId) {
        checkManagedUser(id, currentUserId);
        if (isBlank(password) || password.length() < 6) {
            throw new BizException("密码至少 6 位");
        }
        userMapper.updatePassword(id, PasswordUtil.encode(password));
    }

    public void changeEnabled(Long id, Integer enabled, Long currentUserId) {
        checkManagedUser(id, currentUserId);
        if (enabled == null || (enabled != 0 && enabled != 1)) {
            throw new BizException("账号状态只能是 0（停用）或 1（启用）");
        }
        userMapper.updateEnabled(id, enabled);
    }

    public String deleteOrDisable(Long id, Long currentUserId) {
        checkManagedUser(id, currentUserId);
        if (userMapper.countOrders(id) > 0) {
            userMapper.updateEnabled(id, 0);
            return "该账号已有订单，已停用并保留历史订单";
        }
        try {
            if (userMapper.deleteById(id) == 0) {
                throw new BizException("账号不存在或已被删除");
            }
            return "账号已删除";
            // 有订单的话 外键会阻止删除 改为停用
        } catch (DataIntegrityViolationException e) {
            userMapper.updateEnabled(id, 0);
            return "该账号已有订单，已停用并保留历史订单";
        }
    }

    private void checkManagedUser(Long id, Long currentUserId) {
        if (id == null) {
            throw new BizException("缺少用户 id");
        }
        if (id.equals(currentUserId)) {
            throw new BizException("不能操作当前登录的账号");
        }
        User user = userMapper.findById(id);
        if (user == null) {
            throw new BizException("用户不存在");
        }
    }

    private void checkLengths(String username, String nickname, String phone) {
        if (username.trim().length() > 50 || nickname.trim().length() > 50) {
            throw new BizException("账号和昵称最多 50 字");
        }
        if (phone != null && phone.length() > 20) {
            throw new BizException("手机号最多 20 个字符");
        }
    }

    private void checkAccountForm(User form, boolean needPassword) {
        if (isBlank(form.getUsername())) {
            throw new BizException("请填写账号");
        }
        if (needPassword && (isBlank(form.getPassword()) || form.getPassword().length() < 6)) {
            throw new BizException("密码至少 6 位");
        }
        if (isBlank(form.getNickname())) {
            throw new BizException("请填写昵称");
        }
        checkLengths(form.getUsername(), form.getNickname(), form.getPhone());
        if (form.getRole() == null || !ROLES.contains(form.getRole())) {
            throw new BizException("角色不合法");
        }
        form.setUsername(form.getUsername().trim());
    }

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

}
