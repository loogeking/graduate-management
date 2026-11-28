# 当前接口

当前框架只提供启动检查接口。后续登录和业务接口会在对应阶段补充。

## 健康检查

GET /api/health

不需要登录，不访问数据库，用于确认 Spring Boot 后端已经启动。

成功响应：

~~~json
{
  "code": "OK",
  "message": "服务运行中",
  "data": {
    "service": "graduate-management-backend",
    "status": "UP",
    "timestamp": "ISO-8601 时间"
  }
}
~~~
