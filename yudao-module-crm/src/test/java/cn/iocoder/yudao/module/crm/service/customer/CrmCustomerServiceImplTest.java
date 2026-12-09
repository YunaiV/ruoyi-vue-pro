package cn.iocoder.yudao.module.crm.service.customer;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.contact.vo.CrmContactTransferReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.customer.vo.customer.CrmCustomerImportExcelVO;
import cn.iocoder.yudao.module.crm.controller.admin.customer.vo.customer.CrmCustomerImportReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.customer.vo.customer.CrmCustomerImportRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.customer.vo.customer.CrmCustomerLockReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.customer.vo.customer.CrmCustomerSaveReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.customer.vo.customer.CrmCustomerTransferReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.contact.CrmContactDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.customer.CrmCustomerDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.customer.CrmCustomerLimitConfigDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.customer.CrmCustomerPoolConfigDO;
import cn.iocoder.yudao.module.crm.dal.mysql.customer.CrmCustomerMapper;
import cn.iocoder.yudao.module.crm.enums.common.CrmBizTypeEnum;
import cn.iocoder.yudao.module.crm.enums.customer.CrmCustomerLimitConfigTypeEnum;
import cn.iocoder.yudao.module.crm.enums.permission.CrmPermissionLevelEnum;
import cn.iocoder.yudao.module.crm.service.business.CrmBusinessService;
import cn.iocoder.yudao.module.crm.service.contact.CrmContactService;
import cn.iocoder.yudao.module.crm.service.contract.CrmContractService;
import cn.iocoder.yudao.module.crm.service.permission.CrmOwnerRecordService;
import cn.iocoder.yudao.module.crm.service.permission.CrmPermissionService;
import cn.iocoder.yudao.module.crm.service.permission.bo.CrmOwnerRecordCreateReqBO;
import cn.iocoder.yudao.module.crm.service.permission.bo.CrmPermissionCreateReqBO;
import cn.iocoder.yudao.module.crm.service.permission.bo.CrmPermissionTransferReqBO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.mzt.logapi.context.LogRecordContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.crm.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CrmCustomerServiceImpl} 的单元测试类
 *
 * 重点覆盖公海（放入、领取、自动掉入）、锁定、转移、删除和拥有客户数上限
 *
 * @author 芋道源码
 */
public class CrmCustomerServiceImplTest extends BaseMockitoUnitTest {

    private static final Integer BIZ_TYPE = CrmBizTypeEnum.CRM_CUSTOMER.getType();

    private static final Long LOGIN_USER_ID = 100L;
    private static final Long OWNER_USER_ID = 200L;
    private static final Long NEW_OWNER_USER_ID = 300L;

    @InjectMocks
    private CrmCustomerServiceImpl customerService;

    @Mock
    private CrmCustomerMapper customerMapper;
    @Mock
    private CrmOwnerRecordService ownerRecordService;
    @Mock
    private CrmPermissionService permissionService;
    @Mock
    private CrmCustomerLimitConfigService customerLimitConfigService;
    @Mock
    private CrmCustomerPoolConfigService customerPoolConfigService;
    @Mock
    private CrmContactService contactService;
    @Mock
    private CrmBusinessService businessService;
    @Mock
    private CrmContractService contractService;
    @Mock
    private AdminUserApi adminUserApi;

    private MockedStatic<SpringUtil> springUtilMockedStatic;

    @BeforeEach
    public void setUp() {
        LogRecordContext.putEmptySpan();
        // mock CrmCustomerServiceImpl#getSelf() 使用的 SpringUtil，在 mockSelf 方法中按需 mock 返回值
        springUtilMockedStatic = mockStatic(SpringUtil.class);
    }

    @AfterEach
    public void tearDown() {
        springUtilMockedStatic.close();
        LogRecordContext.clear();
    }

    // ========== 创建、删除 ==========

