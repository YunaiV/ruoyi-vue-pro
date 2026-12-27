package cn.iocoder.yudao.module.tms.enums;

/**
 * TMS 操作日志枚举
 *
 * 目的：统一管理，也减少 Service 里各种“复杂”字符串
 *
 * @author 芋道源码
 */
public interface LogRecordConstants {

    // ======================= TMS_CARRIER 承运商 =======================

    String TMS_CARRIER_TYPE = "TMS 承运商";
    String TMS_CARRIER_UPDATE_BANK_SUB_TYPE = "更新收款信息";
    String TMS_CARRIER_UPDATE_BANK_SUCCESS = "更新了承运商【{{#carrier.name}}】的收款信息：户名【{{#bankAccountName}}】，"
            + "账号【{{#maskedBankAccount}}】";

    // ======================= TMS_CERT 运力证照 =======================

    String TMS_CERT_TYPE = "TMS 运力证照";
    String TMS_CERT_UPDATE_SUB_TYPE = "更新证照";
    String TMS_CERT_UPDATE_SUCCESS = "更新了证照【{{#cert.id}}】：到期日期由【{{#cert.expireDate}}】改为【{{#updateReqVO.expireDate}}】";
    String TMS_CERT_DELETE_SUB_TYPE = "删除证照";
    String TMS_CERT_DELETE_SUCCESS = "删除了证照【{{#cert.id}}】，证号【{{#cert.certificateNo}}】";

    // ======================= TMS_TRIP 派车单 =======================

    String TMS_TRIP_TYPE = "TMS 派车单";
    String TMS_TRIP_UPDATE_SUB_TYPE = "编辑配载";
    String TMS_TRIP_UPDATE_SUCCESS = "编辑了派车单【{{#trip.no}}】的配载";
    String TMS_TRIP_REASSIGN_SUB_TYPE = "改派";
    String TMS_TRIP_REASSIGN_SUCCESS = "改派了派车单【{{#trip.no}}】：由【{{#trip.vehicleNo}} / {{#trip.driverName}}】"
            + "改为【{{#newVehicleNo}} / {{#newDriverName}}】，原因：{{#reqVO.reason}}";
    String TMS_TRIP_UPDATE_LOADED_SUB_TYPE = "修正实装量";
    String TMS_TRIP_UPDATE_LOADED_SUCCESS = "修正了派车单【{{#trip.no}}】的实装量：{{#loadedDiff}}，原因：{{#reqVO.reason}}";
    String TMS_TRIP_CANCEL_SUB_TYPE = "作废";
    String TMS_TRIP_CANCEL_SUCCESS = "作废了派车单【{{#trip.no}}】，原因：{{#reqVO.reason}}";
    String TMS_TRIP_SHARED_COST_CANCEL_SUB_TYPE = "作废共享应付";
    String TMS_TRIP_SHARED_COST_CANCEL_SUCCESS = "作废了派车单【{{#trip.no}}】的共享应付【{{#fee.amount}} 分】，原因：{{#reqVO.reason}}";

    // ======================= TMS_ORDER 运输订单 =======================

    String TMS_ORDER_TYPE = "TMS 运输订单";
    String TMS_ORDER_CANCEL_SUB_TYPE = "取消或结清余量";
    String TMS_ORDER_CANCEL_SUCCESS = "对订单【{{#order.no}}】执行了取消或结清余量，原因：{{#reqVO.cancelReason}}";
    String TMS_ORDER_DELETE_SUB_TYPE = "删除";
    String TMS_ORDER_DELETE_SUCCESS = "删除了订单【{{#order.no}}】";

    // ======================= TMS_RECEIPT 回单 =======================

    String TMS_RECEIPT_TYPE = "TMS 回单";
    String TMS_RECEIPT_CANCEL_CONFIRM_SUB_TYPE = "反核收";
    String TMS_RECEIPT_CANCEL_CONFIRM_SUCCESS = "反核收了回单【{{#receipt.id}}】，原因：{{#reqVO.reason}}";
    String TMS_RECEIPT_EXEMPT_SUB_TYPE = "豁免放行";
    String TMS_RECEIPT_EXEMPT_SUCCESS = "豁免放行了回单【{{#receipt.id}}】，原因：{{#reqVO.auditRemark}}";

    // ======================= TMS_EXCEPTION 异常理赔 =======================

    String TMS_EXCEPTION_TYPE = "TMS 异常理赔";
    String TMS_EXCEPTION_REVOKE_SUB_TYPE = "撤销定责";
    String TMS_EXCEPTION_REVOKE_SUCCESS = "撤销了异常单【{{#tmsException.no}}】的定责，原因：{{#reqVO.reason}}";

    // ======================= TMS_STATEMENT 对账单 =======================

    String TMS_STATEMENT_TYPE = "TMS 对账单";
    String TMS_STATEMENT_UNCONFIRM_SUB_TYPE = "反确认";
    String TMS_STATEMENT_UNCONFIRM_SUCCESS = "反确认了对账单【{{#statement.no}}】";
    String TMS_STATEMENT_PROXY_CONFIRM_SUB_TYPE = "财务代确认";
    String TMS_STATEMENT_PROXY_CONFIRM_SUCCESS = "代货主确认了对账单【{{#statement.no}}】，说明：{{#reqVO.remark}}，"
            + "凭证：{{#voucherUrls}}";

}
