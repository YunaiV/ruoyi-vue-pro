package cn.iocoder.yudao.module.crm.service.contract;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;
import cn.iocoder.yudao.module.bpm.enums.task.BpmProcessInstanceStatusEnum;
import cn.iocoder.yudao.module.crm.controller.admin.contract.vo.contract.CrmContractSaveReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.contract.CrmContractDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.contract.CrmContractProductDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.permission.CrmPermissionDO;
import cn.iocoder.yudao.module.crm.dal.mysql.contract.CrmContractMapper;
import cn.iocoder.yudao.module.crm.dal.mysql.contract.CrmContractProductMapper;
import cn.iocoder.yudao.module.crm.dal.redis.no.CrmNoRedisDAO;
import cn.iocoder.yudao.module.crm.enums.common.CrmAuditStatusEnum;
import cn.iocoder.yudao.module.crm.enums.common.CrmBizTypeEnum;
import cn.iocoder.yudao.module.crm.enums.permission.CrmPermissionLevelEnum;
import cn.iocoder.yudao.module.crm.framework.permission.core.aop.CrmPermissionAspect;
import cn.iocoder.yudao.module.crm.service.business.CrmBusinessService;
import cn.iocoder.yudao.module.crm.service.contact.CrmContactService;
import cn.iocoder.yudao.module.crm.service.customer.CrmCustomerService;
import cn.iocoder.yudao.module.crm.service.permission.CrmPermissionService;
import cn.iocoder.yudao.module.crm.service.permission.bo.CrmPermissionCreateReqBO;
import cn.iocoder.yudao.module.crm.service.product.CrmProductService;
import cn.iocoder.yudao.module.crm.service.receivable.CrmReceivableService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.enums.permission.RoleCodeEnum;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.crm.enums.ErrorCodeConstants.*;
import static java.util.Collections.singleton;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link CrmContractServiceImpl} 的单元测试类
 *
 * 通过 {@link AspectJProxyFactory} 代理真实的 Service，并织入真实的 {@link CrmPermissionAspect}，校验合同提交的数据权限
 *
 * @author 芋道源码
 */
public class CrmContractServiceImplTest extends BaseMockitoUnitTest {

    private static final Long CONTRACT_ID = 10L;
    private static final Long LOGIN_USER_ID = 100L;
    private static final Long OWNER_USER_ID = 200L;
    private static final Long SUBORDINATE_USER_ID = 300L;

    @InjectMocks
    private CrmContractServiceImpl contractService;
    @InjectMocks
    private CrmPermissionAspect crmPermissionAspect;

    @Mock
    private CrmContractMapper contractMapper;
    @Mock
    private CrmContractProductMapper contractProductMapper;
    @Mock
    private CrmNoRedisDAO noRedisDAO;
    @Mock
    private CrmPermissionService crmPermissionService;
    @Mock
    private CrmProductService productService;
    @Mock
    private CrmCustomerService customerService;
    @Mock
    private CrmBusinessService businessService;
    @Mock
    private CrmContactService contactService;
    @Mock
    private CrmContractConfigService contractConfigService;
    @Mock
    private CrmReceivableService receivableService;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private BpmProcessInstanceApi bpmProcessInstanceApi;
    @Mock
    private PermissionCommonApi permissionCommonApi;

    /**
     * 织入 {@link CrmPermissionAspect} 后的 Service 代理
     */
    private CrmContractService contractServiceProxy;

    private MockedStatic<SpringUtil> springUtilMockedStatic;

    @BeforeEach
    public void setUp() {
        // 代理真实的 Service，织入真实的数据权限切面
        AspectJProxyFactory proxyFactory = new AspectJProxyFactory(contractService);
        proxyFactory.setProxyTargetClass(true);
        proxyFactory.addAspect(crmPermissionAspect);
        contractServiceProxy = proxyFactory.getProxy();
        // mock CrmPermissionUtils#isCrmAdmin() 使用的 PermissionCommonApi，在 mockCrmAdmin 方法中按需 mock 返回值
        springUtilMockedStatic = mockStatic(SpringUtil.class);
        // mock 登录用户
        MockHttpServletRequest request = new MockHttpServletRequest();
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(LOGIN_USER_ID), request);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    public void tearDown() {
        springUtilMockedStatic.close();
        RequestContextHolder.resetRequestAttributes();
        SecurityContextHolder.clearContext();
    }

