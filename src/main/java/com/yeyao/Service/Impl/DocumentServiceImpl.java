package com.yeyao.Service.Impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yeyao.Entity.Document;
import com.yeyao.Mapper.DocumentMapper;
import com.yeyao.Service.DocumentService;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DocumentServiceImpl extends ServiceImpl<DocumentMapper, Document> implements DocumentService {

    /**
     * 根据知识库ID查询文档列表
     *
     * @param kbId 知识库ID
     * @return 文档列表
     */
    @Override
    public ResponseEntity<List<Document>> listById(Long kbId) {
        // 构建查询条件
        LambdaQueryWrapper<Document> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Document::getKbId, kbId).eq(Document::getDeleted, 0);
        // 查询
        List<Document> documents = list(wrapper);
        return ResponseEntity.ok(documents);
    }
}
