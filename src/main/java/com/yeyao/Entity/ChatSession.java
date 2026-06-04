package com.yeyao.Entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("chat_session")
public class ChatSession {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long kbId;

    private String title;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private Integer deleted;
}
