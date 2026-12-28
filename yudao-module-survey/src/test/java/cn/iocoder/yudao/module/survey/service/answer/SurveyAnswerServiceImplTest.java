package cn.iocoder.yudao.module.survey.service.answer;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.*;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OTHER_TENANT_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyAnswerServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyAnswerServiceImpl.class, SurveyMergedQuestionServiceImpl.class,
        SurveyTestData.TenantConfiguration.class})
public class SurveyAnswerServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 1L;
    @Resource
    private SurveyAnswerServiceImpl answerService;

    @Resource
    private SurveyAnswerMapper answerMapper;
    @MockitoBean
    private SurveyPermissionService permissionService;
    @MockitoBean
    private SurveyVersionService versionService;
    @MockitoBean
    private SurveyAnswerTxService answerTxService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        mockAnonymous(false);
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> buildSchema(invocation.getArgument(1)));
        when(adminUserApi.getUserMap(any())).thenReturn(Collections.singletonMap(100L,
                new AdminUserRespDTO().setId(100L).setNickname("芋艿")));
        when(deptApi.getDeptMap(any())).thenReturn(Collections.singletonMap(10L,
                new DeptRespDTO().setId(10L).setName("研发部")));
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    public void testGetAnswerPage_success() {
        // mock 数据
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION, "q_1", choice("m"), "q_3", 9));
        SurveyAnswerDO second = insertAnswer(buildAnswer(OLD_VERSION, "q_1", choice("x")));
        insertAnswer(buildAnswer(VERSION).setSurveyId(2048L)); // 其它问卷
        insertAnswer(buildAnswer(VERSION).setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        // 准备参数
        SurveyAnswerPageReqVO reqVO = buildPageReqVO(null).setStatus(SurveyAnswerStatusEnum.VALID.getStatus());

        // 调用
        PageResult<SurveyAnswerRespVO> page = answerService.getAnswerPage(reqVO, USER_ID);
        // 断言
        assertEquals(2L, page.getTotal());
        assertEquals(Arrays.asList(second.getId(), first.getId()),
                convertList(page.getList(), SurveyAnswerRespVO::getId));
        SurveyAnswerRespVO respVO = page.getList().get(1);
        assertEquals("芋艿", respVO.getUserName());
        assertEquals("研发部", respVO.getDeptName());
        assertEquals(2, respVO.getVersion());
        assertEquals("优秀", respVO.getLevelName());
        assertEquals(9, ((Number) respVO.getAnswers().get("q_3")).intValue());
        assertEquals("127.0.0.1", respVO.getUserIp());
        assertFalse(respVO.getAnonymous());
    }

    @Test
    public void testGetAnswerPage_noPermission() {
        // mock 方法
        when(permissionService.validatePermission(eq(SURVEY_ID), eq(USER_ID), eq(SurveyPermissionLevelEnum.READ)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> answerService.getAnswerPage(buildPageReqVO(null), USER_ID),
                SURVEY_NO_PERMISSION);
    }

    @Test
    public void testGetAnswerPage_filters() {
        // mock 数据
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION, "q_1", choice("m"), "q_2", choice("p", "q"),
                "q_3", 10, "q_4", "100%满意", "q_5", map("r1", 5, "r2", 1), "q_12", 9));
        SurveyAnswerDO second = insertAnswer(buildAnswer(VERSION, "q_1", choice("f"), "q_2", choice("q"),
                "q_3", 2, "q_4", "100分满意", "q_5", map("r1", 1, "r2", 5), "q_12", 10));

        // 调用，并断言：选择题按 Key 相等
        assertFilter(filter("q_1", "eq", "m"), first);
        assertFilter(filter("q_2", "eq", "q"), second, first);

        // 调用，并断言：% 只是普通字符
        assertFilter(filter("q_4", "like", "100%"), first);
        assertFilter(filter("q_4", "like", "满意"), second, first);

        // 调用，并断言：数字按大小而不是字符串比较
        assertFilter(filter("q_12", "gte", "10"), second);
        assertFilter(filter("q_12", "lte", "9.5"), first);

        // 调用，并断言：矩阵按行
        assertFilter("{\"questionKey\":\"q_5\",\"rowKey\":\"r2\",\"op\":\"gte\",\"value\":\"4\"}", second);

        // 调用，并断言：多个条件取交集
        assertFilter(filter("q_2", "eq", "q") + "," + filter("q_3", "gte", "9"), first);
        assertFilter(filter("q_1", "eq", "f") + "," + filter("q_3", "gte", "9"));

        // 调用，并断言：系统键
        assertFilter(filter("$channel", "eq", "default"), second, first);
    }

    @Test
    public void testGetAnswerPage_filterPage() {
        // mock 数据：跨 2 个读取批次，偶数份选「男」
        List<SurveyAnswerDO> answers = new ArrayList<>();
        for (int i = 0; i < SurveyAnswerMapper.BATCH_SIZE + 5; i++) {
            answers.add(buildAnswer(VERSION, "q_1", choice(i % 2 == 0 ? "m" : "f")));
        }
        answerMapper.insertBatch(answers);
        List<Long> expectedIds = new ArrayList<>();
        for (int i = answers.size() - 1; i >= 0; i--) {
            if (i % 2 == 0) {
                expectedIds.add(answers.get(i).getId());
            }
        }
        // 准备参数：最后一页
        SurveyAnswerPageReqVO reqVO = buildPageReqVO("[" + filter("q_1", "eq", "m") + "]");
        reqVO.setPageNo(26).setPageSize(10);

        // 调用
        PageResult<SurveyAnswerRespVO> page = answerService.getAnswerPage(reqVO, USER_ID);
        // 断言：先筛选再分页，总数为筛选后的数量
        assertEquals((long) expectedIds.size(), page.getTotal());
        assertEquals(expectedIds.subList(250, expectedIds.size()),
                convertList(page.getList(), SurveyAnswerRespVO::getId));

        // 调用，并断言：导出使用相同的筛选与顺序
        assertEquals(expectedIds, answerService.getAnswerIdList(reqVO, 1000));
        assertEquals(expectedIds.subList(0, 3), answerService.getAnswerIdList(reqVO, 3));
    }

    @Test
    public void testGetAnswerPage_filterOnlyValid() {
        // mock 数据：作废的答卷不参与按题筛选
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION, "q_1", choice("m")));
        answerMapper.updateById(new SurveyAnswerDO().setId(answer.getId())
                .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        String filters = "[" + filter("q_1", "eq", "m") + "]";

        // 调用，并断言
        assertEquals(0L, answerService.getAnswerPage(buildPageReqVO(filters), USER_ID).getTotal());
        assertEquals(0L, answerService.getAnswerPage(buildPageReqVO(filters)
                .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()), USER_ID).getTotal());
    }

    @Test
    public void testGetAnswerPage_filterInvalid() {
        // 准备参数
        String tooMany = "[" + String.join(",", Collections.nCopies(6, filter("q_1", "eq", "m"))) + "]";

        // 调用，并断言异常
        assertFilterInvalid(tooMany);
        assertFilterInvalid("[" + filter("q_1", "<>", "m") + "]");
        assertFilterInvalid("[" + filter("q_1", "gte", "m") + "]");
        assertFilterInvalid("[" + filter("q_99", "eq", "m") + "]");
        assertFilterInvalid("[" + filter("q_1", "eq", "") + "]");
        assertFilterInvalid("[" + filter("q_3", "gte", "abc") + "]");
        assertFilterInvalid("not json");
    }

    @Test
    public void testGetAnswerPage_filterTenantIsolation() {
        // mock 数据：两个租户的答卷使用相同的问卷编号
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION, "q_1", choice("m")));
        SurveyAnswerDO otherAnswer = TenantUtils.execute(OTHER_TENANT_ID, () ->
                insertAnswer(buildAnswer(VERSION, "q_1", choice("m"))));

        // 调用，并断言：只返回当前租户的答卷
        assertFilter(filter("q_1", "eq", "m"), answer);
        TenantUtils.execute(OTHER_TENANT_ID, () -> assertFilter(filter("q_1", "eq", "m"), otherAnswer));
    }

    @Test
    public void testGetAnswerPage_anonymous() {
        // mock 数据：提交标识与提交先后相反
        mockAnonymous(true);
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION).setAnonymous(true).setClientAnswerId("b"));
        SurveyAnswerDO second = insertAnswer(buildAnswer(VERSION).setAnonymous(true).setClientAnswerId("a"));
        SurveyAnswerDO nextDay = insertAnswer(buildAnswer(VERSION).setAnonymous(true).setClientAnswerId("0")
                .setEndTime(SUBMIT_TIME.plusDays(1)));
        // 准备参数：时间条件精确到秒，且晚于当天的提交时间
        SurveyAnswerPageReqVO reqVO = buildPageReqVO(null).setEndTime(new LocalDateTime[]{
                SUBMIT_TIME.plusHours(1), SUBMIT_TIME.plusDays(1)});

        // 调用
        List<SurveyAnswerRespVO> list = answerService.getAnswerPage(reqVO, USER_ID).getList();
        // 断言：时间条件按天取整，同一天内按提交标识排序
        assertEquals(Arrays.asList(nextDay.getId(), first.getId(), second.getId()),
                convertList(list, SurveyAnswerRespVO::getId));
        // 断言：身份信息全部为空，时间只到天
        for (SurveyAnswerRespVO respVO : list) {
            assertAnonymous(respVO);
        }
        verify(adminUserApi, never()).getUserMap(argThat(ids -> ids.contains(100L)));

        // 调用，并断言：忽略渠道条件，避免借此推断填写人
        assertEquals(3L, answerService.getAnswerPage(buildPageReqVO(null).setChannelCode("team01"), USER_ID).getTotal());
    }

    @Test
    public void testGetAnswerPage_anonymousFilter() {
        // mock 数据：提交标识与提交先后相反
        mockAnonymous(true);
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION, "q_1", choice("m"))
                .setAnonymous(true).setClientAnswerId("b"));
        SurveyAnswerDO second = insertAnswer(buildAnswer(VERSION, "q_1", choice("m"))
                .setAnonymous(true).setClientAnswerId("a"));
        insertAnswer(buildAnswer(VERSION, "q_1", choice("f")).setAnonymous(true).setClientAnswerId("c"));

        // 调用，并断言：按题筛选后的顺序与列表一致，不体现提交先后
        assertFilter(filter("q_1", "eq", "m"), first, second);

        // 调用，并断言：匿名答卷没有渠道、部门明细，不能借此筛出填写人
        assertFilter(filter("$channel", "eq", "default"));
        assertFilter(filter("$dept", "eq", "10"));
    }

    @Test
    public void testGetAnswer_anonymous() {
        // mock 数据
        mockAnonymous(true);
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION).setAnonymous(true).setClientAnswerId("b"));
        SurveyAnswerDO second = insertAnswer(buildAnswer(VERSION, "q_1", choice("m"))
                .setAnonymous(true).setClientAnswerId("a"));

        // 调用
        SurveyAnswerDetailRespVO detail = answerService.getAnswer(second.getId(), USER_ID);
        // 断言：上一份、下一份的顺序和列表一致
        assertAnonymous(detail);
        assertEquals(first.getId(), detail.getPrevId());
        assertNull(detail.getNextId());
    }

    @Test
    public void testGetAnswer_success() {
        // mock 数据
        SurveyAnswerDO prev = insertAnswer(buildAnswer(VERSION, "q_1", choice("f")));
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION, "q_1", choice("m")));

        // 调用
        SurveyAnswerDetailRespVO detail = answerService.getAnswer(answer.getId(), USER_ID);
        // 断言：得分 10，维度得分率 100%
        assertNull(detail.getPrevId());
        assertEquals(prev.getId(), detail.getNextId());
        assertEquals(13, detail.getSchema().getQuestions().size());
        assertEquals(0, BigDecimal.TEN.compareTo(detail.getEvaluation().getTotal()));
        assertEquals("优秀", detail.getEvaluation().getLevelName());
        SurveyAnswerDetailRespVO.Dimension dimension = detail.getEvaluation().getDimensions().get(0);
        assertEquals(0, new BigDecimal("100").compareTo(dimension.getRate()));
        assertEquals("优秀", dimension.getLevelName());
        verify(permissionService).validatePermission(eq(SURVEY_ID), eq(USER_ID), eq(SurveyPermissionLevelEnum.READ));
    }

    @Test
    public void testGetAnswer_notExists() {
        // 调用，并断言
        assertNull(answerService.getAnswer(1L, USER_ID));
    }

    @Test
    public void testGetAnswerDetailList_otherSurveyIgnored() {
        // mock 数据
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION, "q_1", choice("m")));
        SurveyAnswerDO otherAnswer = insertAnswer(buildAnswer(VERSION).setSurveyId(2048L));

        // 调用
        List<SurveyAnswerDetailRespVO> list = answerService.getAnswerDetailList(SURVEY_ID,
                Arrays.asList(otherAnswer.getId(), answer.getId()), USER_ID);
        // 断言
        assertEquals(Collections.singletonList(answer.getId()),
                convertList(list, SurveyAnswerDetailRespVO::getId));
    }

    @Test
    public void testGetAnswerColumnList_success() {
        // 调用
        List<SurveyAnswerColumnRespVO> columns = answerService.getAnswerColumnList(SURVEY_ID, USER_ID);
        // 断言：矩阵按行展开，已删除的题目排在最后
        assertEquals(16, columns.size());
        assertEquals("评价 - 服务", columns.get(4).getTitle());
        assertEquals("r1", columns.get(4).getRowKey());
        SurveyAnswerColumnRespVO removed = columns.get(15);
        assertEquals("q_old", removed.getKey());
        assertTrue(removed.getRemoved());
        assertEquals(1, removed.getVersion());
    }

    @Test
    public void testUpdateAnswerStatusList_invalid() {
        // mock 数据
        SurveyAnswerDO success = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO skipped = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO rejected = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO error = insertAnswer(buildAnswer(VERSION));
        // mock 方法
        when(answerTxService.invalidAnswer(eq(success.getId()), eq("重复"))).thenReturn(true);
        when(answerTxService.invalidAnswer(eq(skipped.getId()), eq("重复"))).thenReturn(false);
        when(answerTxService.invalidAnswer(eq(rejected.getId()), eq("重复"))).thenThrow(exception(ANSWER_NOT_EXISTS));
        when(answerTxService.invalidAnswer(eq(error.getId()), eq("重复")))
                .thenThrow(new IllegalStateException("数据库异常"));

        // 调用：入参乱序
        SurveyAnswerUpdateStatusRespVO respVO = updateStatus(SurveyAnswerStatusEnum.INVALID, "重复",
                error.getId(), rejected.getId(), skipped.getId(), success.getId());
        // 断言：单份失败不影响其它，失败条目按编号升序，内部错误不外泄
        assertEquals(1, respVO.getSuccess());
        assertEquals(1, respVO.getSkipped());
        assertEquals(Arrays.asList(rejected.getId(), error.getId()),
                convertList(respVO.getFailures(), SurveyAnswerUpdateStatusRespVO.Failure::getId));
        assertEquals(ANSWER_NOT_EXISTS.getMsg(), respVO.getFailures().get(0).getMessage());
        assertFalse(JsonUtils.toJsonString(respVO).contains("数据库异常"));
        verify(permissionService).validatePermission(eq(SURVEY_ID), eq(USER_ID),
                eq(SurveyPermissionLevelEnum.WRITE));
    }

    @Test
    public void testUpdateAnswerStatusList_orderById() {
        // mock 数据
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO second = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO third = insertAnswer(buildAnswer(VERSION));
        // mock 方法
        when(answerTxService.invalidAnswer(anyLong(), eq("重复"))).thenReturn(true);

        // 调用：编号乱序且有重复
        SurveyAnswerUpdateStatusRespVO respVO = updateStatus(SurveyAnswerStatusEnum.INVALID, "重复",
                third.getId(), first.getId(), second.getId(), third.getId());
        // 断言：每份只处理一次，按编号升序
        assertEquals(3, respVO.getSuccess());
        InOrder inOrder = inOrder(answerTxService);
        inOrder.verify(answerTxService).invalidAnswer(eq(first.getId()), eq("重复"));
        inOrder.verify(answerTxService).invalidAnswer(eq(second.getId()), eq("重复"));
        inOrder.verify(answerTxService).invalidAnswer(eq(third.getId()), eq("重复"));
        verifyNoMoreInteractions(answerTxService);
    }

    @Test
    public void testUpdateAnswerStatusList_restoreScreened() {
        // mock 数据
        SurveyAnswerDO screened = insertAnswer(buildAnswer(VERSION)
                .setStatus(SurveyAnswerStatusEnum.SCREENED.getStatus()));
        SurveyAnswerDO invalid = insertAnswer(buildAnswer(VERSION)
                .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        // mock 方法
        when(answerTxService.restoreAnswer(eq(screened.getId()), any()))
                .thenThrow(exception(ANSWER_SCREENED_CANNOT_RESTORE));
        when(answerTxService.restoreAnswer(eq(invalid.getId()), any())).thenReturn(true);

        // 调用
        SurveyAnswerUpdateStatusRespVO respVO = updateStatus(SurveyAnswerStatusEnum.VALID, null,
                screened.getId(), invalid.getId());
        // 断言
        assertEquals(1, respVO.getSuccess());
        assertEquals(1, respVO.getFailures().size());
        assertEquals(ANSWER_SCREENED_CANNOT_RESTORE.getMsg(), respVO.getFailures().get(0).getMessage());
    }

    @Test
    public void testUpdateAnswerStatusList_noPermission() {
        // mock 数据
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO otherAnswer = insertAnswer(buildAnswer(VERSION).setSurveyId(2048L));
        // mock 方法
        when(permissionService.validatePermission(eq(2048L), eq(USER_ID), eq(SurveyPermissionLevelEnum.WRITE)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常：混入无权限的问卷时整批拒绝
        assertServiceException(() -> updateStatus(SurveyAnswerStatusEnum.INVALID, "重复",
                answer.getId(), otherAnswer.getId()), SURVEY_NO_PERMISSION);
        verifyNoInteractions(answerTxService);
    }

    @Test
    public void testDeleteAnswer_success() {
        // mock 数据
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION));

        // 调用
        answerService.deleteAnswer(answer.getId(), USER_ID);
        // 断言
        verify(permissionService).validatePermission(eq(SURVEY_ID), eq(USER_ID), eq(SurveyPermissionLevelEnum.OWNER));
        verify(answerTxService).deleteAnswer(eq(answer.getId()));
    }

    @Test
    public void testDeleteAnswer_noPermission() {
        // mock 数据
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION));
        // mock 方法
        when(permissionService.validatePermission(eq(SURVEY_ID), eq(USER_ID), eq(SurveyPermissionLevelEnum.OWNER)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> answerService.deleteAnswer(answer.getId(), USER_ID), SURVEY_NO_PERMISSION);
        verifyNoInteractions(answerTxService);
    }

    @Test
    public void testDeleteAnswer_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> answerService.deleteAnswer(1L, USER_ID), ANSWER_NOT_EXISTS);
    }

    private void mockAnonymous(boolean anonymous) {
        when(versionService.getVersionListBySurveyId(eq(SURVEY_ID))).thenReturn(buildVersions(anonymous));
    }

    private SurveyAnswerDO insertAnswer(SurveyAnswerDO answer) {
        answerMapper.insert(answer);
        return answer;
    }

    private SurveyAnswerUpdateStatusRespVO updateStatus(SurveyAnswerStatusEnum status, String remark, Long... ids) {
        return answerService.updateAnswerStatusList(new SurveyAnswerUpdateStatusReqVO().setIds(Arrays.asList(ids))
                .setStatus(status.getStatus()).setRemark(remark), USER_ID);
    }

    private static SurveyAnswerPageReqVO buildPageReqVO(String filters) {
        return new SurveyAnswerPageReqVO().setSurveyId(SURVEY_ID).setFilters(filters);
    }

    private static String filter(String questionKey, String op, String value) {
        return JsonUtils.toJsonString(map("questionKey", questionKey, "op", op, "value", value));
    }

    private void assertFilter(String filters, SurveyAnswerDO... expected) {
        PageResult<SurveyAnswerRespVO> page = answerService.getAnswerPage(
                buildPageReqVO("[" + filters + "]"), USER_ID);
        assertEquals(convertList(Arrays.asList(expected), SurveyAnswerDO::getId),
                convertList(page.getList(), SurveyAnswerRespVO::getId), filters);
        assertEquals((long) expected.length, page.getTotal(), filters);
    }

    private void assertFilterInvalid(String filters) {
        ServiceException exception = assertThrows(ServiceException.class,
                () -> answerService.getAnswerPage(buildPageReqVO(filters), USER_ID), filters);
        assertEquals(ANSWER_FILTER_INVALID.getCode(), exception.getCode());
    }

    private static void assertAnonymous(SurveyAnswerRespVO respVO) {
        assertTrue(respVO.getAnonymous());
        assertNull(respVO.getUserId());
        assertNull(respVO.getUserName());
        assertNull(respVO.getDeptId());
        assertNull(respVO.getDeptName());
        assertNull(respVO.getChannelCode());
        assertNull(respVO.getUserIp());
        assertNull(respVO.getUserAgent());
        assertNull(respVO.getStartTime());
        assertNull(respVO.getExtValue());
        assertEquals(respVO.getEndTime().toLocalDate().atStartOfDay(), respVO.getEndTime());
    }

}
