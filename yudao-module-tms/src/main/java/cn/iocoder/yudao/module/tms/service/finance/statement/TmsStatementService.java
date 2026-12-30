package cn.iocoder.yudao.module.tms.service.finance.statement;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementAddAdjustReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementAddFeesReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCandidateFeeReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCandidateFeeRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCandidatePartyReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCandidatePartyRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementItemReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.payment.TmsPaymentItemDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementItemDO;
import jakarta.validation.Valid;

import java.time.YearMonth;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * TMS 对账单 Service 接口
 *
 * @author 芋道源码
 */
public interface TmsStatementService {

    /**
     * 获得待出账的往来方列表
     *
     * @param reqVO 查询条件
     * @return 往来方列表
     */
    List<TmsStatementCandidatePartyRespVO> getCandidatePartyList(@Valid TmsStatementCandidatePartyReqVO reqVO);

    /**
     * 获得往来方待出账的费用列表，回单未核收的标记为不可入账
     *
     * @param reqVO 查询条件
     * @return 费用列表
     */
    List<TmsStatementCandidateFeeRespVO> getCandidateFeeList(@Valid TmsStatementCandidateFeeReqVO reqVO);

    /**
     * 创建草稿对账单
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createStatement(@Valid TmsStatementCreateReqVO createReqVO);

    /**
     * 为草稿对账单追加费用
     *
     * @param reqVO 费用信息
     */
    void addStatementFees(@Valid TmsStatementAddFeesReqVO reqVO);

    /**
     * 从草稿对账单移除费用
     *
     * @param reqVO 明细信息
     */
    void removeStatementFee(@Valid TmsStatementItemReqVO reqVO);

    /**
     * 为草稿对账单新增调差
     *
     * @param reqVO 调差信息
     * @return 明细编号
     */
    Long addStatementAdjust(@Valid TmsStatementAddAdjustReqVO reqVO);

    /**
     * 从草稿对账单删除调差
     *
     * @param reqVO 明细信息
     */
    void deleteStatementAdjust(@Valid TmsStatementItemReqVO reqVO);

    /**
     * 删除草稿对账单，并释放费用
     *
     * @param id 编号
     */
    void deleteStatement(Long id);

    /**
     * 确认对账单，净额为 0 时直接结清；货主的应收对账单，确认后立即对货主可见
     *
     * @param reqVO 确认信息
     * @param userId 确认人
     */
    void confirmStatement(@Valid TmsStatementConfirmReqVO reqVO, Long userId);

    /**
     * 反确认对账单，已有核销时报错；货主不再可见，需要重新确认
     *
     * @param id 编号
     */
    void unconfirmStatement(Long id);

    /**
     * 货主确认对账单
     *
     * @param id 编号
     * @param netAmount 页面所见净额，单位：分
     */
    void confirmStatementByCustomer(Long id, Long netAmount);

    /**
     * 货主对对账单提出异议，已有核销时报错
     *
     * @param id 编号
     * @param netAmount 页面所见净额，单位：分
     * @param reason 异议说明
     */
    void disputeStatementByCustomer(Long id, Long netAmount, String reason);

    /**
     * 核销对账单，按对账单编号升序处理，防止死锁
     *
     * @param items 核销明细
     */
    void settleStatement(List<TmsPaymentItemDO> items);

    /**
     * 回滚对账单的核销
     *
     * @param items 核销明细
     */
    void rollbackSettleStatement(List<TmsPaymentItemDO> items);

    /**
     * 重新计算订单的应收结算状态
     *
     * @param orderIds 订单编号数组
     */
    void refreshOrderSettlementStatus(Collection<Long> orderIds);

    /**
     * 获得对账单
     *
     * @param id 编号
     * @return 对账单
     */
    TmsStatementDO getStatement(Long id);

    /**
     * 获得对账单分页
     *
     * @param pageReqVO 分页查询
     * @return 对账单分页
     */
    PageResult<TmsStatementDO> getStatementPage(TmsStatementPageReqVO pageReqVO);

    /**
     * 获得对账单列表
     *
     * @param ids 编号数组
     * @return 对账单列表
     */
    List<TmsStatementDO> getStatementList(Collection<Long> ids);

    /**
     * 获得对账单 Map
     *
     * @param ids 编号数组
     * @return 对账单 Map，key 为编号
     */
    default Map<Long, TmsStatementDO> getStatementMap(Collection<Long> ids) {
        return convertMap(getStatementList(ids), TmsStatementDO::getId);
    }

    /**
     * 按对账单号模糊查询编号
     *
     * @param no 对账单号
     * @return 对账单编号集合；对账单号为空时返回 null
     */
    Set<Long> getStatementIdsByNo(String no);

    /**
     * 获得对账单明细列表
     *
     * @param statementIds 对账单编号数组
     * @return 明细列表
     */
    List<TmsStatementItemDO> getStatementItemList(Collection<Long> statementIds);

    /**
     * 获得对账单明细分页
     *
     * @param pageParam 分页参数
     * @param statementId 对账单编号
     * @return 明细分页
     */
    PageResult<TmsStatementItemDO> getStatementItemPage(PageParam pageParam, Long statementId);

    /**
     * 获得往来方待核销的对账单列表，不含有异议的对账单
     *
     * @param direction 方向
     * @param partyType 往来方类型
     * @param partyId 往来方编号
     * @return 对账单列表
     */
    List<TmsStatementDO> getUnsettledStatementList(Integer direction, Integer partyType, Long partyId);

    /**
     * 获得货主端的对账单分页，只返回已确认、对货主可见的
     *
     * @param pageParam 分页参数
     * @param customerId 货主编号
     * @param no 对账单号
     * @param month 账期月份
     * @param customerConfirmStatus 确认状态
     * @return 对账单分页
     */
    PageResult<TmsStatementDO> getPortalStatementPage(PageParam pageParam, Long customerId, String no,
                                                      YearMonth month, Integer customerConfirmStatus);

    /**
     * 获得货主已入账但未核销的应收余额
     *
     * @param customerId 货主编号
     * @return 未核销金额，单位：分
     */
    Long getUnpaidReceivableAmountByCustomerId(Long customerId);

}
