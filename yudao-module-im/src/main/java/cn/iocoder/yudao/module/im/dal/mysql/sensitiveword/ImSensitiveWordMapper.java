package cn.iocoder.yudao.module.im.dal.mysql.sensitiveword;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.im.controller.admin.manager.sensitiveword.vo.ImSensitiveWordPageReqVO;
import cn.iocoder.yudao.module.im.dal.dataobject.sensitiveword.ImSensitiveWordDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * IM 敏感词 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ImSensitiveWordMapper extends BaseMapperX<ImSensitiveWordDO> {

    default PageResult<ImSensitiveWordDO> selectPage(ImSensitiveWordPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ImSensitiveWordDO>()
                .likeIfPresent(ImSensitiveWordDO::getWord, reqVO.getWord())
                .eqIfPresent(ImSensitiveWordDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ImSensitiveWordDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ImSensitiveWordDO::getId));
    }

    default List<ImSensitiveWordDO> selectListByStatus(Integer status) {
        return selectList(new LambdaQueryWrapperX<ImSensitiveWordDO>()
                .eq(ImSensitiveWordDO::getStatus, status));
    }

    default ImSensitiveWordDO selectByWord(String word) {
        return selectOne(ImSensitiveWordDO::getWord, word);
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
    @Select("SELECT MAX(update_time) FROM im_sensitive_word")
    LocalDateTime selectMaxUpdateTime(@Param("tenantId") Long tenantId);

}
