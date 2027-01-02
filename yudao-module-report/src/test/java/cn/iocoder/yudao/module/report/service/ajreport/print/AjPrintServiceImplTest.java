package cn.iocoder.yudao.module.report.service.ajreport.print;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetCodeRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintDataReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintDesignReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintSaveReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.core.security.AjShareSecurityUtils;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportServiceImpl;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.permission.RoleApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceExceptionCode;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * {@link AjPrintServiceImpl} 的单元测试；跨租户的用例见 {@link TenantTest}
 *
 * 打印模板是 report_aj_report 里类型为 print 的一行，删除、复制等经真实的 {@link AjReportServiceImpl}；分享 Service 是 Mock，
 * 用来验证删除模板时撤销分享
 *
 * @author 芋道源码
 */
@Import({AjPrintServiceImpl.class, AjReportServiceImpl.class})
public class AjPrintServiceImplTest extends BaseDbUnitTest {

    /**
     * 本租户编号
     */
    private static final Long TENANT_ID = 2L;
    /**
     * 其它租户编号
     */
    private static final Long OTHER_TENANT_ID = 3L;
    /**
     * 全部报表类型
     */
    private static final List<String> ALL_TYPES = Arrays.asList("screen", "excel", "word", "pdf", "print");

    /**
     * 打印模板内容
     */
    static final String CONTENT = "{\"paper\":{\"width\":210,\"height\":297},"
            + "\"template\":{\"panels\":[{\"printElements\":[{\"printElementType\":{\"type\":\"text\"},"
            + "\"options\":{\"field\":\"order.orderNo\"}}]}]}}";

    @Resource
    private AjPrintServiceImpl printService;
    @Resource
    private AjReportMapper reportMapper;

    @MockitoBean
    private AjDataSetService dataSetService;
    @MockitoBean // 删除报表时撤销分享
    private AjShareService shareService;
    @MockitoBean
    private SecurityFrameworkService securityFrameworkService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private RoleApi roleApi;
    @MockitoBean
    private PermissionApi permissionApi;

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
     * 读报表行（带内容，不限类型），绕过 Service 直接看库里存了什么
     */
    private AjReportDO row(Long id) {
        return reportMapper.selectWithContentById(id, ALL_TYPES);
    }

    /**
     * 登记一张 Excel 报表，带内容和数据集登记：用来验证打印接口碰不到别的类型
     */
    private AjReportDO insertExcel(String code) {
        AjReportDO excel = new AjReportDO().setCode(code).setName("Excel 报表").setType(AjReportTypeEnum.EXCEL.getType())
                .setDescription("excel 描述").setContent("{\"excel\":1}").setSetCodes(new ArrayList<>(Arrays.asList("s1")));
        excel.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reportMapper.insert(excel);
        return excel;
    }

    /**
     * 断言报表行没有任何变化：未删除，名称、描述、内容、数据集登记、版本号都与登记时一致
     */
    private void assertExcelUnchanged(AjReportDO expected) {
        AjReportDO actual = row(expected.getId());
        assertNotNull(actual);
        assertEquals(expected.getCode(), actual.getCode());
        assertEquals(expected.getName(), actual.getName());
        assertEquals(expected.getDescription(), actual.getDescription());
        assertEquals(expected.getContent(), actual.getContent());
        assertEquals(expected.getSetCodes(), actual.getSetCodes());
        assertEquals(0, actual.getVersion());
        assertEquals(AjReportTypeEnum.EXCEL.getType(), actual.getType());
    }

    /**
     * 取数请求：版本号取库里当前的（同预览、设计器打开时详情返回的），模板不存在（或不在当前租户）时为 0
     */
    private AjPrintDataReqVO dataReq(Long id, String setParam) {
        AjReportDO print = reportMapper.selectById(id);
        return dataReq(id, print != null ? print.getVersion() : 0, setParam);
    }

    private static AjPrintDesignReqVO designReq(Long id, String content, Integer version) {
        AjPrintDesignReqVO reqVO = new AjPrintDesignReqVO();
        reqVO.setId(id);
        reqVO.setContent(content);
        reqVO.setVersion(version);
        return reqVO;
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

        AjPrintRespVO template = printService.getPrint(id);
        assertEquals("tpl_a", template.getCode());
        assertEquals("发货单", template.getName());
        assertEquals(CONTENT, template.getContent());
        assertEquals("备注", template.getRemark());
        assertNull(template.getSetCode());
        assertEquals(0, template.getVersion());
        assertNull(printService.getPrint(id + 100));
        assertNull(printService.getPrint(null));
        // 存储：报表表里类型为 print 的一行，备注在描述列
        AjReportDO row = row(id);
        assertEquals(AjReportTypeEnum.PRINT.getType(), row.getType());
        assertEquals("备注", row.getDescription());
        assertEquals(CONTENT, row.getContent());
    }

