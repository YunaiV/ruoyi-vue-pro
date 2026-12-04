package cn.iocoder.yudao.module.report.enums;

/**
 * 报表模块的权限标识常量
 *
 * 只收录业务代码中动态校验的权限标识，与菜单配置的权限标识保持一致；接口上的 {@code @PreAuthorize} 仍直接书写权限标识
 *
 * AJ-Report 的权限标识统一为 report:aj:模块:动作 格式（迁移计划 D10），与菜单按钮、前端常量、接口注解一致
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
    String AJ_DATA_SOURCE_UPDATE = "report:aj:data-source:update";

    /**
     * AJ 数据集查询权限：导出大屏的完整包（附带数据集定义 dataset.json）需要
     *
     * 对应 [报表管理 -> AJ 报表 -> 数据集 -> 查询] 按钮
     */
    String AJ_DATA_SET_QUERY = "report:aj:data-set:query";
    /**
     * AJ 数据集新增权限：导入大屏时，导入文件带有数据集定义需要
     *
     * 对应 [报表管理 -> AJ 报表 -> 数据集 -> 新增] 按钮
     */
    String AJ_DATA_SET_CREATE = "report:aj:data-set:create";
    /**
     * AJ 数据集修改权限：没有脚本权限的人修改已有数据集时，脚本未改动的测试预览需要
     *
     * 对应 [报表管理 -> AJ 报表 -> 数据集 -> 修改] 按钮
     */
    String AJ_DATA_SET_UPDATE = "report:aj:data-set:update";
    /**
     * AJ 数据集脚本权限：新增、修改、复制含 JS/Groovy 脚本的数据集，测试预览未保存的脚本，校验参数；
     * 导入大屏时，导入的数据集定义含 JS、Groovy 脚本也需要
     *
     * 对应 [报表管理 -> AJ 报表 -> 数据集 -> 脚本] 按钮
     */
    String AJ_DATA_SET_SCRIPT = "report:aj:data-set:script";

    /**
     * AJ 大屏分享权限：创建大屏报表的分享
     *
     * 对应 [报表管理 -> AJ 报表 -> 大屏报表 -> 分享] 按钮
     */
    String AJ_DASHBOARD_SHARE = "report:aj:dashboard:share";
    /**
     * AJ 大屏设计权限：保存大屏设计；有它的人取数时不限定在大屏已登记的数据集内（设计器要预览未保存的组件）
     *
     * 对应 [报表管理 -> AJ 报表 -> 大屏报表 -> 设计] 按钮
     */
    String AJ_DASHBOARD_DESIGN = "report:aj:dashboard:design";
    /**
     * AJ 数据报表（Excel、Word、PDF）分享权限：创建数据报表的分享
     *
     * 对应 [报表管理 -> AJ 报表 -> 数据报表 -> 分享] 按钮
     */
    String AJ_DOCUMENT_SHARE = "report:aj:document:share";
    /**
     * AJ 数据报表（Excel、Word、PDF）设计权限：保存设计、文件转换
     *
     * 对应 [报表管理 -> AJ 报表 -> 数据报表 -> 设计] 按钮
     */
    String AJ_DOCUMENT_DESIGN = "report:aj:document:design";
    /**
     * AJ 数据报表（Excel、Word、PDF）查看权限
     *
     * 对应 [报表管理 -> AJ 报表 -> 数据报表 -> 查看] 按钮
     */
    String AJ_DOCUMENT_QUERY = "report:aj:document:query";
    /**
     * AJ 大屏查看权限
     *
     * 对应 [报表管理 -> AJ 报表 -> 大屏报表 -> 查看] 按钮
     */
    String AJ_DASHBOARD_QUERY = "report:aj:dashboard:query";
    /**
     * AJ 打印模板分享权限：创建打印模板的分享
     *
     * 对应 [报表管理 -> AJ 报表 -> 打印模板 -> 分享] 按钮
     */
    String AJ_PRINT_SHARE = "report:aj:print:share";

}
