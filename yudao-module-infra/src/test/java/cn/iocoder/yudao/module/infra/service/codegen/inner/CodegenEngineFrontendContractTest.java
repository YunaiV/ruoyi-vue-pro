package cn.iocoder.yudao.module.infra.service.codegen.inner;

import cn.hutool.core.util.ReUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenColumnDO;
import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenTableDO;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenFrontTypeEnum;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenTemplateTypeEnum;
import com.baomidou.mybatisplus.annotation.DbType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link CodegenEngine} 的前端组件契约回归测试
 *
 * @author 芋道源码
 */
public class CodegenEngineFrontendContractTest extends CodegenEngineAbstractTest {

    /**
     * API 文件导出的方法和类型
     */
    private static final Pattern API_EXPORT_PATTERN = Pattern.compile(
            "^export (?:const|function|interface) (\\w+)", Pattern.MULTILINE);
    /**
     * 页面对生成的 API 文件的具名导入（含 import type）
     */
    private static final Pattern API_IMPORT_PATTERN = Pattern.compile(
            "^import (?:type )?\\{([^}]*)} from '@/api/infra/demo'", Pattern.MULTILINE);
    /**
     * 未被 Velocity 解析的指令、变量和原样输出标记
     */
    private static final Pattern VELOCITY_RESIDUE_PATTERN = Pattern.compile(
            "#(?:if|elseif|else|end|foreach|set|macro|parse)\\b|#\\{|#\\[\\[|]]#|\\$!?\\{?(?:table|subTable|column|subColumns|"
                    + "columns|simpleClassName|classNameVar|subSimpleClassName|subClassNameVar|subJoinColumn|primaryColumn|"
                    + "treeParentColumn|treeNameColumn|sceneEnum|permissionPrefix|codegenHelper|voType|baseURL)\\b");
    /**
     * 单文件组件顶层的 script、template 块
     */
    private static final Pattern SCRIPT_BLOCK_PATTERN = Pattern.compile("^<script\\b", Pattern.MULTILINE);
    private static final Pattern TEMPLATE_BLOCK_PATTERN = Pattern.compile("^<template>", Pattern.MULTILINE);
    /**
     * Element Plus 组件的小写短横线标签，例如 <el-form>、</el-table-column>
     */
    private static final Pattern ELEMENT_PLUS_KEBAB_TAG_PATTERN = Pattern.compile("</?el-[a-z]");
    /**
     * Vben 页面对生成的 API 文件的具名导入（含 import type）
     */
    private static final Pattern VBEN_API_IMPORT_PATTERN = Pattern.compile(
            "^\\s*import (?:type )?\\{([^}]*)} from '#/api/infra/demo'", Pattern.MULTILINE);
    /**
     * Vben 旧的 API 命名空间类型，例如 InfraStudentApi.Student
     */
    private static final Pattern VBEN_API_NAMESPACE_PATTERN = Pattern.compile("\\b\\w+Api\\.[A-Z]|\\bInfra\\w*Api\\b");

