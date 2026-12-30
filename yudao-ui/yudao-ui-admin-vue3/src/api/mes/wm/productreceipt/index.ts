import request from '@/config/axios'

// MES 产品收货单 VO
export interface WmProductRecptVO {
  id: number // 编号
  code: string // 收货单编码
  name: string // 收货单名称
  workOrderId: number // 生产工单编号
  workOrderCode: string // 生产工单编码
  itemId: number // 产品物料编号
  itemCode: string // 产品物料编码
  itemName: string // 产品物料名称
  specification: string // 规格型号
  unitMeasureName: string // 计量单位名称
  receiptDate: string // 收货日期
  status: number // 状态，参见 MesWmProductReceiptStatusEnum 枚举
  remark: string // 备注
  createTime: string // 创建时间
}

// MES 产品收货单 API
export const WmProductRecptApi = {
  // 查询产品收货单分页
  getProductRecptPage: async (params: any) => {
    return await request.get({ url: '/mes/wm/product-recpt/page', params })
  },

  // 查询产品收货单详情
  getProductRecpt: async (id: number) => {
    return await request.get({ url: '/mes/wm/product-recpt/get?id=' + id })
  },

  // 新增产品收货单
  createProductRecpt: async (data: WmProductRecptVO) => {
    return await request.post({ url: '/mes/wm/product-recpt/create', data })
  },

  // 修改产品收货单
  updateProductRecpt: async (data: WmProductRecptVO) => {
    return await request.put({ url: '/mes/wm/product-recpt/update', data })
  },

  // 删除产品收货单
  deleteProductRecpt: async (id: number) => {
    return await request.delete({ url: '/mes/wm/product-recpt/delete?id=' + id })
  },

  // 提交产品收货单
  submitProductRecpt: async (id: number) => {
    return await request.put({ url: '/mes/wm/product-recpt/submit?id=' + id })
  },

  // 执行上架
  stockProductRecpt: async (id: number) => {
    return await request.put({ url: '/mes/wm/product-recpt/stock?id=' + id })
  },

  // 执行入库
  executeProductRecpt: async (id: number) => {
    return await request.put({ url: '/mes/wm/product-recpt/execute?id=' + id })
  },

  // 取消产品收货单
  cancelProductRecpt: async (id: number) => {
    return await request.put({ url: '/mes/wm/product-recpt/cancel?id=' + id })
  },

  // 导出产品收货单 Excel
  exportProductRecpt: async (params: any) => {
    return await request.download({ url: '/mes/wm/product-recpt/export-excel', params })
  }
}
