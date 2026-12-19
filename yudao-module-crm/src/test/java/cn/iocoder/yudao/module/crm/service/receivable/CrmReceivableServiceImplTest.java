package cn.iocoder.yudao.module.crm.service.receivable;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;
import cn.iocoder.yudao.module.bpm.enums.task.BpmProcessInstanceStatusEnum;
import cn.iocoder.yudao.module.crm.controller.admin.receivable.vo.receivable.CrmReceivableSaveReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.contract.CrmContractDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.permission.CrmPermissionDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.receivable.CrmReceivableDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.receivable.CrmReceivablePlanDO;
import cn.iocoder.yudao.module.crm.dal.mysql.receivable.CrmReceivableMapper;
import cn.iocoder.yudao.module.crm.dal.redis.no.CrmNoRedisDAO;
import cn.iocoder.yudao.module.crm.enums.common.CrmAuditStatusEnum;
import cn.iocoder.yudao.module.crm.enums.common.CrmBizTypeEnum;
import cn.iocoder.yudao.module.crm.enums.permission.CrmPermissionLevelEnum;
import cn.iocoder.yudao.module.crm.framework.permission.core.aop.CrmPermissionAspect;
import cn.iocoder.yudao.module.crm.service.contract.CrmContractService;
import cn.iocoder.yudao.module.crm.service.permission.CrmPermissionService;
import cn.iocoder.yudao.module.crm.service.permission.bo.CrmPermissionCreateReqBO;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.crm.enums.ErrorCodeConstants.*;
import static java.util.Collections.singleton;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link CrmReceivableServiceImpl} 的单元测试类
 *
 * 通过 {@link AspectJProxyFactory} 代理真实的 Service，并织入真实的 {@link CrmPermissionAspect}，校验回款提交的数据权限
 *
 * @author 芋道源码
 */
public class CrmReceivableServiceImplTest extends BaseMockitoUnitTest {

    private static final Long RECEIVABLE_ID = 10L;
    private static final Long CONTRACT_ID = 20L;
    private static final Long PLAN_ID = 30L;
    private static final Long CUSTOMER_ID = 40L;
    private static final Long LOGIN_USER_ID = 100L;
    private static final Long OWNER_USER_ID = 200L;
    private static final Long SUBORDINATE_USER_ID = 300L;

    @InjectMocks
    private CrmReceivableServiceImpl receivableService;
    @InjectMocks
    private CrmPermissionAspect crmPermissionAspect;

    @Mock
    private CrmReceivableMapper receivableMapper;
    @Mock
    private CrmNoRedisDAO noRedisDAO;
    @Mock
    private CrmContractService contractService;
    @Mock
    private CrmReceivablePlanService receivablePlanService;
    @Mock
    private CrmPermissionService permissionService;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private BpmProcessInstanceApi bpmProcessInstanceApi;
    @Mock
    private PermissionCommonApi permissionCommonApi;

    /**
     * 织入 {@link CrmPermissionAspect} 后的 Service 代理
     */
    private CrmReceivableService receivableServiceProxy;

    private MockedStatic<SpringUtil> springUtilMockedStatic;

