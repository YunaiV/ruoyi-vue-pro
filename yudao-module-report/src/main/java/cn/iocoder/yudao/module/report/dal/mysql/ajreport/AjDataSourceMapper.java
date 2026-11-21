package cn.iocoder.yudao.module.report.dal.mysql.ajreport;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourcePageReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.AjDataSourceDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * AJ 数据源 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AjDataSourceMapper extends BaseMapperX<AjDataSourceDO> {

    default PageResult<AjDataSourceDO> selectPage(AjDataSourcePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AjDataSourceDO>()
                .likeIfPresent(AjDataSourceDO::getCode, reqVO.getCode())
                .likeIfPresent(AjDataSourceDO::getName, reqVO.getName())
                .eqIfPresent(AjDataSourceDO::getType, reqVO.getType())
                .orderByDesc(AjDataSourceDO::getUpdateTime)
                .orderByDesc(AjDataSourceDO::getId));
    }

    default AjDataSourceDO selectByCode(String code) {
        return selectOne(AjDataSourceDO::getCode, code);
    }

    // TODO @AI：是不是不用只返回指定字段？默认都返回，然后 controller 返回给 vo 去过滤噢；按照项目的风格哈；
    default List<AjDataSourceDO> selectListByStatus(Integer status) {
        return selectList(new LambdaQueryWrapperX<AjDataSourceDO>()
                .select(AjDataSourceDO::getId, AjDataSourceDO::getCode, AjDataSourceDO::getName, AjDataSourceDO::getType)
                .eq(AjDataSourceDO::getStatus, status)
                .orderByDesc(AjDataSourceDO::getUpdateTime)
                .orderByDesc(AjDataSourceDO::getId));
    }

}
