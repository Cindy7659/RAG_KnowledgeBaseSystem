package com.yeyao.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yeyao.Entity.ChatMessage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ChatMessageMapper extends BaseMapper<ChatMessage> {

    /**
     * 根据 sessionId查询最后 limit条消息（用于历史上下文注入）
     *
     * @param sessionId 会话ID
     * @param limit     查询数量
     * @return 消息列表（按时间升序）
     */
    @Select("SELECT * FROM (SELECT * FROM chat_message WHERE session_id = #{sessionId} ORDER BY create_time DESC LIMIT #{limit}) t ORDER BY create_time ASC")
    List<ChatMessage> selectLastNBySessionId(@Param("sessionId") Long sessionId, @Param("limit") int limit);

    /**
     * 根据 sessionId查询所有消息（用于前端加载历史）
     *
     * @param sessionId 会话ID
     * @return 消息列表（按时间升序）
     */
    @Select("SELECT * FROM chat_message WHERE session_id = #{sessionId} ORDER BY create_time ASC")
    List<ChatMessage> selectBySessionId(@Param("sessionId") Long sessionId);
}
