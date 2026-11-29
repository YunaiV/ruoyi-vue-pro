package cn.iocoder.yudao.module.report.dal.mysql.ajreport.dashboard;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dashboard.AjDashboardWidgetDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * AJ 大屏组件 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AjDashboardWidgetMapper extends BaseMapperX<AjDashboardWidgetDO> {

    default List<AjDashboardWidgetDO> selectListByReportCode(String reportCode) {
        return selectList(new LambdaQueryWrapperX<AjDashboardWidgetDO>()
                .eq(AjDashboardWidgetDO::getReportCode, reportCode)
                .orderByAsc(AjDashboardWidgetDO::getSort)
                .orderByAsc(AjDashboardWidgetDO::getId));
    }

    default int deleteByReportCode(String reportCode) {
        return delete(AjDashboardWidgetDO::getReportCode, reportCode);
    }

}
