package cn.iocoder.yudao.module.crm.service.business;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.business.vo.business.CrmBusinessSaveReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.business.vo.business.CrmBusinessUpdateStatusReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.business.CrmBusinessDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.business.CrmBusinessProductDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.business.CrmBusinessStatusDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.contact.CrmContactDO;
import cn.iocoder.yudao.module.crm.dal.mysql.business.CrmBusinessMapper;
import cn.iocoder.yudao.module.crm.dal.mysql.business.CrmBusinessProductMapper;
import cn.iocoder.yudao.module.crm.enums.business.CrmBusinessEndStatusEnum;
import cn.iocoder.yudao.module.crm.enums.common.CrmBizTypeEnum;
import cn.iocoder.yudao.module.crm.enums.permission.CrmPermissionLevelEnum;
import cn.iocoder.yudao.module.crm.service.contact.CrmContactBusinessService;
import cn.iocoder.yudao.module.crm.service.contact.CrmContactService;
import cn.iocoder.yudao.module.crm.service.contract.CrmContractService;
import cn.iocoder.yudao.module.crm.service.customer.CrmCustomerService;
import cn.iocoder.yudao.module.crm.service.permission.CrmPermissionService;
import cn.iocoder.yudao.module.crm.service.permission.bo.CrmPermissionCreateReqBO;
import cn.iocoder.yudao.module.crm.service.product.CrmProductService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.mzt.logapi.context.LogRecordContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.crm.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CrmBusinessServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmBusinessServiceImplTest extends BaseMockitoUnitTest {

    private static final Long BUSINESS_ID = 10L;
    private static final Long CUSTOMER_ID = 20L;
    private static final Long CONTACT_ID = 30L;
    private static final Long STATUS_TYPE_ID = 50L;
    private static final Long STATUS_ID = 51L;
    private static final Long LOGIN_USER_ID = 100L;
    private static final Long OWNER_USER_ID = 200L;

    @InjectMocks
    private CrmBusinessServiceImpl businessService;

    @Mock
    private CrmBusinessMapper businessMapper;
    @Mock
    private CrmBusinessProductMapper businessProductMapper;
    @Mock
    private CrmBusinessStatusService businessStatusService;
    @Mock
    private CrmContractService contractService;
    @Mock
    private CrmCustomerService customerService;
    @Mock
    private CrmContactService contactService;
    @Mock
    private CrmPermissionService permissionService;
    @Mock
    private CrmContactBusinessService contactBusinessService;
    @Mock
    private CrmProductService productService;
    @Mock
    private AdminUserApi adminUserApi;

    @BeforeEach
    public void setUp() {
        LogRecordContext.putEmptySpan();
    }

    @AfterEach
    public void tearDown() {
        LogRecordContext.clear();
    }

    // ========== 创建、更新 ==========

    @Test
    public void testCreateBusiness_calculateTotalPrice() {
        // 准备参数：一个产品项，商机价格 50、数量 3，整单折扣 20%
        CrmBusinessSaveReqVO reqVO = new CrmBusinessSaveReqVO().setName("商机001").setCustomerId(CUSTOMER_ID)
                .setOwnerUserId(OWNER_USER_ID).setStatusTypeId(STATUS_TYPE_ID).setDiscountPercent(new BigDecimal("20"))
                .setProducts(Collections.singletonList(new CrmBusinessSaveReqVO.BusinessProduct(1L,
                        new BigDecimal("100"), new BigDecimal("50"), 3)));
        // mock 方法（状态组下的状态，按顺序排列）
        when(businessStatusService.getBusinessStatusListByTypeId(STATUS_TYPE_ID)).thenReturn(Arrays.asList(
                new CrmBusinessStatusDO().setId(STATUS_ID), new CrmBusinessStatusDO().setId(52L)));

        // 调用
        businessService.createBusiness(reqVO, LOGIN_USER_ID);
        // 断言：默认使用状态组的第一个状态；产品总金额 = 50 * 3 = 150，商机总金额 = 150 - 150 * 20% = 120
        verify(businessMapper).insert(argThat((CrmBusinessDO business) ->
                Objects.equals(business.getStatusId(), STATUS_ID)
                        && business.getTotalProductPrice().compareTo(new BigDecimal("150")) == 0
                        && business.getTotalPrice().compareTo(new BigDecimal("120")) == 0));
        verify(businessProductMapper).insertBatch(argThat((Collection<CrmBusinessProductDO> businessProducts) ->
                businessProducts.size() == 1
                        && businessProducts.iterator().next().getTotalPrice().compareTo(new BigDecimal("150")) == 0));
        // 断言：负责人的数据权限，属于商机的负责人；没有传联系人时，不创建联系人关联
        verify(permissionService).createPermission(argThat((CrmPermissionCreateReqBO createReqBO) ->
                Objects.equals(createReqBO.getBizType(), CrmBizTypeEnum.CRM_BUSINESS.getType())
                        && Objects.equals(createReqBO.getUserId(), OWNER_USER_ID)
                        && CrmPermissionLevelEnum.isOwner(createReqBO.getLevel())));
        verifyNoInteractions(contactBusinessService);
    }

    @Test
    public void testCreateBusiness_contactCustomerNotMatch() {
        // 准备参数：联系人属于别的客户
        CrmBusinessSaveReqVO reqVO = new CrmBusinessSaveReqVO().setName("商机001").setCustomerId(CUSTOMER_ID)
                .setContactId(CONTACT_ID).setOwnerUserId(OWNER_USER_ID).setStatusTypeId(STATUS_TYPE_ID)
                .setDiscountPercent(BigDecimal.ZERO);
        // mock 方法（联系人记录）
        when(contactService.getContact(CONTACT_ID)).thenReturn(new CrmContactDO().setId(CONTACT_ID).setCustomerId(CUSTOMER_ID + 1));

        // 调用，并断言异常
        assertServiceException(() -> businessService.createBusiness(reqVO, LOGIN_USER_ID), BUSINESS_CONTACT_CUSTOMER_NOT_MATCH);
        // 断言：未新增商机和数据权限
        verify(businessMapper, never()).insert(any(CrmBusinessDO.class));
        verifyNoInteractions(permissionService, contactBusinessService);
    }

    @Test
    public void testUpdateBusiness_updateProductList() {
        // 准备参数：一个新的产品项
        CrmBusinessSaveReqVO reqVO = new CrmBusinessSaveReqVO().setId(BUSINESS_ID).setName("商机001")
                .setCustomerId(CUSTOMER_ID).setDiscountPercent(BigDecimal.ZERO)
                .setProducts(Collections.singletonList(new CrmBusinessSaveReqVO.BusinessProduct(1L,
                        new BigDecimal("100"), new BigDecimal("50"), 2)));
        // mock 方法（商机记录；已有两个产品项）
        when(businessMapper.selectById(BUSINESS_ID)).thenReturn(buildBusiness());
        when(businessProductMapper.selectListByBusinessId(BUSINESS_ID)).thenReturn(Arrays.asList(
                new CrmBusinessProductDO().setId(11L).setBusinessId(BUSINESS_ID),
                new CrmBusinessProductDO().setId(12L).setBusinessId(BUSINESS_ID)));

        // 调用
        businessService.updateBusiness(reqVO);
        // 断言：不更新负责人、状态组，并重新计算金额
        verify(businessMapper).updateById(argThat((CrmBusinessDO business) ->
                Objects.equals(business.getId(), BUSINESS_ID)
                        && business.getOwnerUserId() == null
                        && business.getStatusTypeId() == null
                        && business.getTotalPrice().compareTo(new BigDecimal("100")) == 0));
        // 断言：请求里的产品项没有编号，按整组替换处理（新增新的，删除旧的）
        verify(businessProductMapper).insertBatch(argThat((Collection<CrmBusinessProductDO> businessProducts) ->
                businessProducts.size() == 1
                        && Objects.equals(businessProducts.iterator().next().getBusinessId(), BUSINESS_ID)));
        verify(businessProductMapper).deleteByIds(new HashSet<>(Arrays.asList(11L, 12L)));
        verify(businessProductMapper, never()).updateBatch(anyCollection());
    }

    // ========== 更新状态 ==========

    @Test
    public void testUpdateBusinessStatus_win() {
        // 准备参数：赢单
        CrmBusinessUpdateStatusReqVO reqVO = new CrmBusinessUpdateStatusReqVO().setId(BUSINESS_ID)
                .setEndStatus(CrmBusinessEndStatusEnum.WIN.getStatus());
        // mock 方法（商机未结束；当前状态）
        when(businessMapper.selectById(BUSINESS_ID)).thenReturn(buildBusiness());
        when(businessStatusService.getBusinessStatus(STATUS_ID))
                .thenReturn(new CrmBusinessStatusDO().setId(STATUS_ID).setName("初步沟通"));

        // 调用
        businessService.updateBusinessStatus(reqVO);
        // 断言
        verify(businessMapper).updateById(argThat((CrmBusinessDO business) ->
                Objects.equals(business.getId(), BUSINESS_ID)
                        && business.getStatusId() == null
                        && Objects.equals(business.getEndStatus(), CrmBusinessEndStatusEnum.WIN.getStatus())));
        // 断言操作日志上下文：结束状态用枚举的名字，否则用商机状态的名字
        assertEquals("初步沟通", LogRecordContext.getVariable("oldStatusName"));
        assertEquals(CrmBusinessEndStatusEnum.WIN.getName(), LogRecordContext.getVariable("newStatusName"));
    }

    @Test
    public void testUpdateBusinessStatus_ended() {
        // 准备参数
        CrmBusinessUpdateStatusReqVO reqVO = new CrmBusinessUpdateStatusReqVO().setId(BUSINESS_ID).setStatusId(52L);
        // mock 方法（商机已输单）
        when(businessMapper.selectById(BUSINESS_ID))
                .thenReturn(buildBusiness().setEndStatus(CrmBusinessEndStatusEnum.LOSE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> businessService.updateBusinessStatus(reqVO), BUSINESS_UPDATE_STATUS_FAIL_END_STATUS);
        // 断言：未更新
        verify(businessMapper, never()).updateById(any(CrmBusinessDO.class));
        verifyNoInteractions(businessStatusService);
    }

    @Test
    public void testUpdateBusinessStatus_statusEquals() {
        // 准备参数：状态没有变化
        CrmBusinessUpdateStatusReqVO reqVO = new CrmBusinessUpdateStatusReqVO().setId(BUSINESS_ID).setStatusId(STATUS_ID);
        // mock 方法（商机未结束；状态属于商机的状态组）
        when(businessMapper.selectById(BUSINESS_ID)).thenReturn(buildBusiness());
        when(businessStatusService.validateBusinessStatus(STATUS_TYPE_ID, STATUS_ID))
                .thenReturn(new CrmBusinessStatusDO().setId(STATUS_ID).setName("初步沟通"));

        // 调用，并断言异常
        assertServiceException(() -> businessService.updateBusinessStatus(reqVO), BUSINESS_UPDATE_STATUS_FAIL_STATUS_EQUALS);
        // 断言：未更新
        verify(businessMapper, never()).updateById(any(CrmBusinessDO.class));
    }

    // ========== 删除 ==========

    @Test
    public void testDeleteBusiness_success() {
        // mock 方法（商机记录；没有关联合同）
        when(businessMapper.selectById(BUSINESS_ID)).thenReturn(buildBusiness());

        // 调用
        businessService.deleteBusiness(BUSINESS_ID);
        // 断言：删除商机和数据权限
        verify(businessMapper).deleteById(BUSINESS_ID);
        verify(permissionService).deletePermissionByBiz(CrmBizTypeEnum.CRM_BUSINESS.getType(), BUSINESS_ID);
    }

    @Test
    public void testDeleteBusiness_contractExists() {
        // mock 方法（商机记录；已关联合同）
        when(businessMapper.selectById(BUSINESS_ID)).thenReturn(buildBusiness());
        when(contractService.getContractCountByBusinessId(BUSINESS_ID)).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> businessService.deleteBusiness(BUSINESS_ID), BUSINESS_DELETE_FAIL_CONTRACT_EXISTS);
        // 断言：未删除
        verify(businessMapper, never()).deleteById(BUSINESS_ID);
        verifyNoInteractions(permissionService);
    }

    private static CrmBusinessDO buildBusiness() {
        return new CrmBusinessDO().setId(BUSINESS_ID).setName("商机001").setCustomerId(CUSTOMER_ID)
                .setOwnerUserId(OWNER_USER_ID).setStatusTypeId(STATUS_TYPE_ID).setStatusId(STATUS_ID);
    }

}
