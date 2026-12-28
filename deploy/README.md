# NAS 演示部署

把以下文件放到 NAS 同一目录（如 `/home/xiaole/xiaole-workbench-deploy/`）：

- `docker-compose.nas.yml`（在 UGOS Docker 新建项目时使用）
- `app.jar`（后端 `backend/app/target/workbench-app-1.0.0.jar` 改名）
- `dist/`（前端 `frontend/dist` 构建产物）
- `nginx.conf`

在 NAS 上设置 `MYSQL_ROOT_PASSWORD`（随机强密码，只存 NAS，不进仓库）后启动项目。
前端入口为宿主端口 `48083`，MySQL 与后端不映射宿主端口。
三服务均为 `restart: unless-stopped`，NAS 重启后自动恢复。
后端启动自动建表，空表时灌入演示 seed。

公网演示只读：`nginx.conf` 对 `/api/` 仅放行 GET/HEAD，增删改与 seed 接口返回 403，
演示数据不会被公网改删；界面里的增删改按钮在演示站不可用，属预期。
