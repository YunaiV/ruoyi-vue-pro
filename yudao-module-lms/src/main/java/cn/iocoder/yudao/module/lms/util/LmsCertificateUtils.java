package cn.iocoder.yudao.module.lms.util;

import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateDO;
import cn.iocoder.yudao.module.lms.enums.certificate.LmsCertificateStatusEnum;
import lombok.experimental.UtilityClass;

import java.time.LocalDateTime;

/**
 * LMS 证书工具类
 *
 * @author 芋道源码
 */
@UtilityClass
public class LmsCertificateUtils {

    /**
     * 推导证书的展示状态
     *
     * @param certificate 证书
     * @return 展示状态，参见 {@link LmsCertificateStatusEnum} 枚举
     */
    public static Integer getStatus(LmsCertificateDO certificate) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expiringTime = now.plusDays(LmsCertificateDO.EXPIRING_DAYS);
        return LmsCertificateStatusEnum.valueOf(certificate.getRevoked(), certificate.getExpireTime(),
                now, expiringTime).getStatus();
    }

}
