package cn.iocoder.yudao.module.report.service.ajreport.print;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetCodeRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintDataReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.print.AjPrintDO;
import com.alibaba.fastjson2.JSONObject;
import jakarta.validation.Valid;

import java.util.List;

/**
 * AJ 打印模板（HiPrint）Service 接口
 *
 * @author 芋道源码
 */
public interface AjPrintService {

    /**
     * 创建打印模板
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createPrint(@Valid AjPrintSaveReqVO createReqVO);

    /**
     * 更新打印模板：编码创建后不可改；必须带版本号，乐观锁冲突时报版本冲突
     *
     * @param updateReqVO 更新信息
     * @return 保存后的版本号
     */
    Integer updatePrint(@Valid AjPrintSaveReqVO updateReqVO);

    /**
     * 删除打印模板
     *
     * @param id 编号
     */
    void deletePrint(Long id);

    /**
     * 复制打印模板：内容同源，使用新编码、新名称
     *
     * @param copyReqVO 复制信息
     * @return 新模板编号
     */
    Long copyPrint(@Valid AjPrintCopyReqVO copyReqVO);

    /**
     * 获得打印模板
     *
     * @param id 编号
     * @return 打印模板
     */
    AjPrintDO getPrint(Long id);

    /**
     * 按编码获得打印模板，不存在时报“打印模板不存在”
     *
     * @param code 模板编码
     * @return 打印模板
     */
    AjPrintDO getPrintByCode(String code);

    /**
     * 获得打印模板分页
     *
     * @param pageReqVO 分页查询
     * @return 打印模板分页
     */
    PageResult<AjPrintDO> getPrintPage(AjPrintPageReqVO pageReqVO);

    /**
     * 获得模板关联的数据集（最少披露：字段、查询参数），后台预览填查询参数用
     *
     * @param id 模板编号
     * @return 数据集；模板未关联、关联的数据集已删除时返回 null
     */
    AjDataSetCodeRespVO getPrintDataSet(Long id);

    /**
     * 按库里保存的模板关联的数据集取数：后台预览、打印用。数据集编码只取自服务端读取的模板，请求里的查询参数
     * 只取该数据集、且数据集声明过的参数；不做权限判断（由调用方负责）
     *
     * @param reqVO 模板编号、打开时的模板版本号、查询参数
     * @return 数据行，已经过数据转换；没有数据时为空列表
     */
    List<JSONObject> getPrintData(@Valid AjPrintDataReqVO reqVO);

}
