package com.yeyao.Service.Impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.lang.UUID;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yeyao.Dto.LoginDto;
import com.yeyao.Entity.User;
import com.yeyao.Mapper.UserMapper;
import com.yeyao.Service.LoginService;
import com.yeyao.Tools.PasswordEncoder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
public class LoginServiceImpl extends ServiceImpl<UserMapper, User> implements LoginService {

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Override
    public ResponseEntity<String> login(LoginDto loginDto) {
        // 用户名
        String username = loginDto.getUsername();
        // 根据用户名查询用户，若不存在，自动创建
        User user = lambdaQuery().eq(User::getUsername, username).one();
        if (user == null) {
            return ResponseEntity.status(401).body("该用户不存在!");
        }
        if (!PasswordEncoder.matches(user.getPassword(), loginDto.getPassword())) {
            return ResponseEntity.status(401).body("用户名或密码错误!");
        }
        // 生成一个不带连字符 -的 UUID 字符串作为 token
        String token = UUID.randomUUID().toString(true);
        // 将user对象转为Hash存储到redis中
        Map<String, Object> map = BeanUtil.beanToMap(user, new HashMap<>(),
                CopyOptions.create().setIgnoreNullValue(true)
                        .setFieldValueEditor((fieldName, fieldValue) -> fieldValue.toString()));
        //7.3 存储并设置过期时间    hash的数据结构!!!
        String tokenKey = "login:token:" + token;
        stringRedisTemplate.opsForHash().putAll(tokenKey, map);
        stringRedisTemplate.expire(tokenKey, 30, TimeUnit.MINUTES);
        //8.返回token
        return ResponseEntity.ok(token);
    }

    @Override
    public ResponseEntity<String> logout(String token) {
        if (token == null || token.isBlank()) {
            return ResponseEntity.badRequest().body("Token 不能为空");
        }
        String tokenKey = "login:token:" + token;
        Boolean deleted = stringRedisTemplate.delete(tokenKey);
        if (deleted) {
            return ResponseEntity.ok("退出登录成功");
        } else {
            return ResponseEntity.status(401).body("Token 无效或已过期");
        }
    }
}