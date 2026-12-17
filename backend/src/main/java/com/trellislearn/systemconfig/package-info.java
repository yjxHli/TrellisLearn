/**
 * systemconfig 业务模块（Plan 3.3 模块化单体边界）。
 * 依赖方向：interfaces -> application -> domain；infrastructure 实现 application/domain 端口。
 * domain 不得依赖 Spring Web、MyBatis、JDBC、HTTP 或浏览器。
 */
package com.trellislearn.systemconfig;
