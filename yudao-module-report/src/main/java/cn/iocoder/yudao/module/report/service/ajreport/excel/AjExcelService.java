package cn.iocoder.yudao.module.report.service.ajreport.excel;

import cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo.AjExcelReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo.AjExcelRespVO;

/**
 * AJ Excel 报表 Service 接口，移植自 AJ-Report 的 ReportExcelService
 *
 * @author 芋道源码
 */
public interface AjExcelService {

    /**
     * 按报表编码读取 Excel 报表内容
     *
     * @param reportCode 报表编码
     * @return 内容；还没保存过内容时返回 null（同 AJ-Report）
     */
    AjExcelRespVO getExcel(String reportCode);

    /**
     * 保存 Excel 报表内容：按 reportCode 新增或更新（AJ-Report 的 POST 新增、PUT 更新合并）
     *
     * 保存前锁定报表行，并校验报表存在且类型是 Excel；带版本号做乐观锁：首次保存版本号为空，之后必须带回详情里的版本号
     *
     * @param reqVO 请求，取 reportCode、setCodes、setParam、content、version
     * @return 保存后的版本号，设计器用它继续保存
     */
    Integer saveExcel(AjExcelReqVO reqVO);

    /**
     * 预览：把数据集数据展开进表格
     *
     * 数据集编码与工作簿以库里保存的为准，请求里只取 setParam（为空时用库里保存的）
     *
     * @param reqVO 请求
     * @return 展开后的工作簿（content）、本次使用的查询参数（setParam）等
     */
    AjExcelRespVO previewExcel(AjExcelReqVO reqVO);

    /**
     * 导出 Excel（xlsx）或 PDF
     *
     * @param reqVO 请求，取 reportCode、setParam、exportType
     * @return 文件
     */
    AjExcelExportBO exportExcel(AjExcelReqVO reqVO);

    // ========== 供分享模块使用，匿名访问，不做权限判断 ==========

    // TODO @AI：“// ========== 供分享模块使用，匿名访问，不做权限判断 ==========” 是不是去掉！

    /**
     * 匿名分享：读取 Excel 报表内容，同管理端 get；不返回编号、版本、审计人等内部字段
     *
     * @param reportCode 报表编码
     * @return 内容；还没保存过内容时返回 null
     */
    AjExcelRespVO getExcelForShare(String reportCode);

    /**
     * 匿名分享：预览。数据集编码与工作簿只用库里保存的（模板里引用了未登记在 set_codes 中的数据集时，不展开），
     * setParam 是访问者提交的查询参数 JSON 字符串，可为空
     *
     * @param reportCode 报表编码
     * @param setParam   查询参数 JSON，可为空
     * @return 预览结果
     */
    AjExcelRespVO previewExcelForShare(String reportCode, String setParam);

    /**
     * 匿名分享：导出。同上，exportType 照 AJ-Report 取值
     *
     * @param reportCode 报表编码
     * @param setParam   查询参数 JSON，可为空
     * @param exportType gaea_template_excel、gaea_template_pdf
     * @return 文件内容和文件名
     */
    AjExcelExportBO exportExcelForShare(String reportCode, String setParam, String exportType);

}
