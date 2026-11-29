package cn.iocoder.yudao.module.report.dal.mysql.ajreport.dataset;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetPageReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * AJ 数据集 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AjDataSetMapper extends BaseMapperX<AjDataSetDO> {

    default PageResult<AjDataSetDO> selectPage(AjDataSetPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AjDataSetDO>()
                .likeIfPresent(AjDataSetDO::getCode, reqVO.getCode())
                .likeIfPresent(AjDataSetDO::getName, reqVO.getName())
                .eqIfPresent(AjDataSetDO::getSourceCode, reqVO.getSourceCode())
                .eqIfPresent(AjDataSetDO::getType, reqVO.getType())
                .orderByDesc(AjDataSetDO::getUpdateTime)
                .orderByDesc(AjDataSetDO::getId));
    }

    default AjDataSetDO selectByCode(String code) {
        return selectOne(AjDataSetDO::getCode, code);
    }

    default List<AjDataSetDO> selectListByCodes(Collection<String> codes) {
        return selectList(AjDataSetDO::getCode, codes);
    }

    default List<AjDataSetDO> selectListByStatus(Integer status) {
        return selectList(new LambdaQueryWrapperX<AjDataSetDO>()
                .eq(AjDataSetDO::getStatus, status)
                .orderByDesc(AjDataSetDO::getUpdateTime)
                .orderByDesc(AjDataSetDO::getId));
    }

    default int updateForSave(AjDataSetDO dataSet) {
        return update(dataSet, new LambdaUpdateWrapper<AjDataSetDO>().eq(AjDataSetDO::getId, dataSet.getId())
                .set(dataSet.getDescription() == null, AjDataSetDO::getDescription, null)
                .set(dataSet.getSourceCode() == null, AjDataSetDO::getSourceCode, null)
                .set(dataSet.getQuery() == null, AjDataSetDO::getQuery, null)
                .set(dataSet.getSampleResult() == null, AjDataSetDO::getSampleResult, null));
    }

}
