package cn.iocoder.yudao.module.report.service.ajreport.dashboard;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardDesignReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardDesignRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardGetDataReqVO;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * AJ 大屏 Service 接口
 *
 * @author 芋道源码
 */
public interface AjDashboardService {

    /**
     * 获得大屏设计详情
     *
     * 登录入口，校验状态和可见范围。报表不存在或不是大屏时返回空对象；存在时始终带报表编号、编码、版本号，
     * content 原样返回保存的 {dashboard, widgets} JSON 串，还没保存过设计时为 null
     *
     * @param reportCode 报表编码
     * @return 大屏设计详情
     */
    AjDashboardDesignRespVO getDashboardDesign(String reportCode);

    /**
     * 匿名分享读取大屏设计：不校验登录用户的可见范围，由调用方校验分享令牌
     *
     * @param reportId 报表编号，取自校验分享令牌时确认的那张报表；不按编码再查，避免期间同编码重建后读到另一张
     * @return 大屏，结构同 {@link #getDashboardDesign(String)}；报表已不存在时返回空对象
     */
    AjDashboardDesignRespVO getDashboardForShare(Long reportId);

    /**
     * 保存大屏设计：设计器生成的 {dashboard, widgets} JSON 原样写入报表行，关联的数据集从组件读出
     *
     * 保存前校验报表存在且类型是大屏、编号与详情返回的一致；带报表版本号做乐观锁：必须带回详情里的版本号
     *
     * @param reqVO 设计内容，含报表编号和版本号
     * @return 保存后的版本号
     */
    Integer designDashboard(AjDashboardDesignReqVO reqVO);

    /**
     * 图表取数，同 AJ-Report 的 getChartData：取数走数据集，并按时间粒度补全时间轴
     *
     * 不做权限判断，由调用方负责
     *
     * @param reqVO 图表取数请求
     * @return 数据行，列由数据集决定
     */
    List<Map<String, Object>> getChartDataList(AjDashboardGetDataReqVO reqVO);

    /**
     * 匿名分享的图表取数：同 {@link #getChartDataList(AjDashboardGetDataReqVO)}，但时间轴补全的点数有上限，超过时原样返回数据
     *
     * 不做权限判断，由调用方负责
     *
     * @param reqVO 图表取数请求
     * @return 数据行，列由数据集决定
     */
    List<Map<String, Object>> getChartDataListForShare(AjDashboardGetDataReqVO reqVO);

    /**
     * 表格组件分页取数（上游跟进 UP-F23）：contextData 带 pageNo、pageSize，由数据源分页并返回真实总数，不补全时间轴
     *
     * 只允许图表类型为 widget-table；分页参数、支持的数据源类型见 {@link AjDataSetService#getDataSetDataPageWithTotal(String, Map)}。
     * 不做权限判断，由调用方负责
     *
     * @param reqVO 表格分页取数请求
     * @return 当页数据行和总数
     */
    PageResult<Map<String, Object>> getChartDataPage(AjDashboardGetDataReqVO reqVO);

    /**
     * 匿名分享的表格组件分页取数：同 {@link #getChartDataPage(AjDashboardGetDataReqVO)}，按匿名分享执行
     * （只接受数据集声明的参数和分页参数，不带后台登录身份）
     *
     * 不做权限判断，由调用方负责
     *
     * @param reqVO 表格分页取数请求
     * @return 当页数据行和总数
     */
    PageResult<Map<String, Object>> getChartDataPageForShare(AjDashboardGetDataReqVO reqVO);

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

}
