package com.yeyao.Controller;

import com.yeyao.Entity.ChatMessage;
import com.yeyao.Entity.ChatSession;
import com.yeyao.Entity.User;
import com.yeyao.Service.ChatMessageService;
import com.yeyao.Service.ChatSessionService;
import com.yeyao.Tools.UserHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/chatClient")
public class ChatSessionController {

    private final ChatSessionService sessionService;
    private final ChatMessageService messageService;

    public ChatSessionController(ChatSessionService sessionService, ChatMessageService messageService) {
        this.sessionService = sessionService;
        this.messageService = messageService;
    }

    /**
     * 获取当前用户在某知识库下的会话列表（按更新时间倒序）
     */
    @GetMapping("/sessions")
    public List<ChatSession> listSessions(@RequestParam Long kbId) {
        User user = UserHolder.getUser();
        return sessionService.listByUserAndKb(user.getId(), kbId);
    }

    /**
     * 获取某个会话的全部消息历史（按时间升序）
     */
    @GetMapping("/sessions/{sessionId}/messages")
    public List<ChatMessage> getMessages(@PathVariable Long sessionId) {
        User user = UserHolder.getUser();
        ChatSession session = sessionService.getByIdAndUser(sessionId, user.getId());
        if (session == null) {
            return List.of();
        }
        return messageService.listBySessionId(sessionId);
    }

    /**
     * 删除会话（软删除）
     */
    @DeleteMapping("/sessions/{sessionId}")
    public Map<String, Object> deleteSession(@PathVariable Long sessionId) {
        User user = UserHolder.getUser();
        sessionService.delete(sessionId, user.getId());
        return Map.of("success", true);
    }

    /**
     * 重命名会话
     */
    @PutMapping("/sessions/{sessionId}/title")
    public Map<String, Object> renameSession(@PathVariable Long sessionId, @RequestBody Map<String, String> body) {
        User user = UserHolder.getUser();
        String title = body.get("title");
        sessionService.rename(sessionId, user.getId(), title);
        return Map.of("success", true);
    }
}
