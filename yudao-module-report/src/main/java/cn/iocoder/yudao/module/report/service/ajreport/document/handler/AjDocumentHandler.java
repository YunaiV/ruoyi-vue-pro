package cn.iocoder.yudao.module.report.service.ajreport.document.handler;

import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentDesignReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentDesignRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentImportRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.service.ajreport.document.bo.AjDocumentExportRespBO;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DOCUMENT_PRINT_UNSUPPORTED;

/**
 * AJ 数据报表的处理类接口：一种报表类型（Excel、Word、PDF）一个实现，只做该类型自己的内容校验、取数填数、导入导出。
 * 只被 AjDocumentService 调用：报表的加载、类型与访问权限校验、保存时的编号与版本号核对都在那里，
 * 它按库里报表的类型找到对应的处理类
 *
 * 取数的两个参数，各实现的含义相同：
 * restricted 受限访问：没有设计权限的登录用户、匿名分享为是。只取 set_codes 登记过的数据集，取数只接受数据集声明的参数
 * share 匿名分享：按匿名取数，不采用调用方线程里的登录身份；返回、输出的内容只含可以公开的部分
 *
 * @author 芋道源码
 */
public interface AjDocumentHandler {

    /**
     * 处理的报表类型，见 AjReportTypeEnum
     */
    String getType();

    /**
     * 校验要保存的设计：内容非空、不超长、格式正确，查询参数是 JSON 对象；查询参数的长度由请求 VO 校验，这里不重复
     */
    void validateDesign(AjDocumentDesignReqVO reqVO);

    /**
     * 预览：把数据集数据填进库里保存的内容
     *
     * @param report   报表，含内容；调用方已校验存在、类型、访问权限
     * @param setParam 请求的查询参数，可为空
     */
    AjDocumentDesignRespVO preview(AjReportDO report, String setParam, boolean restricted, boolean share);

    /**
     * 导出文件：内容同预览
     *
     * @param exportType 导出的文件格式，见 AjExcelExportTypeEnum；只导出本格式的类型可不传
     */
    AjDocumentExportRespBO export(AjReportDO report, String setParam, String exportType, boolean restricted, boolean share);

    /**
     * 打印：返回浏览器里直接打开的 PDF。默认不支持
     */
    default AjDocumentExportRespBO print(AjReportDO report, String setParam, boolean restricted, boolean share) {
        throw exception(AJ_DOCUMENT_PRINT_UNSUPPORTED);
    }

    /**
     * 导入文件：转成本类型的快照返回；只做转换，不写库、不指定目标报表
     *
     * @param fileName 文件名，可为空
     */
    AjDocumentImportRespVO importFile(byte[] content, String fileName);

    /**
     * 匿名分享的详情：默认只有报表名称、类型，不给模板原文、查询参数、数据集编码
     *
     * @param report 报表，含内容
     */
    default AjDocumentDesignRespVO getShareDetail(AjReportDO report) {
        return new AjDocumentDesignRespVO().setReportName(report.getName()).setReportType(report.getType());
    }

}
