package cn.iocoder.yudao.module.report.service.ajreport.report;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * AJ 报表目录 Service 接口
 *
 * @author 芋道源码
 */
public interface AjReportService {

    /**
     * 创建报表：编码在未删除的报表中唯一
     *
     * @return 编号
     */
    Long createReport(@Valid AjReportSaveReqVO createReqVO);

    /**
     * 修改报表：带版本号做乐观锁；编码、类型不可修改
     */
    void updateReport(@Valid AjReportSaveReqVO updateReqVO);

    /**
     * 删除报表：报表逻辑删除；按类型连带删除大屏主表与组件、或 Excel 内容，并删除该报表编码的全部分享
     * （大屏、组件、Excel、分享均为逻辑删除，与报表在同一事务）
     */
    void deleteReport(Long id);

    /**
     * 批量删除报表，同一个事务
     */
    void deleteReportList(List<Long> ids);

    /**
     * 复制报表：复制目录和对应的大屏主表、组件或 Excel 内容；新报表的版本号由数据库默认值重置为 0
     *
     * @return 新报表编号
     */
    Long copyReport(@Valid AjReportCopyReqVO copyReqVO);

    /**
     * 获得报表
     *
     * @param id 编号
     * @return 报表；不存在返回 null
     */
    AjReportDO getReport(Long id);

    /**
     * @return 报表；不存在返回 null
     */
    AjReportDO getReportByCode(String reportCode);

    /**
     * 获得报表，并锁定报表行（SELECT ... FOR UPDATE），锁持有到调用方的事务结束
     *
     * 必须在调用方的事务内调用：大屏保存、导入用它让同一报表的写入串行执行
     *
     * @return 报表；不存在返回 null
     */
    AjReportDO getReportByCodeForUpdate(String reportCode);

    /**
     * 获得报表分页
     *
     * @param pageReqVO 分页查询
     * @return 报表分页
     */
    PageResult<AjReportDO> getReportPage(AjReportPageReqVO pageReqVO);

    /**
     * 下载次数加一，大屏导出时调用；报表不存在时忽略。不走乐观锁，不影响正在编辑的人提交
     */
    void increaseDownloadCount(String reportCode);

}
