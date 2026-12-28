package cn.iocoder.yudao.module.lms.enums.certificate;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Arrays;

/**
 * LMS 证书展示状态枚举，由撤销标记和到期时间推导，不落库
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum LmsCertificateStatusEnum implements ArrayValuable<Integer> {

    VALID(1, "有效"),
    EXPIRING(2, "临期"),
    EXPIRED(3, "已过期"),
    REVOKED(4, "已撤销");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LmsCertificateStatusEnum::getStatus).toArray(Integer[]::new);

    /**
     * 状态
     */
    private final Integer status;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    public static LmsCertificateStatusEnum valueOfStatus(Integer status) {
        return ArrayUtil.firstMatch(item -> item.getStatus().equals(status), values());
    }

    /**
     * 推导证书的展示状态
     *
     * @param revoked      是否已撤销
     * @param expireTime   到期时间，为空表示永久有效
     * @param now          当前时间
     * @param expiringTime 临期的截止时间
     * @return 展示状态
     */
    public static LmsCertificateStatusEnum valueOf(Boolean revoked, LocalDateTime expireTime, LocalDateTime now, LocalDateTime expiringTime) {
        if (Boolean.TRUE.equals(revoked)) {
            return REVOKED;
        }
        if (expireTime == null || expireTime.isAfter(expiringTime)) {
            return VALID;
        }
        return expireTime.isAfter(now) ? EXPIRING : EXPIRED;
    }

}
