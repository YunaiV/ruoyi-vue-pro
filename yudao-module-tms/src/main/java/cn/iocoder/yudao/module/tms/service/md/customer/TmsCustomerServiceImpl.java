package cn.iocoder.yudao.module.tms.service.md.customer;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerDO;
import cn.iocoder.yudao.module.tms.dal.mysql.md.customer.TmsCustomerAddressMapper;
import cn.iocoder.yudao.module.tms.dal.mysql.md.customer.TmsCustomerMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;

/**
 * TMS 货主 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TmsCustomerServiceImpl implements TmsCustomerService {

    @Resource
    private TmsCustomerMapper customerMapper;
    @Resource
    private TmsCustomerAddressMapper customerAddressMapper;

    @Resource
    private TmsNoRedisDAO noRedisDAO;

    @Resource
    private TmsPartyUserService partyUserService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsOrderService orderService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsPriceAgreementService priceAgreementService;

    @Resource
    private AdminUserApi adminUserApi;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createCustomer(TmsCustomerSaveReqVO createReqVO) {
        // 1. 校验并归一化数据
        TmsCustomerDO customer = buildSaveCustomer(null, createReqVO);
        if (StrUtil.isEmpty(customer.getCode())) {
            customer.setCode(noRedisDAO.generate(TmsNoRedisDAO.CUSTOMER_NO_PREFIX));
        }
        validateCustomerCodeUnique(null, customer.getCode());

        // 2. 插入货主
        customerMapper.insert(customer);
        return customer.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCustomer(TmsCustomerSaveReqVO updateReqVO) {
        // 1.1 校验存在
        TmsCustomerDO oldCustomer = validateCustomerExists(updateReqVO.getId());
        // 1.2 校验并归一化数据
        TmsCustomerDO updateObj = buildSaveCustomer(updateReqVO.getId(), updateReqVO);
        if (StrUtil.isEmpty(updateObj.getCode())) {
            updateObj.setCode(oldCustomer.getCode());
        }
        validateCustomerCodeUnique(updateReqVO.getId(), updateObj.getCode());

        // 2. 更新货主，授信额度等允许清空
        customerMapper.updateForSave(updateObj);
    }

    /**
     * 校验保存数据，并归一化名称、账期
     *
     * @param id 编号，新增时为空
     * @param reqVO 保存信息
     * @return 货主
     */
    private TmsCustomerDO buildSaveCustomer(Long id, TmsCustomerSaveReqVO reqVO) {
        TmsCustomerDO customer = BeanUtils.toBean(reqVO, TmsCustomerDO.class)
                .setName(StrUtil.trim(reqVO.getName())).setCode(StrUtil.trim(reqVO.getCode()))
                .setContactMobile(StrUtil.emptyToNull(StrUtil.cleanBlank(reqVO.getContactMobile())));
        // 1. 校验名称唯一，停用的货主仍占用名称
        TmsCustomerDO sameNameCustomer = customerMapper.selectByName(customer.getName());
        if (sameNameCustomer != null && ObjUtil.notEqual(sameNameCustomer.getId(), id)) {
            throw exception(CUSTOMER_NAME_DUPLICATE, customer.getName());
        }
        // 2. 校验负责业务员
        if (customer.getPrincipalUserId() != null) {
            adminUserApi.validateUser(customer.getPrincipalUserId());
        }
        // 3. 非月结时，账期强制为 0
        return customer.setAccountPeriodDays(normalizeAccountPeriodDays(
                reqVO.getSettlementMethod(), reqVO.getAccountPeriodDays()));
    }

    /**
     * 归一化账期天数：月结必填，其它结算方式强制为 0
     *
     * @param settlementMethod 结算方式
     * @param accountPeriodDays 账期天数
     * @return 账期天数
     */
    public static Integer normalizeAccountPeriodDays(Integer settlementMethod, Integer accountPeriodDays) {
        if (ObjUtil.notEqual(settlementMethod, TmsSettlementMethodEnum.MONTHLY.getMethod())) {
            return 0;
        }
        if (accountPeriodDays == null || accountPeriodDays < 1 || accountPeriodDays > 365) {
            throw exception(ACCOUNT_PERIOD_DAYS_REQUIRED);
        }
        return accountPeriodDays;
    }

    /**
     * 校验货主编码唯一
     *
     * @param id 编号，新增时为空
     * @param code 编码
     */
    @VisibleForTesting
    void validateCustomerCodeUnique(Long id, String code) {
        TmsCustomerDO customer = customerMapper.selectByCode(code);
        if (customer != null && ObjUtil.notEqual(customer.getId(), id)) {
            throw exception(CUSTOMER_CODE_DUPLICATE, code);
        }
    }

    @Override
    public void updateCustomerStatus(Long id, Integer status) {
        // 校验存在
        validateCustomerExists(id);
        // 更新状态
        customerMapper.updateById(new TmsCustomerDO().setId(id).setStatus(status));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCustomer(Long id) {
        // 1.1 校验存在
        validateCustomerExists(id);
        // 1.2 校验未被使用
        if (partyUserService.getPartyUserCount(TmsPartyTypeEnum.CUSTOMER.getType(), id) > 0) {
            throw exception(CUSTOMER_DELETE_FAIL_USED, "协同账号");
        }
        if (orderService.getOrderCountByCustomerId(id) > 0) {
            throw exception(CUSTOMER_DELETE_FAIL_USED, "运输订单");
        }
        if (priceAgreementService.getPriceAgreementCount(TmsFeeDirectionEnum.RECEIVABLE.getDirection(), id) > 0) {
            throw exception(CUSTOMER_DELETE_FAIL_USED, "价格协议");
        }

        // 2.1 删除货主
        customerMapper.deleteById(id);
        // 2.2 删除常用地址
        customerAddressMapper.deleteListByCustomerId(id);
    }

    @Override
    public TmsCustomerDO validateCustomerExists(Long id) {
        TmsCustomerDO customer = customerMapper.selectById(id);
        if (customer == null) {
            throw exception(CUSTOMER_NOT_EXISTS);
        }
        return customer;
    }

    @Override
    public TmsCustomerDO validateCustomerEnabled(Long id) {
        TmsCustomerDO customer = validateCustomerExists(id);
        if (CommonStatusEnum.isDisable(customer.getStatus())) {
            throw exception(CUSTOMER_NOT_ENABLE, customer.getName());
        }
        return customer;
    }

    @Override
    public TmsCustomerDO getCustomer(Long id) {
        return customerMapper.selectById(id);
    }

    @Override
    public PageResult<TmsCustomerDO> getCustomerPage(TmsCustomerPageReqVO pageReqVO) {
        return customerMapper.selectPage(pageReqVO);
    }

    @Override
    public List<TmsCustomerDO> getSimpleCustomerList(Integer status, String keyword) {
        return customerMapper.selectListByStatusAndKeyword(status, keyword);
    }

    @Override
    public List<TmsCustomerDO> getCustomerList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return customerMapper.selectByIds(ids);
    }

    @Override
    public List<TmsCustomerDO> getCustomerListByCodes(Collection<String> codes) {
        return customerMapper.selectListByCodes(codes);
    }

}
