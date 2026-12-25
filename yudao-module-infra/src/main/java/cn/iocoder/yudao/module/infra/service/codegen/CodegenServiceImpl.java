package cn.iocoder.yudao.module.infra.service.codegen;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.util.JdbcUtils;
import cn.iocoder.yudao.module.infra.controller.admin.codegen.vo.CodegenCreateListReqVO;
import cn.iocoder.yudao.module.infra.controller.admin.codegen.vo.CodegenUpdateReqVO;
import cn.iocoder.yudao.module.infra.controller.admin.codegen.vo.table.CodegenTablePageReqVO;
import cn.iocoder.yudao.module.infra.controller.admin.codegen.vo.table.DatabaseTableRespVO;
import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenColumnDO;
import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenTableDO;
import cn.iocoder.yudao.module.infra.dal.dataobject.db.DataSourceConfigDO;
import cn.iocoder.yudao.module.infra.dal.mysql.codegen.CodegenColumnMapper;
import cn.iocoder.yudao.module.infra.dal.mysql.codegen.CodegenTableMapper;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenSceneEnum;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenTemplateTypeEnum;
import cn.iocoder.yudao.module.infra.framework.codegen.config.CodegenProperties;
import cn.iocoder.yudao.module.infra.service.codegen.inner.CodegenBuilder;
import cn.iocoder.yudao.module.infra.service.codegen.inner.CodegenEngine;
import cn.iocoder.yudao.module.infra.service.db.DataSourceConfigService;
import cn.iocoder.yudao.module.infra.service.db.DatabaseTableService;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.generator.config.po.TableInfo;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.diffList;
import static cn.iocoder.yudao.module.infra.enums.ErrorCodeConstants.*;

