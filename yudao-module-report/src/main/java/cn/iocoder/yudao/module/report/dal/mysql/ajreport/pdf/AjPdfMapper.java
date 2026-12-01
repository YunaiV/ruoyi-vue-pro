package cn.iocoder.yudao.module.report.dal.mysql.ajreport.pdf;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.pdf.AjPdfDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * AJ PDF 报表 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AjPdfMapper extends BaseMapperX<AjPdfDO> {

    default AjPdfDO selectByReportCode(String reportCode) {
        return selectOne(AjPdfDO::getReportCode, reportCode);
    }

    default int deleteByReportCode(String reportCode) {
        return delete(AjPdfDO::getReportCode, reportCode);
    }

}
