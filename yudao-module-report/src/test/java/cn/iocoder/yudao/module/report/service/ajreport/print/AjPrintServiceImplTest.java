package cn.iocoder.yudao.module.report.service.ajreport.print;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetCodeRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintDataReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.print.AjPrintDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.print.AjPrintMapper;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareAccessServiceImplTest;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * {@link AjPrintServiceImpl} 的单元测试；跨租户的用例见 {@link TenantTest}
 *
 * @author 芋道源码
 */
@Import(AjPrintServiceImpl.class)
public class AjPrintServiceImplTest extends BaseDbUnitTest {

    private static final Long TENANT_ID = 2L;
    private static final Long OTHER_TENANT_ID = 3L;

    static final String CONTENT = "{\"paper\":{\"width\":210,\"height\":297},"
            + "\"template\":{\"panels\":[{\"printElements\":[{\"printElementType\":{\"type\":\"text\"},"
            + "\"options\":{\"field\":\"order.orderNo\"}}]}]}}";

    @Resource
    private AjPrintServiceImpl printService;
    @Resource
    private AjPrintMapper printMapper;

    @MockitoBean
    private AjDataSetService dataSetService;

    static AjPrintSaveReqVO saveReq(String code, String content) {
        AjPrintSaveReqVO reqVO = new AjPrintSaveReqVO();
        reqVO.setCode(code);
        reqVO.setName("发货单");
        reqVO.setContent(content);
        return reqVO;
    }

    /**
     * 模拟按编码获得数据集（最少披露），带声明的查询参数
     */
    private void mockDataSetByCode(String setCode, String... paramNames) {
        AjDataSetCodeRespVO dataSet = new AjDataSetCodeRespVO().setCode(setCode).setName("订单")
                .setDataSetParams(new ArrayList<>());
        for (String name : paramNames) {
            dataSet.getDataSetParams().add(new AjDataSetCodeRespVO.Param().setName(name));
        }
        when(dataSetService.getDataSetByCode(setCode)).thenReturn(dataSet);
    }

    private Long createBound(String code, String setCode) {
        AjPrintSaveReqVO reqVO = saveReq(code, CONTENT);
        reqVO.setSetCode(setCode);
        return printService.createPrint(reqVO);
    }

    /**
     * 取数请求：版本号取库里当前的（同预览、设计器打开时详情返回的），模板不存在（或不在当前租户）时为 0
     */
    private AjPrintDataReqVO dataReq(Long id, String setParam) {
        AjPrintDO print = printMapper.selectById(id);
        return dataReq(id, print != null ? print.getVersion() : 0, setParam);
    }

    private static AjPrintDataReqVO dataReq(Long id, Integer version, String setParam) {
        AjPrintDataReqVO reqVO = new AjPrintDataReqVO();
        reqVO.setId(id);
        reqVO.setVersion(version);
        reqVO.setSetParam(setParam);
        return reqVO;
    }

    @Test
    public void testCreateAndGet() {
        AjPrintSaveReqVO reqVO = saveReq("tpl_a", CONTENT);
        reqVO.setRemark("备注");

        Long id = printService.createPrint(reqVO);

        AjPrintDO template = printService.getPrint(id);
        assertEquals("tpl_a", template.getCode());
        assertEquals("发货单", template.getName());
        assertEquals(CONTENT, template.getContent());
        assertEquals("备注", template.getRemark());
        assertEquals(0, template.getVersion());
        assertNull(printService.getPrint(id + 100));
    }

    @Test
    public void testCreate_normalizeContent() {
        // 准备参数：外层带额外键
        String content = "{\"formatVersion\":1,\"engine\":\"hiprint\",\"x-extra\":[1],"
                + CONTENT.substring(1);

        // 调用
        Long id = printService.createPrint(saveReq("tpl_a", content));
        // 断言：只存 paper、template
        assertEquals(CONTENT, printMapper.selectById(id).getContent());
    }

    @Test
    public void testCreate_invalid() {
        printService.createPrint(saveReq("tpl_a", CONTENT));
        assertServiceException(() -> printService.createPrint(saveReq("tpl_a", CONTENT)),
                AJ_PRINT_CODE_DUPLICATE);

        // 内容不合法：带位置
        String html = CONTENT.replace("\"text\"", "\"html\"");
        ServiceException ex = assertThrows(ServiceException.class,
                () -> printService.createPrint(saveReq("tpl_b", html)));
        assertEquals(AJ_PRINT_CONTENT_INVALID.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("template.panels[0].printElements[0].printElementType.type"));
        assertNull(printMapper.selectByCode("tpl_b"));
    }

