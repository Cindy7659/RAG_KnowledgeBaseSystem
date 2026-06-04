package com.yeyao.Entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("kb_document_chunk")
public class DocumentChunk {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long docId;

    private Long kbId;

    private String springAiDocId;

    private Integer chunkIndex;

    private String chunkContent;

    private LocalDateTime createTime;
}