    @Test
    public void testSubmitContract_noPermission() {
        // mock 方法：该合同没有任何数据权限
        mockCrmAdmin(false);
        mockContractPermissions(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> contractServiceProxy.submitContract(CONTRACT_ID, LOGIN_USER_ID),
                CRM_PERMISSION_DENIED, CrmBizTypeEnum.CRM_CONTRACT.getName());
        // 断言：未读写合同，未发起审批流程
        verifyNoInteractions(contractMapper, bpmProcessInstanceApi);
    }

    @Test
    public void testSubmitContract_otherOwner() {
        // mock 方法：该合同的负责人是其他人，当前用户不在团队内，也没有下级
        mockCrmAdmin(false);
        mockContractPermissions(Collections.singletonList(
                buildPermission(OWNER_USER_ID, CrmPermissionLevelEnum.OWNER)));
        when(adminUserApi.getUserListBySubordinate(LOGIN_USER_ID)).thenReturn(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> contractServiceProxy.submitContract(CONTRACT_ID, LOGIN_USER_ID),
                CRM_PERMISSION_DENIED, CrmBizTypeEnum.CRM_CONTRACT.getName());
        // 断言：未读写合同，未发起审批流程
        verifyNoInteractions(contractMapper, bpmProcessInstanceApi);
    }

    @Test
    public void testSubmitContract_readOnly() {
        // mock 方法：当前用户只有 READ 权限
        mockCrmAdmin(false);
        mockContractPermissions(Arrays.asList(
                buildPermission(OWNER_USER_ID, CrmPermissionLevelEnum.OWNER),
                buildPermission(LOGIN_USER_ID, CrmPermissionLevelEnum.READ)));
        when(adminUserApi.getUserListBySubordinate(LOGIN_USER_ID)).thenReturn(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> contractServiceProxy.submitContract(CONTRACT_ID, LOGIN_USER_ID),
                CRM_PERMISSION_DENIED, CrmBizTypeEnum.CRM_CONTRACT.getName());
        // 断言：未读写合同，未发起审批流程
        verifyNoInteractions(contractMapper, bpmProcessInstanceApi);
    }

    @Test
    public void testSubmitContract_write() {
        // mock 方法：当前用户有 WRITE 权限
        mockCrmAdmin(false);
        mockContractPermissions(Arrays.asList(
                buildPermission(OWNER_USER_ID, CrmPermissionLevelEnum.OWNER),
                buildPermission(LOGIN_USER_ID, CrmPermissionLevelEnum.WRITE)));
        mockDraftContractAndProcess();

        // 调用
        contractServiceProxy.submitContract(CONTRACT_ID, LOGIN_USER_ID);
        // 断言
        assertContractSubmitted();
    }

    @Test
    public void testSubmitContract_owner() {
        // mock 方法：当前用户是负责人
        mockCrmAdmin(false);
        mockContractPermissions(Collections.singletonList(
                buildPermission(LOGIN_USER_ID, CrmPermissionLevelEnum.OWNER)));
        mockDraftContractAndProcess();

        // 调用
        contractServiceProxy.submitContract(CONTRACT_ID, LOGIN_USER_ID);
        // 断言
        assertContractSubmitted();
    }

    @Test
    public void testSubmitContract_subordinateOwner() {
        // mock 方法：当前用户的下级是负责人
        mockCrmAdmin(false);
        mockContractPermissions(Collections.singletonList(
                buildPermission(SUBORDINATE_USER_ID, CrmPermissionLevelEnum.OWNER)));
        when(adminUserApi.getUserListBySubordinate(LOGIN_USER_ID)).thenReturn(Collections.singletonList(
                new AdminUserRespDTO().setId(SUBORDINATE_USER_ID)));
        mockDraftContractAndProcess();

        // 调用
        contractServiceProxy.submitContract(CONTRACT_ID, LOGIN_USER_ID);
        // 断言
        assertContractSubmitted();
    }

    @Test
    public void testSubmitContract_crmAdmin() {
        // mock 方法：当前用户是 CRM 管理员，不在团队内
        mockCrmAdmin(true);
        mockContractPermissions(Collections.singletonList(
                buildPermission(OWNER_USER_ID, CrmPermissionLevelEnum.OWNER)));
        mockDraftContractAndProcess();

        // 调用
        contractServiceProxy.submitContract(CONTRACT_ID, LOGIN_USER_ID);
        // 断言
        assertContractSubmitted();
        verifyNoInteractions(adminUserApi);
    }

