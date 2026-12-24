package cn.iocoder.yudao.module.crm.service.clue;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.clue.vo.CrmClueSaveReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.clue.vo.CrmClueTransferReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.clue.CrmClueDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.followup.CrmFollowUpRecordDO;
import cn.iocoder.yudao.module.crm.dal.mysql.clue.CrmClueMapper;
import cn.iocoder.yudao.module.crm.enums.common.CrmBizTypeEnum;
import cn.iocoder.yudao.module.crm.enums.permission.CrmPermissionLevelEnum;
import cn.iocoder.yudao.module.crm.service.customer.CrmCustomerService;
import cn.iocoder.yudao.module.crm.service.customer.bo.CrmCustomerCreateReqBO;
import cn.iocoder.yudao.module.crm.service.followup.CrmFollowUpRecordService;
import cn.iocoder.yudao.module.crm.service.followup.bo.CrmFollowUpCreateReqBO;
import cn.iocoder.yudao.module.crm.service.permission.CrmPermissionService;
import cn.iocoder.yudao.module.crm.service.permission.bo.CrmPermissionCreateReqBO;
import cn.iocoder.yudao.module.crm.service.permission.bo.CrmPermissionTransferReqBO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.mzt.logapi.context.LogRecordContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.crm.enums.ErrorCodeConstants.CLUE_NOT_EXISTS;
import static cn.iocoder.yudao.module.crm.enums.ErrorCodeConstants.CLUE_TRANSFORM_FAIL_ALREADY;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.USER_IS_DISABLE;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.USER_NOT_EXISTS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CrmClueServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmClueServiceImplTest extends BaseMockitoUnitTest {

    private static final Integer BIZ_TYPE = CrmBizTypeEnum.CRM_CLUE.getType();

    private static final Long CLUE_ID = 10L;
    private static final Long CUSTOMER_ID = 20L;
    private static final Long LOGIN_USER_ID = 100L;
    private static final Long OWNER_USER_ID = 200L;
    private static final Long NEW_OWNER_USER_ID = 300L;

    @InjectMocks
    private CrmClueServiceImpl clueService;

    @Mock
    private CrmClueMapper clueMapper;
    @Mock
    private CrmCustomerService customerService;
    @Mock
    private CrmPermissionService crmPermissionService;
    @Mock
    private CrmFollowUpRecordService followUpRecordService;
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

    @Test
    public void testCreateClue_success() {
        // 准备参数
        CrmClueSaveReqVO reqVO = new CrmClueSaveReqVO().setName("线索001").setOwnerUserId(OWNER_USER_ID);
        // mock 方法（负责人存在）
        when(adminUserApi.getUser(OWNER_USER_ID)).thenReturn(new AdminUserRespDTO().setId(OWNER_USER_ID));

        // 调用
        clueService.createClue(reqVO);
        // 断言：新增线索，并创建负责人的数据权限
        verify(clueMapper).insert(argThat((CrmClueDO clue) ->
                Objects.equals(clue.getName(), "线索001") && Objects.equals(clue.getOwnerUserId(), OWNER_USER_ID)));
        verify(crmPermissionService).createPermission(argThat((CrmPermissionCreateReqBO createReqBO) ->
                Objects.equals(createReqBO.getBizType(), BIZ_TYPE)
                        && Objects.equals(createReqBO.getUserId(), OWNER_USER_ID)
                        && CrmPermissionLevelEnum.isOwner(createReqBO.getLevel())));
    }

    @Test
    public void testCreateClue_ownerNotExists() {
        // 准备参数
        CrmClueSaveReqVO reqVO = new CrmClueSaveReqVO().setName("线索001").setOwnerUserId(OWNER_USER_ID);

        // 调用，并断言异常：负责人查不到
        assertServiceException(() -> clueService.createClue(reqVO), USER_NOT_EXISTS);
        // 断言：未新增线索和数据权限
        verify(clueMapper, never()).insert(any(CrmClueDO.class));
        verifyNoInteractions(crmPermissionService);
    }

    @Test
    public void testCreateClue_ownerDisabled() {
        // 准备参数
        CrmClueSaveReqVO reqVO = new CrmClueSaveReqVO().setName("线索001").setOwnerUserId(OWNER_USER_ID);
        // mock 方法（负责人存在，但已停用）
        when(adminUserApi.getUser(OWNER_USER_ID)).thenReturn(new AdminUserRespDTO().setId(OWNER_USER_ID));
        when(adminUserApi.validateUser(OWNER_USER_ID)).thenThrow(exception(USER_IS_DISABLE, "芋道"));

        // 调用，并断言异常
        assertServiceException(() -> clueService.createClue(reqVO), USER_IS_DISABLE, "芋道");
        // 断言：未新增线索和数据权限
        verify(clueMapper, never()).insert(any(CrmClueDO.class));
        verifyNoInteractions(crmPermissionService);
    }

    @Test
    public void testUpdateClue_success() {
        // 准备参数：带回原负责人
        CrmClueSaveReqVO reqVO = new CrmClueSaveReqVO().setId(CLUE_ID).setName("线索002").setOwnerUserId(OWNER_USER_ID);
        // mock 方法（线索记录）
        when(clueMapper.selectById(CLUE_ID)).thenReturn(buildClue(false));

        // 调用
        clueService.updateClue(reqVO);
        // 断言：更新线索，不写入负责人
        verify(clueMapper).updateById(argThat((CrmClueDO clue) ->
                Objects.equals(clue.getId(), CLUE_ID)
                        && Objects.equals(clue.getName(), "线索002")
                        && clue.getOwnerUserId() == null));
        // 断言：不校验原负责人，停用后仍可编辑
        verifyNoInteractions(adminUserApi);
    }

    @Test
    public void testUpdateClue_ignoreOwnerUserId() {
        // 准备参数：传入其他负责人
        CrmClueSaveReqVO reqVO = new CrmClueSaveReqVO().setId(CLUE_ID).setName("线索002").setOwnerUserId(NEW_OWNER_USER_ID);
        // mock 方法（线索记录）
        when(clueMapper.selectById(CLUE_ID)).thenReturn(buildClue(false));

        // 调用
        clueService.updateClue(reqVO);
        // 断言：负责人和数据权限都不变
        verify(clueMapper).updateById(argThat((CrmClueDO clue) ->
                Objects.equals(clue.getId(), CLUE_ID) && clue.getOwnerUserId() == null));
        verifyNoInteractions(crmPermissionService);
    }

    @Test
    public void testDeleteClue_success() {
        // mock 方法（线索记录）
        when(clueMapper.selectById(CLUE_ID)).thenReturn(buildClue(false));

        // 调用
        clueService.deleteClue(CLUE_ID);
        // 断言：删除线索、数据权限和跟进记录
        verify(clueMapper).deleteById(CLUE_ID);
        verify(crmPermissionService).deletePermissionByBiz(BIZ_TYPE, CLUE_ID);
        verify(followUpRecordService).deleteFollowUpRecordByBiz(BIZ_TYPE, CLUE_ID);
    }

    @Test
    public void testDeleteClue_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> clueService.deleteClue(CLUE_ID), CLUE_NOT_EXISTS);
        // 断言：未删除
        verify(clueMapper, never()).deleteById(CLUE_ID);
        verifyNoInteractions(crmPermissionService, followUpRecordService);
    }

    @Test
    public void testTransferClue() {
        // 准备参数
        CrmClueTransferReqVO reqVO = new CrmClueTransferReqVO().setId(CLUE_ID).setNewOwnerUserId(NEW_OWNER_USER_ID)
                .setOldOwnerPermissionLevel(CrmPermissionLevelEnum.READ.getLevel());
        // mock 方法（线索记录）
        when(clueMapper.selectById(CLUE_ID)).thenReturn(buildClue(false));

        // 调用
        clueService.transferClue(reqVO, LOGIN_USER_ID);
        // 断言：转移数据权限，并更新线索的负责人
        verify(crmPermissionService).transferPermission(argThat((CrmPermissionTransferReqBO transferReqBO) ->
                Objects.equals(transferReqBO.getUserId(), LOGIN_USER_ID)
                        && Objects.equals(transferReqBO.getBizType(), BIZ_TYPE)
                        && Objects.equals(transferReqBO.getBizId(), CLUE_ID)
                        && Objects.equals(transferReqBO.getNewOwnerUserId(), NEW_OWNER_USER_ID)
                        && Objects.equals(transferReqBO.getOldOwnerPermissionLevel(), CrmPermissionLevelEnum.READ.getLevel())));
        verify(clueMapper).updateById(argThat((CrmClueDO clue) ->
                Objects.equals(clue.getId(), CLUE_ID) && Objects.equals(clue.getOwnerUserId(), NEW_OWNER_USER_ID)));
    }

    @Test
    public void testTransformClue_success() {
        // mock 方法（线索未转化；创建出来的客户编号；线索的跟进记录）
        when(clueMapper.selectById(CLUE_ID)).thenReturn(buildClue(false));
        when(customerService.createCustomer(any(CrmCustomerCreateReqBO.class), eq(LOGIN_USER_ID))).thenReturn(CUSTOMER_ID);
        when(followUpRecordService.getFollowUpRecordListByBiz(BIZ_TYPE, Collections.singleton(CLUE_ID)))
                .thenReturn(Collections.singletonList(new CrmFollowUpRecordDO().setId(1L)
                        .setBizType(BIZ_TYPE).setBizId(CLUE_ID).setType(1).setContent("电话沟通")));

        // 调用
        clueService.transformClue(CLUE_ID, LOGIN_USER_ID);
        // 断言：用线索的信息创建客户
        verify(customerService).createCustomer(argThat((CrmCustomerCreateReqBO createReqBO) ->
                Objects.equals(createReqBO.getName(), "线索001") && Objects.equals(createReqBO.getMobile(), "15601691300")),
                eq(LOGIN_USER_ID));
        // 断言：线索标记为已转化，并记录客户编号
        verify(clueMapper).updateById(argThat((CrmClueDO clue) ->
                Objects.equals(clue.getId(), CLUE_ID)
                        && Boolean.TRUE.equals(clue.getTransformStatus())
                        && Objects.equals(clue.getCustomerId(), CUSTOMER_ID)));
        // 断言：跟进记录复制到客户
        verify(followUpRecordService).createFollowUpRecordList(argThat((List<CrmFollowUpCreateReqBO> createReqBOs) ->
                createReqBOs.size() == 1
                        && Objects.equals(createReqBOs.get(0).getBizType(), CrmBizTypeEnum.CRM_CUSTOMER.getType())
                        && Objects.equals(createReqBOs.get(0).getBizId(), CUSTOMER_ID)
                        && Objects.equals(createReqBOs.get(0).getContent(), "电话沟通")));
    }

    @Test
    public void testTransformClue_already() {
        // mock 方法（线索已转化）
        when(clueMapper.selectById(CLUE_ID)).thenReturn(buildClue(true));

        // 调用，并断言异常
        assertServiceException(() -> clueService.transformClue(CLUE_ID, LOGIN_USER_ID), CLUE_TRANSFORM_FAIL_ALREADY);
        // 断言：未创建客户，未更新线索，未复制跟进记录
        verifyNoInteractions(customerService);
        verify(clueMapper, never()).updateById(any(CrmClueDO.class));
        verify(followUpRecordService, never()).createFollowUpRecordList(anyList());
    }

    private static CrmClueDO buildClue(Boolean transformStatus) {
        return new CrmClueDO().setId(CLUE_ID).setName("线索001").setMobile("15601691300")
                .setOwnerUserId(OWNER_USER_ID).setTransformStatus(transformStatus);
    }

}