    @Test
    public void testUpdate_andOptimisticLock() {
        AjPrintSaveReqVO createReq = saveReq("tpl_a", CONTENT);
        Long id = printService.createPrint(createReq);

        // 正常更新：编码不变，清空可空字段
        AjPrintSaveReqVO updateReq = saveReq("ignored_code", CONTENT.replace("order.orderNo", "order.no"));
        updateReq.setId(id);
        updateReq.setName("新名称");
        updateReq.setVersion(0);
        assertEquals(1, printService.updatePrint(updateReq)); // 返回保存后的版本号
        AjPrintDO updated = printMapper.selectById(id);
        assertEquals("tpl_a", updated.getCode());
        assertEquals("新名称", updated.getName());
        assertTrue(updated.getContent().contains("order.no"));
        assertEquals(1, updated.getVersion());

        // 旧版本号再提交：冲突
        assertServiceException(() -> printService.updatePrint(updateReq), AJ_PRINT_VERSION_CONFLICT);
        // 不带版本号：冲突
        updateReq.setVersion(null);
        assertServiceException(() -> printService.updatePrint(updateReq), AJ_PRINT_VERSION_CONFLICT);
        // 不存在
        updateReq.setId(id + 100);
        updateReq.setVersion(0);
        assertServiceException(() -> printService.updatePrint(updateReq), AJ_PRINT_NOT_EXISTS);
        // 更新内容不合法
        updateReq.setId(id);
        updateReq.setVersion(1);
        updateReq.setContent(CONTENT.replace("\"options\"", "\"options\":{\"formatter\":\"x\"},\"o\""));
        assertThrows(ServiceException.class, () -> printService.updatePrint(updateReq));
        assertEquals(1, printMapper.selectById(id).getVersion());
    }

    @Test
    public void testDelete() {
        Long id = printService.createPrint(saveReq("tpl_a", CONTENT));
        printService.deletePrint(id);
        assertNull(printService.getPrint(id));
        assertServiceException(() -> printService.deletePrint(id), AJ_PRINT_NOT_EXISTS);
        // 逻辑删除后同编码可重建
        assertNotNull(printService.createPrint(saveReq("tpl_a", CONTENT)));
    }

    @Test
    public void testCopy() {
        AjPrintSaveReqVO reqVO = saveReq("tpl_a", CONTENT);
        Long id = printService.createPrint(reqVO);

        AjPrintCopyReqVO copyReq = new AjPrintCopyReqVO();
        copyReq.setId(id);
        copyReq.setCode("tpl_copy");
        copyReq.setName("副本");
        Long copyId = printService.copyPrint(copyReq);

        AjPrintDO copy = printMapper.selectById(copyId);
        assertNotEquals(id, copyId);
        assertEquals("tpl_copy", copy.getCode());
        assertEquals("副本", copy.getName());
        assertEquals(CONTENT, copy.getContent());
        assertEquals(0, copy.getVersion());

        assertServiceException(() -> printService.copyPrint(copyReq), AJ_PRINT_CODE_DUPLICATE);
        copyReq.setId(id + 100);
        copyReq.setCode("tpl_other");
        assertServiceException(() -> printService.copyPrint(copyReq), AJ_PRINT_NOT_EXISTS);
    }

    // 分页用例在 TenantTest 里：MyBatis Plus 的 count 语句会跨测试上下文缓存，放在带租户插件的上下文里才稳定

    @Test
    public void testGetPrintByCode() {
        Long id = printService.createPrint(saveReq("tpl_a", CONTENT));

        AjPrintDO print = printService.getPrintByCode("tpl_a");
        assertEquals(id, print.getId());
        assertEquals(CONTENT, print.getContent());
        // 编码精确匹配；不存在、为空、已删除都报不存在
        assertServiceException(() -> printService.getPrintByCode("tpl_"), AJ_PRINT_NOT_EXISTS);
        assertServiceException(() -> printService.getPrintByCode(null), AJ_PRINT_NOT_EXISTS);
        printService.deletePrint(id);
        assertServiceException(() -> printService.getPrintByCode("tpl_a"), AJ_PRINT_NOT_EXISTS);
    }

