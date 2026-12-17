package cn.iocoder.yudao.module.report.dal.mysql.ajreport.share;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjSharePageReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * AJ 报表分享 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AjShareMapper extends BaseMapperX<AjShareDO> {

    default PageResult<AjShareDO> selectPage(AjSharePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AjShareDO>()
                .eqIfPresent(AjShareDO::getCode, reqVO.getCode())
                .likeIfPresent(AjShareDO::getReportCode, reqVO.getReportCode())
                .likeIfPresent(AjShareDO::getReportName, reqVO.getReportName())
                .eqIfPresent(AjShareDO::getValidDays, reqVO.getValidDays())
                .orderByDesc(AjShareDO::getCreateTime)
                .orderByDesc(AjShareDO::getId));
    }

    default AjShareDO selectByCode(String code) {
        return selectOne(AjShareDO::getCode, code);
    }

    default int deleteListByReportCode(String reportCode) {
        return delete(AjShareDO::getReportCode, reportCode);
    }

    /**
     * 统计分享编码的使用次数，包含已删除的分享、所有租户的分享：分享编码全局唯一、不复用，创建时查重用
     */
    @Select("SELECT COUNT(*) FROM report_aj_share WHERE code = #{code}")
    @InterceptorIgnore(tenantLine = "true")
    Long selectCountByCodeIncludeDeleted(@Param("code") String code);

}
