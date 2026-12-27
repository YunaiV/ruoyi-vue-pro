package cn.iocoder.yudao.module.survey.service.group;

import cn.iocoder.yudao.module.survey.controller.admin.group.vo.SurveyGroupSaveReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.group.SurveyGroupDO;
import jakarta.validation.Valid;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 问卷个人分组 Service 接口
 *
 * @author 芋道源码
 */
public interface SurveyGroupService {

    /**
     * 创建分组
     *
     * @param userId 用户编号
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createGroup(Long userId, @Valid SurveyGroupSaveReqVO createReqVO);

    /**
     * 更新分组
     *
     * @param userId 用户编号
     * @param updateReqVO 更新信息
     */
    void updateGroup(Long userId, @Valid SurveyGroupSaveReqVO updateReqVO);

    /**
     * 删除分组，分组内的问卷移到未分组
     *
     * @param userId 用户编号
     * @param id 编号
     */
    void deleteGroup(Long userId, Long id);

    /**
     * 获得用户的分组列表
     *
     * @param userId 用户编号
     * @return 分组列表
     */
    List<SurveyGroupDO> getGroupList(Long userId);

    /**
     * 校验分组属于该用户；为空表示未分组，直接通过
     *
     * @param userId 用户编号
     * @param id 分组编号，可为空
     */
    void validateGroup(Long userId, Long id);

    /**
     * 获得分组及其全部下级分组的编号列表
     *
     * @param userId 用户编号
     * @param id 分组编号，可为空
     * @return 分组编号列表；分组编号为空时返回空列表
     */
    List<Long> getGroupIdListWithChildren(Long userId, Long id);

}
