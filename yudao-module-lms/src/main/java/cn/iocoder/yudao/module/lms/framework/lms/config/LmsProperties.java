package cn.iocoder.yudao.module.lms.framework.lms.config;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;

/**
 * LMS 配置项
 *
 * @author 芋道源码
 */
@ConfigurationProperties(prefix = "yudao.lms")
@Validated
@Data
public class LmsProperties {

    /**
     * 年度目标学分
     */
    @NotNull(message = "年度目标学分不能为空")
    @PositiveOrZero(message = "年度目标学分不能小于 0")
    private BigDecimal annualCreditTarget = BigDecimal.valueOf(40);

}
