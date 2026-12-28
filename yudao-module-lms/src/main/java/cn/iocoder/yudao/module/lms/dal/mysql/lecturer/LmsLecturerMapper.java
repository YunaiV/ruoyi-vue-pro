package cn.iocoder.yudao.module.lms.dal.mysql.lecturer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.lecturer.vo.LmsLecturerPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * LMS 讲师 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsLecturerMapper extends BaseMapperX<LmsLecturerDO> {

    default PageResult<LmsLecturerDO> selectPage(LmsLecturerPageReqVO reqVO) {
        LambdaQueryWrapperX<LmsLecturerDO> query = new LambdaQueryWrapperX<LmsLecturerDO>()
                .likeIfPresent(LmsLecturerDO::getName, reqVO.getName())
                .eqIfPresent(LmsLecturerDO::getStatus, reqVO.getStatus());
        query.isNull(Boolean.TRUE.equals(reqVO.getExternal()), LmsLecturerDO::getUserId)
                .isNotNull(Boolean.FALSE.equals(reqVO.getExternal()), LmsLecturerDO::getUserId)
                .orderByAsc(LmsLecturerDO::getSort)
                .orderByDesc(LmsLecturerDO::getId);
        return selectPage(reqVO, query);
    }

    default List<LmsLecturerDO> selectListByStatus(Integer status) {
        return selectList(new LambdaQueryWrapperX<LmsLecturerDO>()
                .eqIfPresent(LmsLecturerDO::getStatus, status)
                .orderByAsc(LmsLecturerDO::getSort)
                .orderByDesc(LmsLecturerDO::getId));
    }

    default List<LmsLecturerDO> selectListByUserId(Long userId) {
        return selectList(LmsLecturerDO::getUserId, userId);
    }

    default LmsLecturerDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(LmsLecturerDO::getId, id);
    }

    default int updateForSave(LmsLecturerDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<LmsLecturerDO>()
                .eq(LmsLecturerDO::getId, updateObj.getId())
                .set(updateObj.getUserId() == null, LmsLecturerDO::getUserId, null, JDBC_TYPE_BIGINT));
    }

    default Long selectCountByStatus(Integer status) {
        return selectCount(LmsLecturerDO::getStatus, status);
    }

}
