package cn.iocoder.yudao.module.exam.dal.redis.no;

import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.function.Function;

import static cn.iocoder.yudao.module.exam.dal.redis.RedisKeyConstants.CERTIFICATE_NO;

/**
 * 考试序号 Redis DAO
 *
 * @author 芋道源码
 */
@Repository
public class ExamNoRedisDAO {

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

    /**
     * 证书编号冲突后，按库内已使用的最大编号校准序号；只增大，不减小
     *
     * @param prefix 前缀
     * @param maxNoFunction 按编号前缀，查询已使用的最大编号
     */
    public void syncCertificateNo(String prefix, Function<String, String> maxNoFunction) {
        String noPrefix = buildNoPrefix(prefix);
        String key = formatKey(noPrefix);
        long maxNo = NumberUtil.parseLong(StrUtil.removePrefix(maxNoFunction.apply(noPrefix), noPrefix), 0L);
        long currentNo = NumberUtil.parseLong(stringRedisTemplate.opsForValue().get(key), 0L);
        if (maxNo > currentNo) {
            stringRedisTemplate.opsForValue().increment(key, maxNo - currentNo);
            stringRedisTemplate.expire(key, NO_TIMEOUT);
        }
    }

    private static String buildNoPrefix(String prefix) {
        return prefix + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
    }

    private static String formatKey(String noPrefix) {
        return String.format(CERTIFICATE_NO, TenantContextHolder.getRequiredTenantId(), noPrefix);
    }

}
