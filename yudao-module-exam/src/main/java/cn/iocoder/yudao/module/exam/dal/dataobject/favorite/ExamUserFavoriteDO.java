package cn.iocoder.yudao.module.exam.dal.dataobject.favorite;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.enums.favorite.ExamFavoriteBizTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 用户收藏 DO
 *
 * @author 芋道源码
 */
@TableName("exam_user_favorite")
@KeySequence("exam_user_favorite_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExamUserFavoriteDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    /**
     * 业务类型
     *
     * 枚举 {@link ExamFavoriteBizTypeEnum}
     */
    private Integer bizType;
    /**
     * 业务编号
     *
     * 1. {@link ExamFavoriteBizTypeEnum#EXAM} 时，关联 {@link ExamExaminationDO#getId()}
     * 2. {@link ExamFavoriteBizTypeEnum#BANK} 时，关联 {@link ExamBankDO#getId()}
     */
    private Long bizId;

}