    // ========== 关联数据集 ==========

    @Test
    public void testCreate_dataSetBinding() {
        // 不关联：空串按不关联
        AjPrintSaveReqVO blank = saveReq("tpl_blank", CONTENT);
        blank.setSetCode("");
        assertNull(printMapper.selectById(printService.createPrint(blank)).getSetCode());

        // 关联：按提交的编码保存，不校验数据集的存在、状态
        AjPrintSaveReqVO bound = saveReq("tpl_bound", CONTENT);
        bound.setSetCode("missing_set");
        assertEquals("missing_set", printMapper.selectById(printService.createPrint(bound)).getSetCode());
        verifyNoInteractions(dataSetService);
    }

    @Test
    public void testUpdate_dataSetBinding() {
        Long id = createBound("tpl_a", "order_list");
        AjPrintSaveReqVO updateReq = saveReq("tpl_a", CONTENT);
        updateReq.setId(id);

        // 不传：沿用原关联
        updateReq.setVersion(0);
        updateReq.setSetCode(null);
        assertEquals(1, printService.updatePrint(updateReq));
        assertEquals("order_list", printMapper.selectById(id).getSetCode());
        // 传同一编码
        updateReq.setVersion(1);
        updateReq.setSetCode("order_list");
        assertEquals(2, printService.updatePrint(updateReq));
        assertEquals("order_list", printMapper.selectById(id).getSetCode());

        // 改关联：按提交的编码保存，不校验数据集的存在、状态
        updateReq.setVersion(2);
        updateReq.setSetCode("other_set");
        assertEquals(3, printService.updatePrint(updateReq));
        assertEquals("other_set", printMapper.selectById(id).getSetCode());
        verifyNoInteractions(dataSetService);

        // 旧版本号解除关联：冲突，不会清掉有效的关联
        updateReq.setVersion(2);
        updateReq.setSetCode("");
        assertServiceException(() -> printService.updatePrint(updateReq), AJ_PRINT_VERSION_CONFLICT);
        AjPrintDO stale = printMapper.selectById(id);
        assertEquals("other_set", stale.getSetCode());
        assertEquals(3, stale.getVersion());

        // 空串解除关联：库里写 null，其它字段照常更新
        updateReq.setVersion(3);
        updateReq.setName("解除关联");
        assertEquals(4, printService.updatePrint(updateReq));
        AjPrintDO unbound = printMapper.selectById(id);
        assertNull(unbound.getSetCode());
        assertEquals("解除关联", unbound.getName());
        assertEquals(4, unbound.getVersion());
    }

    @Test
    public void testCopy_keepDataSetBinding() {
        Long id = createBound("tpl_a", "order_list");
        // 复制：关联原样带上
        AjPrintCopyReqVO copyReq = new AjPrintCopyReqVO();
        copyReq.setId(id);
        copyReq.setCode("tpl_copy");
        copyReq.setName("副本");

        Long copyId = printService.copyPrint(copyReq);
        assertEquals("order_list", printMapper.selectById(copyId).getSetCode());
        verifyNoInteractions(dataSetService);
    }

    @Test
    public void testGetPrintData() {
        Long id = createBound("tpl_a", "order_list");
        mockDataSetByCode("order_list", "orderNo", "status");
        List<JSONObject> rows = List.of(new JSONObject().fluentPut("orderNo", "SO001"),
                new JSONObject().fluentPut("orderNo", "SO002"));
        when(dataSetService.getDataSetDataPage(eq("order_list"), any())).thenReturn(new PageResult<>(rows, 0L));

        // 调用：请求里带了其它数据集、未声明的参数、分页参数
        List<JSONObject> result = printService.getPrintData(dataReq(id,
                "{\"order_list\":{\"orderNo\":\"SO001\",\"pageSize\":1,\"loginUserId\":9},\"other_set\":{\"a\":1}}"));

        // 断言：只按模板关联的数据集取数，只带声明过的参数
        assertEquals(rows, result);
        Map<String, Object> expected = new LinkedHashMap<>();
        expected.put("orderNo", "SO001");
        verify(dataSetService).getDataSetDataPage("order_list", expected);
        verify(dataSetService, never()).getDataSetDataPage(eq("other_set"), any());

        // 不带参数：按空参数取数；数据集没有数据时返回空列表
        when(dataSetService.getDataSetDataPage(eq("order_list"), any())).thenReturn(PageResult.empty());
        assertEquals(Collections.emptyList(), printService.getPrintData(dataReq(id, null)));
        verify(dataSetService).getDataSetDataPage("order_list", Collections.emptyMap());
    }

