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

// TODO @AI：方法名的风格噢；
// TODO @AI：是不是不用拆分“协作者”、“权限校验”；
/**
 * 问卷权限 Service 接口：协作者维护，以及用户对问卷的权限校验
 *
 * @author 芋道源码
 */
public interface SurveyPermissionService {

    // ========== 协作者 ==========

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
    List<SurveyPermissionDO> getPermissionList(Long surveyId, Long userId);

    // ========== 权限校验 ==========

    /**
     * 校验用户拥有问卷的指定权限；问卷不存在、在回收站中或无权限时抛出异常
     *
     * @param surveyId 问卷编号
     * @param userId 用户编号
     * @param level 要求的权限级别；拥有更高级别的权限也满足要求
     * @return 问卷
     */
    SurveyDO validatePermission(Long surveyId, Long userId, SurveyPermissionLevelEnum level);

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
     * 判断是否为租户管理员或超级管理员
     *
     * @param userId 用户编号
     * @return 是否管理员
     */
    boolean isAdmin(Long userId);

}
