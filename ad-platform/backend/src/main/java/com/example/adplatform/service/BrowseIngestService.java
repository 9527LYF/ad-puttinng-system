package com.example.adplatform.service;

import com.example.adplatform.entity.BrowseRequestLog;
import com.example.adplatform.repository.BrowseRequestLogRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

/**
 * 浏览行为写入 + 幂等。requestId 非空时：
 * 唯一请求记录与兴趣权重在同一事务里；重复 requestId 返回 true 且不调用 addTags。
 * requestId 为空时保留旧演示路径（每次调用照旧累加）。
 */
@Service
public class BrowseIngestService {
    private final BrowseRequestLogRepository requestLogRepository;
    private final InterestService interestService;
    private final TransactionTemplate transactionTemplate;

    public BrowseIngestService(BrowseRequestLogRepository requestLogRepository, InterestService interestService,
                               PlatformTransactionManager transactionManager) {
        this.requestLogRepository = requestLogRepository;
        this.interestService = interestService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /** @return true 表示重复 requestId（未累加权重） */
    public boolean ingest(String uid, List<String> tags, String rawRequestId) {
        String requestId = rawRequestId == null ? "" : rawRequestId.trim();
        if (requestId.isEmpty()) {
            interestService.addTags(uid, tags);
            return false;
        }
        try {
            Boolean duplicate = transactionTemplate.execute(status -> {
                if (requestLogRepository.existsByRequestId(requestId)) return true;
                // 先占唯一 requestId；若并发重复/后面失败会整体回滚，权重不会多记也不会漏记
                requestLogRepository.saveAndFlush(new BrowseRequestLog(requestId, uid));
                interestService.addTags(uid, tags);
                return false;
            });
            return Boolean.TRUE.equals(duplicate);
        } catch (DataIntegrityViolationException e) {
            // 并发重复时唯一约束兜底：事务已回滚，识别为重复请求
            if (requestLogRepository.existsByRequestId(requestId)) return true;
            throw e;
        }
    }
}
