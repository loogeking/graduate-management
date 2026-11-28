# 毕业生信息管理系统

这是毕业生信息管理系统的第一版可启动工程框架，技术方向为 Spring Boot、Vue 3 和 MySQL。

当前版本只完成框架启动验证，包含：

- Spring Boot 后端健康接口 GET /api/health
- Vue 3 + Vite 前端状态页
- Vite 将 /api 请求代理到 127.0.0.1:8080
- 后端、前端、数据库、文档和测试数据目录

登录、角色权限、管理员账号、学院专业和学生业务属于后续阶段。当前版本的后端健康接口不依赖 MySQL 凭据，可以先验证工程启动和前后端连接。

## 目录

~~~text
graduate-management/
├─ backend/       Spring Boot 后端
├─ frontend/      Vue 3 + Vite 前端
├─ database/      数据库脚本目录
├─ docs/          需求、接口和协作文档
├─ test-data/     虚构测试数据目录
├─ README.md
└─ .gitignore
~~~

## 本机环境

本机已检测到以下版本：

| 工具 | 版本或位置 |
| --- | --- |
| Windows | Windows 11 |
| PowerShell | 7.6.9 |
| Git | 2.53.0.windows.2 |
| JDK | 21.0.10，D:\develop\Java\jdk-21.0.10 |
| Maven | 3.10.0，D:\develop\maven\apache-maven-3.10.0 |
| Node.js | 24.13.0，D:\develop\JS\nodejs |
| npm | 11.14.1 |
| MySQL | 8.4.13，Windows 服务名为 MySQL84 |

## 启动后端

打开 PowerShell，进入后端目录：

~~~powershell
Set-Location 'C:\Users\hjy\Desktop\pj\graduate-management\backend'
mvn.cmd spring-boot:run
~~~

看到 Spring Boot 启动完成后，在浏览器打开 http://127.0.0.1:8080/api/health。预期返回 JSON：

~~~json
{
  "code": "OK",
  "message": "服务运行中",
  "data": {
    "service": "graduate-management-backend",
    "status": "UP",
    "timestamp": "当前时间"
  }
}
~~~

## 启动前端

保留后端终端运行，打开第二个 PowerShell：

~~~powershell
Set-Location 'C:\Users\hjy\Desktop\pj\graduate-management\frontend'
npm.cmd install
npm.cmd run dev
~~~

打开终端显示的前端地址，通常为 http://127.0.0.1:5173。页面会自动检查后端健康接口，并显示前后端连接状态。

npm.cmd install 只需在依赖首次准备或 package.json 发生变化后执行。依赖锁定后，其他成员可以使用 npm.cmd ci。

## 停止服务

在后端或前端终端按 Ctrl+C。本版本没有修改 MySQL 数据库，也不要求先创建项目数据库。

## 测试和构建

在 backend 目录执行：

~~~powershell
mvn.cmd test
mvn.cmd package
~~~

在 frontend 目录执行：

~~~powershell
npm.cmd run build
~~~

第一次运行 Maven 或 npm 可能需要下载依赖。下载完成后再次执行命令，检查退出码和输出结果。

## 下一步

下一阶段从账号、角色和权限开始，再接入学院专业、学生档案和名册导入。每项功能从独立分支开发，通过 Pull Request 合并到 main。