    @Test
    public void testCreateCustomer_exceedOwnerLimit() {
        // 准备参数
        CrmCustomerSaveReqVO reqVO = new CrmCustomerSaveReqVO().setName("芋道").setOwnerUserId(LOGIN_USER_ID);
        // mock 方法（上限 1 个，成交客户不占用；已拥有 3 个，其中 2 个已成交）
        when(customerLimitConfigService.getCustomerLimitConfigListByTypeAndUserId(
                CrmCustomerLimitConfigTypeEnum.CUSTOMER_OWNER_LIMIT.getType(), LOGIN_USER_ID))
                .thenReturn(Collections.singletonList(new CrmCustomerLimitConfigDO().setMaxCount(1).setDealCountEnabled(false)));
        when(customerMapper.selectCountByDealStatusAndOwnerUserId(null, LOGIN_USER_ID)).thenReturn(3L);
        when(customerMapper.selectCountByDealStatusAndOwnerUserId(true, LOGIN_USER_ID)).thenReturn(2L);

        // 调用，并断言异常
        assertServiceException(() -> customerService.createCustomer(reqVO, LOGIN_USER_ID), CUSTOMER_OWNER_EXCEED_LIMIT);
        // 断言：未新增客户和数据权限
        verify(customerMapper, never()).insert(any(CrmCustomerDO.class));
        verifyNoInteractions(permissionService);
    }

    @Test
    public void testDeleteCustomer_success() {
        // mock 方法（客户记录；没有关联的联系人、商机、合同）
        when(customerMapper.selectById(1L)).thenReturn(buildCustomer(1L, OWNER_USER_ID));

        // 调用
        customerService.deleteCustomer(1L);
        // 断言：删除客户和它的数据权限
        verify(customerMapper).deleteById(1L);
        verify(permissionService).deletePermissionByBiz(BIZ_TYPE, 1L);
        assertEquals("客户1", LogRecordContext.getVariable("customerName"));
    }