    @Test
    public void testCreate_ignoreIdAndVersion_remarkDefault() {
        // 准备参数：请求夹带编号、版本号，不传备注
        AjPrintSaveReqVO reqVO = saveReq("tpl_a", CONTENT);
        reqVO.setId(9999L);
        reqVO.setVersion(5);

        // 调用
        Long id = printService.createPrint(reqVO);
        // 断言：编号由新增生成、版本号取库列默认值 0；备注未传时取库列默认值空串
        assertNotEquals(9999L, id);
        assertNull(row(9999L));
        AjReportDO row = row(id);
        assertEquals(0, row.getVersion());
        assertEquals("", row.getDescription());
        assertEquals("", printService.getPrint(id).getRemark());
    }

    @Test
    public void testCreate_codeUniqueIndexBackstop() {
        // 准备参数：已有打印模板
        printService.createPrint(saveReq("tpl_a", CONTENT));
        AjReportDO duplicate = new AjReportDO().setCode("tpl_a").setName("并发").setType(AjReportTypeEnum.PRINT.getType());

        // 调用，并断言异常：并发时越过编码预检查的插入，由同租户未删除编码的唯一索引拒绝
        assertThrows(DuplicateKeyException.class, () -> reportMapper.insert(duplicate));
    }

    @Test
    public void testCreate_normalizeContent() {
        // 准备参数：外层带额外键
        String content = "{\"formatVersion\":1,\"engine\":\"hiprint\",\"x-extra\":[1],"
                + CONTENT.substring(1);

        // 调用
        Long id = printService.createPrint(saveReq("tpl_a", content));
        // 断言：只存 paper、template
        assertEquals(CONTENT, row(id).getContent());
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
        assertNull(reportMapper.selectMetaByCode("tpl_b"));
    }

    @Test
    public void testCreate_codeDuplicateWithOtherTypes() {
        // mock 数据：已有 Excel 报表，打印模板与报表共用一个编码空间
        AjReportDO excel = insertExcel("shared_code");

        // 调用，并断言异常：新建同编码的打印模板被拒，没有多出一行
        assertServiceException(() -> printService.createPrint(saveReq("shared_code", CONTENT)), AJ_PRINT_CODE_DUPLICATE);
        // 断言
        assertEquals(AjReportTypeEnum.EXCEL.getType(), reportMapper.selectMetaByCode("shared_code").getType());
        assertExcelUnchanged(excel);

        // 复制成已有报表的编码同样被拒
        Long id = printService.createPrint(saveReq("tpl_a", CONTENT));
        AjPrintCopyReqVO copyReq = new AjPrintCopyReqVO();
        copyReq.setId(id);
        copyReq.setCode("shared_code");
        copyReq.setName("副本");
        assertServiceException(() -> printService.copyPrint(copyReq), AJ_PRINT_CODE_DUPLICATE);
        assertExcelUnchanged(excel);
    }

    @Test
    public void testUpdate_basicInfoOnly_andOptimisticLock() {
        AjPrintSaveReqVO createReq = saveReq("tpl_a", CONTENT);
        createReq.setRemark("旧备注");
        createReq.setSetCode("order_list");
        Long id = printService.createPrint(createReq);
        String savedContent = row(id).getContent();

        // 正常更新：只改名称（备注不传即不改）；编码、类型不变。请求里夹带的版式、数据集不写入，它们只在保存设计里改
        AjPrintSaveReqVO updateReq = saveReq("ignored_code", CONTENT.replace("order.orderNo", "order.no"));
        updateReq.setId(id);
        updateReq.setName("新名称");
        updateReq.setSetCode("other_set");
        updateReq.setVersion(0);
        printService.updatePrint(updateReq);
        AjReportDO updated = row(id);
        assertEquals("tpl_a", updated.getCode());
        assertEquals(AjReportTypeEnum.PRINT.getType(), updated.getType());
        assertEquals("新名称", updated.getName());
        assertEquals("旧备注", updated.getDescription()); // 备注不传：不改
        assertEquals(savedContent, updated.getContent());
        assertEquals(Collections.singletonList("order_list"), updated.getSetCodes());
        assertEquals(1, updated.getVersion()); // 版本号由条件更新加一，不取请求里的
        assertEquals(1, printService.getPrint(id).getVersion()); // 对外的版本号就是报表的版本号

        // 不带版式也能改基本信息：不用把内容取回来再提交一遍；备注传空串即清空（表单清空输入框时提交空串）
        updateReq.setContent(null);
        updateReq.setSetCode(null);
        updateReq.setName("再改名");
        updateReq.setRemark("");
        updateReq.setVersion(1);
        printService.updatePrint(updateReq);
        assertEquals("再改名", row(id).getName());
        assertEquals("", row(id).getDescription());
        assertEquals(savedContent, row(id).getContent());
        assertEquals(2, row(id).getVersion());

        // 旧版本号再提交：冲突
        assertServiceException(() -> printService.updatePrint(updateReq), AJ_PRINT_VERSION_CONFLICT);
        // 不带版本号：冲突
        updateReq.setVersion(null);
        assertServiceException(() -> printService.updatePrint(updateReq), AJ_PRINT_VERSION_CONFLICT);
        // 不存在
        updateReq.setId(id + 100);
        updateReq.setVersion(0);
        assertServiceException(() -> printService.updatePrint(updateReq), AJ_PRINT_NOT_EXISTS);
        assertEquals(2, row(id).getVersion());
    }

