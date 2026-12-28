/**
 * tms 包下，运输管理系统（Transportation Management System）
 * 例如说：运输订单、配载派车、在途跟踪、回单异常、运费对账等等
 *
 * 1. Controller URL：以 /tms/ 开头，避免和其它 Module 冲突；货主、司机的协同账号只能访问 /tms/portal/ 开头的 URL
 * 2. DataObject 表名：以 tms_ 开头，方便在数据库中区分
 *
 * 注意，由于 TMS 模块下，容易和其它模块重名，所以类名都加载 Tms 的前缀~
 */
package cn.iocoder.yudao.module.tms;
