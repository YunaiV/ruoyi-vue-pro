package cn.iocoder.yudao.module.exam.dal.dataobject.paper;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperModeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperStatusEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 考试试卷 DO
 *
 * @author 芋道源码
 */
@TableName(value = "exam_paper", autoResultMap = true)
@KeySequence("exam_paper_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExamPaperDO extends TenantBaseDO {

    /**
     * 分类编号 - 未分类
     */
    public static final Long CATEGORY_ID_NONE = 0L;
    /**
     * 试卷名称的最大长度
     */
    public static final int NAME_MAX_LENGTH = 128;

    /**
     * 试卷编号
     */
    @TableId
    private Long id;
    /**
     * 试卷分类编号；{@link #CATEGORY_ID_NONE} 表示未分类
     *
     * 关联 {@link ExamCategoryDO#getId()}
     */
    private Long categoryId;
    /**
     * 试卷名称
     */
    private String name;
    /**
     * 组卷模式
     *
     * 枚举 {@link ExamPaperModeEnum}
     */
    private Integer mode;
    /**
     * 试卷总分
     */
    private BigDecimal totalScore;
    /**
     * 客观题总分
     */
    private BigDecimal objectiveScore;
    /**
     * 总题数
     */
    private Integer questionCount;
    /**
     * 建议作答时长，单位：分钟
     */
    private Integer suggestMinutes;
    /**
     * 大题列表
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Section> sections;
    /**
     * 试卷状态
     *
     * 枚举 {@link ExamPaperStatusEnum}
     */
    private Integer status;
    /**
     * 发布时间
     */
    private LocalDateTime publishTime;
    /**
     * 备注
     */
    private String remark;

    /**
     * 试卷大题
     */
    @Data
    public static class Section {

        /**
         * 大题标识；试卷内唯一
         */
        private String key;
        /**
         * 大题标题
         */
        private String title;
        /**
         * 出题方式
         *
         * 枚举 {@link ExamPaperModeEnum}
         */
        private Integer mode;
        /**
         * 显示顺序
         */
        private Integer sort;

    }

}
