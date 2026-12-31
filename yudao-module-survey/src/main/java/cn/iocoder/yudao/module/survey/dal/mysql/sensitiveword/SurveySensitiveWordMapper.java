package cn.iocoder.yudao.module.survey.dal.mysql.sensitiveword;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.survey.controller.admin.sensitiveword.vo.SurveySensitiveWordPageReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.sensitiveword.SurveySensitiveWordDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 问卷敏感词 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface SurveySensitiveWordMapper extends BaseMapperX<SurveySensitiveWordDO> {

    default PageResult<SurveySensitiveWordDO> selectPage(SurveySensitiveWordPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<SurveySensitiveWordDO>()
                .likeIfPresent(SurveySensitiveWordDO::getWord, reqVO.getWord())
                .eqIfPresent(SurveySensitiveWordDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(SurveySensitiveWordDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(SurveySensitiveWordDO::getId));
    }

    default List<SurveySensitiveWordDO> selectListByStatus(Integer status) {
        return selectList(SurveySensitiveWordDO::getStatus, status);
    }

    default SurveySensitiveWordDO selectByWord(String word) {
        return selectOne(SurveySensitiveWordDO::getWord, word);
    }

    /**
     * 查询敏感词表最大的 update_time，用来判断词库有没有变化
     * <p>
     * 手写 SQL 没有 deleted 条件，已逻辑删除的行也参与取最大值。
     * tenantId 不出现在 SQL 里，租户条件由租户插件按当前租户上下文追加
     *
     * @param tenantId 租户编号；不参与 SQL
     * @return 最大的 update_time；表里没有数据时返回 null
     */
    @Select("SELECT MAX(update_time) FROM survey_sensitive_word")
    LocalDateTime selectMaxUpdateTime(@Param("tenantId") Long tenantId);

}
