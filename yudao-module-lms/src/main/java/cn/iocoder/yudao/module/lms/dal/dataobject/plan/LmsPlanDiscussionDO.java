package cn.iocoder.yudao.module.lms.dal.dataobject.plan;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * LMS 培训计划讨论 DO
 *
 * 主题与回复共用一张表：{@link #parentId} 为 {@link #PARENT_ID_TOPIC} 时为主题，否则为主题下的回复
 *
 * @author 芋道源码
 */
@TableName(value = "lms_plan_discussion", autoResultMap = true)
@KeySequence("lms_plan_discussion_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LmsPlanDiscussionDO extends TenantBaseDO {

    /**
     * 所属主题编号 - 主题
     */
    public static final Long PARENT_ID_TOPIC = 0L;

    /**
     * 讨论编号
     */
    @TableId
    private Long id;
    /**
     * 计划编号
     *
     * 关联 {@link LmsPlanDO#getId()}
     */
    private Long planId;
    /**
     * 所属主题编号；{@link #PARENT_ID_TOPIC} 表示主题
     *
     * 关联 {@link LmsPlanDiscussionDO#getId()}
     */
    private Long parentId;
    /**
     * 发布人用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    /**
     * 主题标题；回复为空
     */
    private String title;
    /**
     * 内容
     */
    private String content;
    /**
     * 提及的用户编号数组
     *
     * 关联 AdminUserDO 的 id 字段
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Long> mentionUserIds;
    /**
     * 未隐藏回复数；仅主题维护
     */
    private Integer replyCount;
    /**
     * 最近回复时间；仅主题维护，发布时取发布时间
     */
    private LocalDateTime lastReplyTime;
    /**
     * 是否置顶；仅主题
     */
    private Boolean top;
    /**
     * 是否隐藏
     */
    private Boolean hidden;

}
