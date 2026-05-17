# CommonBox - Development Plan

## 概述
A minimal Android item management app. NFC tags represent physical locations (`commonbox://place/{slug}`), backed by Supabase.

---

## 1. 技术选型

| 项目 | 选型 |
|------|------|
| 语言 | Kotlin |
| 最低 SDK | 24 (Android 7.0) |
| 目标 SDK | 35 (Android 15) |
| UI 框架 | Jetpack Compose (Material 3) |
| 导航 | Compose Navigation |
| 架构 | MVVM (ViewModel + Repository) |
| 网络层 | Supabase REST API (PostgREST) + OkHttp |
| 序列化 | kotlinx.serialization |
| 本地持久化 | DataStore Preferences (存储 Supabase 连接配置) |
| NFC 读取 | Android NFC API |

---

## 2. Supabase 数据库设计

### 表: `places`

| 列名 | 类型 | 说明 |
|------|------|------|
| `id` | `uuid` | 主键，默认 gen_random_uuid() |
| `slug` | `text` | 唯一标识，来自 NFC 标签 URI |
| `name` | `text` | 位置名称（用户命名） |
| `created_at` | `timestamptz` | 创建时间 |

### 表: `items`

| 列名 | 类型 | 说明 |
|------|------|------|
| `id` | `uuid` | 主键 |
| `place_id` | `uuid` | 外键 → places(id)，级联删除 |
| `name` | `text` | 物品名称 |
| `quantity` | `text` | 数量（可选） |
| `note` | `text` | 备注（可选） |
| `deleted_at` | `timestamptz` | 软删除时间（NULL = 未删除） |
| `created_at` | `timestamptz` | 创建时间 |
| `updated_at` | `timestamptz` | 更新时间 |

### 建表 SQL

```sql
create table places (
  id uuid primary key default gen_random_uuid(),
  slug text unique not null,
  name text not null,
  created_at timestamptz default now()
);

create table items (
  id uuid primary key default gen_random_uuid(),
  place_id uuid references places(id) on delete cascade,
  name text not null,
  quantity text,
  note text,
  deleted_at timestamptz,
  created_at timestamptz default now(),
  updated_at timestamptz default now()
);

alter table places enable row level security;
alter table items enable row level security;
create policy "允许所有操作" on places for all using (true) with check (true);
create policy "允许所有操作" on items for all using (true) with check (true);
```

---

## 3. 页面结构与流程

```
首次启动
   │
   ▼
ConfigScreen ──(保存配置)──▶ HomeScreen
（输入 URL/Key/HouseholdID）      │
                                  │ 点击物品卡片
                                  ▼
                            ItemDetailDialog（详情 + 删除按钮）
                                  
NFC 扫描（冷启动或热启动）
   │
   ▼
PlaceScreen（位置详情）
   ├── 位置已存在 → 展示物品列表 + FAB 添加按钮
   └── 位置不存在 → 提示创建位置名称 → 创建后再添加物品
        │
        ▼
   AddItemDialog（物品名称 / 数量 / 备注）
```

---

## 4. 页面结构

```
app/src/main/java/com/guanhua/wupinguanli/
├── data/
│   ├── Models.kt              # Place, Item, PlaceRef, PlaceWithItems
│   ├── AppRepository.kt       # Supabase REST API (places + items CRUD)
│   ├── SupabaseApi.kt         # JSON 序列化工具
│   └── SettingsDataStore.kt   # DataStore 存储连接配置
├── viewmodel/
│   ├── AppViewModelFactory.kt # ViewModel 工厂
│   ├── ConfigViewModel.kt     # 首次配置
│   ├── HomeViewModel.kt       # 主页物品列表
│   └── PlaceViewModel.kt      # 位置详情 + 添加物品
├── ui/
│   ├── ConfigScreen.kt        # 配置页面
│   ├── HomeScreen.kt          # 主页 + ItemCard
│   ├── PlaceScreen.kt         # 位置详情 + CreatePlaceDialog
│   ├── AddItemDialog.kt       # 添加物品弹窗
│   └── ItemDetailDialog.kt    # 物品详情/删除弹窗
└── MainActivity.kt            # 入口 + Navigation + NFC 调度
```

---

## 5. 依赖清单

| 依赖 | 用途 |
|------|------|
| Jetpack Compose BOM | Compose UI 框架 |
| Compose Material 3 | Material Design 3 |
| Compose Navigation | 页面导航 |
| Lifecycle ViewModel Compose | ViewModel 集成 |
| OkHttp | HTTP 请求 |
| kotlinx.serialization | JSON |
| DataStore Preferences | 本地配置持久化 |

---

## 6. 关键设计决策

### 配置存储
- 使用 DataStore Preferences 存储 supabaseUrl / publishableKey / householdId
- 首次启动无配置时展示 ConfigScreen
- 配置写入 DataStore 后自动跳转主页

### NFC 标签格式
- NDEF URI 记录: `commonbox://place/{slug}`
- slug 作为位置唯一标识存入 places.slug

### 删除逻辑
- 软删除: 设置 `deleted_at` 为当前时间戳
- 查询时加 `deleted_at=is.null` 过滤

### 物品查询
- 主页: `GET /items?select=*,place:places(name)&deleted_at=is.null`
- 位置: `GET /places?slug=eq.{slug}&select=*,items(*)`

### Supabase 安全
- 移动端仅存储 publishable key (anon key)
- 生产环境需配置 RLS 策略限制访问范围