    // ========== 合同金额 ==========

    @Test
    public void testCreateContract_calculateTotalPrice() {
        // 准备参数：一个产品项，合同价格 80、数量 2，整单折扣 10%
        CrmContractSaveReqVO reqVO = new CrmContractSaveReqVO().setName("合同001").setCustomerId(20L)
                .setOwnerUserId(OWNER_USER_ID).setDiscountPercent(new BigDecimal("10")).setTotalPrice(new BigDecimal("999"))
                .setProducts(Collections.singletonList(new CrmContractSaveReqVO.Product(1L,
                        new BigDecimal("100"), new BigDecimal("80"), 2)));
        // mock 方法（合同编号）
        when(noRedisDAO.generate(CrmNoRedisDAO.CONTRACT_NO_PREFIX)).thenReturn("HT20240101000001");

        // 调用
        contractService.createContract(reqVO, LOGIN_USER_ID);
        // 断言：产品总金额 = 80 * 2 = 160，合同总金额 = 160 - 160 * 10% = 144，不使用传入的合同金额
        verify(contractMapper).insert(argThat((CrmContractDO contract) ->
                Objects.equals(contract.getNo(), "HT20240101000001")
                        && contract.getTotalProductPrice().compareTo(new BigDecimal("160")) == 0
                        && contract.getTotalPrice().compareTo(new BigDecimal("144")) == 0));
        verify(contractProductMapper).insertBatch(argThat((Collection<CrmContractProductDO> contractProducts) ->
                contractProducts.size() == 1
                        && contractProducts.iterator().next().getTotalPrice().compareTo(new BigDecimal("160")) == 0));
        // 断言：负责人的数据权限，属于合同的负责人，不是当前用户
        verify(crmPermissionService).createPermission(argThat((CrmPermissionCreateReqBO createReqBO) ->
                Objects.equals(createReqBO.getBizType(), CrmBizTypeEnum.CRM_CONTRACT.getType())
                        && Objects.equals(createReqBO.getUserId(), OWNER_USER_ID)
                        && CrmPermissionLevelEnum.isOwner(createReqBO.getLevel())));
    }

    @Test
    public void testCreateContract_withoutProducts() {
        // 准备参数：没有产品项，手工填写合同金额
        CrmContractSaveReqVO reqVO = new CrmContractSaveReqVO().setName("合同001").setCustomerId(20L)
                .setOwnerUserId(OWNER_USER_ID).setDiscountPercent(new BigDecimal("10")).setTotalPrice(new BigDecimal("500"));
        // mock 方法（合同编号）
        when(noRedisDAO.generate(CrmNoRedisDAO.CONTRACT_NO_PREFIX)).thenReturn("HT20240101000001");

        // 调用
        contractService.createContract(reqVO, LOGIN_USER_ID);
        // 断言：产品总金额为 0，合同总金额以传入值为准
        verify(contractMapper).insert(argThat((CrmContractDO contract) ->
                contract.getTotalProductPrice().compareTo(BigDecimal.ZERO) == 0
                        && contract.getTotalPrice().compareTo(new BigDecimal("500")) == 0));
        verify(contractProductMapper, never()).insertBatch(anyCollection());
    }

    // ========== 合同状态 ==========

    @Test
    public void testUpdateContract_approved() {
        // 准备参数
        CrmContractSaveReqVO reqVO = new CrmContractSaveReqVO().setId(CONTRACT_ID).setName("合同001");
        // mock 方法（合同已审批通过）
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(new CrmContractDO().setId(CONTRACT_ID)
                .setName("合同001").setAuditStatus(CrmAuditStatusEnum.APPROVE.getStatus()));

        // 调用，并断言异常：只有草稿、审批中可以编辑
        assertServiceException(() -> contractService.updateContract(reqVO), CONTRACT_UPDATE_FAIL_NOT_DRAFT);
        // 断言：未更新合同和产品项
        verify(contractMapper, never()).updateById(any(CrmContractDO.class));
        verifyNoInteractions(contractProductMapper);
    }

    @Test
    public void testUpdateContractAuditStatus_approve() {
        // mock 方法（合同审批中）
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(new CrmContractDO().setId(CONTRACT_ID)
                .setName("合同001").setAuditStatus(CrmAuditStatusEnum.PROCESS.getStatus()));

        // 调用：入参是流程实例事件里的状态
        contractService.updateContractAuditStatus(CONTRACT_ID, BpmProcessInstanceStatusEnum.APPROVE.getStatus());
        // 断言：只更新审批状态
        verify(contractMapper).updateById(argThat((CrmContractDO contract) ->
                Objects.equals(contract.getId(), CONTRACT_ID)
                        && Objects.equals(contract.getAuditStatus(), CrmAuditStatusEnum.APPROVE.getStatus())
                        && contract.getProcessInstanceId() == null));
    }

