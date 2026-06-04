package com.yeyao.Service.Impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yeyao.Entity.KnowledgeBase;
import com.yeyao.Mapper.KnowledgeBaseMapper;
import com.yeyao.Service.KnowledgeBaseService;
import com.yeyao.Tools.UserHolder;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class KnowledgeBaseServiceImpl extends ServiceImpl<KnowledgeBaseMapper, KnowledgeBase> implements KnowledgeBaseService {

    /**
     * 获取所有知识库
     */
    @Override
    public ResponseEntity<List<KnowledgeBase>> listAll() {
        // 构建查询条件
        LambdaQueryWrapper<KnowledgeBase> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(KnowledgeBase::getDeleted, 0).orderByDesc(KnowledgeBase::getUpdateTime);
        // 知识库列表
        List<KnowledgeBase> knowledgeBases = list(wrapper);
        return ResponseEntity.ok(knowledgeBases);
    }

    /**
     * 新增知识库
     */
    @Override
    public ResponseEntity<String> add(KnowledgeBase knowledgeBase) {
        // 设置默认值
        knowledgeBase.setUserId(UserHolder.getUser().getId());
        knowledgeBase.setCreateTime(LocalDateTime.now());
        knowledgeBase.setUpdateTime(LocalDateTime.now());
        knowledgeBase.setDocCount(0);
        knowledgeBase.setDeleted(0);
        // 保存知识库
        boolean result = save(knowledgeBase);
        if (result) {
            return ResponseEntity.ok("知识库创建成功");
        } else {
            return ResponseEntity.badRequest().body("知识库创建失败");
        }
    }

    /**
     * 修改知识库
     */
    @Override
    public ResponseEntity<String> update(KnowledgeBase knowledgeBase) {
        // 检查知识库是否存在
        KnowledgeBase existingKb = getById(knowledgeBase.getId());
        if (existingKb == null || existingKb.getDeleted() == 1) {
            return ResponseEntity.badRequest().body("知识库不存在");
        }
        // 验证权限（只能修改自己的知识库）
        if (!existingKb.getUserId().equals(UserHolder.getUser().getId())) {
            return ResponseEntity.status(403).body("无权限操作此知识库");
        }
        // 设置更新时间
        knowledgeBase.setUpdateTime(LocalDateTime.now());
        // 更新知识库
        boolean result = updateById(knowledgeBase);
        if (result) {
            return ResponseEntity.ok("知识库更新成功");
        } else {
            return ResponseEntity.badRequest().body("知识库更新失败");
        }
    }

    /**
     * 删除知识库（逻辑删除）
     */
    @Override
    public ResponseEntity<String> delete(Long id) {
        // 检查知识库是否存在
        KnowledgeBase existingKb = getById(id);
        if (existingKb == null || existingKb.getDeleted() == 1) {
            return ResponseEntity.badRequest().body("知识库不存在");
        }
        // 验证权限（只能删除自己的知识库）
        if (!existingKb.getUserId().equals(UserHolder.getUser().getId())) {
            return ResponseEntity.status(403).body("无权限操作此知识库");
        }
        // 逻辑删除
        existingKb.setDeleted(1);
        existingKb.setUpdateTime(LocalDateTime.now());
        // 更新知识库
        boolean result = updateById(existingKb);
        if (result) {
            return ResponseEntity.ok("知识库删除成功");
        } else {
            return ResponseEntity.badRequest().body("知识库删除失败");
        }
    }
}