/**
 * 代码生成 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class CodegenServiceImpl implements CodegenService {

    @Resource
    private CodegenTableMapper codegenTableMapper;
    @Resource
    private CodegenColumnMapper codegenColumnMapper;

    @Resource
    private DatabaseTableService databaseTableService;
    @Resource
    private DataSourceConfigService dataSourceConfigService;

    @Resource
    private CodegenBuilder codegenBuilder;
    @Resource
    private CodegenEngine codegenEngine;
    @Resource
    private CodegenProperties codegenProperties;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<Long> createCodegenList(String author, CodegenCreateListReqVO reqVO) {
        List<Long> ids = new ArrayList<>(reqVO.getTableNames().size());
        // 遍历添加。虽然效率会低一点，但是没必要做成完全批量，因为不会这么大量
        reqVO.getTableNames().forEach(tableName -> ids.add(createCodegen(author, reqVO.getDataSourceConfigId(), tableName)));
        return ids;
    }

    /**
     * 从数据源读取指定表的结构，导入为代码生成的表定义和字段定义
     *
     * @param author             作者
     * @param dataSourceConfigId 数据源配置编号
     * @param tableName          表名
     * @return 表定义编号
     */
    private Long createCodegen(String author, Long dataSourceConfigId, String tableName) {
        // 从数据库中，获得数据库表结构
        TableInfo tableInfo = databaseTableService.getTable(dataSourceConfigId, tableName);
        // 导入
        return createCodegen0(author, dataSourceConfigId, tableInfo);
    }

    /**
     * 把数据库表导入为代码生成的表定义和字段定义
     *
     * 同一数据源下的同名表只能导入一次。源表没有主键时，使用第一个字段作为生成配置的主键。
     *
     * @param author             作者
     * @param dataSourceConfigId 数据源配置编号
     * @param tableInfo          数据库表结构
     * @return 表定义编号
     */
    private Long createCodegen0(String author, Long dataSourceConfigId, TableInfo tableInfo) {
        // 校验导入的表和字段非空，且都有注释
        validateTableInfo(tableInfo);
        // 校验是否已经存在
        if (codegenTableMapper.selectByTableNameAndDataSourceConfigId(tableInfo.getName(),
                dataSourceConfigId) != null) {
            throw exception(CODEGEN_TABLE_EXISTS);
        }

        // 构建 CodegenTableDO 对象，插入到 DB 中
        CodegenTableDO table = codegenBuilder.buildTable(tableInfo)
                .setDataSourceConfigId(dataSourceConfigId)
                .setScene(CodegenSceneEnum.ADMIN.getScene()) // 默认配置下，使用管理后台的模板
                .setFrontType(codegenProperties.getFrontType())
                .setAuthor(author);
        codegenTableMapper.insert(table);

        // 构建 CodegenColumnDO 数组，插入到 DB 中
        List<CodegenColumnDO> columns = codegenBuilder.buildColumns(table.getId(), tableInfo.getFields());
        // 如果没有主键，则使用第一个字段作为主键
        if (!tableInfo.isHavePrimaryKey()) {
            columns.get(0).setPrimaryKey(true);
        }
        codegenColumnMapper.insertBatch(columns);
        return table.getId();
    }

    /**
     * 校验数据库表结构可以用于代码生成
     *
     * 表注释和字段注释会用作生成代码的类注释和字段注释，所以表必须存在且有注释，每个字段也必须有注释。
     * 导入和同步都会调用。
     *
     * @param tableInfo 数据库表结构
     */
    @VisibleForTesting
    void validateTableInfo(TableInfo tableInfo) {
        if (tableInfo == null) {
            throw exception(CODEGEN_IMPORT_TABLE_NULL);
        }
        if (StrUtil.isEmpty(tableInfo.getComment())) {
            throw exception(CODEGEN_TABLE_INFO_TABLE_COMMENT_IS_NULL);
        }
        if (CollUtil.isEmpty(tableInfo.getFields())) {
            throw exception(CODEGEN_IMPORT_COLUMNS_NULL);
        }
        tableInfo.getFields().forEach(field -> {
            if (StrUtil.isEmpty(field.getComment())) {
                throw exception(CODEGEN_TABLE_INFO_COLUMN_COMMENT_IS_NULL, field.getName());
            }
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCodegen(CodegenUpdateReqVO updateReqVO) {
        // 校验是否已经存在
        if (codegenTableMapper.selectById(updateReqVO.getTable().getId()) == null) {
            throw exception(CODEGEN_TABLE_NOT_EXISTS);
        }
        // 校验主表字段存在
        if (ObjUtil.equals(updateReqVO.getTable().getTemplateType(), CodegenTemplateTypeEnum.SUB.getType())) {
            if (codegenTableMapper.selectById(updateReqVO.getTable().getMasterTableId()) == null) {
                throw exception(CODEGEN_MASTER_TABLE_NOT_EXISTS, updateReqVO.getTable().getMasterTableId());
            }
            if (CollUtil.findOne(updateReqVO.getColumns(),  // 关联主表的字段不存在
                    column -> column.getId().equals(updateReqVO.getTable().getSubJoinColumnId())) == null) {
                throw exception(CODEGEN_SUB_COLUMN_NOT_EXISTS, updateReqVO.getTable().getSubJoinColumnId());
            }
        }
        // 校验树表字段存在（以该表在数据库中的真实字段为准，避免引用其它表的字段）
        if (CodegenTemplateTypeEnum.isTree(updateReqVO.getTable().getTemplateType())) {
            List<CodegenColumnDO> dbColumns = codegenColumnMapper.selectListByTableId(updateReqVO.getTable().getId());
            Set<Long> columnIds = convertSet(dbColumns, CodegenColumnDO::getId);
            validateTreeColumnExists(columnIds, updateReqVO.getTable().getTreeParentColumnId());
            validateTreeColumnExists(columnIds, updateReqVO.getTable().getTreeNameColumnId());
        }

        // 更新 table 表定义
        CodegenTableDO updateTableObj = BeanUtils.toBean(updateReqVO.getTable(), CodegenTableDO.class);
        codegenTableMapper.updateById(updateTableObj);
        // 更新 column 字段定义
        List<CodegenColumnDO> updateColumnObjs = BeanUtils.toBean(updateReqVO.getColumns(), CodegenColumnDO.class);
        updateColumnObjs.forEach(updateColumnObj -> codegenColumnMapper.updateById(updateColumnObj));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void syncCodegenFromDB(Long tableId) {
        // 校验是否已经存在
        CodegenTableDO table = codegenTableMapper.selectById(tableId);
        if (table == null) {
            throw exception(CODEGEN_TABLE_NOT_EXISTS);
        }
        // 从数据库中，获得数据库表结构
        TableInfo tableInfo = databaseTableService.getTable(table.getDataSourceConfigId(), table.getTableName());
        // 执行同步
        syncCodegen0(table, tableInfo);
    }

    /**
     * 把数据库表结构同步到已导入的字段定义
     *
     * 按列名对比。新列新增，已删除的列删除，同名列只更新数据库结构属性，保留编号和用户配置。
     * 删除的列仍被树表或子表配置引用时，拒绝同步。全部无变化时提示无需同步。
     *
     * @param table     表定义
     * @param tableInfo 数据库表结构
     */
    private void syncCodegen0(CodegenTableDO table, TableInfo tableInfo) {
        // 1. 校验导入的表和字段非空，且都有注释
        validateTableInfo(tableInfo);

        // 2. 按数据库的全部字段构建 CodegenColumnDO 数组，ordinalPosition 与导入时一致，从 1 开始
        List<CodegenColumnDO> newColumns = codegenBuilder.buildColumns(table.getId(), tableInfo.getFields());
        if (!tableInfo.isHavePrimaryKey()) { // 与导入时一致：没有主键时，使用第一个字段作为主键
            newColumns.get(0).setPrimaryKey(true);
        }
        List<CodegenColumnDO> codegenColumns = codegenColumnMapper.selectListByTableId(table.getId());
        Map<String, CodegenColumnDO> codegenColumnMap = convertMap(codegenColumns, CodegenColumnDO::getColumnName);

        // 3.1 按 columnName 分出【新增】【同名】【删除】的字段
        List<List<CodegenColumnDO>> diffList = diffList(codegenColumns, newColumns,
                (oldVal, newVal) -> ObjUtil.equals(oldVal.getColumnName(), newVal.getColumnName()));
        List<CodegenColumnDO> insertColumns = diffList.get(0);
        List<CodegenColumnDO> deleteColumns = diffList.get(2);
        // 3.2 同名字段：只更新结构有变化的，沿用旧编号，仅写入数据库结构相关的属性，保留用户配置
        List<CodegenColumnDO> updateColumns = new ArrayList<>();
        for (CodegenColumnDO newColumn : diffList.get(1)) {
            CodegenColumnDO codegenColumn = codegenColumnMap.get(newColumn.getColumnName());
            if (isColumnStructureEquals(codegenColumn, newColumn)) {
                continue;
            }
            // 注意：javaType 可在界面人工修改，且库中未记录导入时的默认值，无法区分默认值与用户配置，因此同步时不覆盖
            updateColumns.add(new CodegenColumnDO().setId(codegenColumn.getId())
                    .setDataType(newColumn.getDataType())
                    .setColumnComment(newColumn.getColumnComment())
                    .setNullable(newColumn.getNullable())
                    .setPrimaryKey(newColumn.getPrimaryKey())
                    .setOrdinalPosition(newColumn.getOrdinalPosition()));
        }
        if (CollUtil.isEmpty(insertColumns) && CollUtil.isEmpty(updateColumns) && CollUtil.isEmpty(deleteColumns)) {
            throw exception(CODEGEN_SYNC_NONE_CHANGE);
        }
        // 3.3 校验删除的字段，没有被树表、子表的关联配置引用，避免引用悬空
        validateSyncDeleteColumnsNotReferenced(table, deleteColumns);

        // 4. 执行同步
        if (CollUtil.isNotEmpty(insertColumns)) {
            codegenColumnMapper.insertBatch(insertColumns);
        }
        if (CollUtil.isNotEmpty(updateColumns)) {
            codegenColumnMapper.updateBatch(updateColumns);
        }
        if (CollUtil.isNotEmpty(deleteColumns)) {
            codegenColumnMapper.deleteByIds(convertSet(deleteColumns, CodegenColumnDO::getId));
        }
    }

    /**
     * 判断同名字段的数据库结构是否一致
     *
     * 只比较字段类型、注释、可空、主键和序号这些数据库结构属性。
     * 用户在界面配置的 javaType、javaField、字典等不参与比较，同步时也不覆盖。
     *
     * @param column    已保存的字段
     * @param newColumn 按数据库当前结构构建的字段
     * @return 是否一致
     */
    private static boolean isColumnStructureEquals(CodegenColumnDO column, CodegenColumnDO newColumn) {
        return ObjUtil.equals(column.getDataType(), newColumn.getDataType())
                && ObjUtil.equals(column.getColumnComment(), newColumn.getColumnComment())
                && ObjUtil.equals(column.getNullable(), newColumn.getNullable())
                && ObjUtil.equals(column.getPrimaryKey(), newColumn.getPrimaryKey())
                && ObjUtil.equals(column.getOrdinalPosition(), newColumn.getOrdinalPosition());
    }

    /**
     * 校验同步要删除的字段，没有被表的生成配置引用
     *
     * 当前检查树表的父编号字段、名称字段，以及子表关联主表的字段。
     * 这些配置保存的是字段编号。字段被删后配置会指向不存在的字段，生成代码时出错，所以在写库前拒绝同步。
     *
     * @param table         表定义
     * @param deleteColumns 数据库中已不存在、准备删除的字段
     */
    @VisibleForTesting
    static void validateSyncDeleteColumnsNotReferenced(CodegenTableDO table, List<CodegenColumnDO> deleteColumns) {
        // 1. 收集表配置引用的字段编号
        Set<Long> referencedColumnIds = new HashSet<>();
        if (CodegenTemplateTypeEnum.isTree(table.getTemplateType())) {
            referencedColumnIds.add(table.getTreeParentColumnId());
            referencedColumnIds.add(table.getTreeNameColumnId());
        }
        if (ObjUtil.equals(table.getTemplateType(), CodegenTemplateTypeEnum.SUB.getType())) {
            referencedColumnIds.add(table.getSubJoinColumnId());
        }
        // 2. 待删除的字段中有被引用的，则拒绝同步
        CodegenColumnDO referencedColumn = CollUtil.findOne(deleteColumns,
                column -> referencedColumnIds.contains(column.getId()));
        if (referencedColumn != null) {
            throw exception(CODEGEN_SYNC_DELETE_COLUMN_REFERENCED, referencedColumn.getColumnName());
        }
    }

    /**
     * 校验树表配置的字段，属于本表
     *
     * columnIds 由调用方按表编号从数据库查询得到，不使用请求里提交的字段。
     * 这样能拦住不存在或属于其它表的字段编号。
     *
     * @param columnIds 本表已保存的字段编号
     * @param columnId  树表配置的字段编号
     */
    @VisibleForTesting
    static void validateTreeColumnExists(Set<Long> columnIds, Long columnId) {
        if (!columnIds.contains(columnId)) {
            throw exception(CODEGEN_TREE_COLUMN_NOT_EXISTS, columnId);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCodegen(Long tableId) {
        // 校验是否已经存在
        if (codegenTableMapper.selectById(tableId) == null) {
            throw exception(CODEGEN_TABLE_NOT_EXISTS);
        }

        // 删除 table 表定义
        codegenTableMapper.deleteById(tableId);
        // 删除 column 字段定义
        codegenColumnMapper.deleteListByTableId(tableId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCodegenList(List<Long> tableIds) {
        if (CollUtil.isEmpty(tableIds)) {
            return;
        }
        // 批量删除 table 表定义
        codegenTableMapper.deleteByIds(tableIds);
        // 批量删除 column 字段定义
        codegenColumnMapper.deleteListByTableIds(tableIds);
    }

    @Override
    public List<CodegenTableDO> getCodegenTableListByDataSourceConfigId(Long dataSourceConfigId) {
        return codegenTableMapper.selectListByDataSourceConfigId(dataSourceConfigId);
    }

    @Override
    public PageResult<CodegenTableDO> getCodegenTablePage(CodegenTablePageReqVO pageReqVO) {
        return codegenTableMapper.selectPage(pageReqVO);
    }

    @Override
    public CodegenTableDO getCodegenTable(Long id) {
        return codegenTableMapper.selectById(id);
    }

    @Override
    public List<CodegenColumnDO> getCodegenColumnListByTableId(Long tableId) {
        return codegenColumnMapper.selectListByTableId(tableId);
    }

    @Override
    public Map<String, String> generateCodes(Long tableId) {
        // 校验是否已经存在
        CodegenTableDO table = codegenTableMapper.selectById(tableId);
        if (table == null) {
            throw exception(CODEGEN_TABLE_NOT_EXISTS);
        }
        List<CodegenColumnDO> columns = codegenColumnMapper.selectListByTableId(tableId);
        if (CollUtil.isEmpty(columns)) {
            throw exception(CODEGEN_COLUMN_NOT_EXISTS);
        }
        // 如果是树表，则校验父编号、名称字段存在
        if (CodegenTemplateTypeEnum.isTree(table.getTemplateType())) {
            Set<Long> columnIds = convertSet(columns, CodegenColumnDO::getId);
            validateTreeColumnExists(columnIds, table.getTreeParentColumnId());
            validateTreeColumnExists(columnIds, table.getTreeNameColumnId());
        }

        // 如果是主子表，则加载对应的子表信息
        List<CodegenTableDO> subTables = null;
        List<List<CodegenColumnDO>> subColumnsList = null;
        if (CodegenTemplateTypeEnum.isMaster(table.getTemplateType())) {
            // 校验子表存在
            subTables = codegenTableMapper.selectListByTemplateTypeAndMasterTableId(
                    CodegenTemplateTypeEnum.SUB.getType(), tableId);
            if (CollUtil.isEmpty(subTables)) {
                throw exception(CODEGEN_MASTER_GENERATION_FAIL_NO_SUB_TABLE);
            }
            // 校验子表的关联字段存在
            subColumnsList = new ArrayList<>();
            for (CodegenTableDO subTable : subTables) {
                List<CodegenColumnDO> subColumns = codegenColumnMapper.selectListByTableId(subTable.getId());
                if (CollUtil.findOne(subColumns, column -> column.getId().equals(subTable.getSubJoinColumnId())) == null) {
                    throw exception(CODEGEN_SUB_COLUMN_NOT_EXISTS, subTable.getId());
                }
                subColumnsList.add(subColumns);
            }
        }

        // 获取数据源对应的数据库类型
        DataSourceConfigDO dataSourceConfig = dataSourceConfigService.getDataSourceConfig(table.getDataSourceConfigId());
        DbType dbType = JdbcUtils.getDbType(dataSourceConfig.getUrl());
        // 执行生成
        return codegenEngine.execute(dbType, table, columns, subTables, subColumnsList);
    }

    @Override
    public List<DatabaseTableRespVO> getDatabaseTableList(Long dataSourceConfigId, String name, String comment) {
        List<TableInfo> tables = databaseTableService.getTableList(dataSourceConfigId, name, comment);
        // 移除在 Codegen 中，已经存在的
        List<CodegenTableDO> codegenTables = codegenTableMapper.selectListByDataSourceConfigId(dataSourceConfigId);
        Set<String> existsTables = convertSet(codegenTables, CodegenTableDO::getTableName);
        tables.removeIf(table -> existsTables.contains(table.getName()));
        return BeanUtils.toBean(tables, DatabaseTableRespVO.class);
    }

}
