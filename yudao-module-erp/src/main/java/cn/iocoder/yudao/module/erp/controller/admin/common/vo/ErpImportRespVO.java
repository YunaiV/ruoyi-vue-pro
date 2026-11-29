package cn.iocoder.yudao.module.erp.controller.admin.common.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * ERP 通用导入 Response VO
 *
 * 基础资料导入：返回 createNames / updateNames / failureNames
 * 单据明细导入：返回 rows，由前端回填到表单明细表格
 */
@Schema(description = "管理后台 - ERP 通用导入 Response VO")
@Data
@Builder
public class ErpImportRespVO {

    @Schema(description = "创建成功的名称数组", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<String> createNames;

    @Schema(description = "更新成功的名称数组", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<String> updateNames;

    @Schema(description = "导入失败集合，key 为名称，value 为失败原因", requiredMode = Schema.RequiredMode.REQUIRED)
    private Map<String, String> failureNames;

    @Schema(description = "解析出的明细行，用于单据明细导入回填表单")
    private List<ErpProductItemImportRespVO> rows;

}
