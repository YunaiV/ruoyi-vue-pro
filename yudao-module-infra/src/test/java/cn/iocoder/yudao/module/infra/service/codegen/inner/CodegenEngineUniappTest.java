package cn.iocoder.yudao.module.infra.service.codegen.inner;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenColumnDO;
import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenTableDO;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenFrontTypeEnum;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenTemplateTypeEnum;
import com.baomidou.mybatisplus.annotation.DbType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link CodegenEngine} 的 Vue3 Admin Uniapp + Wot UI 单元测试
 *
 * @author 芋道源码
 */
public class CodegenEngineUniappTest extends CodegenEngineAbstractTest {

    @Test
    public void testExecute_one() {
        // 准备参数
        CodegenTableDO table = getTable("student")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT.getType())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());
        List<CodegenColumnDO> columns = getColumnList("student");

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        // 断言
        assertResult(result, "/vue3_admin_uniapp_one");
    }

    @Test
    public void testExecute_dictSearch() {
        // 准备参数
        CodegenTableDO table = getTable("student")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT.getType())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());
        List<CodegenColumnDO> columns = getColumnList("student");

        // 调用并断言数字、布尔字典
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        String searchForm = result.get("yudao-ui-admin-uniapp/src/pages-infra/demo/modules/search-form.vue");
        assertFalse(searchForm.contains("<wd-radio"));
        assertTrue(searchForm.contains("all-option"));
        assertTrue(searchForm.contains(":columns=\"getIntDictOptions(DICT_TYPE.SYSTEM_USER_SEX)\""));
        assertTrue(searchForm.contains(":columns=\"getBoolDictOptions(DICT_TYPE.INFRA_BOOLEAN_STRING)\""));

        // 调用，并断言：字符串字典
        columns.stream().filter(column -> "sex".equals(column.getJavaField())).findFirst()
                .orElseThrow(AssertionError::new)
                .setJavaType("String");
        result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        searchForm = result.get("yudao-ui-admin-uniapp/src/pages-infra/demo/modules/search-form.vue");
        assertTrue(searchForm.contains(":columns=\"getStringDictOptions(DICT_TYPE.SYSTEM_USER_SEX)\""));
        assertTrue(searchForm.contains("sex: undefined as string | undefined,"));
    }

    @Test
    public void testExecute_tree() {
        // 准备参数
        CodegenTableDO table = getTable("category")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT.getType())
                .setTemplateType(CodegenTemplateTypeEnum.TREE.getType());
        List<CodegenColumnDO> columns = getColumnList("category");

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        // 断言
        assertResult(result, "/vue3_admin_uniapp_tree");
    }

    @Test
    public void testExecute_semantics() {
        // 准备参数
        CodegenTableDO table = getTable("student")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT.getType())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());
        List<CodegenColumnDO> columns = getColumnList("student");
        columns.stream().filter(column -> "memo".equals(column.getJavaField())).findFirst()
                .orElseThrow(AssertionError::new)
                .setJavaType("Float").setHtmlType("input");

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        // 断言
        String api = result.get("yudao-ui-admin-uniapp/src/api/infra/demo/index.ts");
        assertTrue(api.contains("birthday: Date"));
        assertFalse(api.contains("birthday: number"));
        assertTrue(api.contains("createTime?: Date // 创建时间"));
        assertTrue(api.contains("memo: number"));
        assertFalse(api.contains("createTime?: number"));
        String form = result.get("yudao-ui-admin-uniapp/src/pages-infra/demo/form/index.vue");
        assertTrue(form.contains("v-model=\"formData.memo\""));
        assertTrue(form.contains(":precision=\"2\""));
        String detail = result.get("yudao-ui-admin-uniapp/src/pages-infra/demo/detail/index.vue");
        assertTrue(detail.contains("type=\"danger\""));
        assertFalse(detail.contains("type=\"error\""));
    }

    @Test
    public void testExecute_stringPrimaryKey() {
        // 准备主表
        CodegenTableDO table = getTable("student")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT.getType())
                .setTemplateType(CodegenTemplateTypeEnum.MASTER_ERP.getType());
        List<CodegenColumnDO> columns = getColumnList("student");
        columns.stream().filter(CodegenColumnDO::getPrimaryKey).findFirst()
                .orElseThrow(AssertionError::new).setJavaType("String");
        // 准备子表
        CodegenTableDO contactTable = getTable("contact")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                .setFrontType(CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT.getType())
                .setSubJoinColumnId(100L).setSubJoinMany(true);
        List<CodegenColumnDO> contactColumns = getColumnList("contact");
        contactColumns.stream().filter(CodegenColumnDO::getPrimaryKey).findFirst().orElseThrow(IllegalStateException::new).setJavaType("String");
        contactColumns.stream().filter(column -> ObjUtil.equals(column.getId(), 100L))
                .findFirst().orElseThrow(IllegalStateException::new).setJavaType("String");

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns,
                Collections.singletonList(contactTable), Collections.singletonList(contactColumns));
        // 断言
        String api = result.get("yudao-ui-admin-uniapp/src/api/infra/demo/index.ts");
        assertTrue(api.contains("return http.post<string>('/infra/student/create', data)"));
        assertTrue(api.contains("studentId: string"));
        assertTrue(api.contains("getStudentContact(id: string)"));
        assertTrue(api.contains("deleteStudentContact(id: string)"));
        String detail = result.get("yudao-ui-admin-uniapp/src/pages-infra/demo/detail/index.vue");
        assertFalse(detail.contains("Number(props.id)"));
        String subForm = result.get("yudao-ui-admin-uniapp/src/pages-infra/demo/student-contact/form/index.vue");
        assertTrue(subForm.contains("id?: string"));
        assertTrue(subForm.contains("studentId?: string"));
        // 断言：字符串主键、关联字段按原值使用，不经过数字编号解析
        assertTrue(subForm.contains("  studentId: props.studentId,"));
        assertTrue(subForm.contains("  const id = props.id\n"));
        assertFalse(subForm.contains("parseId("));
    }

    @Test
    public void testExecute_treeSearch() {
        // 准备参数
        CodegenTableDO table = getTable("category")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT.getType())
                .setTemplateType(CodegenTemplateTypeEnum.TREE.getType());
        List<CodegenColumnDO> columns = getColumnList("category");

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        // 断言
        String index = result.get("yudao-ui-admin-uniapp/src/pages-infra/demo/index.vue");
        assertTrue(index.contains("currentParentId.value === 0\n  ? list.value"));
        assertFalse(index.contains("list.value.filter"));
        String breadcrumb = result.get("yudao-ui-admin-uniapp/src/pages-infra/demo/modules/breadcrumb.vue");
        assertTrue(breadcrumb.contains("modelValue: number"));
        assertFalse(breadcrumb.contains("TreeValue"));
    }

    @Test
    public void testExecute_duplicateErpSymbol() {
        // 准备主表
        CodegenTableDO table = getTable("student")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT.getType())
                .setTemplateType(CodegenTemplateTypeEnum.MASTER_ERP.getType());
        List<CodegenColumnDO> columns = getColumnList("student");
        // 准备两个归一化名称相同的子表
        CodegenTableDO crmItemTable = getTable("contact").setModuleName("crm").setClassName("CrmOrderItem")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                .setFrontType(CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT.getType())
                .setSubJoinColumnId(100L).setSubJoinMany(true);
        CodegenTableDO erpItemTable = getTable("contact").setModuleName("erp").setClassName("ErpOrderItem")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                .setFrontType(CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT.getType())
                .setSubJoinColumnId(100L).setSubJoinMany(true);
        List<CodegenColumnDO> crmItemColumns = getColumnList("contact");
        List<CodegenColumnDO> erpItemColumns = getColumnList("contact");

        // 调用，并断言异常
        ServiceException exception = assertThrows(ServiceException.class,
                () -> codegenEngine.execute(DbType.MYSQL, table, columns,
                        Arrays.asList(crmItemTable, erpItemTable), Arrays.asList(crmItemColumns, erpItemColumns)));
        // 断言
        assertTrue(exception.getMessage().contains("主子表规范化类名(OrderItem)重复"));
    }

    @Test
    public void testExecute_duplicateMasterSymbol() {
        // 准备主表
        CodegenTableDO table = getTable("student")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(CodegenTemplateTypeEnum.MASTER_NORMAL.getType());
        List<CodegenColumnDO> columns = getColumnList("student");
        // 准备两个规范化名称相同的子表
        CodegenTableDO crmItemTable = getTable("contact").setModuleName("crm").setClassName("CrmOrderItem")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(100L).setSubJoinMany(true);
        CodegenTableDO erpItemTable = getTable("contact").setModuleName("erp").setClassName("ErpOrderItem")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(100L).setSubJoinMany(true);
        List<CodegenColumnDO> crmItemColumns = getColumnList("contact");
        List<CodegenColumnDO> erpItemColumns = getColumnList("contact");

        // 调用并断言
        ServiceException exception = assertThrows(ServiceException.class,
                () -> codegenEngine.execute(DbType.MYSQL, table, columns,
                        Arrays.asList(crmItemTable, erpItemTable), Arrays.asList(crmItemColumns, erpItemColumns)));
        assertTrue(exception.getMessage().contains("主子表规范化类名(OrderItem)重复"));
    }

    @Test
    public void testExecute_duplicateMasterFieldNormal() {
        testExecute_duplicateMasterField(CodegenTemplateTypeEnum.MASTER_NORMAL);
    }

    @Test
    public void testExecute_duplicateMasterFieldInner() {
        testExecute_duplicateMasterField(CodegenTemplateTypeEnum.MASTER_INNER);
    }

    @Test
    public void testExecute_duplicateMasterFieldWithMainNormal() {
        testExecute_duplicateMasterFieldWithMain(CodegenTemplateTypeEnum.MASTER_NORMAL);
    }

    @Test
    public void testExecute_duplicateMasterFieldWithMainInner() {
        testExecute_duplicateMasterFieldWithMain(CodegenTemplateTypeEnum.MASTER_INNER);
    }

    @Test
    public void testExecute_duplicateMasterFieldErp() {
        // 准备主表
        CodegenTableDO table = getTable("student")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT.getType())
                .setTemplateType(CodegenTemplateTypeEnum.MASTER_ERP.getType());
        List<CodegenColumnDO> columns = getColumnList("student");
        // 准备属性名同为 items 的子表：Item 一对多、Items 一对一
        CodegenTableDO crmItemTable = getTable("contact").setModuleName("crm").setClassName("CrmItem")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(100L).setSubJoinMany(true);
        CodegenTableDO erpItemsTable = getTable("contact").setModuleName("erp").setClassName("ErpItems")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(100L).setSubJoinMany(false);

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns,
                Arrays.asList(crmItemTable, erpItemsTable),
                Arrays.asList(getColumnList("contact"), getColumnList("contact")));
        // 断言
        assertTrue(result.containsKey("yudao-ui-admin-uniapp/src/pages-infra/demo/item/form/index.vue"));
        assertTrue(result.containsKey("yudao-ui-admin-uniapp/src/pages-infra/demo/items/form/index.vue"));
    }

    @Test
    public void testRegisterGeneratedSource_duplicatePath() {
        // 准备参数
        Map<String, String> generatedSources = new HashMap<>();
        Map<String, Object> bindingMap = new HashMap<>();
        bindingMap.put("subIndex", 0);
        CodegenEngine.registerGeneratedSource(generatedSources, "same.vue", "form_sub.vm", bindingMap);
        bindingMap.put("subIndex", 1);

        // 调用，并断言异常
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> CodegenEngine.registerGeneratedSource(generatedSources, "same.vue", "form_sub.vm", bindingMap));
        // 断言
        assertTrue(exception.getMessage().contains("生成文件路径重复：same.vue"));
        assertTrue(exception.getMessage().contains("form_sub.vm[subIndex=0]"));
        assertTrue(exception.getMessage().contains("form_sub.vm[subIndex=1]"));
    }

    @Test
    public void testExecute_masterNormal() {
        testExecute_master(CodegenTemplateTypeEnum.MASTER_NORMAL, "/vue3_admin_uniapp_master_normal");
    }

    @Test
    public void testExecute_masterInner() {
        testExecute_master(CodegenTemplateTypeEnum.MASTER_INNER, "/vue3_admin_uniapp_master_inner");
    }

    @Test
    public void testExecute_masterErp() {
        testExecute_master(CodegenTemplateTypeEnum.MASTER_ERP, "/vue3_admin_uniapp_master_erp");
    }

    @ParameterizedTest
    @CsvSource({"ONE, false", "ONE, true", "TREE, false", "MASTER_NORMAL, false", "MASTER_INNER, false",
            "MASTER_ERP, false", "MASTER_ERP, true"})
    public void testExecute_pageEntries(CodegenTemplateTypeEnum templateType, boolean stringPrimaryKey) {
        // 准备参数
        boolean tree = templateType == CodegenTemplateTypeEnum.TREE;
        CodegenTableDO table = getTable(tree ? "category" : "student")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT.getType())
                .setTemplateType(templateType.getType());
        List<CodegenColumnDO> columns = getColumnList(tree ? "category" : "student");
        if (stringPrimaryKey) {
            columns.stream().filter(CodegenColumnDO::getPrimaryKey).findFirst().get().setJavaType("String");
        }

        // 调用
        Map<String, String> result;
        if (templateType == CodegenTemplateTypeEnum.ONE || tree) {
            result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        } else {
            CodegenTableDO contactTable = getTable("contact").setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                    .setFrontType(CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT.getType())
                    .setSubJoinColumnId(100L).setSubJoinMany(true);
            CodegenTableDO teacherTable = getTable("teacher").setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                    .setFrontType(CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT.getType())
                    .setSubJoinColumnId(200L).setSubJoinMany(false);
            result = codegenEngine.execute(DbType.MYSQL, table, columns, Arrays.asList(contactTable, teacherTable),
                    Arrays.asList(getColumnList("contact"), getColumnList("teacher")));
        }
        String root = "yudao-ui-admin-uniapp/src/pages-infra/demo/";
        String index = result.get(root + "index.vue");
        String form = result.get(root + "form/index.vue");
        String detail = result.get(root + "detail/index.vue");
        // 断言：列表页的同职责入口与样本一致
        assertTrue(index.contains("function handleRefresh() {"));
        assertTrue(index.contains("function handleForm("));
        assertFalse(index.contains("function handleAdd"));
        assertFalse(index.contains("function reload"));
        assertFalse(form.contains("getTitle"));
        // 断言：表单入口编号，未传（微信小程序为 null）按新增；数字主键经过 parseId，0、空串或非法值返回上一页；字符串主键按原值使用
        assertTrue(form.contains("  if (props.id == null) {\n    return\n  }\n"));
        assertFalse(form.contains("props.id === undefined"));
        if (stringPrimaryKey) {
            assertTrue(form.contains("  const id = props.id\n  if (!id) {\n    return handleBack()\n  }\n"));
            assertFalse(form.contains("parseId(props.id)"));
            assertFalse(detail.contains("parseId(props.id)"));
        } else {
            assertTrue(form.contains("  const id = parseId(props.id)\n  if (!id) {\n    return handleBack()\n  }\n"));
            assertTrue(form.contains("import { parseId } from '@/utils/id'"));
            assertTrue(detail.contains("const id = parseId(props.id)"));
        }
        // 断言：先写入编号再加载详情，提交按已加载的编号判断新增或更新
        assertTrue(form.contains("  formData.value.id = id\n  formLoading.value = true\n"));
        assertTrue(form.contains("if (props.id != null && !formData.value.id) {\n    return\n  }"));
        assertFalse(form.contains("props.id !== undefined"));
        // 断言：详情查无记录时先提示再延迟返回，留出提示展示时间，也不回填空表单
        assertTrue(form.contains("    if (!data) {\n      toast.warning('记录不存在或已删除')\n"
                + "      return delay(handleBack)\n    }\n"
                + "    formData.value = data\n"), form);
        assertEquals(1, StrUtil.count(form, "import { delay, navigateBackPlus } from '@/utils'"), form);
        assertEquals(1, StrUtil.count(form, "from '@/utils'\n"), form);
        assertEquals(1, StrUtil.count(form, "toast.warning('记录不存在或已删除')"), form);
        assertFalse(form.contains("uni.showToast"), form);
        assertFalse(form.contains("showRecordNotFound"), form);
        // 断言：列表、详情的普通字段原样展示，不逐字段补「-」占位
        for (String page : new String[]{index, detail}) {
            assertFalse(page.contains("|| '-'"), page);
            assertFalse(page.contains("?? '-'"), page);
        }
        if (tree) {
            // 树表：顶层新增不带上级，进入子层后带当前上级；表单的上级按 parseId 解析，0 是合法根
            assertTrue(index.contains("url: parentId === 0 ? '/pages-infra/demo/form/index' : `/pages-infra/demo/form/index?parentId=${parentId}`,"));
            assertTrue(form.contains("parentId: parseId(props.parentId),"));
            assertTrue(index.startsWith("<!-- 分类树表页 -->\n"));
            // 树表：上级树和详情分别加载，上级树加载失败不阻断编辑详情
            assertTrue(form.contains("/** 加载上级分类树 */\nasync function getTree() {\n  const data = await getCategoryList()\n"));
            assertTrue(form.contains("onMounted(() => {\n  getTree()\n  getDetail()\n})"));
            assertFalse(form.contains("onMounted(async"));
        } else {
            assertTrue(form.contains("onMounted(getDetail)"));
        }
        if (templateType == CodegenTemplateTypeEnum.MASTER_NORMAL || templateType == CodegenTemplateTypeEnum.MASTER_INNER) {
            // 普通、内嵌：本地行增删用 Add / Remove，不发删除请求
            assertTrue(form.contains("/** 添加学生联系人 */\nfunction handleStudentContactAdd() {"));
            assertTrue(form.contains("/** 移除学生联系人 */\nfunction handleStudentContactRemove(index: number) {"));
            assertFalse(form.contains("function addStudentContact"));
            assertFalse(form.contains("function removeStudentContact"));
            assertTrue(form.contains("getStudentContactListByStudentId(id),\n      getStudentTeacherByStudentId(id),"));
        }
        if (templateType == CodegenTemplateTypeEnum.MASTER_ERP) {
            // ERP：主表详情加载后刷新子表分页；子表独立新增、编辑、删除
            int loading = detail.indexOf("toast.loading('加载中...')");
            int refresh = detail.indexOf("nextTick(handleStudentContactRefresh)");
            int load = detail.indexOf("detailData.value = (await getStudent(id)) ?? undefined");
            assertTrue(loading > 0 && loading < refresh && refresh < load, "子表刷新放在加载提示之后、主表请求之前");
            assertTrue(detail.contains("async function getDetail() {"));
            assertTrue(detail.contains("function handleStudentContactRefresh() {"));
            assertTrue(detail.contains("function handleStudentContactForm(item?: StudentContact) {"));
            assertTrue(detail.contains("async function handleStudentContactDelete(item: StudentContact) {"));
            assertTrue(detail.contains("async function queryStudentContactList(pageNo: number, pageSize: number) {"));
            assertFalse(detail.contains("loadMain"));
            assertFalse(detail.contains("function openStudentContact"));
            // ERP：子表行的编辑、删除按钮按主表的更新、删除权限显示
            assertTrue(detail.contains("<wd-button v-if=\"hasAccessByCodes(['infra:student:update'])\" size=\"small\" variant=\"plain\" @click=\"handleStudentContactForm(item)\">"));
            assertTrue(detail.contains("<wd-button v-if=\"hasAccessByCodes(['infra:student:delete'])\" size=\"small\" type=\"danger\" variant=\"plain\" @click=\"handleStudentContactDelete(item)\">"));
            assertTrue(detail.contains("@click=\"handleStudentTeacherForm(item)\">"));
            assertEquals(3, StrUtil.count(detail, "hasAccessByCodes(['infra:student:update'])"), detail);
            assertEquals(3, StrUtil.count(detail, "hasAccessByCodes(['infra:student:delete'])"), detail);
            // ERP：子表表单未传编号（微信小程序为 null）按新增，仍要求带主表编号；提交同样按 null 判断
            String subForm = result.get(root + "student-contact/form/index.vue");
            assertTrue(subForm.contains("  if (props.id == null) {\n    if (!formData.value.studentId) {\n"
                    + "      handleBack()\n    }\n    return\n  }\n"));
            assertTrue(subForm.contains("if (props.id != null && !formData.value.id) {\n    return\n  }"));
            assertTrue(subForm.contains("    const data = await getStudentContact(id)\n    if (!data) {\n"
                    + "      toast.warning('记录不存在或已删除')\n      return delay(handleBack)\n    }\n"
                    + "    formData.value = data\n"), subForm);
            assertEquals(1, StrUtil.count(subForm, "import { delay, navigateBackPlus } from '@/utils'"), subForm);
            assertEquals(1, StrUtil.count(subForm, "from '@/utils'\n"), subForm);
            assertEquals(1, StrUtil.count(subForm, "toast.warning('记录不存在或已删除')"), subForm);
            assertFalse(subForm.contains("uni.showToast"), subForm);
            assertFalse(subForm.contains("showRecordNotFound"), subForm);
            assertFalse(subForm.contains("if (!data) {\n      return handleBack()"));
        }
    }

    private void testExecute_duplicateMasterField(CodegenTemplateTypeEnum templateType) {
        // 准备主表
        CodegenTableDO table = getTable("student")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(templateType.getType());
        List<CodegenColumnDO> columns = getColumnList("student");
        // 准备属性名同为 items 的子表：Item 一对多、Items 一对一
        CodegenTableDO crmItemTable = getTable("contact").setModuleName("crm").setClassName("CrmItem")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(100L).setSubJoinMany(true);
        CodegenTableDO erpItemsTable = getTable("contact").setModuleName("erp").setClassName("ErpItems")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(100L).setSubJoinMany(false);
        List<CodegenColumnDO> crmItemColumns = getColumnList("contact");
        List<CodegenColumnDO> erpItemsColumns = getColumnList("contact");

        // 调用并断言
        ServiceException exception = assertThrows(ServiceException.class,
                () -> codegenEngine.execute(DbType.MYSQL, table, columns,
                        Arrays.asList(crmItemTable, erpItemsTable), Arrays.asList(crmItemColumns, erpItemsColumns)));
        assertTrue(exception.getMessage().contains("主子表属性名(items)重复"));
    }

    private void testExecute_duplicateMasterFieldWithMain(CodegenTemplateTypeEnum templateType) {
        // 准备主表
        CodegenTableDO table = getTable("student")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(templateType.getType());
        List<CodegenColumnDO> columns = getColumnList("student");
        columns.stream().filter(column -> "memo".equals(column.getJavaField())).findFirst()
                .orElseThrow(AssertionError::new)
                .setJavaField("items");
        // 准备一对多子表 Item，生成属性名 items
        CodegenTableDO itemTable = getTable("contact").setModuleName("crm").setClassName("CrmItem")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(100L).setSubJoinMany(true);

        // 调用并断言
        ServiceException exception = assertThrows(ServiceException.class,
                () -> codegenEngine.execute(DbType.MYSQL, table, columns,
                        Collections.singletonList(itemTable), Collections.singletonList(getColumnList("contact"))));
        assertTrue(exception.getMessage().contains("主子表属性名(items)重复"));
    }

    private void testExecute_master(CodegenTemplateTypeEnum templateType, String path) {
        // 准备主表
        CodegenTableDO table = getTable("student")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT.getType())
                .setTemplateType(templateType.getType());
        List<CodegenColumnDO> columns = getColumnList("student");
        // 准备一对多子表
        CodegenTableDO contactTable = getTable("contact")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                .setFrontType(CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT.getType())
                .setSubJoinColumnId(100L).setSubJoinMany(true);
        List<CodegenColumnDO> contactColumns = getColumnList("contact");
        // 准备一对一子表
        CodegenTableDO teacherTable = getTable("teacher")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                .setFrontType(CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT.getType())
                .setSubJoinColumnId(200L).setSubJoinMany(false);
        List<CodegenColumnDO> teacherColumns = getColumnList("teacher");

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns,
                Arrays.asList(contactTable, teacherTable), Arrays.asList(contactColumns, teacherColumns));
        // 断言
        assertResult(result, path);
        if (templateType != CodegenTemplateTypeEnum.MASTER_ERP) {
            // 断言：非 ERP 模式，子表在主表表单中编辑
            String api = result.get("yudao-ui-admin-uniapp/src/api/infra/demo/index.ts");
            assertTrue(api.contains("studentTeacher?: StudentTeacher // 学生班主任"));
            String form = result.get("yudao-ui-admin-uniapp/src/pages-infra/demo/form/index.vue");
            assertTrue(form.contains("ref<Partial<StudentTeacher> | null>(null)"));
            assertTrue(form.contains("studentTeacher.value = studentTeacherData || null"));
            assertTrue(form.contains(":model-value=\"item.birthday ?? ''\""));
            assertTrue(form.contains("@update:model-value=\"item.birthday = $event === '' ? undefined : $event\""));
            assertFalse(form.contains("Date.now()"));
            assertTrue(form.contains("v-model=\"item.sex\""));
            assertTrue(form.contains("<yd-upload-img v-model=\"item.avatar\""));
            assertTrue(form.contains("<yd-upload-file v-model=\"item.video\""));
            // 单文件上传依赖组件默认的 maxNumber = 1，不传组件不存在的 limit
            assertTrue(form.contains("<yd-upload-file v-model=\"item.video\" directory=\"infra/demo\" />"));
            assertFalse(form.contains(":limit="));
            assertTrue(form.contains("v-model=\"item.description\""));
            assertTrue(form.contains("v-model=\"item.memo\""));
            assertTrue(form.contains("birthday: undefined"));
            assertTrue(form.contains("function validateSubTables()"));
        } else {
            // 断言：ERP 模式，子表有独立的表单页
            String contactForm = result.get(
                    "yudao-ui-admin-uniapp/src/pages-infra/demo/student-contact/form/index.vue");
            assertTrue(contactForm.contains(":model-value=\"formData.birthday ?? ''\""));
            assertTrue(contactForm.contains("@update:model-value=\"formData.birthday = $event === '' ? undefined : $event\""));
            assertFalse(contactForm.contains("Date.now()"));
            assertTrue(contactForm.contains("v-model=\"formData.sex\""));
            assertTrue(contactForm.contains("<yd-upload-img v-model=\"formData.avatar\""));
            assertTrue(contactForm.contains("<yd-upload-file v-model=\"formData.video\""));
            assertTrue(contactForm.contains("<yd-upload-file v-model=\"formData.video\" directory=\"infra/demo\" />"));
            assertFalse(contactForm.contains(":limit="));
            assertTrue(contactForm.contains("v-model=\"formData.description\""));
            assertTrue(contactForm.contains("v-model=\"formData.memo\""));
            assertTrue(contactForm.contains("birthday: undefined"));
            assertTrue(contactForm.contains(":columns=\"getBoolDictOptions"));
        }
    }

}
