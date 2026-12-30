package cn.iocoder.yudao.module.exam.dal.mysql.bank;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.QueryWrapperX;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.document.ExamBankDocumentPageReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDocumentDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 题库参考资料 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamBankDocumentMapper extends BaseMapperX<ExamBankDocumentDO> {

    default PageResult<ExamBankDocumentDO> selectPage(ExamBankDocumentPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ExamBankDocumentDO>()
                .eqIfPresent(ExamBankDocumentDO::getBankId, reqVO.getBankId())
                .eqIfPresent(ExamBankDocumentDO::getStatus, reqVO.getStatus())
                .and(StrUtil.isNotBlank(reqVO.getKeyword()), wrapper -> wrapper
                        .like(ExamBankDocumentDO::getTitle, reqVO.getKeyword())
                        .or().like(ExamBankDocumentDO::getContent, reqVO.getKeyword()))
                .orderByAsc(ExamBankDocumentDO::getSort)
                .orderByDesc(ExamBankDocumentDO::getId));
    }

    default List<ExamBankDocumentDO> selectListByBankIdAndStatusAndKeyword(Long bankId, Integer status,
                                                                           String keyword) {
        return selectList(new LambdaQueryWrapperX<ExamBankDocumentDO>()
                .eq(ExamBankDocumentDO::getBankId, bankId)
                .eq(ExamBankDocumentDO::getStatus, status)
                .and(StrUtil.isNotBlank(keyword), wrapper -> wrapper
                        .like(ExamBankDocumentDO::getTitle, keyword)
                        .or().like(ExamBankDocumentDO::getContent, keyword))
                .orderByAsc(ExamBankDocumentDO::getSort)
                .orderByDesc(ExamBankDocumentDO::getId));
    }

    default Long selectCountByBankId(Long bankId) {
        return selectCount(ExamBankDocumentDO::getBankId, bankId);
    }

    default int updateForSave(ExamBankDocumentDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapperX<ExamBankDocumentDO>()
                .eq(ExamBankDocumentDO::getId, updateObj.getId())
                .setNullIfAbsent(ExamBankDocumentDO::getFileUrl, updateObj.getFileUrl())
                .setNullIfAbsent(ExamBankDocumentDO::getFileName, updateObj.getFileName())
                .setNullIfAbsent(ExamBankDocumentDO::getContent, updateObj.getContent()));
    }

    default Map<Long, Long> selectCountMapByBankIds(Collection<Long> bankIds, Integer status) {
        List<Map<String, Object>> result = selectMaps(new QueryWrapperX<ExamBankDocumentDO>()
                .eqIfPresent("status", status)
                .select("bank_id, COUNT(id) AS total_count")
                .in("bank_id", bankIds)
                .groupBy("bank_id"));
        return convertMap(result, row -> MapUtil.getLong(row, "bank_id"),
                row -> MapUtil.getLong(row, "total_count", 0L));
    }

}
