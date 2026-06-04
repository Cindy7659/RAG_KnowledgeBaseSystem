package com.yeyao.Controller;

import com.yeyao.Entity.Document;
import com.yeyao.Entity.KnowledgeBase;
import com.yeyao.Service.Impl.DocumentIngestionService;
import com.yeyao.Service.Impl.KnowledgeBaseServiceImpl;
import com.yeyao.Service.Impl.MinioService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@RestController
@RequestMapping("/uploadFile")
public class UploadFileController {
    @Autowired
    private MinioService minioService;

    @Autowired
    private DocumentIngestionService documentIngestionService;

    @Autowired
    private KnowledgeBaseServiceImpl knowledgeBaseServiceImpl;

    /**
     * 文件上传接口
     *
     * @param file 上传的文件（PDF / Word / TXT / HTML 等）
     * @param kbId 知识库 ID（用于后续按知识库过滤检索）
     */
    @PostMapping(value = "/upload", consumes = {"multipart/form-data"})
    public ResponseEntity<String> uploadFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam("kbId") String kbId) {
        try {
            // 1. 上传文件到MinIO并保存元数据到数据库
            Document document = minioService.uploadFile(file, kbId);
            // 2. 进行文档解析和向量入库
            int chunkCount = documentIngestionService.ingest(file, kbId, String.valueOf(document.getId()));
            // 3. 更新数据库中的切片数量和状态
            document.setChunkCount(chunkCount);
            document.setStatus("DONE");
            minioService.updateDocument(document);
            // 更新对应知识库中文档数量
            KnowledgeBase knowledgeBase = knowledgeBaseServiceImpl.getById(kbId);
            if (knowledgeBase != null) {
                knowledgeBase.setDocCount(knowledgeBase.getDocCount() + 1);
                knowledgeBaseServiceImpl.updateById(knowledgeBase);
            }
            return ResponseEntity.ok("文件上传成功，对象名称: " + document.getFileUrl()
                    + "，文档ID: " + document.getId()
                    + "，共切分为 " + chunkCount + " 个片段");
        } catch (Exception e) {
            return ResponseEntity.status(500).body("文件上传失败: " + e.getMessage());
        }
    }

    /**
     * 获取文件的临时 URL
     *
     * @param objectName Minio中文件对象的名称
     */
    @GetMapping("/getUrl")
    public ResponseEntity<String> getFileUrl(@RequestParam String objectName) {
        try {
            // 获取文件URL，默认有效期 1天
            String url = minioService.getFileUrl(objectName, 1440);
            return ResponseEntity.ok(url);
        } catch (Exception e) {
            return ResponseEntity.status(500).body("获取文件URL失败: " + e.getMessage());
        }
    }

    /**
     * 删除文件 --- 在这里直接添加事务注解没用，因为Minio不受管理，所以我们手动实现事务管理
     *
     * @param objectName Minio中文件对象的名称
     */
    @DeleteMapping("/delete")
    public ResponseEntity<String> deleteFile(@RequestParam String objectName) {
        try {
            Long docId = minioService.deleteFile(objectName);
            if (docId != null) {
                try {
                    documentIngestionService.deleteByDocId(docId);
                } catch (Exception e) {
                    log.error("[切片删除失败] docId={} 需要人工清理", docId, e);
                    return ResponseEntity.status(500).body(
                            "文档已删除，但切片清理失败，请联系管理员。错误: " + e.getMessage()
                    );
                }
            }
            return ResponseEntity.ok("文件删除成功，文档ID: " + docId);
        } catch (Exception e) {
            log.error("[删除文件失败] objectName={} error={}", objectName, e.getMessage());
            return ResponseEntity.status(500).body("文件删除失败: " + e.getMessage());
        }
    }
}