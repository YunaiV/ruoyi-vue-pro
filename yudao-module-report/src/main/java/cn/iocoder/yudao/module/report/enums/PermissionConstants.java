package cn.iocoder.yudao.module.report.enums;

/**
 * 报表模块的权限标识常量
 *
 * 只收录业务代码中动态校验的权限标识，与菜单配置的权限标识保持一致；接口上的 {@code @PreAuthorize} 仍直接书写权限标识
 *
 * @author 芋道源码
 */
public interface PermissionConstants {

    /**
     * UReport2 查看权限：查看报表列表，预览、打印、导出已保存的报表
     *
     * 对应 [报表管理 -> UReport2 报表] 菜单
     */
    String UREPORT2_QUERY = "report:ureport:query";
    /**
     * UReport2 设计权限：新建、设计、保存、删除报表，配置数据源；同时包含查看权限的全部功能
     *
     * 对应 [报表管理 -> UReport2 报表 -> 报表设计] 按钮
     */
    String UREPORT2_DESIGN = "report:ureport:design";

    /**
     * AJ 数据源修改权限：详情接口据此决定是否返回请求头、请求体等连接配置（编辑需要）
     *
     * 对应 [报表管理 -> AJ 报表 -> 数据源 -> 修改] 按钮
     */
    // TODO @AI：report:aj:xx:yy 多一层；
    String AJ_DATA_SOURCE_UPDATE = "report:aj-data-source:update";

    /**
     * AJ 数据集脚本权限：新增、修改、复制含 JS/Groovy 脚本的数据集，测试预览未保存的脚本，校验参数
     *
     * 对应 [报表管理 -> AJ 报表 -> 数据集 -> 脚本] 按钮
     */
    // TODO @AI：report:aj:xx:yy 多一层；
    String AJ_DATA_SET_SCRIPT = "report:aj-data-set:script";

}
