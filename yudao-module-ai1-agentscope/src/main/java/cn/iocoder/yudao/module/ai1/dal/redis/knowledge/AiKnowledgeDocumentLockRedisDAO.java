package cn.iocoder.yudao.module.ai1.dal.redis.knowledge;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import jakarta.annotation.Resource;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Repository;

import java.util.function.Supplier;

import static cn.iocoder.yudao.module.ai1.dal.redis.RedisKeyConstants.KNOWLEDGE_DOCUMENT_IMPORT_LOCK;

/**
 * AI 知识库文档的锁 Redis DAO：同一知识库的导入判重与写入串行，避免并发提交绕过 REJECT / SKIP / OVERWRITE
 *
 * 不设置租期，由 Redisson 看门狗续期
 *
 * @author 芋道源码
 */
@Repository
public class AiKnowledgeDocumentLockRedisDAO {

    @Resource
    private RedissonClient redissonClient;

    /**
     * 获取知识库的文档导入锁并执行
     *
     * @param knowledgeId 知识库编号
     * @param supplier    加锁执行的逻辑，需自行保证在锁内完成事务提交
     * @return 执行结果
     */
    public <V> V lockKnowledge(Long knowledgeId, Supplier<V> supplier) {
        RLock lock = redissonClient.getLock(String.format(KNOWLEDGE_DOCUMENT_IMPORT_LOCK,
                TenantContextHolder.getTenantId(), knowledgeId));
        lock.lock();
        try {
            return supplier.get();
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

}
