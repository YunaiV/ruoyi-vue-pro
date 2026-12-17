package cn.iocoder.yudao.module.ai1.dal.redis.session;

import jakarta.annotation.Resource;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Repository;

import java.util.function.Supplier;

import static cn.iocoder.yudao.module.ai1.dal.redis.RedisKeyConstants.SESSION_WORKSPACE_INITIALIZE_LOCK;

/**
 * AI 会话工作空间的锁 Redis DAO：会话还没有使用过沙箱时，同一会话的多个上传串行分配沙箱实例
 *
 * 不设置租期，由 Redisson 看门狗续期；不限制等待时间，等待期间可被中断
 *
 * @author 芋道源码
 */
@Repository
public class AiSessionWorkspaceLockRedisDAO {

    @Resource
    private RedissonClient redissonClient;

    /**
     * 获取会话工作空间的初始化锁并执行
     *
     * @param sessionId 会话编号
     * @param supplier  加锁执行的逻辑
     * @return 执行结果
     * @throws InterruptedException 等待锁时被中断，此时没有取得锁、也没有执行
     */
    public <V> V lockSession(Long sessionId, Supplier<V> supplier) throws InterruptedException {
        RLock lock = redissonClient.getLock(String.format(SESSION_WORKSPACE_INITIALIZE_LOCK, sessionId));
        lock.lockInterruptibly();
        try {
            return supplier.get();
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

}
