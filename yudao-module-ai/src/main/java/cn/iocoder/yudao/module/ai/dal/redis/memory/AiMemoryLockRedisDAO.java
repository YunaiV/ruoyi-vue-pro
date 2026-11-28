package cn.iocoder.yudao.module.ai.dal.redis.memory;

import jakarta.annotation.Resource;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Repository;

import java.util.function.Supplier;

import static cn.iocoder.yudao.module.ai.dal.redis.RedisKeyConstants.MEMORY_SNAPSHOT_LOCK;

// TODO DONE @AI：这个锁是否必须？因为 quartz 本身已经自身加锁了。感觉无需额外把？？？（已去掉归档锁；只保留记忆写入锁）
/**
 * AI 长期记忆的锁 Redis DAO
 *
 * 不设置租期，由 Redisson 看门狗续期
 *
 * @author 芋道源码
 */
@Repository
public class AiMemoryLockRedisDAO {

    @Resource
    private RedissonClient redissonClient;

    /**
     * 获取用户在 Agent 下的记忆写入锁并执行：人工编辑、清空与归档写入互斥
     *
     * @param agentId  Agent 编号
     * @param userId   用户编号
     * @param supplier 加锁执行的逻辑
     * @return 执行结果
     */
    public <V> V lockSnapshot(Long agentId, Long userId, Supplier<V> supplier) {
        RLock lock = redissonClient.getLock(formatSnapshotKey(agentId, userId));
        lock.lock();
        try {
            return supplier.get();
        } finally {
            lock.unlock();
        }
    }

    private static String formatSnapshotKey(Long agentId, Long userId) {
        return String.format(MEMORY_SNAPSHOT_LOCK, agentId, userId);
    }

}