    @Test
    public void testDesign_andOptimisticLock() {
        AjPrintSaveReqVO createReq = saveReq("tpl_a", CONTENT);
        createReq.setRemark("备注");
        Long id = printService.createPrint(createReq);

        // 正常保存设计：只改版式，名称、备注、编码不动；返回保存后的版本号
        AjPrintDesignReqVO designReq = designReq(id, CONTENT.replace("order.orderNo", "order.no"), 0);
        assertEquals(1, printService.designPrint(designReq));
        AjReportDO designed = row(id);
        assertTrue(designed.getContent().contains("order.no"));
        assertEquals("tpl_a", designed.getCode());
        assertEquals(createReq.getName(), designed.getName());
        assertEquals("备注", designed.getDescription());
        assertEquals(1, designed.getVersion());

        // 与修改基本信息共用一个版本号：基本信息改过之后，设计器手里的旧版本号冲突
        AjPrintSaveReqVO updateReq = saveReq("tpl_a", null);
        updateReq.setId(id);
        updateReq.setVersion(1);
        printService.updatePrint(updateReq);
        designReq.setVersion(1);
        assertServiceException(() -> printService.designPrint(designReq), AJ_PRINT_VERSION_CONFLICT);
        // 不带版本号：冲突
        designReq.setVersion(null);
        assertServiceException(() -> printService.designPrint(designReq), AJ_PRINT_VERSION_CONFLICT);
        // 不存在
        assertServiceException(() -> printService.designPrint(designReq(id + 100, CONTENT, 0)), AJ_PRINT_NOT_EXISTS);
        // 内容不合法：不保存
        assertServiceExceptionCode(() -> printService.designPrint(designReq(id,
                CONTENT.replace("\"options\"", "\"options\":{\"formatter\":\"x\"},\"o\""), 2)),
                AJ_PRINT_CONTENT_INVALID);
        assertEquals(2, row(id).getVersion());
        assertTrue(row(id).getContent().contains("order.no"));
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
    public void testDelete_revokesShares() {
        // 准备参数：一个打印模板，一个不相干的模板
        Long id = printService.createPrint(saveReq("tpl_a", CONTENT));
        Long other = printService.createPrint(saveReq("tpl_b", CONTENT));

        // 调用
        printService.deletePrint(id);
        // 断言：删除模板即撤销它的分享（按编码），别的模板不受影响
        verify(shareService).deleteShareListByReportCode("tpl_a");
        verify(shareService, never()).deleteShareListByReportCode("tpl_b");
        assertNotNull(printService.getPrint(other));

        // 不存在时先拒绝，不碰分享
        reset(shareService);
        assertServiceException(() -> printService.deletePrint(id), AJ_PRINT_NOT_EXISTS);
        verifyNoInteractions(shareService);
    }

    @Test
    public void testCopy() {
        AjPrintSaveReqVO reqVO = saveReq("tpl_a", CONTENT);
        reqVO.setRemark("备注");
        Long id = printService.createPrint(reqVO);
        // 源模板改过一次（版本号 1），审计字段是早先别人写的；状态、下载次数、可见名单、查询参数都不是默认值
        AjPrintSaveReqVO updateReq = saveReq("tpl_a", null);
        updateReq.setId(id);
        updateReq.setVersion(0);
        printService.updatePrint(updateReq);
        LocalDateTime oldTime = LocalDateTime.of(2020, 1, 1, 0, 0);
        AjReportDO source = new AjReportDO().setId(id)
                .setStatus(CommonStatusEnum.DISABLE.getStatus()).setDownloadCount(7L).setViewScope(1)
                .setViewUserIds(Collections.singletonList(1L)).setViewRoleIds(Collections.singletonList(2L))
                .setSetParam("{\"order_list\":{\"orderNo\":\"SO001\"}}");
        source.setCreator("source_creator").setUpdater("source_updater")
                .setCreateTime(oldTime).setUpdateTime(oldTime);
        reportMapper.updateById(source);

        AjPrintCopyReqVO copyReq = new AjPrintCopyReqVO();
        copyReq.setId(id);
        copyReq.setCode("tpl_copy");
        copyReq.setName("副本");
        Long copyId = printService.copyPrint(copyReq);

        AjReportDO copy = row(copyId);
        assertNotEquals(id, copyId);
        assertEquals("tpl_copy", copy.getCode());
        assertEquals("副本", copy.getName());
        assertEquals(AjReportTypeEnum.PRINT.getType(), copy.getType());
        assertEquals("备注", copy.getDescription());
        assertEquals(CONTENT, copy.getContent());
        assertEquals(0, copy.getVersion()); // 版本号取库列默认值，不沿用源模板的
        // 审计字段由新增重新生成，不沿用源模板的
        assertNotEquals("source_creator", copy.getCreator());
        assertNotEquals("source_updater", copy.getUpdater());
        assertTrue(copy.getCreateTime().isAfter(oldTime));
        assertTrue(copy.getUpdateTime().isAfter(oldTime));
        // 状态、下载次数、可见范围及名单、查询参数取库列默认值，不沿用源模板的
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), copy.getStatus());
        assertEquals(0L, copy.getDownloadCount());
        assertEquals(0, copy.getViewScope());
        assertTrue(copy.getViewUserIds() == null || copy.getViewUserIds().isEmpty());
        assertTrue(copy.getViewRoleIds() == null || copy.getViewRoleIds().isEmpty());
        assertNull(copy.getSetParam());
        // 源模板不受影响
        assertEquals("tpl_a", row(id).getCode());
        assertEquals(1, row(id).getVersion());
        verifyNoInteractions(shareService); // 分享不复制

