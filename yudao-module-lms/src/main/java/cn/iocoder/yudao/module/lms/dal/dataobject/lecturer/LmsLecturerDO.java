package cn.iocoder.yudao.module.lms.dal.dataobject.lecturer;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * LMS 讲师 DO
 *
 * @author 芋道源码
 */
@TableName("lms_lecturer")
@KeySequence("lms_lecturer_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LmsLecturerDO extends TenantBaseDO {

    /**
     * 讲师编号
     */
    @TableId
    private Long id;
    /**
     * 后台用户编号；为空表示外聘讲师，非空时唯一
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    /**
     * 讲师姓名
     */
    private String name;
    /**
     * 联系电话
     */
    private String mobile;
    /**
     * 职位头衔
     */
    private String position;
    /**
     * 头像 URL
     */
    private String avatar;
    /**
     * 讲师介绍
     */
    private String introduction;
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

}
