package cn.iocoder.yudao.module.system.service.mail;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.system.controller.admin.mail.vo.template.MailTemplatePageReqVO;
import cn.iocoder.yudao.module.system.controller.admin.mail.vo.template.MailTemplateSaveReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.mail.MailTemplateDO;
import jakarta.validation.Valid;

import java.util.List;
import java.util.Map;

/**
 * 邮件模版 Service 接口
 *
 * @author wangjingyi
 * @since 2022-03-21
 */
public interface MailTemplateService {

    /**
     * 新增邮件模版
     *
     * @param createReqVO 邮件模版信息
     * @return 编号
     */
    Long createMailTemplate(@Valid MailTemplateSaveReqVO createReqVO);

    /**
     * 更新邮件模版
     *
     * @param updateReqVO 邮件模版信息
     */
    void updateMailTemplate(@Valid MailTemplateSaveReqVO updateReqVO);

    /**
     * 删除邮件模版
     *
     * @param id 编号
     */
    void deleteMailTemplate(Long id);

    /**
     * 批量删除邮件模版
     *
     * @param ids 编号列表
     */
    void deleteMailTemplateList(List<Long> ids);

    /**
     * 查询邮件模版
     *
     * @param id 编号
     * @return 邮件模版
     */
    MailTemplateDO getMailTemplate(Long id);

    /**
     * 查询邮件模版分页
     *
     * @param pageReqVO 分页查询
     * @return 邮件模版分页
     */
    PageResult<MailTemplateDO> getMailTemplatePage(MailTemplatePageReqVO pageReqVO);

    /**
     * 查询全部邮件模版列表
     *
     * @return 邮件模版列表
     */
    List<MailTemplateDO> getMailTemplateList();

    /**
     * 查询指定状态的邮件模版列表
     *
     * @param status 状态
     * @return 邮件模版列表
     */
    List<MailTemplateDO> getMailTemplateListByStatus(Integer status);

    /**
     * 从缓存中查询指定编码的邮件模版
     *
     * @param code 模板编码
     * @return 邮件模板
     */
    MailTemplateDO getMailTemplateByCodeFromCache(String code);

    /**
     * 校验邮件模版存在且启用
     *
     * @param code 模版编码
     */
    void validateMailTemplateEnabled(String code);

    /**
     * 格式化邮件模版内容
     *
     * @param content 邮件模版内容
     * @param params 合成参数
     * @return 格式化后的内容
     */
    String formatMailTemplateContent(String content, Map<String, Object> params);

    /**
     * 查询指定邮箱账号下的邮件模版数量
     *
     * @param accountId 账号编号
     * @return 数量
     */
    long getMailTemplateCountByAccountId(Long accountId);

}
