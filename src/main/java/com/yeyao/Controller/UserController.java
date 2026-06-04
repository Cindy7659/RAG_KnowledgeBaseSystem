package com.yeyao.Controller;

import com.yeyao.Entity.User;
import com.yeyao.Service.UserService;
import com.yeyao.Tools.UserHolder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/user")
public class UserController {

    @Autowired
    private UserService userService;

    /**
     * 查询当前登录用户信息
     */
    @GetMapping("/me")
    public ResponseEntity<User> me() {
        return ResponseEntity.ok(UserHolder.getUser());
    }

    /**
     * 获取所有用户列表
     */
    @GetMapping("/listAll")
    public ResponseEntity<List<User>> listAll() {
        return userService.listAll();
    }

    /**
     * 根据ID获取用户信息
     *
     * @param id 用户ID
     */
    @GetMapping("/{id}")
    public ResponseEntity<User> getById(@PathVariable Long id) {
        return userService.getById(id);
    }

    /**
     * 新增用户
     *
     * @param user 要添加的用户信息
     */
    @PostMapping("/add")
    public ResponseEntity<String> add(@RequestBody User user) {
        return userService.add(user);
    }

    /**
     * 修改用户
     *
     * @param user 要修改的用户信息
     */
    @PutMapping("/update")
    public ResponseEntity<String> update(@RequestBody User user) {
        return userService.update(user);
    }

    /**
     * 删除用户（逻辑删除）
     *
     * @param id 要删除的用户ID
     */
    @DeleteMapping("/delete/{id}")
    public ResponseEntity<String> delete(@PathVariable Long id) {
        return userService.delete(id);
    }
}
