## 目录结构

```text
rightpick-jupas/
├── README.md
├── API_DOC.md
├── backend/
│   ├── application.yml          
│   ├── pom.xml
│   └── src/
│       ├── RightPickApplication.java
│       ├── api/
│       ├── core/
│       └── data/
├── frontend/                    
│   ├── index.html
│   ├── package.json
│   ├── vite.config.js
│   └── src/
│       ├── App.vue
│       ├── api.js
│       ├── i18n.js
│       └── main.js
├── sql/                    
│   ├── 01_schema.sql
│   ├── 02_reference_data.sql
│   ├── 03_programmes.sql
│   ├── 04_subject_weights.sql
│   └── 05_programme_profiles.sql
└── scripts/
    ├── build_programme_profiles.py
    ├── import_excel_data.py
    └── crawler/
```

## 快速启动

### 1. 初始化数据库（MySQL 8.0）

在项目根目录依次执行：

```bat
mysql -u root -p --default-character-set=utf8mb4 < sql/01_schema.sql
mysql -u root -p --default-character-set=utf8mb4 < sql/02_reference_data.sql
mysql -u root -p --default-character-set=utf8mb4 < sql/03_programmes.sql
mysql -u root -p --default-character-set=utf8mb4 < sql/04_subject_weights.sql
mysql -u root -p --default-character-set=utf8mb4 < sql/05_programme_profiles.sql
```

### 2. 启动后端（端口 8080）

检查 `backend/application.yml` 中的数据库连接密码、允许的跨域来源（`allowed-origins`）与 LLM 配置后运行：

```bat
cd backend
mvn spring-boot:run
```

### 3. 启动前端（端口 5173）

```bat
cd frontend
npm install
npm run dev
```

浏览器访问 `http://localhost:5173`。
