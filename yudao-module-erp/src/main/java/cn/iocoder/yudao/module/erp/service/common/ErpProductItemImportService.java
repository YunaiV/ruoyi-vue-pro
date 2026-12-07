package cn.iocoder.yudao.module.erp.service.common;

import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpImportRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpProductItemImportVO;

import java.util.List;

/**
 * ERP 单据产品明细导入 Service
 *
 * 把「产品条码」「仓库名称」解析为 ID，返回可直接回填到前端明细表格的行数据；
 * 账面库存由后端按产品 + 仓库实时查询，不写库，避免绕过单据的审核、库存等业务校验。
 * 订单 / 出入库 / 调拨 / 盘点等差异，由 {@link ErpProductItemImportVO} 的具体子类类型识别。
 */
public interface ErpProductItemImportService {

    /**
     * 解析明细 Excel，返回回填行
     *
     * @param items Excel 行（基础父类 VO 的各业务子类）
     * @return 解析结果，rows 为可回填到明细表格的行
     */
    ErpImportRespVO importProductItemList(List<? extends ErpProductItemImportVO> items);

}
