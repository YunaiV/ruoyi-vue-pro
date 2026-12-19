package cn.iocoder.yudao.module.crm.dal.mysql.statistics;

import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.product.CrmStatisticsProductCategoryRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.product.CrmStatisticsProductReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.product.CrmStatisticsProductSalesRespVO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * CRM 产品分析 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface CrmStatisticsProductMapper {

    /**
     * 查询产品销售情况统计
     *
     * 只统计审批通过的合同
     *
     * @param reqVO 请求参数
     * @return 产品销售情况
     */
    List<CrmStatisticsProductSalesRespVO> selectProductSalesList(CrmStatisticsProductReqVO reqVO);

    /**
     * 查询产品分类销售分析
     *
     * 只统计审批通过的合同
     *
     * @param reqVO 请求参数
     * @return 产品分类销售分析
     */
    List<CrmStatisticsProductCategoryRespVO> selectProductCategorySummary(CrmStatisticsProductReqVO reqVO);

}
