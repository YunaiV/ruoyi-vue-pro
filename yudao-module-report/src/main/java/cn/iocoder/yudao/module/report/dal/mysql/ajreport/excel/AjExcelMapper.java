package cn.iocoder.yudao.module.report.dal.mysql.ajreport.excel;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.excel.AjExcelDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * AJ Excel 报表 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AjExcelMapper extends BaseMapperX<AjExcelDO> {

    default AjExcelDO selectByReportCode(String reportCode) {
        return selectOne(AjExcelDO::getReportCode, reportCode);
    }

    default int deleteByReportCode(String reportCode) {
        return delete(AjExcelDO::getReportCode, reportCode);
    }

}
