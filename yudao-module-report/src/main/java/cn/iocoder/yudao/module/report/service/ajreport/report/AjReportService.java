package cn.iocoder.yudao.module.report.service.ajreport.report;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

/**
 * AJ 报表 Service 接口
 *
 * @author 芋道源码
 */
public interface AjReportService {

    /**
     * 新增报表
     *
     * @param createReqVO 创建信息
     * @param types 允许的报表类型
     * @return 编号
     */
    Long createReport(@Valid AjReportSaveReqVO createReqVO, Collection<String> types);

    /**
     * 更新报表的基本信息、可见范围
     *
     * @param updateReqVO 更新信息
     * @param types 允许的报表类型
     */
    void updateReport(@Valid AjReportSaveReqVO updateReqVO, Collection<String> types);

    /**
     * 删除报表，并撤销它的全部分享
     *
     * @param id 编号
     * @param types 允许的报表类型
     */
    void deleteReport(Long id, Collection<String> types);

    /**
     * 批量删除报表
     *
     * @param ids 编号数组
     * @param types 允许的报表类型
     */
    void deleteReportList(List<Long> ids, Collection<String> types);

    /**
     * 复制报表
     *
     * @param copyReqVO 复制信息
     * @param types 允许的报表类型
     * @return 新报表编号
     */
    Long copyReport(@Valid AjReportCopyReqVO copyReqVO, Collection<String> types);

    /**
     * 查询报表的元数据（不含设计内容）
     *
     * @param id 编号
     * @param types 允许的报表类型
     * @return 报表
     */
    AjReportDO getReport(Long id, Collection<String> types);

    /**
     * 按编码查询报表的元数据（不含设计内容），不限类型
     *
     * @param reportCode 报表编码
     * @return 报表
     */
    AjReportDO getReportByCode(String reportCode);

    /**
     * 查询报表，含设计内容
     *
     * @param id 编号
     * @param type 报表类型
     * @return 报表
     */
    AjReportDO getReportWithContent(Long id, String type);

    /**
     * 按编码和类型查询报表，含设计内容：一次查询，类型不符时取不到，不会读其它类型报表的内容
     *
     * @param reportCode 报表编码
     * @param type 报表类型
     * @return 报表
     */
    AjReportDO getReportWithContentByCode(String reportCode, String type);

    /**
     * 查询报表分页
     *
     * @param pageReqVO 分页查询
     * @param types 允许的报表类型
     * @return 报表分页（只含列表展示的列）
     */
    PageResult<AjReportDO> getReportPage(AjReportPageReqVO pageReqVO, Collection<String> types);

    /**
     * 保存设计内容
     *
     * @param id 编号
     * @param type 报表类型
     * @param version 打开设计器时拿到的版本号
     * @param updateObj 要写入的列
     * @return 保存后的版本号
     */
    Integer updateReportContent(Long id, String type, Integer version, AjReportDO updateObj);

    /**
     * 大屏下载次数加一
     *
     * @param reportCode 报表编码
     */
    void updateReportDownloadCountIncr(String reportCode);

    /**
     * 校验当前登录用户在报表的可见范围内
     *
     * @param report 报表
     */
    void validateReportReadable(AjReportDO report);

    /**
     * 校验当前登录用户可以查看报表
     *
     * @param report 报表
     * @return 当前用户是否有该报表所属功能域的设计权限
     */
    boolean validateReportViewable(AjReportDO report);

}
