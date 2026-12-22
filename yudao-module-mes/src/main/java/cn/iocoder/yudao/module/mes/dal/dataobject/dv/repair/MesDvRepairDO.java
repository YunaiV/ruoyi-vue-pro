package cn.iocoder.yudao.module.mes.dal.dataobject.dv.repair;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.dv.machinery.MesDvMachineryDO;
import cn.iocoder.yudao.module.mes.enums.dv.MesDvRepairResultEnum;
import cn.iocoder.yudao.module.mes.enums.dv.MesDvRepairStatusEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import cn.iocoder.yudao.module.mes.enums.DictTypeConstants;

/**
 * MES 维修工单 DO
 *
 * @author 芋道源码
 */
@TableName("mes_dv_repair")
@KeySequence("mes_dv_repair_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MesDvRepairDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 维修工单编码
     */
    private String code;
    /**
     * 维修工单名称
     */
    private String name;
    /**
     * 设备编号
     *
     * 关联 {@link MesDvMachineryDO#getId()}
     */
    private Long machineryId;
    /**
     * 报修日期
     */
    private LocalDateTime requireDate;
    /**
     * 维修完成日期
     */
    private LocalDateTime finishDate;
    /**
     * 验收日期
     */
    private LocalDateTime confirmDate;
    /**
     * 维修结果
     *
     * 字典 {@link DictTypeConstants#MES_DV_REPAIR_RESULT}
     * 枚举 {@link MesDvRepairResultEnum}
     */
    private Integer result;
    /**
     * 维修人用户编号
     *
     * 关联 {@link cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO#getId()}
     */
    private Long acceptedUserId;
    /**
     * 验收人用户编号
     *
     * 关联 {@link cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO#getId()}
     */
    private Long confirmUserId;
    /**
     * 来源单据类型
     */
    private Integer sourceDocType;
    /**
     * 来源单据编号
     */
    private Long sourceDocId;
    /**
     * 来源单据编码
     */
    private String sourceDocCode;
    /**
     * 状态
     *
     * 字典 {@link DictTypeConstants#MES_DV_REPAIR_STATUS}
     * 枚举 {@link MesDvRepairStatusEnum}
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

}
