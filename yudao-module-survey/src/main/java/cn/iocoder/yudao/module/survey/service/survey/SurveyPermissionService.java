package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.permission.SurveyPermissionCreateListReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.permission.SurveyPermissionUpdateReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyPermissionDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 问卷权限 Service 接口：协作者维护，以及用户对问卷的权限校验
 *
 * @author 芋道源码
 */
public interface SurveyPermissionService {

    /**
     * 批量添加协作者
     *
     * @param createReqVO 协作者信息
     * @param userId 操作人编号，要求为问卷负责人
     */
    void createPermissionList(@Valid SurveyPermissionCreateListReqVO createReqVO, Long userId);

    /**
     * 更新协作者的权限级别
     *
     * @param updateReqVO 权限信息
     * @param userId 操作人编号，要求为问卷负责人
     */
    void updatePermission(@Valid SurveyPermissionUpdateReqVO updateReqVO, Long userId);

    /**
     * 移除协作者
     *
     * @param id 权限编号
     * @param userId 操作人编号，要求为问卷负责人
     */
    void deletePermission(Long id, Long userId);

    /**
     * 获得问卷的协作者列表
     *
     * @param surveyId 问卷编号
     * @param userId 操作人编号，要求为问卷负责人
     * @return 协作者列表
     */
    List<SurveyPermissionDO> getPermissionListBySurveyId(Long surveyId, Long userId);

    /**
     * 转交问卷时更新协作者：新负责人不再是协作者，原负责人可保留为读写协作者
     *
     * @param surveyId 问卷编号
     * @param oldOwnerId 原负责人用户编号
     * @param newOwnerId 新负责人用户编号
     * @param keepCollaborator 是否保留原负责人为协作者
     */
    void updatePermissionListByTransfer(Long surveyId, Long oldOwnerId, Long newOwnerId, Boolean keepCollaborator);

    /**
     * 删除问卷的全部协作者
     *
     * @param surveyId 问卷编号
     */
    void deletePermissionListBySurveyId(Long surveyId);

    /**
     * 通知新负责人问卷已转交；事务提交后异步发送站内信，失败不影响业务
     *
     * @param newOwnerId 新负责人用户编号
     * @param title 问卷标题
     * @param userId 操作人编号
     */
    void sendTransferOwnerMessage(Long newOwnerId, String title, Long userId);

    /**
     * 校验用户可查看问卷；问卷不存在、在回收站中或无权限时抛出异常
     *
     * @param surveyId 问卷编号
     * @param userId 用户编号
     * @return 问卷
     */
    SurveyDO validateSurveyReadable(Long surveyId, Long userId);

    /**
     * 校验用户可编辑问卷；问卷不存在、在回收站中或无权限时抛出异常
     *
     * @param surveyId 问卷编号
     * @param userId 用户编号
     * @return 问卷
     */
    SurveyDO validateSurveyWritable(Long surveyId, Long userId);

    /**
     * 校验用户为问卷负责人；问卷不存在、在回收站中或无权限时抛出异常
     *
     * @param surveyId 问卷编号
     * @param userId 用户编号
     * @return 问卷
     */
    SurveyDO validateSurveyOwner(Long surveyId, Long userId);

    /**
     * 校验用户拥有问卷的指定权限；问卷不存在、在回收站中或无权限时抛出异常
     *
     * @param surveyId 问卷编号
     * @param level 要求的权限级别；拥有更高级别的权限也满足要求
     * @param userId 用户编号
     * @return 问卷
     */
    SurveyDO validatePermission(Long surveyId, SurveyPermissionLevelEnum level, Long userId);

    /**
     * 查询用户对问卷的权限级别
     *
     * @param survey 问卷
     * @param userId 用户编号
     * @return 权限级别，枚举 {@link SurveyPermissionLevelEnum}；没有权限时返回空
     */
    Integer getPermissionLevel(SurveyDO survey, Long userId);

    /**
     * 批量查询用户对问卷的权限级别
     *
     * @param surveys 问卷列表
     * @param userId 用户编号
     * @return 权限级别 Map，Key 为问卷编号；没有权限的问卷不在其中
     */
    Map<Long, Integer> getPermissionLevelMap(Collection<SurveyDO> surveys, Long userId);

    /**
     * 判断是否为超级管理员
     *
     * @param userId 用户编号
     * @return 是否超级管理员
     */
    boolean isAdmin(Long userId);

}