    @Test
    public void testUpdateContractAuditStatus_notProcess() {
        // mock 方法（合同是草稿）
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(new CrmContractDO().setId(CONTRACT_ID)
                .setName("合同001").setAuditStatus(CrmAuditStatusEnum.DRAFT.getStatus()));

        // 调用，并断言异常：只有审批中可以更新审批结果
        assertServiceException(() -> contractService.updateContractAuditStatus(CONTRACT_ID,
                BpmProcessInstanceStatusEnum.APPROVE.getStatus()), CONTRACT_UPDATE_AUDIT_STATUS_FAIL_NOT_PROCESS);
        // 断言：未更新
        verify(contractMapper, never()).updateById(any(CrmContractDO.class));
    }

    // ========== 删除合同 ==========

    @Test
    public void testDeleteContract_success() {
        // mock 方法（合同记录；没有被回款使用）
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(new CrmContractDO().setId(CONTRACT_ID).setName("合同001"));

        // 调用
        contractService.deleteContract(CONTRACT_ID);
        // 断言：删除合同、合同产品和数据权限
        verify(contractMapper).deleteById(CONTRACT_ID);
        verify(contractProductMapper).deleteListByContractId(CONTRACT_ID);
        verify(crmPermissionService).deletePermissionByBiz(CrmBizTypeEnum.CRM_CONTRACT.getType(), CONTRACT_ID);
    }

    @Test
    public void testDeleteContract_hasReceivable() {
        // mock 方法（合同记录；已被回款使用）
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(new CrmContractDO().setId(CONTRACT_ID).setName("合同001"));
        when(receivableService.getReceivableCountByContractId(CONTRACT_ID)).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> contractService.deleteContract(CONTRACT_ID), CONTRACT_DELETE_FAIL);
        // 断言：未删除
        verify(contractMapper, never()).deleteById(CONTRACT_ID);
        verifyNoInteractions(contractProductMapper, crmPermissionService);
    }

    private void mockCrmAdmin(boolean crmAdmin) {
        springUtilMockedStatic.when(() -> SpringUtil.getBean(PermissionCommonApi.class)).thenReturn(permissionCommonApi);
        when(permissionCommonApi.hasAnyRoles(LOGIN_USER_ID, RoleCodeEnum.CRM_ADMIN.getCode())).thenReturn(crmAdmin);
    }

    private void mockContractPermissions(List<CrmPermissionDO> permissions) {
        when(crmPermissionService.getPermissionListByBiz(CrmBizTypeEnum.CRM_CONTRACT.getType(), singleton(CONTRACT_ID)))
                .thenReturn(permissions);
    }

    private void mockDraftContractAndProcess() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(new CrmContractDO().setId(CONTRACT_ID)
                .setName("合同001").setAuditStatus(CrmAuditStatusEnum.DRAFT.getStatus()));
        when(bpmProcessInstanceApi.createProcessInstance(eq(LOGIN_USER_ID), argThat((BpmProcessInstanceCreateReqDTO reqDTO) ->
                Objects.equals(reqDTO.getProcessDefinitionKey(), CrmContractServiceImpl.BPM_PROCESS_DEFINITION_KEY)
                        && Objects.equals(reqDTO.getBusinessKey(), String.valueOf(CONTRACT_ID)))))
                .thenReturn("process-instance-id");
    }

    private void assertContractSubmitted() {
        verify(contractMapper).updateById(argThat((CrmContractDO contract) ->
                Objects.equals(contract.getId(), CONTRACT_ID)
                        && Objects.equals(contract.getProcessInstanceId(), "process-instance-id")
                        && Objects.equals(contract.getAuditStatus(), CrmAuditStatusEnum.PROCESS.getStatus())));
    }

    private static CrmPermissionDO buildPermission(Long userId, CrmPermissionLevelEnum level) {
        return new CrmPermissionDO().setBizType(CrmBizTypeEnum.CRM_CONTRACT.getType()).setBizId(CONTRACT_ID)
                .setUserId(userId).setLevel(level.getLevel());
    }

}
