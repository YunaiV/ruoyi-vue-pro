package cn.iocoder.yudao.module.report.service.ajreport.dashboard;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardChartReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardObjectVO;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * AJ 大屏 Service 接口
 *
 * @author 芋道源码
 */
public interface AjDashboardService {

    /**
     * 查询大屏详情，同 AJ-Report 的 getDetail
     *
     * 不校验报表目录：报表目录里没有该编码、或大屏主表还没有记录时，都返回一个所有属性为 null 的空对象
     *
     * @param reportCode 报表编码
     */
    AjDashboardObjectVO getDashboard(String reportCode);

    /**
     * 保存大屏设计：更新或新建主记录，先逻辑删除该报表的全部组件再插入，同一个事务
     *
     * 保存前锁定报表行，并校验报表存在且类型是大屏；带主表版本号做乐观锁：首次保存版本号为空，之后必须带回详情里的版本号
     *
     * @return 保存后的版本号，设计器用它继续保存
     */
    Integer saveDashboard(AjDashboardObjectVO objectVO);

    /**
     * 图表取数，同 AJ-Report 的 getChartData：取数走数据集，并按时间粒度补全时间轴
     *
     * 不做权限判断，由调用方负责
     *
     * @return 数据行：列名 -> 值，列由数据集决定
     */
    List<Map<String, Object>> getChartDataList(AjDashboardChartReqVO reqVO);

    /**
     * 匿名分享的图表取数：同 {@link #getChartDataList(AjDashboardChartReqVO)}，但时间轴补全的点数有上限，超过时原样返回数据
     *
     * 不做权限判断，由调用方负责
     *
     * @return 数据行：列名 -> 值，列由数据集决定
     */
    List<Map<String, Object>> getChartDataListForShare(AjDashboardChartReqVO reqVO);

    /**
     * 表格组件分页取数（上游跟进 UP-F23）：contextData 带 pageNo、pageSize，由数据源分页并返回真实总数，不补全时间轴
     *
     * 只允许图表类型为 widget-table；分页参数、支持的数据源类型见 {@link AjDataSetService#getDataSetDataPageWithTotal(String, Map)}。
     * 不做权限判断，由调用方负责
     *
     * @return 当页数据行和总数
     */
    PageResult<Map<String, Object>> getChartDataPage(AjDashboardChartReqVO reqVO);

    /**
     * 匿名分享的表格组件分页取数：同 {@link #getChartDataPage(AjDashboardChartReqVO)}，按匿名分享执行
     * （只接受数据集声明的参数和分页参数，不带后台登录身份）
     *
     * 不做权限判断，由调用方负责
     *
     * @return 当页数据行和总数
     */
    PageResult<Map<String, Object>> getChartDataPageForShare(AjDashboardChartReqVO reqVO);

    /**
     * 导出大屏 ZIP，并把下载次数加一
     *
     * @param reportCode  报表编码
     * @param showDataSet 导出方式，枚举 {@link cn.iocoder.yudao.module.report.enums.ajreport.dashboard.AjDashboardExportTypeEnum}：
     *                    0 不含数据集（组件的 dataType 置为 staticData），1 或空含数据集（保留引用，不带定义），
     *                    2 完整包（附带数据集定义 dataset.json，需要数据集查询权限）；其他取值拒绝
     * @return ZIP 内容
     */
    byte[] exportDashboard(String reportCode, Integer showDataSet);

    /**
     * 导入大屏 ZIP，覆盖指定报表的设计
     *
     * @param reportCode 目标报表编码
     * @param file       ZIP 文件
     */
    void importDashboard(String reportCode, MultipartFile file);

    /**
     * 获得该报表已保存组件引用的数据集编码，解析组件 data JSON 里的 setCode
     *
     * @param reportCode 报表编码
     * @return 数据集编码；没有则为空集合
     */
    Set<String> getReferencedSetCodes(String reportCode);

    /**
     * 删除报表的大屏主记录和全部组件（逻辑删除），删除报表时调用
     *
     * @param reportCode 报表编码
     */
    void deleteDashboardByReportCode(String reportCode);

    /**
     * 复制大屏主记录和全部组件到新报表，复制报表时调用；编号、版本号、审计字段由新增重新生成
     *
     * @param sourceReportCode 源报表编码
     * @param targetReportCode 新报表编码
     */
    void copyDashboard(String sourceReportCode, String targetReportCode);

}
