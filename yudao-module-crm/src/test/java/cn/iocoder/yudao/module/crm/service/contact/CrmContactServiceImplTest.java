package cn.iocoder.yudao.module.crm.service.contact;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.biz.system.logger.OperateLogCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.logger.dto.OperateLogCreateReqDTO;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.operatelog.config.YudaoOperateLogConfiguration;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.contact.vo.CrmContactBusinessReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.contact.vo.CrmContactPageReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.contact.vo.CrmContactSaveReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.business.CrmBusinessDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.contact.CrmContactDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.customer.CrmCustomerDO;
import cn.iocoder.yudao.module.crm.dal.mysql.contact.CrmContactMapper;
import cn.iocoder.yudao.module.crm.enums.common.CrmBizTypeEnum;
import cn.iocoder.yudao.module.crm.enums.permission.CrmPermissionLevelEnum;
import cn.iocoder.yudao.module.crm.framework.operatelog.core.SysAdminUserParseFunction;
import cn.iocoder.yudao.module.crm.service.business.CrmBusinessService;
import cn.iocoder.yudao.module.crm.service.contract.CrmContractService;
import cn.iocoder.yudao.module.crm.service.customer.CrmCustomerService;
import cn.iocoder.yudao.module.crm.service.permission.CrmPermissionService;
import cn.iocoder.yudao.module.crm.service.permission.bo.CrmPermissionCreateReqBO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.mzt.logapi.context.LogRecordContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.crm.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.crm.enums.LogRecordConstants.CRM_CONTACT_TYPE;
import static cn.iocoder.yudao.module.crm.enums.LogRecordConstants.CRM_CONTACT_UPDATE_OWNER_USER_SUB_TYPE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CrmContactServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmContactServiceImplTest extends BaseMockitoUnitTest {

    private static final Integer BIZ_TYPE = CrmBizTypeEnum.CRM_CONTACT.getType();

    private static final Long CONTACT_ID = 10L;
    private static final Long CUSTOMER_ID = 20L;
    private static final Long BUSINESS_ID = 40L;
    private static final Long LOGIN_USER_ID = 100L;
    private static final Long OWNER_USER_ID = 200L;

    @InjectMocks
    private CrmContactServiceImpl contactService;

    @Mock
    private CrmContactMapper contactMapper;
    @Mock
    private CrmCustomerService customerService;
    @Mock
    private CrmPermissionService permissionService;
    @Mock
    private CrmContractService contractService;
    @Mock
    private CrmContactBusinessService contactBusinessService;
    @Mock
    private CrmBusinessService businessService;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private OperateLogCommonApi operateLogApi;

    @BeforeEach
    public void setUp() {
        LogRecordContext.putEmptySpan();
    }

    @AfterEach
    public void tearDown() {
        LogRecordContext.clear();
    }

    @Test
    public void testCreateContact_withBusiness() {
        // 准备参数：在商机详情里新建联系人，负责人就是当前用户。表单负责人和当前用户不同时以谁为准还没定，这里不固化
        CrmContactSaveReqVO reqVO = new CrmContactSaveReqVO().setName("联系人001").setCustomerId(CUSTOMER_ID)
                .setOwnerUserId(LOGIN_USER_ID).setBusinessId(BUSINESS_ID);
        // mock 方法（客户、商机都存在）
        when(customerService.getCustomer(CUSTOMER_ID)).thenReturn(new CrmCustomerDO().setId(CUSTOMER_ID));
        when(businessService.getBusiness(BUSINESS_ID)).thenReturn(new CrmBusinessDO().setId(BUSINESS_ID));

        // 调用
        contactService.createContact(reqVO, LOGIN_USER_ID);
        // 断言：新增联系人
        verify(contactMapper).insert(argThat((CrmContactDO contact) ->
                Objects.equals(contact.getName(), "联系人001") && Objects.equals(contact.getCustomerId(), CUSTOMER_ID)));
        // 断言：创建负责人的数据权限
        verify(permissionService).createPermission(argThat((CrmPermissionCreateReqBO createReqBO) ->
                Objects.equals(createReqBO.getBizType(), BIZ_TYPE)
                        && Objects.equals(createReqBO.getUserId(), LOGIN_USER_ID)
                        && CrmPermissionLevelEnum.isOwner(createReqBO.getLevel())));
        // 断言：同时关联商机
        verify(contactBusinessService).createContactBusinessList(argThat((CrmContactBusinessReqVO businessReqVO) ->
                Objects.equals(businessReqVO.getBusinessIds(), Collections.singletonList(BUSINESS_ID))));
    }

    @Test
    public void testCreateContact_businessNotExists() {
        // 准备参数
        CrmContactSaveReqVO reqVO = new CrmContactSaveReqVO().setName("联系人001").setCustomerId(CUSTOMER_ID)
                .setOwnerUserId(OWNER_USER_ID).setBusinessId(BUSINESS_ID);
        // mock 方法（客户存在，商机不存在）
        when(customerService.getCustomer(CUSTOMER_ID)).thenReturn(new CrmCustomerDO().setId(CUSTOMER_ID));

        // 调用，并断言异常
        assertServiceException(() -> contactService.createContact(reqVO, LOGIN_USER_ID), BUSINESS_NOT_EXISTS);
        // 断言：未新增联系人、数据权限和商机关联
        verify(contactMapper, never()).insert(any(CrmContactDO.class));
        verifyNoInteractions(permissionService, contactBusinessService);
    }

    @Test
    public void testDeleteContact_success() {
        // mock 方法（联系人记录；没有关联合同）
        when(contactMapper.selectById(CONTACT_ID)).thenReturn(buildContact(CONTACT_ID));

        // 调用
        contactService.deleteContact(CONTACT_ID);
        // 断言：删除联系人、商机关联和数据权限
        verify(contactMapper).deleteById(CONTACT_ID);
        verify(contactBusinessService).deleteContactBusinessListByContactId(CONTACT_ID);
        verify(permissionService).deletePermissionByBiz(BIZ_TYPE, CONTACT_ID);
    }

    @Test
    public void testDeleteContact_contractLinked() {
        // mock 方法（联系人记录；是某个合同的客户签约人）
        when(contactMapper.selectById(CONTACT_ID)).thenReturn(buildContact(CONTACT_ID));
        when(contractService.getContractCountByContactId(CONTACT_ID)).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> contactService.deleteContact(CONTACT_ID), CONTACT_DELETE_FAIL_CONTRACT_LINK_EXISTS);
        // 断言：未删除
        verify(contactMapper, never()).deleteById(CONTACT_ID);
        verifyNoInteractions(contactBusinessService, permissionService);
    }

    @Test
    public void testUpdateContactListOwnerUserIdByCustomerId_success() {
        // mock 方法（客户下有两个联系人）
        when(contactMapper.selectListByCustomerId(CUSTOMER_ID)).thenReturn(Arrays.asList(buildContact(11L), buildContact(12L)));
        when(contactMapper.updateListOwnerUserIdByCustomerId(CUSTOMER_ID, null)).thenReturn(2);
        // mock 方法（原负责人）
        when(adminUserApi.getUser(OWNER_USER_ID)).thenReturn(new AdminUserRespDTO().setId(OWNER_USER_ID).setNickname("芋道"));

        try (AnnotationConfigApplicationContext context = buildLogRecordContext();
             MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            // mock 方法（getSelf 返回织入操作日志切面的代理）
            CrmContactServiceImpl contactServiceProxy = context.getBean(CrmContactServiceImpl.class);
            springUtilMockedStatic.when(() -> SpringUtil.getBean(CrmContactServiceImpl.class)).thenReturn(contactServiceProxy);

            // 调用
            contactServiceProxy.updateContactListOwnerUserIdByCustomerId(CUSTOMER_ID, null);
        }
        // 断言：更新联系人的负责人
        verify(contactMapper).updateListOwnerUserIdByCustomerId(CUSTOMER_ID, null);
        // 断言：每个联系人各记录一条操作日志
        ArgumentCaptor<OperateLogCreateReqDTO> operateLogCaptor = ArgumentCaptor.forClass(OperateLogCreateReqDTO.class);
        verify(operateLogApi, times(2)).createOperateLogAsync(operateLogCaptor.capture());
        List<OperateLogCreateReqDTO> operateLogs = operateLogCaptor.getAllValues();
        assertEquals(Arrays.asList(11L, 12L), convertList(operateLogs, OperateLogCreateReqDTO::getBizId));
        assertEquals(Arrays.asList("将联系人【联系人11】的负责人从【芋道】变更为了【】", "将联系人【联系人12】的负责人从【芋道】变更为了【】"),
                convertList(operateLogs, OperateLogCreateReqDTO::getAction));
        assertTrue(operateLogs.stream().allMatch(operateLog -> Objects.equals(operateLog.getType(), CRM_CONTACT_TYPE)
                && Objects.equals(operateLog.getSubType(), CRM_CONTACT_UPDATE_OWNER_USER_SUB_TYPE)));
    }

    @Test
    public void testUpdateContactListOwnerUserIdByCustomerId_noContact() {
        // mock 方法（客户下没有联系人）
        when(contactMapper.selectListByCustomerId(CUSTOMER_ID)).thenReturn(Collections.emptyList());

        // 调用
        contactService.updateContactListOwnerUserIdByCustomerId(CUSTOMER_ID, null);
        // 断言：不更新
        verify(contactMapper, never()).updateListOwnerUserIdByCustomerId(any(), any());
    }

    @Test
    public void testUpdateContactListOwnerUserIdByCustomerId_updateFail() {
        // mock 方法（客户下有联系人，但更新时没有命中记录）
        when(contactMapper.selectListByCustomerId(CUSTOMER_ID)).thenReturn(Collections.singletonList(buildContact(11L)));
        when(contactMapper.updateListOwnerUserIdByCustomerId(CUSTOMER_ID, null)).thenReturn(0);

        // 调用，并断言异常
        assertServiceException(() -> contactService.updateContactListOwnerUserIdByCustomerId(CUSTOMER_ID, null),
                CONTACT_UPDATE_OWNER_USER_FAIL);
    }

    @Test
    public void testGetContactPageByBusinessId_noRelation() {
        // 准备参数
        CrmContactPageReqVO pageReqVO = new CrmContactPageReqVO().setBusinessId(BUSINESS_ID);
        // mock 方法（商机没有关联联系人）
        when(contactBusinessService.getContactBusinessListByBusinessId(BUSINESS_ID)).thenReturn(Collections.emptyList());

        // 调用
        PageResult<CrmContactDO> pageResult = contactService.getContactPageByBusinessId(pageReqVO);
        // 断言：直接返回空分页，不查询联系人
        assertEquals(0, pageResult.getTotal());
        assertTrue(pageResult.getList().isEmpty());
        verifyNoInteractions(contactMapper);
    }

    /**
     * 构建织入真实操作日志切面的容器，联系人 Service 的依赖使用 Mock
     */
    private AnnotationConfigApplicationContext buildLogRecordContext() {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.register(AopAutoConfiguration.class, YudaoOperateLogConfiguration.class,
                SysAdminUserParseFunction.class, CrmContactServiceImpl.class);
        context.registerBean(CrmContactMapper.class, () -> contactMapper);
        context.registerBean(CrmCustomerService.class, () -> customerService);
        context.registerBean(CrmPermissionService.class, () -> permissionService);
        context.registerBean(CrmContractService.class, () -> contractService);
        context.registerBean(CrmContactBusinessService.class, () -> contactBusinessService);
        context.registerBean(CrmBusinessService.class, () -> businessService);
        context.registerBean(AdminUserApi.class, () -> adminUserApi);
        context.registerBean(OperateLogCommonApi.class, () -> operateLogApi);
        context.refresh();
        return context;
    }

    private static CrmContactDO buildContact(Long id) {
        return new CrmContactDO().setId(id).setName("联系人" + id).setCustomerId(CUSTOMER_ID).setOwnerUserId(OWNER_USER_ID);
    }

}
