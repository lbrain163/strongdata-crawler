# strongdata-crawler

用于抓取 **http://pm.strongdata.com.cn:8200/#/** 系统里【日报管理 -> 日报统计】的数据（以“导出Excel”为主），并把每次导出的 Excel 与请求参数以 raw 形式落盘，方便后续再解析入库到成本平台数据库。

## 已逆向确认的接口（来自前端 JS）
- 登录：`POST /system/userInfo/userLogin`  
  Body：`{ "userAccount": "...", "userPassword": "..." }`
- 项目列表：`POST /system/projectUserRela/getProjectList`
- 列表查询：`POST /system/bpApprovalT/baseApprovalList`
- 导出Excel：`POST /system/bpApprovalT/exportNoDailyReport`  
  返回：`/APP/web/file/...`（前端会替换为 `https://pm.strongdata.com.cn/file/...` 下载）

查询参数（页面上的“查询类型”）：
- 已提交日报：`flag=3`（本项目默认）
- 未提交日报：`flag=1`
- 工作量不饱和：`flag=2`

## 运行方式

### 1) 配置账号密码（必须）
用环境变量注入，避免硬编码：
```bash
export PM_USERNAME="LiangBing"
export PM_PASSWORD="你的真实密码"
```

> 若你使用系统“默认登录密码”，当前为 `111111`（仍建议用环境变量注入，不要写进代码）。

### 2) 配置 Supabase（必须）
本项目会把：
- raw 层：导出的 `.xls` 原始文件上传到 Supabase Storage（bucket：`strongdata-raw`），并在 Postgres 的 `pcmp_raw.strongdata_export_raw` 记录元数据
- biz 层：解析后的明细行 upsert 到 `pcmp_biz.strongdata_daily_stat_detail`

因此需要配置以下环境变量（**不要写进代码/仓库**）：
```bash
# Supabase Storage
export SUPABASE_URL="https://<project-ref>.supabase.co"
export SUPABASE_SERVICE_ROLE_KEY="..."   # 服务端写入用（权限很大，请妥善保管）

# Supabase Postgres（来自你提供的 Navicat 连接信息）
export SUPABASE_PG_HOST="aws-1-ap-northeast-2.pooler.supabase.com"
export SUPABASE_PG_PORT="5432"
export SUPABASE_PG_DB="postgres"
export SUPABASE_PG_USER="postgres.zawwjpebugrqdrbwjhtx"
export SUPABASE_PG_PASSWORD="***"
```

### 3) 启动服务
```bash
./mvnw -q -DskipTests spring-boot:run
```

默认端口：`8089`（可在 `application.yml` 修改）。

> 说明：仓库内已提供 Maven Wrapper（`./mvnw`），不要求你本机预装 Maven，但需要本机已安装 JDK 17+。

### 4) 触发抓取
```bash
curl -X POST "http://localhost:8089/api/crawl/daily-stat" \\
  -H "Content-Type: application/json" \\
  -d '{
    "from":"2026-01-01",
    "to":"2026-03-31",
    "flag":"3",
    "projects":[
      "铁塔能源-备电237-1",
      "铁塔能源-低速充电215-1",
      "铁塔智联-两翼组件化541-4"
    ],
    "force": false
  }'
```

输出目录默认：`./output`（可在 `application.yml` 的 `crawler.output-dir` 修改）。每个分片会产出：
- `*.xlsx`：导出的Excel
- `*.raw.json`：本次请求参数 + 导出URL + 文件大小
- `*.done`：分片完成标记（用于断点续跑；`force=true` 可忽略）
