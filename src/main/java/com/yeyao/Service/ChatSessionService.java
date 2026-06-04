package com.yeyao.Service;

import com.yeyao.Entity.ChatSession;

import java.util.List;

public interface ChatSessionService {

    /**
     * 获取或创建会话。sessionId 为 null 时自动创建新会话。
     */
    ChatSession getOrCreate(Long userId, Long kbId, Long sessionId, String firstQuestion);

    /**
     * 根据ID获取会话（含用户校验）
     */
    ChatSession getByIdAndUser(Long sessionId, Long userId);

    List<ChatSession> listByUserAndKb(Long userId, Long kbId);

    void delete(Long sessionId, Long userId);

    void updateTime(Long sessionId);

    /**
     * 重命名会话标题
     */
    void rename(Long sessionId, Long userId, String title);
}
