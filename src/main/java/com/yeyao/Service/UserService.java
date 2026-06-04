package com.yeyao.Service;

import com.yeyao.Entity.User;
import org.springframework.http.ResponseEntity;

import java.util.List;

public interface UserService {

    ResponseEntity<List<User>> listAll();

    ResponseEntity<User> getById(Long id);

    ResponseEntity<String> add(User user);

    ResponseEntity<String> update(User user);

    ResponseEntity<String> delete(Long id);
}