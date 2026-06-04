package com.yeyao.Service.Impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yeyao.Entity.User;
import com.yeyao.Mapper.UserMapper;
import com.yeyao.Service.UserService;
import com.yeyao.Tools.PasswordEncoder;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    /**
     * 获取所有用户（排除已删除的）
     */
    @Override
    public ResponseEntity<List<User>> listAll() {
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(User::getDeleted, 0);
        List<User> users = list(wrapper);
        return ResponseEntity.ok(users);
    }

    /**
     * 根据ID获取用户
     */
    @Override
    public ResponseEntity<User> getById(Long id) {
        User user = getOne(new LambdaQueryWrapper<User>()
                .eq(User::getId, id)
                .eq(User::getDeleted, 0));
        if (user == null) {
            return ResponseEntity.badRequest().body(null);
        }
        return ResponseEntity.ok(user);
    }

    /**
     * 新增用户
     */
    @Override
    public ResponseEntity<String> add(User user) {
        // 检查用户名是否已存在
        long count = count(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, user.getUsername())
                .eq(User::getDeleted, 0));
        if (count > 0) {
            return ResponseEntity.badRequest().body("用户名已存在");
        }
        // 加密密码
        user.setPassword(PasswordEncoder.encode(user.getPassword()));
        // 设置默认值
        user.setCreateTime(LocalDateTime.now());
        user.setUpdateTime(LocalDateTime.now());
        user.setDeleted(0);
        // 状态默认为正常状态
        user.setStatus(1);
        boolean result = save(user);
        if (result) {
            return ResponseEntity.ok("用户创建成功");
        } else {
            return ResponseEntity.badRequest().body("用户创建失败");
        }
    }

    /**
     * 修改用户
     */
    @Override
    public ResponseEntity<String> update(User user) {
        // 检查用户是否存在
        User existingUser = getOne(new LambdaQueryWrapper<User>()
                .eq(User::getId, user.getId())
                .eq(User::getDeleted, 0));
        if (existingUser == null) {
            return ResponseEntity.badRequest().body("用户不存在");
        }
        // 检查新用户名是否已被使用
        if (user.getUsername() != null) {
            long count = count(new LambdaQueryWrapper<User>()
                    .eq(User::getUsername, user.getUsername())
                    .ne(User::getId, user.getId())
                    .eq(User::getDeleted, 0));
            if (count > 0) {
                return ResponseEntity.badRequest().body("用户名已存在");
            }
        }
        // 如果更新了密码，则加密
        if (user.getPassword() != null && !user.getPassword().isBlank()) {
            user.setPassword(PasswordEncoder.encode(user.getPassword()));
        }
        // 设置更新时间
        user.setUpdateTime(LocalDateTime.now());
        boolean result = updateById(user);
        if (result) {
            return ResponseEntity.ok("用户更新成功");
        } else {
            return ResponseEntity.badRequest().body("用户更新失败");
        }
    }

    /**
     * 删除用户（逻辑删除）
     */
    @Override
    public ResponseEntity<String> delete(Long id) {
        // 检查用户是否存在
        User existingUser = getOne(new LambdaQueryWrapper<User>()
                .eq(User::getId, id)
                .eq(User::getDeleted, 0));
        if (existingUser == null) {
            return ResponseEntity.badRequest().body("用户不存在");
        }
        // 逻辑删除
        existingUser.setDeleted(1);
        existingUser.setUpdateTime(LocalDateTime.now());
        boolean result = updateById(existingUser);
        if (result) {
            return ResponseEntity.ok("用户删除成功");
        } else {
            return ResponseEntity.badRequest().body("用户删除失败");
        }
    }
}