        assertServiceException(() -> printService.copyPrint(copyReq), AJ_PRINT_CODE_DUPLICATE);
        copyReq.setId(id + 100);
        copyReq.setCode("tpl_other");
        assertServiceException(() -> printService.copyPrint(copyReq), AJ_PRINT_NOT_EXISTS);
    }

    // 分页用例在 TenantTest 里：MyBatis Plus 的 count 语句会跨测试上下文缓存，放在带租户插件的上下文里才稳定

    @Test
    public void testGetPrintByCode() {
        Long id = printService.createPrint(saveReq("tpl_a", CONTENT));

        AjPrintRespVO print = printService.getPrintByCode("tpl_a");
        assertEquals(id, print.getId());
        assertEquals(CONTENT, print.getContent());
        // 编码精确匹配；不存在、为空、已删除都报不存在
        assertServiceException(() -> printService.getPrintByCode("tpl_"), AJ_PRINT_NOT_EXISTS);
        assertServiceException(() -> printService.getPrintByCode(null), AJ_PRINT_NOT_EXISTS);
        printService.deletePrint(id);
        assertServiceException(() -> printService.getPrintByCode("tpl_a"), AJ_PRINT_NOT_EXISTS);
    }

    @Test
    public void testGetPrintByCode_disabledAndOtherTypeNotExists() {
        Long id = printService.createPrint(saveReq("tpl_a", CONTENT));
        insertExcel("xls_a");

        // 关闭的模板按不存在；重新开启后可取；管理端按编号仍然读得到
        reportMapper.updateById(new AjReportDO().setId(id).setStatus(CommonStatusEnum.DISABLE.getStatus()));
        assertServiceException(() -> printService.getPrintByCode("tpl_a"), AJ_PRINT_NOT_EXISTS);
        assertNotNull(printService.getPrint(id));
        reportMapper.updateById(new AjReportDO().setId(id).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        assertEquals(id, printService.getPrintByCode("tpl_a").getId());

        // 其它类型的报表编码按不存在
        assertServiceException(() -> printService.getPrintByCode("xls_a"), AJ_PRINT_NOT_EXISTS);
    }

    @Test
    public void testCreate_dataSetBinding() {
        // 不关联：空串按不关联，登记为空数组
        AjPrintSaveReqVO blank = saveReq("tpl_blank", CONTENT);
        blank.setSetCode("");
        Long blankId = printService.createPrint(blank);
        assertEquals(Collections.emptyList(), row(blankId).getSetCodes());
        assertNull(printService.getPrint(blankId).getSetCode());

        // 关联：按提交的编码保存，不校验数据集的存在、状态
        AjPrintSaveReqVO bound = saveReq("tpl_bound", CONTENT);
        bound.setSetCode("missing_set");
        Long boundId = printService.createPrint(bound);
        assertEquals(Collections.singletonList("missing_set"), row(boundId).getSetCodes());
        assertEquals("missing_set", printService.getPrint(boundId).getSetCode());
        verifyNoInteractions(dataSetService);
    }

    @Test
    public void testDesign_dataSetBinding() {
        Long id = createBound("tpl_a", "order_list");
        AjPrintDesignReqVO designReq = designReq(id, CONTENT, 0);

        // 不传：沿用原关联
        designReq.setSetCode(null);
        assertEquals(1, printService.designPrint(designReq));
        assertEquals(Collections.singletonList("order_list"), row(id).getSetCodes());
        // 传同一编码
        designReq.setVersion(1);
        designReq.setSetCode("order_list");
        assertEquals(2, printService.designPrint(designReq));
        assertEquals(Collections.singletonList("order_list"), row(id).getSetCodes());

        // 改关联：按提交的编码保存，不校验数据集的存在、状态
        designReq.setVersion(2);
        designReq.setSetCode("other_set");
        assertEquals(3, printService.designPrint(designReq));
        assertEquals(Collections.singletonList("other_set"), row(id).getSetCodes());
        verifyNoInteractions(dataSetService);

        // 旧版本号解除关联：冲突，不会清掉有效的关联
        designReq.setVersion(2);
        designReq.setSetCode("");
        assertServiceException(() -> printService.designPrint(designReq), AJ_PRINT_VERSION_CONFLICT);
        AjReportDO stale = row(id);
        assertEquals(Collections.singletonList("other_set"), stale.getSetCodes());
        assertEquals(3, stale.getVersion());

        // 空串解除关联：库里写空数组，版式照常更新
        designReq.setVersion(3);
        designReq.setContent(CONTENT.replace("order.orderNo", "order.no"));
        assertEquals(4, printService.designPrint(designReq));
        AjReportDO unbound = row(id);
        assertEquals(Collections.emptyList(), unbound.getSetCodes());
        assertNull(printService.getPrint(id).getSetCode());
        assertTrue(unbound.getContent().contains("order.no"));
        assertEquals(4, unbound.getVersion());
    }

    @Test
    public void testDataSetBinding_codeWithComma() {
        // 数据集编码可以含逗号：登记是 JSON 数组，不能被逗号拆开或拼接
        Long id = createBound("tpl_a", "set,with,comma");
        assertEquals(Collections.singletonList("set,with,comma"), row(id).getSetCodes());
        assertEquals("set,with,comma", printService.getPrint(id).getSetCode());
        assertEquals("set,with,comma", printService.getPrintByCode("tpl_a").getSetCode());

        AjPrintDesignReqVO designReq = designReq(id, CONTENT, 0);
        // 沿用（null）：原样保留
        designReq.setSetCode(null);
        assertEquals(1, printService.designPrint(designReq));
        assertEquals(Collections.singletonList("set,with,comma"), row(id).getSetCodes());
        // 改绑：另一个含逗号的编码
        designReq.setVersion(1);
        designReq.setSetCode("a,b");
        assertEquals(2, printService.designPrint(designReq));
        assertEquals(Collections.singletonList("a,b"), row(id).getSetCodes());
        assertEquals("a,b", printService.getPrint(id).getSetCode());
        // 取数按完整编码，不被拆开
        mockDataSetByCode("a,b", "orderNo");
        when(dataSetService.getDataSetDataPage(eq("a,b"), any())).thenReturn(PageResult.empty());
        printService.getPrintData(dataReq(id, "{\"a,b\":{\"orderNo\":\"SO001\"}}"));
        verify(dataSetService).getDataSetDataPage("a,b", Collections.<String, Object>singletonMap("orderNo", "SO001"));
        // 解绑（空串）：登记清空
        designReq.setVersion(2);
        designReq.setSetCode("");
        assertEquals(3, printService.designPrint(designReq));
        assertEquals(Collections.emptyList(), row(id).getSetCodes());
        assertNull(printService.getPrint(id).getSetCode());
        assertNull(printService.getPrintDataSet(id));
        // 复制带上含逗号的关联
        Long boundId = createBound("tpl_b", "x,y");
        AjPrintCopyReqVO copyReq = new AjPrintCopyReqVO();
        copyReq.setId(boundId);
        copyReq.setCode("tpl_b_copy");
        copyReq.setName("副本");
        assertEquals("x,y", printService.getPrint(printService.copyPrint(copyReq)).getSetCode());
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
        assertEquals(Collections.singletonList("order_list"), row(copyId).getSetCodes());
        verifyNoInteractions(dataSetService);
    }

    @Test
    public void testGetPrintData() {
        Long id = createBound("tpl_a", "order_list");
        mockDataSetByCode("order_list", "orderNo", "status");
        List<JSONObject> rows = Arrays.asList(new JSONObject().fluentPut("orderNo", "SO001"),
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
        // 准备参数：预览页 A 打开了关联 order_list 的模板（版本 0），按订单号筛选
        Long id = createBound("tpl_a", "order_list");
        mockDataSetByCode("order_list", "orderNo");
        mockDataSetByCode("customer_list", "orderNo");
        AjPrintDataReqVO stale = dataReq(id, "{\"order_list\":{\"orderNo\":\"SO001\"}}");
        assertEquals(0, stale.getVersion());
        // 另一个标签页把模板改绑到 customer_list 并保存（版本 1）
        AjPrintDesignReqVO designReq = designReq(id, CONTENT, 0);
        designReq.setSetCode("customer_list");
        assertEquals(1, printService.designPrint(designReq));

        // 调用，并断言异常：A 带旧版本号取数，拒绝，不用旧版式、丢掉筛选去取新数据集
        assertServiceException(() -> printService.getPrintData(stale), AJ_PRINT_DATA_VERSION_CHANGED);

        // 调用，并断言异常：比库里新的版本号同样拒绝
        AjPrintDataReqVO ahead = dataReq(id, null);
        ahead.setVersion(9);
        assertServiceException(() -> printService.getPrintData(ahead), AJ_PRINT_DATA_VERSION_CHANGED);
        // 断言
        verify(dataSetService, never()).getDataSetDataPage(anyString(), any());

        // 调用：重新打开（带新版本号）按新关联取数；同一版本反复取数照常
        when(dataSetService.getDataSetDataPage(eq("customer_list"), any())).thenReturn(PageResult.empty());
        AjPrintDataReqVO reopened = dataReq(id, "{\"customer_list\":{\"orderNo\":\"SO002\"}}");
        assertEquals(1, reopened.getVersion());
        printService.getPrintData(reopened);
        printService.getPrintData(reopened);
        verify(dataSetService, times(2)).getDataSetDataPage("customer_list",
                Collections.<String, Object>singletonMap("orderNo", "SO002"));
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

    @Test
    public void testOtherTypeReport_treatedAsNotExists() {
        // mock 数据：一张 Excel 报表（带内容、数据集登记），拿它的编号、编码调用全部打印接口
        AjReportDO excel = insertExcel("xls_a");
        Long id = excel.getId();
        AjPrintSaveReqVO updateReq = saveReq("xls_a", CONTENT);
        updateReq.setId(id);
        updateReq.setVersion(0);
        updateReq.setSetCode("evil_set");
        AjPrintCopyReqVO copyReq = new AjPrintCopyReqVO();
        copyReq.setId(id);
        copyReq.setCode("xls_copy");
        copyReq.setName("副本");
        mockDataSetByCode("s1", "p");

        // 按编号的接口都按不存在
        assertNull(printService.getPrint(id));

        // 调用，并断言异常
        assertServiceException(() -> printService.updatePrint(updateReq), AJ_PRINT_NOT_EXISTS);
        AjPrintDesignReqVO designReq = designReq(id, CONTENT, 0);
        designReq.setSetCode("evil_set");
        assertServiceException(() -> printService.designPrint(designReq), AJ_PRINT_NOT_EXISTS);
        assertServiceException(() -> printService.deletePrint(id), AJ_PRINT_NOT_EXISTS);
        assertServiceException(() -> printService.copyPrint(copyReq), AJ_PRINT_NOT_EXISTS);
        assertServiceException(() -> printService.getPrintDataSet(id), AJ_PRINT_NOT_EXISTS);
        assertServiceException(() -> printService.getPrintData(dataReq(id, 0, null)), AJ_PRINT_NOT_EXISTS);
        // 按编码的接口、匿名分享的两个入口（按编号）同样按不存在
        assertServiceException(() -> printService.getPrintByCode("xls_a"), AJ_PRINT_NOT_EXISTS);
        // 断言
        assertNull(printService.getPrintForShare(id));
        assertServiceException(() -> printService.getPrintDataForShare(id, null), AJ_PRINT_NOT_EXISTS);

        // 断言：报表没有变化（没被改、没被删、没被复制），没有取数、没有撤销分享
        assertExcelUnchanged(excel);
        assertNull(reportMapper.selectMetaByCode("xls_copy"));
        verify(dataSetService, never()).getDataSetDataPage(anyString(), any());
        verifyNoInteractions(shareService);
        // 打印分页只看得到打印模板：分页用例在 TenantTest 里，见 testGetPage_onlyPrintTemplates
    }

    @Test
    public void testGetPrintForShare() {
        AjPrintSaveReqVO reqVO = saveReq("tpl_a", CONTENT);
        reqVO.setRemark("备注");
        reqVO.setSetCode("order_list");
        Long id = printService.createPrint(reqVO);

        // 调用
        AjPrintRespVO result = printService.getPrintForShare(id);
        // 断言：按编号取到完整的模板（版式、关联的数据集、版本号）
        assertEquals(id, result.getId());
        assertEquals("tpl_a", result.getCode());
        assertEquals(CONTENT, result.getContent());
        assertEquals("order_list", result.getSetCode());
        assertEquals("备注", result.getRemark());
        assertEquals(0, result.getVersion());
        // 不存在、为空、已删除：返回 null，由调用方按分享不存在处理
        assertNull(printService.getPrintForShare(id + 100));
        assertNull(printService.getPrintForShare(null));
        printService.deletePrint(id);
        assertNull(printService.getPrintForShare(id));
    }

    @Test
    public void testShareByOldId_afterDeleteAndRecreate_readsNothing() {
        // mock 数据：模板被删除后用同编码、同类型重建
        Long oldId = createBound("tpl_a", "order_list");
        printService.deletePrint(oldId);
        Long newId = createBound("tpl_a", "order_list");
        assertNotEquals(oldId, newId);

        // 调用：令牌里确认的旧编号、新编号分别读取
        AjPrintRespVO oldPrint = printService.getPrintForShare(oldId);
        AjPrintRespVO newPrint = printService.getPrintForShare(newId);
        // 断言：旧编号读不到新模板，新编号才读得到
        assertNull(oldPrint);
        assertEquals(newId, newPrint.getId());

        // 调用，并断言异常：旧编号取数
        assertServiceException(() -> printService.getPrintDataForShare(oldId, null), AJ_PRINT_NOT_EXISTS);
        // 断言：不会用它关联的数据集取数
        verifyNoInteractions(dataSetService);
    }

    @Test
    public void testShareById_templateDeleted_dataNotExists() {
        // mock 数据：关联了数据集的模板，校验令牌之后被删除
        Long id = createBound("tpl_a", "order_list");
        mockDataSetByCode("order_list", "orderNo");
        printService.deletePrint(id);

        // 调用
        AjPrintRespVO print = printService.getPrintForShare(id);
        // 断言：按编号的匿名读取返回 null
        assertNull(print);

        // 调用，并断言异常：取数得到打印模板不存在
        assertServiceException(() -> printService.getPrintDataForShare(id, null), AJ_PRINT_NOT_EXISTS);
        // 断言：不取数
        verify(dataSetService, never()).getDataSetDataPage(anyString(), any());
    }

    @Test
    public void testGetPrintDataForShare() {
        // 没绑定数据集：返回空列表，不取数
        Long unboundId = printService.createPrint(saveReq("tpl_unbound", CONTENT));
        assertEquals(Collections.emptyList(), printService.getPrintDataForShare(unboundId, "{\"order_list\":{\"orderNo\":\"SO001\"}}"));
        verifyNoInteractions(dataSetService);

        // 绑定：只取声明过的参数、只取关联的数据集；按匿名分享执行
        Long id = createBound("tpl_a", "order_list");
        mockDataSetByCode("order_list", "orderNo");
        List<Boolean> shareFlags = new ArrayList<>();
        List<JSONObject> rows = Collections.singletonList(new JSONObject().fluentPut("orderNo", "SO001"));
        when(dataSetService.getDataSetDataPage(eq("order_list"), any())).thenAnswer(invocation -> {
            shareFlags.add(AjShareSecurityUtils.isShareExecution());
            return new PageResult<>(rows, 1L);
        });

        List<JSONObject> result = printService.getPrintDataForShare(id,
                "{\"order_list\":{\"orderNo\":\"SO001\",\"loginUserId\":9},\"other_set\":{\"a\":1}}");

        assertEquals(rows, result);
        verify(dataSetService).getDataSetDataPage("order_list", Collections.<String, Object>singletonMap("orderNo", "SO001"));
        verify(dataSetService, never()).getDataSetDataPage(eq("other_set"), any());
        assertEquals(Collections.singletonList(true), shareFlags);
        assertFalse(AjShareSecurityUtils.isShareExecution()); // 结束后恢复
        // 不带参数：按空参数取数
        assertEquals(rows, printService.getPrintDataForShare(id, null));
        verify(dataSetService).getDataSetDataPage("order_list", Collections.emptyMap());

        // 不存在、为空：打印模板不存在；参数不合法照常拒绝
        assertServiceException(() -> printService.getPrintDataForShare(id + 100, null), AJ_PRINT_NOT_EXISTS);
        assertServiceException(() -> printService.getPrintDataForShare(null, null), AJ_PRINT_NOT_EXISTS);
        assertServiceException(() -> printService.getPrintDataForShare(id, "["), AJ_PRINT_SET_PARAM_INVALID, "不是合法的 JSON");
    }

    /**
     * 挂上宿主的租户插件的测试配置：同一个 MybatisPlusInterceptor 上加租户行过滤
     */
    @TestConfiguration(proxyBeanMethods = false)
    static class TenantPluginConfig {

        @Bean
        static BeanPostProcessor tenantMybatisPlusInterceptorPostProcessor() {
            return new BeanPostProcessor() {

                @Override
                public Object postProcessBeforeInitialization(Object bean, String beanName) {
                    if (bean instanceof MybatisPlusInterceptor) {
                        TenantLineInnerInterceptor inner = new TenantLineInnerInterceptor(
                                new TenantDatabaseInterceptor(new TenantProperties()));
                        MyBatisUtils.addInterceptor((MybatisPlusInterceptor) bean, inner, 0);
                    }
                    return bean;
                }

            };
        }

    }

    /**
     * 挂上宿主的租户插件，验证同编码的模板按租户隔离
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @Import({AjPrintServiceImpl.class, AjReportServiceImpl.class, TenantPluginConfig.class})
    class TenantTest extends BaseDbUnitTest {

        @Resource
        private AjPrintServiceImpl printService;
        @Resource
        private AjReportMapper reportMapper;

        @MockitoBean
        private AjDataSetService dataSetService;
        @MockitoBean
        private AjShareService shareService;
        @MockitoBean
        private SecurityFrameworkService securityFrameworkService;
        @MockitoBean
        private AdminUserApi adminUserApi;
        @MockitoBean
        private RoleApi roleApi;
        @MockitoBean
        private PermissionApi permissionApi;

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
                second.setRemark("备注");
                second.setSetCode("order_list");
                Long secondId = printService.createPrint(second);
                printService.createPrint(saveReq("other", CONTENT));
                // 库里带默认参数、可见名单：列表不读这些列（AjReportRespVO 有名单字段，不能因共用而返回）
                reportMapper.updateById(new AjReportDO().setId(secondId).setSetParam("{\"order_list\":{}}")
                        .setViewScope(1).setViewUserIds(Collections.singletonList(1L))
                        .setViewRoleIds(Collections.singletonList(2L)));

                AjReportPageReqVO pageReq = new AjReportPageReqVO();
                pageReq.setCode("order");
                PageResult<AjReportRespVO> page = printService.getPrintPage(pageReq);
                assertEquals(2, page.getTotal());
                // 排序同大屏、文档：更新时间、编号倒序
                assertEquals("order_b", page.getList().get(0).getCode());

                pageReq.setName("退货");
                page = printService.getPrintPage(pageReq);
                assertEquals(1, page.getTotal());
                AjReportRespVO row = page.getList().get(0);
                assertEquals("order_b", row.getCode());
                assertEquals("备注", row.getDescription());
                assertEquals(Collections.singletonList("order_list"), row.getSetCodes());
                assertNull(row.getViewScope());
                assertNull(row.getViewUserIds());
                assertNull(row.getViewRoleIds());
                AjReportDO pageRow = reportMapper.selectPage(pageReq, AjReportTypeEnum.PRINT_TYPES).getList().get(0);
                assertNull(pageRow.getContent()); // 列表不读模板内容；按编号、按编码取才带
                assertNull(pageRow.getSetParam());
                assertEquals(CONTENT, printService.getPrint(row.getId()).getContent());
            });
            // 其他租户看不到
            TenantUtils.execute(OTHER_TENANT_ID, () -> assertTrue(printService
                    .getPrintPage(new AjReportPageReqVO()).getList().isEmpty()));
        }

        @Test
        public void testGetPage_onlyPrintTemplates() {
            // mock 数据：同租户下一张 Excel 报表和一个打印模板
            TenantUtils.execute(TENANT_ID, () -> {
                AjReportDO excel = new AjReportDO().setCode("xls_a").setName("Excel 报表").setType("excel");
                excel.setStatus(CommonStatusEnum.ENABLE.getStatus());
                reportMapper.insert(excel);
                Long printId = printService.createPrint(saveReq("tpl_a", CONTENT));

                // 调用
                PageResult<AjReportRespVO> page = printService.getPrintPage(new AjReportPageReqVO());
                // 断言：打印分页只看得到打印模板
                assertEquals(1, page.getTotal());
                assertEquals(printId, page.getList().get(0).getId());
            });
        }

        @Test
        public void testCrossTenantNotVisible() {
            // 准备参数：原租户的模板关联了数据集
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
                assertServiceException(() -> printService.designPrint(designReq(id, CONTENT, 0)), AJ_PRINT_NOT_EXISTS);
                AjPrintCopyReqVO copy = new AjPrintCopyReqVO();
                copy.setId(id);
                copy.setCode("c");
                copy.setName("c");
                assertServiceException(() -> printService.copyPrint(copy), AJ_PRINT_NOT_EXISTS);
                // 取数：按编号读不到别的租户的模板，不会用它关联的数据集取数
                assertServiceException(() -> printService.getPrintData(dataReq(id, 0, null)), AJ_PRINT_NOT_EXISTS);
                assertServiceException(() -> printService.getPrintDataSet(id), AJ_PRINT_NOT_EXISTS);
                // 匿名分享的两个入口同样按编号在当前租户里找
                assertNull(printService.getPrintForShare(id));
                assertServiceException(() -> printService.getPrintDataForShare(id, null), AJ_PRINT_NOT_EXISTS);
            });
            verify(dataSetService, never()).getDataSetDataPage(anyString(), any());
            verifyNoInteractions(shareService);
            // 原租户不受影响
            TenantUtils.execute(TENANT_ID, () -> assertNotNull(printService.getPrint(id)));
        }

    }

}
