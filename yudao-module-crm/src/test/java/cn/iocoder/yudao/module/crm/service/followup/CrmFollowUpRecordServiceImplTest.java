package cn.iocoder.yudao.module.crm.service.followup;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.followup.vo.CrmFollowUpRecordSaveReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.followup.CrmFollowUpRecordDO;
import cn.iocoder.yudao.module.crm.dal.mysql.followup.CrmFollowUpRecordMapper;
import cn.iocoder.yudao.module.crm.enums.common.CrmBizTypeEnum;
import cn.iocoder.yudao.module.crm.enums.permission.CrmPermissionLevelEnum;
import cn.iocoder.yudao.module.crm.service.business.CrmBusinessService;
import cn.iocoder.yudao.module.crm.service.clue.CrmClueService;
import cn.iocoder.yudao.module.crm.service.contact.CrmContactService;
import cn.iocoder.yudao.module.crm.service.contract.CrmContractService;
import cn.iocoder.yudao.module.crm.service.customer.CrmCustomerService;
import cn.iocoder.yudao.module.crm.service.permission.CrmPermissionService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Objects;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.crm.enums.ErrorCodeConstants.FOLLOW_UP_RECORD_DELETE_DENIED;
import static cn.iocoder.yudao.module.crm.enums.ErrorCodeConstants.FOLLOW_UP_RECORD_NOT_EXISTS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CrmFollowUpRecordServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmFollowUpRecordServiceImplTest extends BaseMockitoUnitTest {

    private static final Long RECORD_ID = 10L;
    private static final Long BIZ_ID = 20L;
    private static final Long LOGIN_USER_ID = 100L;

    @InjectMocks
    private CrmFollowUpRecordServiceImpl followUpRecordService;

    @Mock
    private CrmFollowUpRecordMapper followUpRecordMapper;
    @Mock
    private CrmPermissionService permissionService;
    @Mock
    private CrmBusinessService businessService;
    @Mock
    private CrmClueService clueService;
    @Mock
    private CrmContactService contactService;
    @Mock
    private CrmContractService contractService;
    @Mock
    private CrmCustomerService customerService;

    @Test
    public void testCreateFollowUpRecord_customer() {
        // 准备参数：客户的跟进记录，并关联联系人、商机
        LocalDateTime nextTime = LocalDateTime.of(2030, 1, 1, 9, 0);
        CrmFollowUpRecordSaveReqVO reqVO = new CrmFollowUpRecordSaveReqVO().setBizType(CrmBizTypeEnum.CRM_CUSTOMER.getType())
                .setBizId(BIZ_ID).setType(1).setContent("电话沟通").setNextTime(nextTime)
                .setContactIds(Collections.singletonList(30L)).setBusinessIds(Collections.singletonList(40L));

        // 调用
        followUpRecordService.createFollowUpRecord(reqVO);
        // 断言：新增跟进记录
        verify(followUpRecordMapper).insert(argThat((CrmFollowUpRecordDO record) ->
                Objects.equals(record.getBizType(), CrmBizTypeEnum.CRM_CUSTOMER.getType())
                        && Objects.equals(record.getBizId(), BIZ_ID) && Objects.equals(record.getContent(), "电话沟通")));
        // 断言：只更新客户的跟进信息
        verify(customerService).updateCustomerFollowUp(BIZ_ID, nextTime, "电话沟通");
        verifyNoInteractions(clueService, contractService);
        verify(businessService, never()).updateBusinessFollowUp(any(), any(), any());
        verify(contactService, never()).updateContactFollowUp(any(), any(), any());
        // 断言：关联的联系人、商机，只更新下次联系时间
        verify(contactService).updateContactListContactNextTime(Collections.singletonList(30L), nextTime);
        verify(businessService).updateBusinessListContactNextTime(Collections.singletonList(40L), nextTime);
    }

    @Test
    public void testCreateFollowUpRecord_clue() {
        // 准备参数：线索的跟进记录，没有关联联系人、商机
        LocalDateTime nextTime = LocalDateTime.of(2030, 1, 1, 9, 0);
        CrmFollowUpRecordSaveReqVO reqVO = new CrmFollowUpRecordSaveReqVO().setBizType(CrmBizTypeEnum.CRM_CLUE.getType())
                .setBizId(BIZ_ID).setType(1).setContent("电话沟通").setNextTime(nextTime);

        // 调用
        followUpRecordService.createFollowUpRecord(reqVO);
        // 断言：只更新线索的跟进信息
        verify(clueService).updateClueFollowUp(BIZ_ID, nextTime, "电话沟通");
        verifyNoInteractions(customerService, businessService, contactService, contractService);
    }

    @Test
    public void testCreateFollowUpRecordList_empty() {
        // 调用
        followUpRecordService.createFollowUpRecordList(Collections.emptyList());
        // 断言：空列表不写库
        verifyNoInteractions(followUpRecordMapper);
    }

    @Test
    public void testDeleteFollowUpRecord_success() {
        // mock 方法（跟进记录；当前用户是该数据的负责人）
        when(followUpRecordMapper.selectById(RECORD_ID)).thenReturn(buildRecord());
        when(permissionService.hasPermission(CrmBizTypeEnum.CRM_CUSTOMER.getType(), BIZ_ID, LOGIN_USER_ID,
                CrmPermissionLevelEnum.OWNER)).thenReturn(true);

        // 调用
        followUpRecordService.deleteFollowUpRecord(RECORD_ID, LOGIN_USER_ID);
        // 断言
        verify(followUpRecordMapper).deleteById(RECORD_ID);
    }

    @Test
    public void testDeleteFollowUpRecord_denied() {
        // mock 方法（跟进记录；当前用户不是该数据的负责人）
        when(followUpRecordMapper.selectById(RECORD_ID)).thenReturn(buildRecord());

        // 调用，并断言异常
        assertServiceException(() -> followUpRecordService.deleteFollowUpRecord(RECORD_ID, LOGIN_USER_ID),
                FOLLOW_UP_RECORD_DELETE_DENIED);
        // 断言：未删除
        verify(followUpRecordMapper, never()).deleteById(RECORD_ID);
    }

    @Test
    public void testDeleteFollowUpRecord_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> followUpRecordService.deleteFollowUpRecord(RECORD_ID, LOGIN_USER_ID),
                FOLLOW_UP_RECORD_NOT_EXISTS);
        // 断言：未校验权限，未删除
        verifyNoInteractions(permissionService);
        verify(followUpRecordMapper, never()).deleteById(RECORD_ID);
    }

    private static CrmFollowUpRecordDO buildRecord() {
        return new CrmFollowUpRecordDO().setId(RECORD_ID).setBizType(CrmBizTypeEnum.CRM_CUSTOMER.getType()).setBizId(BIZ_ID);
    }

}
