package cn.iocoder.yudao.module.exam.dal.redis.no;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import static cn.iocoder.yudao.module.exam.dal.redis.RedisKeyConstants.CERTIFICATE_NO;

/**
 * 考试序号 Redis DAO
 *
 * @author 芋道源码
 */
@Repository
public class ExamNoRedisDAO {

    /**
     * 序号的过期时间；序号按天自增，保留 2 天即可覆盖跨零点的并发生成
     */
    private static final Duration NO_TIMEOUT = Duration.ofDays(2);

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 生成证书编号，格式为：前缀 + yyyyMMdd + 6 位自增
     *
     * @param prefix 前缀
     * @return 证书编号
     */
    public String generateCertificateNo(String prefix) {
        String noPrefix = buildNoPrefix(prefix);
        String key = formatKey(noPrefix);
        Long no = stringRedisTemplate.opsForValue().increment(key);
        stringRedisTemplate.expire(key, NO_TIMEOUT);
        return noPrefix + String.format("%06d", no);
    }

    private static String buildNoPrefix(String prefix) {
        return prefix + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
    }

    private static String formatKey(String noPrefix) {
        return String.format(CERTIFICATE_NO, TenantContextHolder.getRequiredTenantId(), noPrefix);
    }

}
