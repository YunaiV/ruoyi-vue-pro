package cn.iocoder.yudao.module.report.dal.mysql.ajreport.word;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.word.AjWordDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * AJ Word 报表 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AjWordMapper extends BaseMapperX<AjWordDO> {

    default AjWordDO selectByReportCode(String reportCode) {
        return selectOne(AjWordDO::getReportCode, reportCode);
    }

    default int deleteByReportCode(String reportCode) {
        return delete(AjWordDO::getReportCode, reportCode);
    }

}
