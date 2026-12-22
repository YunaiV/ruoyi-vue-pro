package cn.iocoder.yudao.module.im.dal.dataobject.sensitiveword;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * IM 敏感词 DO
 *
 * @author 芋道源码
 */
@TableName("im_sensitive_word")
@KeySequence("im_sensitive_word_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImSensitiveWordDO extends BaseDO {

    /**
     * 敏感词编号
     */
    @TableId
    private Long id;
    /**
     * 敏感词
     */
    private String word;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}
     */
    private Integer status;

}
