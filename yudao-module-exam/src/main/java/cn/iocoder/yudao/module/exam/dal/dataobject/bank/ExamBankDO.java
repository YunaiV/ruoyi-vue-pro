package cn.iocoder.yudao.module.exam.dal.dataobject.bank;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 考试题库 DO
 *
 * @author 芋道源码
 */
@TableName(value = "exam_bank", autoResultMap = true)
@KeySequence("exam_bank_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExamBankDO extends TenantBaseDO {

    /**
     * 题库编号
     */
    @TableId
    private Long id;
    /**
     * 题库分类编号
     *
     * 关联 {@link ExamCategoryDO#getId()}
     */
    private Long categoryId;
    /**
     * 题库名称
     */
    private String name;
    /**
     * 归属部门编号
     *
     * 关联 DeptDO 的 id 字段
     */
    private Long deptId;
    /**
     * 是否开放刷题
     */
    private Boolean practiceEnabled;
    /**
     * 允许刷题的部门编号数组；与 practiceUserIds 都为空时表示全员
     *
     * 关联 DeptDO 的 id 字段
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Long> practiceDeptIds;
    /**
     * 允许刷题的用户编号数组；与 practiceDeptIds 都为空时表示全员
     *
     * 关联 AdminUserDO 的 id 字段
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Long> practiceUserIds;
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
