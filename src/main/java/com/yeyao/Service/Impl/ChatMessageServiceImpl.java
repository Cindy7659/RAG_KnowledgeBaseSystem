package com.yeyao.Service.Impl;

import com.yeyao.Entity.ChatMessage;
import com.yeyao.Mapper.ChatMessageMapper;
import com.yeyao.Service.ChatMessageService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ChatMessageServiceImpl implements ChatMessageService {

    private final ChatMessageMapper messageMapper;

    public ChatMessageServiceImpl(ChatMessageMapper messageMapper) {
        this.messageMapper = messageMapper;
    }

    /**
     * 根据会话ID获取该会话的全部消息
     */
    @Override
    public List<ChatMessage> listBySessionId(Long sessionId) {
        return messageMapper.selectBySessionId(sessionId);
    }

    /**
     * 根据会话ID获取该会话的最新 limit条消息
     */
    @Override
    public List<ChatMessage> listLastNBySessionId(Long sessionId, int limit) {
        return messageMapper.selectLastNBySessionId(sessionId, limit);
    }

    /**
     * 保存消息
     */
    @Override
    public void save(ChatMessage message) {
        messageMapper.insert(message);
    }
}
