package cn.iocoder.yudao.module.report.service.ajreport.word;

import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.word.AjWordDO;

/**
 * AJ Word 报表 Service 接口
 *
 * @author 芋道源码
 */
public interface AjWordService {

    /**
     * 按报表编码读取 Word 报表内容；不校验报表类型、不做权限判断，由调用方负责
     *
     * @param reportCode 报表编码
     * @return 内容；还没保存过内容时返回 null
     */
    AjWordDO getWord(String reportCode);

    /**
     * 保存 Word 报表内容：按 reportCode 新增或更新
     *
     * 保存前锁定报表行，并校验报表存在、类型是 Word、编号与详情返回的一致（报表删除后同编码重建时拒绝旧设计器）；
     * 带版本号做乐观锁：首次保存版本号为空，之后必须带回详情里的版本号
     *
     * @param reqVO 请求
     * @return 保存后的版本号，设计器用它继续保存
     */
    Integer saveWord(AjWordSaveReqVO reqVO);

    /**
     * 删除报表的 Word 内容（逻辑删除），删除报表时调用
     *
     * @param reportCode 报表编码
     */
    void deleteWordByReportCode(String reportCode);

    /**
     * 复制 Word 内容到新报表，复制报表时调用；编号、版本号、审计字段由新增重新生成
     *
     * @param sourceReportCode 源报表编码
     * @param targetReportCode 新报表编码
     */
    void copyWord(String sourceReportCode, String targetReportCode);

}
