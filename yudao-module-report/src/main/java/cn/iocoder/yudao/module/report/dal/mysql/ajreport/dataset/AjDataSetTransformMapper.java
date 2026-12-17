package cn.iocoder.yudao.module.report.dal.mysql.ajreport.dataset;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetTransformDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * AJ 数据集数据转换 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AjDataSetTransformMapper extends BaseMapperX<AjDataSetTransformDO> {

    default List<AjDataSetTransformDO> selectListBySetCode(String setCode) {
        return selectList(new LambdaQueryWrapperX<AjDataSetTransformDO>()
                .eq(AjDataSetTransformDO::getSetCode, setCode)
                .orderByAsc(AjDataSetTransformDO::getSort)
                .orderByAsc(AjDataSetTransformDO::getId));
    }

    default int deleteListBySetCode(String setCode) {
        return delete(AjDataSetTransformDO::getSetCode, setCode);
    }

}
