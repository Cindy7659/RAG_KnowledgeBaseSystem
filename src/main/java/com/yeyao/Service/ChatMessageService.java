package com.yeyao.Service;

import com.yeyao.Entity.ChatMessage;

import java.util.List;

public interface ChatMessageService {

    /**
     * 查询会话的全部消息（按时间升序，前端历史展示用）
     */
    List<ChatMessage> listBySessionId(Long sessionId);

    /**
     * 查询会话最后 N 条消息（按时间升序，上下文注入用）
     */
    List<ChatMessage> listLastNBySessionId(Long sessionId, int limit);

    /**
     * 保存消息
     */
    void save(ChatMessage message);
}
