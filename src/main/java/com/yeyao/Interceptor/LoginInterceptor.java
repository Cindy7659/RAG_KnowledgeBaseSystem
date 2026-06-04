package com.yeyao.Interceptor;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.yeyao.Entity.User;
import com.yeyao.Tools.UserHolder;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Map;
import java.util.concurrent.TimeUnit;

public class LoginInterceptor implements HandlerInterceptor {

    private final StringRedisTemplate stringRedisTemplate;

    public LoginInterceptor(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 1. 获取请求头中的 token
        String token = request.getHeader("authorization");
        // 2. token 非空时，尝试从 Redis 获取用户并刷新有效期
        if (StrUtil.isNotBlank(token)) {
            String userKey = "login:token:" + token;
            Map<Object, Object> userMap = stringRedisTemplate.opsForHash().entries(userKey);
            if (!userMap.isEmpty()) {
                // 转换为 User 并保存到 ThreadLocal
                User user = BeanUtil.fillBeanWithMap(userMap, new User(), false);
                UserHolder.saveUser(user);
                // 刷新 token 有效期（30分钟）
                stringRedisTemplate.expire(userKey, 30, TimeUnit.MINUTES);
            }
        }
        // 3. 判断用户是否已登录（ThreadLocal 中是否存在用户）
        if (UserHolder.getUser() == null) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED); // 401
            return false; // 拦截请求
        }
        return true; // 放行
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, @Nullable Exception ex) throws Exception {
        // 清理 ThreadLocal，避免内存泄漏
        UserHolder.removeUser();
    }
}
