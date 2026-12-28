package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyQuestionImportExcelVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyQuestionImportRespVO;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyBackupBO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 问卷导入导出 Service 接口
 *
 * @author 芋道源码
 */
// TODO @AI：方法名的风格，也不太对；
public interface SurveyImportExportService {

    /**
     * 获得问卷的 JSON 备份，不包含访问密码、Webhook 与公开查询
     *
     * @param userId 用户编号
     * @param id     问卷编号
     * @return 备份
     */
    // TODO @AI：叫 SurveyBackupBO 备份有点怪；然后应该是 RespVO 把。
    // TODO @AI：是不是密码、webhook 之类的不返回是我们 yy 出来的么？大家都这么做么？，如果是我们对齐好了；
    SurveyBackupBO getBackup(Long userId, Long id);

    /**
     * 导入 JSON 备份，创建为新的草稿问卷
     *
     * @param userId  用户编号
     * @param file    备份文件
     * @param groupId 分组编号，可为空
     * @return 问卷编号
     */
    Long importBackup(Long userId, MultipartFile file, Long groupId);

    /**
     * 获得题目导入模板的示例数据
     *
     * @return 示例数据
     */
    List<SurveyQuestionImportExcelVO> getQuestionImportTemplateList();

    /**
     * 解析 Excel 题目；只返回结果，不保存
     *
     * @param userId 用户编号
     * @param id     问卷编号
     * @param file   Excel 文件
     * @return 题目与逐行错误
     */
    SurveyQuestionImportRespVO importQuestionList(Long userId, Long id, MultipartFile file);

}