    @Test
    public void testGetPrintData_templateChangedAfterOpen_rejected() {
        // 准备：预览页 A 打开了关联 order_list 的模板（版本 0），按订单号筛选
        Long id = createBound("tpl_a", "order_list");
        mockDataSetByCode("order_list", "orderNo");
        mockDataSetByCode("customer_list", "orderNo");
        AjPrintDataReqVO stale = dataReq(id, "{\"order_list\":{\"orderNo\":\"SO001\"}}");
        assertEquals(0, stale.getVersion());
        // 另一个标签页把模板改绑到 customer_list 并保存（版本 1）
        AjPrintSaveReqVO updateReq = saveReq("tpl_a", CONTENT);
        updateReq.setId(id);
        updateReq.setVersion(0);
        updateReq.setSetCode("customer_list");
        assertEquals(1, printService.updatePrint(updateReq));

        // 调用，并断言：A 带旧版本号取数，拒绝，不用旧版式、丢掉筛选去取新数据集
        assertServiceException(() -> printService.getPrintData(stale), AJ_PRINT_DATA_VERSION_CHANGED);
        // 调用，并断言：比库里新的版本号同样拒绝
        AjPrintDataReqVO ahead = dataReq(id, null);
        ahead.setVersion(9);
        assertServiceException(() -> printService.getPrintData(ahead), AJ_PRINT_DATA_VERSION_CHANGED);
        verify(dataSetService, never()).getDataSetDataPage(anyString(), any());

        // 调用：重新打开（带新版本号）按新关联取数；同一版本反复取数照常
        when(dataSetService.getDataSetDataPage(eq("customer_list"), any())).thenReturn(PageResult.empty());
        AjPrintDataReqVO reopened = dataReq(id, "{\"customer_list\":{\"orderNo\":\"SO002\"}}");
        assertEquals(1, reopened.getVersion());
        printService.getPrintData(reopened);
        printService.getPrintData(reopened);
        verify(dataSetService, times(2)).getDataSetDataPage("customer_list", Map.of("orderNo", "SO002"));
    }

    @Test
    public void testGetPrintData_invalid() {
        // 模板不存在、未关联数据集
        assertServiceException(() -> printService.getPrintData(dataReq(100L, null)), AJ_PRINT_NOT_EXISTS);
        Long unbound = printService.createPrint(saveReq("tpl_unbound", CONTENT));
        assertServiceException(() -> printService.getPrintData(dataReq(unbound, null)), AJ_PRINT_DATA_SET_NOT_BOUND);
        assertNull(printService.getPrintDataSet(unbound));

        // 关联的数据集已删除
        Long id = createBound("tpl_a", "order_list");
        when(dataSetService.getDataSetByCode("order_list")).thenReturn(null);
        assertServiceException(() -> printService.getPrintData(dataReq(id, null)), AJ_DATA_SET_NOT_EXISTS);
        assertNull(printService.getPrintDataSet(id));

        // 查询参数不合法
        mockDataSetByCode("order_list", "orderNo");
        assertServiceException(() -> printService.getPrintData(dataReq(id, "[1]")), AJ_PRINT_SET_PARAM_INVALID, "不是 JSON 对象");
        assertServiceException(() -> printService.getPrintData(dataReq(id, "{")), AJ_PRINT_SET_PARAM_INVALID, "不是合法的 JSON");
        assertServiceException(() -> printService.getPrintData(dataReq(id, "{\"order_list\":1}")),
                AJ_PRINT_SET_PARAM_INVALID, "数据集 order_list 的参数不是 JSON 对象");
        verify(dataSetService, never()).getDataSetDataPage(anyString(), any());
        // 关联的数据集：返回最少披露的字段、参数
        assertEquals("order_list", printService.getPrintDataSet(id).getCode());
    }

    // ========== 多租户 ==========

