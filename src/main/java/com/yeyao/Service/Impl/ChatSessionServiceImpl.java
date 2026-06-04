package com.yeyao.Service.Impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yeyao.Entity.ChatSession;
import com.yeyao.Mapper.ChatSessionMapper;
import com.yeyao.Service.ChatSessionService;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ChatSessionServiceImpl extends ServiceImpl<ChatSessionMapper, ChatSession> implements ChatSessionService {

    /**
     * 根据sessionId获取会话
     */
    @Override
    public ChatSession getByIdAndUser(Long sessionId, Long userId) {
        ChatSession session = getById(sessionId);
        if (session != null && session.getDeleted() == 0 && session.getUserId().equals(userId)) {
            return session;
        }
        return null;
    }

    /**
     * 获取或创建会话
     */
    @Override
    public ChatSession getOrCreate(Long userId, Long kbId, Long sessionId, String firstQuestion) {
        // 如果指定了sessionId，则获取该会话
        if (sessionId != null) {
            ChatSession existing = getById(sessionId);
            if (existing != null
                    && existing.getDeleted() == 0
                    && existing.getUserId().equals(userId)
                    && existing.getKbId().equals(kbId)) {
                return existing;
            }
        }
        // 否则自动创建新会话
        ChatSession session = new ChatSession();
        session.setUserId(userId);
        session.setKbId(kbId);
        String title = firstQuestion;
        if (title != null && title.length() > 30) {
            title = title.substring(0, 30);
        }
        session.setTitle(title);
        session.setCreateTime(LocalDateTime.now());
        session.setUpdateTime(LocalDateTime.now());
        session.setDeleted(0);
        // 保存会话到数据库
        save(session);
        return session;
    }

    /**
     * 获取某个知识库下的会话列表（按更新时间倒序）
     */
    @Override
    public List<ChatSession> listByUserAndKb(Long userId, Long kbId) {
        LambdaQueryWrapper<ChatSession> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ChatSession::getUserId, userId)
                .eq(ChatSession::getKbId, kbId)
                .eq(ChatSession::getDeleted, 0)
                .orderByDesc(ChatSession::getUpdateTime);
        return list(wrapper);
    }

    /**
     * 删除会话（软删除）
     */
    @Override
    public void delete(Long sessionId, Long userId) {
        ChatSession session = getById(sessionId);
        if (session != null && session.getDeleted() == 0 && session.getUserId().equals(userId)) {
            session.setDeleted(1);
            session.setUpdateTime(LocalDateTime.now());
            updateById(session);
        }
    }

    /**
     * 更新会话时间
     */
    @Override
    public void updateTime(Long sessionId) {
        ChatSession session = getById(sessionId);
        if (session != null) {
            session.setUpdateTime(LocalDateTime.now());
            updateById(session);
        }
    }

    /**
     * 重命名会话
     */
    @Override
    public void rename(Long sessionId, Long userId, String title) {
        ChatSession session = getById(sessionId);
        if (session != null && session.getDeleted() == 0 && session.getUserId().equals(userId)) {
            session.setTitle(title);
            session.setUpdateTime(LocalDateTime.now());
            updateById(session);
        }
    }
}
