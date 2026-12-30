package cn.iocoder.yudao.module.lms.dal.dataobject.plan;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * LMS 培训计划公告 DO
 *
 * @author 芋道源码
 */
@TableName("lms_plan_notice")
@KeySequence("lms_plan_notice_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LmsPlanNoticeDO extends TenantBaseDO {

    /**
     * 公告编号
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
     * 公告标题
     */
    private String title;
    /**
     * 公告内容
     */
    private String content;
    /**
     * 是否置顶
     */
    private Boolean top;
    /**
     * 是否向在训学员发送站内信
     */
    private Boolean sendNotify;
    /**
     * 站内信发送成功人数
     */
    private Integer notifyCount;
    /**
     * 发布人用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long publisherUserId;

}
