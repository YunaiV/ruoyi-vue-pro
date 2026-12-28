package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyCreateFromTemplateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyCreateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyStatusCountRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyTransferOwnerReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyUpdateReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 问卷 Service 接口
 *
 * @author 芋道源码
 */
public interface SurveyService {

    /**
     * 创建问卷
     *
     * @param userId 用户编号
     * @param createReqVO 创建信息
     * @return 问卷编号
     */
    Long createSurvey(Long userId, @Valid SurveyCreateReqVO createReqVO);

    /**
     * 使用模板创建问卷
     *
     * @param userId 用户编号
     * @param createReqVO 创建信息
     * @return 问卷编号
     */
    Long createSurveyFromTemplate(Long userId, @Valid SurveyCreateFromTemplateReqVO createReqVO);

    /**
     * 按给定的内容与设置创建草稿；短码自动生成，负责人为该用户
     *
     * @param userId 用户编号
     * @param survey 问卷，content 会被清洗；访问密码、Webhook 与公开查询不会保存
     * @return 问卷编号
     */
    Long createSurvey(Long userId, SurveyDO survey);

    /**
     * 复制问卷为新的草稿；不含访问密码、Webhook、公开查询与填报对象
     *
     * @param userId 用户编号
     * @param id 问卷编号
     * @return 新问卷编号
     */
    Long copySurvey(Long userId, Long id);

    /**
     * 更新问卷基础信息
     *
     * @param userId 用户编号
     * @param updateReqVO 更新信息
     */
    void updateSurvey(Long userId, @Valid SurveyUpdateReqVO updateReqVO);

    /**
     * 批量移动问卷到分组，需要每份问卷的编辑权限
     *
     * @param userId 用户编号
     * @param ids 问卷编号列表
     * @param groupId 分组编号，为空表示未分组
     */
    void updateSurveyListGroupId(Long userId, Collection<Long> ids, Long groupId);

    /**
     * 将分组下的问卷移到未分组，包含回收站内的问卷
     *
     * @param groupId 分组编号
     */
    void updateSurveyListGroupIdNullByGroupId(Long groupId);

    /**
     * 暂停收集
     *
     * @param userId 用户编号
     * @param id 问卷编号
     */
    void pauseSurvey(Long userId, Long id);

    /**
     * 继续收集
     *
     * @param userId 用户编号
     * @param id 问卷编号
     */
    void resumeSurvey(Long userId, Long id);

    /**
     * 转交负责人
     *
     * @param userId 用户编号
     * @param reqVO 转交信息
     */
    void transferSurveyOwner(Long userId, @Valid SurveyTransferOwnerReqVO reqVO);

    /**
     * 将问卷移入回收站
     *
     * @param userId 用户编号
     * @param id 问卷编号
     */
    void deleteSurvey(Long userId, Long id);

    /**
     * 从回收站恢复问卷
     *
     * @param userId 用户编号
     * @param id 问卷编号
     */
    void restoreSurvey(Long userId, Long id);

    /**
     * 彻底删除回收站内的问卷及其全部数据；均为逻辑删除，之后不能再恢复
     *
     * @param userId 用户编号
     * @param id 问卷编号
     * @param title 用户输入的问卷标题，用于二次确认
     */
    void deleteSurveyPermanently(Long userId, Long id, String title);

    /**
     * 获得问卷，要求可见权限；不存在时抛出异常
     *
     * @param userId 用户编号
     * @param id 问卷编号
     * @return 问卷
     */
    SurveyDO getSurvey(Long userId, Long id);

    /**
     * 获得问卷列表，不含 content 与投放设置；不校验权限
     *
     * @param ids 问卷编号列表
     * @return 问卷列表
     */
    List<SurveyDO> getSurveyList(Collection<Long> ids);

    /**
     * 获得问卷分页，不含 content 与投放设置
     *
     * @param userId 用户编号
     * @param pageReqVO 分页查询
     * @return 问卷分页
     */
    PageResult<SurveyDO> getSurveyPage(Long userId, SurveyPageReqVO pageReqVO);

    /**
     * 获得各状态的问卷数量，忽略查询条件中的状态
     *
     * @param userId 用户编号
     * @param reqVO 查询条件
     * @return 各状态的数量
     */
    SurveyStatusCountRespVO getSurveyStatusCount(Long userId, SurveyPageReqVO reqVO);

    /**
     * 获得用户最近编辑的问卷列表，不含 content 与投放设置
     *
     * @param userId 用户编号
     * @param status 状态，可为空
     * @param limit 数量
     * @return 问卷列表
     */
    List<SurveyDO> getRecentSurveyList(Long userId, Integer status, int limit);

    /**
     * 获得各分组的问卷数量，不含未分组与回收站内的问卷
     *
     * @return 数量 Map，Key 为分组编号
     */
    Map<Long, Integer> getSurveyCountMapByGroupId();

    /**
     * 获得匿名设置已锁定的问卷编号，即存在任意答卷（含作废与已删除）的问卷
     *
     * @param ids 问卷编号列表
     * @return 已锁定的问卷编号
     */
    Set<Long> getAnonymousLockedSurveyIds(Collection<Long> ids);

}
