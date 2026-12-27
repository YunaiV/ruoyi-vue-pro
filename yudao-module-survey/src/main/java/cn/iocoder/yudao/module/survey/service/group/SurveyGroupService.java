package cn.iocoder.yudao.module.survey.service.group;

import cn.iocoder.yudao.module.survey.controller.admin.group.vo.SurveyGroupListReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.group.vo.SurveyGroupSaveReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.group.SurveyGroupDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * 问卷分组 Service 接口
 *
 * @author 芋道源码
 */
public interface SurveyGroupService {

    /**
     * 新增分组
     *
     * @param createReqVO 新增信息
     * @return 编号
     */
    Long createGroup(@Valid SurveyGroupSaveReqVO createReqVO);

    /**
     * 更新分组
     *
     * @param updateReqVO 更新信息
     */
    void updateGroup(@Valid SurveyGroupSaveReqVO updateReqVO);

    /**
     * 删除分组，分组内的问卷移到未分组
     *
     * @param id 编号
     */
    void deleteGroup(Long id);

    /**
     * 查询分组
     *
     * @param id 编号
     * @return 分组；不存在时返回 null
     */
    SurveyGroupDO getGroup(Long id);

    /**
     * 查询分组列表
     *
     * @param listReqVO 查询条件
     * @return 分组列表
     */
    List<SurveyGroupDO> getGroupList(SurveyGroupListReqVO listReqVO);

    /**
     * 校验分组存在；为空表示未分组，直接通过
     *
     * @param id 分组编号，可为空
     */
    void validateGroup(Long id);

    /**
     * 查询分组及其全部下级分组的编号列表
     *
     * @param id 分组编号，可为空
     * @return 分组编号列表；分组编号为空，或分组不存在时返回空列表
     */
    List<Long> getGroupIdListWithChildren(Long id);

}
