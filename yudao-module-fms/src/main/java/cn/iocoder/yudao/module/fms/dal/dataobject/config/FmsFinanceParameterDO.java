package cn.iocoder.yudao.module.fms.dal.dataobject.config;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.fms.enums.ledger.FmsLedgerBalanceModeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * FMS 财务参数 DO
 *
 * @author 芋道源码
 */
@TableName("fms_finance_parameter")
@KeySequence("fms_finance_parameter_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FmsFinanceParameterDO extends BaseDO {

    /**
     * 默认科目层级
     */
    public static final Integer DEFAULT_LEVEL = 4;
    /**
     * 默认科目编码规则，也是科目模板、预置结转科目使用的标准编码规则
     */
    public static final String DEFAULT_SUBJECT_CODE_RULE = "4-2-2-2";
    /**
     * 默认账簿余额方向模式
     */
    public static final Integer DEFAULT_LEDGER_BALANCE_MODE = FmsLedgerBalanceModeEnum.SAME_AS_SUBJECT.getMode();
    /**
     * 默认结账前不要求凭证审核
     */
    public static final Boolean DEFAULT_VOUCHER_REVIEW_REQUIRED = false;
    /**
     * 默认不检查现金及银行存款科目赤字
     */
    public static final Boolean DEFAULT_DEFICIT_CHECK = false;
    /**
     * 默认生成折旧凭证后不锁定以前期间资产卡片
     */
    public static final Boolean DEFAULT_ASSET_PERIOD_LOCKED = false;

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 账套编号
     *
     * 关联 {@link cn.iocoder.yudao.module.fms.dal.dataobject.config.FmsAccountSetDO#getId()}
     */
    private Long accountSetId;
    /**
     * 科目层级
     */
    private Integer level;
    /**
     * 科目编码规则
     */
    private String subjectCodeRule;
    /**
     * 账簿余额方向模式
     *
     * 枚举 {@link FmsLedgerBalanceModeEnum}
     */
    private Integer ledgerBalanceMode;
    /**
     * 是否检查现金及银行存款科目赤字
     */
    private Boolean deficitCheck;
    /**
     * 结账前是否要求凭证审核
     */
    private Boolean voucherReviewRequired;
    /**
     * 生成折旧凭证后是否锁定以前期间资产卡片
     */
    private Boolean assetPeriodLocked;
    /**
     * 纳税人名称
     */
    private String taxpayerName;
    /**
     * 纳税人识别号
     */
    private String taxpayerNumber;

}
