package com.yeyao.Controller;

import com.yeyao.Entity.Document;
import com.yeyao.Service.DocumentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/document")
public class DocumentController {

    @Autowired
    private DocumentService documentService;

    /**
     * 根据知识库ID查询文档列表
     *
     * @param kbId 知识库ID
     * @return 文档列表
     */
    @GetMapping("/list/{kbId}")
    public ResponseEntity<List<Document>> listById(@PathVariable Long kbId) {
        return documentService.listById(kbId);
    }

}
