package cn.iocoder.yudao.module.pms.dal.mysql.pm.project;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.pms.dal.dataobject.pm.project.PmsProjectAnnouncementDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * PMS 项目公告 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface PmsProjectAnnouncementMapper extends BaseMapperX<PmsProjectAnnouncementDO> {

    default List<PmsProjectAnnouncementDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<PmsProjectAnnouncementDO>()
                .eq(PmsProjectAnnouncementDO::getProjectId, projectId)
                .orderByDesc(PmsProjectAnnouncementDO::getCreateTime)
                .orderByDesc(PmsProjectAnnouncementDO::getId));
    }

    default void deleteListByProjectId(Long projectId) {
        delete(new LambdaQueryWrapperX<PmsProjectAnnouncementDO>()
                .eq(PmsProjectAnnouncementDO::getProjectId, projectId));
    }

}
