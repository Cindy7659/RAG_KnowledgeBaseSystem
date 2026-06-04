package com.yeyao.Service.Impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yeyao.Config.MinioConfig;
import com.yeyao.Entity.Document;
import com.yeyao.Mapper.DocumentMapper;
import com.yeyao.Tools.UserHolder;
import io.minio.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class MinioService {
    @Autowired
    private MinioClient minioClient;

    @Autowired
    private MinioConfig minioConfig;

    @Autowired
    private DocumentMapper documentMapper;

    /**
     * 上传文件到MinIO并保存元数据到数据库
     *
     * @param file 要上传的文件（Spring MultipartFile）
     * @param kbId 知识库 ID（用于后续按知识库过滤检索）
     * @return 插入数据库的Document对象（包含生成的ID）
     */
    public Document uploadFile(MultipartFile file, String kbId) throws Exception {
        // 1. 检查存储桶是否存在，不存在则创建
        if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(minioConfig.getBucketName()).build())) {
            minioClient.makeBucket(MakeBucketArgs.builder().bucket(minioConfig.getBucketName()).build());
        }
        // 2. 生成唯一文件名（避免重名）
        // 原文件名
        String originalFilename = file.getOriginalFilename();
        // 获取文件扩展名
        String fileExtension = null;
        if (originalFilename != null) {
            fileExtension = originalFilename.substring(originalFilename.lastIndexOf("."));
        }
        // 生成随机文件名
        String objectName = UUID.randomUUID() + fileExtension;
        // 3. 先插入数据库记录（状态为PENDING）
        Document document = new Document();
        document.setKbId(Long.parseLong(kbId));
        document.setUserId(UserHolder.getUser().getId());
        document.setFileName(originalFilename);
        document.setFileUrl(objectName);
        document.setFileSize(file.getSize());
        document.setFileType(fileExtension != null ? fileExtension.replace(".", "") : "unknown");
        document.setChunkCount(0);
        document.setStatus("PENDING");
        document.setErrorMsg(null);
        document.setCreateTime(LocalDateTime.now());
        document.setUpdateTime(LocalDateTime.now());
        document.setDeleted(0);
        // 插入数据库
        documentMapper.insert(document);
        // 4. 上传文件到MinIO
        try {
            minioClient.putObject(
                    PutObjectArgs.builder()
                            .bucket(minioConfig.getBucketName())
                            .object(objectName)
                            .stream(file.getInputStream(), file.getSize(), -1L)
                            .contentType(file.getContentType())
                            .build());
            // 5. 更新状态为处理中
            document.setStatus("PROCESSING");
            document.setUpdateTime(LocalDateTime.now());
            documentMapper.updateById(document);
        } catch (Exception e) {
            // 上传失败，更新状态为FAILED
            document.setStatus("FAILED");
            document.setErrorMsg("MinIO上传失败: " + e.getMessage());
            document.setUpdateTime(LocalDateTime.now());
            documentMapper.updateById(document);
            throw e;
        }
        // 6. 返回Document对象，供后续向量入库使用
        return document;
    }

    /**
     * 获取文件临时访问URL
     *
     * @param objectName 文件在MinIO中的唯一标识
     * @param expiry     有效期（单位：分钟）
     * @return 可访问的URL
     */
    public String getFileUrl(String objectName, int expiry) throws Exception {
        //objectName = "随机字符串.txt"
        return minioClient.getPresignedObjectUrl(
                GetPresignedObjectUrlArgs.builder()
                        .method(Http.Method.GET)
                        .bucket(minioConfig.getBucketName())
                        .object(objectName)
                        .expiry(expiry, TimeUnit.MINUTES)
                        .build());
    }

    /**
     * 删除文件（包括MinIO、MySQL文档记录）
     *
     * @param objectName 文件在MinIO中的唯一标识
     * @return 删除的文档ID，如果文档不存在则返回null
     */
    @Transactional(rollbackFor = Exception.class)
    public Long deleteFile(String objectName) throws Exception {
        LambdaQueryWrapper<Document> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Document::getFileUrl, objectName).eq(Document::getDeleted, 0);
        Document document = documentMapper.selectOne(wrapper);
        if (document == null) {
            throw new RuntimeException("文档不存在: " + objectName);
        }
        // 文档ID
        Long docId = document.getId();
        // 删除Minio中的文件
        try {
            minioClient.removeObject(
                    RemoveObjectArgs.builder()
                            .bucket(minioConfig.getBucketName())
                            .object(objectName)
                            .build());
        } catch (Exception e) {
            log.error("[MinIO删除失败] docId={} objectName={} error={}", docId, objectName, e.getMessage());
            throw new RuntimeException("MinIO文件删除失败: " + e.getMessage(), e);
        }
        // 删除MySQL中的文档记录
        document.setDeleted(1);
        updateDocument(document);
        log.info("[MinIO和MySQL文档删除] docId={} objectName={}", docId, objectName);
        return docId;
    }

    /**
     * 更新文档记录
     *
     * @param document 要更新的文档对象
     */
    public void updateDocument(Document document) {
        document.setUpdateTime(LocalDateTime.now());
        documentMapper.updateById(document);
    }
}
