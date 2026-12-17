package cn.iocoder.yudao.module.infra.service.db;

import com.baomidou.mybatisplus.generator.config.po.TableInfo;

import java.util.List;

/**
 * 数据库表 Service
 *
 * @author 芋道源码
 */
public interface DatabaseTableService {

    /**
     * 查询表列表，按表名称、表描述模糊匹配
     *
     * @param dataSourceConfigId 数据源配置的编号
     * @param nameLike           表名称，模糊匹配
     * @param commentLike        表描述，模糊匹配
     * @return 表列表
     */
    List<TableInfo> getTableList(Long dataSourceConfigId, String nameLike, String commentLike);

    /**
     * 按表名查询表
     *
     * @param dataSourceConfigId 数据源配置的编号
     * @param tableName          表名称
     * @return 表，不存在时为 null
     */
    TableInfo getTable(Long dataSourceConfigId, String tableName);

}
