package cn.iocoder.yudao.module.lms.service.plan.bo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 签到口令 Response BO
 *
 * @author 芋道源码
 */
@Data
@AllArgsConstructor
public class LmsSignTokenRespBO {

    /**
     * 6 位数字口令
     */
    private String code;
    /**
     * 过期时间
     */
    private LocalDateTime expireTime;

}
