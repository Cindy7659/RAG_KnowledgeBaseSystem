package com.yeyao.Service;

import com.yeyao.Entity.Document;
import org.springframework.http.ResponseEntity;

import java.util.List;

public interface DocumentService {

    ResponseEntity<List<Document>> listById(Long kbId);

}