    @ParameterizedTest
    @EnumSource(value = CodegenFrontTypeEnum.class, names = {
            "VUE3_VBEN5_ANTD_SCHEMA", "VUE3_VBEN5_ANTDV_NEXT_SCHEMA", "VUE3_VBEN5_EP_SCHEMA"})
    public void testExecute_dictionaryControls(CodegenFrontTypeEnum frontType) {
        // 准备参数：同一字典的多选、单选和数字必填字段
        CodegenTableDO table = getTable("student").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());
        List<CodegenColumnDO> columns = getColumnList("student");
        columns.add(new CodegenColumnDO().setJavaField("tags").setJavaType("String")
                .setColumnComment("标签").setDictType("system_user_sex").setHtmlType("checkbox")
                .setCreateOperation(true).setUpdateOperation(true).setNullable(false).setPrimaryKey(false));
        columns.add(new CodegenColumnDO().setJavaField("status").setJavaType("Integer")
                .setColumnComment("状态").setDictType("system_user_sex").setHtmlType("radio")
                .setCreateOperation(true).setUpdateOperation(true).setNullable(false).setPrimaryKey(false));
        columns.add(new CodegenColumnDO().setJavaField("amount").setJavaType("Integer")
                .setColumnComment("金额").setHtmlType("inputNumber").setDictType("")
                .setCreateOperation(true).setUpdateOperation(true).setNullable(false).setPrimaryKey(false));

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        // 调试用：导出真实生成结果，供前端组件验证
        String outputPath = System.getProperty("codegen.contractOutput");
        if (outputPath != null) {
            writeResult(result, outputPath + "/" + frontType.name());
        }
        // 断言：组选项不能变成 boolean Checkbox，必填数字不能被 Zod 推导为 null
        String data = findFile(result, "/data.ts");
        assertTrue(data.contains("component: 'CheckboxGroup'"));
        assertFalse(data.contains("component: 'Checkbox',"));
        assertTrue(data.contains("rules: 'required'"));
        assertFalse(data.contains("z.number("));
        if (frontType == CodegenFrontTypeEnum.VUE3_VBEN5_EP_SCHEMA) {
            assertTrue(data.contains("isButton: true"));
            assertFalse(data.contains("buttonStyle:"));
            assertFalse(data.contains("optionType:"));
            assertFalse(data.contains("allowClear:"));
        } else {
            assertTrue(data.contains("optionType: 'button'"));
            assertFalse(data.contains("clearable:"));
        }
    }

    @Test
    public void testExecute_eleTreeParentSelectable() {
        // 准备参数
        CodegenTableDO table = getTable("category").setFrontType(CodegenFrontTypeEnum.VUE3_VBEN5_EP_SCHEMA.getType())
                .setTemplateType(CodegenTemplateTypeEnum.TREE.getType());

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, getColumnList("category"), null, null);
        // 断言：父节点可作为上级，使用 Element Plus 属性
        String data = findFile(result, "/data.ts");
        assertTrue(data.contains("defaultExpandAll: true"));
        assertTrue(data.contains("checkStrictly: true"));
        assertFalse(data.contains("treeDefaultExpandAll"));
    }

    @ParameterizedTest
    @EnumSource(value = CodegenFrontTypeEnum.class, names = {
            "VUE3_VBEN5_ANTD_SCHEMA", "VUE3_VBEN5_ANTD_GENERAL",
            "VUE3_VBEN5_ANTDV_NEXT_SCHEMA", "VUE3_VBEN5_ANTDV_NEXT_GENERAL",
            "VUE3_VBEN5_EP_SCHEMA", "VUE3_VBEN5_EP_GENERAL"})
    public void testExecute_vbenImportForm(CodegenFrontTypeEnum frontType) {
        // 准备参数
        codegenProperties.setImportEnable(true);
        codegenEngine.initGlobalBindingMap();
        CodegenTableDO table = getTable("student").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"), null, null);
        // 断言：导入弹窗复用应用的 ExcelImportForm，选择文件、移除和模板下载交给公共组件
        String form = findFile(result, "/modules/import-form.vue");
        assertTrue(form.startsWith("<!-- 学生导入表单 -->\n<script lang=\"ts\" setup>\n"));
        assertTrue(form.contains("import type { InfraStudentImportRespVO } from '#/api/infra/demo';"));
        assertTrue(form.contains("import { importStudent, importStudentTemplate } from '#/api/infra/demo';"));
        assertTrue(form.contains("import { ExcelImportForm } from '#/components/excel-import-form';"));
        assertTrue(form.contains(":import-api=\"importStudent\""));
        assertTrue(form.contains(":template-api=\"importStudentTemplate\""));
        assertTrue(form.contains("template-file-name=\"学生导入模板.xls\""));
        assertTrue(form.contains("@success=\"emit('success')\""));
        // 断言：结果文案写在生成页面，按后端 ImportRespVO 的 successCount、failureCount、failureRows 拼接
        assertTrue(form.contains("function formatResult(result: InfraStudentImportRespVO) {"));
        assertTrue(form.contains("Object.entries(result.failureRows)"));
        assertTrue(form.contains("${result.successCount}") && form.contains("${result.failureCount}"));
        // 断言：后端导入接口不支持覆盖更新，不显示「是否覆盖」；不再自行渲染上传组件或使用其它模块的结果结构
        for (String legacy : new String[]{"update-support-text", "useVbenModal", "<Upload", "<ElUpload", "FormData",
                "useImportFormSchema", "createNames", "formatExcelImportSummary", "response?.data"}) {
            assertFalse(form.contains(legacy), "导入表单不再使用：" + legacy);
        }
        // 断言：API 的导入结果类型声明在方法前，导入以 upload 提交文件
        String api = findFile(result, "yudao-ui-admin-vben/src/api/infra/demo/index.ts");
        int typeIndex = api.indexOf("/** 学生导入 Response VO */\nexport interface InfraStudentImportRespVO {\n"
                + "  successCount: number; // 导入成功的数量\n  failureCount: number; // 导入失败的数量\n"
                + "  failureRows: Record<number, string>; // 导入失败的数据集合，key 为行号，value 为失败原因\n}");
        assertTrue(typeIndex > 0);
        assertTrue(typeIndex < api.indexOf("export function "), "请求、响应类型放在方法前");
        assertTrue(api.contains("export function importStudentTemplate() {\n"
                + "  return requestClient.download('/infra/student/get-import-template');\n}"));
        assertTrue(api.contains("export function importStudent(file: File) {\n"
                + "  return requestClient.upload<InfraStudentImportRespVO>('/infra/student/import', {\n    file,\n  });\n}"));
        assertFalse(api.contains("FormData"));
        // 断言：schema 的 data.ts 不再生成导入表单的 schema
        if (frontType.name().endsWith("_SCHEMA")) {
            assertFalse(findFile(result, "yudao-ui-admin-vben/src/views/infra/demo/data.ts").contains("Import"));
        }
        // 断言：列表页的导入入口
        String index = findFile(result, "yudao-ui-admin-vben/src/views/infra/demo/index.vue");
        assertTrue(index.contains("import StudentImport from './modules/import-form.vue';"));
        assertTrue(index.contains("connectedComponent: StudentImport,"));
        assertTrue(index.contains("<ImportFormModal @success=\"handleRefresh\" />"));
        assertTrue(index.contains("'infra:student:import'"));
    }

    @Test
    public void testExecute_vbenImportFormSameAcrossApps() {
        // 准备参数
        codegenProperties.setImportEnable(true);
        codegenEngine.initGlobalBindingMap();

        // 调用：三个应用的 schema、general 共用一份导入模板，产物逐字一致
        Set<String> forms = new HashSet<>();
        for (CodegenFrontTypeEnum frontType : new CodegenFrontTypeEnum[]{
                CodegenFrontTypeEnum.VUE3_VBEN5_ANTD_SCHEMA, CodegenFrontTypeEnum.VUE3_VBEN5_ANTD_GENERAL,
                CodegenFrontTypeEnum.VUE3_VBEN5_ANTDV_NEXT_SCHEMA, CodegenFrontTypeEnum.VUE3_VBEN5_ANTDV_NEXT_GENERAL,
                CodegenFrontTypeEnum.VUE3_VBEN5_EP_SCHEMA, CodegenFrontTypeEnum.VUE3_VBEN5_EP_GENERAL}) {
            CodegenTableDO table = getTable("student").setFrontType(frontType.getType())
                    .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());
            forms.add(findFile(codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"), null, null),
                    "/modules/import-form.vue"));
        }
        // 断言
        assertEquals(1, forms.size());
    }

    @ParameterizedTest
    @EnumSource(value = CodegenFrontTypeEnum.class, names = {
            "VUE3_VBEN5_ANTD_SCHEMA", "VUE3_VBEN5_ANTD_GENERAL",
            "VUE3_VBEN5_ANTDV_NEXT_SCHEMA", "VUE3_VBEN5_ANTDV_NEXT_GENERAL",
            "VUE3_VBEN5_EP_SCHEMA", "VUE3_VBEN5_EP_GENERAL"})
    public void testExecute_masterChildEditing(CodegenFrontTypeEnum frontType) {
        // 准备参数：一对多联系人和一对一班主任
        CodegenTableDO table = getTable("student").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.MASTER_NORMAL.getType());
        CodegenTableDO contact = getTable("contact").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(100L).setSubJoinMany(true);
        CodegenTableDO teacher = getTable("teacher").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(200L).setSubJoinMany(false);

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"),
                Arrays.asList(contact, teacher), Arrays.asList(getColumnList("contact"), getColumnList("teacher")));
        // 断言：新增和删除以当前表格为准，不重复追加，新增临时编号不提交
        String form = findFile(result, "/student-contact-form.vue");
        assertTrue(form.contains("getTableData()"));
        assertTrue(form.contains("inserted.has(row) ? { ...row, id: undefined } : { ...row }"));
        assertFalse(form.contains("getRemoveRecords()"));
        assertFalse(form.contains(".concat(insertRecords"));
        assertFalse(form.contains("$dictType"));
        assertTrue(form.contains("getStudentContactListByStudentId"));
        if (frontType.name().endsWith("SCHEMA")) {
            assertTrue(form.contains("<template #actions="));
        }
        result.forEach((path, content) -> {
            if (path.endsWith(".vue") || path.endsWith("data.ts")) {
                assertFalse(content.contains("#/api/infra/student"), path + "：API 导入必须匹配生成目录");
                assertFalse(VBEN_API_NAMESPACE_PATTERN.matcher(content).find(), path + "：子表类型应具名导入，不使用命名空间");
            }
        });
        if (frontType == CodegenFrontTypeEnum.VUE3_VBEN5_ANTDV_NEXT_GENERAL) {
            assertTrue(form.matches("(?s).*import\\s*\\{[^}]*\\bmessage\\b[^}]*}\\s*from 'antdv-next'.*"),
                    "子表校验提示必须导入实际的消息组件");
        }
        if (frontType == CodegenFrontTypeEnum.VUE3_VBEN5_EP_GENERAL) {
            assertTrue(form.contains(":icon=\"Plus\""));
            assertFalse(form.contains("h(Plus)"), "图标使用导入的组件，避免未绑定的 h");
        }
        assertTrue(form.contains("function validate(): boolean"));
        assertTrue(form.contains("=== undefined"));
        // 断言：子表由父表单在同一加载边界内调用 load，不再各自监听关联编号
        assertTrue(form.contains("async function load(studentId: number) {"));
        assertFalse(form.contains("watch("));
        String parentForm = findFile(result, "/modules/form.vue");
        assertTrue(parentForm.contains("await nextTick();\n      const [detail] = await Promise.all(["));
        assertTrue(parentForm.contains("studentContactFormRef.value!.load(data.id),\n"
                + "        studentTeacherFormRef.value!.load(data.id),"));
        String teacherForm = findFile(result, "/student-teacher-form.vue");
        // 断言：一对一子表查不到时保留空表单，不把 null 写进表单数据
        assertTrue(Pattern.compile("if \\(!data\\) \\{\\s+return;\\s+}").matcher(teacherForm).find());
        assertFalse(parentForm.contains("TODO 列表值校验"));
        // 断言：父表单等待各子表校验，一对多按 boolean、一对一按 Promise<boolean> 或 reject 拦截并切到对应页签
        if (frontType.name().endsWith("SCHEMA")) {
            assertTrue(parentForm.contains("if (!(await studentContactFormRef.value?.validate())) {"));
            assertTrue(parentForm.contains("if (!(await studentTeacherFormRef.value?.validate())) {"));
            return;
        }
        assertFalse(parentForm.contains("?.validate()"), "general 父表单不能在子表实例为空时跳过校验");
        assertFalse(teacherForm.contains("?.validate()"), "一对一子表不能在实例为空时跳过校验");
        if (frontType == CodegenFrontTypeEnum.VUE3_VBEN5_EP_GENERAL) {
            assertTrue(parentForm.contains("if (!(await studentContactFormRef.value!.validate())) {\n"
                    + "      subTabsName.value = 'studentContact';\n      return;"));
            assertTrue(parentForm.contains("if (!(await studentTeacherFormRef.value!.validate())) {\n"
                    + "      subTabsName.value = 'studentTeacher';\n      return;"));
            assertTrue(teacherForm.contains("function validate(): Promise<boolean> {\n"
                    + "  return formRef.value!.validate(() => undefined);"));
        } else {
            assertTrue(parentForm.contains("if (!studentContactFormRef.value!.validate()) {\n"
                    + "      subTabsName.value = 'studentContact';\n      return;"));
            // 一对一子表的字段校验失败时 reject：只有带 errorFields 的校验失败切到对应页签并返回，其它异常原样抛出
            assertTrue(parentForm.contains("await studentTeacherFormRef.value!.validate();\n    } catch (error) {\n"
                    + "      // 非字段校验失败的异常原样抛出\n"
                    + "      if (!(error as undefined | { errorFields?: unknown })?.errorFields) {\n"
                    + "        throw error;\n      }\n"
                    + "      subTabsName.value = 'studentTeacher';\n      return;\n    }"), parentForm);
            assertTrue(teacherForm.contains("return await formRef.value!.validate();"));
        }
        // 断言：一对一子表的 join 字段由后端按主表编号写入，不生成必填规则，新增主表时不会被拦住
        assertFalse(teacherForm.contains("studentId: [{ required: true"), teacherForm);
        assertTrue(teacherForm.contains("name: [{ required: true"), teacherForm);
    }

    @ParameterizedTest
    @EnumSource(value = CodegenFrontTypeEnum.class, names = {
            "VUE3_VBEN5_ANTD_SCHEMA", "VUE3_VBEN5_ANTDV_NEXT_SCHEMA", "VUE3_VBEN5_EP_SCHEMA"})
    public void testExecute_schemaSubEditColumnsFollowEditOperation(CodegenFrontTypeEnum frontType) {
        // 准备参数：子表的简介只能新增、修改，不在列表展示；创建时间只在列表展示（JSON 原有配置）
        CodegenTableDO table = getTable("student").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.MASTER_INNER.getType());
        CodegenTableDO contact = getTable("contact").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(100L).setSubJoinMany(true);
        CodegenTableDO teacher = getTable("teacher").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(200L).setSubJoinMany(false);
        List<CodegenColumnDO> contactColumns = getColumnList("contact");
        List<CodegenColumnDO> teacherColumns = getColumnList("teacher");
        contactColumns.stream().filter(column -> "description".equals(column.getJavaField()))
                .forEach(column -> column.setListOperationResult(false));
        teacherColumns.stream().filter(column -> "description".equals(column.getJavaField()))
                .forEach(column -> column.setListOperationResult(false));

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"),
                Arrays.asList(contact, teacher), Arrays.asList(contactColumns, teacherColumns));
        String data = findFile(result, "/views/infra/demo/data.ts");
        // 断言：一对多的编辑列按新增、修改元数据生成，只读列按列表元数据生成，主键、join 字段不可编辑
        String contactEditColumns = subFunction(data, "useStudentContactGridEditColumns");
        String contactColumnsText = subFunction(data, "useStudentContactGridColumns");
        assertTrue(contactEditColumns.contains("field: 'description',"), contactEditColumns);
        assertFalse(contactColumnsText.contains("field: 'description',"), contactColumnsText);
        assertFalse(contactEditColumns.contains("field: 'createTime',"), contactEditColumns);
        assertTrue(contactColumnsText.contains("field: 'createTime',"), contactColumnsText);
        assertFalse(contactEditColumns.contains("field: 'id',"), contactEditColumns);
        assertFalse(contactEditColumns.contains("field: 'studentId',"), contactEditColumns);
        // 断言：一对多的必填校验与编辑列条件一致，覆盖列表不展示的编辑列，不校验 join 字段
        String contactForm = findFile(result, "/modules/student-contact-form.vue");
        assertTrue(contactForm.contains("row.description === undefined"), contactForm);
        assertFalse(contactForm.contains("row.studentId === undefined"), contactForm);
        // 断言：一对一的表单字段与必填规则按新增、修改元数据生成，不受列表配置影响
        String teacherFormSchema = subFunction(data, "useStudentTeacherFormSchema");
        assertTrue(ReUtil.contains("fieldName: 'description',\\s*label: '[^']*',\\s*rules: 'required',",
                teacherFormSchema), teacherFormSchema);
        assertFalse(teacherFormSchema.contains("fieldName: 'studentId',"), teacherFormSchema);
        assertFalse(teacherFormSchema.contains("fieldName: 'createTime',"), teacherFormSchema);
        assertFalse(subFunction(data, "useStudentTeacherGridColumns").contains("field: 'description',"));
    }

    @ParameterizedTest
    @CsvSource({
            "VUE3_VBEN5_ANTD_GENERAL, MASTER_NORMAL", "VUE3_VBEN5_ANTD_GENERAL, MASTER_INNER", "VUE3_VBEN5_ANTD_GENERAL, MASTER_ERP",
            "VUE3_VBEN5_ANTDV_NEXT_GENERAL, MASTER_NORMAL", "VUE3_VBEN5_ANTDV_NEXT_GENERAL, MASTER_INNER", "VUE3_VBEN5_ANTDV_NEXT_GENERAL, MASTER_ERP",
            "VUE3_VBEN5_EP_GENERAL, MASTER_NORMAL", "VUE3_VBEN5_EP_GENERAL, MASTER_INNER", "VUE3_VBEN5_EP_GENERAL, MASTER_ERP"})
    public void testExecute_vben5GeneralSubJoinColumnInputHidden(CodegenFrontTypeEnum frontType,
                                                                 CodegenTemplateTypeEnum templateType) {
        // 准备参数：关联字段按真实建表默认值，可新增、修改、非空，表单类型为 input
        CodegenTableDO table = getTable("student").setFrontType(frontType.getType())
                .setTemplateType(templateType.getType());
        CodegenTableDO contact = getTable("contact").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(100L).setSubJoinMany(true);
        CodegenTableDO teacher = getTable("teacher").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(200L).setSubJoinMany(false);
        List<CodegenColumnDO> contactColumns = getColumnList("contact");
        List<CodegenColumnDO> teacherColumns = getColumnList("teacher");
        contactColumns.stream().filter(column -> Long.valueOf(100L).equals(column.getId()))
                .forEach(column -> column.setHtmlType("input"));
        teacherColumns.stream().filter(column -> Long.valueOf(200L).equals(column.getId()))
                .forEach(column -> column.setHtmlType("input"));

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"),
                Arrays.asList(contact, teacher), Arrays.asList(contactColumns, teacherColumns));
        // 断言：子表单不渲染关联字段，也不给它写必填规则，其它非空字段仍必填
        for (String suffix : new String[]{"/modules/student-contact-form.vue", "/modules/student-teacher-form.vue"}) {
            String form = findFile(result, suffix);
            assertFalse(form.contains("formData.studentId\""), suffix + "：不应渲染关联字段\n" + form);
            assertFalse(form.contains("row.studentId\""), suffix + "：不应渲染关联字段\n" + form);
            assertFalse(form.contains("label=\"学生编号\"") || form.contains("title=\"学生编号\""),
                    suffix + "：不应渲染关联字段\n" + form);
            assertFalse(form.contains("studentId: [{ required: true"), suffix + "：关联字段不应必填\n" + form);
        }
        String teacherForm = findFile(result, "/modules/student-teacher-form.vue");
        if (templateType == CodegenTemplateTypeEnum.MASTER_ERP) {
            // 断言：ERP 子表单的关联编号由弹窗参数带入表单数据，随保存请求提交
            assertTrue(teacherForm.contains("name: [{ required: true"), teacherForm);
            for (String suffix : new String[]{"/modules/student-contact-form.vue", "/modules/student-teacher-form.vue"}) {
                String form = findFile(result, suffix);
                assertTrue(form.contains("useVbenModal<{ id?: number; studentId: number }>"), suffix + "\n" + form);
                assertTrue(form.contains("studentId: data.studentId"), suffix + "：关联编号应来自弹窗参数\n" + form);
            }
        } else {
            // 断言：一对一子表单保留关联字段的数据，按主表编号加载并原样交给父表单
            assertTrue(teacherForm.contains("name: [{ required: true"), teacherForm);
            assertTrue(teacherForm.contains("studentId: undefined,"), teacherForm);
            assertTrue(teacherForm.contains("async function load(studentId: number) {"), teacherForm);
            assertTrue(teacherForm.contains("formData.value = data;"), teacherForm);
            assertTrue(teacherForm.contains("getValues: () => formData.value"), teacherForm);
        }
    }

    @ParameterizedTest
    @EnumSource(value = CodegenFrontTypeEnum.class, names = {
            "VUE3_VBEN5_ANTD_SCHEMA", "VUE3_VBEN5_ANTD_GENERAL",
            "VUE3_VBEN5_ANTDV_NEXT_SCHEMA", "VUE3_VBEN5_ANTDV_NEXT_GENERAL",
            "VUE3_VBEN5_EP_SCHEMA", "VUE3_VBEN5_EP_GENERAL"})
    public void testExecute_erpDeleteSelected(CodegenFrontTypeEnum frontType) {
        // 准备参数
        CodegenTableDO table = getTable("student").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.MASTER_ERP.getType());
        CodegenTableDO contact = getTable("contact").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(100L).setSubJoinMany(true);

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"),
                Collections.singletonList(contact), Collections.singletonList(getColumnList("contact")));
        // 断言：删除（含批量）当前选中的主表后清空选中，子表不能继续为已删除的主表新增
        String index = findFile(result, "/index.vue");
        assertTrue(index.contains("if (selectStudent.value?.id === row.id) {\n      selectStudent.value = undefined;"));
        assertTrue(index.contains("if (selectStudent.value?.id && checkedIds.value.includes(selectStudent.value.id)) {\n"
                + "      selectStudent.value = undefined;"));
        // 断言：没有主表时，子表清空旧数据；schema 的分页查询仍返回分页结构
        String list = findFile(result, "/student-contact-list.vue");
        if (frontType.name().endsWith("SCHEMA")) {
            assertTrue(Pattern.compile("return \\{\\s+list: \\[],\\s+total: 0,\\s+};").matcher(list).find(), list);
        } else {
            assertTrue(list.contains("list.value = [];\n      total.value = 0;"));
            // 断言：general 的 ERP 子表单不在实例为空时跳过校验，ele 按 validate 回调入口的结果拦截
            String form = findFile(result, "/student-contact-form.vue");
            assertFalse(form.contains("?.validate()"), form);
            assertTrue(form.contains(frontType == CodegenFrontTypeEnum.VUE3_VBEN5_EP_GENERAL
                    ? "const valid = await formRef.value!.validate(() => undefined);\n      if (!valid) {\n        return;\n      }"
                    : "await formRef.value!.validate();"), form);
        }
    }

    @ParameterizedTest
    @EnumSource(value = CodegenTemplateTypeEnum.class, names = { "MASTER_ERP", "MASTER_INNER" })
    public void testExecute_eleChildListImports(CodegenTemplateTypeEnum templateType) {
        // 准备参数
        CodegenFrontTypeEnum frontType = CodegenFrontTypeEnum.VUE3_VBEN5_EP_GENERAL;
        CodegenTableDO table = getTable("student").setFrontType(frontType.getType())
                .setTemplateType(templateType.getType());
        CodegenTableDO contact = getTable("contact").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(100L).setSubJoinMany(true);

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"),
                Collections.singletonList(contact), Collections.singletonList(getColumnList("contact")));
        // 断言：ERP 子表查询携带分页参数和主表编号，按需导入工具
        String index = findFile(result, "/index.vue");
        assertTrue(index.contains("<VbenVxeTableToolbar"));
        assertTrue(index.contains("</VbenVxeTableToolbar>"));
        assertFalse(index.contains("<TableToolbar"));
        String list = findFile(result, "/student-contact-list.vue");
        if (templateType == CodegenTemplateTypeEnum.MASTER_ERP) {
            assertTrue(list.contains("<VbenVxeTableToolbar"));
            assertTrue(list.contains("</VbenVxeTableToolbar>"));
            assertFalse(list.contains("</TableToolbar>"));
            assertTrue(list.contains("getStudentContactPage({"));
            assertTrue(list.contains("...queryParams,"));
            assertTrue(list.contains("studentId: props.studentId"));
            assertFalse(list.contains("cloneDeep"));
        }
        assertTrue(list.contains("formatDateTime(row."));
        assertTrue(list.matches("(?s).*import\\s*\\{[^}]*\\bformatDateTime\\b[^}]*}\\s*from '@vben/utils'.*"));
    }

    @Test
    public void testExecute_vue3ImportForm() {
        // 准备参数
        codegenProperties.setImportEnable(true);
        codegenEngine.initGlobalBindingMap();
        CodegenTableDO table = getTable("student").setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"), null, null);
        // 断言：导入弹窗复用 ExcelImportForm，对外仍暴露 open 和 success
        String form = findFile(result, "yudao-ui-admin-vue3/src/views/infra/demo/modules/import-form.vue");
        assertTrue(form.startsWith("<!-- 学生导入表单 -->\n<script setup lang=\"ts\">\n"));
        assertTrue(form.contains("import type { InfraStudentImportRespVO } from '@/api/infra/demo'"));
        assertTrue(form.contains("import { importStudent, importStudentTemplate } from '@/api/infra/demo'"));
        assertTrue(form.contains("import { ExcelImportForm } from '@/components/excel-import-form'"));
        assertTrue(form.contains("defineOptions({ name: 'StudentImportForm' })"));
        assertTrue(form.contains("const emit = defineEmits<{ success: [] }>()"));
        assertTrue(form.contains("const importFormRef = ref<InstanceType<typeof ExcelImportForm>>()"));
        assertTrue(form.contains("function open() {\n  importFormRef.value?.open()\n}"));
        assertTrue(form.contains("defineExpose({ open })"));
        assertTrue(form.contains(":import-api=\"importStudent\""));
        assertTrue(form.contains(":template-api=\"importStudentTemplate\""));
        assertTrue(form.contains("template-file-name=\"学生导入模板.xls\""));
        // 断言：结果文案写在生成页面，按后端 ImportRespVO 的 successCount、failureCount、failureRows 拼接
        assertTrue(form.contains("function formatResult(result: InfraStudentImportRespVO) {"));
        assertTrue(form.contains("Object.entries(result.failureRows)"));
        assertTrue(form.contains("${result.successCount}") && form.contains("${result.failureCount}"));
        for (String legacy : new String[]{"update-support-text", "<el-upload", "<ElUpload", "FormData", "res.data",
                "createNames", "formatExcelImportSummary"}) {
            assertFalse(form.contains(legacy), "导入表单不再使用：" + legacy);
        }
        // 断言：API 的导入结果类型声明在方法前，导入按 multipart 提交并由请求层取出 data
        String api = findFile(result, "yudao-ui-admin-vue3/src/api/infra/demo/index.ts");
        int typeIndex = api.indexOf("/** 学生导入 Response VO */\nexport interface InfraStudentImportRespVO {\n"
                + "  successCount: number // 导入成功的数量\n  failureCount: number // 导入失败的数量\n"
                + "  failureRows: Record<number, string> // 导入失败的数据集合，key 为行号，value 为失败原因\n}");
        assertTrue(typeIndex > 0);
        assertTrue(typeIndex < api.indexOf("export const "), "请求、响应类型放在方法前");
        assertTrue(api.contains("export const importStudentTemplate = async () => {\n"
                + "  return await request.download<Blob>({ url: `/infra/student/get-import-template` })\n}"));
        assertTrue(api.contains("export const importStudent = async (file: File) => {\n"
                + "  return await request.post<InfraStudentImportRespVO>({\n    url: `/infra/student/import`,\n"
                + "    data: { file },\n    headersType: 'multipart/form-data'\n  })\n}"));
        assertFalse(api.contains("request.upload"));
        // 断言：列表页的导入入口
        String index = findFile(result, "yudao-ui-admin-vue3/src/views/infra/demo/index.vue");
        assertTrue(index.contains("import StudentImportForm from './modules/import-form.vue'"));
        assertTrue(index.contains("const importRef = ref<InstanceType<typeof StudentImportForm>>()"));
        assertTrue(index.contains("<StudentImportForm ref=\"importRef\" @success=\"handleRefresh\" />"));
        assertTrue(index.contains("v-hasPermi=\"['infra:student:import']\""));
        assertFalse(ELEMENT_PLUS_KEBAB_TAG_PATTERN.matcher(index).find(), "导入入口的 Element Plus 标签使用 PascalCase");
    }

    @ParameterizedTest
    @CsvSource({
            "VUE3_ELEMENT_PLUS, ONE", "VUE3_ELEMENT_PLUS, TREE", "VUE3_ELEMENT_PLUS, MASTER_NORMAL",
            "VUE3_ELEMENT_PLUS, MASTER_ERP", "VUE3_ELEMENT_PLUS, MASTER_INNER",
            "VUE3_VBEN5_EP_SCHEMA, ONE", "VUE3_VBEN5_EP_SCHEMA, TREE", "VUE3_VBEN5_EP_SCHEMA, MASTER_NORMAL",
            "VUE3_VBEN5_EP_SCHEMA, MASTER_ERP", "VUE3_VBEN5_EP_SCHEMA, MASTER_INNER",
            "VUE3_VBEN5_EP_GENERAL, ONE", "VUE3_VBEN5_EP_GENERAL, TREE", "VUE3_VBEN5_EP_GENERAL, MASTER_NORMAL",
            "VUE3_VBEN5_EP_GENERAL, MASTER_ERP", "VUE3_VBEN5_EP_GENERAL, MASTER_INNER"})
    public void testExecute_elementPlusPascalCaseTags(CodegenFrontTypeEnum frontType, CodegenTemplateTypeEnum templateType) {
        // 调用
        Map<String, String> result = executeScene(frontType, templateType);
        // 断言：Vue3、Vben5 ele 生成的 Element Plus 组件标签都用 PascalCase，不出现 <el-xxx>、</el-xxx>
        int vueCount = 0;
        for (Map.Entry<String, String> entry : result.entrySet()) {
            if (!entry.getKey().endsWith(".vue")) {
                continue;
            }
            assertFalse(ELEMENT_PLUS_KEBAB_TAG_PATTERN.matcher(entry.getValue()).find(),
                    entry.getKey() + "：Element Plus 组件标签应使用 PascalCase\n" + entry.getValue());
            vueCount++;
        }
        assertTrue(vueCount > 0, "未生成 .vue 文件");
        if (frontType != CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS) {
            return;
        }

        // 断言：Vue3 只改标签名，属性、指令和样式类保持原样
        String index = findFile(result, "yudao-ui-admin-vue3/src/views/infra/demo/index.vue");
        assertTrue(index.contains("<ElForm\n      class=\"-mb-15px\"\n      :model=\"queryParams\""), index);
        assertTrue(index.contains("<ElButton @click=\"handleQuery\"><Icon icon=\"ep:search\" class=\"mr-5px\" /> 搜索</ElButton>"),
                index);
        assertTrue(index.contains("<ElTable\n"), index);
        assertTrue(index.contains("</ElTable>"), index);
        assertTrue(index.contains("v-loading=\"loading\""), index);
        assertTrue(index.contains("<ElTableColumn label=\"操作\" align=\"center\" min-width=\"120px\">"), index);
        String form = findFile(result, "yudao-ui-admin-vue3/src/views/infra/demo/modules/form.vue");
        assertTrue(form.contains("<ElForm\n      ref=\"formRef\""), form);
        assertTrue(form.contains("<ElButton @click=\"submitForm\" type=\"primary\" :disabled=\"formLoading\">确 定</ElButton>"),
                form);
        if (templateType == CodegenTemplateTypeEnum.TREE) {
            assertTrue(index.contains(":default-expand-all=\"isExpandAll\""), index);
            assertTrue(form.contains("<ElTreeSelect\n          v-model=\"formData.parentId\""), form);
        } else if (templateType == CodegenTemplateTypeEnum.MASTER_ERP) {
            assertTrue(index.contains("<ElTabs model-value=\"studentContact\">"), index);
            String contactList = findFile(result, "/student-contact-list.vue");
            assertTrue(contactList.contains("<ElTable\n"), contactList);
            assertTrue(contactList.contains("</ElTable>"), contactList);
        } else if (templateType == CodegenTemplateTypeEnum.MASTER_NORMAL
                || templateType == CodegenTemplateTypeEnum.MASTER_INNER) {
            assertTrue(form.contains("<ElTabs v-model=\"subTabsName\">"), form);
            assertTrue(form.contains("<ElTabPane label=\"学生联系人\" name=\"studentContact\">"), form);
            String contactForm = findFile(result, "/student-contact-form.vue");
            assertTrue(contactForm.contains("<ElTableColumn label=\"序号\" type=\"index\" width=\"100\" />"), contactForm);
            assertTrue(contactForm.contains("class=\"mb-0px!\""), contactForm);
        }
    }

    @ParameterizedTest
    @CsvSource({
            "VUE2_ELEMENT_UI,,", "VUE2_ELEMENT_UI, false, false", "VUE2_ELEMENT_UI, true, false", "VUE2_ELEMENT_UI, false, true", "VUE2_ELEMENT_UI, true, true",
            "VUE3_ELEMENT_PLUS,,", "VUE3_ELEMENT_PLUS, false, false", "VUE3_ELEMENT_PLUS, true, false", "VUE3_ELEMENT_PLUS, false, true", "VUE3_ELEMENT_PLUS, true, true",
            "VUE3_ADMIN_UNIAPP_WOT,,", "VUE3_ADMIN_UNIAPP_WOT, false, false", "VUE3_ADMIN_UNIAPP_WOT, true, false", "VUE3_ADMIN_UNIAPP_WOT, false, true", "VUE3_ADMIN_UNIAPP_WOT, true, true",
            "VUE3_VBEN2_ANTD_SCHEMA,,", "VUE3_VBEN2_ANTD_SCHEMA, false, false", "VUE3_VBEN2_ANTD_SCHEMA, true, false", "VUE3_VBEN2_ANTD_SCHEMA, false, true", "VUE3_VBEN2_ANTD_SCHEMA, true, true",
            "VUE3_VBEN5_ANTD_SCHEMA,,", "VUE3_VBEN5_ANTD_SCHEMA, false, false", "VUE3_VBEN5_ANTD_SCHEMA, true, false", "VUE3_VBEN5_ANTD_SCHEMA, false, true", "VUE3_VBEN5_ANTD_SCHEMA, true, true",
            "VUE3_VBEN5_ANTD_GENERAL,,", "VUE3_VBEN5_ANTD_GENERAL, false, false", "VUE3_VBEN5_ANTD_GENERAL, true, false", "VUE3_VBEN5_ANTD_GENERAL, false, true", "VUE3_VBEN5_ANTD_GENERAL, true, true",
            "VUE3_VBEN5_ANTDV_NEXT_SCHEMA,,", "VUE3_VBEN5_ANTDV_NEXT_SCHEMA, false, false", "VUE3_VBEN5_ANTDV_NEXT_SCHEMA, true, false", "VUE3_VBEN5_ANTDV_NEXT_SCHEMA, false, true", "VUE3_VBEN5_ANTDV_NEXT_SCHEMA, true, true",
            "VUE3_VBEN5_ANTDV_NEXT_GENERAL,,", "VUE3_VBEN5_ANTDV_NEXT_GENERAL, false, false", "VUE3_VBEN5_ANTDV_NEXT_GENERAL, true, false", "VUE3_VBEN5_ANTDV_NEXT_GENERAL, false, true", "VUE3_VBEN5_ANTDV_NEXT_GENERAL, true, true",
            "VUE3_VBEN5_EP_SCHEMA,,", "VUE3_VBEN5_EP_SCHEMA, false, false", "VUE3_VBEN5_EP_SCHEMA, true, false", "VUE3_VBEN5_EP_SCHEMA, false, true", "VUE3_VBEN5_EP_SCHEMA, true, true",
            "VUE3_VBEN5_EP_GENERAL,,", "VUE3_VBEN5_EP_GENERAL, false, false", "VUE3_VBEN5_EP_GENERAL, true, false", "VUE3_VBEN5_EP_GENERAL, false, true", "VUE3_VBEN5_EP_GENERAL, true, true"})
    public void testExecute_excelEnableToggle(CodegenFrontTypeEnum frontType, Boolean importEnable, Boolean exportEnable) {
        // 准备参数：null 表示配置项缺失或为空值；导入、导出两个开关独立
        codegenProperties.setImportEnable(importEnable).setExportEnable(exportEnable);
        codegenEngine.initGlobalBindingMap();
        boolean importEnabled = Boolean.TRUE.equals(importEnable);
        boolean exportEnabled = Boolean.TRUE.equals(exportEnable);
        CodegenTableDO table = getTable("student").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"), null, null);
        // 断言：后端导入 VO、Controller 接口、Service 方法和菜单按钮权限只随导入开关生成
        String voRoot = "yudao-module-infra/src/main/java/cn/iocoder/yudao/module/infra/controller/admin/demo/vo/";
        assertEquals(importEnabled, result.containsKey(voRoot + "InfraStudentImportExcelVO.java"));
        assertEquals(importEnabled, result.containsKey(voRoot + "InfraStudentImportRespVO.java"));
        String controller = findFile(result, "/InfraStudentController.java");
        assertEquals(importEnabled, controller.contains("@GetMapping(\"/get-import-template\")"));
        assertEquals(importEnabled, controller.contains("@PostMapping(\"/import\")"));
        assertEquals(importEnabled, controller.contains("MultipartFile"));
        assertEquals(importEnabled, controller.contains("@PreAuthorize(\"@ss.hasPermission('infra:student:import')\")"));
        assertEquals(importEnabled, findFile(result, "/InfraStudentService.java").contains("importStudentList("));
        String serviceImpl = findFile(result, "/InfraStudentServiceImpl.java");
        assertEquals(importEnabled, serviceImpl.contains("importStudentList("));
        assertEquals(importEnabled, serviceImpl.contains("AtomicInteger"));
        result.forEach((path, content) -> {
            if (path.startsWith("yudao-module-infra/") && !path.endsWith("Controller.java")
                    && !path.endsWith("Service.java") && !path.endsWith("ServiceImpl.java")
                    && !path.contains("/vo/InfraStudentImport")) {
                assertFalse(content.contains("ImportRespVO") || content.contains("ImportExcelVO"),
                        path + "：其它后端文件不引用导入 VO");
            }
        });
        // 断言：后端导出接口、导出专用 import 和 VO 的 Excel 注解只随导出开关生成
        assertEquals(exportEnabled, controller.contains("@GetMapping(\"/export-excel\")"));
        assertEquals(exportEnabled, controller.contains("@PreAuthorize(\"@ss.hasPermission('infra:student:export')\")"));
        assertEquals(exportEnabled, controller.contains("@ApiAccessLog(operateType = EXPORT)"));
        assertEquals(exportEnabled, controller.contains("import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;"));
        assertEquals(exportEnabled, controller.contains("OperateTypeEnum"));
        assertEquals(exportEnabled, controller.contains("import cn.iocoder.yudao.framework.common.pojo.PageParam;"));
        // 断言：导入、导出共用的 import 在任一开关开启时保留，且必须被实际引用
        boolean excelEnabled = importEnabled || exportEnabled;
        assertEquals(excelEnabled, controller.contains("import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;"));
        assertEquals(excelEnabled, controller.contains(".servlet.http.*;"));
        assertEquals(excelEnabled, controller.contains("import java.io.IOException;"));
        assertEquals(excelEnabled, controller.contains("HttpServletResponse response"));
        assertFalse(controller.contains("\n\n\n"), "开关组合不留连续空行");
        String respVO = findFile(result, "/InfraStudentRespVO.java");
        assertEquals(exportEnabled, respVO.contains("@ExcelIgnoreUnannotated"));
        assertEquals(exportEnabled, respVO.contains("@ExcelProperty("));
        assertEquals(exportEnabled, respVO.contains("import org.apache.fesod"));
        assertEquals(exportEnabled, respVO.contains("DictFormat"));
        // 断言：菜单按钮权限按开关追加，查询、创建、更新、删除不受影响
        String sql = findFile(result, "sql/sql.sql");
        assertEquals(importEnabled, sql.contains("'infra:student:import'"));
        assertEquals(exportEnabled, sql.contains("'infra:student:export'"));
        assertEquals(exportEnabled, sql.contains("'学生导出'"));
        assertTrue(sql.contains("'infra:student:query'") && sql.contains("'infra:student:delete'"));

        // 断言：前端导入弹窗、API、导入按钮和权限只在开启导入时生成，关闭或缺省时不留残余
        boolean vue3 = frontType == CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS;
        boolean vben5 = frontType.name().startsWith("VUE3_VBEN5_");
        boolean uniapp = frontType == CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT;
        assertEquals(importEnabled && vue3, result.keySet().stream().anyMatch(path -> path.startsWith("yudao-ui-admin-vue3/")
                && path.endsWith("/modules/import-form.vue")));
        assertEquals(importEnabled && vben5, result.keySet().stream().anyMatch(path -> !path.startsWith("yudao-ui-admin-vue3/")
                && path.endsWith("/modules/import-form.vue")));
        boolean frontImport = false;
        boolean frontExport = false;
        for (Map.Entry<String, String> entry : result.entrySet()) {
            String path = entry.getKey();
            String content = entry.getValue();
            if (path.startsWith("yudao-module-infra/") || path.startsWith("sql/")) {
                continue;
            }
            boolean importResidue = content.contains("importStudent") || content.contains("infra:student:import")
                    || content.contains("ImportForm") || content.contains("import-form") || content.contains("/import'")
                    || content.contains("/import`") || content.contains("ImportRespVO");
            if (!importEnabled) {
                assertFalse(importResidue, path + "：关闭导入时不应生成导入相关代码");
            }
            frontImport |= importResidue;
            // 前端导出 API、按钮、函数、状态及只供导出使用的 import；Vue2 下载导入模板也用 $download.excel，按文件名排除
            boolean exportResidue = content.contains("exportStudent") || content.contains("export-excel")
                    || content.contains("infra:student:export") || content.contains("handleExport")
                    || content.contains("exportLoading") || content.contains("downloadFileFromBlobPart")
                    || ReUtil.contains("download\\.excel\\([^)]*(?<!导入模板)\\.xls'\\)", content)
                    || ReUtil.contains("import \\{[^}]*\\bdownload\\b[^}]*} from '@vben/utils'", content)
                    || content.contains("@/utils/download'") || ReUtil.contains("\\bDownload\\b", content);
            if (!exportEnabled) {
                assertFalse(exportResidue, path + "：关闭导出时不应生成导出相关代码");
            }
            frontExport |= exportResidue;
        }
        // UniApp 管理端没有导入、导出功能，开关只影响后端和菜单
        assertEquals(importEnabled && !uniapp, frontImport);
        assertEquals(exportEnabled && !uniapp, frontExport);
        // 断言：Vben5 的 schema、general 列表页导出都用 @vben/utils 的 download.excel
        if (vben5) {
            String index = findFile(result, "/views/infra/demo/index.vue");
            assertEquals(exportEnabled, index.contains("download.excel(data, '学生.xls');"));
            assertEquals(exportEnabled, ReUtil.contains("import \\{[^}]*\\bdownload\\b[^}]*} from '@vben/utils'", index));
            assertFalse(index.contains("downloadFileFromBlobPart"));
        }
    }

    @ParameterizedTest
    @CsvSource({
            "TREE, false", "TREE, true", "MASTER_NORMAL, false", "MASTER_NORMAL, true",
            "MASTER_ERP, false", "MASTER_ERP, true", "MASTER_INNER, false", "MASTER_INNER, true"})
    public void testExecute_exportEnableToggle_templateType(CodegenTemplateTypeEnum templateType, Boolean exportEnable) {
        // 准备参数：只开关导出，导入保持关闭
        codegenProperties.setImportEnable(false).setExportEnable(exportEnable);
        codegenEngine.initGlobalBindingMap();

        // 调用
        Map<String, String> result = executeScene(CodegenFrontTypeEnum.VUE3_VBEN5_ANTD_SCHEMA, templateType);
        boolean tree = templateType == CodegenTemplateTypeEnum.TREE;
        String controller = findFile(result, tree ? "/InfraCategoryController.java" : "/InfraStudentController.java");
        // 断言：导出接口、导出专用 import 随开关生成；ERP 子表分页仍需要 PageParam
        assertEquals(exportEnable, controller.contains("/export-excel"));
        assertEquals(exportEnable, controller.contains("ApiAccessLog"));
        assertEquals(exportEnable, controller.contains("ExcelUtils"));
        assertEquals(exportEnable || templateType == CodegenTemplateTypeEnum.MASTER_ERP,
                controller.contains("import cn.iocoder.yudao.framework.common.pojo.PageParam;"));
        // 断言：关闭导出不新增连续空行（树表的历史模板在删除接口后本就有一处，开启导出时同样存在）
        codegenProperties.setExportEnable(true);
        codegenEngine.initGlobalBindingMap();
        String exportController = findFile(executeScene(CodegenFrontTypeEnum.VUE3_VBEN5_ANTD_SCHEMA, templateType),
                tree ? "/InfraCategoryController.java" : "/InfraStudentController.java");
        assertEquals(StrUtil.count(exportController, "\n\n\n"), StrUtil.count(controller, "\n\n\n"), controller);
        assertEquals(exportEnable, findFile(result, "sql/sql.sql").contains(tree ? "'infra:category:export'" : "'infra:student:export'"));
        String index = findFile(result, "/views/infra/demo/index.vue");
        assertEquals(exportEnable, index.contains("handleExport"));
        assertEquals(exportEnable, index.contains("download.excel(data, "));
        assertFalse(index.contains("downloadFileFromBlobPart"));
    }

    @ParameterizedTest
    @CsvSource({
            "VUE3_VBEN5_ANTD_SCHEMA, MASTER_NORMAL", "VUE3_VBEN5_ANTD_SCHEMA, MASTER_ERP", "VUE3_VBEN5_ANTD_SCHEMA, MASTER_INNER",
            "VUE3_VBEN5_ANTD_GENERAL, MASTER_NORMAL", "VUE3_VBEN5_ANTD_GENERAL, MASTER_ERP", "VUE3_VBEN5_ANTD_GENERAL, MASTER_INNER",
            "VUE3_VBEN5_ANTDV_NEXT_SCHEMA, MASTER_NORMAL", "VUE3_VBEN5_ANTDV_NEXT_SCHEMA, MASTER_ERP", "VUE3_VBEN5_ANTDV_NEXT_SCHEMA, MASTER_INNER",
            "VUE3_VBEN5_ANTDV_NEXT_GENERAL, MASTER_NORMAL", "VUE3_VBEN5_ANTDV_NEXT_GENERAL, MASTER_ERP", "VUE3_VBEN5_ANTDV_NEXT_GENERAL, MASTER_INNER",
            "VUE3_VBEN5_EP_SCHEMA, MASTER_NORMAL", "VUE3_VBEN5_EP_SCHEMA, MASTER_ERP", "VUE3_VBEN5_EP_SCHEMA, MASTER_INNER",
            "VUE3_VBEN5_EP_GENERAL, MASTER_NORMAL", "VUE3_VBEN5_EP_GENERAL, MASTER_ERP", "VUE3_VBEN5_EP_GENERAL, MASTER_INNER"})
    public void testExecute_vben5StringSubJoinColumn(CodegenFrontTypeEnum frontType, CodegenTemplateTypeEnum templateType) {
        // 准备参数：一对多、一对一子表的关联字段都为字符串
        CodegenTableDO table = getTable("student").setFrontType(frontType.getType())
                .setTemplateType(templateType.getType());
        CodegenTableDO contact = getTable("contact").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(100L).setSubJoinMany(true);
        CodegenTableDO teacher = getTable("teacher").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(200L).setSubJoinMany(false);
        List<CodegenColumnDO> contactColumns = getColumnList("contact");
        List<CodegenColumnDO> teacherColumns = getColumnList("teacher");
        contactColumns.stream().filter(column -> Long.valueOf(100L).equals(column.getId()))
                .forEach(column -> column.setJavaType("String"));
        teacherColumns.stream().filter(column -> Long.valueOf(200L).equals(column.getId()))
                .forEach(column -> column.setJavaType("String"));

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"),
                Arrays.asList(contact, teacher), Arrays.asList(contactColumns, teacherColumns));
        // 断言：前端关联编号的类型取自子表关联字段，不再写死 number
        result.forEach((path, content) -> {
            if (path.startsWith("yudao-ui-admin-vben/")) {
                assertFalse(ReUtil.contains("studentId\\??: number", content), path + "：关联字段不应写死 number");
            }
        });
        String api = findFile(result, "/api/infra/demo/index.ts");
        if (templateType == CodegenTemplateTypeEnum.MASTER_ERP) {
            assertTrue(api.contains("getStudentContactPage(params: PageParam & { studentId?: string })"));
            assertTrue(api.contains("getStudentTeacherPage(params: PageParam & { studentId?: string })"));
            assertTrue(findFile(result, "/modules/student-contact-list.vue").contains("studentId?: string //"));
            assertTrue(findFile(result, "/modules/student-contact-form.vue")
                    .contains("useVbenModal<{ id?: number; studentId: string }>"));
        } else {
            assertTrue(api.contains("getStudentContactListByStudentId(studentId: string)"));
            assertTrue(api.contains("getStudentTeacherByStudentId(studentId: string)"));
            assertTrue(findFile(result, "/modules/student-contact-form.vue").contains("async function load(studentId: string) {"));
            assertTrue(findFile(result, "/modules/student-teacher-form.vue").contains("async function load(studentId: string) {"));
        }
        if (templateType == CodegenTemplateTypeEnum.MASTER_INNER) {
            assertTrue(findFile(result, "/modules/student-contact-list.vue").contains("studentId?: string //"));
        }
    }

    @Test
    public void testExecute_vben2DateRangeFormat() {
        // 准备参数
        CodegenTableDO table = getTable("student").setFrontType(CodegenFrontTypeEnum.VUE3_VBEN2_ANTD_SCHEMA.getType())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"), null, null);
        // 断言：查询区间提交后端需要的时间字符串
        String data = findFile(result, ".data.ts");
        assertTrue(data.contains("valueFormat: 'YYYY-MM-DD HH:mm:ss'"));
        assertTrue(data.contains("allowClear: true"));
    }

    @Test
    public void testExecute_uniappPaginationContract() {
        // 准备参数
        CodegenTableDO table = getTable("student").setFrontType(CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT.getType())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"), null, null);
        // 断言：移动端已有分页/失败恢复契约保持有效，避免机械套用 PC 组件写法
        String api = findFile(result, "/index.ts");
        assertTrue(api.contains("export interface InfraStudentPageReqVO extends PageParam {"));
        assertTrue(api.contains("params: InfraStudentPageReqVO"));
        String list = result.entrySet().stream()
                .filter(entry -> entry.getKey().endsWith("/index.vue") && entry.getValue().contains("<z-paging"))
                .findFirst().orElseThrow().getValue();
        assertTrue(list.contains("completeByTotal(data.list, data.total)"));
        assertTrue(list.contains("complete(false)"));
        assertTrue(list.contains("uni.$off("));
    }

    @ParameterizedTest
    @CsvSource({
            "VUE3_ELEMENT_PLUS, ONE", "VUE3_ELEMENT_PLUS, TREE", "VUE3_ELEMENT_PLUS, MASTER_NORMAL",
            "VUE3_ELEMENT_PLUS, MASTER_ERP", "VUE3_ELEMENT_PLUS, MASTER_INNER",
            "VUE3_ADMIN_UNIAPP_WOT, ONE", "VUE3_ADMIN_UNIAPP_WOT, TREE", "VUE3_ADMIN_UNIAPP_WOT, MASTER_NORMAL",
            "VUE3_ADMIN_UNIAPP_WOT, MASTER_ERP", "VUE3_ADMIN_UNIAPP_WOT, MASTER_INNER"})
    public void testExecute_apiContract(CodegenFrontTypeEnum frontType, CodegenTemplateTypeEnum templateType) {
        // 调用
        Map<String, String> result = executeScene(frontType, templateType);
        boolean tree = templateType == CodegenTemplateTypeEnum.TREE;
        String name = tree ? "分类" : "学生";
        String voPrefix = tree ? "InfraCategory" : "InfraStudent";
        String api = findFile(result, "/api/infra/demo/index.ts");
        // 断言：API 具名导出，请求、响应类型沿用后端 VO 名
        assertFalse(api.matches("(?s).*export const \\w+Api = \\{.*"), "API 使用具名导出，不使用对象出口");
        assertTrue(api.contains("export interface " + voPrefix + "SaveReqVO {"));
        assertTrue(api.contains("export interface " + voPrefix + "RespVO {"));
        if (tree) {
            assertTrue(api.contains("export interface InfraCategoryListReqVO {"));
            assertTrue(api.contains("children?: InfraCategoryRespVO[]"));
            assertTrue(api.contains("/** 查询分类列表 */"));
            assertFalse(api.contains("PageReqVO"), "树表没有分页请求");
        } else {
            assertTrue(api.contains("export interface InfraStudentPageReqVO extends PageParam {"));
            assertTrue(api.contains("/** 查询学生分页 */"));
            assertFalse(api.contains("children?:"), "非树表不声明子节点");
        }
        // 断言：接口注释统一为查询、新增、更新、删除，不保留等号横幅
        assertTrue(api.contains("/** 查询" + name + " */"));
        assertTrue(api.contains("/** 新增" + name + " */"));
        assertTrue(api.contains("/** 更新" + name + " */"));
        assertTrue(api.contains("/** 删除" + name + " */"));
        assertFalse(api.contains("===================="));
        for (String word : new String[]{"获得", "获取", "创建", "修改" + name, name + "详情"}) {
            assertFalse(api.contains("/** " + word), "API 注释不再使用：" + word);
        }
        // 断言：单条查询允许查不到，声明 null；列表、分页不受影响
        String className = tree ? "Category" : "Student";
        assertNullableGet(api, frontType, className, voPrefix + "RespVO");
        assertTrue(api.contains(tree ? "get<InfraCategoryRespVO[]>(" : "get<PageResult<InfraStudentRespVO>>("), api);
        // 断言：子表按真实契约区分列表、单条和分页
        if (templateType == CodegenTemplateTypeEnum.MASTER_ERP) {
            assertNullableGet(api, frontType, "StudentContact", "StudentContact");
            assertNullableGet(api, frontType, "StudentTeacher", "StudentTeacher");
            assertTrue(api.contains("/** 查询学生联系人分页 */"));
            assertTrue(api.contains("/** 新增学生联系人 */"));
            assertTrue(api.contains("/** 查询学生联系人 */"));
        } else if (templateType == CodegenTemplateTypeEnum.MASTER_NORMAL
                || templateType == CodegenTemplateTypeEnum.MASTER_INNER) {
            assertTrue(api.contains("/** 查询学生联系人列表 */"));
            assertTrue(api.contains("/** 查询学生班主任 */"));
            assertTrue(api.contains("StudentTeacher | null>"), "一对一子表允许查不到");
            assertTrue(api.contains("studentContacts?: StudentContact[]"));
        }

        // 断言：前端文件没有残留的 Velocity 片段，导入的 API 符号都实际导出
        Set<String> exports = new HashSet<>();
        Matcher exportMatcher = API_EXPORT_PATTERN.matcher(api);
        while (exportMatcher.find()) {
            exports.add(exportMatcher.group(1));
        }
        String frontRoot = frontType == CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS
                ? "yudao-ui-admin-vue3/" : "yudao-ui-admin-uniapp/";
        int importCount = 0;
        for (Map.Entry<String, String> entry : result.entrySet()) {
            String path = entry.getKey();
            String content = entry.getValue();
            if (!path.startsWith(frontRoot)) {
                continue;
            }
            assertFalse(VELOCITY_RESIDUE_PATTERN.matcher(content).find(), path + "：残留 Velocity 片段");
            Matcher importMatcher = API_IMPORT_PATTERN.matcher(content);
            while (importMatcher.find()) {
                for (String symbol : importMatcher.group(1).split(",")) {
                    symbol = symbol.trim();
                    if (symbol.isEmpty()) {
                        continue;
                    }
                    assertTrue(exports.contains(symbol), path + "：导入了 API 未导出的 " + symbol);
                    importCount++;
                }
            }
            if (path.endsWith(".vue")) {
                Matcher script = SCRIPT_BLOCK_PATTERN.matcher(content);
                Matcher template = TEMPLATE_BLOCK_PATTERN.matcher(content);
                assertTrue(script.find(), path + "：缺少 script");
                assertTrue(!template.find() || script.start() < template.start(), path + "：script 应在 template 之前");
            }
        }
        assertTrue(importCount > 0, "未匹配到 API 导入");

        // 断言：入口页第一行是整体用途说明
        String index = frontType == CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS
                ? findFile(result, "yudao-ui-admin-vue3/src/views/infra/demo/index.vue")
                : findFile(result, "yudao-ui-admin-uniapp/src/pages-infra/demo/index.vue");
        assertTrue(index.startsWith("<!-- " + name + (tree ? "树表页" : "列表页") + " -->\n"));
        String form = frontType == CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS
                ? findFile(result, "yudao-ui-admin-vue3/src/views/infra/demo/modules/form.vue")
                : findFile(result, "yudao-ui-admin-uniapp/src/pages-infra/demo/form/index.vue");
        assertTrue(form.startsWith("<!-- " + name + "新增和编辑表单 -->\n"));
        assertTrue(form.contains("const title = computed(() => `${formData.value.id ? '编辑' : '新增'}" + name + "`)"));
        if (frontType == CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT) {
            String detail = findFile(result, "yudao-ui-admin-uniapp/src/pages-infra/demo/detail/index.vue");
            assertTrue(detail.startsWith("<!-- " + name + "详情页 -->\n"));
            // 断言：详情查无记录时，先关闭加载提示，再提示并返回
            boolean masterSubmit = templateType == CodegenTemplateTypeEnum.MASTER_NORMAL
                    || templateType == CodegenTemplateTypeEnum.MASTER_INNER;
            assertTrue(detail.contains(masterSubmit ? "    detailData.value = data ?? undefined\n"
                    : "    detailData.value = (await get" + className + "(id)) ?? undefined\n"), detail);
            assertTrue(detail.contains("  } finally {\n    toast.close()\n  }\n"
                    + "  // 等加载提示关闭后，再提示记录不存在并返回\n"
                    + "  if (!detailData.value) {\n    toast.warning('记录不存在或已删除')\n"
                    + "    delay(handleBack)\n  }\n}\n"), detail);
            assertTrue(detail.contains("import { delay, navigateBackPlus } from '@/utils'\n"), detail);
            assertEquals(1, StrUtil.count(detail, "toast.warning('记录不存在或已删除')"), detail);
            assertFalse(detail.contains("uni.showToast"), detail);
        }
    }

    @ParameterizedTest
    @CsvSource({
            "VUE3_VBEN5_ANTD_SCHEMA, ONE", "VUE3_VBEN5_ANTD_SCHEMA, TREE", "VUE3_VBEN5_ANTD_SCHEMA, MASTER_NORMAL",
            "VUE3_VBEN5_ANTD_SCHEMA, MASTER_ERP", "VUE3_VBEN5_ANTD_SCHEMA, MASTER_INNER",
            "VUE3_VBEN5_ANTD_GENERAL, ONE", "VUE3_VBEN5_ANTD_GENERAL, TREE", "VUE3_VBEN5_ANTD_GENERAL, MASTER_NORMAL",
            "VUE3_VBEN5_ANTD_GENERAL, MASTER_ERP", "VUE3_VBEN5_ANTD_GENERAL, MASTER_INNER",
            "VUE3_VBEN5_ANTDV_NEXT_SCHEMA, ONE", "VUE3_VBEN5_ANTDV_NEXT_SCHEMA, TREE", "VUE3_VBEN5_ANTDV_NEXT_SCHEMA, MASTER_NORMAL",
            "VUE3_VBEN5_ANTDV_NEXT_SCHEMA, MASTER_ERP", "VUE3_VBEN5_ANTDV_NEXT_SCHEMA, MASTER_INNER",
            "VUE3_VBEN5_ANTDV_NEXT_GENERAL, ONE", "VUE3_VBEN5_ANTDV_NEXT_GENERAL, TREE", "VUE3_VBEN5_ANTDV_NEXT_GENERAL, MASTER_NORMAL",
            "VUE3_VBEN5_ANTDV_NEXT_GENERAL, MASTER_ERP", "VUE3_VBEN5_ANTDV_NEXT_GENERAL, MASTER_INNER",
            "VUE3_VBEN5_EP_SCHEMA, ONE", "VUE3_VBEN5_EP_SCHEMA, TREE", "VUE3_VBEN5_EP_SCHEMA, MASTER_NORMAL",
            "VUE3_VBEN5_EP_SCHEMA, MASTER_ERP", "VUE3_VBEN5_EP_SCHEMA, MASTER_INNER",
            "VUE3_VBEN5_EP_GENERAL, ONE", "VUE3_VBEN5_EP_GENERAL, TREE", "VUE3_VBEN5_EP_GENERAL, MASTER_NORMAL",
            "VUE3_VBEN5_EP_GENERAL, MASTER_ERP", "VUE3_VBEN5_EP_GENERAL, MASTER_INNER"})
    public void testExecute_vbenApiContract(CodegenFrontTypeEnum frontType, CodegenTemplateTypeEnum templateType) {
        // 调用
        Map<String, String> result = executeScene(frontType, templateType);
        boolean tree = templateType == CodegenTemplateTypeEnum.TREE;
        boolean schema = frontType.name().endsWith("_SCHEMA");
        boolean ele = frontType.name().startsWith("VUE3_VBEN5_EP");
        String name = tree ? "分类" : "学生";
        String voPrefix = tree ? "InfraCategory" : "InfraStudent";
        String className = tree ? "Category" : "Student";
        String api = findFile(result, "yudao-ui-admin-vben/src/api/infra/demo/index.ts");
        // 断言：API 具名导出，请求、响应类型沿用后端 VO 名，不再使用命名空间
        assertFalse(api.contains("export namespace"), "API 使用具名导出，不使用命名空间");
        assertTrue(api.contains("export interface " + voPrefix + "SaveReqVO {"));
        assertTrue(api.contains("export interface " + voPrefix + "RespVO {"));
        assertNullableGet(api, frontType, className, voPrefix + "RespVO");
        assertTrue(api.contains("export function create" + className + "(data: " + voPrefix + "SaveReqVO) {\n"
                + "  return requestClient.post<number>("));
        assertTrue(api.contains("export function update" + className + "(data: " + voPrefix + "SaveReqVO) {\n"
                + "  return requestClient.put<boolean>("));
        if (tree) {
            assertTrue(api.contains("export interface InfraCategoryListReqVO {"));
            assertTrue(api.contains("children?: InfraCategoryRespVO[]"));
            assertTrue(api.contains("/** 查询分类列表 */\nexport function getCategoryList(params?: InfraCategoryListReqVO) {"));
            assertFalse(api.contains("@vben/request"), "树表没有分页请求");
        } else {
            assertTrue(api.contains("import type { PageParam, PageResult } from '@vben/request';"));
            assertTrue(api.contains("export interface InfraStudentPageReqVO extends PageParam {"));
            assertTrue(api.contains("/** 查询学生分页 */\nexport function getStudentPage(params: InfraStudentPageReqVO) {\n"
                    + "  return requestClient.get<PageResult<InfraStudentRespVO>>("));
            assertTrue(api.contains("export function exportStudent(params: InfraStudentPageReqVO) {"));
            // 断言：日期字段默认 Date；表单直接 v-model 绑定 antd 系 DatePicker 的新增、修改日期字段保留 Dayjs | string，
            // 即 general 的主表、子表，以及 schema 普通、内嵌主子表的行内子表
            boolean mainDayjs = !ele && !schema;
            boolean subDayjs = !ele && (!schema || templateType == CodegenTemplateTypeEnum.MASTER_NORMAL
                    || templateType == CodegenTemplateTypeEnum.MASTER_INNER);
            assertTrue(api.contains("  createTime?: Date; // 创建时间"));
            assertFalse(api.contains("Date | string"));
            assertTrue(api.contains(mainDayjs ? "  birthday: Dayjs | string; // 出生日期" : "  birthday: Date; // 出生日期"));
            if (templateType != CodegenTemplateTypeEnum.ONE) {
                String contactType = StrUtil.subBetween(api, "export interface StudentContact {", "}");
                assertTrue(contactType.contains(subDayjs ? "  birthday: Dayjs | string; // " : "  birthday: Date; // "), contactType);
            }
            boolean hasDayjs = mainDayjs || (subDayjs && templateType != CodegenTemplateTypeEnum.ONE);
            assertEquals(hasDayjs, api.contains("import type { Dayjs } from 'dayjs';"));
            assertEquals(hasDayjs, api.contains("Dayjs"));
        }
        // 断言：接口注释统一为查询、新增、更新、删除，不保留等号横幅
        assertTrue(api.contains("/** 查询" + name + " */"));
        assertTrue(api.contains("/** 新增" + name + " */"));
        assertTrue(api.contains("/** 更新" + name + " */"));
        assertTrue(api.contains("/** 删除" + name + " */"));
        assertTrue(api.contains("/** 导出" + name + " Excel */"));
        assertFalse(api.contains("===================="));
        for (String word : new String[]{"获得", "获取", "创建", "修改" + name, name + "详情"}) {
            assertFalse(api.contains("/** " + word), "API 注释不再使用：" + word);
        }
        // 断言：子表按真实契约区分列表、单条和分页
        if (templateType == CodegenTemplateTypeEnum.MASTER_ERP) {
            assertNullableGet(api, frontType, "StudentContact", "StudentContact");
            assertNullableGet(api, frontType, "StudentTeacher", "StudentTeacher");
            assertTrue(api.contains("/** 查询学生联系人分页 */\nexport function getStudentContactPage("
                    + "params: PageParam & { studentId?: number }) {"));
            assertTrue(api.contains("/** 查询学生联系人 */"));
            assertTrue(api.contains("/** 新增学生联系人 */\nexport function createStudentContact(data: StudentContact) {"));
            assertFalse(api.contains("studentContacts?:"), "ERP 子表单独保存");
        } else if (templateType == CodegenTemplateTypeEnum.MASTER_NORMAL
                || templateType == CodegenTemplateTypeEnum.MASTER_INNER) {
            assertTrue(api.contains("/** 查询学生联系人列表 */\nexport function getStudentContactListByStudentId(studentId: number) {"));
            assertTrue(api.contains("/** 查询学生班主任 */\nexport function getStudentTeacherByStudentId(studentId: number) {"));
            assertTrue(api.contains("requestClient.get<null | StudentTeacher>("), "一对一子表允许查不到");
            assertTrue(api.contains("studentContacts?: Partial<StudentContact>[]; // 学生联系人列表"));
            assertTrue(api.contains("studentTeacher?: Partial<StudentTeacher>; // 学生班主任"));
        }

        // 断言：前端文件没有残留的 Velocity 片段、命名空间类型，导入的 API 符号都实际导出并被使用
        Set<String> exports = new HashSet<>();
        Matcher exportMatcher = API_EXPORT_PATTERN.matcher(api);
        while (exportMatcher.find()) {
            exports.add(exportMatcher.group(1));
        }
        int importCount = 0;
        for (Map.Entry<String, String> entry : result.entrySet()) {
            String path = entry.getKey();
            String content = entry.getValue();
            if (!path.startsWith("yudao-ui-admin-vben/")) {
                continue;
            }
            assertFalse(VELOCITY_RESIDUE_PATTERN.matcher(content).find(), path + "：残留 Velocity 片段");
            assertFalse(VBEN_API_NAMESPACE_PATTERN.matcher(content).find(), path + "：不应再使用 API 命名空间类型");
            assertFalse(content.contains("===================="), path + "：不保留等号横幅");
            Matcher importMatcher = VBEN_API_IMPORT_PATTERN.matcher(content);
            while (importMatcher.find()) {
                for (String symbol : importMatcher.group(1).split(",")) {
                    symbol = symbol.trim();
                    if (symbol.isEmpty()) {
                        continue;
                    }
                    assertTrue(exports.contains(symbol), path + "：导入了 API 未导出的 " + symbol);
                    assertTrue(ReUtil.count(Pattern.compile("\\b" + symbol + "\\b"), content) >= 2,
                            path + "：导入的 " + symbol + " 未被使用");
                    importCount++;
                }
            }
            if (path.endsWith(".vue")) {
                Matcher script = SCRIPT_BLOCK_PATTERN.matcher(content);
                Matcher template = TEMPLATE_BLOCK_PATTERN.matcher(content);
                assertTrue(script.find(), path + "：缺少 script");
                assertTrue(template.find(), path + "：缺少 template");
                assertTrue(script.start() < template.start(), path + "：script 应在 template 之前");
                assertFalse(SCRIPT_BLOCK_PATTERN.matcher(content).region(script.end(), content.length()).find(),
                        path + "：只能有一个顶层 script");
                assertTrue(content.trim().endsWith("</template>") || content.trim().endsWith("</style>"),
                        path + "：顶层 template 应完整闭合");
            }
        }
        assertTrue(importCount > 0, "未匹配到 API 导入");

        // 断言：列表页的整体说明和入口职责
        String index = findFile(result, "yudao-ui-admin-vben/src/views/infra/demo/index.vue");
        assertTrue(index.startsWith("<!-- " + name + (tree ? "树表页" : "列表页") + " -->\n<script"));
        assertTrue(index.contains("import type { " + voPrefix + "RespVO } from '#/api/infra/demo';"));
        assertTrue(index.contains("function handleRefresh() {"));
        assertTrue(index.contains("/** 删除" + name + " */"));
        assertTrue(index.contains("// 发起删除"));
        assertTrue(index.contains("// 刷新列表"));
        if (tree) {
            assertTrue(index.contains("/** 新增或编辑分类 */\nfunction handleForm(id?: number, parentId?: number) {"));
            assertTrue(index.contains("/** 展开或折叠全部分类 */\nfunction handleToggleExpandAll() {"));
        } else {
            assertTrue(index.contains("/** 新增或编辑学生 */\nfunction handleForm(id?: number) {"));
            assertTrue(index.contains("/** 批量删除学生 */"));
            assertTrue(index.contains("// 发起批量删除"));
        }
        for (String legacy : new String[]{"handleCreate", "handleEdit", "handleAppend", "handleExpand(", "getTitle",
                "/** 创建", "/** 编辑", "刷新表格"}) {
            assertFalse(index.contains(legacy), "列表页不再使用：" + legacy);
        }

        // 断言：表单的标题、打开、校验和保存锁流程
        String form = findFile(result, "yudao-ui-admin-vben/src/views/infra/demo/modules/form.vue");
        assertTrue(form.startsWith("<!-- " + name + "新增和编辑表单 -->\n<script"));
        assertTrue(form.contains("const title = computed(() => `${formData.value?.id ? '编辑' : '新增'}" + name + "`);"));
        assertTrue(form.contains("const emit = defineEmits<{ success: [] }>();"));
        assertTrue(form.contains(tree ? "useVbenModal<{ id?: number; parentId?: number }>({"
                : "useVbenModal<{ id?: number }>({"));
        assertTrue(form.contains("// 校验表单"));
        // 断言：schema 表单按 Vben 表单 API 返回值判断；general 的 ele 用 validate 回调入口取 boolean，
        // antd 系沿用组件库 validate 的抛错中断；实例不用 ?. 跳过校验
        assertTrue(form.contains(schema ? "const { valid } = await formApi.validate();\n    if (!valid) {\n      return;\n    }"
                : ele ? "const valid = await formRef.value!.validate(() => undefined);\n    if (!valid) {\n      return;\n    }"
                : "await formRef.value!.validate();"));
        assertFalse(form.contains("formRef.value?.validate()"), "主表单不能在实例为空时跳过校验");
        assertTrue(form.contains("// 提交请求"));
        assertTrue(form.contains("// 发送操作成功的事件\n      emit('success');"));
        assertTrue(form.contains("formData.value = { id: data.id };"));
        assertTrue(form.contains("} catch (error) {\n      await modalApi.close();\n      throw error;\n    } finally {\n"
                + "      modalApi.unlock();"));
        // 断言：详情查无记录时先提示再关闭弹窗，不回填空表单；请求失败仍由请求层提示
        String messageApi = ele ? "ElMessage" : "message";
        assertTrue(form.contains("      if (!detail) {\n        " + messageApi + ".warning('记录不存在或已删除');\n"
                + "        await modalApi.close();\n        return;\n      }\n      formData.value = detail;\n"), form);
        assertEquals(1, StrUtil.count(form, "记录不存在或已删除"), form);
        for (String legacy : new String[]{"getTitle", "defineEmits(['success'])", "// 拼接子表的数据", "// 校验子表单",
                "// 关闭并提示", "// 加载数据"}) {
            assertFalse(form.contains(legacy), "表单不再使用：" + legacy);
        }
        if (templateType == CodegenTemplateTypeEnum.MASTER_NORMAL || templateType == CodegenTemplateTypeEnum.MASTER_INNER) {
            assertTrue(form.contains("subTabsName.value = 'studentContact';"), "子表校验失败时切换到对应页签");
        }
        if (schema) {
            String data = findFile(result, "yudao-ui-admin-vben/src/views/infra/demo/data.ts");
            assertTrue(data.contains("export function useFormSchema(): VbenFormSchema<" + voPrefix + "SaveReqVO>[] {"));
            assertTrue(data.contains("export function useGridColumns(): VxeTableGridOptions<" + voPrefix + "RespVO>['columns'] {"));
            assertTrue(form.contains("useVbenForm<" + voPrefix + "SaveReqVO>({"));
            if (templateType == CodegenTemplateTypeEnum.MASTER_ERP) {
                assertTrue(data.contains("/** 学生联系人新增/修改的表单 */\nexport function useStudentContactFormSchema(): "
                        + "VbenFormSchema<StudentContact>[] {"));
                assertTrue(data.contains("/** 学生联系人列表的字段 */"));
            } else if (templateType == CodegenTemplateTypeEnum.MASTER_NORMAL) {
                assertTrue(data.contains("/** 学生联系人新增/修改列表的字段 */"));
                assertTrue(data.contains("/** 学生班主任新增/修改的表单 */"));
            }
        }

        // 断言：ERP 子表的新增、编辑入口和表单
        if (templateType == CodegenTemplateTypeEnum.MASTER_ERP) {
            String list = findFile(result, "/modules/student-contact-list.vue");
            assertTrue(list.contains("/** 新增或编辑学生联系人 */\nfunction handleForm(id?: number) {"));
            assertTrue(list.contains("// 刷新子表"));
            assertFalse(list.contains("handleCreate") || list.contains("handleEdit"));
            String subForm = findFile(result, "/modules/student-contact-form.vue");
            assertTrue(subForm.contains("const title = computed(() => `${formData.value?.id ? '编辑' : '新增'}学生联系人`);"));
            assertTrue(subForm.contains("const emit = defineEmits<{ success: [] }>();"));
            assertFalse(subForm.contains("getTitle"));
            assertTrue(subForm.matches("(?s).*const detail = await getStudentContact\\(data\\.id\\);\\s*if \\(!detail\\) \\{\\s*"
                    + messageApi + "\\.warning\\('记录不存在或已删除'\\);\\s*await modalApi\\.close\\(\\);\\s*return;\\s*}\\s*"
                    + "(formData\\.value|studentContact) = detail;.*"), subForm);
        }
    }

    @ParameterizedTest
    @EnumSource(value = CodegenTemplateTypeEnum.class, names = {
            "ONE", "TREE", "MASTER_NORMAL", "MASTER_ERP", "MASTER_INNER"})
    public void testExecute_javaGetNullable(CodegenTemplateTypeEnum templateType) {
        // 调用
        Map<String, String> result = executeScene(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS, templateType);
        boolean tree = templateType == CodegenTemplateTypeEnum.TREE;
        String className = tree ? "Category" : "Student";
        String varName = StrUtil.lowerFirst(className);
        String service = findFile(result, "/service/demo/Infra" + className + "ServiceImpl.java");
        String controller = findFile(result, "/controller/admin/demo/Infra" + className + "Controller.java");
        // 断言：主表单条查询不校验存在，查无记录返回 null
        assertJavaGetNullable(service, className);
        assertTrue(controller.contains("        Infra" + className + "DO " + varName + " = " + varName + "Service.get"
                + className + "(id);\n        return success(BeanUtils.toBean(" + varName + ", Infra" + className
                + "RespVO.class));\n"), controller);
        // 断言：主表更新、删除仍先校验存在
        assertTrue(service.contains("    public void update" + className + "(Infra" + className + "SaveReqVO updateReqVO) {\n"
                + "        // 校验存在\n        validate" + className + "Exists(updateReqVO.getId());\n"), service);
        assertTrue(service.contains("    public void delete" + className + "(Long id) {\n"
                + "        // 校验存在\n        validate" + className + "Exists(id);\n"), service);
        // 断言：ERP 子表单条查询同样返回 null，更新仍先校验存在
        if (templateType == CodegenTemplateTypeEnum.MASTER_ERP) {
            for (String subClassName : new String[]{"StudentContact", "StudentTeacher"}) {
                String subVarName = StrUtil.lowerFirst(subClassName);
                assertJavaGetNullable(service, subClassName);
                assertTrue(controller.contains("return success(studentService.get" + subClassName + "(id));"), controller);
                assertTrue(service.contains("    public void update" + subClassName + "(Infra" + subClassName + "DO "
                        + subVarName + ") {\n        // 校验存在\n        validate" + subClassName + "Exists("
                        + subVarName + ".getId());\n"), service);
            }
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '#', value = {
            "VUE3_ELEMENT_PLUS#  birthday: string | number // 出生日期#  createTime?: Date // 创建时间#false",
            "VUE3_VBEN5_EP_SCHEMA#  birthday: Date | string; // 出生日期#  createTime?: Date; // 创建时间#false",
            "VUE3_VBEN5_EP_GENERAL#  birthday: Date | string; // 出生日期#  createTime?: Date; // 创建时间#false",
            "VUE3_VBEN5_ANTD_SCHEMA#  birthday: Dayjs | string; // 出生日期#  createTime?: Date; // 创建时间#true",
            "VUE3_VBEN5_ANTD_GENERAL#  birthday: Dayjs | string; // 出生日期#  createTime?: Date; // 创建时间#true",
            "VUE3_VBEN5_ANTDV_NEXT_SCHEMA#  birthday: Dayjs | string; // 出生日期#  createTime?: Date; // 创建时间#true",
            "VUE3_VBEN5_ANTDV_NEXT_GENERAL#  birthday: Dayjs | string; // 出生日期#  createTime?: Date; // 创建时间#true",
            "VUE3_ADMIN_UNIAPP_WOT#  birthday: number // 出生日期#  createTime?: Date // 创建时间#false"})
    public void testExecute_localDateKeepsOriginalTsType(CodegenFrontTypeEnum frontType, String birthdayField,
                                                          String createTimeField, boolean hasDayjs) {
        // 准备参数：出生日期改为纯日期 LocalDate
        CodegenTableDO table = getTable("student").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());
        List<CodegenColumnDO> columns = getColumnList("student");
        columns.stream().filter(column -> "birthday".equals(column.getJavaField())).findFirst()
                .orElseThrow(IllegalStateException::new).setJavaType("LocalDate");

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        String api = findFile(result, "/src/api/infra/demo/index.ts");
        // 断言：纯日期沿用原有类型，日期时间的 createTime 仍为 Date
        assertTrue(api.contains(birthdayField), api);
        assertTrue(api.contains(createTimeField), api);
        assertEquals(hasDayjs, api.contains("import type { Dayjs } from 'dayjs';"));
    }

    @ParameterizedTest
    @CsvSource({
            "VUE3_ELEMENT_PLUS, ONE", "VUE3_ELEMENT_PLUS, TREE", "VUE3_ELEMENT_PLUS, MASTER_ERP",
            "VUE3_VBEN5_ANTD_SCHEMA, ONE", "VUE3_VBEN5_ANTD_SCHEMA, TREE", "VUE3_VBEN5_ANTD_SCHEMA, MASTER_ERP",
            "VUE3_VBEN5_ANTD_GENERAL, ONE", "VUE3_VBEN5_ANTD_GENERAL, TREE", "VUE3_VBEN5_ANTD_GENERAL, MASTER_ERP",
            "VUE3_VBEN5_ANTDV_NEXT_SCHEMA, ONE", "VUE3_VBEN5_ANTDV_NEXT_SCHEMA, TREE",
            "VUE3_VBEN5_ANTDV_NEXT_SCHEMA, MASTER_ERP",
            "VUE3_VBEN5_ANTDV_NEXT_GENERAL, ONE", "VUE3_VBEN5_ANTDV_NEXT_GENERAL, TREE",
            "VUE3_VBEN5_ANTDV_NEXT_GENERAL, MASTER_ERP",
            "VUE3_VBEN5_EP_SCHEMA, ONE", "VUE3_VBEN5_EP_SCHEMA, TREE", "VUE3_VBEN5_EP_SCHEMA, MASTER_ERP",
            "VUE3_VBEN5_EP_GENERAL, ONE", "VUE3_VBEN5_EP_GENERAL, TREE", "VUE3_VBEN5_EP_GENERAL, MASTER_ERP"})
    public void testExecute_listMethodOrder(CodegenFrontTypeEnum frontType, CodegenTemplateTypeEnum templateType) {
        // 准备参数：开启导入，与默认开启的导出一起覆盖导入导出段
        codegenProperties.setImportEnable(true);
        codegenEngine.initGlobalBindingMap();

        // 调用
        Map<String, String> result = executeScene(frontType, templateType);
        String index = findFile(result, "/src/views/infra/demo/index.vue");
        // 断言：入口方法按「刷新、搜索与重置、新增或编辑、删除、导入与导出、其它」排列
        assertTrue(index.contains("function handleImport("), "未生成导入入口");
        assertTrue(index.contains("function handleExport("), "未生成导出入口");
        assertListMethodOrder(index, frontType + "/" + templateType);
        // 断言：ERP 子列表同样先刷新，再新增或编辑、删除
        if (templateType == CodegenTemplateTypeEnum.MASTER_ERP) {
            for (String subList : new String[]{"student-contact-list.vue", "student-teacher-list.vue"}) {
                assertListMethodOrder(findFile(result, "/src/views/infra/demo/modules/" + subList),
                        frontType + "/" + templateType + "/" + subList);
            }
        }
    }

    /**
     * 断言列表页入口方法按段排列：导入与导出同属一段，其它操作（选中联动、展开或折叠全部）在最后
     */
    private static void assertListMethodOrder(String index, String scene) {
        String[][] segments = {{"handleRefresh"}, {"handleQuery"}, {"handleReset"}, {"handleForm"},
                {"handleDelete"}, {"handleDeleteBatch"}, {"handleImport", "handleExport"},
                {"handleCellClick", "handleCurrentChange", "handleToggleExpandAll"}};
        int last = -1;
        String lastSegment = "";
        int matched = 0;
        for (String[] segment : segments) {
            int first = Integer.MAX_VALUE;
            int end = -1;
            for (String method : segment) {
                Matcher matcher = Pattern.compile("\\bfunction " + method + "\\(").matcher(index);
                if (!matcher.find()) {
                    continue;
                }
                first = Math.min(first, matcher.start());
                end = Math.max(end, matcher.start());
            }
            if (end < 0) {
                continue;
            }
            String name = String.join("、", segment);
            assertTrue(first > last, scene + "：" + name + " 应排在 " + lastSegment + " 之后");
            last = end;
            lastSegment = name;
            matched++;
        }
        // schema 列表的搜索、重置由表格自带的表单处理，没有 handleQuery、handleReset
        assertTrue(matched >= 4, scene + "：匹配到的入口段过少");
    }

    /**
     * 断言 API 的单条查询方法声明了可空响应
     */
    private static void assertNullableGet(String api, CodegenFrontTypeEnum frontType, String className, String respType) {
        String expected;
        if (frontType == CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS) {
            expected = "export const get" + className + " = async (id: number) => {\n  return await request.get<"
                    + respType + " | null>(";
        } else if (frontType == CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT) {
            expected = "export function get" + className + "(id: number) {\n  return http.get<" + respType + " | null>(";
        } else {
            expected = "export function get" + className + "(id: number) {\n  return requestClient.get<null | "
                    + respType + ">(";
        }
        assertTrue(api.contains(expected), api);
    }

    /**
     * 断言 Service 的单条查询直接返回查询结果，不校验存在
     */
    private static void assertJavaGetNullable(String service, String className) {
        assertTrue(service.contains("    public Infra" + className + "DO get" + className + "(Long id) {\n        return "
                + StrUtil.lowerFirst(className) + "Mapper.selectById(id);\n    }\n"), service);
    }

    private Map<String, String> executeScene(CodegenFrontTypeEnum frontType, CodegenTemplateTypeEnum templateType) {
        if (templateType == CodegenTemplateTypeEnum.TREE) {
            CodegenTableDO table = getTable("category").setFrontType(frontType.getType())
                    .setTemplateType(templateType.getType());
            return codegenEngine.execute(DbType.MYSQL, table, getColumnList("category"), null, null);
        }
        CodegenTableDO table = getTable("student").setFrontType(frontType.getType())
                .setTemplateType(templateType.getType());
        if (templateType == CodegenTemplateTypeEnum.ONE) {
            return codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"), null, null);
        }
        CodegenTableDO contact = getTable("contact").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(100L).setSubJoinMany(true);
        CodegenTableDO teacher = getTable("teacher").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(200L).setSubJoinMany(false);
        return codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"),
                Arrays.asList(contact, teacher), Arrays.asList(getColumnList("contact"), getColumnList("teacher")));
    }

    /**
     * 截取 data.ts 中指定导出函数的内容，到下一个导出函数或文件末尾为止
     */
    private static String subFunction(String data, String functionName) {
        String start = "export function " + functionName + "(";
        int begin = data.indexOf(start);
        assertTrue(begin >= 0, "缺少函数：" + functionName + "\n" + data);
        int end = data.indexOf("export function ", begin + start.length());
        return end < 0 ? data.substring(begin) : data.substring(begin, end);
    }

    private static String findFile(Map<String, String> result, String suffix) {
        return result.entrySet().stream().filter(entry -> entry.getKey().endsWith(suffix))
                .findFirst().orElseThrow(() -> new AssertionError("缺少生成文件：" + suffix)).getValue();
    }
}
