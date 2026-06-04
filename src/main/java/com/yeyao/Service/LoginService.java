package com.yeyao.Service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.yeyao.Dto.LoginDto;
import com.yeyao.Entity.User;
import org.springframework.http.ResponseEntity;

public interface LoginService extends IService<User> {
    ResponseEntity<String> login(LoginDto loginDto);

    ResponseEntity<String> logout(String token);
}
