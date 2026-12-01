package cn.iocoder.yudao.module.report.service.ajreport.print;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.print.AjPrintDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.print.AjPrintMapper;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareAccessServiceImplTest;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.NestedTestConfiguration;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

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

    static AjPrintSaveReqVO saveReq(String code, String content) {
        AjPrintSaveReqVO reqVO = new AjPrintSaveReqVO();
        reqVO.setCode(code);
        reqVO.setName("发货单");
        reqVO.setContent(content);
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
            Long id = TenantUtils.execute(TENANT_ID, () -> printService.createPrint(saveReq("tpl_a", CONTENT)));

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
            });
            // 原租户不受影响
            TenantUtils.execute(TENANT_ID, () -> assertNotNull(printService.getPrint(id)));
        }

    }

}
