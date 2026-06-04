package com.yeyao.Controller;

import com.yeyao.Entity.KnowledgeBase;
import com.yeyao.Service.KnowledgeBaseService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;

import java.util.List;

@RestController
@RequestMapping("/knowledgeBase")
public class KnowledgeBaseController {

    @Autowired
    private KnowledgeBaseService knowledgeBaseService;

    /**
     * 获取所有知识库
     */
    @GetMapping("/listAll")
    public ResponseEntity<List<KnowledgeBase>> listAll() {
        return knowledgeBaseService.listAll();
    }

    /**
     * 新增知识库
     *
     * @param knowledgeBase 要添加的知识库对象
     */
    @PostMapping("/add")
    public ResponseEntity<String> add(@RequestBody KnowledgeBase knowledgeBase) {
        return knowledgeBaseService.add(knowledgeBase);
    }

    /**
     * 修改知识库
     *
     * @param knowledgeBase 要修改的知识库对象
     */
    @PutMapping("/update")
    public ResponseEntity<String> update(@RequestBody KnowledgeBase knowledgeBase) {
        return knowledgeBaseService.update(knowledgeBase);
    }

    /**
     * 删除知识库（逻辑删除）
     *
     * @param id 要删除的知识库ID
     */
    @DeleteMapping("/delete/{id}")
    public ResponseEntity<String> delete(@PathVariable Long id) {
        return knowledgeBaseService.delete(id);
    }
}
