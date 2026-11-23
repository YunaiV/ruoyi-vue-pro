package cn.iocoder.yudao.module.report.service.ajreport.dashboard;

import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardChartReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardObjectVO;
import com.alibaba.fastjson.JSONObject;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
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
     * @return 数据行
     */
    // TODO @AI：List<JSONObject> 可以返回对象么？JSONObject 去掉？
    List<JSONObject> getChartData(AjDashboardChartReqVO reqVO);

    /**
     * 导出大屏 ZIP，并把下载次数加一
     *
     * @param reportCode  报表编码
     * @param showDataSet 0 不含数据集（组件的 dataType 置为 staticData），其他含数据集定义
     * @return ZIP 内容
     */
    // TODO @AI：可以返回结果？然后 controller  export？先奥伦；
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
     * 按图表类型选择数据策略，转换取数结果，同 AJ-Report 的 getTarget(type).transform(...)
     *
     * 源的取数接口并不调用它（直接返回数据行），这里保留作为扩展点
     *
     * @param reqVO 取数请求，chartType 必填
     * @param data  取数结果
     */
    // TODO @AI：data 入参可以是对象么？Object 可以是对象么？
    Object transformChartData(AjDashboardChartReqVO reqVO, List<JSONObject> data);

}
