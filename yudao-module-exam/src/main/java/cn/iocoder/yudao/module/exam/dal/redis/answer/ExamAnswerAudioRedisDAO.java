package cn.iocoder.yudao.module.exam.dal.redis.answer;

import jakarta.annotation.Resource;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.module.exam.dal.redis.RedisKeyConstants.ANSWER_AUDIO_PLAY;

/**
 * 考场听力音频播放次数 Redis DAO
 *
 * @author 芋道源码
 */
@Repository
public class ExamAnswerAudioRedisDAO {

    /**
     * 播放次数的过期时间；每次播放时续期，覆盖单场考试的作答时长
     */
    private static final Duration PLAY_COUNT_TIMEOUT = Duration.ofDays(7);

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 获得答卷中各试题的已播放次数
     *
     * @param answerId 答卷编号
     * @return 答卷试题编号与已播放次数的映射；没有播放过的试题不包含在内
     */
    public Map<Long, Integer> getPlayCountMap(Long answerId) {
        HashOperations<String, String, String> hashOperations = stringRedisTemplate.opsForHash();
        Map<String, String> entries = hashOperations.entries(formatKey(answerId));
        return convertMap(entries.entrySet(), entry -> Long.valueOf(entry.getKey()),
                entry -> Integer.valueOf(entry.getValue()));
    }

    /**
     * 获得单个试题的已播放次数
     *
     * @param answerId 答卷编号
     * @param questionId 答卷试题编号
     * @return 已播放次数；没有播放过时返回 0
     */
    public int getPlayCount(Long answerId, Long questionId) {
        HashOperations<String, String, String> hashOperations = stringRedisTemplate.opsForHash();
        String playCount = hashOperations.get(formatKey(answerId), questionId.toString());
        return playCount != null ? Integer.parseInt(playCount) : 0;
    }

    /**
     * 增加单个试题的已播放次数；先自增再比较上限，并发播放时也不会超限
     *
     * @param answerId 答卷编号
     * @param questionId 答卷试题编号
     * @param limit 播放上限；为空或小于等于 0 表示不限制，只记录次数
     * @return 增加后的已播放次数；超过上限时不增加，返回 -1
     */
    public int incrementPlayCount(Long answerId, Long questionId, Integer limit) {
        String key = formatKey(answerId);
        String field = questionId.toString();
        // 1. 自增并续期
        int playCount = stringRedisTemplate.opsForHash().increment(key, field, 1).intValue();
        stringRedisTemplate.expire(key, PLAY_COUNT_TIMEOUT);
        // 2. 超过上限，回滚本次自增
        if (limit != null && limit > 0 && playCount > limit) {
            stringRedisTemplate.opsForHash().increment(key, field, -1);
            return -1;
        }
        return playCount;
    }

    private static String formatKey(Long answerId) {
        return String.format(ANSWER_AUDIO_PLAY, answerId);
    }

}
