package cn.iocoder.yudao.module.tms.service.finance.payment;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo.TmsPaymentCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo.TmsPaymentPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo.TmsPaymentVoidReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.payment.TmsPaymentDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.payment.TmsPaymentItemDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementDO;
import cn.iocoder.yudao.module.tms.dal.mysql.finance.payment.TmsPaymentItemMapper;
import cn.iocoder.yudao.module.tms.dal.mysql.finance.payment.TmsPaymentMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsCustomerConfirmStatusEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsPaymentStatusEnum;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;

/**
 * TMS 收付款 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TmsPaymentServiceImpl implements TmsPaymentService {

    @Resource
    private TmsPaymentMapper paymentMapper;
    @Resource
    private TmsPaymentItemMapper paymentItemMapper;

    @Resource
    private TmsNoRedisDAO noRedisDAO;

    @Resource
    private TmsStatementService statementService;
    @Resource
    private TmsFeeService feeService;

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long createPayment(TmsPaymentCreateReqVO createReqVO) {
        // 1.1 校验收付时间
        if (createReqVO.getPaymentTime().isAfter(LocalDateTime.now().plusMinutes(5))) {
            throw exception(PAYMENT_TIME_INVALID);
        }
        // 1.2 校验对账单
        validatePaymentStatements(createReqVO);
        // 1.3 校验往来方
        String partyName = feeService.getPartyName(createReqVO.getPartyType(), createReqVO.getPartyId());
        // 1.4 生成单号，并校验唯一
        String no = noRedisDAO.generate(TmsNoRedisDAO.PAYMENT_NO_PREFIX);
        validatePaymentNoUnique(null, no);

        // 2.1 插入收付款单
        TmsPaymentDO payment = BeanUtils.toBean(createReqVO, TmsPaymentDO.class).setNo(no).setPartyName(partyName)
                .setStatus(TmsPaymentStatusEnum.SETTLED.getStatus());
        paymentMapper.insert(payment);
        // 2.2 插入核销明细
        List<TmsPaymentItemDO> items = BeanUtils.toBean(createReqVO.getItems(), TmsPaymentItemDO.class,
                item -> item.setPaymentId(payment.getId()));
        paymentItemMapper.insertBatch(items);

        // 3. 核销对账单
        statementService.settleStatement(items);
        return payment.getId();
    }

    @VisibleForTesting
    void validatePaymentNoUnique(Long id, String no) {
        TmsPaymentDO payment = paymentMapper.selectByNo(no);
        if (payment != null && ObjUtil.notEqual(payment.getId(), id)) {
            throw exception(PAYMENT_NO_DUPLICATE, no);
        }
    }

    /**
     * 校验对账单的方向、往来方一致；状态、余额在核销时原子校验
     *
     * @param createReqVO 创建信息
     */
    @VisibleForTesting
    void validatePaymentStatements(TmsPaymentCreateReqVO createReqVO) {
        Set<Long> statementIds = convertSet(createReqVO.getItems(), TmsPaymentCreateReqVO.Item::getStatementId);
        Map<Long, TmsStatementDO> statementMap = statementService.getStatementMap(statementIds);
        for (Long statementId : statementIds) {
            TmsStatementDO statement = statementMap.get(statementId);
            if (statement == null) {
                throw exception(STATEMENT_NOT_EXISTS);
            }
            if (ObjUtil.notEqual(statement.getDirection(), createReqVO.getDirection())
                    || ObjUtil.notEqual(statement.getPartyType(), createReqVO.getPartyType())
                    || ObjUtil.notEqual(statement.getPartyId(), createReqVO.getPartyId())) {
                throw exception(PAYMENT_STATEMENT_MISMATCH, statement.getNo());
            }
            if (TmsCustomerConfirmStatusEnum.DISPUTED.getStatus().equals(statement.getCustomerConfirmStatus())) {
                throw exception(STATEMENT_CUSTOMER_DISPUTED);
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void voidPayment(TmsPaymentVoidReqVO reqVO, Long userId) {
        // 1. 校验存在
        validatePaymentExists(reqVO.getId());

        // 2. 更新收付款单为已作废；按状态条件更新，防止并发作废
        TmsPaymentDO updateObj = new TmsPaymentDO().setStatus(TmsPaymentStatusEnum.VOIDED.getStatus())
                .setVoidUserId(userId).setVoidTime(LocalDateTime.now()).setVoidReason(reqVO.getVoidReason());
        int updateCount = paymentMapper.updateByIdAndStatus(reqVO.getId(), TmsPaymentStatusEnum.SETTLED.getStatus(),
                updateObj);
        if (updateCount == 0) {
            throw exception(PAYMENT_VOIDED);
        }

        // 3. 回滚核销
        List<TmsPaymentItemDO> items = getPaymentItemList(reqVO.getId());
        statementService.rollbackSettleStatement(items);
    }

    @VisibleForTesting
    void validatePaymentExists(Long id) {
        if (paymentMapper.selectById(id) == null) {
            throw exception(PAYMENT_NOT_EXISTS);
        }
    }

    @Override
    public TmsPaymentDO getPayment(Long id) {
        return paymentMapper.selectById(id);
    }

    @Override
    public PageResult<TmsPaymentDO> getPaymentPage(TmsPaymentPageReqVO pageReqVO) {
        // 按对账单号搜索时，没有匹配则直接返回空
        Set<Long> statementIds = statementService.getStatementIdsByNo(pageReqVO.getStatementNo());
        if (statementIds == null) {
            return paymentMapper.selectPage(pageReqVO, (Collection<Long>) null);
        }
        List<TmsPaymentItemDO> paymentItems = paymentItemMapper.selectListByStatementIds(statementIds);
        Set<Long> ids = convertSet(paymentItems, TmsPaymentItemDO::getPaymentId);
        return CollUtil.isEmpty(ids) ? PageResult.empty() : paymentMapper.selectPage(pageReqVO, ids);
    }

    @Override
    public List<TmsPaymentDO> getPaymentList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return paymentMapper.selectByIds(ids);
    }

    @Override
    public List<TmsPaymentItemDO> getPaymentItemList(Long paymentId) {
        return getPaymentItemListByPaymentIds(Collections.singleton(paymentId));
    }

    @Override
    public List<TmsPaymentItemDO> getPaymentItemListByPaymentIds(Collection<Long> paymentIds) {
        if (CollUtil.isEmpty(paymentIds)) {
            return Collections.emptyList();
        }
        return paymentItemMapper.selectListByPaymentIds(paymentIds);
    }

    @Override
    public List<TmsPaymentItemDO> getPaymentItemListByStatementId(Long statementId) {
        return paymentItemMapper.selectListByStatementIds(Collections.singleton(statementId));
    }

}