    /**
     * 挂上宿主的租户插件，验证同编码的模板按租户隔离
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @Import({AjPrintServiceImpl.class, AjShareAccessServiceImplTest.TenantPluginConfig.class})
    class TenantTest extends BaseDbUnitTest {

        @Resource
        private AjPrintServiceImpl printService;

        @MockitoBean
        private AjDataSetService dataSetService;

        @AfterEach
        public void tearDown() {
            TenantContextHolder.clear();
        }

        @Test
        public void testSameCodeIsolatedByTenant() {
            Long id = TenantUtils.execute(TENANT_ID, () -> printService.createPrint(saveReq("tpl_a", CONTENT)));
            // 另一租户同编码可以创建
            Long otherId = TenantUtils.execute(OTHER_TENANT_ID,
                    () -> printService.createPrint(saveReq("tpl_a", CONTENT.replace("order.orderNo", "x.y"))));
            assertNotEquals(id, otherId);
            // 同租户同编码冲突
            assertServiceException(() -> TenantUtils.execute(TENANT_ID,
                    () -> printService.createPrint(saveReq("tpl_a", CONTENT))), AJ_PRINT_CODE_DUPLICATE);

            // 各租户只看得到自己的
            TenantUtils.execute(TENANT_ID, () -> {
                assertNotNull(printService.getPrint(id));
                assertNull(printService.getPrint(otherId));
            });
            TenantUtils.execute(OTHER_TENANT_ID, () -> assertTrue(printService.getPrint(otherId).getContent().contains("x.y")));
        }

        @Test
        public void testGetPage() {
            TenantUtils.execute(TENANT_ID, () -> {
                printService.createPrint(saveReq("order_a", CONTENT));
                AjPrintSaveReqVO second = saveReq("order_b", CONTENT);
                second.setName("退货单");
                printService.createPrint(second);
                printService.createPrint(saveReq("other", CONTENT));

                AjPrintPageReqVO pageReq = new AjPrintPageReqVO();
                pageReq.setCode("order");
                PageResult<AjPrintDO> page = printService.getPrintPage(pageReq);
                assertEquals(2, page.getTotal());

                pageReq.setName("退货");
                page = printService.getPrintPage(pageReq);
                assertEquals(1, page.getTotal());
                AjPrintDO row = page.getList().get(0);
                assertEquals("order_b", row.getCode());
                assertEquals(CONTENT, row.getContent());
            });
            // 其他租户看不到
            TenantUtils.execute(OTHER_TENANT_ID, () -> assertTrue(printService
                    .getPrintPage(new AjPrintPageReqVO()).getList().isEmpty()));
        }

        @Test
        public void testCrossTenantNotVisible() {
            // 准备：原租户的模板关联了数据集
            AjPrintSaveReqVO createReq = saveReq("tpl_a", CONTENT);
            createReq.setSetCode("order_list");
            Long id = TenantUtils.execute(TENANT_ID, () -> printService.createPrint(createReq));

            TenantUtils.execute(OTHER_TENANT_ID, () -> {
                assertServiceException(() -> printService.getPrintByCode("tpl_a"), AJ_PRINT_NOT_EXISTS);
                assertServiceException(() -> printService.deletePrint(id), AJ_PRINT_NOT_EXISTS);
                AjPrintSaveReqVO update = saveReq("tpl_a", CONTENT);
                update.setId(id);
                update.setVersion(0);
                assertServiceException(() -> printService.updatePrint(update), AJ_PRINT_NOT_EXISTS);
                AjPrintCopyReqVO copy = new AjPrintCopyReqVO();
                copy.setId(id);
                copy.setCode("c");
                copy.setName("c");
                assertServiceException(() -> printService.copyPrint(copy), AJ_PRINT_NOT_EXISTS);
                // 取数：按编号读不到别的租户的模板，不会用它关联的数据集取数
                assertServiceException(() -> printService.getPrintData(dataReq(id, 0, null)), AJ_PRINT_NOT_EXISTS);
                assertServiceException(() -> printService.getPrintDataSet(id), AJ_PRINT_NOT_EXISTS);
            });
            verify(dataSetService, never()).getDataSetDataPage(anyString(), any());
            // 原租户不受影响
            TenantUtils.execute(TENANT_ID, () -> assertNotNull(printService.getPrint(id)));
        }

    }

}
