package cn.iocoder.yudao.module.infra.service.codegen.inner;

import cn.iocoder.yudao.framework.excel.core.convert.JsonConvert;
import cn.iocoder.yudao.framework.excel.core.convert.MultiDictConvert;
import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenColumnDO;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link CodegenHelper} 的单元测试
 *
 * @author 芋道源码
 */
public class CodegenHelperTest {

    private final CodegenHelper codegenHelper = new CodegenHelper();

    @Test
    public void testIsCollection() {
        assertTrue(codegenHelper.isCollection(column("String", "checkbox")));
        assertTrue(codegenHelper.isCollection(column("Integer", "checkbox")));
        assertTrue(codegenHelper.isCollection(column("Long", "checkbox")));
        assertFalse(codegenHelper.isCollection(column("Boolean", "checkbox")));
        assertFalse(codegenHelper.isCollection(column("String", "select")));
        assertTrue(codegenHelper.isLongCollection(column("Long", "checkbox")));
        assertFalse(codegenHelper.isLongCollection(column("Integer", "checkbox")));
    }

    @Test
    public void testHasCollection() {
        CodegenColumnDO collection = column("String", "checkbox").setDictType("system_user_sex")
                .setListOperation(true).setListOperationResult(true).setCreateOperation(true);
        CodegenColumnDO scalar = column("String", "input");
        assertTrue(codegenHelper.hasCollection(java.util.Arrays.asList(scalar, collection)));
        assertFalse(codegenHelper.hasCollection(java.util.Arrays.asList(scalar)));
        assertTrue(codegenHelper.hasCollectionListCondition(java.util.Arrays.asList(scalar, collection)));
        assertFalse(codegenHelper.hasCollectionListCondition(java.util.Arrays.asList(column("String", "checkbox"))));
        assertTrue(codegenHelper.hasCollectionDictListResult(java.util.Arrays.asList(collection)));
        assertTrue(codegenHelper.hasSubCollectionDictListResult(java.util.Arrays.asList(java.util.Arrays.asList(scalar), java.util.Arrays.asList(collection))));
        // 表单中的集合字段
        assertEquals(java.util.Arrays.asList(collection), codegenHelper.getCollectionFormColumns(java.util.Arrays.asList(scalar, collection)));
        assertTrue(codegenHelper.hasCollectionFormColumn(java.util.Arrays.asList(collection)));
        assertFalse(codegenHelper.hasCollectionFormColumn(java.util.Arrays.asList(column("String", "checkbox"))));
        assertTrue(codegenHelper.hasSubCollectionFormColumn(java.util.Arrays.asList(java.util.Arrays.asList(scalar), java.util.Arrays.asList(collection))));
    }

    @Test
    public void testType() {
        assertEquals("List<String>", codegenHelper.getJavaType(column("String", "checkbox")));
        assertEquals("List<Long>", codegenHelper.getJavaType(column("Long", "checkbox")));
        assertEquals("String", codegenHelper.getJavaType(column("String", "input")));
        assertEquals("string[]", codegenHelper.getCollectionTsType(column("String", "checkbox")));
        assertEquals("number[]", codegenHelper.getCollectionTsType(column("Integer", "checkbox")));
        // Long：前端使用字符串表示元素，接口返回的安全范围内的 Long 仍为 number
        assertEquals("(number | string)[]", codegenHelper.getCollectionTsType(column("Long", "checkbox")));
    }

    @Test
    public void testExcel() {
        CodegenColumnDO dict = column("Integer", "checkbox").setDictType("system_user_sex")
                .setListOperationResult(true).setCreateOperation(true);
        CodegenColumnDO noDict = column("Long", "checkbox").setDictType("").setListOperationResult(true);
        // 设置字典：MultiDictConvert 双向转换；未设置字典：JsonConvert 仅导出
        assertEquals("MultiDictConvert", codegenHelper.getExcelConverter(dict));
        assertEquals("JsonConvert", codegenHelper.getExcelConverter(noDict));
        assertNull(codegenHelper.getExcelConverter(column("String", "input")));
        // 不同场景的转换器
        List<CodegenColumnDO> columns = java.util.Arrays.asList(dict, noDict, column("String", "input").setCreateOperation(true));
        assertEquals(java.util.Arrays.asList(JsonConvert.class.getName(), MultiDictConvert.class.getName()),
                codegenHelper.getExcelConverterClassNames(columns, CodegenHelper.EXCEL_SCENE_RESP));
        assertEquals(java.util.Arrays.asList(MultiDictConvert.class.getName()),
                codegenHelper.getExcelConverterClassNames(columns, CodegenHelper.EXCEL_SCENE_IMPORT));
    }

    @Test
    public void testFormImport() {
        CodegenColumnDO id = column("Long", "input").setPrimaryKey(true).setNullable(false).setUpdateOperation(true);
        CodegenColumnDO join = column("Long", "input").setNullable(false).setCreateOperation(true);
        CodegenColumnDO sex = column("Integer", "select").setDictType("system_user_sex").setNullable(true)
                .setCreateOperation(true);
        CodegenColumnDO birthday = column("LocalDateTime", "datetime").setNullable(true).setUpdateOperation(true);
        CodegenColumnDO readonly = column("String", "editor").setNullable(false);
        // 组件：主键不渲染 input；非表单字段不计入
        assertFalse(codegenHelper.hasFormHtmlType(java.util.Arrays.asList(id, readonly), "input"));
        assertFalse(codegenHelper.hasFormHtmlType(java.util.Arrays.asList(id, readonly), "editor"));
        assertTrue(codegenHelper.hasFormHtmlType(java.util.Arrays.asList(id, sex), "select"));
        // 字典、日期
        assertTrue(codegenHelper.hasFormDict(java.util.Arrays.asList(id, sex)));
        assertFalse(codegenHelper.hasFormDict(java.util.Arrays.asList(id, join)));
        assertTrue(codegenHelper.hasFormDateColumn(java.util.Arrays.asList(sex, birthday)));
        assertFalse(codegenHelper.hasFormDateColumn(java.util.Arrays.asList(sex)));
        assertTrue(codegenHelper.hasSubFormDateColumn(java.util.Arrays.asList(java.util.Arrays.asList(sex), java.util.Arrays.asList(birthday))));
        // 必填：主键、非表单字段不计入；排除子表的 join 字段后再判断
        assertTrue(codegenHelper.hasFormRequiredColumn(java.util.Arrays.asList(id, join, sex)));
        List<CodegenColumnDO> formColumns = codegenHelper.excludeColumn(java.util.Arrays.asList(id, join, sex, readonly), join);
        assertEquals(java.util.Arrays.asList(id, sex, readonly), formColumns);
        assertFalse(codegenHelper.hasFormRequiredColumn(formColumns));
    }

    private static CodegenColumnDO column(String javaType, String htmlType) {
        return new CodegenColumnDO().setJavaType(javaType).setHtmlType(htmlType).setPrimaryKey(false)
                .setCreateOperation(false).setUpdateOperation(false)
                .setListOperation(false).setListOperationResult(false);
    }

}