    @Test
    public void testDeleteCustomer_hasContact() {
        // mock 方法（客户记录；存在关联的联系人）
        when(customerMapper.selectById(1L)).thenReturn(buildCustomer(1L, OWNER_USER_ID));
        when(contactService.getContactCountByCustomerId(1L)).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> customerService.deleteCustomer(1L),
                CUSTOMER_DELETE_FAIL_HAVE_REFERENCE, CrmBizTypeEnum.CRM_CONTACT.getName());
        // 断言：未删除客户和数据权限
        verify(customerMapper, never()).deleteById(1L);
        verifyNoInteractions(permissionService);
    }

    // ========== 转移、锁定 ==========

    @Test
    public void testTransferCustomer_withContact() {
        // 准备参数：转移客户，并同时转移联系人
        CrmCustomerTransferReqVO reqVO = new CrmCustomerTransferReqVO().setId(1L).setNewOwnerUserId(NEW_OWNER_USER_ID)
                .setOldOwnerPermissionLevel(CrmPermissionLevelEnum.READ.getLevel())
                .setToBizTypes(Collections.singletonList(CrmBizTypeEnum.CRM_CONTACT.getType()));
        // mock 方法（客户记录；当前用户在该客户下负责的联系人）
        when(customerMapper.selectById(1L)).thenReturn(buildCustomer(1L, LOGIN_USER_ID));
        when(contactService.getContactListByCustomerIdAndOwnerUserId(1L, LOGIN_USER_ID))
                .thenReturn(Collections.singletonList(new CrmContactDO().setId(20L)));

        // 调用
        customerService.transferCustomer(reqVO, LOGIN_USER_ID);
        // 断言：转移数据权限，并更新客户的负责人
        verify(permissionService).transferPermission(argThat((CrmPermissionTransferReqBO transferReqBO) ->
                Objects.equals(transferReqBO.getUserId(), LOGIN_USER_ID)
                        && Objects.equals(transferReqBO.getBizType(), BIZ_TYPE)
                        && Objects.equals(transferReqBO.getBizId(), 1L)
                        && Objects.equals(transferReqBO.getNewOwnerUserId(), NEW_OWNER_USER_ID)
                        && Objects.equals(transferReqBO.getOldOwnerPermissionLevel(), CrmPermissionLevelEnum.READ.getLevel())));
        verify(customerMapper).updateById(argThat((CrmCustomerDO customer) ->
                Objects.equals(customer.getId(), 1L)
                        && Objects.equals(customer.getOwnerUserId(), NEW_OWNER_USER_ID)
                        && customer.getOwnerTime() != null));
        // 断言：同时转移联系人；没有勾选的商机、合同不处理
        verify(contactService).transferContact(argThat((CrmContactTransferReqVO transferReqVO) ->
                Objects.equals(transferReqVO.getId(), 20L)
                        && Objects.equals(transferReqVO.getNewOwnerUserId(), NEW_OWNER_USER_ID)
                        && Objects.equals(transferReqVO.getOldOwnerPermissionLevel(), CrmPermissionLevelEnum.READ.getLevel())),
                eq(LOGIN_USER_ID));
        verifyNoInteractions(businessService, contractService);
    }

    @Test
    public void testLockCustomer_success() {
        // 准备参数
        CrmCustomerLockReqVO reqVO = new CrmCustomerLockReqVO().setId(1L).setLockStatus(true);
        // mock 方法（客户未锁定；没有配置锁定上限）
        when(customerMapper.selectById(1L)).thenReturn(buildCustomer(1L, LOGIN_USER_ID));

        // 调用
        customerService.lockCustomer(reqVO, LOGIN_USER_ID);
        // 断言
        verify(customerMapper).updateById(argThat((CrmCustomerDO customer) ->
                Objects.equals(customer.getId(), 1L) && Boolean.TRUE.equals(customer.getLockStatus())));
    }

    @Test
    public void testLockCustomer_repeat() {
        // 准备参数
        CrmCustomerLockReqVO reqVO = new CrmCustomerLockReqVO().setId(1L).setLockStatus(true);
        // mock 方法（客户已锁定）
        when(customerMapper.selectById(1L)).thenReturn(buildCustomer(1L, LOGIN_USER_ID).setLockStatus(true));

        // 调用，并断言异常
        assertServiceException(() -> customerService.lockCustomer(reqVO, LOGIN_USER_ID), CUSTOMER_LOCK_FAIL_IS_LOCK);
        // 断言：未更新
        verify(customerMapper, never()).updateById(any(CrmCustomerDO.class));
    }

    @Test
    public void testLockCustomer_exceedLockLimit() {
        // 准备参数
        CrmCustomerLockReqVO reqVO = new CrmCustomerLockReqVO().setId(1L).setLockStatus(true);
        // mock 方法（客户未锁定；锁定上限 2 个，已锁定 2 个）
        when(customerMapper.selectById(1L)).thenReturn(buildCustomer(1L, LOGIN_USER_ID));
        when(customerLimitConfigService.getCustomerLimitConfigListByTypeAndUserId(
                CrmCustomerLimitConfigTypeEnum.CUSTOMER_LOCK_LIMIT.getType(), LOGIN_USER_ID))
                .thenReturn(Arrays.asList(new CrmCustomerLimitConfigDO().setMaxCount(1),
                        new CrmCustomerLimitConfigDO().setMaxCount(2)));
        when(customerMapper.selectCountByLockStatusAndOwnerUserId(true, LOGIN_USER_ID)).thenReturn(2L);

        // 调用，并断言异常：多条配置时，取最大的上限
        assertServiceException(() -> customerService.lockCustomer(reqVO, LOGIN_USER_ID), CUSTOMER_LOCK_EXCEED_LIMIT);
        // 断言：未更新
        verify(customerMapper, never()).updateById(any(CrmCustomerDO.class));
    }

    // ========== 导入 ==========

    @Test
    public void testImportCustomerList() {
        // 准备参数：客户乙已存在，但不支持更新；客户甲不存在
        List<CrmCustomerImportExcelVO> importCustomers = Arrays.asList(
                CrmCustomerImportExcelVO.builder().name("客户乙").build(),
                CrmCustomerImportExcelVO.builder().name("客户甲").build());
        CrmCustomerImportReqVO importReqVO = CrmCustomerImportReqVO.builder()
                .updateSupport(false).ownerUserId(OWNER_USER_ID).build();
        // mock 方法（客户乙已存在）
        when(customerMapper.selectByName("客户乙")).thenReturn(buildCustomer(2L, OWNER_USER_ID));
        mockSelf();

        // 调用
        CrmCustomerImportRespVO respVO = customerService.importCustomerList(importCustomers, importReqVO);
        // 断言：客户甲创建成功，客户乙失败
        assertEquals(Collections.singletonList("客户甲"), respVO.getCreateCustomerNames());
        assertTrue(respVO.getUpdateCustomerNames().isEmpty());
        assertEquals(1, respVO.getFailureCustomerNames().size());
        assertEquals("已存在名为【客户乙】的客户！", respVO.getFailureCustomerNames().get("客户乙"));
        // 断言：新增客户甲，负责人是导入时指定的负责人，并创建负责人的数据权限
        verify(customerMapper).insert(argThat((CrmCustomerDO customer) ->
                Objects.equals(customer.getName(), "客户甲") && Objects.equals(customer.getOwnerUserId(), OWNER_USER_ID)));
        verify(permissionService).createPermission(argThat((CrmPermissionCreateReqBO createReqBO) ->
                Objects.equals(createReqBO.getBizType(), BIZ_TYPE)
                        && Objects.equals(createReqBO.getUserId(), OWNER_USER_ID)
                        && CrmPermissionLevelEnum.isOwner(createReqBO.getLevel())));
        verify(customerMapper, never()).updateById(any(CrmCustomerDO.class));
    }

    // ========== 公海 ==========

    @Test
    public void testPutCustomerPool_success() {
        // mock 方法（客户有负责人，未锁定）
        when(customerMapper.selectById(1L)).thenReturn(buildCustomer(1L, OWNER_USER_ID));
        when(customerMapper.updateOwnerUserIdById(1L, null)).thenReturn(1);

        // 调用
        customerService.putCustomerPool(1L);
        // 断言：记录负责人变更（原负责人 -> 公海）
        verify(ownerRecordService).createOwnerRecord(argThat((CrmOwnerRecordCreateReqBO createReqBO) ->
                Objects.equals(createReqBO.getBizType(), BIZ_TYPE)
                        && Objects.equals(createReqBO.getBizId(), 1L)
                        && Objects.equals(createReqBO.getPreOwnerUserId(), OWNER_USER_ID)
                        && createReqBO.getPostOwnerUserId() == null));
        // 断言：先清空联系人的负责人，再删除客户负责人的数据权限。清空联系人负责人的入口要校验客户的负责人权限，顺序反了会被拒绝
        InOrder inOrder = inOrder(contactService, permissionService);
        inOrder.verify(contactService).updateContactListOwnerUserIdByCustomerId(1L, null);
        inOrder.verify(permissionService).deletePermissionByBizAndLevel(BIZ_TYPE, 1L, CrmPermissionLevelEnum.OWNER.getLevel());
        assertEquals("客户1", LogRecordContext.getVariable("customerName"));
    }

    @Test
    public void testPutCustomerPool_inPool() {
        // mock 方法（客户已经在公海）
        when(customerMapper.selectById(1L)).thenReturn(buildCustomer(1L, null));

        // 调用，并断言异常
        assertServiceException(() -> customerService.putCustomerPool(1L), CUSTOMER_IN_POOL, "客户1");
        // 断言：未放入公海
        verify(customerMapper, never()).updateOwnerUserIdById(any(), any());
        verifyNoInteractions(ownerRecordService, contactService, permissionService);
    }

    @Test
    public void testPutCustomerPool_locked() {
        // mock 方法（客户已锁定）
        when(customerMapper.selectById(1L)).thenReturn(buildCustomer(1L, OWNER_USER_ID).setLockStatus(true));

        // 调用，并断言异常
        assertServiceException(() -> customerService.putCustomerPool(1L), CUSTOMER_LOCKED_PUT_POOL_FAIL, "客户1");
        // 断言：未放入公海
        verify(customerMapper, never()).updateOwnerUserIdById(any(), any());
        verifyNoInteractions(ownerRecordService, contactService, permissionService);
    }

    @Test
    public void testPutCustomerPool_updateFail() {
        // mock 方法（客户有负责人，未锁定；更新负责人时没有命中记录）
        when(customerMapper.selectById(1L)).thenReturn(buildCustomer(1L, OWNER_USER_ID));
        when(customerMapper.updateOwnerUserIdById(1L, null)).thenReturn(0);

        // 调用，并断言异常
        ServiceException exception = assertThrows(ServiceException.class, () -> customerService.putCustomerPool(1L));
        assertEquals(CUSTOMER_UPDATE_OWNER_USER_FAIL.getCode(), exception.getCode());
        // 断言：未记录负责人变更，未处理联系人和数据权限
        verifyNoInteractions(ownerRecordService, contactService, permissionService);
    }

    @Test
    public void testReceiveCustomer_success() {
        // 准备参数：当前用户领取两个公海客户
        List<Long> ids = Arrays.asList(1L, 2L);
        // mock 方法（两个客户都在公海；没有配置拥有客户数上限）
        when(customerMapper.selectByIds(ids)).thenReturn(Arrays.asList(buildCustomer(1L, null), buildCustomer(2L, null)));
        mockSelf();

        // 调用
        customerService.receiveCustomer(ids, LOGIN_USER_ID, true);
        // 断言：校验负责人存在；领取时不查询负责人名字
        verify(adminUserApi).validateUserList(Collections.singletonList(LOGIN_USER_ID));
        verify(adminUserApi, never()).getUser(any());
        // 断言：更新客户的负责人
        verify(customerMapper).updateBatch(argThat((Collection<CrmCustomerDO> customers) ->
                customers.size() == 2 && customers.stream().allMatch(customer ->
                        ids.contains(customer.getId())
                                && Objects.equals(customer.getOwnerUserId(), LOGIN_USER_ID)
                                && customer.getOwnerTime() != null)));
        // 断言：创建负责人的数据权限
        verify(permissionService).createPermissionList(argThat((List<CrmPermissionCreateReqBO> createReqBOs) ->
                createReqBOs.size() == 2 && createReqBOs.stream().allMatch(createReqBO ->
                        Objects.equals(createReqBO.getBizType(), BIZ_TYPE)
                                && ids.contains(createReqBO.getBizId())
                                && Objects.equals(createReqBO.getUserId(), LOGIN_USER_ID)
                                && CrmPermissionLevelEnum.isOwner(createReqBO.getLevel()))));
        // 断言：记录负责人变更（公海 -> 当前用户）
        verify(ownerRecordService).createOwnerRecordList(argThat((List<CrmOwnerRecordCreateReqBO> createReqBOs) ->
                createReqBOs.size() == 2 && createReqBOs.stream().allMatch(createReqBO ->
                        Objects.equals(createReqBO.getBizType(), BIZ_TYPE)
                                && ids.contains(createReqBO.getBizId())
                                && createReqBO.getPreOwnerUserId() == null
                                && Objects.equals(createReqBO.getPostOwnerUserId(), LOGIN_USER_ID))));
    }

    @Test
    public void testReceiveCustomer_notExists() {
        // 准备参数
        List<Long> ids = Arrays.asList(1L, 2L);
        // mock 方法（只存在一个客户）
        when(customerMapper.selectByIds(ids)).thenReturn(Collections.singletonList(buildCustomer(1L, null)));

        // 调用，并断言异常
        assertServiceException(() -> customerService.receiveCustomer(ids, LOGIN_USER_ID, true), CUSTOMER_NOT_EXISTS);
        // 断言：未领取
        assertNotReceived();
    }

    @Test
    public void testReceiveCustomer_ownerExists() {
        // 准备参数
        List<Long> ids = Arrays.asList(1L, 2L);
        // mock 方法（客户 2 已有负责人）
        when(customerMapper.selectByIds(ids)).thenReturn(Arrays.asList(buildCustomer(1L, null), buildCustomer(2L, OWNER_USER_ID)));

        // 调用，并断言异常：整批拒绝
        assertServiceException(() -> customerService.receiveCustomer(ids, LOGIN_USER_ID, true), CUSTOMER_OWNER_EXISTS, "客户2");
        // 断言：未领取
        assertNotReceived();
    }

    @Test
    public void testReceiveCustomer_exceedOwnerLimit() {
        // 准备参数
        List<Long> ids = Arrays.asList(1L, 2L);
        // mock 方法（两个客户都在公海；上限 2 个，成交客户也占用；已拥有 1 个）
        when(customerMapper.selectByIds(ids)).thenReturn(Arrays.asList(buildCustomer(1L, null), buildCustomer(2L, null)));
        when(customerLimitConfigService.getCustomerLimitConfigListByTypeAndUserId(
                CrmCustomerLimitConfigTypeEnum.CUSTOMER_OWNER_LIMIT.getType(), LOGIN_USER_ID))
                .thenReturn(Collections.singletonList(new CrmCustomerLimitConfigDO().setMaxCount(2).setDealCountEnabled(true)));
        when(customerMapper.selectCountByDealStatusAndOwnerUserId(null, LOGIN_USER_ID)).thenReturn(1L);

        // 调用，并断言异常：1 + 2 > 2
        assertServiceException(() -> customerService.receiveCustomer(ids, LOGIN_USER_ID, true), CUSTOMER_OWNER_EXCEED_LIMIT);
        // 断言：未领取
        assertNotReceived();
    }

    @Test
    public void testAutoPutCustomerPool() {
        // mock 方法（公海配置已启用；两个客户需要掉入公海，其中客户 2 更新负责人失败）
        CrmCustomerPoolConfigDO poolConfig = new CrmCustomerPoolConfigDO().setEnabled(true)
                .setContactExpireDays(7).setDealExpireDays(30);
        when(customerPoolConfigService.getCustomerPoolConfig()).thenReturn(poolConfig);
        when(customerMapper.selectListByAutoPool(poolConfig))
                .thenReturn(Arrays.asList(buildCustomer(1L, OWNER_USER_ID), buildCustomer(2L, OWNER_USER_ID)));
        when(customerMapper.updateOwnerUserIdById(1L, null)).thenReturn(1);
        when(customerMapper.updateOwnerUserIdById(2L, null)).thenReturn(0);
        mockSelf();

        // 调用
        int count = customerService.autoPutCustomerPool();
        // 断言：单个客户失败，不影响其它客户
        assertEquals(1, count);
        verify(permissionService).deletePermissionByBizAndLevel(BIZ_TYPE, 1L, CrmPermissionLevelEnum.OWNER.getLevel());
        verify(permissionService, never()).deletePermissionByBizAndLevel(BIZ_TYPE, 2L, CrmPermissionLevelEnum.OWNER.getLevel());
    }

    @Test
    public void testAutoPutCustomerPool_disabled() {
        // mock 方法（公海配置未启用）
        when(customerPoolConfigService.getCustomerPoolConfig()).thenReturn(new CrmCustomerPoolConfigDO().setEnabled(false));

        // 调用
        int count = customerService.autoPutCustomerPool();
        // 断言：不查询客户
        assertEquals(0, count);
        verifyNoInteractions(customerMapper);
    }

    private void mockSelf() {
        springUtilMockedStatic.when(() -> SpringUtil.getBean(CrmCustomerServiceImpl.class)).thenReturn(customerService);
    }

    private void assertNotReceived() {
        verify(customerMapper, never()).updateBatch(anyCollection());
        verify(permissionService, never()).createPermissionList(anyList());
        verify(ownerRecordService, never()).createOwnerRecordList(anyList());
    }

    private static CrmCustomerDO buildCustomer(Long id, Long ownerUserId) {
        return new CrmCustomerDO().setId(id).setName("客户" + id).setOwnerUserId(ownerUserId)
                .setLockStatus(false).setDealStatus(false);
    }

}
