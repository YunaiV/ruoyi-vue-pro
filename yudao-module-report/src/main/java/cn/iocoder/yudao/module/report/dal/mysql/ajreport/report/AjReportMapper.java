package cn.iocoder.yudao.module.report.dal.mysql.ajreport.report;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportPageReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * AJ 报表目录 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AjReportMapper extends BaseMapperX<AjReportDO> {

    default PageResult<AjReportDO> selectPage(AjReportPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AjReportDO>()
                .likeIfPresent(AjReportDO::getName, reqVO.getName())
                .likeIfPresent(AjReportDO::getAuthor, reqVO.getAuthor())
                .likeIfPresent(AjReportDO::getCode, reqVO.getCode())
                .eqIfPresent(AjReportDO::getType, reqVO.getType())
                .orderByDesc(AjReportDO::getUpdateTime)
                .orderByDesc(AjReportDO::getId));
    }

    default AjReportDO selectByCode(String code) {
        return selectOne(AjReportDO::getCode, code);
    }


    // TODO @AI：incr 方法，更符合项目的风格噢。
    default int increaseDownloadCount(String code) {
        return update(null, new LambdaUpdateWrapper<AjReportDO>()
                .eq(AjReportDO::getCode, code)
                .setSql("download_count = COALESCE(download_count, 0) + 1, update_time = update_time"));
    }

}