    @BeforeEach
    public void setUp() {
        // 代理真实的 Service，织入真实的数据权限切面
        AspectJProxyFactory proxyFactory = new AspectJProxyFactory(receivableService);
        proxyFactory.setProxyTargetClass(true);
        proxyFactory.addAspect(crmPermissionAspect);
        receivableServiceProxy = proxyFactory.getProxy();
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
    public void testSubmitReceivable_noPermission() {
        // mock 方法：该回款没有任何数据权限
        mockCrmAdmin(false);
        mockReceivablePermissions(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> receivableServiceProxy.submitReceivable(RECEIVABLE_ID, LOGIN_USER_ID),
                CRM_PERMISSION_DENIED, CrmBizTypeEnum.CRM_RECEIVABLE.getName());
        // 断言：未读写回款，未发起审批流程
        verifyNoInteractions(receivableMapper, bpmProcessInstanceApi);
    }

    @Test
    public void testSubmitReceivable_otherOwner() {
        // mock 方法：该回款的负责人是其他人，当前用户不在团队内，也没有下级
        mockCrmAdmin(false);
        mockReceivablePermissions(Collections.singletonList(
                buildPermission(OWNER_USER_ID, CrmPermissionLevelEnum.OWNER)));
        when(adminUserApi.getUserListBySubordinate(LOGIN_USER_ID)).thenReturn(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> receivableServiceProxy.submitReceivable(RECEIVABLE_ID, LOGIN_USER_ID),
                CRM_PERMISSION_DENIED, CrmBizTypeEnum.CRM_RECEIVABLE.getName());
        // 断言：未读写回款，未发起审批流程
        verifyNoInteractions(receivableMapper, bpmProcessInstanceApi);
    }

    @Test
    public void testSubmitReceivable_readOnly() {
        // mock 方法：当前用户只有 READ 权限
        mockCrmAdmin(false);
        mockReceivablePermissions(Arrays.asList(
                buildPermission(OWNER_USER_ID, CrmPermissionLevelEnum.OWNER),
                buildPermission(LOGIN_USER_ID, CrmPermissionLevelEnum.READ)));
        when(adminUserApi.getUserListBySubordinate(LOGIN_USER_ID)).thenReturn(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> receivableServiceProxy.submitReceivable(RECEIVABLE_ID, LOGIN_USER_ID),
                CRM_PERMISSION_DENIED, CrmBizTypeEnum.CRM_RECEIVABLE.getName());
        // 断言：未读写回款，未发起审批流程
        verifyNoInteractions(receivableMapper, bpmProcessInstanceApi);
    }

    @Test
    public void testSubmitReceivable_write() {
        // mock 方法：当前用户有 WRITE 权限
        mockCrmAdmin(false);
        mockReceivablePermissions(Arrays.asList(
                buildPermission(OWNER_USER_ID, CrmPermissionLevelEnum.OWNER),
                buildPermission(LOGIN_USER_ID, CrmPermissionLevelEnum.WRITE)));
        mockDraftReceivableAndProcess();

        // 调用
        receivableServiceProxy.submitReceivable(RECEIVABLE_ID, LOGIN_USER_ID);
        // 断言
        assertReceivableSubmitted();
    }

    @Test
    public void testSubmitReceivable_owner() {
        // mock 方法：当前用户是负责人
        mockCrmAdmin(false);
        mockReceivablePermissions(Collections.singletonList(
                buildPermission(LOGIN_USER_ID, CrmPermissionLevelEnum.OWNER)));
        mockDraftReceivableAndProcess();

        // 调用
        receivableServiceProxy.submitReceivable(RECEIVABLE_ID, LOGIN_USER_ID);
        // 断言
        assertReceivableSubmitted();
    }

    @Test
    public void testSubmitReceivable_subordinateOwner() {
        // mock 方法：当前用户的下级是负责人
        mockCrmAdmin(false);
        mockReceivablePermissions(Collections.singletonList(
                buildPermission(SUBORDINATE_USER_ID, CrmPermissionLevelEnum.OWNER)));
        when(adminUserApi.getUserListBySubordinate(LOGIN_USER_ID)).thenReturn(Collections.singletonList(
                new AdminUserRespDTO().setId(SUBORDINATE_USER_ID)));
        mockDraftReceivableAndProcess();

        // 调用
        receivableServiceProxy.submitReceivable(RECEIVABLE_ID, LOGIN_USER_ID);
        // 断言
        assertReceivableSubmitted();
    }

    @Test
    public void testSubmitReceivable_crmAdmin() {
        // mock 方法：当前用户是 CRM 管理员，不在团队内
        mockCrmAdmin(true);
        mockReceivablePermissions(Collections.singletonList(
                buildPermission(OWNER_USER_ID, CrmPermissionLevelEnum.OWNER)));
        mockDraftReceivableAndProcess();

        // 调用
        receivableServiceProxy.submitReceivable(RECEIVABLE_ID, LOGIN_USER_ID);
        // 断言
        assertReceivableSubmitted();
        verifyNoInteractions(adminUserApi);
    }

    // ========== 回款金额 ==========

    @Test
    public void testCreateReceivable_success() {
        // 准备参数：关联第 1 期回款计划，回款 500
        CrmReceivableSaveReqVO reqVO = new CrmReceivableSaveReqVO().setOwnerUserId(OWNER_USER_ID)
                .setCustomerId(999L).setContractId(CONTRACT_ID).setPlanId(PLAN_ID).setPrice(new BigDecimal("500"));
        // mock 方法（合同已审批通过，总金额 1000；已有审批通过 300、审批中 200 的回款）
        mockContract(CrmAuditStatusEnum.APPROVE);
        mockContractReceivables(buildReceivable(1L, "300", CrmAuditStatusEnum.APPROVE),
                buildReceivable(2L, "200", CrmAuditStatusEnum.PROCESS));
        // mock 方法（回款计划还没有回款；回款编号）
        when(receivablePlanService.getReceivablePlan(PLAN_ID)).thenReturn(new CrmReceivablePlanDO().setId(PLAN_ID).setPeriod(1));
        when(noRedisDAO.generate(CrmNoRedisDAO.RECEIVABLE_NO_PREFIX)).thenReturn("HK20240101000001");
        // mock 方法（插入回款时，由数据库生成主键）
        when(receivableMapper.insert(any(CrmReceivableDO.class))).thenAnswer(invocation -> {
            CrmReceivableDO receivable = invocation.getArgument(0);
            receivable.setId(RECEIVABLE_ID);
            return 1;
        });

        // 调用
        Long receivableId = receivableService.createReceivable(reqVO);
        // 断言：返回新回款的编号；回款为草稿，客户编号以合同为准
        assertEquals(RECEIVABLE_ID, receivableId);
        verify(receivableMapper).insert(argThat((CrmReceivableDO receivable) ->
                Objects.equals(receivable.getNo(), "HK20240101000001")
                        && Objects.equals(receivable.getAuditStatus(), CrmAuditStatusEnum.DRAFT.getStatus())
                        && Objects.equals(receivable.getCustomerId(), CUSTOMER_ID)
                        && receivable.getPrice().compareTo(new BigDecimal("500")) == 0));
        // 断言：负责人的数据权限、回款计划的回写，用的都是新回款的编号
        verify(permissionService).createPermission(argThat((CrmPermissionCreateReqBO createReqBO) ->
                Objects.equals(createReqBO.getBizType(), CrmBizTypeEnum.CRM_RECEIVABLE.getType())
                        && Objects.equals(createReqBO.getBizId(), RECEIVABLE_ID)
                        && Objects.equals(createReqBO.getUserId(), OWNER_USER_ID)
                        && CrmPermissionLevelEnum.isOwner(createReqBO.getLevel())));
        verify(receivablePlanService).updateReceivablePlanReceivableId(PLAN_ID, RECEIVABLE_ID);
    }

    @Test
    public void testCreateReceivable_priceExceedsLimit() {
        // 准备参数：回款 600
        CrmReceivableSaveReqVO reqVO = new CrmReceivableSaveReqVO().setOwnerUserId(OWNER_USER_ID)
                .setContractId(CONTRACT_ID).setPrice(new BigDecimal("600"));
        // mock 方法（合同总金额 1000；已有审批通过 300、审批中 200 的回款，剩余 500）
        mockContract(CrmAuditStatusEnum.APPROVE);
        mockContractReceivables(buildReceivable(1L, "300", CrmAuditStatusEnum.APPROVE),
                buildReceivable(2L, "200", CrmAuditStatusEnum.PROCESS));

        // 调用，并断言异常
        assertServiceException(() -> receivableService.createReceivable(reqVO),
                RECEIVABLE_CREATE_FAIL_PRICE_EXCEEDS_LIMIT, new BigDecimal("500"));
        // 断言：未新增回款和数据权限
        verify(receivableMapper, never()).insert(any(CrmReceivableDO.class));
        verifyNoInteractions(permissionService);
    }

    @Test
    public void testCreateReceivable_contractNotApprove() {
        // 准备参数
        CrmReceivableSaveReqVO reqVO = new CrmReceivableSaveReqVO().setOwnerUserId(OWNER_USER_ID)
                .setContractId(CONTRACT_ID).setPrice(new BigDecimal("500"));
        // mock 方法（合同还在审批中）
        mockContract(CrmAuditStatusEnum.PROCESS);
        mockContractReceivables();

        // 调用，并断言异常
        assertServiceException(() -> receivableService.createReceivable(reqVO), RECEIVABLE_CREATE_FAIL_CONTRACT_NOT_APPROVE);
        // 断言：未新增回款和数据权限
        verify(receivableMapper, never()).insert(any(CrmReceivableDO.class));
        verifyNoInteractions(permissionService);
    }

    @Test
    public void testCreateReceivable_planExistsReceivable() {
        // 准备参数
        CrmReceivableSaveReqVO reqVO = new CrmReceivableSaveReqVO().setOwnerUserId(OWNER_USER_ID)
                .setContractId(CONTRACT_ID).setPlanId(PLAN_ID).setPrice(new BigDecimal("500"));
        // mock 方法（合同已审批通过；回款计划已有回款）
        mockContract(CrmAuditStatusEnum.APPROVE);
        mockContractReceivables();
        when(receivablePlanService.getReceivablePlan(PLAN_ID))
                .thenReturn(new CrmReceivablePlanDO().setId(PLAN_ID).setPeriod(1).setReceivableId(99L));

        // 调用，并断言异常
        assertServiceException(() -> receivableService.createReceivable(reqVO), RECEIVABLE_PLAN_EXISTS_RECEIVABLE);
        // 断言：未新增回款和数据权限
        verify(receivableMapper, never()).insert(any(CrmReceivableDO.class));
        verifyNoInteractions(permissionService);
    }

    // ========== 回款状态 ==========

    @Test
    public void testUpdateReceivable_approved() {
        // 准备参数
        CrmReceivableSaveReqVO reqVO = new CrmReceivableSaveReqVO().setId(RECEIVABLE_ID).setPrice(new BigDecimal("300"));
        // mock 方法（回款已审批通过）
        when(receivableMapper.selectById(RECEIVABLE_ID))
                .thenReturn(buildReceivable(RECEIVABLE_ID, "300", CrmAuditStatusEnum.APPROVE));

        // 调用，并断言异常：只有草稿可以编辑
        assertServiceException(() -> receivableService.updateReceivable(reqVO), RECEIVABLE_UPDATE_FAIL_EDITING_PROHIBITED);
        // 断言：未更新
        verify(receivableMapper, never()).updateById(any(CrmReceivableDO.class));
    }

    @Test
    public void testUpdateReceivable_process() {
        // 准备参数
        CrmReceivableSaveReqVO reqVO = new CrmReceivableSaveReqVO().setId(RECEIVABLE_ID).setPrice(new BigDecimal("300"));
        // mock 方法（回款审批中）
        when(receivableMapper.selectById(RECEIVABLE_ID))
                .thenReturn(buildReceivable(RECEIVABLE_ID, "300", CrmAuditStatusEnum.PROCESS));

        // 调用，并断言异常：只有草稿可以编辑
        assertServiceException(() -> receivableService.updateReceivable(reqVO), RECEIVABLE_UPDATE_FAIL_EDITING_PROHIBITED);
        // 断言：未更新
        verify(receivableMapper, never()).updateById(any(CrmReceivableDO.class));
    }

    @Test
    public void testUpdateReceivable_draft() {
        // 准备参数
        CrmReceivableSaveReqVO reqVO = new CrmReceivableSaveReqVO().setId(RECEIVABLE_ID).setPrice(new BigDecimal("500"));
        // mock 方法（回款是草稿；合同总金额 1000，审批中、审批通过的回款共 300）
        when(receivableMapper.selectById(RECEIVABLE_ID))
                .thenReturn(buildReceivable(RECEIVABLE_ID, "300", CrmAuditStatusEnum.DRAFT));
        mockContract(CrmAuditStatusEnum.APPROVE);
        mockContractReceivables(buildReceivable(1L, "300", CrmAuditStatusEnum.APPROVE));

        // 调用
        receivableService.updateReceivable(reqVO);
        // 断言：更新金额，负责人、合同保持原值
        verify(receivableMapper).updateById(argThat((CrmReceivableDO receivable) ->
                Objects.equals(receivable.getId(), RECEIVABLE_ID)
                        && new BigDecimal("500").compareTo(receivable.getPrice()) == 0
                        && Objects.equals(receivable.getOwnerUserId(), OWNER_USER_ID)
                        && Objects.equals(receivable.getContractId(), CONTRACT_ID)));
    }

    @Test
    public void testUpdateReceivableAuditStatus_reject() {
        // mock 方法（回款审批中）
        when(receivableMapper.selectById(RECEIVABLE_ID))
                .thenReturn(buildReceivable(RECEIVABLE_ID, "300", CrmAuditStatusEnum.PROCESS));

        // 调用：入参是流程实例事件里的状态
        receivableService.updateReceivableAuditStatus(RECEIVABLE_ID, BpmProcessInstanceStatusEnum.REJECT.getStatus());
        // 断言：只更新审批状态
        verify(receivableMapper).updateById(argThat((CrmReceivableDO receivable) ->
                Objects.equals(receivable.getId(), RECEIVABLE_ID)
                        && Objects.equals(receivable.getAuditStatus(), CrmAuditStatusEnum.REJECT.getStatus())
                        && receivable.getPrice() == null));
    }

    @Test
    public void testUpdateReceivableAuditStatus_notProcess() {
        // mock 方法（回款是草稿）
        when(receivableMapper.selectById(RECEIVABLE_ID))
                .thenReturn(buildReceivable(RECEIVABLE_ID, "300", CrmAuditStatusEnum.DRAFT));

        // 调用，并断言异常：只有审批中可以更新审批结果
        assertServiceException(() -> receivableService.updateReceivableAuditStatus(RECEIVABLE_ID,
                BpmProcessInstanceStatusEnum.APPROVE.getStatus()), RECEIVABLE_UPDATE_AUDIT_STATUS_FAIL_NOT_PROCESS);
        // 断言：未更新
        verify(receivableMapper, never()).updateById(any(CrmReceivableDO.class));
    }

    // ========== 删除回款 ==========

    @Test
    public void testDeleteReceivable_success() {
        // mock 方法（回款是草稿，没有关联回款计划）
        when(receivableMapper.selectById(RECEIVABLE_ID))
                .thenReturn(buildReceivable(RECEIVABLE_ID, "300", CrmAuditStatusEnum.DRAFT));

        // 调用
        receivableService.deleteReceivable(RECEIVABLE_ID);
        // 断言：删除回款和数据权限
        verify(receivableMapper).deleteById(RECEIVABLE_ID);
        verify(permissionService).deletePermissionByBiz(CrmBizTypeEnum.CRM_RECEIVABLE.getType(), RECEIVABLE_ID);
    }

    @Test
    public void testDeleteReceivable_approved() {
        // mock 方法（回款已审批通过）
        when(receivableMapper.selectById(RECEIVABLE_ID))
                .thenReturn(buildReceivable(RECEIVABLE_ID, "300", CrmAuditStatusEnum.APPROVE));

        // 调用，并断言异常
        assertServiceException(() -> receivableService.deleteReceivable(RECEIVABLE_ID), RECEIVABLE_DELETE_FAIL_IS_APPROVE);
        // 断言：未删除
        verify(receivableMapper, never()).deleteById(RECEIVABLE_ID);
        verifyNoInteractions(permissionService);
    }

    @Test
    public void testDeleteReceivable_usedByPlan() {
        // mock 方法（回款是草稿，关联的回款计划还存在）
        when(receivableMapper.selectById(RECEIVABLE_ID))
                .thenReturn(buildReceivable(RECEIVABLE_ID, "300", CrmAuditStatusEnum.DRAFT).setPlanId(PLAN_ID));
        when(receivablePlanService.getReceivablePlan(PLAN_ID)).thenReturn(new CrmReceivablePlanDO().setId(PLAN_ID));

        // 调用，并断言异常
        assertServiceException(() -> receivableService.deleteReceivable(RECEIVABLE_ID), RECEIVABLE_DELETE_FAIL);
        // 断言：未删除
        verify(receivableMapper, never()).deleteById(RECEIVABLE_ID);
        verifyNoInteractions(permissionService);
    }

    private void mockContract(CrmAuditStatusEnum auditStatus) {
        when(contractService.validateContract(CONTRACT_ID)).thenReturn(new CrmContractDO().setId(CONTRACT_ID)
                .setCustomerId(CUSTOMER_ID).setTotalPrice(new BigDecimal("1000")).setAuditStatus(auditStatus.getStatus()));
    }

    private void mockContractReceivables(CrmReceivableDO... receivables) {
        when(receivableMapper.selectListByContractIdAndAuditStatuses(CONTRACT_ID,
                Arrays.asList(CrmAuditStatusEnum.APPROVE.getStatus(), CrmAuditStatusEnum.PROCESS.getStatus())))
                .thenReturn(new ArrayList<>(Arrays.asList(receivables)));
    }

    private static CrmReceivableDO buildReceivable(Long id, String price, CrmAuditStatusEnum auditStatus) {
        return new CrmReceivableDO().setId(id).setNo("HK00" + id).setContractId(CONTRACT_ID).setCustomerId(CUSTOMER_ID)
                .setOwnerUserId(OWNER_USER_ID).setPrice(new BigDecimal(price)).setAuditStatus(auditStatus.getStatus());
    }

    private void mockCrmAdmin(boolean crmAdmin) {
        springUtilMockedStatic.when(() -> SpringUtil.getBean(PermissionCommonApi.class)).thenReturn(permissionCommonApi);
        when(permissionCommonApi.hasAnyRoles(LOGIN_USER_ID, RoleCodeEnum.CRM_ADMIN.getCode())).thenReturn(crmAdmin);
    }

    private void mockReceivablePermissions(List<CrmPermissionDO> permissions) {
        when(permissionService.getPermissionListByBiz(CrmBizTypeEnum.CRM_RECEIVABLE.getType(), singleton(RECEIVABLE_ID)))
                .thenReturn(permissions);
    }

    private void mockDraftReceivableAndProcess() {
        when(receivableMapper.selectById(RECEIVABLE_ID)).thenReturn(new CrmReceivableDO().setId(RECEIVABLE_ID)
                .setNo("HK001").setAuditStatus(CrmAuditStatusEnum.DRAFT.getStatus()));
        when(bpmProcessInstanceApi.createProcessInstance(eq(LOGIN_USER_ID), argThat((BpmProcessInstanceCreateReqDTO reqDTO) ->
                Objects.equals(reqDTO.getProcessDefinitionKey(), CrmReceivableServiceImpl.BPM_PROCESS_DEFINITION_KEY)
                        && Objects.equals(reqDTO.getBusinessKey(), String.valueOf(RECEIVABLE_ID)))))
                .thenReturn("process-instance-id");
    }

    private void assertReceivableSubmitted() {
        verify(receivableMapper).updateById(argThat((CrmReceivableDO receivable) ->
                Objects.equals(receivable.getId(), RECEIVABLE_ID)
                        && Objects.equals(receivable.getProcessInstanceId(), "process-instance-id")
                        && Objects.equals(receivable.getAuditStatus(), CrmAuditStatusEnum.PROCESS.getStatus())));
    }

    private static CrmPermissionDO buildPermission(Long userId, CrmPermissionLevelEnum level) {
        return new CrmPermissionDO().setBizType(CrmBizTypeEnum.CRM_RECEIVABLE.getType()).setBizId(RECEIVABLE_ID)
                .setUserId(userId).setLevel(level.getLevel());
    }

}
