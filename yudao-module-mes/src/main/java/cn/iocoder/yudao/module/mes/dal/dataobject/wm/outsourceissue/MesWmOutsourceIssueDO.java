package cn.iocoder.yudao.module.mes.dal.dataobject.wm.outsourceissue;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.vendor.MesMdVendorDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmOutsourceIssueStatusEnum;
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
 * MES 外协发料单 DO
 *
 * @author 芋道源码
 */
@TableName("mes_wm_outsource_issue")
@KeySequence("mes_wm_outsource_issue_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MesWmOutsourceIssueDO extends BaseDO {

    /**
     * 发料单 ID
     */
    @TableId
    private Long id;
    /**
     * 发料单编号
     */
    private String code;
    /**
     * 发料单名称
     */
    private String name;
    /**
     * 供应商ID
     *
     * 关联 {@link MesMdVendorDO#getId()}
     */
    private Long vendorId;
    /**
     * 生产工单ID
     *
     * 关联 {@link MesProWorkOrderDO#getId()}
     */
    private Long workOrderId;
    /**
     * 发料日期
     */
    private LocalDateTime issueDate;
    /**
     * 单据状态
     *
     * 字典 {@link DictTypeConstants#MES_WM_OUTSOURCE_ISSUE_STATUS}
     * 枚举 {@link MesWmOutsourceIssueStatusEnum}
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

}
