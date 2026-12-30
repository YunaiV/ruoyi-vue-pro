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
import cn.iocoder.yudao.module.tms.dal.mysql.md.customer.TmsCustomerMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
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
    private TmsNoRedisDAO noRedisDAO;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsCustomerAddressService customerAddressService;
    @Resource
    private TmsPartyUserService partyUserService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsOrderService orderService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsPriceAgreementService priceAgreementService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsFeeService feeService;

    @Resource
    private AdminUserApi adminUserApi;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createCustomer(TmsCustomerSaveReqVO createReqVO) {
        // 1.1 校验名称唯一
        validateCustomerNameUnique(null, createReqVO.getName());
        // 1.2 校验负责业务员
        validateCustomerPrincipalUser(createReqVO.getPrincipalUserId());
        // 1.3 生成编码，并校验唯一
        String code = createReqVO.getCode();
        if (StrUtil.isEmpty(code)) {
            code = noRedisDAO.generate(TmsNoRedisDAO.CUSTOMER_NO_PREFIX);
        }
        validateCustomerCodeUnique(null, code);

        // 2. 插入货主
        TmsCustomerDO customer = BeanUtils.toBean(createReqVO, TmsCustomerDO.class)
                .setCode(code).setStatus(CommonStatusEnum.ENABLE.getStatus());
        clearAccountPeriodDaysIfNotMonthly(customer);
        customerMapper.insert(customer);
        return customer.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCustomer(TmsCustomerSaveReqVO updateReqVO) {
        // 1.1 校验存在
        TmsCustomerDO customer = validateCustomerExists(updateReqVO.getId());
        // 1.2 校验名称唯一
        validateCustomerNameUnique(updateReqVO.getId(), updateReqVO.getName());
        // 1.3 校验编码唯一，未传时沿用原编码
        String code = StrUtil.emptyToDefault(updateReqVO.getCode(), customer.getCode());
        validateCustomerCodeUnique(updateReqVO.getId(), code);
        // 1.4 校验负责业务员
        validateCustomerPrincipalUser(updateReqVO.getPrincipalUserId());

        // 2. 更新货主
        TmsCustomerDO updateObj = BeanUtils.toBean(updateReqVO, TmsCustomerDO.class)
                .setCode(code);
        clearAccountPeriodDaysIfNotMonthly(updateObj);
        customerMapper.updateForSave(updateObj);
    }

    /**
     * 非月结时，账期天数清零
     *
     * @param customer 货主
     */
    private void clearAccountPeriodDaysIfNotMonthly(TmsCustomerDO customer) {
        if (ObjUtil.notEqual(customer.getSettlementMethod(), TmsSettlementMethodEnum.MONTHLY.getMethod())) {
            customer.setAccountPeriodDays(0);
        }
    }

    @VisibleForTesting
    void validateCustomerPrincipalUser(Long principalUserId) {
        if (principalUserId == null) {
            return;
        }
        adminUserApi.validateUser(principalUserId);
    }

    /**
     * 校验货主名称唯一，停用的货主仍占用名称
     *
     * @param id 编号，新增时为空
     * @param name 名称
     */
    @VisibleForTesting
    void validateCustomerNameUnique(Long id, String name) {
        TmsCustomerDO customer = customerMapper.selectByName(name);
        if (customer != null && ObjUtil.notEqual(customer.getId(), id)) {
            throw exception(CUSTOMER_NAME_DUPLICATE, name);
        }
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
        TmsCustomerDO updateObj = new TmsCustomerDO().setId(id).setStatus(status);
        customerMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCustomer(Long id) {
        // 1.1 校验存在
        validateCustomerExists(id);
        // 1.2 校验未被使用
        if (orderService.getOrderCountByCustomerId(id) > 0) {
            throw exception(CUSTOMER_DELETE_FAIL_ORDER_EXISTS);
        }
        if (priceAgreementService.getPriceAgreementCount(TmsFeeDirectionEnum.RECEIVABLE.getDirection(), id) > 0) {
            throw exception(CUSTOMER_DELETE_FAIL_AGREEMENT_EXISTS);
        }
        if (feeService.getFeeCountByParty(TmsPartyTypeEnum.CUSTOMER.getType(), id) > 0) {
            throw exception(CUSTOMER_DELETE_FAIL_FEE_EXISTS);
        }

        // 2.1 删除货主
        customerMapper.deleteById(id);
        // 2.2 删除常用地址与协同账号绑定
        customerAddressService.deleteCustomerAddressListByCustomerId(id);
        partyUserService.deletePartyUserListByParty(TmsPartyTypeEnum.CUSTOMER.getType(), id);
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
    public List<TmsCustomerDO> getSimpleCustomerList(Integer status) {
        return customerMapper.selectListByStatus(status);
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
