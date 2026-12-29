package cn.iocoder.yudao.module.survey.service.answer;

import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUpdateStatusReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUpdateStatusRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.fill.SurveySubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.fill.SurveyUploadRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveySubmitReqBO;
import jakarta.validation.Valid;
import org.springframework.web.multipart.MultipartFile;

import java.util.function.Function;

// TODO @AI：是不是 service 实现类详细写？
/**
 * 答卷【写】Service 接口：答卷作废、恢复与删除，以及公开填报与内部填报共用的附件上传、提交与修改
 *
 * @author 芋道源码
 */
public interface SurveyAnswerUpdateService {

    // ========== 答卷管理 ==========

    /**
     * 批量作废或恢复答卷；每份独立事务，单份失败不影响其它
     *
     * @param updateReqVO 答卷编号与目标状态
     * @param userId 用户编号
     * @return 处理结果
     */
    SurveyAnswerUpdateStatusRespVO updateAnswerStatusList(@Valid SurveyAnswerUpdateStatusReqVO updateReqVO, Long userId);

    /**
     * 删除答卷，仅负责人或管理员可操作
     *
     * @param id 答卷编号
     * @param userId 用户编号
     */
    void deleteAnswer(Long id, Long userId);

    /**
     * 删除问卷的全部答卷
     *
     * @param surveyId 问卷编号
     */
    void deleteAnswerListBySurveyId(Long surveyId);

    // ========== 填报 ==========

    /**
     * 上传附件；调用前需完成身份校验
     *
     * @param survey 问卷
     * @param version 打开表单时的版本号；为空时按当前线上版本校验
     * @param questionKey 题目 Key
     * @param file 文件
     * @return 附件信息；匿名问卷不返回原始文件名
     */
    SurveyUploadRespVO uploadFile(SurveyDO survey, Integer version, String questionKey, MultipartFile file);

    /**
     * 提交答卷：依次完成幂等判断、状态与限次校验、服务端重算、IP 限次、落库
     * <p>
     * 调用前需完成身份校验，且不能处于事务中
     *
     * @param submitBO 提交请求
     * @return 提交结果；重复提交时只返回重复标识，不返回得分
     */
    SurveySubmitRespVO submit(SurveySubmitReqBO submitBO);

    /**
     * 自助修改有效答卷的答案，同步更新名额并写入投递日志
     *
     * @param surveyId 问卷编号
     * @param id 答卷编号
     * @param function 修改逻辑；入参为最新的答卷，返回需要更新的答案与得分
     */
    void updateAnswer(Long surveyId, Long id, Function<SurveyAnswerDO, SurveyAnswerDO> function);

}
