package cn.iocoder.yudao.module.exam.dal.dataobject.category;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.exam.enums.category.ExamCategoryTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 考试分类 DO
 *
 * @author 芋道源码
 */
@TableName("exam_category")
@KeySequence("exam_category_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExamCategoryDO extends TenantBaseDO {

    /**
     * 父分类编号 - 根分类
     */
    public static final Long PARENT_ID_ROOT = 0L;

    /**
     * 分类编号
     */
    @TableId
    private Long id;
    /**
     * 父分类编号；{@link #PARENT_ID_ROOT} 表示顶级分类
     *
     * 关联 {@link #id}
     */
    private Long parentId;
    /**
     * 分类类型
     *
     * 枚举 {@link ExamCategoryTypeEnum}
     */
    private Integer type;
    /**
     * 分类名称
     */
    private String name;
    /**
     * 显示顺序
     */
    private Integer sort;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

}
