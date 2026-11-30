package cn.iocoder.yudao.module.report.service.ajreport.excel;

import cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo.AjExcelReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo.AjExcelRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.excel.AjExcelDO;
import cn.iocoder.yudao.module.report.service.ajreport.excel.bo.AjExcelExportBO;

/**
 * AJ Excel 报表 Service 接口，移植自 AJ-Report 的 ReportExcelService
 *
 * @author 芋道源码
 */
public interface AjExcelService {

    /**
     * 按报表编码读取 Excel 报表内容，管理端和匿名分享共用；不做权限判断，由调用方负责
     *
     * @param reportCode 报表编码
     * @return 内容；还没保存过内容时返回 null（同 AJ-Report）
     */
    AjExcelDO getExcel(String reportCode);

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
     * 数据集编码与工作簿以库里保存的为准，请求里只取 setParam（null、空白时用库里保存的，非空含 {} 时用请求的）
     *
     * @param reqVO 请求
     * @return 展开后的工作簿（content）、本次使用的查询参数（setParam）等
     */
    AjExcelRespVO previewExcel(AjExcelReqVO reqVO);

    /**
     * 导入 xlsx：用 POI 读取上传的文件，直接转成 Univer 工作簿快照返回；只做转换，不写库，
     * 设计器把快照载入表格后，用户点保存才落库（上游跟进 AF.24）
     *
     * @param content xlsx 文件内容
     * @return 快照的 JSON 字符串
     */
    String importExcel(byte[] content);

    /**
     * 导出 Excel（xlsx）、PDF 或 Word（docx）
     *
     * 只用请求的 setParam，为空时不带查询参数，不回退库里保存的（同源）
     *
     * @param reqVO 请求，取 reportCode、setParam、exportType
     * @return 文件
     */
    AjExcelExportBO exportExcel(AjExcelReqVO reqVO);

    /**
     * 删除报表的 Excel 内容（逻辑删除），删除报表时调用
     *
     * @param reportCode 报表编码
     */
    void deleteExcelByReportCode(String reportCode);

    /**
     * 复制 Excel 内容到新报表，复制报表时调用；编号、版本号、审计字段由新增重新生成
     *
     * @param sourceReportCode 源报表编码
     * @param targetReportCode 新报表编码
     */
    void copyExcel(String sourceReportCode, String targetReportCode);

    /**
     * 匿名分享：预览，不做权限判断，由调用方校验访问令牌。数据集编码与工作簿只用库里保存的（模板里引用了未登记在 set_codes 中的数据集时，不展开），
     * setParam 是访问者提交的查询参数 JSON 字符串，可为空
     *
     * @param reportCode 报表编码
     * @param setParam   查询参数 JSON，可为空
     * @return 预览结果
     */
    AjExcelRespVO previewExcelForShare(String reportCode, String setParam);

    /**
     * 匿名分享：导出，不做权限判断。数据集范围同上，setParam 缺省规则同 {@link #exportExcel}
     *
     * @param reportCode 报表编码
     * @param setParam   查询参数 JSON，可为空
     * @param exportType 导出类型，见 {@link cn.iocoder.yudao.module.report.enums.ajreport.excel.AjExcelExportTypeEnum}
     * @return 文件内容和文件名
     */
    AjExcelExportBO exportExcelForShare(String reportCode, String setParam, String exportType);

}
