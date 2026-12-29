package cn.iocoder.yudao.module.lms.dal.mysql.study;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditRecordPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditSummaryPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsCreditRecordDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * LMS 学分流水 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsCreditRecordMapper extends BaseMapperX<LmsCreditRecordDO> {

    default PageResult<LmsCreditRecordDO> selectPage(LmsCreditRecordPageReqVO reqVO, Collection<Long> userIds, Collection<Long> deptIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsCreditRecordDO>()
                .eqIfPresent(LmsCreditRecordDO::getUserId, reqVO.getUserId())
                .inIfPresent(LmsCreditRecordDO::getUserId, userIds)
                .inIfPresent(LmsCreditRecordDO::getDeptId, deptIds)
                .eqIfPresent(LmsCreditRecordDO::getCreditYear, reqVO.getCreditYear())
                .eqIfPresent(LmsCreditRecordDO::getBizType, reqVO.getBizType())
                .orderByDesc(LmsCreditRecordDO::getId));
    }

    default LmsCreditRecordDO selectByUserIdAndBizKey(Long userId, String bizKey) {
        return selectOne(LmsCreditRecordDO::getUserId, userId, LmsCreditRecordDO::getBizKey, bizKey);
    }

    default List<LmsCreditRecordDO> selectListByUserIdAndCreditYear(Long userId, Integer creditYear) {
        return selectList(new LambdaQueryWrapperX<LmsCreditRecordDO>()
                .eq(LmsCreditRecordDO::getUserId, userId)
                .eq(LmsCreditRecordDO::getCreditYear, creditYear)
                .orderByDesc(LmsCreditRecordDO::getId));
    }

    /**
     * 按用户汇总年度学分分页
     *
     * @param reqVO   分页查询
     * @param userIds 用户编号；null 表示全部，不允许为空集合
     * @param deptIds 部门编号；null 表示全部，不允许为空集合
     * @return 汇总分页，只有 userId、credit 字段
     */
    default PageResult<LmsCreditRecordDO> selectPageGroupByUserId(LmsCreditSummaryPageReqVO reqVO, Collection<Long> userIds,
                                                                  Collection<Long> deptIds) {
        return selectPage(reqVO, new QueryWrapper<LmsCreditRecordDO>()
                .select("user_id", "SUM(credit) AS credit")
                .eq("credit_year", reqVO.getCreditYear())
                .in(userIds != null, "user_id", userIds)
                .in(deptIds != null, "dept_id", deptIds)
                .groupBy("user_id")
                .orderByAsc("user_id"));
    }

}
